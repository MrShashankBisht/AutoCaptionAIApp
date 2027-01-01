#!/usr/bin/env python3
"""
Queries Google Play Developer API v3 for the highest existing versionCode,
computes and persists the next versionCode + patch versionName in gradle.properties,
and generates Play Store whatsnew release notes from recent git commits.
"""

from __future__ import annotations

import argparse
import base64
import json
import os
import re
import subprocess
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Dict, List, Optional, Tuple


PLAY_SCOPE = "https://www.googleapis.com/auth/androidpublisher"
PLAY_API_BASE = "https://androidpublisher.googleapis.com/androidpublisher/v3"


def base64url_encode(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def sign_rs256_jwt(payload: Dict[str, object], private_key_pem: str) -> str:
    header = {"alg": "RS256", "typ": "JWT"}
    header_b64 = base64url_encode(json.dumps(header, separators=(",", ":")).encode("utf-8"))
    payload_b64 = base64url_encode(json.dumps(payload, separators=(",", ":")).encode("utf-8"))
    signing_input = f"{header_b64}.{payload_b64}".encode("ascii")

    with tempfile.NamedTemporaryFile("w", encoding="utf-8", delete=False) as key_file:
        key_file.write(private_key_pem)
        key_path = key_file.name

    try:
        proc = subprocess.run(
            ["openssl", "dgst", "-sha256", "-sign", key_path, "-binary"],
            input=signing_input,
            capture_output=True,
            check=True,
        )
    finally:
        try:
            os.unlink(key_path)
        except OSError:
            pass

    signature_b64 = base64url_encode(proc.stdout)
    return f"{header_b64}.{payload_b64}.{signature_b64}"


def fetch_google_access_token(service_account_json: Dict[str, object]) -> str:
    now = int(time.time())
    client_email = str(service_account_json["client_email"])
    private_key = str(service_account_json["private_key"])
    token_uri = str(service_account_json.get("token_uri") or "https://oauth2.googleapis.com/token")

    assertion = sign_rs256_jwt(
        {
            "iss": client_email,
            "scope": PLAY_SCOPE,
            "aud": token_uri,
            "iat": now,
            "exp": now + 300,
        },
        private_key,
    )
    body = urllib.parse.urlencode(
        {
            "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer",
            "assertion": assertion,
        }
    ).encode("utf-8")

    req = urllib.request.Request(
        token_uri,
        data=body,
        headers={"Content-Type": "application/x-www-form-urlencoded"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        payload = json.loads(resp.read().decode("utf-8"))
    token = payload.get("access_token")
    if not token:
        raise RuntimeError(f"Google OAuth token response missing access_token: {payload}")
    return str(token)


def play_api_request(
    method: str,
    url: str,
    access_token: str,
    json_body: Optional[Dict[str, object]] = None,
) -> Dict[str, object]:
    data = json.dumps(json_body).encode("utf-8") if json_body is not None else (b"{}" if method == "POST" else None)
    headers = {"Authorization": f"Bearer {access_token}"}
    if data is not None:
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    with urllib.request.urlopen(req, timeout=30) as resp:
        raw = resp.read().decode("utf-8").strip()
        return json.loads(raw) if raw else {}


def extract_highest_version_code(
    tracks_payload: Dict[str, object],
    bundles_payload: Dict[str, object],
) -> int:
    codes: List[int] = [0]

    for track in tracks_payload.get("tracks") or []:
        if not isinstance(track, dict):
            continue
        for release in track.get("releases") or []:
            if not isinstance(release, dict):
                continue
            for vc in release.get("versionCodes") or []:
                try:
                    codes.append(int(vc))
                except (TypeError, ValueError):
                    pass

    for bundle in bundles_payload.get("bundles") or []:
        if not isinstance(bundle, dict):
            continue
        vc = bundle.get("versionCode")
        if vc is not None:
            try:
                codes.append(int(vc))
            except (TypeError, ValueError):
                pass

    return max(codes)


def query_play_highest_version_code(package_name: str, sa_json_text: str) -> int:
    sa = json.loads(sa_json_text)
    token = fetch_google_access_token(sa)
    encoded_pkg = urllib.parse.quote(package_name, safe="")
    edits_url = f"{PLAY_API_BASE}/applications/{encoded_pkg}/edits"

    try:
        edit = play_api_request("POST", edits_url, token, json_body={})
    except urllib.error.HTTPError as err:
        detail = err.read().decode("utf-8", errors="replace")
        if err.code == 404:
            print(f"::notice::Play Console app or edit not found yet (HTTP 404); starting from 0. Detail: {detail}")
            return 0
        raise RuntimeError(f"Play API edit creation failed (HTTP {err.code}): {detail}") from err

    edit_id = str(edit["id"])
    try:
        tracks_payload: Dict[str, object] = {}
        bundles_payload: Dict[str, object] = {}
        try:
            tracks_payload = play_api_request(
                "GET", f"{edits_url}/{urllib.parse.quote(edit_id, safe='')}/tracks", token
            )
        except urllib.error.HTTPError as err:
            if err.code != 404:
                raise
        try:
            bundles_payload = play_api_request(
                "GET", f"{edits_url}/{urllib.parse.quote(edit_id, safe='')}/bundles", token
            )
        except urllib.error.HTTPError as err:
            if err.code != 404:
                raise
        return extract_highest_version_code(tracks_payload, bundles_payload)
    finally:
        try:
            play_api_request(
                "DELETE", f"{edits_url}/{urllib.parse.quote(edit_id, safe='')}", token
            )
        except Exception:
            pass


def read_gradle_version(props_path: Path) -> Tuple[str, int]:
    content = props_path.read_text(encoding="utf-8")
    name_match = re.search(r"^vakedit\.versionName=(.+)$", content, flags=re.MULTILINE)
    code_match = re.search(r"^vakedit\.versionCode=(\d+)\s*$", content, flags=re.MULTILINE)
    version_name = name_match.group(1).strip() if name_match else "1.0.0"
    version_code = int(code_match.group(1)) if code_match else 1
    return version_name, version_code


def compute_next_version(
    current_name: str,
    current_code: int,
    play_highest_code: int,
) -> Tuple[str, int]:
    next_code = max(current_code, play_highest_code) + 1
    delta = max(1, next_code - current_code)

    semver_match = re.match(r"^(\d+)\.(\d+)\.(\d+)(.*)$", current_name.strip())
    if not semver_match:
        return f"1.0.{next_code}", next_code

    major = int(semver_match.group(1))
    minor = int(semver_match.group(2))
    patch = int(semver_match.group(3))
    next_patch = patch + delta
    return f"{major}.{minor}.{next_patch}", next_code


def write_gradle_version(props_path: Path, next_name: str, next_code: int) -> None:
    content = props_path.read_text(encoding="utf-8")
    if re.search(r"^vakedit\.versionName=", content, flags=re.MULTILINE):
        content = re.sub(
            r"^vakedit\.versionName=.*$",
            f"vakedit.versionName={next_name}",
            content,
            flags=re.MULTILINE,
        )
    else:
        content = content.rstrip() + f"\nvakedit.versionName={next_name}\n"

    if re.search(r"^vakedit\.versionCode=", content, flags=re.MULTILINE):
        content = re.sub(
            r"^vakedit\.versionCode=.*$",
            f"vakedit.versionCode={next_code}",
            content,
            flags=re.MULTILINE,
        )
    else:
        content = content.rstrip() + f"\nvakedit.versionCode={next_code}\n"

    props_path.write_text(content, encoding="utf-8")


def generate_whats_new_text(repo_root: Path, next_name: str, max_chars: int = 480) -> str:
    commits: List[str] = []
    try:
        tag_proc = subprocess.run(
            ["git", "describe", "--tags", "--abbrev=0", "--match", "v*"],
            cwd=repo_root,
            capture_output=True,
            text=True,
            check=False,
        )
        rev_range = f"{tag_proc.stdout.strip()}..HEAD" if tag_proc.returncode == 0 and tag_proc.stdout.strip() else "HEAD"
        log_proc = subprocess.run(
            ["git", "log", rev_range, "--no-merges", "--pretty=format:%s", "-n", "8"],
            cwd=repo_root,
            capture_output=True,
            text=True,
            check=False,
        )
        if log_proc.returncode == 0:
            for line in log_proc.stdout.splitlines():
                cleaned = line.strip()
                if cleaned and "[skip ci]" not in cleaned:
                    commits.append(cleaned)
    except Exception:
        pass

    header = f"VakEdit v{next_name} (Closed Testing)"
    if not commits:
        return f"{header}\n• Stability improvements, fixes, and performance updates."

    lines = [header]
    for msg in commits:
        bullet = f"• {msg}"
        candidate = "\n".join(lines + [bullet])
        if len(candidate) > max_chars:
            break
        lines.append(bullet)

    if len(lines) == 1:
        fallback = f"{header}\n• {commits[0]}"
        return fallback[:max_chars]
    return "\n".join(lines)


def main() -> None:
    parser = argparse.ArgumentParser(description="Auto-increment VakEdit version & build Play release notes.")
    parser.add_argument("--package-name", default="com.vakedit.app")
    parser.add_argument("--gradle-properties", default="gradle.properties")
    parser.add_argument("--whatsnew-dir", required=True)
    parser.add_argument("--skip-remote-query", action="store_true")
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    props_path = Path(args.gradle_properties)
    current_name, current_code = read_gradle_version(props_path)

    play_highest = 0
    if not args.skip_remote_query and os.getenv("PLAY_SKIP_REMOTE_QUERY") != "1":
        sa_json = os.getenv("PLAY_SERVICE_ACCOUNT_JSON", "").strip()
        if not sa_json:
            raise SystemExit("PLAY_SERVICE_ACCOUNT_JSON environment variable is required.")
        play_highest = query_play_highest_version_code(args.package_name, sa_json)

    next_name, next_code = compute_next_version(current_name, current_code, play_highest)
    if not args.dry_run:
        write_gradle_version(props_path, next_name, next_code)

    whatsnew_dir = Path(args.whatsnew_dir)
    whatsnew_dir.mkdir(parents=True, exist_ok=True)
    notes = generate_whats_new_text(props_path.resolve().parent, next_name)
    (whatsnew_dir / "whatsnew-en-US").write_text(notes, encoding="utf-8")

    print(
        f"Resolved version bump: current={current_name} ({current_code}), "
        f"play_highest={play_highest} -> next={next_name} ({next_code})"
    )

    github_output = os.getenv("GITHUB_OUTPUT")
    if github_output:
        with open(github_output, "a", encoding="utf-8") as fh:
            fh.write(f"version_name={next_name}\n")
            fh.write(f"version_code={next_code}\n")
            fh.write(f"play_highest_code={play_highest}\n")


if __name__ == "__main__":
    main()

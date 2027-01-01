# VakEdit — Google Play Console Closed Testing CD Guide

Pushing commits to `staging` automatically runs CI, auto-increments the app version (`versionCode` and patch `versionName`), builds a signed Play App Bundle (`.aab`), and deploys it to **Google Play Console Closed Testing** (`com.vakedit.app`).

---

## 1. Branch Pipeline Policy

| Branch | Trigger | Web Frontend CD (Kotlin/Wasm) | Mobile App CD (Android Play Store) |
| :--- | :--- | :--- | :--- |
| `development` | `push` (excluding `[skip ci]`) | **Yes** (`dev.vakedit.com`) | **None** |
| `staging` | `pull_request` | **None** (CI only) | **None** (CI only) |
| `staging` | `push` (excluding `[skip ci]`) | **Yes** (`staging.vakedit.com`) | **Yes** — Play Console Closed Testing (`alpha`) + auto version bump |
| `main` (`production`) | `push` (excluding `[skip ci]`) | **Yes** (`vakedit.com`) | **None** |

---

## 2. Automatic Version Increment Behavior

[`scripts/play_store_version_and_notes.py`](../scripts/play_store_version_and_notes.py) executes before building `bundleProductionRelease`:
1. Authenticates to Google Play Android Publisher API v3 using `PLAY_SERVICE_ACCOUNT_JSON`.
2. Queries all existing tracks and bundles for `com.vakedit.app` to find the highest uploaded `versionCode`.
3. Computes `nextCode = max(gradleVersionCode, playHighestCode) + 1` and increments the patch segment of `vakedit.versionName` (e.g., `1.0.0` → `1.0.1`).
4. Generates Play Store `"What's New"` notes (`whatsnew-en-US`) from recent commits (capped at Play Console's limit).
5. After the `.aab` upload succeeds, commits the updated [`gradle.properties`](../gradle.properties) and release tag `vX.Y.Z+CODE` back to `staging` with `[skip ci]`.

---

## 3. Required GitHub Environment Secrets & Variables (`staging`)

Add these under **GitHub Repository → Settings → Environments → `staging`**:

### Secrets
- `PLAY_SERVICE_ACCOUNT_JSON` — Full JSON key of the Google Cloud Service Account linked in Play Console (**Users and permissions** with release access to Closed Testing tracks).
- `ANDROID_KEYSTORE_BASE64` — Base64-encoded Play Upload Keystore (e.g. `base64 -i vakedit_v1.jks | pbcopy` on macOS or `base64 -w0 vakedit_v1.jks` on Linux).
- `ANDROID_KEYSTORE_PASSWORD` — Keystore store password.
- `ANDROID_KEY_ALIAS` — Upload key alias inside the keystore.
- `ANDROID_KEY_PASSWORD` — Upload key password.

### Optional Variables
- `PLAY_CLOSED_TEST_TRACK` — Target Play Console track slug (defaults to `alpha`, Play Console's standard Closed Testing track; set a custom slug if you created an additional closed track).
- `PLAY_RELEASE_STATUS` — `completed` (default) or `draft` (set `draft` only if your Play Console app has never completed its first draft release setup).
- `PLAY_IN_APP_UPDATE_PRIORITY` — Play In-App Update priority `0..5` (defaults to `2`).

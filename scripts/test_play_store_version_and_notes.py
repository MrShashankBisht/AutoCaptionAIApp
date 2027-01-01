#!/usr/bin/env python3
"""Unit tests for scripts/play_store_version_and_notes.py."""

import tempfile
import unittest
from pathlib import Path

from play_store_version_and_notes import (
    compute_next_version,
    extract_highest_version_code,
    generate_whats_new_text,
    read_gradle_version,
    write_gradle_version,
)


class PlayStoreVersionAndNotesTest(unittest.TestCase):
    def test_extract_highest_version_code_across_tracks_and_bundles(self) -> None:
        tracks = {
            "tracks": [
                {"track": "internal", "releases": [{"versionCodes": ["12", "14"]}]},
                {"track": "alpha", "releases": [{"versionCodes": ["18"]}]},
            ]
        }
        bundles = {"bundles": [{"versionCode": 21}, {"versionCode": 19}]}
        self.assertEqual(21, extract_highest_version_code(tracks, bundles))
        self.assertEqual(0, extract_highest_version_code({}, {}))

    def test_compute_next_version_respects_higher_of_gradle_and_play(self) -> None:
        self.assertEqual(("1.0.1", 2), compute_next_version("1.0.0", 1, 0))
        self.assertEqual(("1.0.5", 6), compute_next_version("1.0.0", 1, 5))
        self.assertEqual(("1.2.1", 10), compute_next_version("1.2.0", 9, 7))

    def test_read_and_write_gradle_properties(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            props = Path(tmp) / "gradle.properties"
            props.write_text(
                "kotlin.code.style=official\nvakedit.versionName=1.0.0\nvakedit.versionCode=4\n",
                encoding="utf-8",
            )
            self.assertEqual(("1.0.0", 4), read_gradle_version(props))
            write_gradle_version(props, "1.0.2", 6)
            self.assertEqual(("1.0.2", 6), read_gradle_version(props))
            self.assertIn("kotlin.code.style=official", props.read_text(encoding="utf-8"))

    def test_generate_whats_new_respects_play_limit(self) -> None:
        notes = generate_whats_new_text(Path(__file__).resolve().parent.parent, "1.0.2")
        self.assertLessEqual(len(notes), 500)
        self.assertIn("VakEdit v1.0.2", notes)


if __name__ == "__main__":
    unittest.main()

"""Offline checks for draft-only uploads. Run with python3 -B -m unittest discover -s scripts."""
import unittest
from pathlib import Path
from unittest.mock import patch

import draft_release as draft


class UploadTest(unittest.TestCase):
    def setUp(self):
        self.release = dict(id=17, tag_name="tag", name="Title", draft=True,
                            target_commitish="sha", body="Notes\r\n", assets=[], html_url="link")
        self.digests = {"one": "sha256:a", "two": "sha256:b"}
        self.assets = [dict(name=k, state="uploaded", digest=v) for k, v in self.digests.items()]
        self.compare = "ahead"
        self.tags = []
        self.releases = []
        self.calls = []
        for obj, attr, mock in [(draft, "api", self.api), (draft.shutil, "which", lambda _: "gh"),
                                (draft.subprocess, "run", self.run_gh)]:
            p = patch.object(obj, attr, mock)
            p.start()
            self.addCleanup(p.stop)

    def api(self, path, pages=False):
        if path == "compare/sha...main?per_page=1":
            return {"status": self.compare}
        if path == "tags?per_page=100":
            return self.tags
        if path == "releases?per_page=100":
            return self.releases
        if path == "releases/17":
            return self.release
        self.fail(path)

    def run_gh(self, args, **kwargs):
        self.calls.append(args)
        if args[2] == "create":
            self.assertIn("--draft", args)
            self.assertEqual(args[args.index("--target") + 1], "sha")
            self.assertEqual(args[args.index("--title") + 1], "Title")
            self.assertEqual(kwargs["input"], "Notes\n")
            self.releases.append(self.release)
        else:
            self.assertEqual(args[2], "upload")
            self.assertNotIn("--clobber", args)
            self.release["assets"].extend(a for a in self.assets if a["name"] in args)

    def upload(self):
        return draft.upload(Path("."), "tag", "sha", "Title", "Notes\n", self.digests)

    def test_create_and_repeat(self):
        self.assertEqual(self.upload(), "link")
        self.assertEqual(self.upload(), "link")
        self.assertEqual([cmd[2] for cmd in self.calls], ["create", "upload"])

    def test_resume_only_missing(self):
        self.releases.append(self.release)
        self.release["assets"] = self.assets[:1]
        self.upload()
        self.assertEqual(len(self.calls), 1)
        self.assertIn("two", self.calls[0])
        self.assertNotIn("one", self.calls[0])

    def test_reject_conflicts_before_upload(self):
        for change in (dict(draft=False), dict(target_commitish="other"), dict(name="Other"),
                       dict(body="Other"), dict(assets=[dict(self.assets[0], digest="wrong")])):
            with self.subTest(change=change):
                self.releases = [dict(self.release, **change)]
                with self.assertRaises(SystemExit):
                    self.upload()
        self.assertFalse(self.calls)

    def test_reject_unmerged_commit_or_wrong_tag(self):
        self.compare = "diverged"
        with self.assertRaises(SystemExit):
            self.upload()
        self.compare = "identical"
        self.tags = [dict(name="tag", commit=dict(sha="other"))]
        with self.assertRaises(SystemExit):
            self.upload()
        self.assertFalse(self.calls)

    def test_recheck_uploaded_hashes(self):
        self.assets[0]["digest"] = "wrong"
        with self.assertRaises(SystemExit):
            self.upload()

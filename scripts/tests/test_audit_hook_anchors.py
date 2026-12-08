"""Host-anchor inventory tests that do not require a proprietary APK fixture."""
import pathlib
import sys
import tempfile
import unittest
from unittest import mock

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

import audit_hook_anchors as hooks


class HostInventoryTests(unittest.TestCase):
    def test_source_inventory_has_all_31_hooks(self):
        refs = hooks.source_refs()
        self.assertEqual(len(refs), 31)
        self.assertIn("com.zhihu.android.answer.module.content.appview.AnswerAppView",
                      refs["AnswerAd"])
        self.assertIn("com.zhihu.android.api.model.CommentList",
                      refs["CommentAd"])
        self.assertIn("com.zhihu.android.mix.widget.NextContentAnimationView",
                      refs["NextAnswer"])

    def test_snapshot_detects_newly_missing_classes_without_claiming_failure(self):
        refs = {"Example": ["a.B", "a.C"]}
        with tempfile.TemporaryDirectory() as temp:
            path = pathlib.Path(temp) / "sample.apk"
            path.write_bytes(b"dummy")
            with mock.patch.object(hooks, "scan", return_value=({"a.B": {}}, 1)):
                result = hooks.audit(path, refs)
        self.assertEqual(result["features"]["Example"]["present"], ["a.B"])
        self.assertEqual(result["features"]["Example"]["missing"], ["a.C"])
        self.assertEqual(result["features"]["Example"]["symbols"], 2)
        self.assertEqual(result["dex_files"], 1)

    def test_all_class_references_are_unique_per_hook(self):
        refs = hooks.source_refs()
        for name, symbols in refs.items():
            self.assertEqual(len(symbols), len(set(symbols)), name)


if __name__ == "__main__":
    unittest.main()

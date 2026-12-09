import unittest
from hook_inventory import NAMES, summarize

class HookInventoryTest(unittest.TestCase):
    def test_requires_each_record_and_detects_failed_initialization(self):
        lines = [f"ZHILIAO_LAB_HOOK {n} register returned -" for n in sorted(NAMES)]
        for i in range(len(lines)):
            with self.assertRaises(ValueError):
                summarize(lines[:i] + lines[i+1:], "on")
        lines[0] = "ZHILIAO_LAB_HOOK AnswerAd init failed NoSuchMethodException"
        self.assertEqual(("init", "failed", "NoSuchMethodException"), summarize(lines, "on")["AnswerAd"])
        with self.assertRaises(ValueError):
            summarize(lines + lines[:1], "on")

    def test_scope_off_rejects_even_one_event(self):
        self.assertFalse(summarize(["ordinary unrelated output"], "off"))
        with self.assertRaises(ValueError):
            summarize(["ZHILIAO_LAB_HOOK AnswerAd register returned -"], "off")

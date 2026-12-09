import contextlib
import io
import unittest

from startup_benchmark import MAIN, parse_start, report

VALID = f'Status: ok\r\nLaunchState: COLD\r\nActivity: {MAIN}\r\nTotalTime: 842\r\nWaitTime: 905\r\nComplete'


class ColdStartTests(unittest.TestCase):
    def test_exact_main_cold_activity_time(self):
        self.assertEqual(parse_start(VALID), 842)

    def test_reject_unmatched_or_ambiguous_diagnostics(self):
        for bad in (
            VALID.replace('COLD', 'WARM'), VALID.replace('ok', 'timeout'),
            VALID.replace(MAIN, 'com.android.launcher/.Launcher'),
            VALID.replace('TotalTime:', 'Missing:'), VALID.replace('842', '0'),
            VALID.replace('842', '-1'), VALID + '\nTotalTime: 100',
        ):
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                parse_start(bad)

    def test_compare_only_full_samples(self):
        with self.assertRaises(ValueError):
            report([1]*5, [2]*6)
        with self.assertRaises(ValueError):
            report([1]*6, [2]*5 + [False])
        log = io.StringIO()
        with contextlib.redirect_stdout(log):
            report([1, 2, 3, 4, 5, 6], [2, 3, 4, 5, 6, 7])
        self.assertIn('on_median_ms=3.5 off_median_ms=4.5', log.getvalue())
        self.assertIn('order=on_then_off emulator_only', log.getvalue())

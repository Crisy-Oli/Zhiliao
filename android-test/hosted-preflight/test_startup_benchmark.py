import contextlib
import io
import unittest
import xml.etree.ElementTree as ET

from startup_benchmark import MAIN, guest_home, parse_start, report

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

    def test_accept_home_without_feed_items_and_reject_protected_prompt(self):
        app = 'com.zhihu.android'
        node = '<node package="%s" resource-id="%s" text="%s" bounds="[0,0][100,40]" />'
        feed = node % (app, app + ':id/feed_content_container', '')
        search = node % (app, app + ':id/search_container', '')
        rec = node % (app, '', '推荐')
        protect = node % ('android', '', '短信验证')
        privacy = node % (app, app + ':id/privacy_first_root', '')
        def screen(body):
            return ET.fromstring('<hierarchy>' + body + '</hierarchy>')
        self.assertTrue(guest_home(screen(feed + search + rec)))
        for wrong in (feed + search, feed + rec, search + rec,
                      feed + search + rec + protect, feed + search + rec + privacy):
            self.assertFalse(guest_home(screen(wrong)))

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

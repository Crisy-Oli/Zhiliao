import unittest
from trace_evidence import assess

def events(*host):
    def fmt(sec,message,gesture=False):
        return f'{sec:.3f} {2 if gesture else 1} 1 I {"ZhLabGesture" if gesture else "ZhLabFeed"}: {message}'
    return [fmt(1,'observer_installed'),fmt(10,'module_on_pull_begin',True),
            fmt(20,'module_on_pull_end',True),fmt(21,'module_on_page_begin',True),
            fmt(40,'module_on_page_end',True), *[fmt(*e) for e in host]]

class TraceTest(unittest.TestCase):
    def test_matches_refresh_and_contiguous_append_by_window(self):
        data=events((12,'refresh_returned'),(25,'insert_returned start=6 count=5'),(31,'insert_returned start=11 count=5'))
        r=assess(data)
        self.assertEqual('local_callbacks_only',r['result'])
        self.assertTrue(r['refresh_callback'])
        self.assertEqual(2,r['contiguous_append_callbacks'])

    def test_startup_and_twice_on_same_range_never_count(self):
        for first,second in [(6,6),(6,20),(0,5)]:
            data=events((2,'refresh_returned'),(25,f'insert_returned start={first} count=5'),(31,f'insert_returned start={second} count=5'))
            r=assess(data)
            self.assertFalse(r['refresh_callback'])
            self.assertEqual(0,r['contiguous_append_callbacks'])

    def test_reset_during_paging_and_missing_gesture_markers(self):
        data=events((25,'insert_returned start=6 count=5'),(30,'refresh_returned'),(31,'insert_returned start=11 count=5'))
        self.assertEqual(0,assess(data)['contiguous_append_callbacks'])
        self.assertIsNone(assess(data[1:])['refresh_callback'])
        self.assertIsNone(assess(data[:4])['refresh_callback'])

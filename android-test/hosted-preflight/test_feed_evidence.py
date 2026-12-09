import unittest
import xml.etree.ElementTree as ET
from feed_evidence import describe, compare, PKG, ID

def fixture(*titles, privacy=False, outside=(), guest=True, loading=False):
    tree=ET.Element('hierarchy')
    def node(parent, name='', **attrs):
        return ET.SubElement(parent,'node', {'package':PKG,'resource-id':ID+name, **attrs})
    if privacy: node(tree,'privacy_first_root')
    if guest: node(tree, 'tab', text='推荐')
    for title in outside: node(tree,'title',text=title)
    feed=node(tree,'feed_content_container')
    if loading: node(feed,'spinner',**{'class':'android.widget.ProgressBar'})
    target=node(feed,'recycler',scrollable='true')
    for title in titles: node(node(target,'fixture_item'),'title',text=title)
    return describe(tree)

class Regression(unittest.TestCase):
    def test_shell_and_other_scrollers_never_count_as_feed(self):
        for titles in ((), ('热榜',), ('热榜', '关注')):
            self.assertEqual('inconclusive', compare(fixture(outside=titles),fixture('real card'))['result'])
    def test_privacy_never_passes_even_with_feed_behind_it(self):
        self.assertEqual('privacy',fixture('card',privacy=True)[0])
    def test_new_visible_cards_not_evidence_of_new_page_request(self):
        for count in range(1,31):
            old=[str(i) for i in range(count)]
            result=compare(fixture(*old),fixture(*old[1:],'new',loading=True))
            self.assertEqual(1,result['new_visible_cards'])
            self.assertEqual(count-1,result['shared_visible_cards'])
            self.assertTrue(result['loading_after'])
            self.assertIsNone(result['refresh_completed'])
            self.assertIsNone(result['next_page_loaded'])
    def test_unchanged_cards_not_evidence_of_success(self):
        result=compare(fixture('card'),fixture('card'))
        self.assertEqual(0,result['new_visible_cards'])
        self.assertIsNone(result['refresh_completed'])

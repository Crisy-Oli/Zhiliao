import unittest
from xml.etree import ElementTree as ET
from guest_ui import search_status, ID
from feed_evidence import PKG

def node(parent, **attrs):
    return ET.SubElement(parent, 'node',{'package':PKG,'bounds':'[20,20][230,90]',**attrs})
class QueryTests(unittest.TestCase):
    def test_only_expected_search_input_is_reused(self):
        root=ET.Element('hierarchy')
        f=node(root,**{'class':'android.widget.EditText','focused':'true','password':'false','enabled':'true'})
        self.assertTrue(search_status(root,'search_blank'))
        f.set('text','Guest keyword')
        self.assertFalse(search_status(root,'search_blank'))
        self.assertTrue(search_status(root,'search_editable'))
        self.assertFalse(search_status(root,'search_typed'))
        f.set('text','Android')
        self.assertTrue(search_status(root,'search_typed'))
        node(root,**{'content-desc':'请输入验证码'})
        self.assertFalse(search_status(root,'search_typed'))
        self.assertFalse(search_status(root,'search_editable'))

    def test_disabled_or_password_fields_are_never_edited(self):
        root=ET.Element('hierarchy')
        f=node(root,**{'class':'android.widget.EditText','focused':'true','password':'true','enabled':'true'})
        self.assertFalse(search_status(root,'search_editable'))
        f.set('password','false')
        f.set('enabled','false')
        self.assertFalse(search_status(root,'search_editable'))

    def test_suggestions_or_title_bar_alone_are_not_results(self):
        root=ET.Element('hierarchy')
        node(root,text='Android')
        node(root,text='综合')
        node(root,text='用户')
        panel=node(root,**{'resource-id': ID+'search_list','scrollable':'true'})
        node(root,text='Android header only')
        self.assertFalse(search_status(root,'search_result'))
        node(panel,text='Android accessibility basics')
        self.assertTrue(search_status(root,'search_result'))

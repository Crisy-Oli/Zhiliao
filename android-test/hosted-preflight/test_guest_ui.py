import unittest
from xml.etree import ElementTree as ET
from guest_ui import action
from feed_evidence import ID, PKG

def tree():
    root=ET.Element('hierarchy')
    def add(parent,name,**attrs):
        return ET.SubElement(parent,'node',{'package':PKG,'resource-id':ID+name,**attrs})
    add(root,'label',text='推荐')
    container=add(root,'feed_content_container')
    add(container,'recycler',scrollable='true',bounds='[10,100][300,500]')
    add(root,'search_container',enabled='true',bounds='[10,20][310,80]')
    return root,add,container

class GuestUITests(unittest.TestCase):
    def test_gestures_stay_in_exact_viewport(self):
        root,_,_=tree()
        self.assertEqual((155,180,420),action(root,'feed'))
        self.assertEqual((160,50),action(root,'search'))

    def test_no_gestures_in_multiple_or_challenge_surfaces(self):
        root,add,container=tree()
        add(container,'recycler',scrollable='true',bounds='[10,100][300,500]')
        self.assertIsNone(action(root,'feed'))
        add(root,'label',text='输入验证码')
        self.assertIsNone(action(root,'search'))
        root,add,_=tree()
        add(root,'privacy_first_root')
        self.assertIsNone(action(root,'feed'))
        self.assertIsNone(action(root,'search'))

    def test_search_ignores_hidden_but_never_guesses_between_visible_headers(self):
        root,add,_=tree()
        add(root,'search_container',enabled='true',bounds='[0,0][0,0]')
        self.assertEqual((160,50),action(root,'search'))
        add(root,'search_container',enabled='true',bounds='[40,200][240,260]')
        self.assertIsNone(action(root,'search'))

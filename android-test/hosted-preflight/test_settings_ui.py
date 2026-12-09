import unittest
import xml.etree.ElementTree as ET
from settings_ui import PACKAGE, PREFIX, classify, diagnostic

def node(parent, name, x=0, resource="", click=False, **extra):
    return ET.SubElement(parent, "node", attrib={"package":PACKAGE, "text":name,
        "bounds":f"[{x},20][{x+60},80]", "resource-id":resource,
        "enabled":"true", "clickable":str(click).lower(), **extra})

class SettingsUITest(unittest.TestCase):
    def test_one_target_and_same_coordinate_duplicate(self):
        root=ET.Element("hierarchy")
        node(root,"推荐")
        node(root,"首页")
        target=node(root,"我的",100,click=True)
        node(target,"我的",100)
        self.assertEqual((130,50),classify(root,"mine"))
        node(root,"我的",200,click=True)
        self.assertIsNone(classify(root,"mine"))

    def test_no_login_auth_challenge_or_nameless_gear(self):
        root=ET.Element("hierarchy")
        node(root,"我的")
        gear=node(root,"",100,resource=PREFIX+"iv_setting",click=True)
        self.assertIsNone(classify(root,"gear"))
        gear.set("content-desc","设置")
        self.assertEqual((130,50),classify(root,"gear"))
        for marker in ("请输入验证码", "请输入手机号", "请输入密码", "滑块验证"):
            panel=node(root,"",150,**{"content-desc":marker})
            self.assertIsNone(classify(root,"gear"))
            root.remove(panel)

    def test_module_page_not_equivalent_to_entry_or_native(self):
        root=ET.Element("hierarchy")
        node(root,"设置")
        node(root,"隐私设置")
        node(root,"关于知乎")
        self.assertTrue(classify(root,"row_absent"))
        node(root,"知了设置")
        node(root,"知了",200,click=True)
        self.assertEqual((230,50),classify(root,"row"))
        self.assertFalse(classify(root,"row_absent"))
        self.assertFalse(classify(root,"module"))
        node(root,"免责声明")
        self.assertFalse(classify(root,"module"))
        node(root,"启用知了")
        self.assertTrue(classify(root,"module"))

    def test_native_feed_anchors_remain_required_without_home_label(self):
        root=ET.Element("hierarchy")
        node(root,"推荐")
        node(root,"我的",100,click=True)
        node(root,"Example guest text is private")
        self.assertIsNone(classify(root,"mine"))
        node(root,"",300,resource=PREFIX+"search_container")
        self.assertIsNone(classify(root,"mine"))
        node(root,"",400,resource=PREFIX+"feed_content_container")
        self.assertEqual((130,50),classify(root,"mine"))
        self.assertEqual(["我的","推荐"],diagnostic(root)["known_labels"])
        self.assertNotIn("Example",repr(diagnostic(root)))

if __name__ == "__main__":
    unittest.main()

import unittest
from xml.etree import ElementTree as ET
from first_run_consent import PACKAGE, PREFIX, coordinates

def make():
    root = ET.Element('hierarchy')
    panel = ET.SubElement(root, 'node', {'package': PACKAGE, 'resource-id': PREFIX+'privacy_first_root', 'bounds': '[10,10][300,400]'})
    ET.SubElement(panel, 'node', {'package': PACKAGE, 'text': '个人信息保护指引'})
    button = ET.SubElement(panel, 'node', {'package': PACKAGE, 'resource-id': PREFIX+'tv_agree_continue', 'text': '同意并继续', 'bounds': '[20,300][200,380]', 'enabled':'true'})
    return root, panel, button

class ConsentTargetTest(unittest.TestCase):
    def test_select_only_exact_surface(self):
        self.assertEqual((110, 340), coordinates(make()[0]))

    def test_no_tap_on_ambiguous_offscreen_or_other_control(self):
        for key, value in [('text', '登录'), ('text', '验证码'), ('resource-id', PREFIX+'tv_disagree'),
                           ('enabled', 'false'), ('package', 'external'), ('bounds', '[20,300][500,380]')]:
            root, panel, button = make()
            button.set(key, value)
            self.assertIsNone(coordinates(root), (key, value))
        root, panel, button = make()
        ET.SubElement(panel, 'node', dict(button.attrib))
        self.assertIsNone(coordinates(root))
        root, panel, button = make()
        panel.set('package', 'external')
        self.assertIsNone(coordinates(root))

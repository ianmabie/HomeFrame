"""Supplement executable production view/action tests with native Photos UI contracts."""
import unittest
from test_photo_rotation_source import ROOT, method

class PhotoScaleSourceTest(unittest.TestCase):
    def test_native_controls_and_crop_explanation(self):
        source = (ROOT / 'MainActivity.java').read_text()
        body = method(source, 'renderPhotos')
        for text in ('Photo size', 'Fill (centered)', 'Fit shows the entire photo', 'Fill crops edges', 'Only this photo'):
            self.assertIn(text, body)
        self.assertIn('photoActions.addView(sizeRow)', body)
        control = method(source, 'photoSizeButton')
        for text in ('new Button(this)', 'setMinHeight(dp(48))', 'setMinWidth(dp(48))', 'setMaxLines(2)', 'setOnClickListener', 'sizeSelectedPhoto(fill)'):
            self.assertIn(text, control)
        action = method(source, 'sizeSelectedPhoto')
        for text in ('tab.equals("Photos")', 'PhotoScale.write(', 'currentPhotoView.setFill('):
            self.assertIn(text, action)
        for text in ('render(', 'lastTouch', 'wakeUntil', 'recreate(', 'displayChanged(', 'FrameSettingsStore', 'rememberCard('):
            self.assertNotIn(text, action)
        self.assertIn('photo.scale.', (ROOT / 'PhotoScale.java').read_text())

if __name__ == '__main__':
    unittest.main()

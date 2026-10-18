"""Activity integration contracts supplement executable production view/geometry tests."""
from pathlib import Path
import unittest
import re
ROOT = Path(__file__).parent / 'android/src/com/ian/frame'

def method(source, name):
    declaration = re.search(r'(?:private|public|protected) [^\n{;]*\b' + name + r'\([^)]*\)\s*\{', source)
    if declaration is None:
        raise AssertionError('Missing production method: ' + name)
    start = source.index('{', declaration.start())
    depth = 1
    end = start + 1
    while depth:
        depth += (source[end] == '{') - (source[end] == '}')
        end += 1
    return source[start:end]

class PhotoRotationSourceTest(unittest.TestCase):
    def setUp(self):
        self.source = (ROOT / 'MainActivity.java').read_text()

    def test_photos_alone_uses_rotation_and_accessible_distinct_control(self):
        body = method(self.source, 'renderPhotos')
        self.assertIn('photoImage(card)', body)
        self.assertIn('new Button(this)', body)
        self.assertIn('Rotate photo 90°', self.source)
        self.assertIn('Only this photo', body)
        self.assertIn('rotates the screen', body)
        self.assertIn('setMinHeight(dp(48))', body)
        self.assertIn('photoOverlay.addView(photoActions)', body)
        self.assertNotIn('photoImage(', method(self.source, 'renderCard'))
        self.assertNotIn('photoImage(', method(self.source, 'renderLibrary'))
        self.assertIn('Rotate screen 90 degrees', method(self.source, 'navigationBar'))

    def test_action_changes_only_photo_view_and_photo_namespace(self):
        body = method(self.source, 'rotateSelectedPhoto')
        for token in ('tab.equals("Photos")', 'PhotoRotation.rotate(', 'currentPhotoView.setTurns('):
            self.assertIn(token, body)
        for token in ('render(', 'displayChanged(', 'FrameSettingsStore', 'lastTouch', 'wakeUntil', 'recreate(', 'rememberCard('):
            self.assertNotIn(token, body)
        self.assertIn('photo.rotation.', (ROOT / 'PhotoRotation.java').read_text())

    def test_consumed_wake_precedes_dispatch_and_rotation_keeps_decode_path(self):
        dispatch = method(self.source, 'dispatchTouchEvent')
        self.assertLess(dispatch.index('if (displayTouch(e)) return true'), dispatch.index('super.dispatchTouchEvent'))
        image = method(self.source, 'loadImage')
        self.assertIn('inJustDecodeBounds = true', image)
        self.assertIn('inSampleSize *= 2', image)
        self.assertIn('Bitmap.Config.RGB_565', image)
        self.assertIn('bitmaps.add(bitmap)', image)
        release = method(self.source, 'releaseImages')
        self.assertIn('setImageDrawable(null)', release)
        self.assertNotIn('.recycle(', release)
        view = (ROOT / 'PhotoImageView.java').read_text()
        self.assertIn('PhotoRotation.fit(', view)
        self.assertIn('setImageMatrix(', view)
        self.assertNotIn('createBitmap', view)
        self.assertNotIn('setRotation(', view)

if __name__ == '__main__':
    unittest.main()

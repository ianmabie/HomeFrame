import unittest, hashlib, json, copy
from pathlib import Path
from weekly_layout import descriptor, validate_descriptor
class LayoutTest(unittest.TestCase):
 def test_contract(self):
  raw=b'public image'; d=descriptor(raw,1280,800)
  self.assertEqual(d['sha256'],hashlib.sha256(raw).hexdigest())
  self.assertEqual(validate_descriptor(d,raw,1280,800),d)
  for key,value in [('version',2),('sha256','0'*64),('width',1279),('url','file:///private')]:
   bad=dict(d);bad[key]=value
   with self.assertRaises(ValueError):validate_descriptor(bad,raw,1280,800)
  for field,value in [('x',float('nan')),('width',0),('height',801),('x',1)]:
   bad=copy.deepcopy(d);bad['panels'][0][field]=value
   with self.assertRaises(ValueError):validate_descriptor(bad,raw,1280,800)
 def test_publisher(self):
  import inspect, approved_week
  self.assertIn('validate_descriptor',inspect.getsource(approved_week.prepare))

class ProductionContractTest(unittest.TestCase):
 def test_known_render_geometry_and_publisher(self):
  import tempfile, io, math
  from PIL import Image
  from render_cards import recipe
  from approved_week import prepare, publish
  with tempfile.TemporaryDirectory() as tmp:
   p=Path(tmp); photo=p/'photo.png';Image.new('RGB',(414,700),'green').save(photo)
   cuts=[];image=recipe({'title':'Exact accepted text','ingredients':['One exact ingredient'],'steps':['One exact instruction.'],'note':'Exact storage note.','credit':'Exact credit'},photo,cuts)
   output=p/'card.png';image.save(output);content=output.read_bytes();layout=descriptor(content,1280,800,cuts)
   # Every emitted paragraph boundary is in an actual blank band, not a text crop.
   for boundary in sorted(set(math.ceil(x) for x in cuts)):
    self.assertTrue(all(image.getpixel((x,boundary))==image.getpixel((1279,799)) for x in range(450,1280)))
   manifest={'week':'2026-10-19','cards':[{'id':'dinner-week','path':'card.png'},{'id':'recipe-mon','path':'card.png','layout':layout}]}
   m=p/'manifest.json';m.write_text(json.dumps(manifest));_,digest,payloads,ids=prepare(m)
   self.assertEqual(json.loads(payloads[1]['card']['body']),{'frame_layout':layout})
   self.assertEqual(ids,['dinner-week','recipe-mon']);self.assertFalse(payloads[1]['focus'])
   with self.assertRaises(ValueError):publish(m,p/'ledger',apply=True)
   manifest['cards'][1]['layout']['sha256']='0'*64;m.write_text(json.dumps(manifest))
   with self.assertRaises(ValueError):prepare(m)
 def test_verified_legacy_pixels(self):
  import os
  from PIL import Image
  fixture=os.environ.get('WEEKLY_ASSET_FIXTURE')
  if not fixture:self.skipTest('Set WEEKLY_ASSET_FIXTURE to public six-asset directory')
  registry=json.loads((Path(__file__).parent/'tests/verified-legacy-geometry.json').read_text())
  self.assertEqual(len(registry),6)
  for sha,g in registry.items():
   raw=(Path(fixture)/g['asset']).read_bytes();self.assertEqual(hashlib.sha256(raw).hexdigest(),sha)
   d=dict(version=1,sha256=sha,width=1280,height=800,panels=g['panels']);validate_descriptor(d,raw,1280,800)
   with Image.open(Path(fixture)/g['asset']) as image:
    image=image.convert('RGB');bg=image.getpixel((1279,799))
    for y in g['verified_blank_boundaries']:
     self.assertTrue(all(image.getpixel((x,y))==bg for x in range(450,1280)),(g['asset'],y))
    for y in g.get('verified_left_boundaries',[730]):
     self.assertTrue(all(image.getpixel((x,y))==bg for x in range(450)),(g['asset'],y))

class MeasuredTypographyTest(unittest.TestCase):
 def test_actual_pdf_spans_determine_each_panel_minimum(self):
  import tempfile,io
  from PIL import Image
  from render_cards import recipe
  from weekly_layout import LayoutMetrics
  with tempfile.TemporaryDirectory() as tmp:
   photo=Path(tmp)/'synthetic.png';Image.new('RGB',(414,700),'green').save(photo)
   for eyebrow in ('','EXACT EYEBROW'):
    metrics=LayoutMetrics()
    image=recipe(dict(title='Exact title',eyebrow=eyebrow,meta='Exact metadata',ingredients=['One exact ingredient'],steps=['One exact instruction.'],note='Exact storage note.',credit='Exact credit'),photo,metrics)
    out=io.BytesIO();image.save(out,format='PNG');raw=out.getvalue();d=descriptor(raw,1280,800,metrics)
    self.assertTrue(metrics.runs)
    right=[]
    for panel in d['panels']:
     if panel['kind']=='photo':continue
     runs=[r for r in metrics.runs if r['x1']>panel['x'] and r['x0']<panel['x']+panel['width'] and r['y1']>panel['y'] and r['y0']<panel['y']+panel['height']]
     if runs:self.assertEqual(panel['min_text_px'],min(r['size'] for r in runs))
     if panel['x']==450:right.append(panel['min_text_px'])
    self.assertEqual(min(right),17 if eyebrow else 20)
    self.assertEqual(d['panels'][1]['min_text_px'],15)
    # Font bounding boxes can include blank descender space across a cut.
    # Every intersecting fragment must carry an honest minimum; actual cut
    # rows are also checked against rendered pixels, never guessed by OCR.
    import math
    bg=image.getpixel((1279,799))
    for cut in metrics:
     self.assertTrue(all(image.getpixel((x,math.ceil(cut)))==bg for x in range(450,1280)))
    for r in metrics.runs:
     touched=[p for p in d['panels'] if p['kind']=='text' and r['x1']>p['x'] and r['x0']<p['x']+p['width'] and r['y1']>p['y'] and r['y0']<p['y']+p['height']]
     self.assertTrue(touched)
     self.assertTrue(all(p['min_text_px']<=r['size'] for p in touched))

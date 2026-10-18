"""Nonsemantic, hash-bound layout metadata. This never approves recipe content."""
import hashlib, math
ROOT={'version','sha256','width','height','panels'}
PANEL={'x','y','width','height','kind','min_text_px'}
class LayoutMetrics(list):
    """Paragraph cuts plus actual rendered PDF text spans, never recipe semantics."""
    def __init__(self):
        super().__init__()
        self.runs=[]

def descriptor(content,width,height,breaks=None):
    value={'version':1,'sha256':hashlib.sha256(content).hexdigest(),'width':width,'height':height,'panels':[
      {'x':0,'y':0,'width':450,'height':730,'kind':'photo','min_text_px':0},
      {'x':450,'y':0,'width':width-450,'height':height,'kind':'text','min_text_px':17},
      {'x':0,'y':730,'width':450,'height':height-730,'kind':'text','min_text_px':15}]}
    if breaks:
        cuts=[0]+sorted(set(math.ceil(b) for b in breaks if 0<b<height))+[height]
        value['panels']=[value['panels'][0],value['panels'][2]]+[
          {'x':450,'y':a,'width':width-450,'height':b-a,'kind':'text','min_text_px':17}
          for a,b in zip(cuts,cuts[1:])]
    runs=getattr(breaks,'runs',[])
    for panel in value['panels']:
        if panel['kind']!='text':continue
        sizes=[run['size'] for run in runs if run['x1']>panel['x'] and run['x0']<panel['x']+panel['width'] and run['y1']>panel['y'] and run['y0']<panel['y']+panel['height']]
        if not sizes:sizes=[run['size'] for run in runs if run['x1']>panel['x'] and run['x0']<panel['x']+panel['width']]
        if sizes:panel['min_text_px']=min(sizes)
    return validate_descriptor(value,content,width,height)
def validate_descriptor(d,content,width,height):
    def number(v):return type(v) in (int,float) and abs(v)<=10**9 and math.isfinite(v)
    if not isinstance(d,dict) or set(d)!=ROOT or type(d['version']) is not int or d['version']!=1 or d['sha256']!=hashlib.sha256(content).hexdigest() or type(d['width']) is not int or type(d['height']) is not int or d['width']!=width or d['height']!=height or (width,height)!=(1280,800):raise ValueError('Invalid layout identity')
    panels=d['panels']
    if not isinstance(panels,list) or not 1<=len(panels)<=16:raise ValueError('Invalid panels')
    area=0
    for i,p in enumerate(panels):
        if not isinstance(p,dict) or set(p)!=PANEL or any(not number(p[k]) for k in ('x','y','width','height','min_text_px')):raise ValueError('Invalid panel fields')
        x,y,w,h=(p[k] for k in ('x','y','width','height'))
        if any(type(v) is not int for v in (x,y,w,h)):raise ValueError('Panel bounds must be integer source pixels')
        if min(x,y)<0 or min(w,h)<=0 or x+w>width or y+h>height or p['kind'] not in ('photo','text') or (p['kind']=='text' and not 1<=p['min_text_px']<=100) or (p['kind']=='photo' and p['min_text_px']!=0):raise ValueError('Invalid panel bounds')
        for q in panels[:i]:
            if x<q['x']+q['width'] and q['x']<x+w and y<q['y']+q['height'] and q['y']<y+h:raise ValueError('Overlapping panels')
        area+=w*h
    if area!=width*height:raise ValueError('Incomplete source coverage')
    return d

#!/usr/bin/env python3
"""Build only an unsigned companion review APK. No signing capability or key path."""
import argparse
import os
from pathlib import Path
import shutil
import subprocess
import zipfile

p=argparse.ArgumentParser(description=__doc__)
p.add_argument('--out',type=Path,required=True)
a=p.parse_args(); root=Path(__file__).resolve().parent
sdk=Path(os.environ['FRAME_SDK_ROOT']); jdk=Path(os.environ['JAVA_HOME'])
bt=sdk/'build-tools/35.0.1'; jar=sdk/'platforms/android-23/android.jar'
out=a.out.resolve(); out.mkdir(parents=True,exist_ok=True)
classes=out/'classes'
if classes.exists(): shutil.rmtree(classes)
classes.mkdir()
def run(args): subprocess.run([str(v) for v in args],check=True,env=dict(os.environ,PATH=str(jdk/'bin')+':'+os.environ['PATH']))
run([bt/'aapt2','link','-o',out/'base.apk','-I',jar,'--manifest',root/'updater/AndroidManifest.xml','--min-sdk-version','23','--target-sdk-version','23'])
run([jdk/'bin/javac','-source','8','-target','8','-classpath',jar,'-d',classes,*sorted((root/'updater/src').rglob('*.java'))])
run([bt/'d8','--min-api','23','--lib',jar,'--output',out,*sorted(classes.rglob('*.class'))])
with zipfile.ZipFile(out/'base.apk','a',zipfile.ZIP_DEFLATED) as z: z.write(out/'classes.dex','classes.dex')
run([bt/'zipalign','-f','4',out/'base.apk',out/'aligned.apk'])
print('Unsigned, inactive companion review artifact:',out/'aligned.apk')

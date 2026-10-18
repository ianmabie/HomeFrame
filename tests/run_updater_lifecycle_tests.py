#!/usr/bin/env python3
"""Real production Service/Bridge on explicit host shims; no processes/devices/crypto success."""
from pathlib import Path
import subprocess,os,argparse,shutil
def discover_jdk():
    if os.environ.get('JAVA_HOME'):
        return Path(os.environ['JAVA_HOME']).expanduser()
    for home in (Path('/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home'),
                 Path('/usr/local/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home')):
        if all((home/'bin'/tool).is_file() for tool in ('javac', 'java')):
            return home
    javac = shutil.which('javac')
    return Path(javac).resolve().parent.parent if javac else None


def discover_android_jar():
    for key in ('FRAME_SDK_ROOT', 'ANDROID_SDK_ROOT', 'ANDROID_HOME'):
        if os.environ.get(key):
            roots = [Path(os.environ[key]).expanduser()]
            break
    else:
        roots = [Path.home()/'Library/Android/sdk', Path.home()/'Android/Sdk']
    for sdk in roots:
        for relative in ('platforms/android-23/android.jar', 'android-platform/android-23/android.jar'):
            jar = sdk/relative
            if jar.is_file():
                return jar
    return None


p=argparse.ArgumentParser();p.add_argument('--work-dir',type=Path,required=True);p.add_argument('--case',choices=['overlap','revoke','health','gateway','all'],default='all');p.add_argument('--endpoint');p.add_argument('--operator');p.add_argument('--certificate')
p.add_argument('--jdk',type=Path,default=discover_jdk(),help='JDK home (default JAVA_HOME or installed JDK)')
p.add_argument('--android-jar',type=Path,default=discover_android_jar(),help='API 23 android.jar (default SDK environment or user SDK)')
a=p.parse_args()
if a.jdk is None or not all((a.jdk.expanduser()/'bin'/tool).is_file() for tool in ('javac','java')):
    p.error('Set --jdk or JAVA_HOME to an existing JDK')
if a.android_jar is None or not a.android_jar.expanduser().is_file():
    p.error('Set --android-jar or FRAME_SDK_ROOT/ANDROID_SDK_ROOT/ANDROID_HOME to an API 23 SDK')
r=Path(__file__).resolve().parents[1];w=a.work_dir.resolve();prod=w/'production';host=w/'host'
for d in (prod,host):d.mkdir(parents=True,exist_ok=True)
jdk=a.jdk.expanduser();jar=a.android_jar.expanduser()
def run(args):subprocess.run([str(x) for x in args],check=True,timeout=45)
run([jdk/'bin/javac','-source','8','-target','8','-cp',jar,'-d',prod,*sorted((r/'updater/src').rglob('*.java')),r/'android/src/com/ian/frame/FrameUpdaterBridge.java',r/'android/src/com/ian/frame/FrameUpdateGate.java'])
run([jdk/'bin/javac','-source','8','-target','8','-cp',os.pathsep.join(map(str,(prod,jar))),'-d',host,*sorted((r/'tests/updater-json').rglob('*.java')),*sorted((r/'tests/updater-lifecycle').rglob('*.java'))])
extra=[a.endpoint,a.operator,a.certificate] if a.case=='gateway' else []
if a.case=='gateway' and not all(extra):p.error('gateway case requires endpoint/operator/certificate')
for case in (['overlap','revoke','health'] if a.case=='all' else [a.case]):
 run([jdk/'bin/java','-cp',os.pathsep.join(map(str,(host,prod,jar))),'com.ian.frame.updater.LifecycleTest',w/'fixtures',case,*extra])

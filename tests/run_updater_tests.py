#!/usr/bin/env python3
"""Compile against the real API23 platform, execute production core with record-only root port."""
import argparse
import os
from pathlib import Path
import subprocess
import shutil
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


p=argparse.ArgumentParser(description=__doc__);p.add_argument('--work-dir',type=Path,required=True);p.add_argument('--apk',type=Path,required=True)
p.add_argument('--jdk',type=Path,default=discover_jdk(),help='JDK home (default JAVA_HOME or installed JDK)')
p.add_argument('--android-jar',type=Path,default=discover_android_jar(),help='API 23 android.jar (default SDK environment or user SDK)')
a=p.parse_args()
if a.jdk is None or not all((a.jdk.expanduser()/'bin'/tool).is_file() for tool in ('javac','java')):
    p.error('Set --jdk or JAVA_HOME to an existing JDK')
if a.android_jar is None or not a.android_jar.expanduser().is_file():
    p.error('Set --android-jar or FRAME_SDK_ROOT/ANDROID_SDK_ROOT/ANDROID_HOME to an API 23 SDK')
r=Path(__file__).resolve().parents[1];w=a.work_dir.resolve();w.mkdir(parents=True,exist_ok=True)
jdk=a.jdk.expanduser();jar=a.android_jar.expanduser()
prod=w/'production';host=w/'host';prod.mkdir(exist_ok=True);host.mkdir(exist_ok=True)
def run(args):subprocess.run([str(v) for v in args],check=True)
run([jdk/'bin/javac','-source','8','-target','8','-cp',jar,'-d',prod,*sorted((r/'updater/src').rglob('*.java')),r/'android/src/com/ian/frame/FrameUpdateGate.java'])
# Apache-2.0 AOSP Android 6.0.1_r21 JSON sources, retained from the review.
# Execute Android JSON semantics; the SDK android.jar is a compile-only stub.
run([jdk/'bin/javac','-source','8','-target','8','-cp',os.pathsep.join(map(str,(prod,jar))),'-d',host,*sorted((r/'tests/updater-json').rglob('*.java')),r/'tests/java/android/os/SystemClock.java',*sorted((r/'tests/updater').rglob('*.java'))])
shutil.rmtree(w/'fixtures',ignore_errors=True)
run([jdk/'bin/java','-cp',os.pathsep.join(map(str,(host,prod,jar))),'com.ian.frame.updater.UpdaterTest',w/'fixtures',a.apk.resolve()])

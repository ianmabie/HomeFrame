#!/usr/bin/env python3
"""Compile real production Android sources; run cache regressions with host framework shims."""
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


ROOT = Path(__file__).resolve().parents[1]
p = argparse.ArgumentParser(description=__doc__)
p.add_argument('--work-dir', type=Path, required=True, help='Authorized temporary test directory')
p.add_argument('--jdk', type=Path, default=discover_jdk(), help='JDK home (default JAVA_HOME or installed JDK)')
p.add_argument('--android-jar', type=Path, default=discover_android_jar(), help='API 23 android.jar (default SDK environment or user SDK)')
p.add_argument('--recipe-metadata', type=Path, help='Optional actual recipe manifest for portrait density tests')
p.add_argument('--library-metadata', type=Path, help='Optional actual credential-free library metadata fixture')
a = p.parse_args()
if a.jdk is None or not all((a.jdk.expanduser()/'bin'/tool).is_file() for tool in ('javac', 'java')):
    p.error('Set --jdk or JAVA_HOME to an existing JDK')
if a.android_jar is None or not a.android_jar.expanduser().is_file():
    p.error('Set --android-jar or FRAME_SDK_ROOT/ANDROID_SDK_ROOT/ANDROID_HOME to an API 23 SDK')
a.jdk = a.jdk.expanduser(); a.android_jar = a.android_jar.expanduser()
work = a.work_dir.resolve()
production = work/'production'; host = work/'host'; fixtures = work/'fixtures'
for directory in (production, host, fixtures): directory.mkdir(parents=True, exist_ok=True)
build_config = ROOT/'tests/java/com/ian/frame/BuildConfig.java'
javac = a.jdk/'bin/javac'; java = a.jdk/'bin/java'
def run(args): subprocess.run([str(x) for x in args], cwd=ROOT, check=True)
run([javac, '-source', '8', '-target', '8', '-classpath', a.android_jar, '-d', production,
     *sorted((ROOT/'android/src').rglob('*.java')), build_config])
run([javac, '-source', '8', '-target', '8', '-classpath', os.pathsep.join(map(str, (production, a.android_jar))),
     '-d', host, *sorted((ROOT/'tests/java').rglob('*.java'))])
classpath = os.pathsep.join(map(str, (host, production, a.android_jar)))
run([java, '-Djava.awt.headless=true', '-Djava.io.tmpdir=' + str(fixtures), '-classpath', classpath,
     'com.ian.frame.CookbookLogicTest'])
run([java, '-Djava.awt.headless=true', '-Djava.io.tmpdir=' + str(fixtures), '-classpath', classpath,
     'com.ian.frame.MainActivityCacheTest', fixtures])

if a.library_metadata:
    run([java, '-classpath', classpath, 'com.ian.frame.ActualLibraryTest', a.library_metadata.resolve()])

run([java, '-classpath', classpath, 'com.ian.frame.FrameSettingsTest'])
if a.recipe_metadata:
    run([java, '-Djava.awt.headless=true', '-classpath', classpath, 'com.ian.frame.RecipePagesTest', a.recipe_metadata.resolve()])

run([java, "-Djava.awt.headless=true", "-classpath", classpath, "com.ian.frame.PhotoRotationTest", fixtures])

if a.recipe_metadata:
    run([java, "-Djava.awt.headless=true", "-classpath", classpath, "com.ian.frame.ResponsiveRecipeTest", a.recipe_metadata.resolve()])

if a.recipe_metadata:
    run([java, "-Djava.awt.headless=true", "-classpath", classpath, "com.ian.frame.RecipeViewTest", a.recipe_metadata.resolve(), ROOT/"tests/verified-legacy-geometry.json"])

run([java, "-Djava.awt.headless=true", "-classpath", classpath, "com.ian.frame.PhotoScaleTest", fixtures])

run([java, "-Djava.awt.headless=true", "-classpath", classpath, "com.ian.frame.WeeklyCompactTest", ROOT/"tests/verified-legacy-geometry.json"])

run([java, "-Djava.awt.headless=true", "-classpath", classpath, "com.ian.frame.WeeklyLargePrintTest", ROOT/"tests/verified-legacy-geometry.json"])

run([java, "-Djava.awt.headless=true", "-classpath", classpath, "com.ian.frame.ClockReturnTest"])

# Cookbook review and owner-run deployment

Current source is **1.8 / code 9**. See [release usage and limits](RELEASE_1_8.md). This guide makes no owner deployment or access-state claim.

## Review prerequisites and recorded validation

The historical cookbook source review passed 54 root tests, 4 protocol tests, all 13 production-cache regressions and the navigation harness; an API 23 unsigned review APK build passed. Fifty recipes rendered in private test evidence; local HTTP import/readback verified 100 asset references with the weekly deck unchanged. These are host validation facts, not device acceptance.

Review the source, report, test evidence and caller-supplied catalog/images before deployment. Supply catalog JSON and photos through your own private paths outside Git. Validate/render into a new directory, review all 50 details/thumbnails and attribution, and correct overflow without dropping text or shrinking type. Weekly exact-content acceptance remains separate.

## Test on an unrestricted development shell

From the reviewed checkout in a shell allowed to write the scratch root, with rendering dependencies and the supplied JDK/SDK:

```sh
PYTHON=/absolute/path/to/python-with-Pillow-reportlab-PyMuPDF
SCRATCH=/path/to/writable/scratch
mkdir -p "$SCRATCH"
export TMPDIR="$SCRATCH"
"$PYTHON" -B -m unittest discover -p 'test_*.py'
"$PYTHON" -B -m unittest discover -s tools -p 'test_*.py'
"$PYTHON" -B tests/run_java_cache_tests.py \
  --work-dir "$SCRATCH" \
  --jdk /path/to/jdk17 \
  --android-jar /path/to/android-23/android.jar
```

The Java runner compiles real production Android sources against API 23, then runs them with host transport/framework shims. The four new cases pause real deck/cookbook sync before index save while a second Activity sharing the directory attempts real trim, and verify both commit and `onDestroy`/abort paths. Host bounds decoding uses ImageIO; Android device decoding/visual behavior still requires owner verification. See [the report](../COOKBOOK_IMPLEMENTATION_REPORT.md) for exact current versus parent results.

## Build and sign

Use the reviewed checkout and an authorized signing environment. Preserve the original signing identity and private configuration. Fill these placeholders for your installation:

```sh
REVIEWED_CHECKOUT=/path/to/reviewed-checkout
ORIGINAL_PROJECT=/path/to/original-project
cd "$REVIEWED_CHECKOUT"
export FRAME_SDK_ROOT=/path/to/android-sdk
# Also set JAVA_HOME to your JDK 17.
/usr/bin/python3 -B build.py \
  --config "$HOME/Library/Application Support/HermesFrame/data/config.json" \
  --keystore "$ORIGINAL_PROJECT/android/build/frame.keystore"
```

The default temporary SDK discovers its bundled JDK. For a durable SDK, also set `JAVA_HOME` to its JDK 17. Build output is `android/build/frame.apk`; `apksigner verify --verbose --print-certs` runs automatically. Compare its signer certificate SHA-256 with the previously verified original installed-build APK using the same SDK's `apksigner verify --print-certs`. If no trustworthy baseline/key is available, stop. Do not generate another key or uninstall the working app. Never commit the config, generated BuildConfig, keystore or APK containing the read token.

## Owner gateway update

Run as the gateway owner when deploying reviewed changes. Preserve existing private data/configuration.

```sh
cd "$REVIEWED_CHECKOUT"
/usr/bin/python3 -B deploy_gateway.py
/usr/bin/python3 -B ./framectl.py status
/usr/bin/python3 -B "$HOME/Library/Application Support/HermesFrame/framectl.py" cookbook
```

The deploy script copies `gateway.py`, `framectl.py`, `cookbook.py` and `cookbook_import.py`, including shared-client dependencies. It preserves an existing service data directory. Record the deck baseline before any import.

## Owner APK update and visual/offline verification

Read [WIRELESS_ACCESS.md](WIRELESS_ACCESS.md) and independently verify the current address, privileges and authorized transport before installation. With a correctly signed APK:

```sh
adb -s CURRENT_FRAME_IP:5555 install -r android/build/frame.apk
adb -s CURRENT_FRAME_IP:5555 shell am start -n com.ian.frame/.MainActivity
```

No uninstall, partition flashing or new signing key. Follow the documented original-package/HOME restoration and temporary-debugging cleanup. Retain the Original photos escape; verify it under owner supervision and restore custom HOME afterward as documented.

After content review and authorization, dry-run then apply the rendered `manifest.json` using the updated client (README). Check `/status` and owner-authenticated `/cookbook`; confirm cookbook revision, 50 entries and original deck revision. On the frame verify Photos contains the prior photos/clock, This Week contains only existing accepted weekly IDs, and Cookbook displays seven pages (last page two entries). Check filters, thumbnail readability, recipe choice, all ingredients/steps, credit/representative label, detail swipes and Library return. Simulate gateway loss by stopping only the owner gateway service temporarily; verify restart and all cached cookbook pages/details while offline, then restore the service. Do not change Wi-Fi/router settings for this test. Verify a fresh update resumes; report accepted, cached and visually verified separately.

Tests and rendering do not publish live content. Deployment and physical acceptance are separate operator responsibilities.

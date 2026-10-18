These six org.json sources are the Apache-2.0 AOSP Android 6.0.1_r21 implementation retained in the independent review's `api23-json-src/org/json` directory. Their copyright headers are preserved. Updater tests execute these sources rather than the unrelated lightweight cache-test JSON shim. Production APKs continue using Android's own org.json.

Upstream: https://android.googlesource.com/platform/libcore/+/android-6.0.1_r21/json/src/main/java/org/json/

Both raw decimal rejection and Android serialization of integral `5.0` as `5` are tested. Successful host execution is evidence of JSON semantics and Java policy/wiring only; it is not Android runtime, hardware, TLS trust or pinned-owner signing acceptance.

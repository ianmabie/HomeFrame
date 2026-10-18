# Wireless debugging and recovery on this PF1007L

Normal pushes use a configured gateway/client. Debugging is for APK updates and diagnostics. This guide makes no observation of an owner's device, address, router, package state or transport.

## Platform and prerequisites

Target platform: PF1007L / Allwinner A33 (`sun8i`), Android 6.0.1 / API 23. Vendor packages are `com.efercro.os.aimor` and `com.yhk.qeota`; custom package is `com.ian.frame`. Confirm model, firmware, installed packages and `su` availability for your device. Use current addressing; do not rely on historical IPs or a stable randomized Wi-Fi MAC.

## Re-enable temporary network ADB

This procedure uses the installed original software's vendor channel, as described in [the upstream AiMOR research](https://github.com/wesbos/photo-frame-dashboard/blob/main/docs/aimor-remote-root-shell.md) and [PF1007L network notes](https://github.com/wesbos/photo-frame-dashboard/blob/main/docs/pf1007l-20260410-network-adb.md).

1. Long-press **FRAME** in the custom app and choose **Original photos**. This enables AiMOR/updater and starts AiMOR; it must be running to establish its vendor connection.
2. Confirm the frame's current private IP and this Mac's LAN address. The content gateway uses port 8765; the debug listener uses port **7806**, not 8765.
3. Start the narrowly scoped helper, supplying the current frame IP:

   ```sh
   /usr/bin/python3 -B tools/frame_adb_listener.py --frame-ip CURRENT_FRAME_IP --bind YOUR_MAC_LAN_IP --seconds 300
   ```

   It rejects other source IPs, waits for AiMOR login command 110009, and sends one runtime command: `setprop service.adb.tcp.port 5555; stop adbd; start adbd`. It responds to empty 101 heartbeats and exits after transmission. It does not decode/log login payloads or modify firmware.
4. Temporarily make the frame resolve **`imsconnect.efercro.com`** to the Mac's LAN IP. A router-wide override affects other clients resolving that hostname while it exists; keep it brief. Record any pre-existing DNS entry so it can be restored. Authenticate normally to the owner's router; credentials are not in this repo.
5. Reconnect the frame's Wi-Fi so it opens a new vendor session against the listener. Confirm the current device identity before reconnecting it.
6. Watch for `runtime_adb_command_sent`, then independently verify using your verified Android platform-tools binary:

   ```sh
   adb connect CURRENT_FRAME_IP:5555
   adb -s CURRENT_FRAME_IP:5555 shell id
   ```

   Sending the vendor command alone is not evidence that ADB worked. If refused, check AiMOR is actually running, current IP, DNS, router/client isolation, and Mac listener reachability.
7. Immediately remove the temporary DNS record or restore the exact previous entry. Confirm normal DNS resolution and stop the listener.
8. While root ADB is enabled, restrict inbound port 5555 to this Mac's actual address. Use a narrowly scoped runtime policy appropriate for your environment, including IPv6. Inspect current rules before changing them; avoid duplicate or unrelated firewall changes.

The helper defaults to loopback and requires explicit private frame/bind addresses for real use. `--dry-run` creates a packet without network contact. Its protocol/peer tests run from the repository test commands.

## Install an updated APK and return to custom HOME

Keep the existing local signing key and read token before building. With independently verified ADB:

```sh
adb -s CURRENT_FRAME_IP:5555 install -r android/build/frame.apk
adb -s CURRENT_FRAME_IP:5555 shell am start -n com.ian.frame/.MainActivity
```

Use `su` or the verified root shell to disable `com.efercro.os.aimor` and `com.yhk.qeota` again so the custom app is the sole HOME. Check current shell privileges before any `pm disable` operation. Confirm the app works, Original photos still restores access, and package state is persisted before reboot. Opening Original photos re-enables the original packages, so switching HOME back is necessary after that test.

An existing-key `install -r` preserves app-private state/settings. A signature mismatch means the wrong key was used; copy the original key rather than uninstalling the working application.

## Restore original photos

Use the app's **Original photos** button, or, if ADB is active and root verified:

```sh
adb -s CURRENT_FRAME_IP:5555 shell pm enable com.efercro.os.aimor
adb -s CURRENT_FRAME_IP:5555 shell pm enable com.yhk.qeota
```

Launch AiMOR using the launch intent/package launcher, or reboot after verifying its enabled state. Uninstalling `com.ian.frame` is optional and deletes its cached content/settings; only do so when the user wants a full return to stock app behavior.

## Private backups and cleanup

Keep any partition backups and manifests outside the public source. Limited partition backups are not a complete device image. Verify backup integrity and model-specific recovery requirements independently. After authorized work, restore temporary DNS changes, stop the listener, close temporary debugging, and verify HOME/polling/rendering as applicable. This guide does not assert that any of those actions has occurred.

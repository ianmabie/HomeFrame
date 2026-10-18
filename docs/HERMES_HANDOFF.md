# Hermes handoff

Frame source **1.8 / code 9** combines display Auto/Lock/manual rotation, separate per-photo rotation and Fit/Fill, native adaptive Cookbook text, and complete Meal Plan layout with explicit large-print tile navigation. See [release usage and limits](RELEASE_1_8.md) and [public build notes](SHELL_E_OPERATOR.md). This document makes no deployment claim.

Repository: https://github.com/ianmabie/frameBot

## Configure an installation

Configure your own gateway/client before use. Preserve private app data and the existing signing identity for updates. Blank-token update builds retain device-private read preferences. Updater activation remains compiled OFF. Installation, reboot, rendering and transport checks are independent operator responsibilities.

Use [COOKBOOK_DEPLOYMENT.md](COOKBOOK_DEPLOYMENT.md) for generic review steps and [the implementation report](../COOKBOOK_IMPLEMENTATION_REPORT.md) for historical host validation facts. No runtime catalog, personal images or credentials are included.

## Push content

From a configured clone:

```sh
python3 -B framectl.py --url http://GATEWAY_HOST:8765 status
python3 -B framectl.py --url http://GATEWAY_HOST:8765 text "Title" "Body" --id hermes
```

Token-free LAN mode requires explicit source-CIDR configuration; otherwise use the authenticated client in its configured local service context. Deletion additionally requires loopback and the owner or granted delete-only credential. See [LAN_PUSH.md](LAN_PUSH.md). Do not infer an existing grant, running service or reachable device from this guide.

Recommended agent tool contract:

```text
frame_text(title, body, id='hermes', focus=true)
  -> framectl.py text TITLE BODY --id ID [--no-focus]
frame_image(absolute_file_path, id='image', title='', focus=true)
  -> framectl.py image PATH --id ID --title TITLE [--no-focus]
frame_card(payload_json)
  -> framectl.py json -
frame_status()
  -> framectl.py status
frame_remove(id)
  -> framectl.py remove ID
```

Use argv arrays and stdin rather than shell interpolation. Pass file paths as separate arguments, check process status and parse JSON. Reuse card IDs, use `--no-focus` for background refreshes, and keep credentials out of prompts and results. A successful push confirms persistence; status confirms polling, not physical rendering.

## Accepted weekly content

Render caller-supplied sources with `render_cards.py`, then use the dry-run-first `approved_week.py` workflow in [README](../README.md#rendered-previews-and-accepted-weekly-replacement). Weekly apply requires the owner's acceptance of the exact manifest/images, the fixed acceptance identity required by the reviewed publisher, matching week/digest, and a nonempty `source_message` citing that accepting conversation. Cookbook selection/import does not approve a weekly menu.

Select an authorized SSH destination using `--host REQUIRED_ACCOUNT@REMOTE_HOST`; the account must satisfy the publisher's validation. Its shared client path is defined in the publisher. Optional `--identity-file /private/path/ssh-identity` passes a path to SSH without the publisher reading it. Configure these for your installation.

Use stable `dinner-week` and `recipe-mon..sun` IDs with `focus:false`. Upload all new cards before removing only prior ledger-managed IDs absent this week. First successful approved publication also removes exactly `sample-recipe-1..3`; photos, clock and unrelated IDs are preserved. Keep the private ledger across weeks and allow one publisher at a time. Partial failure stops for manual reconciliation. Publication is not atomic. A successful publication without a verified later poll exits 2; check status rather than resending.

## Recovery and acceptance

See [WIRELESS_ACCESS.md](WIRELESS_ACCESS.md) for generic model-specific debugging and Original photos recovery instructions. Check actual addresses, package state, privileges, HOME selection and temporary transport cleanup independently. Private device/deployment history and owner filesystem locations are intentionally absent from this public handoff.

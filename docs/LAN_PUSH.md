# Optional LAN pushes

The gateway can admit token-free `POST /push` and `GET /status` from explicitly configured source CIDRs and loopback. This guide describes configuration, not an existing owner's network or grants. Replace `GATEWAY_HOST`, `LAN_CIDR` and `PROFILE_NAME` with your own values.

## Client use

```sh
python3 -B framectl.py --url http://GATEWAY_HOST:8765 status
python3 -B framectl.py --url http://GATEWAY_HOST:8765 text "Hello" "From another device"
curl --noproxy '*' --fail-with-body http://GATEWAY_HOST:8765/push \
  -H 'Content-Type: application/json' \
  --data '{"card":{"id":"hermes","type":"text","title":"Hello","body":"Sent over Wi-Fi"},"focus":true}'
```

Images use the image CLI or a PNG/JPEG/WebP data URI. Reusing an ID replaces a card; new IDs append cards up to the 20-card limit. Use `focus:false` or `--no-focus` for background updates. A push acknowledgement does not prove rendering.

## Access and service configuration

Example additional fields in private `data/config.json`:

```json
{
  "public_push": true,
  "public_push_networks": ["127.0.0.0/8", "LAN_CIDR"]
}
```

`LAN_CIDR` is an obvious placeholder and must be replaced with a valid operator-selected subnet before use. Preserve existing `port`, `frame_url`, `read_token` and `push_token`. Restart the configured gateway after changes. Set `public_push:false` to revoke open push mode; no APK rebuild or token rotation is required for that configuration change.

- Admission uses the socket source IP, not forwarded headers.
- Any admitted device can add or overwrite cards; this mode has no per-device identity/content ownership.
- Frame reads of `/state` and `/media` retain read-token authentication.
- `DELETE /cards/ID` requires loopback plus an owner or separately granted delete-only token. The clock is protected.
- Other routed subnets are not automatically admitted. The gateway must remain running for new content.

## Optional profile deletion grants

From the source checkout, as the gateway owner:

```sh
python3 -B grant_delete.py PROFILE_NAME
# To revoke instead:
python3 -B grant_delete.py PROFILE_NAME --revoke
python3 -B deploy_gateway.py
```

The grant script preserves configuration, stores a scoped credential and applies a named-user ACL without sudo. The shared client resolves a credential for the current local profile only on literal loopback. Use that client in its configured service context to remove a confirmed card ID; a grant does not authorize reads of saved media or owner files. Keep runtime credentials outside Git and tool output. No grant or deployment is implied by this guide.

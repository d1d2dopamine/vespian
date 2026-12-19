# Local Sleep Bridge (`vespian-sleep-v1`)

Vespian can optionally share verified local sleep records and receive coarse daily
screen-activity anchors from other local-first Android apps on the same device,
without cloud servers, accounts, or exposing encrypted credentials.

The bridge is **disabled by default (fail-closed)**. Until the user explicitly
enables it in **Settings → Backup & local bridge**, the provider refuses all
queries and writes.

## Privacy boundaries

- Never exposes Telegram bot tokens, `Secrets`, encrypted preferences, or raw
  SQLite files.
- Bridge state (`local_bridge_enabled`) and optional screen-activity signals are
  stored in Room `meta` (excluded from Android Auto Backup by Stage 4 rules).
- Both apps remain completely independent: if no peer app is installed, Vespian
  works identically with zero overhead.

## Transport 1 — Versioned JSON file (SAF)

Any local tool can read or import a UTF-8 JSON document conforming to
`schema = "vespian-sleep-v1"`.

## Transport 2 — On-device `ContentProvider`

- **Authority:** `dev.vespian.bridge`
- **Read URI:** `content://dev.vespian.bridge/v1/sleep`
- **Read permission:** `dev.vespian.permission.READ_SLEEP_BRIDGE`
- **Write permission:** `dev.vespian.permission.WRITE_SLEEP_BRIDGE`

### `query("content://dev.vespian.bridge/v1/sleep")`

Returns a single-row cursor with columns:
- `schema` (`TEXT`): `"vespian-sleep-v1"`
- `payload_json` (`TEXT`): UTF-8 JSON document (see schema below)
- `generated_at_ms` (`INTEGER`): UTC epoch milliseconds

Returns `null` if the local bridge is disabled by the user.

### JSON Schema: `vespian-sleep-v1`

```json
{
  "schema": "vespian-sleep-v1",
  "schema_version": 1,
  "app_version": "0.1.x",
  "generated_at_ms": 1766100000000,
  "time_zone": "UTC+05:00",
  "nights": [
    {
      "date_key": "2026-12-19",
      "sleep_start_ms": 1766091600000,
      "sleep_end_ms": 1766118600000,
      "minutes_asleep": 430,
      "minutes_deep": 95,
      "minutes_rem": 102,
      "minutes_awake": 20,
      "hr_min": 52,
      "hr_min_at_ms": 1766102400000,
      "hr_mean": 60,
      "spo2_mean": 97.4,
      "source": "mi"
    }
  ],
  "naps": [
    {
      "start_ms": 1766142000000,
      "end_ms": 1766145600000,
      "minutes": 60,
      "source": "mi"
    }
  ],
  "forecast": {
    "computed_at_ms": 1766120000000,
    "nights_used": 14,
    "onset_low_hour": 1.25,
    "onset_median_hour": 2.1,
    "onset_high_hour": 3.05,
    "wake_median_hour": 9.8,
    "drift_per_day_hours": 0.12
  }
}
```

### Optional inbound signal: `call("ingest_screen_signals", payloadJson, null)`

Allows a trusted local telemetry app to submit coarse daily screen-off /
first-wake timestamps as an auxiliary non-destructive signal stored under
`meta.bridge_screen_signals_v1`:

```json
{
  "schema": "screen-activity-v1",
  "days": [
    {
      "date_key": "2026-12-19",
      "last_screen_off_ms": 1766091000000,
      "first_screen_on_ms": 1766119000000,
      "night_checks": 1
    }
  ]
}
```

Returns a `Bundle` with `ok = true` and `stored_days = N`, or `ok = false` when
the bridge is disabled or the payload fails schema validation.

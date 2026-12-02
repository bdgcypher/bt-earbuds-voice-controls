# ebc v0.0.2 — wake word fix, mic choice

Fixes found by testing v0.0.1 on a phone.

## The bug

Every command was logged as `heard "next track" — no wake word` and never ran. Cause: the recognizer
was given **both** the bare phrase and the wake-prefixed phrase in its grammar, and a constrained
decoder reliably picks the shorter path — so "computer next track" came back as "next track", which
the wake-word gate then rejected. Nothing ever reached the media layer.

Now the grammar is generated from the setting:

- wake required → **only** `"computer <phrase>"` / `"hey computer <phrase>"` entries.
- wake off → only the bare phrases.

`[unk]` filler is filtered out of the log, and the wake-word entries are no longer standalone, which
also stops nonsense transcripts like `"computer hey computer"`.

## New: mic source toggle

The **mic** button switches between:

- **earbud** (default) — the buds' mic. Clear pickup, but on a Classic SCO route every sound drops to
  call quality for as long as the listener runs.
- **device** — the phone's mic, leaving the earbud route untouched so music keeps its quality.

Tap **mic**, then restart the listener. The header shows which one is active.

Also: the app now says up front when notification access is missing, since that limits transport to
blind media keys and breaks "what's playing".

## Confirmed on a HUAWEI FreeClip 2

The route probe reported `BLUETOOTH_SCO` (Classic) rather than `BLE_HEADSET` (LE Audio), and music
quality dropped exactly as predicted. If you want LE Audio, the phone's LE Audio toggle has to be on
and the pairing has to actually negotiate it — until then "device" mic is the honest choice for
listening with music.

## Still not in this build

"Play <song>", EQ, a real keyword spotter (the wake word is still grammar-constrained ASR), desktop
client.

# ebc v0.0.1 — first test build

Android only, sideload, debug-signed. Always-listening voice control for whatever media is currently
playing. Offline: no accounts, no cloud speech, no analytics.

## Install

1. Download `ebc-v0.0.1-debug.apk` (39 MB — it carries Vosk's native library for all four ABIs).
2. `adb install -r ebc-v0.0.1-debug.apk`, or copy it to the phone and open it (allow "install unknown
   apps" for your file manager).
3. Accept the microphone / bluetooth / notification prompts.
4. Tap **grant** → enable *ebc* under notification access. Without this the app still works, but
   through blind media keys: no player name, no metadata, no "what's playing".
5. Connect the earbuds, start music in your usual player, tap **start**.
6. Say **"computer next track"**.

First `start` downloads the 41 MB speech model once (internet needed once, then it is offline
forever). To skip the download:
`adb push vosk-model-small-en-us-0.15 /data/data/dev.ebc/files/`

## Commands

Transport: play, pause, stop, next, previous, play/pause.
Volume: up, down, mute, "volume 30 percent".
Seek: forward/rewind seconds, "start over".
Status: "what's playing".

Every phrase needs the wake word **"computer"** (or "hey computer") unless you toggle **wake** off.
Adding phrases means editing `spec/phrases.toml` — no code change.

## What to look at while testing

The app's own terminal log is the point. The header shows the live route:

- `BLE_HEADSET` — LE Audio: music keeps its quality while the mic is open.
- `BLUETOOTH_SCO` — Classic call profile: music drops to call quality while listening, and the log
  says so. This is the single most important thing to report.

Also worth noting: phrases it mishears (logged as `heard "…" — no command`), phrases it refuses as
ambiguous, battery drain, and whether playback pauses when the mic route opens.

## Not in this build

- "Play <song/artist>" — transport, volume, seek and status only.
- EQ of any kind.
- A real keyword spotter: the wake word is grammar-constrained ASR, so it costs more battery than a
  dedicated KWS would, and may false-trigger on podcasts. sherpa-onnx is the intended replacement.
- Desktop (Linux) client.

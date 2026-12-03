# WhisperControl v0.0.6 — new name, new icon, a quieter home screen

The app is now **WhisperControl** (short **WC**), with an adaptive launcher icon: a white dot-matrix
WC on black, including a monochrome layer for themed icons.

## The app is now two screens

**Home** is only what you need in your ear:

- the connected earbuds' name,
- a big dot-matrix status word — `LISTENING` or `IDLE`,
- one capsule button that starts and stops the listener.

**Settings** (the pill in the top right, or hold the notification) holds everything that used to
crowd the home screen unchanged:

- status table: listening, audio route, mic, notification access, last command/heard,
- `prev` / `next` / `vol-` / `vol+` / `status` to fire actions directly and test the media backend,
- `grant` (notification access) and `route` (probe the current mic route),
- `wake` (on/off) and `mic` (earbud/device) toggles,
- the live terminal log, with `clear`.

Nothing about recognition, the grammar, or the media backend changed in this build.

## Install

Same package id (`dev.ebc`), so this updates over v0.0.5 in place — settings and the downloaded
speech model survive.

```sh
adb install -r whispercontrol-v0.0.6-debug.apk
```

Then: open it, allow the microphone prompt, tap **start listening**. If you never granted
notification access, **settings → grant**.

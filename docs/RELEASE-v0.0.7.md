# WhisperControl v0.0.7 — the microphone is no longer ours alone

Galaxy Buds recognise their commands on the bud itself, so the phone never opens a microphone: the
music never drops to call quality and Gemini, calls and recorders keep working. We cannot copy that
on off-the-shelf buds (the whole "why" is in
[docs/VOICE-COMMANDS.md](VOICE-COMMANDS.md)), but we can stop being the app that holds the
microphone hostage.

## What changed

- **It steps aside.** A new `MicShare` watch listens to Android's recording callbacks. The moment
  another app records or a call starts, the listener stops recording, **releases the latched
  Bluetooth route** — so music returns to A2DP instead of staying in phone-call quality — and waits.
  When the microphone is free it takes the route back and resumes.
- **It stays out of a call's way.** While a call is running the audio route belongs to the call, so
  the listener drops its recorder but does not touch routing — no chance of pulling call audio off
  the buds. Only another app makes it release the route.
- **The buds' mic actually gets used.** A Bluetooth headset microphone is only delivered to the
  `VOICE_COMMUNICATION` source; `VOICE_RECOGNITION` is served from the phone without an error.
  Earbud mode now asks for `VOICE_COMMUNICATION` and opts out of capture privacy
  (`setPrivacySensitive(false)`), so the app can never be the one that silences your assistant.
  Device mode keeps `VOICE_RECOGNITION` and still never touches the buds.
- **Settings shows who has the mic.** New `sharing` row: `OURS ALONE`, `ANOTHER APP` or `A CALL`,
  in red while something else owns the input. The log prints
  `another app has the mic — stepped aside` and `mic free again — listening`.

## What to expect

- On a **classic SCO** route the music still turns into phone-call audio while listening — that is
  the profile, not the app. With four taps you can now get it back: settings → `mic` → `device`.
- On **LE Audio** (`route: BLE_HEADSET`) you keep full-quality music while the mic is open.
- When you start Gemini or take a call, the listener goes quiet on purpose. It comes back on its
  own a moment after the other app is done.

## Install

Same package id (`dev.ebc`), so this updates over v0.0.6 in place — settings and the downloaded
speech model survive.

```sh
adb install -r whispercontrol-v0.0.7-debug.apk
```

Nothing about the grammar, the media backend, or the two screens changed in this build.

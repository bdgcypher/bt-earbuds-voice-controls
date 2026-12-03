# WhisperControl (WC) — Android MVP

Always-listening voice control for whatever media is currently playing. Say **"next track"**,
**"pause media"**, **"volume up"**, **"forward thirty seconds"**, **"what's playing"** — no wake word by
default, all offline, all on device.

Everything the app does shows up in its own terminal log, so a wrong guess is visible rather than
mysterious.

## Build & install

```sh
cd android
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Needs JDK 17 and Android SDK 34 (`ANDROID_HOME` set). No AndroidX, no Compose — the APK is a
framework-views app with Vosk's native library, ~40 MB debug because it carries all four ABIs
(an arm64-only release build is roughly a third of that).

## First run

1. Accept the microphone / bluetooth / notification prompts.
2. Tap **settings** (top right) → **grant** → enable *WhisperControl* under notification access.
   Without it the app can only send blind media keys: no player name, no metadata, no "what's
   playing". With it, commands target the active `MediaSession` properly.
3. Connect the earbuds, start music, tap **start listening**. The first start downloads the 41 MB
   speech model once (offline afterwards). For an offline install:
   `adb push vosk-model-small-en-us-0.15 /data/data/dev.ebc/files/`
4. Say **"next track"**.

The home screen shows the earbud name and the dot-matrix state word (`LISTENING` / `IDLE`). The
settings page shows the live route. `BLE_HEADSET` means LE Audio — music keeps its quality while the mic
is open. `BLUETOOTH_SCO` means the Classic call profile, and the log says so explicitly, because that
mode makes music sound like a phone call for as long as the mic is held.

The listener also gets out of the way: the moment another app records or a call starts it stops
recording and **releases the Bluetooth route**, so the music returns to full quality while that app
has the microphone, and it resumes by itself afterwards. The `sharing` row shows the current owner
(`OURS ALONE`, `ANOTHER APP`, `A CALL`). Why this cannot be done the way Galaxy Buds do it —
recognition on the bud, the phone never opening a microphone — is in
[docs/VOICE-COMMANDS.md](../docs/VOICE-COMMANDS.md).

## Controls

Home screen: **start listening** / **stop listening** (one toggle) and the **settings** pill.

Settings page:

| Button | Does |
|---|---|
| wake | Toggle whether the wake word is required. Off = any matching phrase acts |
| mic | Earbud mic or phone mic |
| prev / next / vol- / vol+ / status | Fire the action directly, no speech — for testing the media backend |
| grant | Notification-access settings |
| route | Probe which mic route the buds expose right now |
| clear | Clear the log |

## What it does

- Transport: play, pause, stop, next, previous, play/pause toggle.
- Volume: up/down, mute, "volume 30 percent".
- Seek: forward/rewind by seconds, "start over".
- Status: "what's playing" reads title/artist/player from the active session.
- Grammar is data: `spec/phrases.toml` at the repo root is compiled into the APK as an asset.
  Adding a phrase means editing that file — no code change.
- Matching rejects ambiguity on purpose (`Matcher`, 9 unit tests in `app/src/test`): exact phrase
  1.00, `{n}` template 0.97, phrase contained in the utterance 0.90, otherwise token/edit similarity,
  and anything within 0.05 of a *different* action is dropped rather than guessed.

## Limits, honestly

- **Not the final speech stack.** Vosk's small English model is fast and offline but its accuracy
  drops with music in the background; wake word detection is just grammar-constrained ASR, not a
  dedicated keyword spotter. It costs more battery than a KWS gate would. sherpa-onnx remains the
  target (see `docs/PLAN.md` §4) once its Android artifact situation is sorted.
- **No "play <song>"**. Transport, volume, seek, status only — searching a library needs per-player
  APIs.
- **No EQ**. Deliberate: Android per-session `AudioEffect` works for some players and silently not
  others; the real EQ story is PipeWire on Linux.
- **No wake word by default**, so a stray "play" or "back" in a podcast can fire a command. Only an
  exact or number-template match counts in that mode; a phrase merely contained in a sentence is
  ignored. The `wake` capsule turns the requirement on and then demands `media` / `audio` in front of
  every phrase. The phrase list lives in `spec/phrases.toml`.
- **Battery**: the service holds a microphone foreground service with a persistent notification, which
  Android 14 requires. Expect it in the battery stats.
- **Volume**: `STREAM_MUSIC` volume is mirrored to the buds over AVRCP absolute volume *if the buds
  support it*; on buds that don't, phone and bud volume are independent.

## Layout

```
app/src/main/java/dev/ebc/
  core/      Grammar parser, matcher, normalisation — no Android imports, unit-tested on the JVM
  media/     SessionWatcher (notification listener) + MediaBackend (transport/volume/seek)
  voice/     VoiceService (foreground service, AudioRecord, Vosk), route probe, model fetch
  ui/        MainActivity (home: device + state + toggle), SettingsActivity (diagnostics + log)
```

The launcher icon is a vector dot-matrix WC (`res/drawable/ic_launcher_foreground.xml`, adaptive in
`res/mipmap-anydpi-v26`), so it stays crisp at every density and still works as a themed monochrome
icon.

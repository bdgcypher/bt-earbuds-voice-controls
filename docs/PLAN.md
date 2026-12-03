# Earbud Voice Controls — plan

Name: **WhisperControl** (`WC`) — package id stays `dev.ebc` for upgrades. Sideloaded tool, no store,
no accounts, no network.

Goal: always-listening voice control of whatever media is currently playing, on the device the
earbuds are connected to. Commands: transport, volume, seek, "what's playing".

---

## 1. Verdict

Viable on Android and Linux. Both can send transport commands to *other* apps' media playback
without root, and both have a workable offline speech pipeline. The parts that looked impossible
are the parts we agreed to drop (vendor EQ, "play <song>" search, iOS/macOS).

| Target | Send transport to other apps | Status in this plan |
|---|---|---|
| Android | `NotificationListenerService` → `MediaSessionManager.getActiveSessions()` → `MediaController.getTransportControls()`; blind fallback `AudioManager.dispatchMediaKeyEvent()` | **Primary.** Must work. |
| Arch Linux | MPRIS over D-Bus (`org.mpris.MediaPlayer2.*`) | **Second.** Cleanest platform. |
| Windows | `GlobalSystemMediaTransportControlsSessionManager` (Win10 1809+), works unpackaged, no admin | Later, cheap once the desktop core exists. |
| macOS | Private `MediaRemote`; reads gated since 15.4, needs the `perl` shim | Dropped. |
| iOS | No cross-app transport control exists. | Dropped, not "hard" — impossible. |
| Web app | Browser cannot command another app's playback and cannot hold the mic in the background. | Dropped. A webview would only ever be a UI skin inside a native shell. |

## 2. Decisions locked

- Personal tool, sideload only (APK + AUR). No store review, no privacy policy, no analytics.
- Android is the must-have. Linux is second. Windows later. macOS/iOS out.
- **Always listening**, no button press to start. (The earbuds' own gestures stay untouched.)
- Scope = transport + volume + seek + status. No library search, no app launching, no EQ.
- Target = whatever media is *currently active*; never a hardcoded app.
- Mic = the earbuds', not the device's — subject to the LE Audio route check in §3. On a Classic-only
  device the app refuses the mic route rather than degrading the music.

## 3. The one unresolved physics problem

This is the risk the whole project rests on, so state it plainly.

Bluetooth Classic gives one profile at a time: A2DP (stereo music, no mic) or HFP/SCO (mic, mono
8–16 kHz, "phone call" sound for everything). Asking Android for a Bluetooth mic forces HFP and
suspends the A2DP stream, so a *continuously* open earbud microphone means your music permanently
sounds like a phone call, with a 0.4–2 s switch cost on every transition.

Two escape hatches, both real:

1. **LE Audio (LC3).** Unlike Classic, LE Audio can carry capture and playback at once: Android's
   docs say headsets "can maintain high output audio quality when using microphones… input and
   output sampling can reach 32 kHz". Windows 11 shipped the same thing in 2025.
2. **A vendor microphone channel that never opens SCO.** The only no-root way seen in the wild:
   LibrePods reads AirPods microphone audio off its own L2CAP socket while A2DP keeps streaming,
   because the audio framework is never asked for a Bluetooth microphone. It needs the vendor
   protocol reverse-engineered; Huawei's lives inside the HarmonyOS / Audio Connect stack. Not a
   path for us. Being "the only app capturing" does *not* help — the profile switch belongs to the
   link, not to app ownership.

### BLE is not LE Audio

Every modern bud supports BLE — that is the link the vendor app talks over. LE Audio is a
different thing: the LC3 codec, isochronous channels, and the TMAP/PBP profiles, needing a BT 5.2+
radio at *both* ends plus a phone-side stack that actually enables it. So "all my earbuds support
BLE" is true and does not settle the question. Checked against the published specs:

| Device | BT | Codecs | LE Audio? |
|---|---|---|---|
| Galaxy Buds 3 | 5.4, profiles include TMAP + PBP | AAC, SBC, SSC | **Yes** — Samsung's own spec sheet lists it. Caveat: Samsung is silent on LC3 (SSC may be the codec actually in use), and users report the LE Audio toggle vanishing after One UI 8 / Android 16, silently reverting to SSC. |
| Huawei FreeClip 2 | 6.0 | SBC, AAC, L2HC | **No.** Huawei's own spec sheet lists SBC/AAC/L2HC only, and reviews confirm no LC3 and no LE Audio. The pair always negotiates Classic, so its mic always costs music quality. |
| Tribit QuietPlus 50 | 5.0 (QCC3003) | SBC, AAC | **No.** Classic-only ROM chip from 2020 — no LC3, no isochronous channels. And it is over-ear, not an earbud. |

So: do not assume, **probe**. The app decides at runtime and shows which route it got, because a
spec sheet and the negotiated route disagree more often than you would like:

- `BluetoothAdapter.isLeAudioSupported()` — does this phone's hardware do LE Audio at all.
- `AudioDeviceInfo.TYPE_BLE_HEADSET` present in `availableCommunicationDevices` — are *these* buds
  on an LE Audio route right now.
- else `TYPE_BLUETOOTH_SCO` — Classic, and the mic route will cost audio quality.
- `AudioRecord.getRoutedDevice()` after opening — what we actually got, not what we asked for.
  Android will record from the phone mic and report no error.

Config that follows from it:

```toml
[mic]
source = "earbud"          # earbud | device
require_le_audio = false   # true: never open a Classic SCO route, so music never degrades —
                           # voice control simply stays off while the Tribit is connected
fallback = "device"        # what to do when source = "earbud" and the route is Classic
```

The UI shows the live route (`route: BLE_HEADSET · stereo · 32 kHz` vs
`route: SCO · mono · 16 kHz · music degraded`) so a wrong assumption is visible instead of
mysterious.

What is still unknown and **must be measured before writing the app**: whether an always-open mic
route (a) genuinely keeps other apps' music playing to the buds at good quality, and (b) doesn't
pause/duck that music, and (c) leaves `dispatchMediaKeyEvent` able to control it while the audio
mode is `MODE_IN_COMMUNICATION`. That is Milestone 0.

Fallback if it fails: mic source becomes a config value — `earbud` (default) or `device`. The
device mic hears you worse with music in your ears, but costs zero audio quality, and the rest of
the app is unchanged. Nothing else in the plan depends on which one wins.

Second-order risk, also Milestone 0: with the mic on the buds and music in them, the recognizer
listens to your music all day. False-trigger rate at 70 % volume is the make-or-break number, and
it decides whether we use keyword spotting (cheap gate) or full streaming ASR.

## 4. Stack

**Two native apps, one shared spec.** Not one cross-platform framework.

- Android: **Kotlin + Compose**, terminal-styled. Ships first, and it is 90 % native concerns
  (foreground service, notification listener, audio routing, battery).
- Desktop: **Rust**, one crate that compiles for Linux and Windows, ratatui TUI, AUR PKGBUILD.

Rejected, with reasons:

- **Tauri 2** (Rust + webview, Android support stable since 2024): it would save only the UI code,
  and the Android UI is the easy part. The hard parts — FGS, notification listener, `AudioRecord`
  routing — stay Kotlin in a Tauri plugin, so we'd add a webview, an IPC layer and a `cargo-ndk`
  build on top of the platform where failure costs most.
- **Flutter / Compose Multiplatform**: same story — platform channels anyway — plus a second
  runtime to debug against Android's audio stack.
- **One language everywhere (Kotlin/JVM on desktop)**: tempting, but MPRIS needs `dbus-java` and
  Windows needs WinRT through JNA, both markedly worse than `zbus` and the `windows` crate.

The shared artifact is therefore **data + tests, not code**: one `phrases.toml` grammar, one
`phrases.cases.yaml` corpus, and both implementations must pass the corpus. The grammar is ~200
lines in each language; duplicating it is cheaper than a foreign-function bridge.

Speech: **sherpa-onnx** for everything — open-vocabulary keyword spotting (3 M params, keywords
set in config, no retraining), streaming Zipformer ASR, and Silero VAD. One offline dependency,
official JNI/Kotlin package for Android and a maintained crate for Rust. Models total ~40–80 MB,
loaded from app assets / `~/.local/share/ebc/models`.

**MVP deviation (v0.1, deliberate):** sherpa-onnx has no official Android artifact on Maven Central
(only a third-party wrapper), so the MVP uses **Vosk** — `com.alphacephei:vosk-android` from Maven
Central, AAR 12 MB, JNA-only dependency — with the 41 MB `vosk-model-small-en-us-0.15` fetched once
on first run and constrained to the command grammar. The Android UI is framework views rather than
Compose, and the app has no AndroidX at all: a terminal is text, so the APK stays ~100 KB and the
build stays fast. The recognizer is confined to `VoiceService` and media control to `MediaBackend`,
so swapping in sherpa-onnx later is a file, not a rewrite.

## 5. Layout

```
docs/PLAN.md
spec/phrases.toml          # shared command grammar (data)
spec/phrases.cases.yaml    # phrase -> expected action corpus, both apps test against it
android/                   # Kotlin + Compose, applicationId dev.ebc
  app/src/main/kotlin/dev/ebc/
    ui/                    # terminal-styled Compose: log pane, transcript, now-playing
    voice/                 # AudioRecord + route priming, KWS, VAD, ASR, matcher
    media/                 # NotificationListener, MediaController, key-event fallback
    service/               # foreground service (type microphone), boot/autostart
desktop/                   # Rust workspace
  crates/ebc-core/         # grammar, matcher, config, action enum
  crates/ebc-media/        # trait MediaBackend + linux (zbus/MPRIS) + windows (SMTC)
  crates/ebc-voice/        # capture (cpal), sherpa-onnx KWS/VAD/ASR
  crates/ebc-tui/          # ratatui dashboard, the `ebc` binary
```

## 6. Grammar

Declarative, so both apps read the same file and adding a phrase never means changing code.

```toml
[wake]
# Optional; off by default. When on, one of these has to lead the phrase.
keywords = ["media", "audio"]

[[command]]
id = "next"
phrases = ["next", "next track", "next song", "skip", "skip this one", "skip track"]
action = { type = "next" }

[[command]]
id = "prev"
phrases = ["previous", "previous track", "back", "go back", "last song"]
action = { type = "previous" }

[[command]]
id = "pause"
phrases = ["pause", "pause music", "stop music", "stop", "shut up"]
action = { type = "pause" }

[[command]]
id = "resume"
phrases = ["play", "play music", "resume", "continue", "keep going"]
action = { type = "play" }

[[command]]
id = "toggle"
phrases = ["play pause", "toggle"]
action = { type = "play_pause" }

[[command]]
id = "volume"
phrases = ["volume up", "louder", "turn it up", "volume down", "quieter", "turn it down",
           "mute", "unmute", "volume {n} percent", "set volume to {n}"]
action = { type = "volume" }

[[command]]
id = "seek"
phrases = ["rewind", "go back {n} seconds", "forward", "skip ahead {n} seconds",
           "restart", "start over"]
action = { type = "seek" }

[[command]]
id = "status"
phrases = ["what's playing", "what is this", "what song is this", "now playing"]
action = { type = "status" }
```

Matching rules (same algorithm both apps, this is what the corpus tests):

1. Normalize: lowercase, strip punctuation, collapse whitespace, digits from number words
   ("thirty" → 30).
2. Exact match on a normalized phrase wins.
3. Otherwise token-set similarity (Dice/Jaccard over tokens + Levenshtein on the joined string);
   accept above ~0.82, and require a margin over the runner-up so "next" never becomes "previous".
4. `{n}` slots capture a number with a sane default (volume step 10 %, seek step 15 s).
5. No match above threshold → log it, do nothing, never guess. A wrong "next track" is worse than
   no action, and the log is how the thresholds get tuned.

## 7. Platform backends

### Android (primary)

Capture, in order (this is the recipe that actually works, and the order matters):

0. Probe the route first (§3): `isLeAudioSupported()`, then look for `TYPE_BLE_HEADSET` in
   `availableCommunicationDevices`. If only `TYPE_BLUETOOTH_SCO` is offered and
   `require_le_audio = true`, do not open the mic — log it and stay idle.
1. `AudioManager.availableCommunicationDevices` → pick the device media is playing to, preferring
   `TYPE_BLE_HEADSET`, then `TYPE_BLUETOOTH_SCO`. `startBluetoothSco()` is deprecated from API 33;
   `setCommunicationDevice()` is the path that also covers LE Audio headsets.
2. `setCommunicationDevice()` (or `MODE_IN_COMMUNICATION` + `startBluetoothSco()` on older paths),
   then wait for `OnCommunicationDeviceChangedListener` plus ~500 ms settle — the route is a
   negotiation, not a switch.
3. `AudioRecord`, 16 kHz mono, `MediaRecorder.AudioSource.UNPROCESSED` when supported, else
   `VOICE_RECOGNITION`; verify with `getRoutedDevice()` rather than trusting the request (Android
   silently records from the phone mic and reports no error).
4. Stream frames into Silero VAD → KWS → ASR.

Control:

- `NotificationListenerService` (user grants "notification access" once) →
  `MediaSessionManager.getActiveSessions(componentName)` → controller with the most recent
  playback state → `transportControls.play/pause/skipToNext/skipToPrevious/rewind/seekTo`.
- No notification access granted → degrade to `AudioManager.dispatchMediaKeyEvent()` (no metadata,
  transport only) and say so in the UI.
- Volume: `adjustStreamVolume(STREAM_MUSIC, …)`. There is no API that sets the earbuds' volume
  directly; the media stream volume is mirrored to them over AVRCP absolute volume *if the buds
  support it*. On buds that don't, phone volume and bud volume are independent — worth a line in
  the UI so it doesn't look like a bug.

Service: foreground service, type `microphone`, `FOREGROUND_SERVICE_MICROPHONE` + `RECORD_AUDIO`,
started from a visible activity (Android 14 refuses a mic FGS started from the background), with a
persistent notification carrying a stop button. Plus: request `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`,
and surface an autostart hint for Huawei/Xiaomi-style OEM killers.

### Linux (second)

- `zbus`: enumerate `org.mpris.MediaPlayer2.*`, track `NameOwnerChanged`, target = the player with
  `PlaybackStatus == "Playing"`, else the most recently active one. Commands map onto
  `Play`/`Pause`/`PlayPause`/`Next`/`Previous`/`Seek`/`SetPosition`; status from the `Metadata` and
  `PlaybackStatus` properties.
- Volume: default sink volume (`wpctl`/`pactl`, or the pipewire crate). BlueZ/PipeWire mirror it to
  the buds over absolute volume, same caveat as Android.
- Mic: the buds' mic on BlueZ is a PipeWire source in the HFP profile — same profile tradeoff as
  Android, but no platform drama: the source node exists, capture is a `cpal` stream plus
  `pactl set-default-source` / node target. Classic-only buds degrade; LE Audio is still uneven on
  Linux, so expect `device` mic to be the sane desktop default.
- Ships with a systemd user unit and an AUR PKGBUILD; TUI is the ratatui dashboard.

### Windows (later)

`GlobalSystemMediaTransportControlsSessionManager` via the `windows` crate (unpackaged, no admin,
no capability), `GetCurrentSession()` → `TryTogglePlayPauseAsync` / `TrySkipNextAsync` /
`TryChangePlaybackPositionAsync`; volume via `IAudioEndpointVolume` on the default render endpoint.
Same `MediaBackend` trait as Linux — it's a new file, not a new app.

## 8. Milestones

Order matters: the first milestone can kill the design, so it comes first.

**M0 — Spikes, throwaway Kotlin app (2–3 days).** — *skipped by choice; went straight to M1, so the
route/quality questions below are answered on the device by the app's own log instead.* Exit
criteria, all measured, written down, and
measured **twice**: once on LE Audio buds (Buds 3 or FreeClip 2) and once on the Tribit, because
they answer different questions.

- S0: the route probe is correct — LE Audio reported for the buds, SCO for the Tribit, and
  `getRoutedDevice()` agrees with what was requested. Small, and everything else rests on it.
- S1a (LE Audio buds): earbud mic held open continuously → does another app's music keep playing,
  at what sample rate and channel count, and does playback pause or duck?
- S1b (Tribit, Classic): the same probe. Expected to degrade music to mono/16 kHz — record how bad,
  so `require_le_audio` has a real basis for its default.
- S2: while music plays at ~70 %, false-trigger rate of the KWS over 30 minutes, and recognition
  rate of the 12 core commands. Run on both routes — SCO's narrowband audio is a materially harder
  problem for the recognizer. This decides KWS-then-ASR vs always-on streaming ASR.
- S3: battery drain per hour, and whether the OEM (Huawei/Samsung) kills the service overnight.
- S4: `dispatchMediaKeyEvent` reaches the playing app while we hold the mic route.

If S1a holds up, default `source = "earbud"` with `require_le_audio = true`: the Tribit simply
never gets voice control, which beats all-day phone-call audio. If S2 fails on both routes, switch
to `source = "device"` and continue — the plan is otherwise unaffected.

**M1 — Android MVP.** Live terminal UI: scrolling ANSI log, last transcript, now-playing line.
Transport + volume + seek + status. Grammar hardcoded. No wake word by default (media/audio optional). Sideloadable APK. —
*built: `android/`, grammar loaded from `spec/phrases.toml`, 9 matcher unit tests.*

**M2 — Grammar + configurable.** `phrases.toml` in app assets, settings screen (wake word,
sensitivity, mic source, target player preference), corpus tests green in CI.

**M3 — Reliability.** Battery tuning, doze/OEM autostart, listen-only-when-buds-connected,
notification UX, "didn't catch that" behaviour, log export for tuning.

**M4 — Linux client.** Rust core + grammar + sherpa-onnx + MPRIS + ratatui, same corpus green.
systemd unit + PKGBUILD.

**M5 — Windows.** SMTC backend behind the existing trait.

**M6 (optional, only if it still sounds fun) — Linux EQ.** The one platform where real system EQ is
ours to own: a PipeWire `filter-chain` `param_eq` node we generate, presets bound to the connected
device name, voice-switchable ("bass boost"). Android EQ stays out — `AudioEffect` session 0 is
deprecated and per-session only, so it works for some players and silently not others.

## 9. Risks

| Risk | Impact | Mitigation |
|---|---|---|
| Always-open earbud mic forces HFP → music degrades all day | Kills the premise on Classic-only buds (the Tribit) | Probe the route; `require_le_audio`; `fallback = "device"`; measure in M0 |
| LE Audio in the spec but not in the negotiated route (Samsung reverting to SSC, toggle hidden) | Silent quality loss, or the app claiming a route it never got | Display the real route from `getRoutedDevice()`; never trust a spec sheet |
| Recognizer hears the music, false triggers | App becomes unusable/embarrassing | KWS gate + confidence margin + "no match → do nothing"; tune on real recordings |
| Audio mode change pauses other apps' playback | Can't control what we can't keep playing | M0 S1/S4 |
| No notification access → no metadata, no targeting | "What's playing" breaks | Explicit degrade path + one-tap deep link to the setting |
| "Last active" is ambiguous (browser + Spotify both alive) | Command hits the wrong player | Priority rule (Playing > paused, most recent), sticky preference in settings |
| Android 14 mic FGS rules | Service dies | Start from visible activity, correct type + permission, persistent notification |
| OEM battery killers (Huawei, Xiaomi, Samsung) | Dies overnight | Battery-optimisation exemption + documented autostart steps per OEM |
| Model size / cold start | Slow first command | 3 M-param KWS is tiny; load ASR lazily, keep VAD always warm |
| Buds without AVRCP absolute volume | "Volume up" doesn't change what you hear | Detect and label it; fall back to telling the user |

## 10. Non-goals (deliberate)

- "Play *<song/artist>*" — needs per-app search APIs; 5× the work, per-player.
- Vendor EQ / ANC over BLE — proprietary, often encrypted, breaks on firmware updates.
- iOS, macOS, web app — see the table in §1.
- Accounts, cloud speech, telemetry. Everything stays on the device.

## 11. Open, to settle while building

1. Wake phrase. Off by default as of v0.0.4 at the user's request; when enabled it is "media" /
   "audio" — short and unlikely in lyrics. KWS is open-vocabulary, so it is free to change again.
2. Whether the Android UI is a full-screen terminal or a floating overlay — an overlay is more
   useful mid-music, a terminal is more on-theme.
3. Feedback loop: silent, a short blip, or spoken confirmation ("paused"). Spoken costs latency.
4. Multi-device: with multipoint earbuds, which device owns the mic when both are connected.
5. Whether you will enable the phone's LE Audio toggle (developer options / Bluetooth settings) and
   keep the buds there — on Samsung it can revert by itself after an OS update.

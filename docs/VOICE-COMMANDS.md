# Voice commands: what Samsung's buds do, and what we can do

The Galaxy Buds 3 / 4 Pro have voice commands that do not touch audio quality and do not stop other
apps from using the microphone. That is not an Android trick, and it is not something our app can
copy on a Huawei FreeClip 2. Here is the difference, in enough detail to decide what to build.

## What the Galaxy Buds actually do

Samsung says it plainly: the **earbuds** have their own voice commands, switched on in Galaxy
Wearable ([Samsung support](https://www.samsung.com/us/support/answer/ANS10003614)). Reviewers
describe them as "on-board and offline"
([Android Central](https://www.androidcentral.com/accessories/earbuds/samsung-galaxy-buds-4-pro-review)),
with no wake phrase, and only a short fixed list of phrases that have to be spoken exactly
([Android Authority](https://www.androidauthority.com/galaxy-buds3-pro-features-3459971)). The list
is telling: play / stop / next / previous, volume up / down, answer / end call. Eight-ish commands.

So the chain is:

```
bud microphone ─→ small always-on recogniser on the bud's own DSP ─→ AVRCP / HFP call control ─→ phone
```

Three properties follow directly from where the work happens:

| Property | Why |
|---|---|
| Music never drops to call quality | No audio stream crosses the link. The command is a control packet on the link that is already open, so the media codec is never renegotiated. |
| The microphone is free for other apps | The phone never opens an input. Gemini, a call, a recorder — none of them are competing with anything. |
| No wake word | The bud's recogniser is armed whenever you wear it, and the phrase list is tiny, so a constant false-trigger risk is acceptable to Samsung. |

It works from the Galaxy Wearable app on non-Samsung Android too, which is the giveaway: the
capability lives in the buds, and the app only flips a switch.

## Why we cannot do that with the FreeClip 2

The earbud-side path is not exposed to third parties:

- **Hands-Free Profile runs the other way.** HFP has a voice-recognition trigger, `AT+BVRA`, sent by
  the hands-free side (the buds) to the audio gateway (the phone): "open a link, I have a request to
  the recogniser *you* run". There is no standard packet the phone can send saying "run *these*
  phrases on your DSP". The profile is designed around the phone doing the recognising.
- **No generic vendor channel.** Huawei's equivalent (Celestial/Celia on FreeClips) is Huawei-phone
  and AI Life territory, not a documented interface an APK can drive.
- **Hotword DSP is privileged.** Android's own always-on keyword path (`HOTWORD` source,
  `HotwordDetectionService`) belongs to the installed assistant and the phone's microphone, not to a
  sideloaded app, and it would not reach the buds anyway.

So *exactly* like the Buds — detection on the bud, zero phone involvement — is out of reach on this
hardware. Any answer that claims otherwise is wrong.

## What we do instead (implemented)

Two of the three properties can be approximated on the phone side, and both are about **not holding
anything we do not need**:

1. **Give the microphone away (v0.0.7).** `MicShare` watches
   `AudioManager.registerAudioRecordingCallback` and the audio mode. The moment another app records,
   the listener stops recording, **clears the latched Bluetooth route** (so music returns to A2DP
   instead of staying in call quality) and waits. When the microphone is free it latches the route
   again and resumes. During a *call* it drops the recorder but leaves routing alone — that decision
   belongs to the call, and clearing it could pull call audio off the buds. It also opts out of
   audio-capture privacy (`setPrivacySensitive(false)`) so it can never be the app that silences
   your assistant.
2. **Use the right input source (v0.0.7).** A Bluetooth microphone is only delivered to
   `VOICE_COMMUNICATION`; `VOICE_RECOGNITION` is silently served from the phone instead
   ([field notes](https://gist.github.com/jooray/08ad9660329e023435586e1d4b29272b)). The earbud mode
   now records with `VOICE_COMMUNICATION`, the device mode keeps `VOICE_RECOGNITION`.
3. **Use LE Audio whenever the route can give it.** Classic Bluetooth cannot carry music and a
   microphone at once — one profile at a time — but LE Audio can: "headsets can maintain high output
   audio quality when using microphones… input and output sampling can reach 32 kHz"
   ([Android docs](https://developer.android.com/guide/topics/connectivity/ble-audio/overview)).
   The settings screen already shows which route is live; `BLE_HEADSET` is the one that keeps the
   music intact, `BLUETOOTH_SCO` is the one that turns everything into a phone call.

   **These buds do not have it.** Huawei's specification lists SBC, AAC and L2HC only, and reviews
   confirm there is no LC3 and no LE Audio in the FreeClip 2, so this pair always negotiates Classic
   — and always sends the music to call quality while the phone holds the bud microphone. LE Audio
   is a reason to change earbuds, not a setting we can switch on.

## What you still cannot have

| | Galaxy Buds 3/4 Pro | WhisperControl on FreeClip 2 |
|---|---|---|
| Where recognition runs | On the bud | On the phone |
| Music while listening | Untouched (A2DP/LE) | Call quality on classic SCO — these buds have no LE Audio |
| Microphone while listening | Always free | Free as soon as another app asks — we step aside |
| Wake word | None | None (optional `media` / `audio`) |
| Phrase set | ~8 fixed, must match exactly | Grammar file, tolerant matching, any command we define |
| Works with the phone in another room | Yes | No — the phone must hear you |

The last row is the honest cost: we get a much larger phrase set and free control over it, but we
are listening through the phone, so the phone has to be in earshot.

## How to check it on the device

1. Start the listener in earbud mode, play music, and read the settings page: `route` must say
   `BLE_HEADSET` for full quality. `BLUETOOTH_SCO` in red means the tradeoff above is active.
2. Say "Hey Google" (or start a voice memo). The log should print `another app has the mic — stepped aside`
   and then `mic free again — listening`, and the music should jump back to full quality.
3. `sharing` on the settings page shows who has the microphone right now, or `ours alone`.

## What would change the answer

- Bud firmware exposing a vendor command interface for third-party recognisers.
- Samsung/Huawei opening the on-bud voice-command engine to apps (no sign of this).
- Android shipping a shareable low-power keyword path on Bluetooth input (the assistant-only
  `HOTWORD` source is the closest thing today).

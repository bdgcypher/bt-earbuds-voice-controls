# WhisperControl (WC)

Always-listening voice control (transport, volume, seek, "what's playing") for whatever media is
currently playing, on Android first and Arch Linux second.

- [docs/PLAN.md](docs/PLAN.md) — architecture, stack decision, risks, milestones.
- [android/README.md](android/README.md) — the Android MVP: build, install, commands, limits.
- [docs/VOICE-COMMANDS.md](docs/VOICE-COMMANDS.md) — how Galaxy Buds recognise commands on the bud, and what we can and cannot copy.
- [spec/phrases.toml](spec/phrases.toml) — the command grammar, shared by every client.

```sh
cd android && ./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Say **"next track"** — no wake word, straight to the command.

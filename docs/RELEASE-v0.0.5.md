# ebc v0.0.5 — play media / pause media

`play` and `pause` are now **"play media"** and **"pause media"**. Nothing else about recognition
changed: still no wake word.

Unchanged phrasings, in case you were using them: "play music", "resume", "continue", "keep going"
for play, and "pause music", "stop music", "stop" for pause. The one-word forms are gone, which also
removes the two easiest ways for a lyric or a podcast to start or stop your music by accident.

`spec/phrases.toml` is the whole grammar — if you want the list pruned further (only "play media" and
"pause media", or "stop" dropped as too common), that is a one-line edit per command.

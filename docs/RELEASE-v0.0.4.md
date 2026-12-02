# ebc v0.0.4 — no wake word

The wake word is **off by default**. "next track", "pause", "volume up" are commands on their own.

## If you do want a wake word

The `wake` capsule turns it back on, and the keywords are now **"media"** and **"audio"** —
`"media next track"`, `"audio pause"`. "computer" is gone.

Your existing setting is reset, not migrated: the stored preference key changed, so upgrading lands
everyone on the new default rather than leaving a wake word that no longer exists active.

## Why the matcher got stricter

Without a wake word there is no gate in front of the utterance, so "I'll play it later" would have
matched `play` under the old containment rule and started your music. In no-wake mode only an exact
phrase or a number template counts (`volume 30 percent`). With the wake word on, the looser
containment rule is kept — "media play that thing" still works.

The trade-off is real and worth knowing: lyrics, podcasts and conversation can still land exactly on
a short phrase like "back" or "next". If that gets annoying, the wake word is the fix, or trim the
short phrases out of `spec/phrases.toml` — the list is the single source of truth.

## Also

Version 0.0.3's dot-matrix interface is unchanged.

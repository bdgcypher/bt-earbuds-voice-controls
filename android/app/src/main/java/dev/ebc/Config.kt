package dev.ebc

import android.content.Context

/** Settings the user can flip from the terminal without a settings screen. */
object Config {

    const val MIC_EARBUD = "earbud"
    const val MIC_DEVICE = "device"

    private const val FILE = "ebc"
    // "V2" so an install that had the old "computer" wake word stored does not keep requiring a
    // keyword that no longer exists; everyone lands on the new default instead.
    private const val REQUIRE_WAKE = "requireWakeV2"
    private const val MIC_SOURCE = "micSource"

    /** Off by default: the app listens for commands directly, with no wake word in front. */
    fun requireWake(context: Context): Boolean =
        prefs(context).getBoolean(REQUIRE_WAKE, false)

    fun setRequireWake(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(REQUIRE_WAKE, value).apply()
    }

    /**
     * Earbud mic keeps your voice clear with music in your ears, but on a Classic SCO route it drags
     * all playback down to call quality. Device mic costs pickup quality and keeps the music clean.
     */
    fun micSource(context: Context): String =
        prefs(context).getString(MIC_SOURCE, MIC_EARBUD) ?: MIC_EARBUD

    fun toggleMic(context: Context): String {
        val next = if (micSource(context) == MIC_EARBUD) MIC_DEVICE else MIC_EARBUD
        prefs(context).edit().putString(MIC_SOURCE, next).apply()
        return next
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

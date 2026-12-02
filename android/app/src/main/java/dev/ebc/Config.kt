package dev.ebc

import android.content.Context

/** Settings the user can flip from the terminal without a settings screen. */
object Config {

    private const val FILE = "ebc"
    private const val REQUIRE_WAKE = "requireWake"

    fun requireWake(context: Context): Boolean =
        prefs(context).getBoolean(REQUIRE_WAKE, true)

    fun setRequireWake(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(REQUIRE_WAKE, value).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}

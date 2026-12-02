package dev.ebc.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import dev.ebc.Term

/**
 * Notification access is what unlocks MediaSessionManager.getActiveSessions: knowing which player is
 * active, what it is playing, and controlling it by transport command instead of a blind key press.
 */
class SessionWatcher : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        Term.dim("notification access: granted")
    }

    override fun onListenerDisconnected() {
        instance = null
        Term.err("notification access: revoked — falling back to blind media keys")
    }

    companion object {

        @Volatile private var instance: SessionWatcher? = null

        fun granted(): Boolean = instance != null

        fun sessions(context: Context): List<MediaController> {
            if (instance == null) return emptyList()
            val manager = context.getSystemService(MediaSessionManager::class.java) ?: return emptyList()
            val component = ComponentName(context, SessionWatcher::class.java)
            return runCatching { manager.getActiveSessions(component) }
                .getOrElse {
                    Term.err("getActiveSessions: ${it.javaClass.simpleName}")
                    emptyList()
                }
        }

        /** The player to act on: whatever is playing, else the most recent session. */
        fun active(context: Context): MediaController? {
            val all = sessions(context)
            if (all.isEmpty()) return null
            return all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: all.first()
        }

        fun describe(controller: MediaController?): String {
            if (controller == null) return "no active session"
            val metadata = controller.metadata
            val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "?"
            val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: "?"
            val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
            return (if (playing) "▶ " else "⏸ ") + "$title — $artist (${controller.packageName})"
        }
    }
}

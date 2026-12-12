package com.originghostplayer.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.view.KeyEvent

/**
 * Global ROMs only (see [RomRegion]): a media notification tied to our mirrored session. Chinese
 * OriginPlayer reacts to the bare session, but on global OriginOS the island showed for a moment
 * and then vanished without one. A MediaStyle notification backing the session is what
 * origin-island-mimic posts, and it reportedly works on global OriginOS 7.
 *
 * It reuses [KeepAliveService.FGS_ID], so while something plays the keep-alive notification
 * becomes this card instead of showing as a second one.
 *
 * Buttons go through [MediaButtonReceiver], the same path the session's own media buttons use.
 */
object NowPlayingNotification {

    private const val CHANNEL_ID = "now_playing"

    /** What we last posted. The listener re-syncs every second, so we skip identical updates. */
    private var lastKey: String? = null

    /** The media card while one is up, for [KeepAliveService] to start foreground with. */
    @Volatile
    var current: Notification? = null
        private set

    fun show(context: Context, session: MediaSession, controller: MediaController, playing: Boolean) {
        val md = controller.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.takeIf { it.isNotBlank() }
            ?: appLabel(context, controller.packageName)
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        // Bitmaps come back as fresh objects on every read, so only their presence goes in the key.
        val key = listOf(controller.packageName, title, artist, playing, art != null).joinToString("\u0000")
        if (key == lastKey) return

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.now_playing_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setLargeIcon(art)
            .setContentIntent(session.controller.sessionActivity)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(context, R.drawable.ic_media_prev, R.string.action_previous, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
            .addAction(
                if (playing) {
                    action(context, R.drawable.ic_media_pause, R.string.action_pause, KeyEvent.KEYCODE_MEDIA_PAUSE)
                } else {
                    action(context, R.drawable.ic_media_play, R.string.action_play, KeyEvent.KEYCODE_MEDIA_PLAY)
                },
            )
            .addAction(action(context, R.drawable.ic_media_next, R.string.action_next, KeyEvent.KEYCODE_MEDIA_NEXT))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
            .build()

        runCatching { nm.notify(KeepAliveService.FGS_ID, notification) }
            .onSuccess {
                lastKey = key
                current = notification
            }
    }

    /** Back to the plain keep-alive notification, or none if that service isn't running. Cheap
     *  on every idle poll tick: only touches NotificationManager if a card is up. [force] also
     *  clears one left behind by a previous process. */
    fun clear(context: Context, force: Boolean = false) {
        if (current == null && !force) return
        lastKey = null
        current = null
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            if (KeepAliveService.isForeground) {
                nm.notify(KeepAliveService.FGS_ID, KeepAliveService.plainNotification(context))
            } else {
                nm.cancel(KeepAliveService.FGS_ID)
            }
        }
    }

    /** One PendingIntent per key code: extras don't count when the system matches PendingIntents,
     *  so the request code keeps them apart (the session's own receiver uses 0). */
    private fun action(context: Context, icon: Int, label: Int, keyCode: Int): Notification.Action {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setClass(context, MediaButtonReceiver::class.java)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        val pending = PendingIntent.getBroadcast(
            context, keyCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Action.Builder(
            Icon.createWithResource(context, icon), context.getString(label), pending,
        ).build()
    }

    private fun appLabel(context: Context, pkg: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)
}

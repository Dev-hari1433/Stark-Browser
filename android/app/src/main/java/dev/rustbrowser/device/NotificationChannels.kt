package dev.rustbrowser.device

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import dev.rustbrowser.R
import dev.rustbrowser.ui.ChannelState

/** The kinds of notifications, which Android's settings list by name. */
object NotificationChannels {
    /**
     * How far downloads are. Android never lets an app raise the importance of a channel that is
     * there, so the ones that come down from the top of the screen have names of their own.
     */
    const val DOWNLOADS = "downloads-on-top"

    /** That one is there. */
    const val DOWNLOADED = "downloaded-on-top"
    const val MEDIA = "media"
    const val SITES = "sites"

    /** What the two above were called while they stayed in the drawer. */
    private val before = mapOf(DOWNLOADS to "downloads", DOWNLOADED to "downloaded")

    /** Android ignores what it knows already, and keeps what the user chose. */
    fun create(context: Context): NotificationManager {
        val manager = context.getSystemService(NotificationManager::class.java)
        fun onTop(id: String, name: Int): NotificationChannel {
            // Whoever has turned it off does not want it back.
            val isOff = manager.getNotificationChannel(before.getValue(id))?.importance == NotificationManager.IMPORTANCE_NONE
            val importance = if (isOff) NotificationManager.IMPORTANCE_NONE else NotificationManager.IMPORTANCE_HIGH
            return NotificationChannel(id, context.getString(name), importance).apply {
                setSound(null, null)
                enableVibration(false)
            }
        }
        manager.createNotificationChannels(
            listOf(
                onTop(DOWNLOADS, R.string.downloads),
                onTop(DOWNLOADED, R.string.downloaded_channel),
                NotificationChannel(MEDIA, context.getString(R.string.media_channel), NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) },
                NotificationChannel(SITES, context.getString(R.string.site_notifications), NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
        try {
            before.values.forEach(manager::deleteNotificationChannel)
        } catch (error: RuntimeException) {
            // Android refuses while a notification of a service is in one of them.
            Log.w("RustBrowser", "The old kinds of notifications stay for now", error)
        }
        return manager
    }

    fun areAllowed(context: Context) = context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    fun states(context: Context): List<ChannelState> {
        val manager = create(context)
        val names = listOf(DOWNLOADS to R.string.downloads, DOWNLOADED to R.string.downloaded_channel, MEDIA to R.string.media_channel, SITES to R.string.site_notifications)
        return names.map { (id, name) ->
            val shown = manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(id)?.importance != NotificationManager.IMPORTANCE_NONE
            ChannelState(id, name, shown)
        }
    }

    /** What the app itself may not change. */
    fun openSettings(context: Context, channel: String?) {
        val intent = if (channel == null) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_CHANNEL_ID, channel)
        }
        try {
            context.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        } catch (_: ActivityNotFoundException) {
            // Nothing to open on a device without such settings.
        }
    }
}

package cc.ysocial.android.voicechat

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.Manifest
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.snapshotFlow
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import cc.ysocial.android.MainActivity
import cc.ysocial.android.R
import cc.ysocial.android.YsocialApp
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.MainScope

/**
 * Keeps the app in a voice chat while it isn't on screen, with a notification to mute or leave.
 * Closing the app from the recents leaves the chat, like closing the tab on the web.
 */
class VoiceChatService : Service() {
    private val scope = MainScope()
    private val voiceChat get() = (application as YsocialApp).voiceChat

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_MUTE -> voiceChat.toggleMute()
            ACTION_LEAVE -> voiceChat.leave()
            ACTION_STOP_SHARING -> voiceChat.stopSharing()
        }
        val session = voiceChat.session
        // Always first: the system stops an app that asked for this and didn't do it.
        val shown = runCatching { ServiceCompat.startForeground(this, NOTIFICATION, notification(session), type()) }
        if (shown.isFailure || session?.status?.active != true) {
            stopSelf()
            return START_NOT_STICKY
        }
        scope.coroutineContext.cancelChildren()
        scope.launch {
            snapshotFlow { voiceChat.session?.let { Triple(it.muted, it.status, it.people.size) } }.distinctUntilChanged().collect {
                val now = voiceChat.session
                if (now?.status?.active == true) getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(now)) else stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) = voiceChat.leave()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** The microphone type is only allowed once the microphone is. */
    private fun type(): Int = when {
        Build.VERSION.SDK_INT < 30 -> 0
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
    }

    private fun notification(session: VoiceChatSession?): Notification {
        createChannel(this)
        val muted = session?.muted == true
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(LucideR.drawable.lucide_ic_audio_lines)
            .setContentTitle(session?.target?.title?.ifBlank { null } ?: getString(R.string.voice_chat))
            .setContentText(
                when (session?.status) {
                    VoiceChatStatus.Live -> resources.getQuantityString(if (session.target.isCall) R.plurals.call_people else R.plurals.voice_chat_people_in, session.people.size, session.people.size)
                    VoiceChatStatus.Reconnecting -> getString(R.string.voice_chat_reconnecting)
                    else -> getString(R.string.voice_chat_connecting)
                },
            )
            .setContentIntent(open(this))
            .addAction(0, getString(if (muted) R.string.voice_chat_unmute else R.string.voice_chat_mute), action(this, ACTION_MUTE))
            .addAction(0, getString(R.string.voice_chat_leave), action(this, ACTION_LEAVE))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        private const val CHANNEL = "voice_chat"
        private const val NOTIFICATION = 71
        private const val ACTION_MUTE = "mute"
        private const val ACTION_LEAVE = "leave"
        private const val ACTION_STOP_SHARING = "stop_sharing"
        const val SHARE_NOTIFICATION = 72

        private fun createChannel(context: Context) = NotificationManagerCompat.from(context).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW).setName(context.getString(R.string.voice_chat)).build(),
        )

        private fun open(context: Context): PendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )

        private fun action(context: Context, name: String): PendingIntent =
            PendingIntent.getService(context, name.hashCode(), Intent(context, VoiceChatService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

        /** Stays while the others see this screen. */
        fun shareNotification(context: Context): Notification {
            createChannel(context)
            return NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(LucideR.drawable.lucide_ic_screen_share)
                .setContentTitle(context.getString(R.string.screen_share_on))
                .setContentIntent(open(context))
                .addAction(0, context.getString(R.string.screen_share_stop), action(context, ACTION_STOP_SHARING))
                .setOngoing(true)
                .setSilent(true)
                .build()
        }

        /** Only from a visible app: that's when the microphone may be used in the background later. */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, VoiceChatService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, VoiceChatService::class.java))
        }
    }
}

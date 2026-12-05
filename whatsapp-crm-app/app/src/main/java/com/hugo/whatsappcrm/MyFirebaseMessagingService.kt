package com.hugo.whatsappcrm

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlin.concurrent.thread

/**
 * Recibe los mensajes FCM del servidor (solo datos, sin campo
 * `notification`: el servidor manda {type, title, body, phone, url} y,
 * si es filtro, stepId + hasta 2 acciones opt0/opt1).
 *
 *  - onNewToken: guarda el token cifrado y lo envía al servidor si ya hay
 *    vínculo; si aún no lo hay, queda guardado y se envía al vincularse
 *    (MainActivity.registerFcmTokenIfLinked).
 *  - onMessageReceived: si la app está en primer plano NO muestra la
 *    notificación del sistema (el chat nativo/socket ya muestra el aviso);
 *    en segundo plano o cerrada, construye la notificación nativa con el
 *    canal "crm_clientes" (HIGH, con sonido). Al pulsar abre MainActivity
 *    con el CHAT NATIVO (v2.0.0: ya no abre el panel WebView en
 *    `/#activity?chat=...`; el teléfono viaja en EXTRA_FCM_PHONE y
 *    MainActivity abre ese chat); si es filtro, añade hasta 2 botones.
 */
class MyFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val store = SecureStore(this)
        store.saveFcmToken(token)
        val link = store.loadLink() ?: return
        thread {
            FcmTokenRegistrar().register(link.serverUrl, link.deviceToken, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val notification = FcmPayload.parse(message.data) ?: return
        if (isAppInForeground()) return
        showNotification(FcmNotificationContent.from(notification))
    }

    private fun isAppInForeground(): Boolean {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        return am.runningAppProcesses?.any {
            it.processName == packageName &&
                it.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        } ?: false
    }

    @Suppress("DEPRECATION")
    private fun showNotification(content: FcmNotificationContent) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                content.channelId,
                getString(R.string.notif_channel_clients),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notif_channel_clients_desc)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), null)
            }
            nm.createNotificationChannel(channel)
        }
        val openIntent = Intent(this, MainActivity::class.java).apply {
            putExtra(EXTRA_FCM_PHONE, content.phone)
            putExtra(EXTRA_FCM_URL, content.chatUrl)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val openPending = PendingIntent.getActivity(
            this, content.notificationId, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, content.channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).apply { setPriority(Notification.PRIORITY_HIGH) }
        }.apply {
            setSmallIcon(R.drawable.ic_notification)
            setContentTitle(content.title)
            setContentText(content.body)
            setStyle(Notification.BigTextStyle().bigText(content.body))
            setAutoCancel(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            setContentIntent(openPending)
        }
        content.actions.forEachIndexed { index, displayAction ->
            when (displayAction) {
                is NotificationDisplayAction.Filter -> {
                    val actIntent = Intent(this, FilterActionReceiver::class.java).apply {
                        action = ACTION_FILTER + "." + content.notificationId + "." + index
                        putExtra(EXTRA_FCM_PHONE, content.phone)
                        putExtra(EXTRA_FILTER_STEP, displayAction.stepId)
                        putExtra(EXTRA_NOTIFICATION_ID, content.notificationId)
                    }
                    val actPending = PendingIntent.getBroadcast(
                        this, content.notificationId * 10 + index, actIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(0, displayAction.label, actPending)
                }
                is NotificationDisplayAction.OpenChat -> {
                    // Tercera acción (v2.2.0): "Ver chat" abre el chat
                    // nativo de ese cliente, igual que pulsar la
                    // notificación. No toca el servidor.
                    val viewIntent = Intent(this, MainActivity::class.java).apply {
                        putExtra(EXTRA_FCM_PHONE, content.phone)
                        putExtra(EXTRA_FCM_URL, content.chatUrl)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    val viewPending = PendingIntent.getActivity(
                        this, content.notificationId * 10 + index, viewIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    builder.addAction(0, displayAction.label, viewPending)
                }
            }
        }
        nm.notify(content.notificationId, builder.build())
    }

    companion object {
        const val EXTRA_FCM_PHONE = "fcm_phone"
        const val EXTRA_FCM_URL = "fcm_url"
        const val EXTRA_FILTER_STEP = "filter_step"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val ACTION_FILTER = "com.hugo.whatsappcrm.FILTER_ACTION"
        const val ACTION_OPEN_CHAT = "com.hugo.whatsappcrm.OPEN_CHAT"
    }
}

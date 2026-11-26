package com.hugo.whatsappcrm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import kotlin.concurrent.thread

/**
 * Botón de acción de la notificación de filtro: mueve al cliente con
 * POST {serverUrl}/api/crm/execute (mismo endpoint que el service worker
 * del panel). La red va en hilo de fondo con goAsync, nunca en el hilo
 * principal. Si el servidor confirma, se quita la notificación del
 * filtro; si falla, se muestra el aviso "No se pudo mover al cliente"
 * (igual que hace el service worker) y la notificación original queda
 * para reintentarlo desde el panel.
 */
class FilterActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        thread {
            try {
                val phone = intent.getStringExtra(MyFirebaseMessagingService.EXTRA_FCM_PHONE).orEmpty()
                val stepId = intent.getStringExtra(MyFirebaseMessagingService.EXTRA_FILTER_STEP).orEmpty()
                val notifId = intent.getIntExtra(MyFirebaseMessagingService.EXTRA_NOTIFICATION_ID, 0)
                val link = SecureStore(context.applicationContext).loadLink()
                val ok = link != null && phone.isNotBlank() && stepId.isNotBlank() &&
                    FilterActionExecutor().execute(link.serverUrl, link.deviceToken, phone, stepId)
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (ok) {
                    nm?.cancel(notifId)
                } else {
                    showFailure(context, nm, notifId)
                }
            } finally {
                pending.finish()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun showFailure(context: Context, nm: NotificationManager?, notifId: Int) {
        if (nm == null) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val openPending = PendingIntent.getActivity(
            context, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, FcmNotificationContent.CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context).apply { setPriority(Notification.PRIORITY_HIGH) }
        }.apply {
            setSmallIcon(R.drawable.ic_notification)
            setContentTitle(context.getString(R.string.notif_filter_failed_title))
            setContentText(context.getString(R.string.notif_filter_failed_body))
            setAutoCancel(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            setContentIntent(openPending)
        }
        nm.notify(notifId + 1, builder.build())
    }
}

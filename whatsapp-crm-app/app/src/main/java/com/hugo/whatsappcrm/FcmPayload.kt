package com.hugo.whatsappcrm

/**
 * Payload FCM que manda el servidor (solo datos, sin campo `notification`).
 * Contrato (lo implementa el servidor en paralelo):
 *   {type:"new_client"|"filter", title, body, phone (12 dígitos),
 *    url (ej. "/#activity?chat=528991111111")}
 * Si type=filter, además: stepId, opt0_label, opt0_step y, si hay segunda
 * opción, opt1_label, opt1_step (máximo 2 acciones).
 *
 * Todo el parseo es puro (sin Android) para poder probarlo en JVM.
 */
data class FcmAction(val label: String, val stepId: String)

data class FcmNotification(
    val type: String,
    val title: String,
    val body: String,
    val phone: String,
    val url: String,
    val stepId: String? = null,
    val actions: List<FcmAction> = emptyList()
) {
    /** Deep link al chat en el panel. El servidor ya manda la url, pero
     * si viniera vacía se construye del teléfono. */
    fun chatUrl(): String = url.ifBlank { "/#activity?chat=$phone" }
}

object FcmPayload {

    fun parse(data: Map<String, String>): FcmNotification? {
        val type = data["type"] ?: return null
        if (type != "new_client" && type != "filter") return null
        val title = data["title"].orEmpty()
        val body = data["body"].orEmpty()
        val phone = data["phone"].orEmpty()
        if (title.isBlank() || body.isBlank() || phone.isBlank()) return null
        val url = data["url"].orEmpty()
        if (type == "new_client") {
            return FcmNotification(type, title, body, phone, url)
        }
        // filter: stepId obligatorio; las acciones son opcionales (0, 1 o 2).
        val stepId = data["stepId"].orEmpty()
        if (stepId.isBlank()) return null
        val actions = mutableListOf<FcmAction>()
        for (i in 0..1) {
            val label = data["opt${i}_label"].orEmpty()
            val step = data["opt${i}_step"].orEmpty()
            if (label.isNotBlank() && step.isNotBlank()) actions += FcmAction(label, step)
        }
        return FcmNotification(type, title, body, phone, url, stepId, actions)
    }

    /** Deep link para abrir el chat desde la notificación. Si la url ya
     * viene en el payload se usa tal cual; si no, se construye del teléfono. */
    fun chatUrlFromExtras(phone: String?, url: String?): String? {
        val u = url.orEmpty()
        if (u.isNotBlank()) return u
        val p = phone.orEmpty()
        if (p.isBlank()) return null
        return "/#activity?chat=$p"
    }
}

/**
 * Contenido ya resuelto de la notificación nativa (puro, sin Android):
 * es lo que el servicio usa para construir el Notification. El id es
 * estable por teléfono, así la notificación de filtro reemplaza a la de
 * cliente nuevo del mismo cliente.
 *
 * `actions` son las acciones VISIBLES (v2.2.0, pedido 5): las del
 * filtro (máx. 2, con la etiqueta acortada para que quepa) + "Ver
 * chat" al final, que abre el chat nativo. Nunca más de 3 (tope de
 * Android). El bot solo manda 2 como mucho (fcm.js slice(0, 2)); la
 * tercera la pone la app y no toca el servidor.
 */
data class FcmNotificationContent(
    val channelId: String,
    val notificationId: Int,
    val title: String,
    val body: String,
    val phone: String,
    val chatUrl: String,
    val actions: List<NotificationDisplayAction>
) {
    companion object {
        const val CHANNEL_ID = "crm_clientes"

        fun from(notification: FcmNotification): FcmNotificationContent =
            FcmNotificationContent(
                channelId = CHANNEL_ID,
                notificationId = notification.phone.hashCode(),
                title = notification.title,
                body = notification.body,
                phone = notification.phone,
                chatUrl = notification.chatUrl(),
                actions = NotificationActions.displayActionsFor(notification)
            )
    }
}

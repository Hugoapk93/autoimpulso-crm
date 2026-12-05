package com.hugo.whatsappcrm

/**
 * Acciones visibles de la notificación (v2.2.0, pedido 5): que quepan
 * TRES botones.
 *
 * Lo que manda el bot (src/services/fcm.js buildFilterData):
 * hasta 2 opciones del paso filtro, `opt0/opt1` (slice(0, 2)), y
 * NADA más. La notificación web del panel documenta lo mismo
 * (public/js/notifications.js: "Windows solo muestra 2 acciones por
 * notificación"). O sea: el bot NO manda una tercera acción; no hay
 * nada que "recortar" del lado del bot que dé un tercer botón.
 *
 * La tercera acción NO es del bot: la pone LA APP, y es "Ver chat"
 * (abre el chat nativo de ese cliente). No inventa nada del servidor:
 * abrir el chat ya era el contentIntent de la notificación; ahora
 * además se ve como botón. Así la notificación de filtro trae 3
 * botones (las 2 opciones del filtro + Ver chat) y la de cliente
 * nuevo trae 1 (Ver chat).
 *
 * Android muestra como máximo 3 acciones en una notificación (las
 * demás no se ven en el teléfono), así que 3 es el tope real: 2 del
 * bot + 1 de la app caben justo.
 *
 * Etiquetas: las del filtro las pone Hugo en el panel (Flujo >
 * opciones del paso). Si una etiqueta es larga ("Sí, quiero agendar
 * una cita"), Android la corta a mitad de palabra; la app la acorta
 * a 14 caracteres cortando en el hueco de palabra más cercano y con
 * "…", SIN cambiar lo que el bot recibe (el paso viaja aparte en
 * stepId). Si Hugo quiere etiquetas cortas de verdad, que las
 * acorte en el flujo: las que mejor caben son de 1-2 palabras
 * ("Aprobar", "Rechazar", "Agendar", "Citar"). "Ver chat" (8 letras)
 * cabe siempre.
 */
sealed class NotificationDisplayAction {
    abstract val label: String

    /** Una opción del filtro: al tocarla mueve al cliente (POST /api/crm/execute). */
    data class Filter(override val label: String, val stepId: String) : NotificationDisplayAction()

    /** Abrir el chat nativo de ese cliente (no toca el servidor). */
    data class OpenChat(override val label: String) : NotificationDisplayAction()
}

object NotificationActions {

    const val VIEW_CHAT_LABEL = "Ver chat"
    const val MAX_ACTIONS = 3
    const val MAX_LABEL_CHARS = 14

    /**
     * Acorta una etiqueta para que quepa en el botón: corta en el
     * hueco de palabra más cercano por debajo del máximo y añade "…".
     * Si no hay hueco, corta a secas. La etiqueta ya corta se deja tal cual.
     */
    fun shortenLabel(label: String, maxChars: Int = MAX_LABEL_CHARS): String {
        val clean = label.trim()
        if (clean.length <= maxChars) return clean
        val cut = clean.take(maxChars)
        val lastSpace = cut.lastIndexOf(' ')
        val head = if (lastSpace >= 4) cut.take(lastSpace) else cut
        return head.trimEnd() + "…"
    }

    /**
     * Acciones que se ven en la notificación: las del filtro (máx. 2,
     * con la etiqueta acortada para que quepa) + "Ver chat" al final.
     * Nunca más de 3 en total.
     */
    fun displayActionsFor(notification: FcmNotification): List<NotificationDisplayAction> {
        val out = mutableListOf<NotificationDisplayAction>()
        for (action in notification.actions.take(2)) {
            out += NotificationDisplayAction.Filter(
                label = shortenLabel(action.label),
                stepId = action.stepId
            )
        }
        out += NotificationDisplayAction.OpenChat(VIEW_CHAT_LABEL)
        return out.take(MAX_ACTIONS)
    }
}

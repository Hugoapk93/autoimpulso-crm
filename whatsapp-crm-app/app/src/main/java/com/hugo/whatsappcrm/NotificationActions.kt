package com.hugo.whatsappcrm

/**
 * Acciones visibles de la notificación (v2.2.0, pedido 5): que quepan
 * TRES botones.
 *
 * Lo que manda el bot (src/services/fcm.js buildFilterData):
 * hasta 3 opciones del paso filtro, `opt0/opt1/opt2`
 * (slice(0, 3) desde v2.4.14). "Ver chat" NO es del bot: la pone
 * LA APP, pero SOLO completa si el filtro trae menos de 3
 * (pedido de Hugo 2026-12-08: máximo tres botones y deben ser
 * los del paso filtro; con Aprobar/Citar/Rechazar no aparece
 * "Ver chat" ocupando un lugar). La de cliente nuevo trae 1.
 *
 * Android muestra como máximo 3 acciones en una notificación (las
 * demás no se ven en el teléfono), así que 3 es el tope real.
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
     * Acciones que se ven en la notificación: las del filtro
     * (máx. 3, con la etiqueta acortada para que quepa) y, solo si
     * son menos de 3, "Ver chat" al final completando. Nunca más
     * de 3 en total (tope de Android).
     */
    fun displayActionsFor(notification: FcmNotification): List<NotificationDisplayAction> {
        val out = mutableListOf<NotificationDisplayAction>()
        for (action in notification.actions.take(MAX_ACTIONS)) {
            out += NotificationDisplayAction.Filter(
                label = shortenLabel(action.label),
                stepId = action.stepId
            )
        }
        if (out.size < MAX_ACTIONS) {
            out += NotificationDisplayAction.OpenChat(VIEW_CHAT_LABEL)
        }
        return out.take(MAX_ACTIONS)
    }
}

package com.hugo.whatsappcrm

/**
 * Selector de emojis de la barra de texto (v2.4.1) + inserción en el
 * cursor. Kotlin puro, sin Compose ni Android, para poder probarlo en
 * JVM sin Gradle (ver V241Test).
 *
 * Los emojis de esta lista son CONTENIDO que el usuario escribe en
 * su mensaje, como el texto de los mensajes de los clientes: NO son
 * iconos de la interfaz. Por eso viven en este archivo y no en
 * AppScreens.kt: el grep de "cero emojis como icono" (V240Test)
 * escanea los archivos de UI, y esta lista no es un icono.
 *
 * El selector es una cuadrícula dentro de la app (LazyVerticalGrid
 * en AppScreens.kt, 8 columnas): al tocar un emoji se inserta en el
 * campo de texto donde esté el cursor (o sustituye la selección),
 * sin tocar el teclado normal ni el envío.
 */
object EmojiData {

    /** Alto del panel del selector (dp) y columnas de la cuadrícula. */
    const val PANEL_HEIGHT_DP = 248
    const val COLUMNS = 8

    /** Emojis del selector, los más usados primero. Sin ZWJ ni banderas. */
    val EMOJIS: List<String> = listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣",
        "😊", "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰",
        "😘", "😗", "😙", "😚", "😋", "😛", "😝", "😜",
        "🤪", "🤨", "🧐", "🤓", "😎", "🥸", "🤩", "🥳",
        "😏", "😒", "😞", "😔", "😟", "😕", "🙁", "☹️",
        "😣", "😖", "😫", "😩", "🥺", "😢", "😭", "😤",
        "😠", "😡", "🤬", "🤯", "😳", "🥵", "🥶", "😱",
        "😨", "😰", "😥", "😓", "🤗", "🤔", "🤭", "🤫",
        "🤥", "😶", "😐", "😑", "😬", "🙄", "😯", "😦",
        "😧", "😮", "😲", "🥱", "😴", "🤤", "😪", "😵",
        "🤐", "🥴", "🤢", "🤮", "🤧", "😷", "🤒", "🤕",
        "🤑", "🤠", "😈", "👿", "👹", "👺", "🤡", "💩",
        "👻", "💀", "☠️", "👽", "👾", "🤖", "🎃", "😺",
        "😸", "😹", "😻", "😼", "😽", "🙀", "😿", "😾",
        "👍", "👎", "👌", "🤌", "🤏", "✌️", "🤞", "🤟",
        "🤘", "🤙", "👈", "👉", "👆", "👇", "☝️", "✋",
        "🤚", "🖐️", "🖖", "👋", "💪", "🙏", "✍️", "👏",
        "🙌", "🤝", "💅", "👊", "✊", "🤛", "🤜", "👐",
        "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍",
        "💔", "💕", "💞", "💓", "💗", "💖", "💘", "💝",
        "🔥", "✨", "⭐", "🌟", "💥", "💫", "🎉", "🎊",
        "💯", "✅", "❌", "💤", "🎂", "🎁", "🎈", "🌹",
        "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼",
        "🐨", "🐯", "🦁", "🐮", "🐷", "🐸", "🐵", "🙈",
        "🍕", "🍔", "🍟", "🌭", "🍿", "🍩", "🍪", "🍫",
        "☕", "🍺", "🍷", "⚽", "🏀", "🎮", "🎵", "🎶"
    )

    /** Resultado de insertar: el texto nuevo y dónde queda el cursor. */
    data class Insertion(val text: String, val cursor: Int)

    /**
     * Inserta [emoji] en [text] en la posición del cursor
     * ([selStart]..[selEnd]; si hay selección, la sustituye).
     * Los índices fuera de rango se ajustan al texto, nunca se
     * rompe nada: con el cursor al final, el emoji va al final.
     */
    fun insert(text: String, selStart: Int, selEnd: Int, emoji: String): Insertion {
        val s = selStart.coerceIn(0, text.length)
        val e = selEnd.coerceIn(s, text.length)
        val out = text.substring(0, s) + emoji + text.substring(e)
        return Insertion(out, s + emoji.length)
    }
}

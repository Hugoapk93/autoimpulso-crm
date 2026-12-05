package com.hugo.whatsappcrm

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Clasificación del fallo de red (v2.2.0, pedido 2: error rojo de la
 * captura -> escáner QR automático).
 *
 * La captura de Hugo mostraba en la lista, en rojo:
 * "Sin conexión con el servidor: Unable to resolve host
 * featured-began-terminal-adapter.trycloudflare.com... No address
 * associated with hostname". Eso es un host MUERTO: el túnel de
 * Cloudflare ya no existe (el túnel cambia de URL al reiniciarse o al
 * caerse) y ningún reintento lo va a resucitar; la única salida es
 * escanear un QR nuevo en el panel. En cambio, un timeout aislado (sin
 * internet un momento) NO es eso: la red vuelve sola y la vinculación
 * sigue valiendo.
 *
 * Reglas (puras, sin Android, para probarlas en JVM):
 *  - UNRESOLVABLE_HOST: UnknownHostException, o el mensaje trae
 *    "Unable to resolve host" / "No address associated with hostname".
 *    El DNS dice que ese host ya no existe -> ir al escáner.
 *  - UNREACHABLE_HOST: ConnectException ("Connection refused",
 *    "failed to connect"): el host resuelve pero nada escucha ahí
 *    (túnel caído, bot apagado) -> ir al escáner.
 *  - TRANSIENT: SocketTimeoutException ("timeout", "timed out") o
 *    cualquier otro IOException sin señal de host muerto: fallo
 *    pasajero -> quedarse en la lista, NO borrar la vinculación,
 *    NO ir al escáner.
 *
 * shouldOpenScanner() es true solo para los dos primeros. NUNCA se
 * borra el vínculo guardado por un fallo de red: el borrado solo pasa
 * cuando /api/mobile/me dice NOT_LINKED (bot reiniciado o desvinculado
 * a mano) o cuando Hugo pulsa "Desvincular" en Configuración.
 */
enum class ConnectionFailureKind {
    UNRESOLVABLE_HOST,
    UNREACHABLE_HOST,
    TRANSIENT
}

object ConnectionFailure {

    fun classify(error: Throwable?): ConnectionFailureKind {
        var current: Throwable? = error
        while (current != null) {
            when (current) {
                is UnknownHostException -> return ConnectionFailureKind.UNRESOLVABLE_HOST
                is SocketTimeoutException -> return ConnectionFailureKind.TRANSIENT
                is ConnectException -> return ConnectionFailureKind.UNREACHABLE_HOST
            }
            val msg = (current.message ?: "").lowercase()
            if (msg.contains("unable to resolve host") ||
                msg.contains("no address associated with hostname") ||
                msg.contains("unknownhost") ||
                msg.contains("unable to resolve")
            ) return ConnectionFailureKind.UNRESOLVABLE_HOST
            if (msg.contains("connection refused") ||
                msg.contains("failed to connect") ||
                msg.contains("connection reset")
            ) return ConnectionFailureKind.UNREACHABLE_HOST
            if (msg.contains("timeout") || msg.contains("timed out")) {
                return ConnectionFailureKind.TRANSIENT
            }
            current = current.cause
        }
        // Sin excepción o sin señal: fallo pasajero por defecto. Mejor
        // quedarse en la lista que mandar al escáner por un fallo que
        // no se entiende (y jamás borrar el vínculo por él).
        return ConnectionFailureKind.TRANSIENT
    }

    /** ¿Este fallo manda directo al escáner QR (sin borrar el vínculo)? */
    fun shouldOpenScanner(kind: ConnectionFailureKind): Boolean =
        kind == ConnectionFailureKind.UNRESOLVABLE_HOST ||
            kind == ConnectionFailureKind.UNREACHABLE_HOST

    fun shouldOpenScanner(error: Throwable?): Boolean =
        shouldOpenScanner(classify(error))
}

/**
 * Registro interno del último fallo de conexión (v2.2.0, pedido 2):
 * el texto del error ya NO se pinta en rojo en la lista; se guarda
 * aquí (en memoria, últimos 20) y se puede ver en Configuración >
 * "Registro de conexión". Solo guarda el mensaje de la excepción
 * (host, tipo de fallo); nunca el token ni la URL con credenciales.
 */
data class ConnectionLogEntry(
    val epochMs: Long,
    val kind: ConnectionFailureKind,
    val detail: String
)

class ConnectionLog(private val maxEntries: Int = 20) {
    private val entries = ArrayDeque<ConnectionLogEntry>()

    fun record(kind: ConnectionFailureKind, detail: String, nowMs: Long = System.currentTimeMillis()) {
        val clean = detail.trim().take(300)
        if (clean.isEmpty()) return
        entries.addLast(ConnectionLogEntry(nowMs, kind, clean))
        while (entries.size > maxEntries) entries.removeFirst()
    }

    fun record(error: Throwable?, nowMs: Long = System.currentTimeMillis()) {
        val kind = ConnectionFailure.classify(error)
        val detail = error?.message ?: error?.javaClass?.simpleName ?: "Error de red"
        record(kind, detail, nowMs)
    }

    val last: ConnectionLogEntry? get() = entries.lastOrNull()
    fun all(): List<ConnectionLogEntry> = entries.toList()
    fun isEmpty(): Boolean = entries.isEmpty()
    fun clear() = entries.clear()
}

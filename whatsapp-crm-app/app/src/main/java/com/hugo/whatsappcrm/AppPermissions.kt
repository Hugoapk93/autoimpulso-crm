package com.hugo.whatsappcrm

import android.Manifest
import android.os.Build

/**
 * Permisos que pide la app al arrancar (v2.2.0, pedido 4), en el
 * primer arranque, con explicación breve en español, ANTES de llegar
 * al escáner o a la lista.
 *
 *  - POST_NOTIFICATIONS (Android 13+, SDK 33): para que se vean los
 *    avisos FCM de cliente nuevo y de filtro. Con targetSdk 30 el
 *    sistema lo concede solo al instalar en Android 13, pero se pide
 *    igual por si el teléfono lo revocó; en Android 12 o menos no
 *    existe este permiso y no se pide.
 *  - CAMERA: para leer el QR de vinculación (sin ella no se puede
 *    escanear; el escáner lo vuelve a pedir cuando toque usarlo).
 *
 * Orden de petición (v2.4.3, defecto 2): DE UNO EN UNO, primero
 * NOTIFICACIONES y después CÁMARA (ver permissionRequestOrder).
 * Antes se pedían los dos juntos y al permitir la cámara el
 * escáner arrancaba solo sin dar chance a las notificaciones. Si
 * el usuario niega uno, se sigue con el siguiente sin crashear y
 * sin abrir la cámara; al final se entra a la app igual.
 *
 * Si el usuario los niega, la app sigue funcionando en lo que pueda
 * (lista y chat sin notificaciones; escáner con su propio aviso de
 * "sin permiso de cámara") y puede volver a pedirlos cuando toque
 * usar la cámara o las notificaciones. Nunca se crashea por un
 * permiso negado y nunca se bloquea la entrada a la app.
 *
 * La decisión de "ya se pidió una vez" vive en SecureStore
 * (permissionsAsked) para no preguntar en cada arranque.
 */
object AppPermissions {

    /**
     * Cadena literal, no Manifest.permission.POST_NOTIFICATIONS: ese
     * permiso no existe en el android.jar de API 30 que usa la suite
     * unitaria sin Gradle, y este archivo es puro (debe compilar ahí).
     * En el teléfono vale lo mismo ("android.permission.POST_NOTIFICATIONS").
     */
    const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"

    /** Micrófono (v2.3.0): para grabar audios en el chat. Se pide al
     * tocar el micrófono, no en el primer arranque (como la cámara
     * del escáner, que también se vuelve a pedir cuando toca usarla).
     * Manifest.permission.RECORD_AUDIO sí existe en API 30. */
    val RECORD_AUDIO = Manifest.permission.RECORD_AUDIO

    /** Permisos a pedir según la versión de Android del teléfono. */
    fun requiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        val out = mutableListOf(Manifest.permission.CAMERA)
        if (sdkInt >= 33) out += POST_NOTIFICATIONS
        return out
    }

    /**
     * Orden en que se piden los permisos (v2.4.3, defecto 2): DE UNO
     * EN UNO, primero NOTIFICACIONES (solo en SDK 33+, donde existe)
     * y después CÁMARA. En SDK menor no existe el permiso de
     * notificaciones y solo se pide la cámara. Este orden es el que
     * manda la puerta de permisos; requiredPermissions() sigue
     * existiendo como el CONJUNTO de permisos que tocan (lo usa
     * anyMissing), sin orden de petición.
     */
    fun permissionRequestOrder(sdkInt: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdkInt >= 33) listOf(POST_NOTIFICATIONS, Manifest.permission.CAMERA)
        else listOf(Manifest.permission.CAMERA)

    /** ¿Falta alguno de los que tocan en esta versión? */
    fun anyMissing(granted: Set<String>, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        requiredPermissions(sdkInt).any { it !in granted }

    const val EXPLANATION_TITLE = "Permisos para que la app funcione"
    const val EXPLANATION_BODY =
        "La app necesita las notificaciones para avisarte cuando llegue un cliente nuevo " +
            "o un cliente entre en un filtro, y la cámara para leer el QR de vinculación. Sin ellos, la app sigue " +
            "funcionando, pero no podrás recibir avisos ni escanear el QR."
    const val CAMERA_LINE = "Cámara: para leer el QR de Configuración > Móvil."
    const val NOTIFICATIONS_LINE = "Notificaciones: para avisarte de clientes nuevos y filtros."
    const val MIC_LINE = "Micrófono: para grabar audios en el chat (se pide al tocar el micrófono)."
}

// ------------------------------------------------- máquina de la puerta
/**
 * Estado de un permiso dentro de la puerta (v2.4.4).
 *
 *  - PENDING: aún no se ha pedido ni se ha saltado en esta pasada.
 *  - GRANTED: concedido (ya lo estaba, o el usuario dijo que sí).
 *  - DENIED: el usuario dijo que no en el diálogo del sistema; el
 *    sistema lo volvería a mostrar si se pidiera otra vez
 *    (shouldShowRequestPermissionRationale == true).
 *  - BLOCKED: negado ANTES y el sistema ya no muestra el diálogo
 *    (el resultado fue false con shouldShowRequestPermissionRationale
 *    == false): pedirlo otra vez devolvería false al instante sin
 *    mostrar nada, así que no se relanza y se ofrece ir a Ajustes.
 */
enum class GatePermissionState { PENDING, GRANTED, DENIED, BLOCKED }

/** Fase de la puerta de permisos (v2.4.4). */
enum class GatePhase { WAITING, ASKING, SUMMARY, DONE }

/**
 * Lo que la puerta debe hacer ahora; lo ejecuta el Composable, la
 * máquina solo decide (Kotlin puro, sin Android ni Compose).
 */
sealed class GateAction {
    /** Lanzar el diálogo del sistema para este permiso y esperar SU respuesta. */
    data class Launch(val permission: String) : GateAction()
    /** Mostrar el resumen (algún permiso quedó negado o bloqueado). */
    object ShowSummary : GateAction()
    /** Entrar a la app (todo concedido, o el usuario tocó Continuar). */
    object EnterApp : GateAction()
}

/** Decisión pura antes de lanzar un permiso (v2.4.4). */
enum class GateDecision { LAUNCH, SKIP_GRANTED, BLOCKED }

/**
 * Máquina de estados de la puerta de permisos (v2.4.4, Kotlin puro:
 * se prueba sin Compose; el Composable solo le pasa
 * checkSelfPermission y shouldShowRequestPermissionRationale como
 * lambdas y ejecuta la acción que devuelve).
 *
 * Reglas (las del video de Hugo, 2026-12-06):
 *  - NADA se lanza antes de tocar "Permitir": la máquina nace en
 *    WAITING y solo start() la mueve a ASKING.
 *  - Un solo lanzador secuencial: cada Launch se dispara solo cuando
 *    llega la respuesta del anterior (onPermissionResult); el botón
 *    "Permitir" queda deshabilitado mientras se espera respuesta.
 *  - Antes de lanzar cada permiso: si ya está concedido se salta en
 *    silencio y se registra como GRANTED; si ya se pidió en esta
 *    sesión y el sistema ya no mostraría diálogo (rationale false),
 *    se marca BLOCKED y NO se relanza.
 *  - Un resultado false con rationale false es BLOQUEADO, no un
 *    "no" normal: la secuencia se DETIENE y se muestra el resumen
 *    con "Ir a Ajustes" en vez de disparar el siguiente diálogo
 *    (eso era el video: el falso silencioso de notificaciones
 *    disparaba al instante el diálogo de la cámara). Un "no" normal
 *    (rationale true) es DENIED y la secuencia sigue con el
 *    siguiente permiso.
 *  - Si al acabarse la lista todo está concedido, se entra directo
 *    (EnterApp) sin resumen; si algo quedó negado o bloqueado, se
 *    muestra el resumen y solo ahí sale el aviso rojo.
 */
class PermissionGateMachine(val permissions: List<String>) {

    var phase: GatePhase = GatePhase.WAITING
        private set

    private var nextIndex = -1
    private val askedThisSession = mutableSetOf<String>()
    private val _states = LinkedHashMap<String, GatePermissionState>()
    private var isGrantedFn: (String) -> Boolean = { false }
    private var showRationaleFn: (String) -> Boolean = { false }

    init {
        permissions.forEach { _states[it] = GatePermissionState.PENDING }
    }

    /** Estado por permiso (copia). */
    val states: Map<String, GatePermissionState> get() = _states.toMap()

    /** Permisos concedidos hasta ahora. */
    val granted: Set<String>
        get() = _states.filterValues { it == GatePermissionState.GRANTED }.keys

    /** ¿Quedó algo negado o bloqueado? */
    val hasProblem: Boolean
        get() = _states.values.any {
            it == GatePermissionState.DENIED || it == GatePermissionState.BLOCKED
        }

    companion object {
        /**
         * Decisión pura antes de lanzar un permiso: concedido se
         * salta; pedido antes en esta sesión y sin rationale (el
         * sistema ya no mostraría diálogo) es BLOQUEADO y no se
         * lanza; en cualquier otro caso se lanza el diálogo.
         */
        fun decide(isGranted: Boolean, askedBefore: Boolean, showRationale: Boolean): GateDecision =
            when {
                isGranted -> GateDecision.SKIP_GRANTED
                askedBefore && !showRationale -> GateDecision.BLOCKED
                else -> GateDecision.LAUNCH
            }
    }

    /**
     * Arranca la secuencia (solo desde WAITING, es decir, solo
     * cuando el usuario toca "Permitir"). Devuelve null si ya
     * arrancó (doble toque ignorado).
     */
    fun start(
        isGranted: (String) -> Boolean,
        showRationale: (String) -> Boolean
    ): GateAction? {
        if (phase != GatePhase.WAITING) return null
        isGrantedFn = isGranted
        showRationaleFn = showRationale
        phase = GatePhase.ASKING
        nextIndex = 0
        return advance()
    }

    /**
     * Respuesta del diálogo del sistema para [permission].
     * [showRationale] es shouldShowRequestPermissionRationale
     * leído DESPUÉS del resultado. Devuelve null si la secuencia
     * ya no está esperando una respuesta (callback tardío).
     */
    fun onPermissionResult(
        permission: String,
        granted: Boolean,
        showRationale: Boolean
    ): GateAction? {
        if (phase != GatePhase.ASKING) return null
        if (granted) {
            _states[permission] = GatePermissionState.GRANTED
            nextIndex++
            return advance()
        }
        if (!showRationale) {
            // Falso silencioso: el sistema ya no muestra el diálogo
            // para este permiso. No se sigue con el siguiente
            // diálogo: se para y se explica en el resumen.
            _states[permission] = GatePermissionState.BLOCKED
            phase = GatePhase.SUMMARY
            return GateAction.ShowSummary
        }
        _states[permission] = GatePermissionState.DENIED
        nextIndex++
        return advance()
    }

    /** El usuario tocó "Continuar" en el resumen: entrar a la app. */
    fun onContinue(): GateAction {
        phase = GatePhase.DONE
        return GateAction.EnterApp
    }

    /** El usuario tocó "Continuar sin permisos": entrar a la app. */
    fun skipAll(): GateAction {
        phase = GatePhase.DONE
        return GateAction.EnterApp
    }

    /** Avanza por la lista: salta concedidos, lanza el siguiente o termina. */
    private fun advance(): GateAction {
        while (nextIndex in permissions.indices) {
            val permission = permissions[nextIndex]
            when (
                decide(
                    isGrantedFn(permission),
                    permission in askedThisSession,
                    showRationaleFn(permission)
                )
            ) {
                GateDecision.SKIP_GRANTED -> {
                    _states[permission] = GatePermissionState.GRANTED
                    nextIndex++
                }
                GateDecision.BLOCKED -> {
                    _states[permission] = GatePermissionState.BLOCKED
                    phase = GatePhase.SUMMARY
                    return GateAction.ShowSummary
                }
                GateDecision.LAUNCH -> {
                    askedThisSession += permission
                    return GateAction.Launch(permission)
                }
            }
        }
        return if (hasProblem) {
            phase = GatePhase.SUMMARY
            GateAction.ShowSummary
        } else {
            phase = GatePhase.DONE
            GateAction.EnterApp
        }
    }
}

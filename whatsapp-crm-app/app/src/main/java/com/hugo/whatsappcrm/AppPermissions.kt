package com.hugo.whatsappcrm

import android.Manifest
import android.os.Build

/**
 * Permisos de la app (v2.4.6): SIN pantalla previa de permisos.
 *
 * Hugo eliminó la puerta de permisos previa porque
 * no pedía los permisos de verdad y su estado quedaba viejo tras
 * activar permisos en Ajustes. Ahora, al arrancar la secuencia
 * nueva (una vez tras actualizar / en el primer arranque), se
 * fuerzan los diálogos del sistema en este orden, uno esperando la
 * respuesta del anterior y sin pantallas intermedias de la app:
 *
 *  1. CÁMARA: diálogo del sistema y, si no hay vínculo, se abre la
 *     cámara del escáner QR. Ese es el primer paso.
 *  2. Se deja tomar el QR: notificaciones y micrófono NO se piden
 *     encima del escáner.
 *  3. NOTIFICACIONES (Android 13+) y 4. MICRÓFONO: diálogos del
 *     sistema lanzados en automático justo cuando el escaneo se
 *     cierra y la interfaz principal ya abre (o al abrir la
 *     interfaz si ya había vínculo), sin esperar un cliente nuevo.
 *
 * Un permiso ya concedido NO se vuelve a pedir (se salta en
 * silencio). Si el usuario niega uno, la secuencia sigue con el
 * siguiente y la app funciona en lo que pueda: sin cámara no
 * escanea, sin notificaciones no avisa y sin micrófono no graba.
 * Al usar la cámara (escáner) o el micrófono (chat) sin permiso,
 * se vuelve a pedir en ese momento. Si el sistema ya no muestra
 * el diálogo (negado permanente), Android devuelve false sin
 * diálogo: la secuencia sigue sin bloquearse y sin textos rojos.
 *
 * El estado se vuelve a revisar al volver de Ajustes (onResume en
 * MainActivity + refresh() de la máquina + re-chequeo en el
 * escáner): activar un permiso en Ajustes se reconoce al regresar.
 */
object AppPermissions {

    /**
     * Cadena literal, no Manifest.permission.POST_NOTIFICATIONS: ese
     * permiso no existe en el android.jar de API 30 que usa la suite
     * unitaria sin Gradle, y este archivo es puro (debe compilar ahí).
     * En el teléfono vale lo mismo ("android.permission.POST_NOTIFICATIONS").
     */
    const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"

    /** Micrófono: tercer permiso de la secuencia de arranque; también
     * se vuelve a pedir al tocar el micrófono en el chat si falta. */
    val RECORD_AUDIO = Manifest.permission.RECORD_AUDIO

    /**
     * Orden de petición (v2.4.5): CÁMARA -> NOTIFICACIONES (solo en
     * SDK 33+, donde existe) -> MICRÓFONO. En SDK menor no existe el
     * permiso de notificaciones: CÁMARA -> MICRÓFONO.
     */
    fun permissionRequestOrder(sdkInt: Int = Build.VERSION.SDK_INT): List<String> =
        if (sdkInt >= 33) {
            listOf(Manifest.permission.CAMERA, POST_NOTIFICATIONS, RECORD_AUDIO)
        } else {
            listOf(Manifest.permission.CAMERA, RECORD_AUDIO)
        }

    /** Conjunto de permisos que tocan en esta versión (mismo orden). */
    fun requiredPermissions(sdkInt: Int = Build.VERSION.SDK_INT): List<String> =
        permissionRequestOrder(sdkInt)

    /** ¿Falta alguno de los que tocan en esta versión? */
    fun anyMissing(granted: Set<String>, sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        requiredPermissions(sdkInt).any { it !in granted }
}

// -------------------------------------- máquina de la secuencia nueva
/** Estado de un permiso en la secuencia de arranque (v2.4.5). */
enum class StartupPermissionState { PENDING, GRANTED, DENIED }

/** Fase de la secuencia de arranque (v2.4.5). */
enum class StartupPhase { IDLE, ASKING, OPENING_SCANNER, WAITING_INTERFACE, DONE }

/** Lo que el anfitrión Compose debe hacer ahora (Kotlin puro). */
sealed class StartupAction {
    /** Lanzar el diálogo del sistema para este permiso y esperar SU respuesta. */
    data class Launch(val permission: String) : StartupAction()
    /** Abrir la cámara del escáner QR (paso tras la cámara, sin vínculo). */
    object OpenScanner : StartupAction()
    /**
     * Esperar a que el escaneo se cierre y la interfaz principal ya
     * abra (v2.4.6): notificaciones y micrófono NO se piden encima
     * del escáner; el anfitrión avisa con onInterfaceOpened().
     */
    object WaitForInterface : StartupAction()
    /** Secuencia terminada: seguir en la app, sin pantalla de permisos. */
    object Done : StartupAction()
}

/**
 * Máquina de estados de la secuencia de permisos de arranque
 * (v2.4.5, Kotlin puro: se prueba sin Compose; el anfitrión solo le
 * pasa checkSelfPermission como lambda y ejecuta la acción).
 *
 * Reglas (video y pedido de Hugo, 2026-12-07):
 *  - Sin pantalla previa: start() se llama al arrancar y la primera
 *    acción es el diálogo de CÁMARA (o abrir el escáner si ya está
 *    concedida y no hay vínculo).
 *  - Tras el paso de la cámara, si [openScannerAfterCamera] (no hay
 *    vínculo), la acción siguiente es OpenScanner; el anfitrión abre
 *    la cámara del QR y avisa con onScannerOpened(), y la máquina
 *    ESPERA (WAITING_INTERFACE): NOTIFICACIONES y MICRÓFONO solo se
 *    lanzan cuando el anfitrión avisa onInterfaceOpened() (escaneo
 *    cerrado e interfaz principal visible).
 *  - Un solo lanzador secuencial: cada Launch espera la respuesta
 *    del anterior (onPermissionResult); ningún diálogo se dispara
 *    en paralelo ni antes de tiempo.
 *  - Concedido se salta en silencio: no se vuelve a pedir.
 *  - Negado (incluido el falso silencioso de un negado permanente)
 *    NO bloquea: se registra DENIED y se sigue con el siguiente.
 *    Sin resumen, sin texto rojo y sin pantalla de permisos.
 *  - refresh() re-revisa el estado real (p. ej. al volver de
 *    Ajustes): lo que ahora esté concedido pasa a GRANTED aunque
 *    antes figurara DENIED o PENDING. Nunca degrada un GRANTED.
 */
class StartupPermissionMachine(
    val permissions: List<String>,
    val openScannerAfterCamera: Boolean
) {
    var phase: StartupPhase = StartupPhase.IDLE
        private set

    private var nextIndex = -1
    private var scannerStepDone = false
    private var isGrantedFn: (String) -> Boolean = { false }
    private val _states = LinkedHashMap<String, StartupPermissionState>()

    init {
        permissions.forEach { _states[it] = StartupPermissionState.PENDING }
    }

    val states: Map<String, StartupPermissionState> get() = _states.toMap()

    val granted: Set<String>
        get() = _states.filterValues { it == StartupPermissionState.GRANTED }.keys

    /** Arranca la secuencia (solo desde IDLE; doble arranque ignorado). */
    fun start(isGranted: (String) -> Boolean): StartupAction? {
        if (phase != StartupPhase.IDLE) return null
        isGrantedFn = isGranted
        phase = StartupPhase.ASKING
        nextIndex = 0
        return advance()
    }

    /**
     * Respuesta del diálogo del sistema para [permission]. Devuelve
     * null si la secuencia no estaba esperando esa respuesta.
     */
    fun onPermissionResult(permission: String, granted: Boolean): StartupAction? {
        if (phase != StartupPhase.ASKING) return null
        if (nextIndex !in permissions.indices) return null
        if (permissions[nextIndex] != permission) return null
        _states[permission] =
            if (granted) StartupPermissionState.GRANTED else StartupPermissionState.DENIED
        nextIndex++
        return advance()
    }

    /**
     * El anfitrión ya abrió la cámara del escáner QR (v2.4.6): NO
     * toca lanzar notificaciones todavía. Hugo quiere dejar tomar
     * el QR y pedir los otros permisos cuando el escaneo se cierre
     * y la interfaz ya abra: la máquina espera en WAITING_INTERFACE.
     */
    fun onScannerOpened(): StartupAction? {
        if (phase != StartupPhase.OPENING_SCANNER) return null
        scannerStepDone = true
        phase = StartupPhase.WAITING_INTERFACE
        return StartupAction.WaitForInterface
    }

    /**
     * La interfaz principal ya abrió (vinculación hecha, escaneo
     * cerrado): justo ahí se piden notificaciones y luego
     * micrófono, en ese orden. Si ya estaba vinculado de antes no
     * hay espera: la interfaz ya estaba abierta y advance() sigue
     * directo tras la cámara.
     */
    fun onInterfaceOpened(): StartupAction? {
        if (phase != StartupPhase.WAITING_INTERFACE) return null
        phase = StartupPhase.ASKING
        return advance()
    }

    /**
     * Re-revisa el estado real de los permisos (al volver de
     * Ajustes): lo concedido ahora se reconoce aunque antes
     * figurara negado o sin pedir. Devuelve el estado actualizado.
     */
    fun refresh(isGranted: (String) -> Boolean): Map<String, StartupPermissionState> {
        isGrantedFn = isGranted
        for (permission in permissions) {
            if (isGranted(permission)) {
                _states[permission] = StartupPermissionState.GRANTED
            }
        }
        return states
    }

    private fun advance(): StartupAction {
        while (nextIndex in permissions.indices) {
            // Paso del escáner: justo después de la cámara (índice 0)
            // y antes de notificaciones, solo si no hay vínculo.
            if (openScannerAfterCamera && !scannerStepDone && nextIndex >= 1) {
                phase = StartupPhase.OPENING_SCANNER
                return StartupAction.OpenScanner
            }
            val permission = permissions[nextIndex]
            if (_states[permission] == StartupPermissionState.GRANTED || isGrantedFn(permission)) {
                _states[permission] = StartupPermissionState.GRANTED
                nextIndex++
                continue
            }
            phase = StartupPhase.ASKING
            return StartupAction.Launch(permission)
        }
        // Lista acabada; si el escáner aún no se abrió (p. ej. solo
        // había cámara en la lista), se abre antes de terminar.
        if (openScannerAfterCamera && !scannerStepDone) {
            phase = StartupPhase.OPENING_SCANNER
            return StartupAction.OpenScanner
        }
        phase = StartupPhase.DONE
        return StartupAction.Done
    }
}

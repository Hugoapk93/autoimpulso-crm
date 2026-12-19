package com.hugo.whatsappcrm

/**
 * Estado de las secciones reales (v2.2.0, pedido 6): Flujo, Preguntas,
 * Agenda y Configuración. Puro Kotlin (sin Android ni Compose): la
 * MainActivity carga por REST y vuelca aquí; las pantallas Compose lo
 * leen. Sin datos falsos: mientras carga, `loading=true` y las listas
 * están vacías; si falla, `error` trae el mensaje y las listas quedan
 * como estaban (no se vacían con un error).
 */
class SectionsStore {

    var onChange: (() -> Unit)? = null

    @Volatile
    var flowSteps: List<FlowStep> = emptyList()
        private set

    @Volatile
    var flowLoading: Boolean = false
        private set

    @Volatile
    var flowError: String? = null
        private set

    @Volatile
    var keywords: List<KeywordRule> = emptyList()
        private set

    @Volatile
    var keywordsLoading: Boolean = false
        private set

    @Volatile
    var keywordsError: String? = null
        private set

    @Volatile
    var appointments: List<Appointment> = emptyList()
        private set

    @Volatile
    var agendaLoading: Boolean = false
        private set

    @Volatile
    var agendaError: String? = null
        private set

    @Volatile
    var settings: AppSettings? = null
        private set

    @Volatile
    var settingsLoading: Boolean = false
        private set

    @Volatile
    var settingsError: String? = null
        private set

    @Volatile
    var mobileStatus: MobileStatus? = null
        private set

    @Volatile
    var systemMessages: SystemMessagesData? = null
        private set

    @Volatile
    var systemMessagesLoading: Boolean = false
        private set

    @Volatile
    var systemMessagesError: String? = null
        private set

    @Volatile
    var backups: List<BackupFile> = emptyList()
        private set

    @Volatile
    var backupsLoaded: Boolean = false
        private set

    @Volatile
    var saving: Boolean = false
        private set

    /** Mensaje corto del último guardado (éxito o fallo), para el toast. */
    @Volatile
    var lastSaveMessage: String? = null
        private set

    private fun notifyChange() {
        try {
            onChange?.invoke()
        } catch (ignored: Exception) {
        }
    }

    fun setFlowLoading(loading: Boolean) {
        flowLoading = loading
        if (loading) flowError = null
        notifyChange()
    }

    fun applyFlow(steps: List<FlowStep>) {
        flowSteps = steps
        flowLoading = false
        flowError = null
        notifyChange()
    }

    fun setFlowError(message: String) {
        flowLoading = false
        flowError = message
        notifyChange()
    }

    fun setKeywordsLoading(loading: Boolean) {
        keywordsLoading = loading
        if (loading) keywordsError = null
        notifyChange()
    }

    fun applyKeywords(rules: List<KeywordRule>) {
        keywords = rules
        keywordsLoading = false
        keywordsError = null
        notifyChange()
    }

    fun setKeywordsError(message: String) {
        keywordsLoading = false
        keywordsError = message
        notifyChange()
    }

    fun setAgendaLoading(loading: Boolean) {
        agendaLoading = loading
        if (loading) agendaError = null
        notifyChange()
    }

    fun applyAgenda(list: List<Appointment>) {
        appointments = list
        agendaLoading = false
        agendaError = null
        notifyChange()
    }

    fun setAgendaError(message: String) {
        agendaLoading = false
        agendaError = message
        notifyChange()
    }

    fun setSettingsLoading(loading: Boolean) {
        settingsLoading = loading
        if (loading) settingsError = null
        notifyChange()
    }

    fun applySettings(value: AppSettings) {
        settings = value
        settingsLoading = false
        settingsError = null
        notifyChange()
    }

    fun setSettingsError(message: String) {
        settingsLoading = false
        settingsError = message
        notifyChange()
    }

    fun setSystemMessagesLoading(loading: Boolean) {
        systemMessagesLoading = loading
        if (loading) systemMessagesError = null
        notifyChange()
    }

    fun applySystemMessages(value: SystemMessagesData) {
        systemMessages = value
        systemMessagesLoading = false
        systemMessagesError = null
        notifyChange()
    }

    fun setSystemMessagesError(message: String) {
        systemMessagesLoading = false
        systemMessagesError = message
        notifyChange()
    }

    /**
     * Valor ya confirmado por el servidor, sin avisar cambio: la
     * pantalla ya lo pinta y avisar recrearía la composición,
     * sacando a Hugo de Mensajes del sistema al guardar un campo.
     */
    fun applySystemMessageValue(key: String, value: String) {
        val current = systemMessages ?: return
        systemMessages = current.copy(values = current.values + (key to value.trim()))
    }

    fun applyGlobalErrors(value: GlobalErrors) {
        val current = systemMessages ?: return
        systemMessages = current.copy(globalErrors = value)
    }

    fun applyBackups(list: List<BackupFile>) {
        backups = list
        backupsLoaded = true
        notifyChange()
    }

    fun applyMobileStatus(value: MobileStatus?) {
        mobileStatus = value
        notifyChange()
    }

    fun setSaving(saving: Boolean, message: String? = null) {
        this.saving = saving
        if (message != null) lastSaveMessage = message
        notifyChange()
    }
}

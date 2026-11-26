package com.hugo.whatsappcrm

import android.webkit.JavascriptInterface

/**
 * Puente que el panel web ya espera: `window.Android.getApiToken()`.
 * El panel lo usa como `x-api-token` en TODAS sus llamadas /api.
 * Devuelve el deviceToken guardado (nunca el API_TOKEN del panel: la app
 * no lo conoce ni lo ha conocido jamás).
 */
class WebAppInterface(private val tokenProvider: () -> String?) {

    @JavascriptInterface
    fun getApiToken(): String = tokenProvider() ?: ""
}

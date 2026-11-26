package com.hugo.whatsappcrm

import com.google.android.gms.tasks.Tasks
import com.google.firebase.messaging.FirebaseMessaging

/**
 * Obtiene el token FCM actual del dispositivo.
 *
 * Lanza Exception si Firebase no está configurado (sin google-services.json
 * real, sin Play Services, o sin token): quien llama debe capturarla y
 * seguir funcionando sin notificaciones, sin crashear. Se llama desde un
 * hilo de fondo: Tasks.await no se puede llamar en el hilo principal.
 */
object FcmTokenProvider {

    @Throws(Exception::class)
    fun getToken(): String {
        val task = FirebaseMessaging.getInstance().token
        return Tasks.await(task)
            ?: throw IllegalStateException("Firebase no devolvió token FCM")
    }
}

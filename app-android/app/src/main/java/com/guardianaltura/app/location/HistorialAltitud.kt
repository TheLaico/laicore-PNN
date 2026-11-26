package com.guardianaltura.app.location

import android.content.Context
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Guarda las lecturas de las últimas horas para no perder el ritmo de ascenso si se cierra la app. */
class HistorialAltitud(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("altitud", Context.MODE_PRIVATE)
    private val serializador = ListSerializer(Muestra.serializer())

    fun cargar(): List<Muestra> = try {
        prefs.getString(CLAVE, null)?.let { Json.decodeFromString(serializador, it) }.orEmpty()
    } catch (e: Exception) {
        emptyList()
    }

    fun guardar(muestras: List<Muestra>) {
        prefs.edit().putString(CLAVE, Json.encodeToString(serializador, muestras)).apply()
    }

    private companion object {
        const val CLAVE = "muestras"
    }
}

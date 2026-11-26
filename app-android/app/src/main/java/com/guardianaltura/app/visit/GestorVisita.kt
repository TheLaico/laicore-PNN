package com.guardianaltura.app.visit

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.guardianaltura.app.MainActivity
import kotlinx.serialization.json.Json
import java.time.Instant

/**
 * Guarda la visita activa y programa sus recordatorios.
 *
 * Usa alarmas inexactas (setAndAllowWhileIdle): pueden llegar unos minutos tarde, pero no
 * necesitan el permiso de alarmas exactas, que Android 14 niega por defecto.
 */
class GestorVisita(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("visita", Context.MODE_PRIVATE)

    fun actual(): Visita? = try {
        prefs.getString(CLAVE, null)?.let { Json.decodeFromString(Visita.serializer(), it) }
    } catch (e: Exception) {
        null
    }

    fun guardar(v: Visita) {
        prefs.edit().putString(CLAVE, Json.encodeToString(Visita.serializer(), v)).apply()
        programar(v)
    }

    fun terminar() {
        cancelarAlarmas()
        prefs.edit().remove(CLAVE).apply()
    }

    fun programar(v: Visita) {
        cancelarAlarmas()
        val am = app.getSystemService(AlarmManager::class.java)
        for ((tipo, cuando) in Recordatorios.pendientes(v, Instant.now())) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), intento(tipo))
        }
    }

    private fun cancelarAlarmas() {
        val am = app.getSystemService(AlarmManager::class.java)
        TipoRecordatorio.entries.forEach { am.cancel(intento(it)) }
    }

    private fun intento(tipo: TipoRecordatorio): PendingIntent =
        PendingIntent.getBroadcast(
            app,
            tipo.ordinal,
            Intent(app, ReceptorRecordatorio::class.java).putExtra(EXTRA_TIPO, tipo.name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        private const val CLAVE = "visita"
        const val EXTRA_TIPO = "tipo"
        const val CANAL = "recordatorios_regreso"

        fun crearCanal(context: Context) {
            val canal = NotificationChannel(CANAL, "Hora de regreso", NotificationManager.IMPORTANCE_HIGH)
                .apply { description = "Avisos para bajar a tiempo" }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        }
    }
}

/** Muestra la notificación de un recordatorio. */
class ReceptorRecordatorio : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val tipo = intent.getStringExtra(GestorVisita.EXTRA_TIPO)
            ?.let { runCatching { TipoRecordatorio.valueOf(it) }.getOrNull() } ?: return
        val visita = GestorVisita(context).actual() ?: return  // ya terminó la visita
        GestorVisita.crearCanal(context)

        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val abrir = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, GestorVisita.CANAL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(tipo.titulo)
            .setContentText("${visita.sendero} · ${tipo.texto}")
            .setStyle(NotificationCompat.BigTextStyle().bigText("${visita.sendero} · ${tipo.texto}"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(tipo.ordinal + 100, n)
    }
}

/** Las alarmas se borran al reiniciar el teléfono: se vuelven a programar. */
class ReceptorArranque : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val g = GestorVisita(context)
        g.actual()?.let(g::programar)
    }
}

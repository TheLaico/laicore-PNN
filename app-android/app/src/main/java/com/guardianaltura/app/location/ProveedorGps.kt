package com.guardianaltura.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper

/**
 * GPS del teléfono con LocationManager (no necesita Google Play Services ni internet:
 * el chip GPS sigue funcionando en modo avión).
 *
 * Nota: Location.altitude es altura sobre el elipsoide WGS84, no sobre el nivel del mar.
 * En Colombia la diferencia es de decenas de metros: irrelevante para umbrales de 2.500 m.
 */
class ProveedorGps(context: Context, private val alRecibir: (Muestra, Float?) -> Unit) {

    private val app = context.applicationContext
    private val lm = app.getSystemService(LocationManager::class.java)
    private var activo = false

    private val oyente = LocationListener { loc -> entregar(loc) }

    fun tienePermiso(): Boolean =
        app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun gpsEncendido(): Boolean = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)

    @SuppressLint("MissingPermission")
    fun iniciar(): Boolean {
        if (activo || !tienePermiso()) return activo
        lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { entregar(it) }
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, INTERVALO_MS, 0f, oyente, Looper.getMainLooper())
        activo = true
        return true
    }

    fun detener() {
        if (activo) lm.removeUpdates(oyente)
        activo = false
    }

    private fun entregar(loc: Location) {
        if (!loc.hasAltitude()) return
        val precision = if (loc.hasVerticalAccuracy()) loc.verticalAccuracyMeters else null
        // Lecturas con error vertical grande ensucian el ritmo de ascenso.
        if (precision != null && precision > PRECISION_MAX_M) return
        alRecibir(Muestra(loc.time, loc.altitude), precision)
    }

    companion object {
        const val INTERVALO_MS = 30_000L
        const val PRECISION_MAX_M = 50f
    }
}

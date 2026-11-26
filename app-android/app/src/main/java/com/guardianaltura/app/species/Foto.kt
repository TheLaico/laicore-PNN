package com.guardianaltura.app.species

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import java.io.ByteArrayOutputStream

/** Lado mayor de la foto que se le pasa al modelo: más grande no mejora y gasta memoria y tiempo. */
const val LADO_MAXIMO = 768

/** Abre una imagen de la galería sin cargarla entera en memoria. */
fun leerDeGaleria(context: Context, uri: Uri): Bitmap? = runCatching {
    val r = context.contentResolver
    val tam = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, tam) }
    var muestreo = 1
    while (maxOf(tam.outWidth, tam.outHeight) / (muestreo * 2) >= LADO_MAXIMO) muestreo *= 2
    val bmp = r.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestreo })
    } ?: return null
    reducir(girar(bmp, rotacionExif(context, uri)))
}.getOrNull()

private fun rotacionExif(context: Context, uri: Uri): Int = runCatching {
    context.contentResolver.openInputStream(uri)?.use {
        when (androidx.exifinterface.media.ExifInterface(it).getAttributeInt(
            androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION, 1,
        )) {
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
            androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } ?: 0
}.getOrDefault(0)

internal fun girar(b: Bitmap, grados: Int): Bitmap =
    if (grados == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(grados.toFloat()) }, true)

internal fun reducir(b: Bitmap): Bitmap {
    val lado = maxOf(b.width, b.height)
    if (lado <= LADO_MAXIMO) return b
    val f = LADO_MAXIMO.toFloat() / lado
    return Bitmap.createScaledBitmap(b, (b.width * f).toInt(), (b.height * f).toInt(), true)
}

fun aJpeg(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

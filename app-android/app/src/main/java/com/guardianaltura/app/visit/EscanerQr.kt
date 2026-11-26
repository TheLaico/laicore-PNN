package com.guardianaltura.app.visit

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Vista de cámara que llama [alLeer] una sola vez con el primer QR de visita válido. */
@Composable
fun EscanerQr(alLeer: (Visita) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val leido = remember { AtomicBoolean(false) }
    val analizador = remember { Executors.newSingleThreadExecutor() }
    val escaner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build(),
        )
    }
    val controlador = remember {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            setImageAnalysisAnalyzer(analizador) { imagen -> analizar(imagen, escaner, leido, context, alLeer) }
        }
    }

    DisposableEffect(lifecycleOwner) {
        controlador.bindToLifecycle(lifecycleOwner)
        onDispose {
            controlador.unbind()
            escaner.close()
            analizador.shutdown()
        }
    }

    AndroidView(
        factory = {
            PreviewView(it).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE  // no se sale del recuadro
                controller = controlador
            }
        },
        modifier = modifier.clipToBounds(),
    )
}

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
private fun analizar(
    imagen: ImageProxy,
    escaner: com.google.mlkit.vision.barcode.BarcodeScanner,
    leido: AtomicBoolean,
    context: android.content.Context,
    alLeer: (Visita) -> Unit,
) {
    val media = imagen.image
    if (media == null || leido.get()) {
        imagen.close()
        return
    }
    escaner.process(InputImage.fromMediaImage(media, imagen.imageInfo.rotationDegrees))
        .addOnSuccessListener { codigos ->
            val visita = codigos.firstNotNullOfOrNull { it.rawValue?.let(Visita::desdeQr) }
            if (visita != null && leido.compareAndSet(false, true)) {
                ContextCompat.getMainExecutor(context).execute { alLeer(visita) }
            }
        }
        .addOnCompleteListener { imagen.close() }
}

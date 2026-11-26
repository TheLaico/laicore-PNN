package com.guardianaltura.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import com.guardianaltura.app.ui.Inicio
import com.guardianaltura.app.ui.SeccionFotos
import com.guardianaltura.app.ui.SeccionSalud
import com.guardianaltura.app.ui.SeccionVisita
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import com.guardianaltura.app.ui.Hoja
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import com.guardianaltura.app.ui.GuardianViewModel
import com.guardianaltura.app.ui.Kumand
import com.guardianaltura.app.ui.PantallaCarga
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.saveable.rememberSaveable
import com.guardianaltura.app.ui.TemaKumandAI
import com.guardianaltura.app.visit.GestorVisita
import com.guardianaltura.app.visit.Visita

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // El paisaje de inicio llega hasta arriba, bajo la barra de estado (íconos claros).
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        GestorVisita.crearCanal(this)
        setContent {
            TemaKumandAI {
                val vm: GuardianViewModel = viewModel()
                // Solo al abrir la app: al girar el teléfono no se repite.
                var cargando by rememberSaveable { mutableStateOf(savedInstanceState == null) }
                Box(Modifier.fillMaxSize().background(Kumand.negro)) {
                    // El frailejón 3D se dibuja encima de toda la ventana: solo después de la carga.
                    Pantalla(vm, mostrarMascota = !cargando)
                    if (cargando) PantallaCarga(listo = vm.modeloRevisado, alTerminar = { cargando = false })
                }
            }
        }
    }
}

@Composable
fun Pantalla(vm: GuardianViewModel = viewModel(), mostrarMascota: Boolean = true) {
    var hoja by rememberSaveable { mutableStateOf<Hoja?>(null) }

    val permisoUbicacion = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.iniciarGps()
    }
    LaunchedEffect(Unit) {
        permisoUbicacion.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        )
    }

    // El inicio ocupa toda la pantalla; cámara, salud y visita se abren encima, a pantalla completa.
    BoxWithConstraints(Modifier.fillMaxSize().background(Kumand.negro)) {
        Inicio(vm, maxHeight, mostrarMascota, onAbrir = { hoja = it }, tapado = hoja != null)
        // Fotos de flora y fauna: la cámara ocupa toda la pantalla (no va en una hoja).
        AnimatedVisibility(
            visible = hoja == Hoja.ESPECIES,
            enter = fadeIn(tween(250)) + scaleIn(tween(300), initialScale = 0.96f),
            exit = fadeOut(tween(200)),
        ) {
            SeccionFotos(vm, onCerrar = { hoja = null })
        }
        // Salud también a pantalla completa, sobre papel.
        AnimatedVisibility(
            visible = hoja == Hoja.SALUD,
            enter = fadeIn(tween(250)) + scaleIn(tween(300), initialScale = 0.96f),
            exit = fadeOut(tween(200)),
        ) {
            SeccionSalud(vm, onCerrar = { hoja = null })
        }
        // Visita también a pantalla completa, sobre papel.
        AnimatedVisibility(
            visible = hoja == Hoja.VISITA,
            enter = fadeIn(tween(250)) + scaleIn(tween(300), initialScale = 0.96f),
            exit = fadeOut(tween(200)),
        ) {
            SeccionVisita(vm.visita, vm::guardarVisita, vm::terminarVisita, onCerrar = { hoja = null })
        }
    }
}

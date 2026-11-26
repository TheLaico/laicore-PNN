package com.guardianaltura.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardianaltura.app.visit.EscanerQr
import com.guardianaltura.app.visit.Recordatorios
import com.guardianaltura.app.visit.TipoRecordatorio
import com.guardianaltura.app.visit.Visita
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * Visita a pantalla completa sobre papel, como Salud. Sin visita: cómo funciona el registro y el botón para
 * escanear el QR de la estación. Con visita: el sendero, la hora de regreso y cuánto falta, los recordatorios y
 * el código para el check-out.
 */

private val HORA = DateTimeFormatter.ofPattern("h:mm a").withZone(ZoneId.systemDefault())
private val ROJO_VISITA = Color(0xFFB3261E)
private val AMBAR_VISITA = Color(0xFFC08A12)

@Composable
fun SeccionVisita(visita: Visita?, onLeida: (Visita) -> Unit, onTerminar: () -> Unit, onCerrar: () -> Unit) {
    BackHandler(onBack = onCerrar)
    IconosOscuros()
    Box(
        Modifier
            .fillMaxSize()
            .background(PAPEL)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .drawBehind { bordeParamo() },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(18.dp)
                .clip(RoundedCornerShape(6.dp))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BotonPapel("Volver", onClick = onCerrar) { Chevron() }
            }
            AnimatedContent(
                visita,
                transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
                label = "visita",
            ) { v ->
                Column(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (v == null) SinVisita(onLeida) else ConVisita(v, onTerminar)
                }
            }
        }
    }
}

@Composable
private fun SinVisita(onLeida: (Visita) -> Unit) {
    val context = LocalContext.current
    var escaneando by remember { mutableStateOf(false) }
    val permisoNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val permisoCamara = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        escaneando = ok
    }
    val leida = { v: Visita ->
        escaneando = false
        onLeida(v)
        if (Build.VERSION.SDK_INT >= 33) permisoNotif.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Etiqueta("TU VISITA", Modifier.padding(top = 8.dp))
    Text(
        "Registra tu entrada",
        fontFamily = Fraunces,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        color = TINTA,
        modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(18.dp))
    if (escaneando) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.2f)
                .clip(RoundedCornerShape(16.dp))
                .border(2.dp, Kumand.dorado, RoundedCornerShape(16.dp)),
        ) {
            EscanerQr(alLeer = leida, modifier = Modifier.fillMaxSize())
        }
        Text(
            "Apunta al QR que te dieron en la estación",
            fontSize = 14.sp,
            fontFamily = Montserrat,
            fontWeight = FontWeight.Medium,
            color = TINTA.copy(alpha = 0.75f),
            modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
        )
        Pastilla("Cancelar", onClick = { escaneando = false })
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Paso(1, "En la estación de entrada te registras con el guardaparques y recibes un código QR.")
            Paso(2, "Escanéalo aquí: KumandAI guarda tu sendero y tu hora de regreso.")
            Paso(3, "Te avisa una hora antes para que empieces a bajar, aunque no haya señal.")
            Paso(4, "Al salir, muestra tu código en la estación para el check-out.")
        }
        Spacer(Modifier.height(26.dp))
        BotonDorado("Escanear QR de la visita") {
            if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                escaneando = true
            } else {
                permisoCamara.launch(Manifest.permission.CAMERA)
            }
        }
        // Para mostrar la app sin la estación (por ejemplo en una demostración).
        Text(
            "Probar con una visita de ejemplo",
            fontSize = 12.sp,
            fontFamily = Montserrat,
            fontWeight = FontWeight.Medium,
            color = SALVIA_OSCURA,
            modifier = Modifier
                .padding(top = 14.dp)
                .clip(RoundedCornerShape(50))
                .clickable {
                    leida(Visita("K7P2QX", "Valle de las Tumbas", Instant.now().plus(Duration.ofHours(3)).toEpochMilli()))
                }
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ConVisita(v: Visita, onTerminar: () -> Unit) {
    var ahora by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(v) {
        while (true) {
            ahora = Instant.now()
            delay(20_000)
        }
    }
    var confirmarFin by remember { mutableStateOf(false) }
    val falta = Duration.between(ahora, v.regreso)
    val color = when {
        falta.isNegative -> ROJO_VISITA
        falta <= Recordatorios.ANTICIPACION -> AMBAR_VISITA
        else -> SALVIA_OSCURA
    }

    Etiqueta("VISITA EN CURSO", Modifier.padding(top = 8.dp))
    Text(
        v.sendero,
        fontFamily = Fraunces,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        color = TINTA,
        modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(22.dp))
    Etiqueta("REGRESO")
    Text(HORA.format(v.regreso), fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 52.sp, color = TINTA)
    Text(
        when {
            falta.isNegative -> "Tu hora de regreso pasó ${Recordatorios.tiempoRestante(v, ahora)}"
            falta <= Recordatorios.ANTICIPACION -> "Empieza a bajar: quedan ${Recordatorios.tiempoRestante(v, ahora).removePrefix("en ")}"
            else -> "Quedan ${Recordatorios.tiempoRestante(v, ahora).removePrefix("en ")}"
        },
        fontSize = 15.sp,
        fontFamily = Montserrat,
        fontWeight = FontWeight.SemiBold,
        color = color,
    )

    // Los dos recordatorios, tachados cuando ya pasaron.
    Spacer(Modifier.height(22.dp))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            TipoRecordatorio.EMPEZAR_A_BAJAR to v.regreso.minus(Recordatorios.ANTICIPACION),
            TipoRecordatorio.HORA_DE_REGRESO to v.regreso,
        ).forEach { (tipo, cuando) -> Recordatorio(tipo, cuando, pasado = !ahora.isBefore(cuando)) }
    }

    Spacer(Modifier.height(26.dp))
    Etiqueta("CÓDIGO PARA EL CHECK-OUT")
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        v.codigo.forEach { letra ->
            Box(
                Modifier
                    .size(width = 40.dp, height = 50.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .border(1.dp, Kumand.dorado.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(letra.toString(), fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = TINTA)
            }
        }
    }
    Text(
        "Muéstralo en la estación al salir. Si no haces el check-out, el guardaparques recibe una alerta.",
        fontSize = 12.sp,
        fontFamily = Montserrat,
        color = TINTA.copy(alpha = 0.55f),
        lineHeight = 17.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 10.dp),
    )

    Spacer(Modifier.height(24.dp))
    if (confirmarFin) {
        Text("¿Ya saliste del parque?", fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = TINTA)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pastilla("Sí, ya salí", onClick = { confirmarFin = false; onTerminar() })
            Pastilla("Todavía no", onClick = { confirmarFin = false })
        }
    } else {
        Pastilla("Terminar visita", onClick = { confirmarFin = true })
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Etiqueta(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto,
        fontSize = 11.sp,
        fontFamily = Montserrat,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.6.sp,
        color = Kumand.dorado,
        modifier = modifier,
    )
}

@Composable
private fun Paso(n: Int, texto: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).border(1.dp, Kumand.dorado, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$n", fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Kumand.dorado)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            texto,
            fontSize = 14.sp,
            fontFamily = Montserrat,
            fontWeight = FontWeight.Medium,
            color = TINTA,
            lineHeight = 20.sp,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun Recordatorio(tipo: TipoRecordatorio, cuando: Instant, pasado: Boolean) {
    val forma = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(if (pasado) Color.Transparent else Color.White)
            .border(1.dp, Color(0x1F17221E), forma)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            HORA.format(cuando),
            fontFamily = Fraunces,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = if (pasado) TINTA.copy(alpha = 0.4f) else TINTA,
            modifier = Modifier.width(92.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                tipo.titulo + if (pasado) " · ya pasó" else "",
                fontSize = 14.sp,
                fontFamily = Montserrat,
                fontWeight = FontWeight.SemiBold,
                color = if (pasado) TINTA.copy(alpha = 0.45f) else TINTA,
            )
            Text(
                tipo.texto,
                fontSize = 12.sp,
                fontFamily = Montserrat,
                color = TINTA.copy(alpha = if (pasado) 0.35f else 0.6f),
                lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun BotonDorado(texto: String, onClick: () -> Unit) {
    Text(
        texto,
        fontSize = 15.sp,
        fontFamily = Montserrat,
        fontWeight = FontWeight.SemiBold,
        color = Kumand.negro,
        modifier = Modifier
            .shadow(10.dp, RoundedCornerShape(50), ambientColor = Kumand.dorado, spotColor = Kumand.dorado)
            .clip(RoundedCornerShape(50))
            .background(Kumand.dorado)
            .clickable(onClick = onClick)
            .padding(horizontal = 30.dp, vertical = 14.dp),
    )
}

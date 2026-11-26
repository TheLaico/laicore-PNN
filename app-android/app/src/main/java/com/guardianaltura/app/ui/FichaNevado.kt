package com.guardianaltura.app.ui

import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardianaltura.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * Ficha de un nevado: al tocar su nombre en el inicio la cámara se acerca (EscenaParamo) y sube esta tarjeta
 * con fotos reales y datos. Los datos salen de ../../conocimiento/documentos (parque.md, historia-del-parque.md,
 * historia-volcan-ruiz-y-glaciares.md, senderos-sectores-y-rutas.md); las fotos son de Wikimedia Commons con
 * licencia libre (ver ../../docs/creditos-fotos-nevados.md): el crédito se muestra debajo de cada una.
 */

class FotoNevado(@DrawableRes val recurso: Int, val pie: String, val credito: String)

class InfoNevado(
    val nombre: String,
    val altura: String,
    val resumen: String,
    val datos: List<String>,
    val fotos: List<FotoNevado>,
    /** Lo que se le pregunta a KumandAI con el botón de la ficha. */
    val pregunta: String,
)

/** En el mismo orden que los nevados de la escena (EscenaParamo.NEVADOS). */
val FICHAS_NEVADOS = listOf(
    InfoNevado(
        nombre = "Nevado del Ruiz",
        altura = "Más de 5.300 m",
        resumen = "La cumbre más alta del parque y un volcán activo, vigilado día y noche.",
        datos = listOf(
            "Su nombre indígena era Kumanday, que suele traducirse como «nariz blanca»: de ahí viene el nombre KumandAI.",
            "En 1985 una erupción derritió parte de su glaciar y los lahares sepultaron Armero. Murieron más de 20.000 personas.",
            "Su actividad se informa con niveles de alerta por colores, y el acceso a la cumbre ha estado restringido durante años.",
            "Al pie está el Valle de las Tumbas, un paisaje de arena volcánica, rocas y frailejones a más de 4.000 m.",
        ),
        fotos = listOf(
            FotoNevado(R.drawable.nevado_ruiz_1, "La cumbre nevada del Ruiz", "Edgar from Ibagué · CC BY-SA 2.0"),
            FotoNevado(R.drawable.nevado_ruiz_2, "El Ruiz entre las nubes", "Iselcerv · CC0"),
            FotoNevado(R.drawable.nevado_ruiz_3, "Visto desde el Nevado del Tolima", "Gsilvaarias · CC BY-SA 4.0"),
        ),
        pregunta = "Cuéntame del Nevado del Ruiz",
    ),
    InfoNevado(
        nombre = "Nevado de Santa Isabel",
        altura = "Cerca de 4.950 m",
        resumen = "Su glaciar es de los que más rápido se están derritiendo en Colombia.",
        datos = listOf(
            "El ascenso se hace por el lado de Risaralda, de madrugada y solo con guía autorizado, hasta el borde del glaciar.",
            "Al hielo no se debe entrar: pisarlo lo daña y es peligroso por las grietas.",
            "Las dos fotos del glaciar Conejeras, de 2010 y de 2019, muestran cuánto hielo se perdió en nueve años.",
        ),
        fotos = listOf(
            FotoNevado(R.drawable.nevado_santa_isabel_1, "Vista panorámica de Santa Isabel", "Montoya Conde · CC BY-SA 4.0"),
            FotoNevado(R.drawable.nevado_santa_isabel_2, "Glaciar Conejeras en 2010", "JorgeLuiCeballos · CC BY 4.0"),
            FotoNevado(R.drawable.nevado_santa_isabel_3, "El mismo glaciar en 2019", "JorgeLuiCeballos · CC BY 4.0"),
        ),
        pregunta = "Cuéntame del Nevado de Santa Isabel",
    ),
    InfoNevado(
        nombre = "Nevado del Tolima",
        altura = "Unos 5.200 m",
        resumen = "Un volcán de forma casi cónica, el más perfecto de la cordillera.",
        datos = listOf(
            "Es uno de los tres nevados del parque que todavía conservan glaciar, junto con el Ruiz y Santa Isabel.",
            "Se llega en travesías de varios días desde el Valle de Cocora o desde Ibagué, pasando por bosques de niebla y páramos.",
            "Son rutas para personas con experiencia en montaña: con guía, buen equipo, permiso del parque y aclimatación.",
        ),
        fotos = listOf(
            FotoNevado(R.drawable.nevado_tolima_1, "El cono del Tolima sobre las nubes", "Alejandro Bayer Tamayo · CC BY-SA 2.0"),
            FotoNevado(R.drawable.nevado_tolima_2, "Con frailejones en primer plano", "Cesar21694 · CC BY-SA 4.0"),
            FotoNevado(R.drawable.nevado_tolima_3, "Al atardecer", "Dn.Flp · CC BY-SA 4.0"),
        ),
        pregunta = "Cuéntame del Nevado del Tolima",
    ),
)

/** Decodifica la foto fuera del hilo de la pantalla y reducida al ancho que se muestra (abrir la ficha no traba). */
@Composable
private fun fotoAsincrona(@DrawableRes recurso: Int, anchoPx: Int): ImageBitmap? {
    val contexto = LocalContext.current
    val foto by produceState<ImageBitmap?>(null, recurso) {
        value = withContext(Dispatchers.IO) {
            val r = contexto.resources
            val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(r, recurso, limites)
            var muestra = 1
            while (limites.outWidth / (muestra * 2) >= anchoPx) muestra *= 2
            BitmapFactory.decodeResource(r, recurso, BitmapFactory.Options().apply { inSampleSize = muestra })?.asImageBitmap()
        }
    }
    return foto
}

@Composable
fun FichaNevado(
    info: InfoNevado,
    onCerrar: () -> Unit,
    onPreguntar: (String) -> Unit,
    modifier: Modifier = Modifier,
    altoFoto: Dp = 170.dp,
) {
    val forma = RoundedCornerShape(14.dp)
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(18.dp, forma)
                .clip(forma)
                .background(PAPEL)
                .drawBehind { bordeParamo() }
                .padding(start = 26.dp, end = 26.dp, top = 24.dp, bottom = 22.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(info.nombre, fontFamily = Fraunces, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = TINTA)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    info.altura,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SALVIA_OSCURA,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .border(1.dp, SALVIA.copy(alpha = 0.7f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
            Text(info.resumen, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TINTA, lineHeight = 22.sp)

            // Fotos reales, deslizables, con su crédito.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                info.fotos.forEach { f ->
                    Column(Modifier.width(altoFoto * 1.45f)) {
                        val img = fotoAsincrona(f.recurso, 720)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(altoFoto)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SALVIA.copy(alpha = 0.18f)),
                        ) {
                            if (img != null) {
                                Image(img, contentDescription = f.pie, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(altoFoto))
                            }
                        }
                        Text(f.pie, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = TINTA, modifier = Modifier.padding(top = 4.dp))
                        Text("Foto: ${f.credito}", fontSize = 10.sp, fontStyle = FontStyle.Italic, color = TINTA.copy(alpha = 0.55f))
                    }
                }
            }

            info.datos.forEach { Consejo(it) }
            Pastilla("Preguntarle a KumandAI", onClick = { onPreguntar(info.pregunta) })
        }
        // Cerrar: arriba a la derecha.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 6.dp, y = (-6).dp)
                .size(34.dp)
                .shadow(6.dp, CircleShape)
                .clip(CircleShape)
                .background(PAPEL)
                .border(1.dp, Kumand.dorado.copy(alpha = 0.6f), CircleShape)
                .clickable(onClick = onCerrar)
                .semantics { contentDescription = "Cerrar" },
            contentAlignment = Alignment.Center,
        ) {
            Text("✕", fontSize = 14.sp, color = TINTA)
        }
    }
}

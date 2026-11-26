# Reporte de la noche (25 → 26 de noviembre)

Lo que se hizo mientras dormías, cómo se probó y qué queda para revisar antes de la presentación.
Todo se probó en la tablet (Redmi Pad Pro, en horizontal y en vertical). Los detalles técnicos están en
`app-android/README.md` (sección «26-nov (madrugada)»).

## Lo que pediste

| Pedido | Estado | Dónde |
|---|---|---|
| Tocar un nevado: que se acerque y muestre información y fotos reales | Hecho y probado | `ui/EscenaParamo.kt`, `ui/FichaNevado.kt` |
| Datos curiosos cada cierto tiempo en una burbuja tipo cómic | Hecho y probado | `ui/DatosCuriosos.kt` |
| Terminar de pulir Salud y Visita | Hecho y probado | `ui/SeccionSalud.kt`, `ui/SeccionVisita.kt` (nuevo) |
| Sin tirones ni retrasos al navegar | Mejorado mucho (medido) | `ui/EscenaParamo.kt` |
| Que el texto se escriba de corrido, sin pausas | Hecho (antes de la medianoche) | `ui/Escritura.kt` |
| Limpiar código y cosas que no se usan | Hecho | varios |
| Entrenar el modelo | Hecho: 21 especies (antes 18), instalado | `entrenamiento/`, `especies/` |
| Reporte | Este archivo | |
| Alarma en la tablet al terminar | Al final de la noche | |

## 1. Tocar un nevado

- En el inicio, los nombres **Ruiz**, **Santa Isabel** y **Tolima** se pueden tocar (el Tolima aparece al girar la
  vista con el dedo hacia la derecha). Los paramillos (Cisne, Quindío) siguen siendo solo referencia.
- La cámara gira y se acerca a la cumbre en 1,3 s, como un teleobjetivo; el frailejón se esconde mientras tanto.
- Sube una ficha con la altura, un resumen, **3 fotos reales** deslizables (con autor y licencia debajo) y 3–4 datos.
  En horizontal la ficha va a la izquierda y la cumbre a la derecha; en vertical la ficha va abajo.
- «Preguntarle a KumandAI» cierra la ficha y abre la charla con «Cuéntame del Nevado de …». Probado: responde con la
  altura y los datos del sendero.
- Se cierra con ✕ o con el botón atrás, y la cámara vuelve a su lugar.

**Fotos (descargadas de Wikimedia Commons, con permiso tuyo de «fotos reales»):** 9 fotos, 3 por nevado, bajadas como
miniaturas de 1280 px y guardadas en WebP de 19 a 220 KB (unos 900 KB en total dentro del APK). Todas tienen
licencia libre (CC0, CC BY 4.0, CC BY-SA 2.0/4.0). Autor, licencia y enlace de cada una:
`docs/creditos-fotos-nevados.md`. Las licencias CC BY y CC BY-SA piden mostrar el crédito: la app lo hace.

## 2. Datos curiosos en burbuja de cómic

- Cada ~30 s (el primero a los 9 s), si no hay charla, ficha ni otra pantalla abierta, sale una burbuja de cómic
  junto a la cara del frailejón con «¿SABÍAS QUE…?» y un dato que se escribe letra a letra. Dura 9 s. Tocarla la cierra.
- Son 20 datos fijos sacados de los documentos de `conocimiento/` (verifiqué cada uno contra el texto). **No usa el
  modelo**, a propósito: no le quita GPU a la charla y no puede inventar. Se pueden editar en `DATOS_CURIOSOS`.

## 3. Salud y Visita

- **Visita** era una hoja de Material con botones genéricos. Ahora es una pantalla completa sobre papel, igual que
  Salud: explica el registro en 4 pasos y tiene un botón dorado para escanear el QR. Con una visita activa muestra el
  sendero, la hora de regreso en grande, cuánto falta (verde; ámbar en la última hora; rojo si ya pasó), los dos
  recordatorios y el código de check-out en casillas, con confirmación para terminar la visita.
- Agregué **«Probar con una visita de ejemplo»** (Valle de las Tumbas, regreso en 3 h) para mostrarla en la
  hackatón sin la estación. Si no lo quieres, se quita en `SeccionVisita.kt`. La visita de prueba quedó terminada.
- **Salud**: sin GPS mostraba «— m»; ahora dice «Buscando señal…» y «Toca aquí para escribir la altitud». La barra
  de texto, el resultado y los síntomas ya no se estiran a todo el ancho de la tablet. Probé el triaje con dolor de
  cabeza + mareo → «Detente y no subas más», correcto.

## 4. Fluidez (lo más importante)

Medí con `dumpsys gfxinfo` mientras giraba la vista con el dedo:

| | Cuadros con tirón | Percentil 50 | Percentil 90 |
|---|---|---|---|
| Antes | 59 % | 48 ms | 69 ms |
| Después | 17 % | 25 ms | 34 ms |

Qué cambió:
1. La escena 3D se dibujaba **120 veces por segundo** (la pantalla de la tablet es de 120 Hz) aunque el frailejón solo
   respirara. Ahora se dibuja a 60 (10 mientras piensa y nada cuando Salud, Visita o Fotos la tapan).
2. Se dibuja al 70 % de la resolución y Filament la escala a la pantalla. No se nota en el paisaje pintado.
3. Apagué la oclusión ambiental: era el efecto más caro. Comparé capturas y la mascota se ve casi igual.
4. Al girar con el dedo ya no se recompone toda la escena en cada cuadro: solo se reubican los nombres.
5. Al enviar una pregunta se esconde el teclado.

La pantalla de Salud sola va a 12 ms por cuadro (fluida). Lo que queda en el inicio es la GPU compartida entre la
escena 3D y la interfaz. Si mañana todavía se siente pesado, el siguiente paso es bajar `ESCALA_RENDER` a 0,6 en
`EscenaParamo.kt` (una línea).

Tiempos de respuesta de la charla, medidos en la tablet (hasta que termina de escribir):

| Pregunta | Tiempo | Respuesta |
|---|---|---|
| ¿Qué altura tiene el Nevado de Santa Isabel? | 9,7 s | Cerca de 4.950 m, el más bajo de los tres con glaciar |
| ¿Qué tan alto es el Tolima? | 9,7 s | Unos 5.200 m |
| ¿Qué debo llevar para subir? | 13,8 s | Lista completa |
| ¿Qué es un frailejón? | 13,2 s | Correcta |
| ¿Puedo llevar a mi perro? | 5,8 s | Respuesta frecuente (sin modelo) |
| ¿Qué pasa con los glaciares? | 13,5 s | Correcta |
| Me duele la cabeza y estoy mareado | 5,8 s | Ofrece «Revisar síntomas» |
| ¿Qué animales pequeños hay en el parque? | 17,4 s | Murciélagos, musarañas, ratones… |

## 5. Conocimiento

- Antes, «¿qué altura tiene Santa Isabel?» respondía «esa información no está en lo que tengo» (la ficha sí la
  mostraba). Agregué las alturas aproximadas de los tres nevados en `parque.md`, `senderos-sectores-y-rutas.md` e
  `historia-volcan-ruiz-y-glaciares.md`, y una prueba (`AlturasNevadosTest`) para que no se pierda.
- «alto/alta» ahora se buscan como «altura metros».

## 6. Limpieza

- Quité código que ya no se usaba: la cámara vieja (`CamaraFoto`), `Cabecera`, `Titulo`, `Panel`, el panel de visita
  viejo de `MainActivity` y unos 90 imports sin uso.
- Las 87 pruebas unitarias pasan, incluidas las 3 nuevas de alturas.

## 7. Clasificador de fotos (entrenamiento)

- **Descarga (con tu permiso de «entrenar»):** fotos de iNaturalist (licencias CC de cada observador) para las 3
  especies nuevas del catálogo: chocho de páramo / lupino (300 fotos, 43 MB), chite (300, 40 MB) y genciana
  (300, 43 MB), más fotos nuevas de la clase «otro» (ahora 1.987 fotos, 273 MB). Todo queda en
  `entrenamiento/datos/` (926 MB en total, **no** va dentro del APK). Antes se quitaron de «otro» 75 fotos de esos
  géneros, que ahora son clase propia. Una foto falló (iNaturalist la había retirado).
- **Entrenamiento:** MobileNetV3, 12 épocas, ~1 h en el PC. Ahora reconoce **21 especies + «otro»** (antes 18).

| | Antes (18 especies) | Ahora (21 especies) |
|---|---|---|
| Acierto en validación | 84,7 % | 84,0 % |
| Chocho de páramo (lupino) | no existía | 28/30 |
| Chite | no existía | 42/49 |
| Genciana | no existía | 46/52 |
| «otro» (no es del catálogo) | 180/243 (74 %) | 225/317 (71 %) |
| Águila paramuna | 43/65 | 47/65 |
| Cóndor | 56/66 | 58/66 |
| Oso andino | 41/50 | 37/50 |
| Musgo sphagnum | 41/42 | 38/42 |

  El acierto global quedó casi igual con 3 clases más, y la foto del lupino que fallaba ahora la reconoce el propio
  clasificador (sin tener que esperar a Gemma). Lo instalé en la tablet. Confusiones que más se repiten: «otro» con
  puma o genciana, y águila con cóndor. El reporte completo está en `entrenamiento/reporte.json`; el anterior, en
  `entrenamiento/reporte-anterior.json`.
- **Para volver al modelo anterior:** está en `entrenamiento/modelo-anterior/`; copia esos dos archivos a
  `especies/` como `clasificador.onnx` y `clasificador.json` y recompila.

## Para revisar con el parque antes de presentar

- **Alturas de los nevados** (Ruiz «más de 5.300 m», Tolima «unos 5.200 m», Santa Isabel «cerca de 4.950 m»): son
  cifras públicas aproximadas, no salieron de un documento del parque.
- **Datos de las fichas y de las burbujas**: salen de nuestros documentos, pero conviene que un guardaparques los lea.
- Documento `fauna-mamiferos-pequenos.md` (musarañas, ratones, murciélagos…) y las especies nuevas del catálogo
  (chocho de páramo, chite, genciana): escritos con fuentes generales.
- Las especies nuevas aún no tienen audio grabado: se leen con la voz del sistema. Grabarlas con ElevenLabs gasta tu
  cuenta, por eso no lo hice.

## Lo que no pude probar

- **Tiempo de identificar una foto con el modelo** (antes ~50 s): ahora la escena se pausa mientras está la pantalla
  de fotos, pero para medirlo hace falta tomar una foto real, y no abrí tu galería ni la cámara.
- Notificaciones reales de la visita (llegan a la hora de regreso).

## Datos para retomar

- Tablet: `adb connect 192.168.100.113:45331`.
- Compilar: desde `app-android`, `.\gradlew.bat :app:testDebugUnitTest assembleDebug`.
- La tablet tiene activado «No molestar» (se ve la campana tachada): las alarmas suelen sonar igual, pero revísalo
  antes de la presentación por las notificaciones de la visita.

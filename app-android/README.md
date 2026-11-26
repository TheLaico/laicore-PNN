# App Android – Guardián de altura

Kotlin + Jetpack Compose. Modelo de lenguaje en el celular con **LiteRT-LM**.

> **Cambio respecto a la arquitectura:** Google dejó **MediaPipe LLM Inference** solo en mantenimiento
> y recomienda **LiteRT-LM** (`com.google.ai.edge.litertlm:litertlm-android`). El proyecto usa LiteRT-LM.

## Qué hace hoy (v0.1)

1. La persona **dicta** (reconocedor de voz del teléfono, pidiendo modo sin conexión) o **escribe** lo que siente.
2. El **modelo** extrae los síntomas del catálogo. Si el modelo no está o no reconoce nada, se usan **palabras clave**.
3. El **motor de reglas** (port exacto de `triaje/motor.py`) decide verde / amarillo / rojo.
4. La app muestra la tarjeta de color y la **lee en voz alta**.
5. **Cuestionario** sin modelo (versión liviana) en la misma pantalla.
6. Muestra cuánto tardó cada consulta y la batería antes y después (para la demo).

7. **GPS (funciona en modo avión):** altitud y ritmo de ascenso automáticos, que entran a las reglas.
   - Altitud: mediana de las últimas 3 lecturas; se descartan lecturas con error vertical > 50 m.
   - Ritmo: grupo de lecturas del inicio vs. del final de las últimas 3 h. Necesita **15 min** de historia;
     antes de eso es "sin datos" y no escala el nivel.
   - El historial se guarda en el teléfono: cerrar la app no borra el ritmo.
   - La altitud manual, si se escribe, reemplaza al GPS.
8. **QR de la visita:** se escanea el QR que da la tablet en el check-in (CameraX + ML Kit con el modelo
   **incluido en el APK**, sin descargas). La app guarda sendero, hora de regreso y código, y muestra:
   - cuánto falta para la hora de regreso (en rojo si ya pasó);
   - el **código de 6 caracteres** en grande, para dictarlo o mostrarlo en el check-out.
   - **Notificaciones:** 1 hora antes ("Empieza a bajar") y a la hora de regreso. Sobreviven a reiniciar el teléfono.
     Son alarmas inexactas (pueden llegar unos minutos tarde) para no pedir el permiso de alarmas exactas.
9. **Botón "Simular subida"** para la demo en un salón: carga una subida en carro de 2.150 a 4.250 m en 2 h
   (~1.050 m/h). Con eso, un simple "estoy mareado" pasa de verde a amarillo por ascenso rápido.

10. **Flora y fauna con la cámara (idea 9):** botón "📷 ¿Qué es esto?" (cámara dentro de la app) o "Galería".
    Un **clasificador entrenado** (MobileNetV3 en ONNX, ver `../entrenamiento/`) elige entre las 18 especies
    del catálogo (`../especies/especies.json`, borrador) o "otro". Tarda menos de 1 s por foto y no necesita a Gemma.
    - Probabilidad ≥ 0,70: alta; ≥ 0,45: media; si no, "Posiblemente: …". Por debajo de 0,25 o "otro": no la reconoce.
    - Si la segunda especie está a menos de 0,15, baja un nivel la confianza y la muestra como alternativa.
    - Muestra nombre, nombre científico, estado de conservación, dato curioso y cómo comportarse; lo lee en voz alta.
    - Si el clasificador faltara en el APK, se usa Gemma 4 E2B mirando la foto (más lento y menos preciso: ver pruebas).
    - Las fotos de entrenamiento vienen de iNaturalist (licencias CC0/CC-BY/CC-BY-NC, créditos en `datos/creditos.csv`).
      Se buscan por **id exacto de taxón**: buscar por nombre traía homónimos (la mamba negra *Dendroaspis polylepis*
      en "Polylepis"). `limpiar_datos.py` revisa que cada foto pertenezca a su clase.
    - Limitación: el periquito de los nevados tiene pocas fotos; se completó con periquitos andinos parecidos (*Psilopsiagon*).

11. **Sin conexión de verdad:** el APK no tiene permiso de internet. ONNX Runtime y ML Kit lo agregaban por su
    cuenta (con telemetría de ONNX Runtime); el `AndroidManifest.xml` los quita con `tools:node="remove"`.

12. **Voz grabada con ElevenLabs (voz "Lis Acevedo", colombiana).** Como la app no tiene internet, la voz se graba
    antes con `../voz/generar_voz.py` y va dentro del APK (`ui/VozGrabada.kt` la reproduce):
    - **Especies, un solo tono cercano y tranquilo:** una toma por especie y variante con un guion hablado
      (`../voz/guiones.json`): frases conectadas, sin "Nombre científico:" ni "Recomendación:", números en
      palabras. Con confianza baja: "Parece un frailejón, aunque no tengo total certeza…". Para revisarlos:
      `../voz/guiones-para-revisar.md`. (El 24-nov se quitó el selector de tono Divertido/Neutral/Profesional.)
      **Pendiente: grabarlos con la voz nueva** (37 tomas, ~7.000 caracteres); mientras tanto la especie se oye con
      los fragmentos viejos (nombre, dato, consejo).
    - **Triaje:** un audio por fragmento (título, mensaje, cada acción, aviso) con `eleven_multilingual_v2`,
      que se reproducen en orden: así cualquier combinación de reglas queda cubierta.
    Si a una frase le falta audio (un texto nuevo sin grabar), se lee **entera** con la voz del sistema, para no
    mezclar dos voces. Al cambiar `especies.json`, `textos.json` o `guiones.json` hay que volver a correr
    `python voz/generar_voz.py` (graba solo lo que falta o cambió); la prueba `VozGrabadaTest` falla si algo quedó sin audio.

13. **"💬 Pregúntale al páramo": preguntas libres respondidas con documentos (RAG, sin internet).** La persona
    escribe o dicta una pregunta ("¿cuántos años puede tener un frailejón?"). `conocimiento/BaseConocimiento.kt`
    busca los 4 fragmentos más relacionados de `../conocimiento/fragmentos.json` (BM25, en milisegundos) y Gemma
    responde **solo** con ellos, en 2–4 frases, mostrando las fuentes. Sin modelo, muestra el fragmento más cercano.
    Los documentos están en `../conocimiento/documentos/` (ver `../conocimiento/README.md` para agregar más).
    La respuesta se escucha con "🔊 Escuchar" (voz del sistema: el texto cambia en cada pregunta y no se puede pregrabar).
    Probado el 24-nov en el emulador (Gemma en CPU, ~150 s): "¿Cuántos años puede tener un frailejón?" → respuesta
    natural basada en "Cómo crece un frailejón", con fuentes. En la tablet (GPU), **6,7–13,2 s por pregunta**.
    `ModeloLocal` ahora pasa a CPU y reintenta si la GPU inicia pero falla al generar (pasaba en el emulador, sin OpenCL).

14. **Identidad KumandAI (25-nov),** la misma de la web de descargas: la app se llama **KumandAI**, tiene ícono
    adaptativo (el nevado blanco sobre negro #050606) y un tema oscuro con dorado #B49B62 (`ui/Tema.kt`).
    Los títulos van en **Fraunces 700** y el texto en **Montserrat**; las dos fuentes van dentro del APK
    (`res/font/`, licencia OFL en `licencias/`) porque la app no usa internet.
    Los colores del triaje (verde, amarillo y rojo) no cambian.
    **Pantalla de carga** (`ui/PantallaCarga.kt`): el nevado grande y la palabra **KumandAI** empiezan opacos y se
    encienden a medida que carga la app, con una línea dorada que se llena. Espera al modelo como mucho 2,5 s más
    (en total unos 4–5 s); si tarda más, la app abre igual y el modelo sigue cargando por detrás.
    En Android 12+ la pantalla de arranque del sistema queda solo en negro (`values-v31/themes.xml`), para no
    mostrar dos logos seguidos.

15. **Pantalla de inicio con la mascota IA en un páramo 3D (25-nov)** (`ui/Inicio.kt`, `ui/EscenaParamo.kt`):
    el **frailejón 3D** está parado en la cima de una colina dentro de un espacio 3D minimalista: cielo degradado,
    mar de nubes y los **5 nevados del parque repartidos en un arco** alrededor de la mascota: los 3 con glaciar
    que se visitan (Ruiz, Santa Isabel y Tolima, nítidos y con su nombre encima) y el Cisne y el Quindío, que
    perdieron su glaciar, más apagados y con una etiqueta tenue de una línea (`../frailejon-3d/exports/paramo.glb`,
    hecho con `blender/paramo_escena.py`). **Arrastrar el dedo en horizontal gira la cámara alrededor del
    frailejón** (de −40° a +72°, con inercia) para ir viendo cada nevado, y **pellizcar acerca o aleja la cámara**
    (hasta 3 veces más lejos, con la lente un poco más abierta, para ver el fondo y los nombres); un toque sigue
    haciéndolo saludar. Las
    etiquetas que chocarían se apilan hacia arriba. La colina recibe la luz y la sombra suave del frailejón, y la
    cámara se mece muy lento (paralaje).
    Encima van «¿Qué exploramos hoy?», una barra semitransparente para preguntar y **3 tarjetas transparentes**
    con íconos de línea dibujados en Canvas: **Identificar** (cámara, flora y fauna), **Salud** (altitud, triaje
    por voz o texto y cuestionario) y **Visita** (QR). Visita abre su contenido en una hoja inferior
    (`ModalBottomSheet`, `enum Hoja` en `Inicio.kt`). El inicio ya no tiene contenido debajo.
    **Salud** abre a pantalla completa sobre papel con la guirnalda del páramo (`ui/SeccionSalud.kt`): la
    altitud en grande (tocarla deja escribirla a mano), el ritmo de subida en una línea, un botón de montaña
    para simular la subida, «¿Cómo te sientes?» con un micrófono dorado grande (dictado sin conexión), la misma
    barra clara del chat para escribirlo y los síntomas como pastillas; al marcar alguna flota «Evaluar». El
    resultado es una tarjeta blanca con una franja del color del nivel y un botón para oírlo.
    **Identificar** abre la sección de fotos a pantalla completa (`ui/SeccionFotos.kt`): la cámara (CameraX,
    pellizcar = zoom, tocar = enfocar) y solo tres botones sin texto, galería · disparador · girar cámara, más
    «‹» para volver. La foto queda quieta con un barrido de luz mientras se identifica y luego sube una card de
    papel con la especie (nombre, nombre científico, estado, dato y consejos). Abajo de la card hay una barra
    para **preguntar sobre la foto** (`vm.preguntarSobreFoto`): el análisis de la foto (especie, estado, dato,
    consejos, lo que vio el modelo) va al modelo como contexto (`BaseConocimiento.mensaje(..., foto)`), los
    documentos se buscan también con el nombre de la especie, y no se usan las respuestas frecuentes genéricas.
    Así «¿qué come?» o «¿qué hago si lo veo?» hablan de la especie de la foto.
    Al enviar una pregunta, la barra se amplía en un **panel blanco** (`PanelCharla`) hasta la mitad de la
    pantalla (en horizontal, a la derecha de la mascota), con una guirnalda de hojas de frailejón en los bordes
    (`bordeParamo`). Muestra la pregunta en burbuja, «Pensando…», la respuesta, las fuentes plegadas
    («Fuentes · n», se despliegan al tocarlas) y una barra clara para seguir preguntando; se cierra con la X o
    con atrás. Mientras tanto la cámara sube (`Encuadre.VERTICAL_CHARLA`) y el frailejón hace `Thinking` al
    menos 2,4 s (aunque la respuesta sea instantánea) y luego saluda. Además parpadea solo cada 2,5–6 s al azar
    (`Blink` en capa sobre la animación que suene), con un contraluz dorado fuerte que le marca el borde de las
    hojas; la colina tiene matas de pajonal y manchas de color (ver «Páramo 3D» en `../frailejon-3d/README.md`).
    La mascota hace `Idle` en reposo, saluda (`Greeting`) al abrir, al responder y al tocarla, y piensa
    (`Thinking`) mientras el modelo genera. Se dibuja con **SceneView 2.3.0** (Filament) en un SurfaceView opaco,
    con exposición 1, tono lineal y tres luces direccionales iguales a las de la previsualización de Blender.
    Encuadre (dónde se para la mascota y dónde se ve el nevado): `Encuadre.VERTICAL` / `HORIZONTAL`.
    `fondo_inicio.webp` queda solo como imagen detrás mientras arranca la escena 3D.

## Estructura

| Paquete | Contenido |
|---|---|
| `triage/` | `MotorTriaje.kt` (reglas) y `ExtractorSintomas.kt` (prompt, lectura del JSON del modelo, palabras clave) |
| `llm/` | `ModeloLocal.kt`: carga del modelo con LiteRT-LM (GPU y, si falla, CPU) |
| `visit/` | `Visita.kt` (lectura del QR y recordatorios, con pruebas), `EscanerQr.kt`, `GestorVisita.kt` (guardar, alarmas, notificaciones) |
| `species/` | `IdentificadorEspecies.kt` (catálogo, prompt y lectura de la respuesta, con pruebas), `Foto.kt` (cámara, galería, reducir a JPEG) |
| `location/` | `CalculadoraAscenso.kt` (altitud y ritmo, con pruebas), `ProveedorGps.kt` (LocationManager), `HistorialAltitud.kt` |
| `ui/` | `GuardianViewModel.kt`: estado, voz, batería · `VozGrabada.kt`: audios de ElevenLabs (con TextToSpeech de respaldo) |
| `conocimiento/` | `BaseConocimiento.kt`: búsqueda BM25 en los documentos y prompt para responder preguntas (con pruebas) |
| `MainActivity.kt` | Pantalla en Compose |

Las reglas, el catálogo, la base de conocimiento y la mascota **no se copian a mano**: el build copia `../triaje/*.json`,
`../especies/*.json`, `../conocimiento/fragmentos.json` y `../frailejon-3d/exports/frailejon.glb` a los assets del APK.

## Versiones

AGP 8.7.3 (la más alta que abre Android Studio 2024.2) · Gradle 8.9 · Kotlin 2.4.21 (LiteRT-LM trae metadatos de Kotlin 2.4) · LiteRT-LM 0.19.1 · compileSdk 35 · minSdk 26.

## Compilar y probar

```powershell
$env:JAVA_HOME="C:\Program Files\Android\Android Studio\jbr"
```

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

```powershell
.\gradlew.bat :app:installDebug
```

(o abrir la carpeta `app-android/` en Android Studio y darle Run)

## Instalar el modelo en el celular

El modelo **no va dentro del APK** (pesa ~2,6 GB). Descargar `gemma-4-E2B-it.litertlm` del repositorio
de Hugging Face `litert-community/gemma-4-E2B-it-litert-lm`, instalar la app una vez y luego:

```powershell
adb push gemma-4-E2B-it.litertlm /sdcard/Android/data/com.guardianaltura.app/files/modelo.litertlm
```

Reabrir la app: arriba debe decir **"Modelo listo (sin conexión)"**.
Si el teléfono es lento, probar un modelo más pequeño (p. ej. `litert-community/Qwen3-0.6B`, 0,6 GB) con el mismo nombre de archivo.

## Probado en un dispositivo real (18-nov, Redmi Pad Pro)

Snapdragon 7s Gen 2 · 8 GB RAM · Android 15 · tablet **sin GPS**. Instalación y modelo por depuración inalámbrica.

| Prueba | Resultado |
|---|---|
| Carga de Gemma 4 E2B (`gemma-4-E2B-it.litertlm`, 2,59 GB) | ✅ GPU (OpenCL), ~22 s; app ~680 MB de RAM |
| "no me duele la cabeza pero estoy muy cansado" | ✅ 🟢 verde vía modelo, 6,5 s (1.ª consulta). Respeta la negación; las palabras clave habrían dado amarillo |
| "mi amigo camina como borracho y dice cosas raras, no sabe donde esta" | ✅ 🔴 rojo vía modelo, 3,8 s |
| "estoy mareado y me duele la cabeza" + subida simulada (sin modelo) | ✅ 🟡 amarillo con consejo de ascenso rápido, 31 ms |
| Voz (TextToSpeech de Google) | ✅ se escucha |
| QR generado por la estación, leído con la cámara | ✅ visita guardada y 2 alarmas programadas |
| Batería por consulta | ⚠️ sin dato útil: la tablet estaba cargando (33 % → 33 %) |
| **Modo avión** (prueba manual) | ✅ sin errores visibles |
| Flora y fauna: foto de un frailejón en otra pantalla | ✅ "Frailejón", 18,7 s (incluye cargar el codificador de imágenes) |
| Flora y fauna: roseta amarilla (puya o frailejón) | ❌ "Polylepis": el modelo la describió bien pero lo atrajo el nombre "árbol de **papel**". Se quitaron los nombres comunes del prompt; falta repetir la prueba |
| Flora y fauna: orquídea (no está en la lista) | ✅ "No la reconozco", 17,8 s |
| Flora y fauna: frailejones (foto clara, con la lista en el prompt) | ❌ "Puya": la "descripción" copiaba los rasgos de la lista |
| Flora y fauna: frailejones (en 2 pasos: mirar sin lista y luego buscar) | ❌ Sin lista dijo "pasto andino"; al elegir de la lista, "Puya". 21 s. **Gemma 4 E2B no reconoce visualmente el frailejón** → se entrenó un clasificador |

**19-nov, clasificador entrenado** (validación 83,4 % en 368 fotos que no vio al entrenar; detalle por clase en
`../entrenamiento/reporte.json`). Fotos de prueba sacadas de esa validación:

| Prueba en la tablet (Galería) | Resultado |
|---|---|
| Frailejón (hojas y flores de cerca) | ✅ "Frailejón" 93 %, 243 ms (1.ª foto: incluye calentar el modelo) |
| Frailejón en flor junto a una laguna (antes Gemma decía "Puya") | ✅ "Frailejón" 97 %, 82 ms |
| Puya (inflorescencia) | ✅ "Puya" 96 %, 66 ms |
| Rana (no está en el catálogo) | ✅ "No la reconozco" (otro 94 %), 74 ms |

Las mismas 12 fotos de prueba con el `.onnx` en el PC: **9 de 12 bien**. Fallos: un polylepis poco claro (24 %:
la app dice "No la reconozco"), una roseta de puya rosada que confunde con frailejón (29 %: "Posiblemente") y
una puya entre pastos que toma por pajonal (65 %).

**19-nov, segunda versión del clasificador:** 300 fotos por especie (antes ~125), primero
de los Andes del norte, y la clase "otro" con 22 especies "trampa" que se parecen a las del catálogo
(gallinazos, otras rapaces, otros venados y pericos, bromelias, palmas, musgos, arbustos de páramo).
6.136 fotos en total.

| Medición | Versión 1 | Versión 2 |
|---|---|---|
| Validación propia | 83,4 % (368 fotos) | 85,7 % (868 fotos) |
| **515 fotos nuevas que ninguna versión vio** | 70,9 % | **84,3 %** |
| — "otro" (no confundir con el catálogo) | 23/70 | 45/70 |
| — venado / puma / puya / periquito | 17/29 · 14/29 · 14/24 · 12/23 | 27/29 · 21/29 · 20/24 · 19/23 |

Sigue débil: águila paramuna ↔ cóndor (10/18), oso andino (15/24) y fotos de "otro" que parecen rapaces.
Los números por clase están en `../entrenamiento/reporte.json`.

| Versión 2 en la tablet (Galería, fotos de validación nuevas) | Resultado |
|---|---|
| Cóndores lejanos sobre una antena | 🟡 "Posiblemente: Cóndor andino" (34 %) · "O quizá: Águila paramuna", 336 ms |
| Ave oscura en una calle (no es del catálogo) | ❌ "Posiblemente: Águila paramuna" (27 %) · "O quizá: Caracara", 79 ms |
| Paisaje de frailejones entre niebla | ✅ "Frailejón" 48 %, 69 ms |
| Tallo seco de puya entre rosetas | ✅ "Puya" 99 %, 61 ms |

Con dudas la app no afirma: dice "Posiblemente" y muestra la alternativa.

**19-nov, tercera versión (la que va en el APK): rapaces.** Cóndor, águila paramuna y caracara pasan a 450 fotos
cada uno, y "otro" suma aves oscuras y rapaces comunes como trampas (gallinazos, gavilanes, halcones, caracara
crestado, mirla grande). 6.853 fotos. Comparación sobre las mismas 1.022 fotos de validación (ninguna versión las vio):

| | Versión 2 | Versión 3 |
|---|---|---|
| Total | 83,9 % | **87,0 %** |
| "otro" (no inventar una especie) | 101/159 | **119/159** |
| Cóndor / águila / caracara | 57/66 · 47/65 · 54/57 | 60/66 · 46/65 · 53/57 |

| Versión 3 en la tablet | Resultado |
|---|---|
| Águila paramuna posada en un árbol | ✅ "Águila paramuna" 60 %, 183 ms |
| Gallinazo cabecirrojo | ✅ "No la reconozco" (otro 94 %), 76 ms |
| Ave oscura en una calle (con v2: "Posiblemente: Águila") | ✅ "No la reconozco", 89 ms |
| Cóndores lejanos sobre una antena | 🟡 "Posiblemente: Cóndor andino" (31 %), 70 ms |

Lo que mejoró es que ya no nombra una rapaz del catálogo ante cualquier ave oscura. Distinguir el águila del cóndor
**en vuelo y de lejos** sigue siendo lo más difícil (águila → cóndor: 8 de 65); ahí la app responde "Posiblemente".

**24-nov, cuarta versión (la que va en el APK): animales domésticos.** La versión 3 nunca había visto un perro: las
fotos de iNaturalist eran solo "research grade", que excluye animales cautivos. Se sumaron a "otro" 465 fotos
"cautivo/cultivado" de perro, vaca, caballo, gato, oveja, cabra, burro, gallina, llama y cuy (`DOMESTICOS` en
`../entrenamiento/descargar.py`). Medido con `../entrenamiento/evaluar_domesticos.py`:

| Dice "No la reconozco" ante… | Versión 3 | Versión 4 |
|---|---|---|
| Animales domésticos que ninguna versión vio (validación, 74 fotos) | 14/74 (19 %) | **64/74 (86 %)** |
| Perro / vaca / caballo (validación) | — | 12/16 · 8/10 · 12/13 |
| Todas las fotos de domésticos (465; la v4 entrenó con el 85 %) | 120/465 (26 %): perros → puma, vacas y caballos → venado | — |

| Especies del catálogo (mismas 863 fotos de validación) | Versión 3 | Versión 4 |
|---|---|---|
| Total | 89,2 % | 87,5 % |
| Lo que más bajó | | águila 46 → 41/65 · puya 36 → 32/40 · cóndor 60 → 57/66 |

El modelo quedó más prudente: algunas especies del catálogo que antes acertaba ahora salen como otra cosa o
"No la reconozco", a cambio de no llamar puma a un perro ni venado a una vaca. El archivo sigue pesando 16 MB.

**19-nov, voz grabada (Lis Acevedo, ElevenLabs) en la tablet:**

| Prueba | Resultado |
|---|---|
| Frailejón desde la galería (primera versión, fragmentos) | ✅ 3 audios seguidos (nombre, dato, consejo), ~12 s; TextToSpeech no se usó |
| Frailejón desde la galería (toma actuada con `eleven_v3`) | ✅ una sola toma de ~20 s con asombro y susurro |
| Cambiar el tono con el frailejón en pantalla (selector quitado el 24-nov) | ✅ Profesional: 1 toma · Neutral: 3 fragmentos · Divertido: 1 toma; el tono queda guardado |
| Triaje "me duele mucho la cabeza y estoy vomitando" (amarillo) | ✅ 11 fragmentos encadenados (título, mensaje, 8 acciones, aviso) |

**24-nov, "Pregúntale al páramo" en la tablet (Gemma en GPU, 4 fragmentos, 134 en la base):**

| Pregunta | Tiempo | Resultado |
|---|---|---|
| ¿Cuántos años puede tener un frailejón? (la primera) | 13,2 s | ✅ "cerca de cien años… varios siglos", vía modelo |
| ¿Cómo llego a la Laguna del Otún? | 9,9 s | ✅ desde Potosí o por el valle del río Otún; no nadar ni pescar |
| ¿Qué pasó en Armero? | 11,8 s | ✅ erupción de 1985, Armero y Chinchiná |
| ¿Necesito guía para caminar? | 8,2 s | ✅ guía o prestador autorizado |
| ¿Qué hago si me pierdo en la niebla? | 8,4 s | ⚠️ bien (123, lugar visible), pero dijo "antes de seguir buscando atajos": se aclaró el documento |
| ¿Se puede subir al Nevado de Santa Isabel? | 8,6 s | ✅ solo con guía; no entrar al hielo |
| ¿Qué significa Kumanday? | 6,7 s | ✅ "nariz blanca" o "montaña blanca" |

La búsqueda tarda milisegundos: casi todo el tiempo es Gemma generando. Ninguna respuesta inventó datos fuera de los documentos.

**24-nov, mejoras sin cambiar de modelo** (misma tablet):
- La respuesta aparece **mientras se escribe** (`ModeloLocal.responderEnVivo`, `sendMessageAsync`) con tope de 160 tokens.
- El modelo se **calienta** al abrir la app (una consulta de 4 tokens): la primera pregunta ya no paga el arranque.
- Sin "¡Hola!" ni repetir la pregunta; 2 o 3 frases cortas.
- **Sinónimos** en la búsqueda (`BaseConocimiento.SINONIMOS`, peso 0,6): "fundaron" → "se creó", "soroche" → "mal de altura", "tapir" → "danta", "perro" → "mascotas"…

| Pregunta | Primeras palabras | Completa | Antes |
|---|---|---|---|
| ¿Cuántos años puede tener un frailejón? (la primera) | 4,1 s | 7,8 s | 13,2 s |
| ¿Cómo llego a la Laguna del Otún? | 2,8 s | 6,8 s | 9,9 s |
| ¿Qué pasó en Armero? | 2,5 s | 8,2 s | 11,8 s |
| ¿En qué año fundaron el parque? | 2,9 s | 8,0 s | no la encontraba |
| ¿Me puede dar soroche? | 2,4 s | 8,1 s | — |
| ¿Qué hago si me pierdo en la niebla? | 2,6 s | 5,8 s | 8,4 s |

**25-nov, respuestas más confiables (en la tablet):**
- **Respuestas frecuentes revisadas** (`../conocimiento/preguntas-frecuentes.json`, 19 temas, `PreguntasFrecuentes.kt`):
  si la pregunta coincide con una variante (con sinónimos y sin palabras de sobra), sale el texto revisado al instante,
  sin modelo. Si la pregunta cambia ("¿qué hago si veo un oso **herido**?") va al modelo.
- **Solo lo relevante al modelo** (`BaseConocimiento.relevantes`): se quitan los fragmentos con menos de la mitad del
  puntaje del mejor, y si la pregunta no es del parque (cobertura < 50 %) responde "No tengo información sobre eso…" sin
  llamar al modelo. Rechaza 8 de 12 preguntas de otros temas en las pruebas.
- **Síntomas en una pregunta**: aparece "🩺 … revisar lo que sientes", que pasa la pregunta al triaje.

| Pregunta | Resultado | Tiempo |
|---|---|---|
| ¿Qué hago si veo un oso? | Respuesta revisada, con su fuente | 1 ms |
| ¿Cómo hago arepas? | "No tengo información sobre eso…" | 2 ms |
| Me duele la cabeza y estoy mareado | Remite al botón de síntomas → triaje "Detente y no subas más" | 5 ms |
| ¿Cómo llego a la Laguna del Otún? | Modelo, 2 fuentes | 3,8 s / 7,4 s |

**25-nov (tarde):**
- **Palabras ajenas** (`BaseConocimiento.AJENAS`: hoy, hora, restaurante, celular, cuesta, comer, dormir…): si la
  pregunta solo tiene de estas, no va al modelo. Antes pasaban porque esas palabras salen en los documentos con otro
  sentido ("restaurantes" ≈ "Restauración del páramo", "hoy/día" en la vigilancia del volcán). "¿Hay señal de
  celular?" sigue respondiendo por "señal". Ahora se rechazan las 12 preguntas de otros temas de las pruebas.
- **28 respuestas frecuentes** (9 nuevas): qué es el páramo, por qué es importante, montaña más alta, qué animales
  hay, dónde queda, cómo llegar, primera vez/niños, a qué hora salir y acampar. Son las preguntas en que la búsqueda
  traía un fragmento equivocado ("montaña más alta" → "Danta de montaña").
- En la tablet: "¿Qué día es hoy?", "¿Hay restaurantes cerca?" y "¿Cuánto cuesta un celular?" → "No tengo información"
  en 2–5 ms; "¿Cuál es la montaña más alta?" y "¿Qué animales hay?" → respuesta revisada en 1–2 ms.

**25-nov (noche), errores encontrados probando en la tablet:**

| Pregunta | Antes | Arreglo |
|---|---|---|
| dime todos los animales de el parques | Hablaba de perros y mascotas | "parques" ya cuenta como palabra vacía (plural); "Animales domésticos" solo se busca si se nombra perro, gato, mascota o ganado (`SOLO_SI_SE_NOMBRA`); "animales" → fauna, mamíferos, aves |
| animales en peligro de extinción | Sin respuesta | Respuesta revisada con el estado UICN del catálogo |
| el agua de el páramo se puede tomar? | Hablaba del páramo como esponja de agua | Sección nueva "Agua para tomar" (senderos) + respuesta revisada |
| que hago si una persona está molestando un animal | Consejos para uno mismo | Sección nueva "Si ves a alguien molestando animales o dañando el parque" (normas) + respuesta revisada; "persona/turista" → "alguien" |

| encontré basura que hago | "Llévate toda tu basura" (la propia) y hablaba de fogatas | Sección nueva "Si encuentras basura en el sendero" (normas) + respuesta revisada; sinónimos encuentro/recojo/botellas |

| que es la danta y cuando pesa? | "No es del parque" ("pesa" no estaba en ningún documento) | Sinónimo pesa/peso → pesar, kilos; peso y largo de la danta agregados a su ficha (mamíferos) |

Quedan 137 fragmentos y 32 respuestas revisadas. Las dos secciones nuevas son recomendaciones generales: revisarlas con el parque.

**25-nov (noche), modo "explicar" para preguntas de razonamiento** (las 9 de ejemplo del hackatón están en
`PreguntasComplejasTest`): antes las 9 decían "No tengo información", porque ningún fragmento cubre la mitad de
sus 15–28 palabras.
- `BaseConocimiento.esCompleja`: 10 o más palabras clave, o "explica", "justifica", "diferencias entre"…
- Para esas preguntas: 6 fragmentos (en vez de 4), filtro con `coberturaPonderada` (lo que cubren juntos, pesando
  cada palabra por lo rara que es; umbral 0,52: las del jurado dan 0,56–1,00, "explica la economía de EE. UU." 0,48),
  instrucción que pide relacionar causas y consecuencias en 5–8 frases (`instruccionExplicar`) y hasta 450 tokens.
- 4 documentos nuevos (`../conocimiento/documentos/`): `procesos-del-paramo.md`, `agua-de-la-montana.md`,
  `decisiones-en-emergencias.md` y `conservacion-turismo-y-restauracion.md` (155 fragmentos de 19 fuentes).
  Son conocimiento general de ecología y de seguridad en montaña: **revisarlos con el parque**. Las preguntas de
  emergencia, además, muestran el botón del triaje cuando mencionan síntomas.

En la tablet (Gemma 4 E2B en GPU), las 9 responden con 4–8 frases que usan el documento correcto y sin datos inventados:

| Pregunta | Primeras palabras | Completa | Nota |
|---|---|---|---|
| 1. Frailejones, invasoras y humedad | 5,2 s | 26,8 s | Explica el ciclo y la regulación hídrica |
| 2. Glaciares y ríos | 2,5 s | 21,2 s | Define precipitación, glaciar, aguas subterráneas y regulación |
| 3. Vegetación distinta a la misma altura | 1,9 s | 15,7 s | Lluvia, niebla, ladera, suelo, drenaje, perturbaciones |
| 4. Mal de altura en el grupo | 2,6 s | 19,3 s | Bajar acompañado y llamar al 123; aparece el botón de síntomas |
| 5. Perdido, lluvia, sin batería ni señal | 2,9 s | 21,3 s | Prioridades y qué hacer; aparece el botón de síntomas |
| 6. Hipotermia antes de oscurecer | 2,6 s | 15,7 s | La persona va antes que el destino; medidas inmediatas |
| 7. Turismo campesino y sendero | 2,0 s | 13,9 s | Cupos, rotación, drenajes, tarifa, monitoreo |
| 8. Especie nativa de otra región | 3,2 s | 16,0 s | No: procedencia genética, composición, híbridos |
| 9. Animal que come basura | 2,6 s | 16,8 s | Habituación; recoger no basta |

**25-nov (noche), escena 3D, charla y velocidad:**
- *La app se cerraba al abrir* (SIGABRT, "OpenGL program separableGaussianBlur failed to link or compile"): esa
  GPU Adreno no compila el desenfoque que usan la refracción en pantalla, el bloom y los reflejos. Los tres se apagan
  en `EscenaParamo.kt`; las sombras suaves (DPCF), la oclusión ambiental y la sombra de contacto siguen activas.
- *La charla guarda el historial*: las preguntas anteriores quedan arriba (`GuardianViewModel.anteriores`, con el
  botón "Nueva charla"). Si la pregunta nueva depende de la anterior ("¿y qué come?", "¿dónde vive esa?"),
  `BaseConocimiento.esSeguimiento` lo detecta. Entonces `relevantesSeguimiento` busca con las dos preguntas y se
  queda con los fragmentos del tema anterior, y el modelo recibe el turno anterior (`SeguimientoTest`).
- *El texto salía muy lento*: la escena 3D se dibujaba a 120 cuadros por segundo en la misma GPU que Gemma. Ahora,
  mientras el modelo responde, baja a unos 10 cuadros por segundo. SceneView no tiene esa opción, así que el código
  saca su callback del Choreographer y dibuja a mano (`cuadroManual`). Si la versión de SceneView cambia, la escena
  vuelve sola al ritmo normal. Tiempos en la tablet, hasta la respuesta completa:

| Pregunta | Escena a 120 cuadros | Sin escena | Escena a 10 cuadros |
|---|---|---|---|
| ¿Qué es la danta? (primera) | 43 s | 14,0 s | 20,5 s |
| ¿y qué come? | 28 s | 9,4 s | 12,9 s |
| ¿Cómo llego a la Laguna del Otún? | 61 s | 12,8 s | 16,8 s |

- *Seguían los tirones al mostrar el texto*: el circulito de carga del botón de enviar (`CircularProgressIndicator`)
  hacía redibujar toda la pantalla 100 veces por segundo mientras el modelo escribía. Se vio con
  `debug.hwui.show_dirty_regions`. Ahora es `Girando`, que gira a saltos 10 veces por segundo en su propia capa.
  Los puntos de «Pensando» también van a saltos. Además, la respuesta en curso se compone aparte
  (`RespuestaActual`), el desvanecido de bordes ya no usa una capa fuera de pantalla y la pantalla se actualiza a lo
  sumo una vez por cuadro aunque lleguen varios pedazos de texto. Medido con `dumpsys gfxinfo`, en «¿Qué es el
  frailejón?» los cuadros pasaron de 1288 a 274, y la respuesta de 16,8 s a 13,2 s («¿Qué es la danta?», de 20,5 s
  a 13,7 s).
- *Plantas que no reconocía* (en la tablet, un *Lupinus alopecuroides* daba "No la reconozco"): el clasificador
  solo conoce 18 especies (7 plantas) y, si existía, el modelo nunca miraba la foto. Ahora, si el clasificador dice
  "otro" o duda, Gemma mira la foto (`IdentificadorEspecies.respaldoDelModelo`). Si nombra una especie del
  catálogo, sale con confianza media como máximo; si nombra otra, la tarjeta dice "Parece: …" y aclara que no está
  en la lista revisada. Se agregaron al catálogo el chocho de páramo, el chite y la genciana (revisar con el parque;
  aún sin audio grabado, se leen con la voz del sistema).
  Si Gemma da un nombre vago o con confianza baja (con el chocho dijo "Pasto o planta ornamental"), elige de la
  lista con lo que describió (`respaldoConLista`), siempre como "Posiblemente".
- *Poca información de animales pequeños* (musarañas, murciélagos y ratones solo "se han registrado"): documento
  nuevo `fauna-mamiferos-pequenos.md` con musarañas, ratones de páramo, murciélagos, zorro, comadreja, tigrillo,
  cusumbo y guagua de montaña (**revisar con el parque**). En la charla, "¿y ratones?" después de los murciélagos
  ahora busca ratones: si la pregunta de seguimiento nombra un tema nuevo, manda ese (`relevantesSeguimiento`).
- El frailejón hace «Thinking» una sola vez por pregunta (3 s) y vuelve a `Idle` mientras se escribe la respuesta.
  Ya no saluda al terminar cada respuesta.

**26-nov (madrugada), nevados, datos curiosos, Salud, Visita y fluidez:**
- *Tocar un nevado*: los nombres del Ruiz, Santa Isabel y Tolima en el inicio se pueden tocar. La cámara gira y
  cierra la lente hacia la cumbre en 1,3 s (`Camara.acercarA`, sin moverse de su lugar, así no atraviesa nubes ni
  laderas), la mascota se esconde y sube `FichaNevado` con 3 fotos reales de Wikimedia Commons (créditos debajo de
  cada una y en `../docs/creditos-fotos-nevados.md`), la altura y datos de los documentos. "Preguntarle a KumandAI"
  abre la charla con la pregunta. Se cierra con ✕ o con atrás. Los paramillos siguen siendo solo referencia.
- *Datos curiosos* (`DatosCuriosos.kt`): cada ~30 s, si no hay charla, ficha ni otra pantalla encima, aparece una
  burbuja de cómic junto a la cara del frailejón con un dato sacado de los documentos (20 datos, barajados, sin
  repetir). No usa el modelo: no gasta GPU ni puede inventar. Tocarla la cierra.
- *Visita* ahora es una pantalla completa sobre papel como Salud (`SeccionVisita.kt`): cómo funciona el registro en
  4 pasos, botón para escanear el QR, y con visita activa la hora de regreso en grande, cuánto falta (verde, ámbar
  la última hora, rojo si pasó), los dos recordatorios y el código para el check-out en casillas. Tiene "Probar con
  una visita de ejemplo" para mostrarla sin la estación.
- *Salud*: sin GPS ya no muestra "— m" sino "Buscando señal… / Toca aquí para escribir la altitud"; la barra de texto,
  la tarjeta del resultado y los síntomas ya no se estiran a todo el ancho en la tablet horizontal.
- *Fluidez*: la escena 3D dibujaba 120 cuadros por segundo (la pantalla de la tablet es de 120 Hz) aunque solo
  respirara. Ahora un callback propio la dibuja a 60 (10 mientras piensa, 0 tapada), a 70 % de la resolución
  (Filament la escala) y sin oclusión ambiental. Al girar con el dedo la cámara ya no se lee al componer (solo
  mueve las etiquetas). Medido con `dumpsys gfxinfo` girando la cámara: cuadros con tirón del 59 % al 17 %,
  percentil 50 de 48 a 25 ms. La interfaz sola (Salud) va a 12 ms. Lo que queda es la GPU compartida: el hilo
  principal tarda ~5 ms por cuadro y Filament ~2 ms.
- Al enviar una pregunta se esconde el teclado.
- Las alturas de los tres nevados se agregaron a los documentos (`AlturasNevadosTest`): antes "¿qué altura tiene
  Santa Isabel?" respondía que no lo sabía. "alto/alta" se buscan como "altura metros".
- *Clasificador reentrenado* con 21 especies + «otro» (se sumaron chocho de páramo, chite y genciana): 84,0 % en
  validación (antes 84,7 % con 18). El lupino que fallaba lo reconoce ahora el clasificador (28/30). El modelo
  anterior quedó en `../entrenamiento/modelo-anterior/`.
- Limpieza: se quitaron `CamaraFoto` (cámara vieja), `Cabecera`, `Titulo`, `Panel`, el panel de visita viejo y unos
  90 imports sin uso.

## Pendiente de verificar en un celular real

- [x] Velocidad con Gemma 4 E2B en GPU: 4–6,5 s por consulta (Snapdragon 7s Gen 2).
- [ ] Batería por consulta **sin cargador**.
- [x] La respuesta del modelo se lee bien (las consultas salen "vía modelo").
- [ ] Reconocimiento de voz **en modo avión** (descargar antes el paquete de español del teléfono).
- [x] Voz sin conexión: los resultados usan audios grabados dentro del APK (TextToSpeech solo para textos dinámicos, como el aviso de la visita).
- [ ] GPS en modo avión: cuánto tarda la primera lectura (sin A-GPS puede tardar minutos al aire libre).
- [x] Escanear un QR real generado por la estación (alarmas programadas; falta ver llegar la notificación).
- [x] Flora y fauna en la tablet: con el clasificador, **70–250 ms por foto** (con Gemma eran 15–20 s).
- [x] Precisión de flora y fauna: frailejón, puya y "no la reconozco" bien en la tablet; cóndor 95 % (prueba anterior).
- [ ] Flora y fauna con la **cámara** en el páramo (hasta ahora solo fotos de iNaturalist desde la galería).
- [ ] Tamaño del APK (83 MB): si pesa mucho para descargarlo por el WiFi de la estación,
      limitar a `arm64-v8a` con `ndk { abiFilters += "arm64-v8a" }`.

## Limitación conocida

El ritmo solo se mide **mientras la app está abierta** (no hay seguimiento en segundo plano).
Si alguien sube en carro con la app cerrada, el ritmo queda "sin datos" hasta juntar 15 min de lecturas.
Mejora posible: registrar la altitud de la estación en el check-in como primera lectura.

## Siguientes pasos

1. Que el modelo redacte la respuesta en lenguaje simple, sin cambiar el nivel.

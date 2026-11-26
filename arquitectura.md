# Arquitectura técnica – Hackatón PNN Los Nevados

**Producto:** sistema de seguridad del visitante sin conexión
= Guardián de altura (idea 1) + "¿Quién sigue en la montaña?" (idea 2) + Estación-asistente solar (idea 3)

**Principios de diseño:**
1. **La IA viaja en el celular.** El Guardián de altura corre dentro del teléfono, en modo avión, en cualquier punto del sendero. No depende de ninguna red.
2. **La IA no decide sola sobre salud.** Las reglas médicas están programadas; el modelo de lenguaje solo **entiende** lo que dice la persona y **redacta** la respuesta. Si el modelo se equivoca, la decisión de seguridad no cambia.
3. **La estación solar es la base en la entrada:** hace el check-in y el check-out, genera alertas y distribuye la app. No es el "cerebro" del asistente.

---

## 1. Arquitectura general

```
 ┌─────────────────────────── EN EL SENDERO (sin red) ───────────────────────────┐
 │                                                                                │
 │   CELULAR DEL VISITANTE  (modo avión)                                          │
 │   ├─ App Android "Guardián de altura"                                          │
 │   │   ├─ Modelo de lenguaje en el teléfono (Gemma 4 E2B)                        │
 │   │   ├─ Motor de reglas de triaje (verde / amarillo / rojo)                    │
 │   │   ├─ Voz → texto y texto → voz del propio teléfono                          │
 │   │   ├─ GPS: altitud y ritmo de ascenso                                        │
 │   │   └─ Datos de la visita (sendero, hora de regreso) recibidos en el check-in │
 │   └─ Versión liviana (sin modelo de lenguaje, solo reglas) para celulares viejos │
 │                                                                                │
 └────────────────────────────────────▲───────────────────────────────────────────┘
                                      │  QR / WiFi local
                                      │  (solo en la entrada: check-in, check-out,
                                      │   descarga de la app)
 ┌────────────────────── ESTACIÓN SOLAR (entrada del sendero) ────────────────────┐
 │  Panel + batería LiFePO4 + medidor de energía                                   │
 │  Raspberry Pi 5                                                                 │
 │  ├─ Red WiFi propia (sin internet) + portal cautivo                             │
 │  ├─ Backend: Python + FastAPI + SQLite                                          │
 │  │   ├─ Check-in / check-out                                                    │
 │  │   ├─ Revisión periódica de "quién no ha vuelto" → alertas                    │
 │  │   └─ Servidor de descarga de la app (APK + versión liviana)                  │
 │  └─ Tablet en modo kiosco: check-in + panel del guardaparques                   │
 └─────────────────────────────────────────────────────────────────────────────────┘
```

### Qué hace cada parte y dónde funciona

| Parte | Dónde corre | ¿Funciona en el sendero? |
|---|---|---|
| Guardián de altura (IA) | Celular | ✅ Sí, en modo avión |
| Reglas de triaje | Celular | ✅ Sí, también en la versión liviana |
| Check-in / check-out | Estación | Se hace en la entrada |
| Alertas de quién no ha vuelto | Estación | ✅ La estación vigila mientras el visitante está arriba |
| Panel del guardaparques | Tablet de la estación | Entrada |
| Descarga de la app | Estación (WiFi local) o antes del viaje | Entrada / casa |

---

## 2. Flujo completo del visitante

1. **Antes del viaje (ideal):** descarga la app desde un link que llega con la reserva o se lo da la agencia o el guía.
2. **En la entrada (si no la tiene):** se conecta al WiFi de la estación y descarga la app (Android) o abre la versión liviana.
3. **Check-in** en la tablet de la estación: grupo, número de personas, sendero, hora estimada de regreso y un contacto. La tablet muestra un **QR de la visita**.
4. **La app escanea ese QR** y guarda el sendero y la hora de regreso. Así puede recordarle al visitante cuándo debe bajar.
5. **En el sendero (modo avión):** si se siente mal, le habla a la app y recibe la recomendación por voz.
6. **Al volver:** muestra en la tablet el QR de su app (o el código corto que recibió) para hacer el **check-out**.
7. **Si no vuelve a tiempo:** la estación genera una alerta en el panel del guardaparques.

---

## 3. App del celular (Guardián de altura)

### Lenguaje y base
- **Kotlin (Android).**
- **Actualización (18-nov):** MediaPipe LLM Inference quedó solo en mantenimiento; el proyecto usa **LiteRT-LM** (`litertlm-android`). Ver `app-android/README.md`.
- Alternativa: un ejemplo de **llama.cpp para Android** con un modelo GGUF.

### Modelo de lenguaje en el celular
- **Gemma 4 E2B**, pensado para celulares: entiende texto, imagen y audio, maneja más de 140 idiomas, tiene licencia Apache 2.0 y ocupa menos de 1,5 GB de memoria.
- Se ejecuta con **LiteRT-LM** (archivo `.litertlm`, ~2,6 GB para Gemma 4 E2B) o, como alternativa, con **llama.cpp** (formato GGUF, cuantizado a 4 bits).
- **Probarlo antes** en los celulares del equipo: la velocidad depende mucho del modelo de teléfono.

### Voz
| Función | Opción principal | Alternativa |
|---|---|---|
| Voz → texto | `SpeechRecognizer` de Android **en modo sin conexión** (hay que descargar antes el paquete de español del teléfono) | **Vosk** para Android o **whisper.cpp** |
| Texto → voz | `TextToSpeech` de Android (voces del teléfono, funcionan sin conexión) | **Piper** |
| Audio directo al modelo | Gemma 4 entiende audio: se podría saltar el paso de voz a texto | Probarlo antes; si no funciona bien, usar la opción principal |

### Reglas y textos de recomendación
- **Motor de reglas en Kotlin:** síntomas + altitud + ritmo de ascenso → verde, amarillo o rojo.
- **Sin base vectorial en el celular:** en lugar de un RAG completo, cada nivel de gravedad trae **textos ya revisados** (protocolos de primeros auxilios y recomendaciones del parque) guardados en un archivo JSON dentro de la app. Es más simple, más rápido y más seguro.

### Otros componentes
| Función | Herramienta |
|---|---|
| GPS y altitud | `FusedLocationProvider` o `LocationManager` (funciona en modo avión) |
| Lectura del QR de la visita | **ML Kit Barcode Scanning** (sin conexión) |
| Datos locales | **Room** (SQLite) |
| Recordatorio de hora de regreso | `AlarmManager` / notificaciones locales |

### Versión liviana (para celulares viejos o iPhone)
- **Sin modelo de lenguaje:** un menú de preguntas ("¿te duele la cabeza?", "¿puedes caminar en línea recta?") con las mismas reglas de triaje.
- Puede ser una **página web guardada en el teléfono** (PWA) o un APK pequeño de pocos MB.
- **Ojo:** la PWA solo se puede guardar para usarla sin conexión si se sirve con **HTTPS** (ver sección 6).

---

## 4. Estación solar (entrada del sendero)

### Hardware
- **Raspberry Pi 5** (ya no necesita correr el modelo de lenguaje, así que no requiere mucha potencia).
- **Tablet en modo kiosco** para el check-in y el panel del guardaparques.
- Panel solar + batería LiFePO4 + sensor de energía INA219.

### Software
| Función | Herramienta |
|---|---|
| Backend | **Python** + `FastAPI` + `uvicorn` |
| Base de datos | `SQLite` (`SQLModel` o `sqlite3`) |
| Revisión de quién no ha vuelto | `APScheduler` (cada minuto) |
| Códigos QR de la visita | `qrcode` (Python) |
| WiFi + portal cautivo | `NetworkManager` (hotspot) + `dnsmasq` o `nodogsplash` |
| Descarga de la app | El mismo FastAPI sirve el APK y la versión liviana |
| Certificados HTTPS locales | `mkcert` |
| Medición de energía | INA219 + `adafruit-circuitpython-ina219` |
| Alertas físicas (opcional) | `gpiozero` (LED o buzzer) |
| Interfaz de la tablet | HTML + CSS + JavaScript (JavaScript simple, **htmx** o **Svelte**) |

### Modelo de lenguaje en la estación (opcional)
- No es obligatorio. Si sobra tiempo, un modelo pequeño con `llama.cpp` (`llama-server`) puede **redactar el resumen de cada alerta** para el guardaparques, por ejemplo: *"Grupo de 3 personas, sendero Valle de las Tumbas, debían volver a las 14:00, llevan 45 min de retraso"*.
- Sin modelo, el resumen se arma con una plantilla de texto, y funciona igual.

---

## 5. Cómo funciona el Guardián de altura

1. El visitante habla → el celular convierte la voz en texto.
2. El **modelo de lenguaje extrae los síntomas** en JSON, por ejemplo:
   `{"sintomas": ["dolor_cabeza", "mareo"], "duracion_min": 30}`
3. El **motor de reglas** cruza los síntomas con la **altitud del GPS** y el **ritmo de ascenso**, y decide:
   - 🟢 **Verde:** síntomas leves, puede seguir con precauciones (hidratarse, bajar el ritmo).
   - 🟡 **Amarillo:** detenerse, descansar y no subir más; si no mejora, bajar.
   - 🔴 **Rojo:** confusión, dificultad para caminar en línea recta o falta de aire en reposo → **bajar ya y pedir ayuda**.
4. La app toma el **texto ya revisado** que corresponde a ese nivel.
5. El modelo lo **adapta en lenguaje simple** a lo que dijo la persona, sin cambiar la decisión de las reglas.
6. El teléfono lo **lee en voz alta**.

> Las reglas deben salir de protocolos de primeros auxilios verificados, y la app siempre debe aclarar que **no reemplaza atención médica**.

---

## 6. HTTPS en la red local

Los navegadores solo dan acceso al **micrófono**, al **GPS** y al **guardado para usar sin conexión (PWA)** en páginas seguras (HTTPS). En una red local sin internet no hay certificado público.

| Situación | Solución |
|---|---|
| App Android | **No aplica:** una app nativa tiene acceso directo a micrófono y GPS |
| Tablet de la estación | Instalar el certificado raíz de **mkcert** en la tablet |
| Versión liviana como PWA | Certificado de **mkcert**; en el piloto real, mejor un APK pequeño |

---

## 7. Limitaciones a decir con honestidad

- **iPhone:** no permite instalar apps por fuera de la App Store. Para el piloto, los usuarios de iPhone usarían la versión liviana o descargarían la app antes desde la tienda.
- **Tamaño:** el modelo pesa ~1,5 GB. Descargarlo por el WiFi de la estación tarda unos minutos, y con muchas personas al tiempo se pone lento. Por eso conviene la descarga previa y la versión liviana.
- **Celulares viejos:** puede que no corran el modelo con fluidez. La versión liviana con reglas cubre ese caso.
- **Batería del celular:** el frío y el uso del modelo la gastan rápido. Hay que medir cuánto consume cada consulta.

---

## 8. Energía de la estación (estimación)

| Elemento | Valor estimado |
|---|---|
| Consumo de la Raspberry Pi 5 sin modelo de lenguaje | ~3–5 W |
| Panel solar | 30–50 W (más si se agrega el modelo en la estación) |
| Batería | LiFePO4 12 V, 20 Ah |
| Otros | Controlador de carga + convertidor de 12 V a 5 V / 5 A |

> Las baterías de litio comunes se dañan si se cargan por debajo de 0 °C. Usar LiFePO4 con protección de carga a baja temperatura, o una caja aislada.

**En la demo:**
- **Celular:** mostrar el porcentaje de batería que gasta cada consulta.
- **Estación:** mostrar la energía en vivo con el sensor INA219.

---

## 9. Estructura sugerida del proyecto

```
los-nevados/
├── app-android/                 # Kotlin
│   ├── llm/                     # carga y uso del modelo (LiteRT-LM)
│   ├── triage/                  # reglas de gravedad + textos revisados (JSON)
│   ├── voice/                   # voz a texto y texto a voz
│   ├── location/                # GPS, altitud, ritmo de ascenso
│   ├── visit/                   # QR de la visita, recordatorio de regreso
│   └── ui/
├── app-liviana/                 # versión sin modelo (PWA o APK pequeño)
├── estacion/
│   ├── backend/
│   │   ├── main.py              # FastAPI: rutas de la API
│   │   ├── db.py                # SQLite: visitas, check-in, check-out
│   │   ├── scheduler.py         # revisión de quién no ha vuelto
│   │   ├── alerts.py            # resumen de alertas (plantilla o LLM)
│   │   └── energy.py            # lectura del sensor INA219
│   ├── frontend/
│   │   ├── checkin/             # pantalla de check-in en la tablet
│   │   └── guardaparques/       # panel de alertas
│   └── descargas/               # APK + versión liviana
└── docs/
    └── protocolos/              # fuentes de las reglas y textos
```

---

## 10. Reparto del equipo (3–4 personas)

| Persona | Responsabilidad |
|---|---|
| 1 | **App Android:** modelo en el celular, voz, GPS |
| 2 | **Reglas de triaje** + textos revisados + prompts del modelo + versión liviana |
| 3 | **Estación:** backend, check-in y check-out, alertas, panel del guardaparques, descarga de la app |
| 4 (si la hay) | Hardware, WiFi, medición de energía, pitch |

---

## 11. Plan para las 6 horas del evento

| Hora | Qué hacer |
|---|---|
| **0:00–0:30** | Verificar que todo enciende sin internet: el modelo corre en el celular y la estación arranca. Repartir tareas. Confirmar con los organizadores que la idea no existe ya. |
| **0:30–2:30** | Piezas por separado: app con modelo + voz; reglas de triaje + textos; backend de check-in y check-out; pantalla de la tablet. |
| **2:30–3:30** | Unir la app: voz → modelo → reglas → respuesta por voz. **Primer flujo completo en modo avión.** |
| **3:30–4:30** | Unir con la estación: QR de la visita, check-out, alertas de quién no ha vuelto, panel del guardaparques. |
| **4:30–5:15** | Pruebas en modo avión y sin cargador. Arreglar errores. **Congelar el código.** |
| **5:15–6:00** | Ensayar el pitch y la demo al menos 2 veces. Preparar el plan de piloto con costos. |

**Regla de oro:** si a las 4:30 algo no funciona, se recorta. Prioridad: (1) Guardián de altura en modo avión, (2) check-in y alerta, (3) todo lo demás.

---

## 12. Checklist antes del 26 de noviembre

**App del celular**
- [x] App propia con LiteRT-LM **compilando** (APK de depuración listo).
- [ ] App **corriendo con el modelo** en al menos 2 celulares.
- [ ] Gemma 4 E2B descargado en el formato que use la librería elegida, y probado en esos celulares (medir velocidad y batería).
- [ ] Paquete de reconocimiento de voz en español descargado en los celulares (para que funcione sin conexión).
- [ ] Android Studio, SDK y dependencias **instaladas y descargadas** (Gradle necesita internet la primera vez).

**Estación**
- [ ] Raspberry Pi 5 armada, con FastAPI, APScheduler y demás librerías instaladas.
- [ ] Hotspot WiFi + portal cautivo funcionando.
- [ ] Tablet con el certificado de **mkcert** instalado.
- [ ] Power bank o batería + sensor INA219 para la demo de energía.

**Contenido**
- [ ] Protocolos de primeros auxilios en altura y recomendaciones del parque recopilados.
- [ ] Primera versión de las reglas verde / amarillo / rojo escrita y revisada.

**Prueba final**
- [ ] Flujo completo en modo avión y sin cargador: check-in → sendero → consulta por voz → check-out.
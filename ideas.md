# Ideas – Hackatón PNN Los Nevados
 
**Reto:** asistente de IA que funcione 100 % en "modo avión" (sin internet ni red eléctrica) en el PNN Los Nevados.
**Evento:** 26 de noviembre · 6 h presenciales · U. de Caldas (Sede LANS)
 
**Orden de importancia.** Las ideas están ordenadas según:
1. Impacto real en el parque.
2. Qué tan bien encaja con los organizadores (UdeC, ACOPI, UTON).
3. Si se puede tener una demo funcionando en 6 horas.
4. Si es fácil de pilotear de verdad.
5. Riesgo de que ya exista o de que compita con algo del parque.
---
 
## 1. "Guardián de altura": asistente de seguridad para el visitante
 
Una app de celular que funciona sin internet. Le preguntas por voz ("me duele la cabeza y estoy mareado") y te ayuda a distinguir entre mal de altura, hipotermia o deshidratación. Te dice qué hacer y cuándo bajar. También puede cruzar lo que dices con la altitud que marca el GPS (que funciona en modo avión) y con el ritmo de ascenso.
 
- **Tecnología:** modelo de lenguaje pequeño (Gemma, Qwen o Phi de 1 a 3 mil millones de parámetros, con llama.cpp o MediaPipe), Whisper.cpp para entender la voz y Piper para responder hablando. Las respuestas salen de protocolos de primeros auxilios guardados en el teléfono, así no se las inventa.
- **Por qué gana:** el problema es real y salva vidas, y la demo es muy clara. Además, la U. de Caldas y la concesión ya cofinanciaron una investigación sobre actividad física en turistas en el Nevado del Ruiz, así que la idea encaja con el trabajo de los organizadores.
- **Por qué es la #1:** es la que más puntúa en todos los criterios a la vez.
---
 
## 2. "¿Quién sigue en la montaña?"
 
En la entrada, el visitante hace check-in con la estación solar: grupo, sendero y hora estimada de regreso. Si a la hora de cierre no ha hecho check-out, el sistema alerta al guardaparques con el último sendero registrado.
 
- **Tecnología:** la estación solar (idea 3) con una app web local. El check-in y el check-out se hacen desde el celular del visitante conectado al WiFi de la estación, o con un código QR. Un modelo de lenguaje pequeño puede tomar el registro por voz y generar el resumen de alerta para el guardaparques.
- **Por qué gana:** la plataforma de reservas sabe quién entra, pero no quién falta por salir. Es simple, útil y fácil de pilotear.
- **Por qué es la #2:** es la más fácil de construir en 6 horas y de instalar al día siguiente, y le resuelve un problema a la UTON sin competir con su plataforma.
---
 
## 3. Estación-asistente solar en puntos clave
 
Una Raspberry Pi o un mini PC con panel solar y batería, instalada en un refugio o en la entrada, que crea su propia red WiFi local sin internet. Los visitantes se conectan y usan el asistente desde su celular sin instalar nada.
 
- **Por qué gana:** responde literalmente a "sin red eléctrica" y queda como infraestructura que el parque puede instalar. Los jurados técnicos lo valoran.
- **Combina bien con:** las ideas 1, 2, 5, 6 y 7, porque puede ser el "servidor" donde viven.
- **Por qué es la #3:** sola no es una idea, pero es la base que convierte las ideas 1 y 2 en un sistema completo. **Recomendación: presentar 1 + 2 + 3 juntas como un solo producto.**
---
 
## 4. Regreso guiado en la niebla
 
En Los Nevados la neblina puede cerrarse en minutos. La app graba tu ruta de subida y, si te desorientas, te guía de regreso por voz ("gira a la izquierda, 40 metros"), sin tener que mirar la pantalla y con guantes puestos.
 
- **Tecnología:** GPS del celular (funciona en modo avión), grabación del recorrido, brújula del teléfono y voz sin conexión (Piper). Un modelo de lenguaje pequeño puede atender preguntas como "¿cuánto me falta?" o "¿voy bien?".
- **Por qué gana:** es un problema muy propio del parque y el jurado lo entiende de inmediato.
- **Por qué es la #4:** tiene mucho impacto, pero es difícil demostrarla dentro de un salón (no hay niebla ni sendero real). Funciona mejor como módulo extra de la idea 1.
---
 
## 5. Bitácora de alerta volcánica y de clima
 
El asistente explica qué hacer según el nivel de alerta del Nevado del Ruiz (que el guardaparques actualiza a mano al salir) y analiza lo que reporta el visitante ("huele a azufre", "cae ceniza") para recomendarle qué hacer.
 
- **Por qué es la #5:** es muy relevante para el parque y fácil de construir con búsqueda local (RAG), pero se puede integrar como una función más del asistente de la idea 1.
---
 
## 6. Reporte ciudadano de problemas
 
El visitante toma una foto de basura, un sendero dañado o una fogata. La IA la clasifica, le pone ubicación y hora, y la guarda hasta que haya señal para enviarla al parque.
 
- **Tecnología:** clasificador de imágenes pequeño (TFLite), GPS y una cola de envío que espera a que haya señal.
- **Por qué gana:** SICO SMART es solo para el personal; para visitantes no existe nada parecido. Convierte a los 70.000+ visitantes al año en "ojos" del parque.
- **Por qué es la #6:** es útil y fácil, pero tiene menos urgencia que la seguridad de las personas.
---
 
## 7. Guía e intérprete del parque sin conexión
 
Un "chat con el parque": senderos, reglas, historia, geología del volcán, retroceso de los glaciares, qué hacer si hay ceniza. Funciona con búsqueda local (RAG) sobre documentos oficiales del parque y de Parques Nacionales, todo guardado en el dispositivo. Diferenciador posible: versión infantil o en lenguas indígenas.
 
- **Ojo:** el parque trabaja con intérpretes del patrimonio que son de la comunidad local. Preséntenlo como herramienta de apoyo para el intérprete, no como su reemplazo.
- **Por qué es la #7:** es fácil de hacer, pero arriesga chocar con los intérpretes locales y con el servicio de interpretación que ofrece la UTON.
---
 
## 8. Asistente del guardaparques
 
Pensado para el personal del parque, no para turistas. Registra por voz lo que ve ("avistamiento de danta, cerca de la laguna del Otún, dos individuos") y lo convierte en un registro ordenado con GPS, hora y foto. Cuando vuelve a tener señal, sincroniza todo.
 
- **Ojo:** el parque ya usa SICO SMART para registrar patrullajes. Si van por esta idea, preséntenla como una capa de voz que alimenta SICO SMART, no como un reemplazo.
- **Por qué es la #8:** se superpone con una herramienta que ya existe.
---
 
## 9. Identificador de flora y fauna del páramo
 
Le tomas una foto a un frailejón, una huella o un ave, y el asistente te dice qué especie es, si está amenazada y cómo comportarte cerca de ella (no tocar, no alimentar). El oso andino, la danta de montaña y las aves endémicas son buen material.
 
- **Tecnología:** modelo de clasificación de imágenes ya entrenado y ajustado (MobileNet o EfficientNet en TFLite) más una ficha local por especie.
- **Ojo:** en 6 horas no alcanzas a entrenar mucho, así que hay que llegar con un conjunto de fotos de 10 a 15 especies.
- **Por qué es la #9:** apps como Seek o Merlin ya hacen algo parecido sin conexión, requiere preparar datos antes y tiene menos impacto en seguridad.
---
 
## ⚠️ Preguntar en el evento si se puede
 
### 10. Red de emergencia con LoRa/Meshtastic y una IA que filtra los mensajes
 
Varios dispositivos de radio de bajo consumo que se pasan mensajes de uno a otro por kilómetros. La IA del dispositivo resume y prioriza: convierte "auxilio, persona caída, no responde" en una alerta con coordenadas y nivel de urgencia.
 
- **Ojo:** pregunten a los organizadores si la radio cuenta como "modo avión". No es internet, pero alguien podría interpretarlo distinto.
- Si la aprueban, sube de puesto: conectaría la estación de la idea 3 con las alertas de la idea 2.
---
 
## Antes del evento
 
- [ ] Descargar modelos, librerías y documentos del parque (en el evento puede no haber buen WiFi).
- [ ] Confirmar con alguien de la UTON o del parque que la idea finalista no existe ya internamente.
- [ ] Preparar la demo en vivo: celular en modo avión y sin cargador frente al jurado.
- [ ] Tener una propuesta concreta de piloto: dónde, cuántos equipos y cuánto cuestan.
 
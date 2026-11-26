# Fuentes de las reglas de triaje

Cada regla de `triaje/reglas.json` cita uno o más de estos identificadores en su campo `fuente`.

| Id | Fuente | Se usa para |
|---|---|---|
| `LLS-2018` | Roach RC et al. *The 2018 Lake Louise Acute Mountain Sickness Score.* High Altitude Medicine & Biology, 2018. | Definición de mal agudo de montaña: dolor de cabeza + al menos otro síntoma (gastrointestinal, fatiga, mareo) tras subir por encima de ~2500 m. |
| `WMS-ALT-2019` | Luks AM et al. *Wilderness Medical Society Clinical Practice Guidelines for the Prevention and Treatment of Acute Altitude Illness: 2019 Update.* Wilderness & Environmental Medicine, 2019. | Señales de edema cerebral (confusión, ataxia) y pulmonar (falta de aire en reposo, tos con espuma); no seguir subiendo con síntomas; bajar si empeora. |
| `WMS-HIPO-2019` | Dow J et al. *Wilderness Medical Society Clinical Practice Guidelines for the Out-of-Hospital Evaluation and Treatment of Accidental Hypothermia: 2019 Update.* Wilderness & Environmental Medicine, 2019. | Hipotermia leve (temblor) vs. grave (deja de temblar, confusión); mover con suavidad; aislar del frío. |
| `WMS-CONG-2019` | McIntosh SE et al. *Wilderness Medical Society Clinical Practice Guidelines for the Prevention and Treatment of Frostbite: 2019 Update.* Wilderness & Environmental Medicine, 2019. | No frotar; no recalentar si hay riesgo de que se vuelva a congelar. |
| `PA` | Primeros auxilios básicos (por definir: Cruz Roja Colombiana u otra fuente local). | Desmayo (posición lateral), deshidratación. |

## Pendiente

- [ ] Revisión de reglas y textos por un profesional de salud (idealmente con experiencia en montaña).
- [ ] Cambiar `"estado": "borrador"` a `"revisado"` y llenar `revisado_por` en los tres JSON.
- [ ] Confirmar con el parque el número y el procedimiento de emergencia (hoy los textos dicen 123).
- [ ] Definir la fuente concreta de `PA`.

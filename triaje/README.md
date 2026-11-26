# Triaje

Reglas de gravedad y textos de recomendación compartidos por `app-android/` y `app-liviana/`.

> **Estado: borrador.** Falta la revisión de un profesional de salud (ver `docs/protocolos/fuentes.md`).

## Flujo

1. El modelo de lenguaje extrae síntomas **del catálogo** en JSON: `{"sintomas": ["dolor_cabeza", "mareo"]}`
2. Las reglas cruzan síntomas + altitud (GPS) + ritmo de ascenso → 🟢 verde / 🟡 amarillo / 🔴 rojo.
3. Se arma la respuesta con los textos revisados del nivel y de cada condición detectada.
4. El modelo solo adapta esos textos al lenguaje de la persona. **Nunca cambia el nivel.**

## Archivos

| Archivo | Contenido |
|---|---|
| `sintomas.json` | Catálogo cerrado de síntomas, con la pregunta para la versión liviana y sinónimos para el prompt. |
| `reglas.json` | Condiciones de cada nivel. El nivel final es el más grave que se cumpla. |
| `textos.json` | Título, mensaje y acciones por nivel, más acciones por condición. |
| `motor.py` | Implementación de referencia (el port a Kotlin debe dar los mismos resultados). |
| `test_motor.py` | Pruebas: casos clínicos y reglas de integridad de los JSON. |

## Decisiones de seguridad

- **Sin síntomas reconocidos → `sin_datos`**, nunca verde: se pide responder el cuestionario.
- **Síntomas fuera del catálogo se ignoran** (si el modelo inventa uno, no afecta la decisión).
- **Sin GPS se asume altura** (> 2500 m): en el parque casi todo lo está.
- **Sin ritmo de ascenso no se escala** de nivel.
- En amarillo o rojo solo se muestran los consejos de ese nivel, para que la respuesta hablada sea corta.

## Uso

Desde la raíz del proyecto:

```powershell
python -m unittest triaje.test_motor -v
```

```powershell
python -m triaje.motor dolor_cabeza mareo --altitud 4200 --ritmo 600
```

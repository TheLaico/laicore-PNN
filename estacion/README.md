# Estación solar

Backend en Python (FastAPI + SQLite) que corre en una Raspberry Pi 5 sin internet.

| Archivo | Responsabilidad |
|---|---|
| `backend/main.py` | Rutas de la API y páginas estáticas |
| `backend/db.py` | Visitas, check-in y check-out (SQLite) |
| `backend/scheduler.py` | Revisión cada minuto de quién no ha vuelto |
| `backend/alerts.py` | Resumen de alertas (plantilla; LLM opcional) |
| `backend/energy.py` | Sensor INA219 (en el PC devuelve valores **simulados**, marcados como tales) |
| `backend/config.py` | Base de datos, tolerancia, intervalo de revisión, zona horaria |
| `backend/demo.py` | Visitas de ejemplo para ensayar |
| `frontend/` | Pantallas de la tablet (`checkin/`, `guardaparques/`, `comun/`) |
| `backend/senderos.json` | Lista de senderos (**por confirmar con el parque**) |

## Instalación y arranque (desde `estacion/`)

```powershell
python -m venv .venv
```

```powershell
.venv\Scripts\python -m pip install -r requirements.txt
```

```powershell
.venv\Scripts\python -m uvicorn backend.main:app --host 0.0.0.0 --port 8000
```

Documentación interactiva de la API: <http://localhost:8000/docs>

```powershell
.venv\Scripts\python -m pytest tests -q
```

## API

| Método | Ruta | Uso |
|---|---|---|
| GET | `/api/salud` | Estado y hora de la estación |
| GET | `/api/senderos` | Senderos para el formulario de check-in |
| POST | `/api/visitas` | Check-in. Devuelve el **código de 6 caracteres** y la URL del QR |
| GET | `/api/visitas?estado=activas\|todas` | Visitas en la montaña (o todas) |
| GET | `/api/visitas/{codigo}` | Una visita |
| GET | `/api/visitas/{codigo}/qr.png` | QR que escanea la app |
| POST | `/api/visitas/{codigo}/checkout` | Check-out |
| GET | `/api/alertas` | Visitas retrasadas con resumen para el guardaparques |
| POST | `/api/visitas/{codigo}/atender` | El guardaparques marca la alerta como atendida (con nota) |
| GET | `/api/energia` | Voltaje, corriente y potencia |

## Pantallas (tablet)

Todo es HTML, CSS y JavaScript sin librerías ni fuentes externas: **funciona sin internet**.

| Ruta | Para quién | Qué hace |
|---|---|---|
| `/checkin/` | Visitante | **Entrada:** responsable, contacto, personas, sendero y hora de regreso (con atajos "en 2 h", "en 3 h"…). Muestra el **QR** para la app y el **código** de 6 caracteres. Vuelve sola al formulario a los 3 min. **Salida:** se escribe el código. |
| `/guardaparques/` | Guardaparques | Cifras (retrasados, grupos y personas en la montaña, próximo regreso), **alertas** con resumen y retraso, nota y "marcar como atendida", "ya salió", tabla de grupos y energía. Se actualiza cada 10 s. Pita con alertas nuevas (activar el sonido con un toque). No se redibuja mientras se escribe una nota. |

La fecha del regreso se toma del **reloj de la estación**, no del de la tablet.

### Ensayar la demo

```powershell
.venv\Scripts\python -m backend.demo --limpiar
```

Carga 5 grupos de ejemplo, 2 de ellos ya retrasados. Sin `--limpiar` agrega 5 más (sirve para mostrar una alerta nueva llegando en vivo).

### Ejemplo de check-in

```json
{"responsable": "Ana Gómez", "personas": 3, "sendero": "Valle de las Tumbas",
 "contacto": "300 000 0000", "regreso_estimado": "2026-11-26T14:00:00"}
```

Una hora sin zona horaria se interpreta como **hora de Colombia (UTC-5)**. En la base todo se guarda en UTC.

### Contenido del QR

```json
{"v":1,"codigo":"K7P2QX","sendero":"Valle de las Tumbas","regreso":"2026-11-26T14:00:00-05:00"}
```

## Reglas

- Una visita pasa a **retrasada** cuando han pasado `NEVADOS_TOLERANCIA_MIN` (15 por defecto) minutos desde la hora estimada de regreso.
- El código evita los caracteres confusos (0/O, 1/I/L) y acepta minúsculas.

## ⚠️ Hora de la Raspberry Pi

Sin internet la Pi no puede sincronizar la hora, y **todas las alertas dependen de ella**.
La Pi 5 tiene reloj propio (RTC), pero necesita su **batería** (conector J5) para conservar la hora apagada.
Revisar `/api/salud` al arrancar la estación.

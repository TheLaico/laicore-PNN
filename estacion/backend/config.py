"""Configuración de la estación (se puede cambiar con variables de entorno)."""
import os
from datetime import datetime, timedelta, timezone
from pathlib import Path
    
# Colombia: UTC-5 todo el año (sin horario de verano). Fijo para no depender de tzdata en la Pi.
ZONA = timezone(timedelta(hours=-5), "COT")

BASE = Path(__file__).resolve().parent.parent  # carpeta estacion/

DB_URL = os.getenv("NEVADOS_DB", f"sqlite:///{BASE / 'estacion.db'}")
# Minutos de gracia después de la hora estimada de regreso antes de alertar.
TOLERANCIA_MIN = int(os.getenv("NEVADOS_TOLERANCIA_MIN", "15"))
# Cada cuántos segundos se revisa quién no ha vuelto.
INTERVALO_REVISION_S = int(os.getenv("NEVADOS_INTERVALO_S", "60"))
# Activar el planificador en segundo plano (las pruebas lo apagan).
PLANIFICADOR = os.getenv("NEVADOS_PLANIFICADOR", "1") == "1"


def ahora() -> datetime:
    """Hora actual en UTC. Las pruebas la reemplazan para simular el paso del tiempo."""
    return datetime.now(timezone.utc)

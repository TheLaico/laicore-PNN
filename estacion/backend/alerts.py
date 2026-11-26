"""Resumen de alertas para el guardaparques (plantilla; un LLM local es opcional)."""
from __future__ import annotations

from datetime import datetime

from . import config
from .db import Visita


def minutos_retraso(v: Visita, momento: datetime | None = None) -> int:
    momento = momento or config.ahora()
    return max(0, int((momento - v.regreso_estimado).total_seconds() // 60))


def _duracion(minutos: int) -> str:
    h, m = divmod(minutos, 60)
    if h and m:
        return f"{h} h {m} min"
    return f"{h} h" if h else f"{m} min"


def resumen(v: Visita, momento: datetime | None = None) -> str:
    personas = "1 persona" if v.personas == 1 else f"{v.personas} personas"
    hora = v.regreso_estimado.astimezone(config.ZONA).strftime("%H:%M")
    texto = (
        f"Grupo de {personas} (responsable: {v.responsable}), sendero {v.sendero}. "
        f"Debían volver a las {hora}; llevan {_duracion(minutos_retraso(v, momento))} de retraso."
    )
    if v.contacto:
        texto += f" Contacto: {v.contacto}."
    return texto

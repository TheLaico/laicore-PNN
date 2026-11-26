"""Revisión periódica de quién no ha vuelto."""
from __future__ import annotations

import logging

from apscheduler.schedulers.background import BackgroundScheduler

from . import alerts, config, db

log = logging.getLogger("estacion.alertas")


def revisar() -> list[str]:
    """Marca las visitas que pasaron a 'retrasada'. Devuelve los códigos nuevos en alerta."""
    nuevas = []
    momento = config.ahora()
    with db.sesion() as s:
        for v in db.activas(s):
            if v.alerta_desde is None and db.estado(v, momento) == "retrasada":
                v.alerta_desde = momento
                s.add(v)
                nuevas.append(v.codigo)
                log.warning("ALERTA %s: %s", v.codigo, alerts.resumen(v, momento))
                # Aquí se puede encender un LED o buzzer con gpiozero.
        s.commit()
    return nuevas


def iniciar() -> BackgroundScheduler:
    planificador = BackgroundScheduler()
    planificador.add_job(revisar, "interval", seconds=config.INTERVALO_REVISION_S, id="revisar")
    planificador.start()
    return planificador

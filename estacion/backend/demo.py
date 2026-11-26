"""Carga visitas de ejemplo para ensayar la demo (incluye grupos retrasados).

Desde la carpeta estacion/:
    .venv\\Scripts\\python -m backend.demo            # agrega visitas de ejemplo
    .venv\\Scripts\\python -m backend.demo --limpiar  # borra todas las visitas antes
"""
from __future__ import annotations

import argparse
from datetime import timedelta

from sqlmodel import delete

from . import config, db

# (responsable, personas, sendero, contacto, minutos desde la entrada, minutos hasta el regreso)
EJEMPLOS = [
    ("Laura Ríos", 4, "Valle de las Tumbas", "310 555 0101", 150, -50),   # retrasada 50 min
    ("Grupo colegio San José", 12, "Laguna del Otún", "", 240, -20),     # retrasada 20 min
    ("Andrés Molina", 2, "Nevado Santa Isabel", "320 555 0144", 90, 75),
    ("Familia Ortiz", 5, "Valle de las Tumbas", "315 555 0190", 30, 150),
    ("Camila Duarte", 1, "Laguna del Otún", "", 10, 240),
]


def cargar(limpiar: bool) -> None:
    db.crear_tablas()
    ahora = config.ahora()
    with db.sesion() as s:
        if limpiar:
            s.exec(delete(db.Visita))
        for responsable, personas, sendero, contacto, hace, falta in EJEMPLOS:
            s.add(db.Visita(
                codigo=db.nuevo_codigo(s),
                responsable=responsable,
                personas=personas,
                sendero=sendero,
                contacto=contacto,
                entrada=ahora - timedelta(minutes=hace),
                regreso_estimado=ahora + timedelta(minutes=falta),
            ))
        s.commit()
    print(f"Cargadas {len(EJEMPLOS)} visitas de ejemplo (2 retrasadas).")


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--limpiar", action="store_true", help="borra todas las visitas antes de cargar")
    cargar(p.parse_args().limpiar)

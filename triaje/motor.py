"""Motor de reglas de triaje (implementación de referencia).

La app Android lo porta a Kotlin. Este archivo y `test_motor.py` definen el
comportamiento esperado: si el port da otro resultado, el port está mal.

Uso rápido:
    python -m triaje.motor dolor_cabeza mareo --altitud 4200 --ritmo 600
"""
from __future__ import annotations

import argparse
import json
from dataclasses import dataclass
from pathlib import Path

CARPETA = Path(__file__).parent
GRAVEDAD = {"sin_datos": 0, "verde": 1, "amarillo": 2, "rojo": 3}
CLAVES_SI = {"cualquiera", "todos", "minimo", "altitud_min_m", "ritmo_ascenso_min_m_h"}


@dataclass
class Resultado:
    nivel: str
    titulo: str
    mensaje: str
    acciones: list[str]
    aviso: str
    reglas: list[str]       # ids de reglas que se cumplieron, de más a menos grave
    sintomas: list[str]     # síntomas reconocidos
    ignorados: list[str]    # ids que no están en el catálogo (p. ej. inventados por el modelo)


def _leer(nombre: str, carpeta: Path) -> dict:
    return json.loads((carpeta / nombre).read_text(encoding="utf-8"))


class Motor:
    def __init__(self, carpeta: Path = CARPETA):
        self.sintomas = _leer("sintomas.json", carpeta)["sintomas"]
        self.reglas = _leer("reglas.json", carpeta)["reglas"]
        self.textos = _leer("textos.json", carpeta)
        self.ids = {s["id"] for s in self.sintomas}
        self._validar()
        # Orden estable: más grave primero, luego el orden del archivo.
        self.reglas.sort(key=lambda r: -GRAVEDAD[r["nivel"]])

    def _validar(self) -> None:
        for r in self.reglas:
            si = r["si"]
            if r["nivel"] not in GRAVEDAD or r["nivel"] == "sin_datos":
                raise ValueError(f"{r['id']}: nivel inválido {r['nivel']!r}")
            if extra := set(si) - CLAVES_SI:
                raise ValueError(f"{r['id']}: claves desconocidas {extra}")
            usados = si.get("cualquiera", []) + si.get("todos", []) + si.get("minimo", {}).get("de", [])
            if faltan := set(usados) - self.ids:
                raise ValueError(f"{r['id']}: síntomas fuera del catálogo {faltan}")
            if r["condicion"] not in self.textos["condiciones"]:
                raise ValueError(f"{r['id']}: sin textos para la condición {r['condicion']!r}")

    @staticmethod
    def _cumple(si: dict, presentes: set[str], altitud: float | None, ritmo: float | None) -> bool:
        if "cualquiera" in si and not presentes & set(si["cualquiera"]):
            return False
        if "todos" in si and not set(si["todos"]) <= presentes:
            return False
        if "minimo" in si and len(presentes & set(si["minimo"]["de"])) < si["minimo"]["n"]:
            return False
        # Sin GPS asumimos que sí estamos en altura (conservador).
        if "altitud_min_m" in si and altitud is not None and altitud < si["altitud_min_m"]:
            return False
        # Sin ritmo conocido no escalamos.
        if "ritmo_ascenso_min_m_h" in si and (ritmo is None or ritmo < si["ritmo_ascenso_min_m_h"]):
            return False
        return True

    def evaluar(
        self,
        sintomas: list[str],
        altitud_m: float | None = None,
        ritmo_ascenso_m_h: float | None = None,
    ) -> Resultado:
        presentes = {s for s in sintomas if s in self.ids}
        ignorados = sorted({s for s in sintomas if s not in self.ids})

        cumplidas = [r for r in self.reglas if self._cumple(r["si"], presentes, altitud_m, ritmo_ascenso_m_h)]
        nivel = cumplidas[0]["nivel"] if cumplidas else "sin_datos"

        base = self.textos["niveles"][nivel]
        acciones = list(base["acciones"])
        # Solo los consejos del nivel final: en una emergencia sobran los consejos leves.
        for r in (r for r in cumplidas if r["nivel"] == nivel):
            for a in self.textos["condiciones"][r["condicion"]]:
                if a not in acciones:
                    acciones.append(a)

        return Resultado(
            nivel=nivel,
            titulo=base["titulo"],
            mensaje=base["mensaje"],
            acciones=acciones,
            aviso=self.textos["aviso"],
            reglas=[r["id"] for r in cumplidas],
            sintomas=sorted(presentes),
            ignorados=ignorados,
        )


def _main() -> None:
    p = argparse.ArgumentParser(description="Evalúa síntomas con las reglas de triaje.")
    p.add_argument("sintomas", nargs="*", help="ids del catálogo, p. ej. dolor_cabeza mareo")
    p.add_argument("--altitud", type=float, help="altitud en metros")
    p.add_argument("--ritmo", type=float, help="ritmo de ascenso en m/h")
    a = p.parse_args()
    r = Motor().evaluar(a.sintomas, a.altitud, a.ritmo)
    print(f"[{r.nivel.upper()}] {r.titulo}\n{r.mensaje}\n")
    for acc in r.acciones:
        print(f" - {acc}")
    print(f"\n{r.aviso}\nReglas: {', '.join(r.reglas) or '—'}")
    if r.ignorados:
        print(f"Ignorados (fuera del catálogo): {', '.join(r.ignorados)}")


if __name__ == "__main__":
    _main()

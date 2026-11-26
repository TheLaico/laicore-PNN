"""API de la estación: check-in, check-out, alertas y energía.

Arrancar desde la carpeta estacion/:
    .venv\\Scripts\\python -m uvicorn backend.main:app --host 0.0.0.0 --port 8000
"""
from __future__ import annotations

import io
import json
import logging
from contextlib import asynccontextmanager
from datetime import datetime, timezone
from pathlib import Path

import qrcode
from fastapi import FastAPI, HTTPException, Query
from fastapi.responses import RedirectResponse, Response
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field, field_validator

from . import alerts, config, db, energy, scheduler

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")

AQUI = Path(__file__).parent
SENDEROS = json.loads((AQUI / "senderos.json").read_text(encoding="utf-8"))["senderos"]


@asynccontextmanager
async def ciclo_de_vida(app: FastAPI):
    db.crear_tablas()
    planificador = scheduler.iniciar() if config.PLANIFICADOR else None
    yield
    if planificador:
        planificador.shutdown(wait=False)


app = FastAPI(title="Estación PNN Los Nevados", lifespan=ciclo_de_vida)


# ---------- Modelos de entrada y salida ----------

class CheckIn(BaseModel):
    responsable: str = Field(min_length=2, max_length=80)
    personas: int = Field(ge=1, le=50)
    sendero: str = Field(min_length=2, max_length=80)
    contacto: str = Field(default="", max_length=80)
    regreso_estimado: datetime  # sin zona horaria => hora de Colombia

    @field_validator("regreso_estimado")
    @classmethod
    def _con_zona(cls, v: datetime) -> datetime:
        return v.replace(tzinfo=config.ZONA) if v.tzinfo is None else v


class Atender(BaseModel):
    nota: str = Field(default="", max_length=300)


class VisitaOut(BaseModel):
    codigo: str
    responsable: str
    personas: int
    sendero: str
    contacto: str
    entrada: datetime
    regreso_estimado: datetime
    salida: datetime | None
    estado: str
    minutos_retraso: int
    alerta_atendida: datetime | None
    nota_guardaparques: str
    resumen: str | None
    qr_url: str


def _salida(v: db.Visita) -> VisitaOut:
    est = db.estado(v)
    z = config.ZONA
    return VisitaOut(
        codigo=v.codigo,
        responsable=v.responsable,
        personas=v.personas,
        sendero=v.sendero,
        contacto=v.contacto,
        entrada=v.entrada.astimezone(z),
        regreso_estimado=v.regreso_estimado.astimezone(z),
        salida=v.salida.astimezone(z) if v.salida else None,
        estado=est,
        minutos_retraso=alerts.minutos_retraso(v) if est == "retrasada" else 0,
        alerta_atendida=v.alerta_atendida.astimezone(z) if v.alerta_atendida else None,
        nota_guardaparques=v.nota_guardaparques,
        resumen=alerts.resumen(v) if est == "retrasada" else None,
        qr_url=f"/api/visitas/{v.codigo}/qr.png",
    )


def _obtener(s, codigo: str) -> db.Visita:
    v = db.buscar(s, codigo)
    if v is None:
        raise HTTPException(404, "No existe una visita con ese código.")
    return v


# ---------- Rutas ----------

@app.get("/api/salud")
def salud():
    # La Pi no tiene internet para sincronizar la hora: revisar que esta hora sea correcta.
    return {"ok": True, "hora": config.ahora().astimezone(config.ZONA)}


@app.get("/api/senderos")
def senderos():
    return SENDEROS


@app.post("/api/visitas", response_model=VisitaOut, status_code=201)
def check_in(datos: CheckIn):
    momento = config.ahora()
    if datos.regreso_estimado <= momento:
        raise HTTPException(422, "La hora de regreso debe ser posterior a la hora actual.")
    with db.sesion() as s:
        v = db.Visita(
            codigo=db.nuevo_codigo(s),
            responsable=datos.responsable.strip(),
            personas=datos.personas,
            sendero=datos.sendero.strip(),
            contacto=datos.contacto.strip(),
            entrada=momento,
            # Siempre UTC en la base: SQLite no guarda la zona horaria.
            regreso_estimado=datos.regreso_estimado.astimezone(timezone.utc),
        )
        s.add(v)
        s.commit()
        s.refresh(v)
        return _salida(db.normalizar(v))


@app.get("/api/visitas", response_model=list[VisitaOut])
def listar(estado: str = Query("activas", pattern="^(activas|todas)$")):
    with db.sesion() as s:
        if estado == "activas":
            visitas = db.activas(s)
        else:
            visitas = [db.normalizar(v) for v in s.exec(db.select(db.Visita).order_by(db.Visita.entrada.desc())).all()]
        return [_salida(v) for v in visitas]


@app.get("/api/visitas/{codigo}", response_model=VisitaOut)
def ver(codigo: str):
    with db.sesion() as s:
        return _salida(_obtener(s, codigo))


@app.get("/api/visitas/{codigo}/qr.png")
def qr(codigo: str):
    """QR que escanea la app: guarda el sendero y la hora de regreso para el recordatorio."""
    with db.sesion() as s:
        v = _obtener(s, codigo)
        carga = json.dumps(
            {"v": 1, "codigo": v.codigo, "sendero": v.sendero,
             "regreso": v.regreso_estimado.astimezone(config.ZONA).isoformat()},
            ensure_ascii=False, separators=(",", ":"),
        )
    buf = io.BytesIO()
    qrcode.make(carga).save(buf, format="PNG")
    return Response(buf.getvalue(), media_type="image/png")


@app.post("/api/visitas/{codigo}/checkout", response_model=VisitaOut)
def check_out(codigo: str):
    with db.sesion() as s:
        v = _obtener(s, codigo)
        if v.salida is not None:
            raise HTTPException(409, "Esta visita ya hizo check-out.")
        v.salida = config.ahora()
        s.add(v)
        s.commit()
        s.refresh(v)
        return _salida(db.normalizar(v))


@app.get("/api/alertas", response_model=list[VisitaOut])
def alertas_activas():
    """Visitas retrasadas, las de más retraso primero."""
    with db.sesion() as s:
        retrasadas = [v for v in db.activas(s) if db.estado(v) == "retrasada"]
        retrasadas.sort(key=lambda v: v.regreso_estimado)
        return [_salida(v) for v in retrasadas]


@app.post("/api/visitas/{codigo}/atender", response_model=VisitaOut)
def atender(codigo: str, datos: Atender):
    """El guardaparques registra que ya está gestionando la alerta."""
    with db.sesion() as s:
        v = _obtener(s, codigo)
        v.alerta_atendida = config.ahora()
        v.nota_guardaparques = datos.nota.strip()
        s.add(v)
        s.commit()
        s.refresh(v)
        return _salida(db.normalizar(v))


@app.get("/api/energia")
def energia():
    return energy.leer()


# ---------- Páginas y descargas ----------

FRONT = config.BASE / "frontend"
app.mount("/comun", StaticFiles(directory=FRONT / "comun"), name="comun")
app.mount("/checkin", StaticFiles(directory=FRONT / "checkin", html=True), name="checkin")
app.mount("/guardaparques", StaticFiles(directory=FRONT / "guardaparques", html=True), name="guardaparques")
app.mount("/descargas", StaticFiles(directory=config.BASE / "descargas", html=True), name="descargas")


@app.get("/", include_in_schema=False)
def inicio():
    return RedirectResponse("/checkin/")

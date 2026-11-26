"""Base de datos SQLite: visitas, check-in y check-out."""
from __future__ import annotations

import secrets
from datetime import datetime, timedelta, timezone

from sqlmodel import Field, Session, SQLModel, create_engine, select

from . import config

# Sin 0/O ni 1/I/L para que el código se pueda dictar y leer sin confusiones.
ALFABETO = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"

engine = create_engine(config.DB_URL, connect_args={"check_same_thread": False})


class Visita(SQLModel, table=True):
    id: int | None = Field(default=None, primary_key=True)
    codigo: str = Field(index=True, unique=True)
    responsable: str
    personas: int
    sendero: str
    contacto: str = ""
    entrada: datetime
    regreso_estimado: datetime
    salida: datetime | None = None
    alerta_desde: datetime | None = None    # cuándo la detectó el planificador
    alerta_atendida: datetime | None = None
    nota_guardaparques: str = ""


def _utc(dt: datetime | None) -> datetime | None:
    """SQLite pierde la zona horaria: todo lo guardado se interpreta como UTC."""
    if dt is None or dt.tzinfo is not None:
        return dt
    return dt.replace(tzinfo=timezone.utc)


def normalizar(v: Visita) -> Visita:
    for campo in ("entrada", "regreso_estimado", "salida", "alerta_desde", "alerta_atendida"):
        setattr(v, campo, _utc(getattr(v, campo)))
    return v


def estado(v: Visita, momento: datetime | None = None) -> str:
    """en_montana | retrasada | salio"""
    if v.salida is not None:
        return "salio"
    momento = momento or config.ahora()
    limite = _utc(v.regreso_estimado) + timedelta(minutes=config.TOLERANCIA_MIN)
    return "retrasada" if momento > limite else "en_montana"


def crear_tablas() -> None:
    SQLModel.metadata.create_all(engine)


def sesion() -> Session:
    return Session(engine)


def nuevo_codigo(s: Session, largo: int = 6) -> str:
    while True:
        codigo = "".join(secrets.choice(ALFABETO) for _ in range(largo))
        if not s.exec(select(Visita).where(Visita.codigo == codigo)).first():
            return codigo


def buscar(s: Session, codigo: str) -> Visita | None:
    v = s.exec(select(Visita).where(Visita.codigo == codigo.strip().upper())).first()
    return normalizar(v) if v else None


def activas(s: Session) -> list[Visita]:
    q = select(Visita).where(Visita.salida == None).order_by(Visita.regreso_estimado)  # noqa: E711
    return [normalizar(v) for v in s.exec(q).all()]

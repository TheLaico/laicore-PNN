import os
import sys
import tempfile
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest

# Antes de importar el backend: base temporal y sin planificador en segundo plano.
_tmp = tempfile.mkdtemp()
os.environ["NEVADOS_DB"] = f"sqlite:///{Path(_tmp) / 'prueba.db'}"
os.environ["NEVADOS_PLANIFICADOR"] = "0"
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from fastapi.testclient import TestClient  # noqa: E402
from sqlmodel import SQLModel  # noqa: E402

from backend import config, db  # noqa: E402
from backend.main import app  # noqa: E402


class Reloj:
    """Reloj controlable: las pruebas avanzan el tiempo a mano."""

    def __init__(self):
        self.t = datetime(2026, 11, 26, 13, 0, tzinfo=timezone.utc)  # 08:00 en Colombia

    def __call__(self):
        return self.t

    def avanzar(self, **kw):
        self.t += timedelta(**kw)


@pytest.fixture
def reloj(monkeypatch):
    r = Reloj()
    monkeypatch.setattr(config, "ahora", r)
    return r


@pytest.fixture
def cliente(reloj):
    SQLModel.metadata.drop_all(db.engine)
    with TestClient(app) as c:
        yield c

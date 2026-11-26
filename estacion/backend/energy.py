"""Lectura de energía con el sensor INA219.

En la Raspberry Pi se usa el sensor real (`pip install adafruit-circuitpython-ina219`).
En el PC, o si el sensor no responde, devuelve valores simulados marcados como tales.
"""
from __future__ import annotations

import math
import time

try:  # pragma: no cover - solo en la Pi
    import board
    from adafruit_ina219 import INA219

    _sensor = INA219(board.I2C())
except Exception:  # sin librería, sin I2C o sin sensor conectado
    _sensor = None


def leer() -> dict:
    if _sensor is not None:  # pragma: no cover
        try:
            v = _sensor.bus_voltage
            ma = _sensor.current
            return {
                "simulado": False,
                "voltaje_v": round(v, 2),
                "corriente_ma": round(ma, 1),
                "potencia_w": round(_sensor.power, 2),
            }
        except Exception:
            pass
    # Simulación: batería de 12,8 V (LiFePO4) con ~4 W de consumo que oscila un poco.
    t = time.time()
    potencia = 4 + 0.6 * math.sin(t / 7)
    voltaje = 12.8 + 0.1 * math.sin(t / 300)
    return {
        "simulado": True,
        "voltaje_v": round(voltaje, 2),
        "corriente_ma": round(potencia / voltaje * 1000, 1),
        "potencia_w": round(potencia, 2),
    }

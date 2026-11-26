"""
Espejo del emulador: muestra la pantalla REAL de la app KumandAI en el navegador para diseñarla.

- Modo «Usar»: tocar, deslizar, atrás e inicio, como en el teléfono.
- Modo «Inspeccionar»: elegir un componente (o un área), escribir qué mejorar y guardarlo como
  pedido en ./pedidos/ (un .md con el componente, dónde está en el código y un recorte .png).
  Claude lee esa carpeta: basta decirle «revisa los pedidos del espejo».

Solo usa la biblioteca estándar de Python y adb. Uso:
    python espejo-emulador/servidor.py [puerto]        (por defecto 8765)
Elige el primer emulador conectado (emulator-XXXX), nunca un celular o tablet real.
Para otro dispositivo: variable de entorno ESPEJO_SERIAL.
"""
from __future__ import annotations

import base64
import datetime as dt
import json
import os
import re
import subprocess
import sys
import threading
import xml.etree.ElementTree as ET
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

AQUI = Path(__file__).resolve().parent
RAIZ = AQUI.parent
PEDIDOS = AQUI / "pedidos"
CODIGO = RAIZ / "app-android" / "app" / "src" / "main" / "java"
ADB = os.environ.get("ADB") or str(
    Path(os.environ.get("LOCALAPPDATA", "")) / "Android" / "Sdk" / "platform-tools" / "adb.exe"
)
PAQUETE = "com.guardianaltura.app"
_cerrojo = threading.Lock()  # adb no se lleva bien con muchas órdenes a la vez


def serial() -> str:
    if os.environ.get("ESPEJO_SERIAL"):
        return os.environ["ESPEJO_SERIAL"]
    salida = subprocess.run([ADB, "devices"], capture_output=True, text=True, timeout=10).stdout
    for linea in salida.splitlines()[1:]:
        partes = linea.split()
        if len(partes) == 2 and partes[0].startswith("emulator-") and partes[1] == "device":
            return partes[0]
    raise RuntimeError("No hay emulador encendido. Ábrelo con: emulator -avd KumandAI_Pixel7")


def adb(*args: str, binario: bool = False, timeout: int = 20):
    with _cerrojo:
        r = subprocess.run([ADB, "-s", serial(), *args], capture_output=True, timeout=timeout)
    if r.returncode != 0:
        raise RuntimeError((r.stderr or r.stdout).decode("utf-8", "replace").strip() or "adb falló")
    return r.stdout if binario else r.stdout.decode("utf-8", "replace")


def captura() -> bytes:
    return adb("exec-out", "screencap", "-p", binario=True)


_BOUNDS = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")


def componentes() -> list[dict]:
    """Árbol de accesibilidad de la pantalla (uiautomator), aplanado: lo que Compose expone."""
    adb("shell", "uiautomator", "dump", "/sdcard/espejo.xml", timeout=30)
    xml = adb("shell", "cat", "/sdcard/espejo.xml")
    xml = xml[xml.find("<?xml"):] if "<?xml" in xml else xml
    nodos = []
    for n in ET.fromstring(xml).iter("node"):
        m = _BOUNDS.match(n.get("bounds", ""))
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        if x2 <= x1 or y2 <= y1:
            continue
        nodos.append({
            "texto": n.get("text", ""),
            "descripcion": n.get("content-desc", ""),
            "clase": n.get("class", "").rsplit(".", 1)[-1],
            "id": n.get("resource-id", ""),
            "paquete": n.get("package", ""),
            "tocable": n.get("clickable") == "true",
            "desplazable": n.get("scrollable") == "true",
            "x1": x1, "y1": y1, "x2": x2, "y2": y2,
        })
    return nodos


_SIN_EMOJI = re.compile(r"[^\w\s¿?¡!.,:;·()'\"/%-]", re.UNICODE)


def buscar_en_codigo(texto: str) -> list[str]:
    """Dónde aparece un texto de la pantalla en el código Kotlin («MainActivity.kt:236»)."""
    limpio = _SIN_EMOJI.sub("", texto).strip()
    if len(limpio) < 3:
        return []
    # Textos con datos variables («Regreso a las 14:00…»): se busca el trozo fijo más largo.
    trozos = sorted(re.split(r"\d[\d.,:]*", limpio), key=len, reverse=True)
    aguja = trozos[0].strip() if trozos else limpio
    if len(aguja) < 3:
        return []
    # Solo dentro de un texto entre comillas: «Battery» no debe coincidir con BatteryManager.
    en_comillas = re.compile(r'"[^"\n]*' + re.escape(aguja))
    hallados = []
    for f in sorted(CODIGO.rglob("*.kt")):
        for i, linea in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
            if en_comillas.search(linea):
                hallados.append(f"{f.relative_to(RAIZ).as_posix()}:{i}")
    return hallados[:6]


def guardar_pedido(d: dict) -> str:
    PEDIDOS.mkdir(exist_ok=True)
    ahora = dt.datetime.now()
    nombre = ahora.strftime("%Y%m%d-%H%M%S")
    c = d.get("componente") or {}
    lineas = [
        f"# Pedido {ahora:%d-%m %H:%M}",
        "",
        "estado: pendiente",
        "",
        "## Qué mejorar",
        "",
        (d.get("nota") or "").strip() or "(sin nota)",
        "",
        "## Componente",
        "",
    ]
    if c.get("area"):
        lineas.append(f"- Área elegida a mano: ({c['x1']},{c['y1']}) – ({c['x2']},{c['y2']}) px")
    else:
        if c.get("texto"):
            lineas.append(f"- Texto: «{c['texto']}»")
        if c.get("descripcion"):
            lineas.append(f"- Descripción: «{c['descripcion']}»")
        if c.get("contiene"):
            lineas.append("- Contiene: " + " · ".join(f"«{t}»" for t in c["contiene"][:6]))
        lineas.append(f"- Tipo: {c.get('clase') or '—'}{' · tocable' if c.get('tocable') else ''}")
        lineas.append(f"- Posición: ({c.get('x1')},{c.get('y1')}) – ({c.get('x2')},{c.get('y2')}) px en pantalla de "
                      f"{d.get('ancho', '?')}×{d.get('alto', '?')}")
    for ref in c.get("codigo") or []:
        lineas.append(f"- En el código: `{ref}`")
    if d.get("contexto"):
        lineas += ["", "Textos cercanos: " + " · ".join(f"«{t}»" for t in d["contexto"][:8])]
    if d.get("recorte", "").startswith("data:image/png;base64,"):
        (PEDIDOS / f"{nombre}.png").write_bytes(base64.b64decode(d["recorte"].split(",", 1)[1]))
        lineas += ["", f"![recorte]({nombre}.png)"]
    if d.get("pantalla", "").startswith("data:image/png;base64,"):
        (PEDIDOS / f"{nombre}-pantalla.png").write_bytes(base64.b64decode(d["pantalla"].split(",", 1)[1]))
        lineas += [f"Pantalla completa: `{nombre}-pantalla.png`"]
    (PEDIDOS / f"{nombre}.md").write_text("\n".join(lineas) + "\n", encoding="utf-8")
    return nombre


def listar_pedidos() -> list[dict]:
    if not PEDIDOS.exists():
        return []
    salida = []
    for f in sorted(PEDIDOS.glob("*.md"), reverse=True):
        texto = f.read_text(encoding="utf-8")
        m = re.search(r"## Qué mejorar\s+(.*?)\s+## Componente", texto, re.S)
        e = re.search(r"^estado:\s*(.+)$", texto, re.M)
        salida.append({
            "id": f.stem,
            "nota": (m.group(1).strip() if m else "")[:240],
            "estado": e.group(1).strip() if e else "pendiente",
            "recorte": f"{f.stem}.png" if (PEDIDOS / f"{f.stem}.png").exists() else None,
        })
    return salida


def texto_para_adb(t: str) -> str:
    # `adb shell input text` no acepta tildes ni ñ: se quitan; los espacios van como %s.
    import unicodedata
    t = "".join(ch for ch in unicodedata.normalize("NFD", t) if unicodedata.category(ch) != "Mn")
    t = t.replace("ñ", "n").replace("Ñ", "N")
    return re.sub(r"([\\\"'`$&|;<>()\[\]{}*?!#~])", r"\\\1", t).replace(" ", "%s")


class Manejador(SimpleHTTPRequestHandler):
    def __init__(self, *a, **k):
        super().__init__(*a, directory=str(AQUI), **k)

    def log_message(self, formato, *args):  # solo errores en la consola
        if args and str(args[1])[0] in "45":
            super().log_message(formato, *args)

    def _json(self, datos, codigo=200):
        cuerpo = json.dumps(datos, ensure_ascii=False).encode("utf-8")
        self.send_response(codigo)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Length", str(len(cuerpo)))
        self.end_headers()
        self.wfile.write(cuerpo)

    def _cuerpo(self) -> dict:
        n = int(self.headers.get("Content-Length") or 0)
        return json.loads(self.rfile.read(n) or b"{}")

    def do_GET(self):
        url = urlparse(self.path)
        try:
            if url.path == "/api/pantalla.png":
                png = captura()
                self.send_response(200)
                self.send_header("Content-Type", "image/png")
                self.send_header("Cache-Control", "no-store")
                self.send_header("Content-Length", str(len(png)))
                self.end_headers()
                self.wfile.write(png)
            elif url.path == "/api/componentes":
                self._json(componentes())
            elif url.path == "/api/codigo":
                self._json(buscar_en_codigo(parse_qs(url.query).get("texto", [""])[0]))
            elif url.path == "/api/pedidos":
                self._json(listar_pedidos())
            elif url.path == "/api/estado":
                self._json({"serial": serial()})
            else:
                super().do_GET()
        except Exception as e:  # noqa: BLE001 — se muestra en la página
            self._json({"error": str(e)}, 503)

    def do_POST(self):
        url = urlparse(self.path)
        try:
            d = self._cuerpo()
            if url.path == "/api/tocar":
                adb("shell", "input", "tap", str(int(d["x"])), str(int(d["y"])))
            elif url.path == "/api/deslizar":
                adb("shell", "input", "swipe", *(str(int(d[k])) for k in ("x1", "y1", "x2", "y2")),
                    str(int(d.get("ms", 300))))
            elif url.path == "/api/tecla":
                adb("shell", "input", "keyevent", {"atras": "4", "inicio": "3", "enter": "66", "borrar": "67"}[d["tecla"]])
            elif url.path == "/api/texto":
                adb("shell", "input", "text", texto_para_adb(d["texto"]))
            elif url.path == "/api/abrir-app":
                adb("shell", "am", "start", "-n", f"{PAQUETE}/.MainActivity")
            elif url.path == "/api/reiniciar-app":
                adb("shell", "am", "force-stop", PAQUETE)
                adb("shell", "am", "start", "-n", f"{PAQUETE}/.MainActivity")
            elif url.path == "/api/pedido":
                return self._json({"id": guardar_pedido(d)})
            else:
                return self._json({"error": "ruta desconocida"}, 404)
            self._json({"ok": True})
        except Exception as e:  # noqa: BLE001
            self._json({"error": str(e)}, 503)


if __name__ == "__main__":
    puerto = int(sys.argv[1]) if len(sys.argv) > 1 else 8765
    print(f"Espejo del emulador en http://localhost:{puerto}  (adb: {ADB})", flush=True)
    ThreadingHTTPServer(("127.0.0.1", puerto), Manejador).serve_forever()

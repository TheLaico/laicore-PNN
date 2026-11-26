"""
Prepara los datos del relieve 3D del PNN Los Nevados para la web (se corre una sola vez).

Fuente: teselas "Terrarium" de AWS Open Data (Terrain Tiles, Mapzen/Tilezen; incluye SRTM y
otros modelos de elevación públicos). https://registry.opendata.aws/terrain-tiles/
Las teselas son PNG donde la altura va codificada en color: h = R*256 + G + B/256 - 32768.

Salida en src/assets/terreno/:
  alturas-512.webp / -256.webp      mapa de alturas en 16 bits repartidos en R (alto) y G (bajo);
                                    B = 255 donde hay agua (Laguna del Otún)
  vista-previa.webp                  relieve sombreado, visto desde arriba (imagen mientras carga el 3D)
  terreno.json                       rango de alturas, tamaño en km y posición de los picos

Uso (desde web-descargas):
  .venv-terreno\\Scripts\\python.exe terreno.py
"""
import io
import json
import math
import urllib.request
from pathlib import Path

import numpy as np
from PIL import Image

AQUI = Path(__file__).parent
CACHE = AQUI / "originales" / "terreno-teselas"     # teselas descargadas (no se publican)
SALIDA = AQUI / "src" / "assets" / "terreno"

# Recorte: del Nevado del Tolima (sur) al Nevado del Ruiz (norte). ~42 x 42 km.
SUR, NORTE = 4.60, 4.98
OESTE, ESTE = -75.53, -75.15
ZOOM = 12                     # ~36 m por píxel en esta latitud
URL = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"

# Coordenadas aproximadas; la altura se toma del modelo (punto más alto a ~1 km a la redonda).
PICOS = [
    {"nombre": "Nevado del Ruiz", "lat": 4.892, "lon": -75.324, "cima": True},
    {"nombre": "Nevado de Santa Isabel", "lat": 4.817, "lon": -75.367, "cima": True},
    {"nombre": "Nevado del Tolima", "lat": 4.659, "lon": -75.331, "cima": True},
    {"nombre": "Laguna del Otún", "lat": 4.783, "lon": -75.412, "cima": False},
]

# Cuerpos de agua: se ubican por relleno desde un punto del fondo (todo lo conectado que quede
# a menos de `margen` metros sobre el punto más bajo cercano). El modelo de elevación muestra la
# Laguna del Otún como un fondo plano de ~2 km x 500 m a unos 3.910 m.
LAGOS = [
    {"nombre": "Laguna del Otún", "lat": 4.783, "lon": -75.412, "margen": 8},
]
AGUA = (38, 120, 168)          # azul de laguna de alta montaña (también en el 3D)


def tesela_xy(lat, lon, z):
    n = 2 ** z
    x = (lon + 180) / 360 * n
    y = (1 - math.asinh(math.tan(math.radians(lat))) / math.pi) / 2 * n
    return x, y


def bajar_tesela(z, x, y):
    ruta = CACHE / f"{z}-{x}-{y}.png"
    if not ruta.exists():
        CACHE.mkdir(parents=True, exist_ok=True)
        with urllib.request.urlopen(URL.format(z=z, x=x, y=y), timeout=60) as r:
            ruta.write_bytes(r.read())
    rgb = np.asarray(Image.open(ruta).convert("RGB"), dtype=np.float64)
    return rgb[..., 0] * 256 + rgb[..., 1] + rgb[..., 2] / 256 - 32768


def mosaico():
    x0, y0 = tesela_xy(NORTE, OESTE, ZOOM)
    x1, y1 = tesela_xy(SUR, ESTE, ZOOM)
    tx = range(int(x0), int(x1) + 1)
    ty = range(int(y0), int(y1) + 1)
    filas = [np.hstack([bajar_tesela(ZOOM, x, y) for x in tx]) for y in ty]
    return np.vstack(filas), int(x0), int(y0)


def muestrear(dem, ox, oy, lats, lons):
    """Altura bilineal en una grilla de lat/lon (en píxeles de la proyección de las teselas)."""
    px = np.empty((len(lats), len(lons)))
    py = np.empty_like(px)
    for i, lat in enumerate(lats):
        for j, lon in enumerate(lons):
            x, y = tesela_xy(lat, lon, ZOOM)
            px[i, j], py[i, j] = (x - ox) * 256, (y - oy) * 256
    x0 = np.clip(np.floor(px).astype(int), 0, dem.shape[1] - 2)
    y0 = np.clip(np.floor(py).astype(int), 0, dem.shape[0] - 2)
    fx, fy = px - x0, py - y0
    a, b = dem[y0, x0], dem[y0, x0 + 1]
    c, d = dem[y0 + 1, x0], dem[y0 + 1, x0 + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def mascara_lagos(h):
    """Marca el agua y deja su superficie plana. Devuelve (máscara, lista de lagos)."""
    n = h.shape[0]
    agua = np.zeros(h.shape, bool)
    info = []
    for lago in LAGOS:
        i = int(round((NORTE - lago["lat"]) / (NORTE - SUR) * (n - 1)))
        j = int(round((lago["lon"] - OESTE) / (ESTE - OESTE) * (n - 1)))
        v = h[i - 3:i + 4, j - 3:j + 4]
        di, dj = np.unravel_index(np.argmin(v), v.shape)
        i, j = i - 3 + di, j - 3 + dj
        nivel = h[i, j] + lago["margen"]
        pila, vistos, radio = [(i, j)], {(i, j)}, 60
        while pila:
            y, x = pila.pop()
            if h[y, x] > nivel or abs(y - i) > radio or abs(x - j) > radio:
                continue
            agua[y, x] = True
            for vy, vx in ((y + 1, x), (y - 1, x), (y, x + 1), (y, x - 1)):
                if 0 <= vy < n and 0 <= vx < n and (vy, vx) not in vistos:
                    vistos.add((vy, vx)); pila.append((vy, vx))
        sup = float(np.mean(h[agua & (np.abs(h - nivel) < 50)]))
        h[agua] = sup
        info.append({"nombre": lago["nombre"], "nivel": round(sup), "pixeles": int(agua.sum())})
    return agua, info


def reescalar(m, lado):
    """Bilineal sobre float (sirve para alturas y para la máscara de agua)."""
    ys = np.linspace(0, m.shape[0] - 1, lado)
    xs = np.linspace(0, m.shape[1] - 1, lado)
    y0 = np.floor(ys).astype(int).clip(0, m.shape[0] - 2)
    x0 = np.floor(xs).astype(int).clip(0, m.shape[1] - 2)
    fy = (ys - y0)[:, None]
    fx = (xs - x0)[None, :]
    a = m[y0][:, x0]; b = m[y0][:, x0 + 1]; c = m[y0 + 1][:, x0]; d = m[y0 + 1][:, x0 + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def guardar_alturas(h, agua, hmin, hmax, lado):
    # Reescalado bilineal sobre float, para no perder precisión antes de pasar a 16 bits
    r = reescalar(h, lado)
    v = np.round((r - hmin) / (hmax - hmin) * 65535).clip(0, 65535).astype(np.uint16)
    # 11 bits útiles (~1,8 m por paso): el detalle sobra para la web y el archivo pesa ~40 % menos
    v = (v >> 5) << 5
    rgb = np.zeros((lado, lado, 3), np.uint8)
    rgb[..., 0] = v >> 8
    rgb[..., 1] = v & 255
    rgb[..., 2] = np.where(reescalar(agua.astype(float), lado) >= 0.5, 255, 0)   # B = agua
    # WebP sin pérdida: los valores llegan exactos al navegador
    Image.fromarray(rgb, "RGB").save(SALIDA / f"alturas-{lado}.webp", lossless=True, quality=100, method=6)


def color_altura(h):
    """Misma rampa que usa el 3D (bosque → páramo dorado → roca → nieve), colores vivos."""
    paradas = [
        (1800, (28, 92, 46)), (2800, (46, 124, 52)), (3400, (104, 146, 58)),
        (3900, (176, 158, 72)), (4350, (150, 104, 70)), (4700, (128, 118, 112)),
        (4900, (236, 240, 244)),
    ]
    alts = np.array([p[0] for p in paradas], float)
    cols = np.array([p[1] for p in paradas], float)
    return np.stack([np.interp(h, alts, cols[:, k]) for k in range(3)], -1)


def vista_previa(h, agua, km, lado=720):
    gy, gx = np.gradient(h, km * 1000 / h.shape[0])
    # Luz desde el noroeste, 45° de altura
    az, alt = math.radians(315), math.radians(45)
    pend = np.arctan(np.hypot(gx, gy) * 1.6)
    asp = np.arctan2(-gx, gy)
    sombra = np.sin(alt) * np.cos(pend) + np.cos(alt) * np.sin(pend) * np.cos(az - asp)
    sombra = sombra.clip(0, 1)[..., None]
    col = color_altura(h) * (0.35 + 0.75 * sombra)
    col[agua] = AGUA
    img = Image.fromarray(col.clip(0, 255).astype(np.uint8), "RGB").resize((lado, lado), Image.LANCZOS)
    img.save(SALIDA / "vista-previa.webp", quality=72, method=6)


def main():
    SALIDA.mkdir(parents=True, exist_ok=True)
    dem, ox, oy = mosaico()
    n = 768
    lats = np.linspace(NORTE, SUR, n)          # fila 0 = norte
    lons = np.linspace(OESTE, ESTE, n)
    h = muestrear(dem, ox, oy, lats, lons)
    h = np.where(h < -100, np.nan, h)
    h = np.nan_to_num(h, nan=np.nanmin(h))
    agua, lagos = mascara_lagos(h)
    hmin, hmax = float(h.min()), float(h.max())

    ancho_km = (ESTE - OESTE) * 111.32 * math.cos(math.radians((SUR + NORTE) / 2))
    alto_km = (NORTE - SUR) * 110.57

    for lado in (512, 256):
        guardar_alturas(h, agua, hmin, hmax, lado)
    vista_previa(h, agua, alto_km)

    picos = []
    radio = int(n * 1.0 / alto_km)            # ~1 km en píxeles
    for p in PICOS:
        i = int(round((NORTE - p["lat"]) / (NORTE - SUR) * (n - 1)))
        j = int(round((p["lon"] - OESTE) / (ESTE - OESTE) * (n - 1)))
        if p["cima"]:
            ventana = h[max(i - radio, 0): i + radio + 1, max(j - radio, 0): j + radio + 1]
            di, dj = np.unravel_index(np.argmax(ventana), ventana.shape)
            i, j = max(i - radio, 0) + di, max(j - radio, 0) + dj
        picos.append({
            "nombre": p["nombre"],
            "u": round(j / (n - 1), 4),        # 0 = oeste, 1 = este
            "v": round(i / (n - 1), 4),        # 0 = norte, 1 = sur
            "altura": int(round(h[i, j])),
        })

    datos = {
        "fuente": "Terrain Tiles (AWS Open Data, Mapzen/Tilezen; SRTM y otros)",
        "recorte": {"sur": SUR, "norte": NORTE, "oeste": OESTE, "este": ESTE},
        "ancho_km": round(ancho_km, 2), "alto_km": round(alto_km, 2),
        "altura_min": round(hmin), "altura_max": round(hmax),
        "picos": picos,
        "lagos": lagos,
        "color_agua": AGUA,
    }
    (SALIDA / "terreno.json").write_text(json.dumps(datos, ensure_ascii=False, indent=2), encoding="utf-8")
    for f in sorted(SALIDA.iterdir()):
        print(f"{f.name:22} {f.stat().st_size / 1024:7.1f} KB")
    print(json.dumps(datos, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()

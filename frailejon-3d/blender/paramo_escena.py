"""
paramo_escena.py — Escenario 3D minimalista del páramo para la mascota (exports/paramo.glb)
==========================================================================================
Construye, 100 % por código, el paisaje donde vive el Frailejón IA en la pantalla de inicio de la app:

    Cielo     esfera enorme con degradado (azul arriba → durazno en el horizonte)      sin luz (unlit)
    Volcán    nevado lejano y difuso, con la nieve encendida por el sol bajo          sin luz (unlit)
    Nubes     mar de nubes bajo el horizonte: piso de bruma + nubes achatadas         sin luz (unlit)
    Colina    una sola colina lisa; aquí se para la mascota y recibe su sombra        con luz (PBR)

Lo lejano no tiene luz: sus colores ya traen la bruma «pintada», como en el fondo 2D que reemplaza.
La colina sí la tiene para que la sombra y la luz del frailejón la toquen: eso lo integra al paisaje.

Ejes: en Blender Z es arriba y la cámara mira hacia +Y. En glTF queda Y arriba y la cámara (en +Z) mira hacia −Z.
La mascota se para en el origen (cima de la colina), a escala real (1,18 m).

Uso:
    blender -b --factory-startup -P paramo_escena.py            → exports/paramo.glb
    blender -b --factory-startup -P paramo_escena.py -- preview → además previews/paramo_*.png
"""
import math
import os
import random
import sys

import bpy
import bmesh

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
OUT_GLB = os.path.join(ROOT, "exports", "paramo.glb")
MASCOTA = os.path.join(ROOT, "exports", "frailejon.glb")
PREVIEWS = os.path.join(ROOT, "previews")

# Posición del volcán (Blender): un poco a la derecha y muy lejos. La app orienta la cámara con estos datos.
# Montañas del fondo. Rumbo en grados (0 = de frente, + = a la derecha) y distancia en metros de escena.
# Los 5 nevados del parque, repartidos en un arco alrededor de la mascota (más o menos en su orden norte → sur).
# En la app la cámara gira con el dedo alrededor del frailejón (ORBITA_MIN..ORBITA_MAX) para ir viéndolos; de
# entrada se ven el Ruiz a la izquierda y Santa Isabel a la derecha. Los 3 que aún tienen glaciar van nítidos y con
# nieve; el Cisne y el Quindío (paramillos que perdieron su glaciar en el siglo XX) van «apagados»: más cerca,
# bajos, casi sin nieve y hundidos en la bruma, solo como referencia. Sus cumbres (x, y, z glTF) se copian a
# EscenaParamo.kt (NEVADOS). forma = (s, p) del perfil exp(−(u/s)^p): p alto → cima plana, p ≈ 1 → punta.
BASE_MONTANA = -6.0
MONTANAS = [
    # nombre,                rumbo, dist, radio, alto, forma,       nieve, apagado
    ("Paramillo del Cisne",   -20.0, 210,  50, 24, (0.42, 1.5), 0.86, True),
    ("Nevado del Ruiz",         3.1, 260,  85, 58, (0.40, 1.3), 0.56, False),   # ancho y alto: el volcán activo
    ("Nevado Santa Isabel",    21.0, 300, 100, 36, (0.55, 2.4), 0.60, False),   # bajo, cima plana de glaciar
    ("Paramillo del Quindio",  48.0, 220,  50, 24, (0.45, 1.6), 0.86, True),
    ("Nevado del Tolima",      75.0, 330,  62, 56, (0.33, 1.0), 0.50, False),   # cono puntudo
    ("Paramillo 1",           -45.0, 300,  90, 26, (0.48, 1.6), None, False),
    ("Paramillo 2",            -6.0, 230,  55, 16, (0.45, 1.6), None, False),
    ("Paramillo 3",            12.0, 360,  55, 18, (0.45, 1.6), None, False),
    ("Paramillo 4",            34.0, 280,  60, 18, (0.45, 1.7), None, False),
    ("Paramillo 5",            61.0, 320,  80, 24, (0.42, 1.5), None, False),
    ("Paramillo 6",            92.0, 300,  90, 26, (0.48, 1.6), None, False),
]
# Cuánto gira la cámara de la app alrededor de la mascota (grados, + = hacia la derecha); igual en EscenaParamo.kt.
ORBITA_MIN, ORBITA_MAX = -40.0, 72.0
# El nevado principal (Ruiz): la app orienta la cámara con su posición.
VOLCAN_X = 260 * math.sin(math.radians(3.1))
VOLCAN_Y = 260 * math.cos(math.radians(3.1))
VOLCAN_RADIO = 85.0
RADIO_CIELO = 600.0

# Luces: las MISMAS que pone EscenaParamo.kt (allí en ejes glTF: x, z, −y). Dirección = hacia dónde viaja la luz.
# Con exposición 1 en Filament, la intensidad (lux) equivale a la «Strength» del sol de Blender.
LUCES = [
    # nombre, dirección (Blender), color, intensidad, sombra
    ("Clave", (-0.62, 0.30, -0.72), (1.00, 0.94, 0.85), 2.8, True),    # sol cálido de frente-derecha, algo más alto: cara y sombra a la izquierda
    ("Contra", (0.20, -0.75, -0.40), (1.00, 0.80, 0.52), 2.6, False),  # sol bajo detrás: borde dorado marcado (separa del fondo)
    ("Relleno", (0.55, 0.60, -0.35), (0.80, 0.88, 1.00), 0.9, False),  # cielo azul desde la izquierda
]


# ---------------------------------------------------------------- colores
def lin(hex_color):
    """#RRGGBB (sRGB) → RGBA lineal, que es como glTF guarda COLOR_0."""
    h = hex_color.lstrip("#")
    out = []
    for i in (0, 2, 4):
        c = int(h[i:i + 2], 16) / 255.0
        out.append(c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4)
    return (*out, 1.0)


def mezcla(paradas, t):
    """Interpola una lista de (t, color_lineal) ordenada por t."""
    if t <= paradas[0][0]:
        return paradas[0][1]
    for (t0, c0), (t1, c1) in zip(paradas, paradas[1:]):
        if t <= t1:
            k = (t - t0) / (t1 - t0)
            k = k * k * (3 - 2 * k)  # suave
            return tuple(a + (b - a) * k for a, b in zip(c0, c1))
    return paradas[-1][1]


# Cielo por elevación (grados sobre el horizonte), igual que el fondo pintado.
CIELO = [
    (-90, lin("#F2CDB2")),
    (-2, lin("#F6D3B6")),
    (0.5, lin("#FBDDBA")),
    (3, lin("#FBE3C4")),
    (8, lin("#F1E4D2")),
    (13, lin("#C3D4E4")),
    (20, lin("#86B2E0")),
    (30, lin("#5596DA")),
    (90, lin("#3B82D2")),
]
# Nubes por altura relativa dentro de cada nube.
NUBE = [(0.0, lin("#EEC7B2")), (0.55, lin("#F6D8C4")), (1.0, lin("#FCE8D7"))]
# Colina (albedo, la luz de la app la modula): cima dorada → verde salvia → verde azulado profundo.
COLINA = [(0.0, lin("#D2BE62")), (0.12, lin("#9AA24E")), (0.45, lin("#5C7A40")), (1.1, lin("#2A5444")), (2.5, lin("#123A36")), (12.0, lin("#0A2B2A"))]


# ---------------------------------------------------------------- utilidades
def limpiar():
    bpy.ops.wm.read_factory_settings(use_empty=True)


def colorear(obj, fn):
    """Escribe COLOR_0 por vértice (FLOAT_COLOR, lineal) con fn(coordenada_mundo) → RGBA."""
    me = obj.data
    attr = me.color_attributes.new("Col", "FLOAT_COLOR", "POINT")
    mw = obj.matrix_world
    for v in me.vertices:
        attr.data[v.index].color = fn(mw @ v.co)
    me.color_attributes.active_color = attr
    me.color_attributes.render_color_index = 0


def material_sin_luz(nombre):
    """Color por vértice conectado directo a la salida: el exportador lo marca KHR_materials_unlit."""
    m = bpy.data.materials.new(nombre)
    if bpy.app.version < (5, 0, 0):
        m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    out = nt.nodes.new("ShaderNodeOutputMaterial")
    ca = nt.nodes.new("ShaderNodeVertexColor")
    ca.layer_name = "Col"
    nt.links.new(ca.outputs["Color"], out.inputs["Surface"])
    return m


def material_colina():
    m = bpy.data.materials.new("M_Colina")
    if bpy.app.version < (5, 0, 0):
        m.use_nodes = True
    nt = m.node_tree
    bsdf = nt.nodes.get("Principled BSDF")
    ca = nt.nodes.new("ShaderNodeVertexColor")
    ca.layer_name = "Col"
    nt.links.new(ca.outputs["Color"], bsdf.inputs["Base Color"])
    bsdf.inputs["Roughness"].default_value = 0.95
    for nombre in ("Specular IOR Level", "Specular"):
        if nombre in bsdf.inputs:
            bsdf.inputs[nombre].default_value = 0.15
            break
    return m


def objeto(nombre, bm, material):
    me = bpy.data.meshes.new(nombre)
    bm.to_mesh(me)
    bm.free()
    for p in me.polygons:
        p.use_smooth = True
    ob = bpy.data.objects.new(nombre, me)
    bpy.context.scene.collection.objects.link(ob)
    me.materials.append(material)
    return ob


# ---------------------------------------------------------------- piezas
def altura_colina(x, y):
    """Cúpula lisa con la cima en el origen: cae suave hacia la cámara y más rápido detrás."""
    ry = 7.5 if y < 0 else 4.5
    d2 = (x / 9.0) ** 2 + (y / ry) ** 2
    return -d2 * 4.0 / (1 + 0.04 * d2)


def crear_colina():
    bm = bmesh.new()
    n = 140
    xs = [(-1 + 2 * (i / n)) for i in range(n + 1)]
    # Más resolución cerca de la cima (donde pisa la mascota y cae la sombra).
    def eje(t, ext):
        return math.copysign(abs(t) ** 1.8, t) * ext
    verts = [[bm.verts.new((eje(xs[i], 60.0), eje(xs[j], 45.0), 0)) for j in range(n + 1)] for i in range(n + 1)]
    for row in verts:
        for v in row:
            v.co.z = altura_colina(v.co.x, v.co.y)
    for i in range(n):
        for j in range(n):
            bm.faces.new((verts[i][j], verts[i + 1][j], verts[i + 1][j + 1], verts[i][j + 1]))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    ob = objeto("Colina", bm, material_colina())
    colorear(ob, lambda p: sombra_contacto(variar_pasto(mezcla(COLINA, -p.z), p), p))
    return ob


# ---------------------------------------------------------------- césped
PAJA = lin("#CDB866")           # pajonal seco, dorado
MUSGO = lin("#3F5E32")
PASTO_BASE = lin("#7E8E45")     # parecido al pasto de la cima, para que la mata nazca de él
PASTO_PUNTAS = [lin("#B9B25E"), lin("#D6C27A"), lin("#9DAA55"), lin("#C8B56C")]


def ruido(x, y):
    """Ruido suave y determinista (suma de senos), entre −1 y 1 aprox."""
    return (math.sin(x * 1.7 + math.sin(y * 0.9) * 1.3) + math.sin(y * 2.3 + x * 0.6)
            + 0.5 * math.sin(x * 4.1 - y * 3.7 + 1.2)) / 2.5


def grano(x, y):
    v = math.sin(x * 127.1 + y * 311.7) * 43758.5453
    return v - math.floor(v)


def variar_pasto(color, p):
    """Manchas de pajonal dorado y de musgo oscuro, más un grano fino: el pasto deja de verse liso."""
    n = ruido(p.x * 1.6, p.y * 1.6)
    c = color
    if n > 0.25:
        k = min(1.0, (n - 0.25) * 0.9)
        c = tuple(a + (b - a) * k * 0.7 for a, b in zip(c, PAJA))
    elif n < -0.35:
        k = min(1.0, (-n - 0.35) * 1.2)
        c = tuple(a + (b - a) * k * 0.6 for a, b in zip(c, MUSGO))
    g = 0.88 + 0.24 * grano(p.x, p.y)
    return (c[0] * g, c[1] * g, c[2] * g, 1.0)


def camaras_app():
    """Dónde queda la cámara de la app (Blender x, y, z) en cada encuadre (ver Encuadre en EscenaParamo.kt):
    vertical, vertical con la charla abierta y horizontal. La última columna dice si se cuida que las matas
    no tapen los pies desde esa cámara (con la charla abierta los pies quedan tras el panel)."""
    tan_v = 12 / 28
    salida = []
    for frac_alto, pies_x, pies_y, volcan_x, aspecto, cuidar in ((0.45, 0.50, 0.57, 0.12, 0.45, True),
                                                                  (0.29, 0.50, 0.46, 0.12, 0.45, False),
                                                                  (0.68, 0.23, 0.90, 0.36, 2.22, True)):
        visible = 1.18 / frac_alto
        d = visible / (2 * tan_v)
        tan_h = tan_v * aspecto
        giro = math.atan2(VOLCAN_X, VOLCAN_Y) - math.atan((volcan_x - 0.5) * 2 * tan_h)
        a_mascota = giro + math.atan((pies_x - 0.5) * 2 * tan_h)
        salida.append((-d * math.tan(a_mascota), -d, (pies_y - 0.5) * visible, cuidar))
    return salida


ORBITAS = [math.radians(ORBITA_MIN + i * 5.0) for i in range(int((ORBITA_MAX - ORBITA_MIN) / 5) + 1)]


def altura_maxima(x0, y0, camaras):
    """Lo más alta que puede ser una mata en (x, y) sin tapar los pies desde ninguna cámara (0 = ninguna).
    La cámara gira alrededor de la mascota: se prueba cada giro de la órbita llevando el punto al marco sin girar."""
    tope = float("inf")
    for o in ORBITAS:
        x = x0 * math.cos(o) - y0 * math.sin(o)
        y = x0 * math.sin(o) + y0 * math.cos(o)
        tope = min(tope, _altura_maxima(x, y, camaras))
        if tope <= 0:
            return 0.0
    return tope


def _altura_maxima(x, y, camaras):
    tope = float("inf")
    for cx, cy, cz, cuidar in camaras:
        if math.hypot(x - cx, y - cy) < 1.4:               # pegada a la cámara: enorme en primer plano
            return 0.0
        if y < cy:                                         # detrás de esta cámara: no se ve (sí desde otro giro)
            continue
        if not cuidar or y >= 0.05:
            continue
        t = y / cy                                         # 0 en los pies, 1 en la cámara
        if abs(x - cx * t) < 0.35 + 0.1 * abs(y):          # en la franja de pantalla de los pies
            tope = min(tope, cz * t - altura_colina(x, y) - 0.012)
    return tope


def material_pasto():
    m = material_colina()
    m.name = "M_Pasto"
    # Una cara por lado (ver crear_pasto) en vez de doubleSided: Filament voltea la normal en la cara de
    # atrás y esas hojas salían casi negras.
    m.use_backface_culling = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    bsdf.inputs["Roughness"].default_value = 0.8
    return m


class _Punto:
    def __init__(self, x, y):
        self.x, self.y = x, y


def crear_pasto():
    """Matas de pajonal alrededor del frailejón: bajitas a sus lados, más altas detrás (se recortan contra
    el cielo en la cresta) y ninguna en el pasillo entre la cámara y los pies."""
    from mathutils import Vector
    rnd = random.Random(11)
    camaras = camaras_app()
    bm = bmesh.new()
    datos = []          # por vértice: (normal, t desde la base, color de la punta, sombra de contacto)
    matas = 0
    intentos = 0
    while matas < 700 and intentos < 20000:
        intentos += 1
        r = 0.42 + 7.5 * rnd.random() ** 1.7
        a = rnd.uniform(0, 2 * math.pi)
        x, y = r * math.cos(a), r * math.sin(a) * 0.9
        tope = altura_maxima(x, y, camaras)
        if tope < 0.03:
            continue
        if (x / 0.55) ** 2 + (y / 0.45) ** 2 < 1:   # bajo los pies
            continue
        matas += 1
        alto = rnd.uniform(0.05, 0.09) if r < 1.0 else rnd.uniform(0.09, 0.20)
        if y > 0.4:
            alto *= rnd.uniform(1.2, 1.6)           # detrás de la cresta: siluetas
        alto = min(alto, tope)
        punta = rnd.choice(PASTO_PUNTAS)
        z0 = altura_colina(x, y) - 0.01
        sombra = sombra_contacto((1.0, 1.0, 1.0, 1.0), _Punto(x, y))[0]
        for _ in range(rnd.randint(6, 10)):
            bx = x + rnd.uniform(-0.035, 0.035)
            by = y + rnd.uniform(-0.035, 0.035)
            h = alto * rnd.uniform(0.6, 1.0)
            fi = rnd.uniform(0, 2 * math.pi)
            caida = h * rnd.uniform(0.2, 0.6)
            dx, dy = math.cos(fi), math.sin(fi)
            px, py = -dy, dx
            w = rnd.uniform(0.004, 0.007) * (alto / 0.14) ** 0.5
            puntos = [
                (bx - px * w, by - py * w, z0, 0.0),
                (bx + px * w, by + py * w, z0, 0.0),
                (bx + dx * caida * 0.35 - px * w * 0.7, by + dy * caida * 0.35 - py * w * 0.7, z0 + h * 0.55, 0.55),
                (bx + dx * caida * 0.35 + px * w * 0.7, by + dy * caida * 0.35 + py * w * 0.7, z0 + h * 0.55, 0.55),
                (bx + dx * caida, by + dy * caida, z0 + h * 0.97, 1.0),
            ]
            # Normales casi hacia arriba: la mata se ilumina pareja, como el pasto que la rodea.
            n = Vector((dx * 0.25, dy * 0.25, 1.0)).normalized()
            for lado in (1, -1):    # la hoja por delante y por detrás (vértices propios: normal propia)
                vs = [bm.verts.new((vx, vy, vz)) for vx, vy, vz, _ in puntos]
                caras = [(vs[0], vs[1], vs[3], vs[2]), (vs[2], vs[3], vs[4])]
                for c in caras:
                    bm.faces.new(c if lado == 1 else tuple(reversed(c)))
                for _, _, _, t in puntos:
                    datos.append((n, t, punta, sombra))
    ob = objeto("Pasto", bm, material_pasto())
    me = ob.data
    # bmesh conserva el orden de creación de los vértices.
    me.normals_split_custom_set_from_vertices([d[0] for d in datos])
    attr = me.color_attributes.new("Col", "FLOAT_COLOR", "POINT")
    base = tuple(c * 0.85 for c in PASTO_BASE)              # la base de la mata, algo más oscura (oclusión)
    for i, (_, t, punta, sombra) in enumerate(datos):
        c = tuple(b + (q - b) * (t ** 0.55) for b, q in zip(base, punta))
        k = sombra ** (1.0 - 0.6 * t)                      # la sombra de contacto oscurece más abajo
        attr.data[i].color = (c[0] * k, c[1] * k, c[2] * k, 1.0)
    me.color_attributes.active_color = attr
    me.color_attributes.render_color_index = 0
    print(f"[paramo] pasto: {matas} matas, {len(me.polygons)} caras")
    return ob


# Flores del páramo entre el pasto (colores lineales): pétalos y centro.
FLORES = [
    (lin("#F2C94C"), lin("#C98A1E"), 6, 0.30),    # amarillas, como las de los senecios y la chicoria del páramo
    (lin("#B9A6E0"), lin("#F3E6A8"), 5, 0.25),    # lila, como las gencianas
    (lin("#FFF8EC"), lin("#F0C24A"), 8, 0.25),    # blancas de centro dorado
    (lin("#8C6BC8"), lin("#E9D7FF"), 5, 0.20),    # moradas, como los chochos (lupinos)
]


def crear_flores():
    """Florecitas con tallo corto y la corola inclinada hacia la cámara (que mira casi a ras del suelo): si
    miraran al cielo solo se verían de canto. Igual que las matas, delante de los pies no los tapan."""
    from mathutils import Vector
    rnd = random.Random(23)
    camaras = camaras_app()
    bm = bmesh.new()
    datos = []          # por vértice: (normal, color)
    hechas = 0
    intentos = 0

    def cara(vs, n, colores):
        """La cara por delante y por detrás, cada una con vértices propios (como las hojas del pasto)."""
        for lado in (1, -1):
            nuevos = [bm.verts.new(v) for v in vs]
            bm.faces.new(nuevos if lado == 1 else list(reversed(nuevos)))
            for c in colores:
                datos.append((n, c))

    while hechas < 240 and intentos < 20000:
        intentos += 1
        r = 0.55 + 4.5 * rnd.random() ** 1.9          # más cerca del frailejón, donde se ven
        a = rnd.uniform(0, 2 * math.pi)
        x, y = r * math.cos(a), r * math.sin(a) * 0.9
        tope = altura_maxima(x, y, camaras)
        if tope < 0.04 or (x / 0.6) ** 2 + (y / 0.5) ** 2 < 1:
            continue
        # En grupitos: cada flor puede traer 1–3 vecinas del mismo color.
        petalo, centro, n_petalos, _ = rnd.choices(FLORES, weights=[d[3] for d in FLORES])[0]
        for _ in range(rnd.randint(1, 3)):
            fx, fy = x + rnd.uniform(-0.08, 0.08), y + rnd.uniform(-0.08, 0.08)
            if (fx / 0.6) ** 2 + (fy / 0.5) ** 2 < 1:
                continue
            hechas += 1
            z0 = altura_colina(fx, fy) - 0.005
            alto = min(rnd.uniform(0.04, 0.10) * (1.4 if fy > 0.4 else 1.0), tope - 0.01)
            radio = rnd.uniform(0.016, 0.026) * (1.3 if r > 2 else 1.0)
            sombra = sombra_contacto((1.0, 1.0, 1.0, 1.0), _Punto(fx, fy))[0]
            cab = Vector((fx + rnd.uniform(-0.01, 0.01), fy + rnd.uniform(-0.01, 0.01), z0 + alto))

            # Tallo: una hoja fina, verde.
            verde = tuple(c * 0.9 for c in PASTO_BASE)
            g = 0.0016
            cara([(fx - g, fy, z0), (fx + g, fy, z0), (cab.x + g * 0.6, cab.y, cab.z), (cab.x - g * 0.6, cab.y, cab.z)],
                 Vector((0, 0, 1)), [verde] * 4)

            # Corola mirando hacia la cámara (−y) e inclinada hacia arriba, con un giro al azar.
            inclinacion = math.radians(rnd.uniform(25, 55))
            giro = math.radians(rnd.uniform(-35, 35))
            n = Vector((math.sin(giro) * math.cos(inclinacion), -math.cos(giro) * math.cos(inclinacion),
                        math.sin(inclinacion))).normalized()
            u = n.cross(Vector((0, 0, 1))).normalized()
            v = n.cross(u).normalized()
            # Para la luz, la normal se inclina hacia arriba: la flor se ilumina como el pasto que la rodea.
            n_luz = (n + Vector((0, 0, 1.2))).normalized()
            k = sombra ** 0.5
            col_p = tuple(c * k * rnd.uniform(0.92, 1.05) for c in petalo[:3]) + (1.0,)
            col_c = tuple(c * k for c in centro[:3]) + (1.0,)
            base = rnd.uniform(0, 2 * math.pi)
            for i in range(n_petalos):
                t = base + 2 * math.pi * i / n_petalos
                ancho = math.pi / n_petalos * 0.85
                d0 = u * math.cos(t) + v * math.sin(t)
                d1 = u * math.cos(t - ancho) + v * math.sin(t - ancho)
                d2 = u * math.cos(t + ancho) + v * math.sin(t + ancho)
                # Pétalo en forma de cometa: nace junto al centro, se abre y termina en punta redondeada.
                cara([cab + d0 * radio * 0.15, cab + d1 * radio * 0.6, cab + d0 * radio, cab + d2 * radio * 0.6],
                     n_luz, [col_p] * 4)
            # Centro: un disco pequeño apenas por delante de los pétalos.
            anillo = [cab + n * 0.0015 + (u * math.cos(2 * math.pi * j / 6) + v * math.sin(2 * math.pi * j / 6)) * radio * 0.3
                      for j in range(6)]
            cara(anillo, n_luz, [col_c] * 6)

    ob = objeto("Flores", bm, material_pasto())
    ob.data.materials[0].name = "M_Flores"
    me = ob.data
    me.normals_split_custom_set_from_vertices([d[0] for d in datos])
    attr = me.color_attributes.new("Col", "FLOAT_COLOR", "POINT")
    for i, (_, c) in enumerate(datos):
        attr.data[i].color = c
    me.color_attributes.active_color = attr
    me.color_attributes.render_color_index = 0
    print(f"[paramo] flores: {hechas}, {len(me.polygons)} caras")
    return ob


# Sombra de contacto horneada bajo los pies de la mascota (que siempre está en el origen). La cámara mira la
# colina casi a ras y la sombra en tiempo real cae hacia atrás, así que sin esto el frailejón parece flotar.
# Se corre un poco hacia donde viaja el sol (−x, +y en Blender) para que empalme con la sombra real.
SOMBRA_CENTRO = (-0.06, 0.05)
SOMBRA_RADIO = (0.60, 0.45)    # elipse: más ancha que honda, como la falda de hojas
SOMBRA_FUERZA = 0.68           # cuánto oscurece en el centro (0 = nada)


def sombra_contacto(color, p):
    dx = (p.x - SOMBRA_CENTRO[0]) / SOMBRA_RADIO[0]
    dy = (p.y - SOMBRA_CENTRO[1]) / SOMBRA_RADIO[1]
    k = 1 - SOMBRA_FUERZA * math.exp(-(dx * dx + dy * dy) * 1.6)
    return (color[0] * k, color[1] * k, color[2] * k, color[3])


def crear_cielo():
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=48, v_segments=96, radius=RADIO_CIELO)
    bmesh.ops.reverse_faces(bm, faces=bm.faces)  # se ve por dentro
    ob = objeto("Cielo", bm, material_sin_luz("M_Cielo"))

    def color(p):
        elev = math.degrees(math.asin(max(-1.0, min(1.0, p.z / RADIO_CIELO))))
        return mezcla(CIELO, elev)

    colorear(ob, color)
    return ob


def altura_montana(u, angulo, alto, forma):
    """Perfil según la distancia al centro (u: 0 cima → 1 base). Una ondulación suave según el ángulo evita
    que parezca un cono de torno."""
    s_, p_ = forma
    perfil = math.exp(-((u / s_) ** p_))
    ondula = 1 + 0.05 * math.sin(3 * angulo + 0.8) * u + 0.03 * math.sin(7 * angulo + 2.1) * u
    return alto * perfil * ondula


BRUMA = lin("#F2CDB4")
LADERA_SIN_NIEVE = [(0.0, lin("#EBC6B5")), (0.45, lin("#D4B0AA")), (1.0, lin("#C9A3A2"))]


def crear_montana(nombre, rumbo, dist, radio, alto, forma, nieve, apagado=False):
    cx = dist * math.sin(math.radians(rumbo))
    cy = dist * math.cos(math.radians(rumbo))
    ux, uy = math.sin(math.radians(rumbo)), math.cos(math.radians(rumbo))   # hacia afuera
    tx, ty = uy, -ux                                                       # de lado (a la derecha)
    bm = bmesh.new()
    anillos, lados = 40, 120
    centro = bm.verts.new((cx, cy, BASE_MONTANA + altura_montana(0, 0, alto, forma)))
    filas = []
    for k in range(1, anillos + 1):
        u = (k / anillos) ** 1.25          # más anillos cerca de la cumbre, donde se nota la forma
        fila = []
        for s_ in range(lados):
            a = 2 * math.pi * s_ / lados
            r = radio * u
            # Achatada en la dirección en que se mira (radial), para que de frente siempre se vea ancha.
            lat, hondo = r * math.cos(a), r * math.sin(a) * 0.6
            fila.append(bm.verts.new((cx + lat * tx + hondo * ux, cy + lat * ty + hondo * uy,
                                      BASE_MONTANA + altura_montana(u, a, alto, forma))))
        filas.append(fila)
    for s_ in range(lados):
        bm.faces.new((centro, filas[0][s_], filas[0][(s_ + 1) % lados]))
    for k in range(anillos - 1):
        for s_ in range(lados):
            a, b = filas[k][s_], filas[k][(s_ + 1) % lados]
            c, d = filas[k + 1][(s_ + 1) % lados], filas[k + 1][s_]
            bm.faces.new((a, b, c, d))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    ob = objeto(nombre.replace(" ", "_"), bm, material_sin_luz("M_Montana"))
    alto_total = altura_montana(0, 0, alto, forma)
    # Cuanto más lejos, más bruma (más parecida al color del horizonte).
    bruma = max(0.0, min(0.55, (dist - 200) / 400))
    if apagado:
        # Glaciar extinto: apenas un rastro pálido en la cima y mucha bruma, para que se lea como recuerdo.
        bruma = 0.5
        paradas = [(0.0, lin("#EBC6B5")), (0.45, lin("#D6B2AB")), (nieve - 0.03, lin("#CFAAA6")),
                   (nieve + 0.05, lin("#E4CEC7")), (1.0, lin("#EEDDD5"))]
    elif nieve is not None:
        paradas = [(0.0, lin("#EBC6B5")), (0.30, lin("#CDAAA7")), (nieve - 0.04, lin("#C3A0A0")),
                   (nieve + 0.04, lin("#E6D0C9")), (nieve + 0.16, lin("#FAEEE7")), (1.0, lin("#FFF8F2"))]
    else:
        paradas = LADERA_SIN_NIEVE

    def color(p):
        t = (p.z - BASE_MONTANA) / alto_total
        # Borde de la nieve irregular pero suave (lenguas anchas, no rayas).
        dx, dy = p.x - cx, p.y - cy
        a = math.atan2((dx * ux + dy * uy) / 0.6, dx * tx + dy * ty)
        t += 0.035 * math.sin(4 * a + 0.5) + 0.02 * math.sin(9 * a + 1.7)
        c = mezcla(paradas, t)
        # El lado izquierdo (contra el sol) un poco más frío.
        lado = max(0.0, -(dx * tx + dy * ty) / radio)
        c = tuple(ci * (1 - 0.12 * lado) if i == 0 else ci for i, ci in enumerate(c))
        return tuple(ci + (bi - ci) * bruma for ci, bi in zip(c, BRUMA))

    colorear(ob, color)
    print(f"[paramo] {nombre}: cumbre glTF x={cx:.1f} y={BASE_MONTANA + alto_total:.1f} z={-cy:.1f}")
    return ob


def crear_nubes():
    rnd = random.Random(7)
    piezas = []
    # Piso de bruma: tapa el «vacío» bajo el horizonte y funde todo con el cielo.
    bm = bmesh.new()
    bmesh.ops.create_grid(bm, x_segments=40, y_segments=40, size=RADIO_CIELO * 0.95)
    for v in bm.verts:
        v.co.z = -7.5
    ob = objeto("Bruma", bm, material_sin_luz("M_Bruma"))
    colorear(ob, lambda p: mezcla([(0, lin("#EDC3AB")), (60, lin("#F3CDB3")), (250, lin("#F6D3B6"))], math.hypot(p.x, p.y)))
    piezas.append(ob)

    # Nubes achatadas en bandas, más grandes y más altas cuanto más lejos.
    for banda, (dist, cuantas) in enumerate(((45, 10), (90, 14), (150, 18), (210, 18))):
        for _ in range(cuantas):
            # Por todo el arco que recorre la cámara (y algo más), no solo al frente.
            ang = math.radians(rnd.uniform(ORBITA_MIN - 75, ORBITA_MAX + 75))
            r_ = dist * (1 + rnd.uniform(-0.25, 0.25))
            x, y = r_ * math.sin(ang), r_ * math.cos(ang)
            if math.hypot(x - VOLCAN_X, y - VOLCAN_Y) < VOLCAN_RADIO * 0.5 and banda == 3:
                y -= 30
            esc = 0.10 * dist
            rx, ry, rz = esc * rnd.uniform(2.2, 3.6), esc * rnd.uniform(1.0, 1.6), esc * rnd.uniform(0.16, 0.24)
            z = -6.5 + rnd.uniform(0, 0.6) * rz + banda * 0.6
            bm = bmesh.new()
            bmesh.ops.create_icosphere(bm, subdivisions=3, radius=1.0)
            for v in bm.verts:
                v.co.x, v.co.y, v.co.z = x + v.co.x * rx, y + v.co.y * ry, z + max(v.co.z, -0.35) * rz
            ob = objeto(f"Nube_{banda}_{len(piezas)}", bm, material_sin_luz(f"M_Nube"))
            zmin, zmax = z - 0.35 * rz, z + rz
            colorear(ob, lambda p, zmin=zmin, zmax=zmax: mezcla(NUBE, (p.z - zmin) / (zmax - zmin)))
            piezas.append(ob)
    return piezas


# ---------------------------------------------------------------- exportar y previsualizar
def exportar():
    os.makedirs(os.path.dirname(OUT_GLB), exist_ok=True)
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.export_scene.gltf(
        filepath=OUT_GLB,
        export_format="GLB",
        use_selection=True,
        export_yup=True,
        export_apply=True,
        export_texcoords=False,
        export_normals=True,
        export_materials="EXPORT",
        export_vertex_color="MATERIAL",
        export_animations=False,
    )
    print(f"[paramo] exportado {OUT_GLB} ({os.path.getsize(OUT_GLB) / 1e6:.2f} MB)")


def previsualizar():
    """Renders con la cámara de la app (vertical y horizontal) para revisar la composición."""
    scene = bpy.context.scene
    for eng in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
        try:
            scene.render.engine = eng
            break
        except TypeError:
            continue
    scene.view_settings.view_transform = "Standard"
    world = bpy.data.worlds.new("W")
    scene.world = world
    world.color = (0.7, 0.7, 0.7)  # ≈ la luz de ambiente neutra de la app (INTENSIDAD_AMBIENTE)

    bpy.ops.import_scene.gltf(filepath=MASCOTA)
    for ob in bpy.context.selected_objects:
        if ob.parent is None:
            ob.location = (0, 0, 0)

    from mathutils import Vector
    for nombre, direccion, color, intensidad, sombra in LUCES:
        luz = bpy.data.objects.new(nombre, bpy.data.lights.new(nombre, "SUN"))
        luz.data.energy = intensidad
        luz.data.color = color
        luz.data.angle = math.radians(8)
        luz.data.use_shadow = sombra
        # El sol de Blender apunta hacia su −Z local.
        luz.rotation_euler = Vector(direccion).normalized().to_track_quat("-Z", "Y").to_euler()
        scene.collection.objects.link(luz)

    cam = bpy.data.objects.new("Cam", bpy.data.cameras.new("Cam"))
    cam.data.lens = 28
    cam.data.sensor_fit = "VERTICAL"
    cam.data.sensor_height = 24
    cam.data.clip_end = 1000
    scene.collection.objects.link(cam)
    scene.camera = cam

    # Misma cuenta que EscenaParamo.kt (ver encuadre()).
    for nombre, ancho, alto, frac_alto, pies_x, pies_y, volcan_x in (
        ("vertical", 540, 1170, 0.45, 0.5, 0.57, 0.12),
        ("horizontal", 1170, 540, 0.68, 0.23, 0.90, 0.36),
    ):
        aspecto = ancho / alto
        tan_v = 12 / 28
        visible_h = 1.18 / frac_alto
        d = visible_h / (2 * tan_v)
        tan_h = tan_v * aspecto
        a_volcan = math.atan2(VOLCAN_X, VOLCAN_Y)
        yaw = a_volcan - math.atan((volcan_x - 0.5) * 2 * tan_h)
        a_mascota = yaw + math.atan((pies_x - 0.5) * 2 * tan_h)
        cam_x = -d * math.tan(a_mascota)
        cam_z = (0.5 - pies_y) * visible_h * -1
        cam.location = (cam_x, -d, cam_z)
        cam.rotation_euler = (math.radians(90), 0, -yaw)
        scene.render.resolution_x, scene.render.resolution_y = ancho, alto
        scene.render.filepath = os.path.join(PREVIEWS, f"paramo_{nombre}.png")
        bpy.ops.render.render(write_still=True)
        print(f"[paramo] preview {scene.render.filepath}")


def main():
    limpiar()
    crear_cielo()
    for m in MONTANAS:
        crear_montana(*m)
    crear_nubes()
    crear_colina()
    crear_pasto()
    crear_flores()
    exportar()
    if "preview" in sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else False:
        previsualizar()


if __name__ == "__main__":
    main()

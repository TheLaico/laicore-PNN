"""
frailejon_model.py — Frailejón IA (PNN Los Nevados)
====================================================
Construye de forma procedural y reproducible la geometría, UVs, texturas y
materiales de la mascota. Todo en una sola malla skinnable con 3 materiales:

    M_Leaf  -> atlas 1024x1024 (4 variantes: gris plata, oliva, dorada, salvia)
               + normal map 1024x1024 (nervadura y "tricomas" muy discretos)

v2 (hojas orgánicas): cada hoja es un tubo aplanado paramétrico con sección
elíptica (bordes redondeados), base estrecha, cuerpo ancho y carnoso, punta
redondeada elíptica, curvatura longitudinal y transversal y bordes
ligeramente irregulares. La densidad final se genera directamente (equivale a
una subdivisión ya aplicada), así que no queda ningún modificador pendiente.
    M_Body  -> paleta 256x256 (piel/rostro, capucha, bufanda, boca, capa, piernas)
    M_Glow  -> emisivo discreto sin textura (ojos + emblema)

Convenciones: Blender Z-up, el personaje mira hacia -Y, pies en Z=0.
Altura total aprox. 1.0 unidades (1 m). El glTF exportado queda Y-up mirando a +Z.

Uso independiente:
    blender -b -P frailejon_model.py
Normalmente lo importa frailejon_rig.py (build()).
"""
import bpy
import bmesh
import math
import os
import random

import numpy as np
from mathutils import Vector, Matrix, Quaternion
from mathutils.bvhtree import BVHTree

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
TEX_DIR = os.path.join(ROOT, "textures")
SEED = 7

MAT_LEAF, MAT_BODY, MAT_GLOW = 0, 1, 2

# ----------------------------------------------------------------------------
# Proporciones compartidas con el rig
# ----------------------------------------------------------------------------
HEAD_C = Vector((0.0, 0.0, 0.625))
HEAD_R = (0.170, 0.155, 0.160)

SHOULDER_L = Vector((0.105, 0.0, 0.405))
ELBOW_L = Vector((0.150, -0.010, 0.335))
WRIST_L = Vector((0.200, -0.020, 0.260))   # mano fuera del manto en reposo
CAPE_PIVOT_L = Vector((0.070, 0.0, 0.440))  # pivote de las hojas-"manga" del hombro


def mirror_x(v):
    return Vector((-v.x, v.y, v.z))


ARMS = {
    "L": (SHOULDER_L, ELBOW_L, WRIST_L),
    "R": (mirror_x(SHOULDER_L), mirror_x(ELBOW_L), mirror_x(WRIST_L)),
}
LEG_X = 0.058

# ----------------------------------------------------------------------------
# Utilidades
# ----------------------------------------------------------------------------


def smoothstep(e0, e1, x):
    t = min(max((x - e0) / (e1 - e0), 0.0), 1.0)
    return t * t * (3.0 - 2.0 * t)


def srgb_to_lin(c):
    return tuple(x / 12.92 if x <= 0.04045 else ((x + 0.055) / 1.055) ** 2.4 for x in c)


def dist_point_segment(p, a, b):
    ab = b - a
    t = max(0.0, min(1.0, (p - a).dot(ab) / ab.length_squared))
    return (p - (a + ab * t)).length


_SPHERE_CACHE = {}


def unit_sphere(segs, rings):
    key = (segs, rings)
    if key not in _SPHERE_CACHE:
        bm = bmesh.new()
        bmesh.ops.create_uvsphere(bm, u_segments=segs, v_segments=rings, radius=1.0)
        bm.verts.index_update()
        verts = [v.co.copy() for v in bm.verts]
        faces = [[v.index for v in f.verts] for f in bm.faces]
        bm.free()
        _SPHERE_CACHE[key] = (verts, faces)
    v, f = _SPHERE_CACHE[key]
    return [x.copy() for x in v], [list(x) for x in f]


def ellipsoid(center, radii, segs, rings, rot=None):
    unit, faces = unit_sphere(segs, rings)
    M = rot if rot is not None else Matrix.Identity(3)
    c = Vector(center)
    verts = [c + M @ Vector((u.x * radii[0], u.y * radii[1], u.z * radii[2])) for u in unit]
    return verts, faces, unit


def make_shell(verts, faces, inner_fn):
    """Convierte una superficie abierta en un sólido cerrado con grosor."""
    n = len(verts)
    allv = list(verts) + [inner_fn(v) for v in verts]
    fs = [list(f) for f in faces] + [[i + n for i in reversed(f)] for f in faces]
    edges = {}
    for f in faces:
        for k in range(len(f)):
            a, b = f[k], f[(k + 1) % len(f)]
            edges.setdefault((min(a, b), max(a, b)), []).append((a, b))
    for lst in edges.values():
        if len(lst) == 1:
            a, b = lst[0]
            fs.append([b, a, a + n, b + n])
    return allv, fs


def tube(points, radius_fn, sides, ref):
    """Tubo cerrado (con tapas) a lo largo de una polilínea."""
    verts, faces = [], []
    m = sides
    for k, p in enumerate(points):
        if k == 0:
            T = (points[1] - points[0]).normalized()
        elif k == len(points) - 1:
            T = (points[-1] - points[-2]).normalized()
        else:
            T = (points[k + 1] - points[k - 1]).normalized()
        side = T.cross(ref).normalized()
        nn = side.cross(T).normalized()
        a, b = radius_fn(k / (len(points) - 1))
        for j in range(m):
            th = 2.0 * math.pi * j / m
            verts.append(p + side * (a * math.cos(th)) + nn * (b * math.sin(th)))
    for k in range(len(points) - 1):
        for j in range(m):
            faces.append([k * m + j, k * m + (j + 1) % m, (k + 1) * m + (j + 1) % m, (k + 1) * m + j])
    c0 = len(verts)
    verts.append(points[0].copy())
    c1 = len(verts)
    verts.append(points[-1].copy())
    last = (len(points) - 1) * m
    for j in range(m):
        faces.append([c0, (j + 1) % m, j])
        faces.append([c1, last + j, last + (j + 1) % m])
    return verts, faces


# ----------------------------------------------------------------------------
# Texturas (generadas con numpy, sin recursos externos)
# ----------------------------------------------------------------------------

PALETTE = {
    #  nombre      celda   color inferior (sRGB)   color superior (sRGB)
    "skin":      ((0, 0), (0.24, 0.15, 0.09), (0.43, 0.29, 0.18)),
    "hood":      ((1, 0), (0.78, 0.68, 0.48), (0.95, 0.88, 0.70)),
    "scarf":     ((2, 0), (0.38, 0.46, 0.34), (0.60, 0.67, 0.50)),
    "mouth":     ((3, 0), (0.08, 0.05, 0.03), (0.10, 0.06, 0.04)),
    "capeinner": ((0, 1), (0.25, 0.31, 0.21), (0.42, 0.49, 0.34)),
    "legs":      ((1, 1), (0.14, 0.09, 0.055), (0.30, 0.20, 0.12)),
    # Antenas-flor (cabezuelas de frailejón)
    "petal":     ((2, 1), (0.93, 0.62, 0.10), (1.00, 0.86, 0.30)),   # lígulas amarillas
    "disc":      ((3, 1), (0.42, 0.22, 0.06), (0.78, 0.50, 0.12)),   # disco anaranjado-marrón
    "stalk":     ((0, 2), (0.58, 0.60, 0.44), (0.82, 0.82, 0.66)),   # tallo/brácteas lanosas
}

FLOWER_SCALE = 1.35   # tamaño de las cabezuelas (legibles en pantalla de móvil)

# Antenas: curva Bézier (raíz dentro de la roseta -> cabezuela), lado izquierdo (+X)
ANTENNA_L = (Vector((0.070, 0.030, 0.725)), Vector((0.105, 0.020, 0.900)),
             Vector((0.215, 0.000, 1.000)), Vector((0.250, -0.035, 1.115)))

LEAF_TILES = {
    # tile: (base, punta, borde aterciopelado, intensidad del borde)
    0: ((0.40, 0.45, 0.33), (0.70, 0.73, 0.58), (0.88, 0.89, 0.80), 0.60),  # verde gris plateado
    1: ((0.37, 0.40, 0.20), (0.66, 0.66, 0.38), (0.86, 0.85, 0.66), 0.55),  # oliva
    2: ((0.52, 0.47, 0.22), (0.90, 0.78, 0.46), (0.99, 0.93, 0.74), 0.55),  # dorado cálido
    3: ((0.34, 0.42, 0.30), (0.60, 0.67, 0.50), (0.86, 0.88, 0.77), 0.60),  # salvia (manto)
}


def smooth_noise(n, cells, rng):
    g = rng.random((cells + 1, cells + 1))
    x = np.linspace(0, cells, n, endpoint=False)
    i = x.astype(int)
    f = x - i
    f = f * f * (3 - 2 * f)
    a = g[i][:, i]
    b = g[i][:, i + 1]
    c = g[i + 1][:, i]
    d = g[i + 1][:, i + 1]
    fx = f[None, :]
    fy = f[:, None]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def fine_noise(n, rng, blur=1):
    """Ruido de alta frecuencia (aspecto de tricomas / terciopelo)."""
    a = rng.random((n, n))
    for _ in range(blur):
        a = (a + np.roll(a, 1, 0) + np.roll(a, -1, 0) + np.roll(a, 1, 1) + np.roll(a, -1, 1)) / 5.0
    a = (a - a.min()) / (a.max() - a.min() + 1e-6)
    return a


def leaf_tile(n, base, tip, edge, edge_amt, rng):
    """Devuelve (albedo RGB, altura) de una hoja "enderezada":
    u = de borde a borde (0.5 = nervio central), v = de la base a la punta."""
    u = (np.arange(n) + 0.5) / n
    U, V = np.meshgrid(u, u)               # filas = v (a lo largo de la hoja)
    k = np.clip(V, 0, 1) ** 0.7
    k = k * k * (3 - 2 * k)
    base = np.array(base)
    tip = np.array(tip)
    col = base[None, None, :] * (1 - k[..., None]) + tip[None, None, :] * k[..., None]
    d = np.abs(U - 0.5) * 2.0              # 0 = nervio central, 1 = borde
    mid = np.exp(-(d / 0.05) ** 2) * (1 - 0.6 * V)                  # nervio suave
    phase = V * 6.5 - d * 1.6
    vein = ((np.cos(2 * np.pi * phase) + 1) / 2) ** 10
    vein *= np.clip(d * 5, 0, 1) * np.clip(1 - d, 0, 1) ** 0.8 * 0.6
    rim = np.clip((d - 0.55) / 0.45, 0, 1) ** 1.3                   # borde aterciopelado
    ao = 1 - 0.30 * np.clip(1 - V / 0.22, 0, 1)
    blot = smooth_noise(n, 6, rng) * 0.5 + smooth_noise(n, 20, rng) * 0.5
    fine = fine_noise(n, rng, 1)
    streak = np.repeat(smooth_noise(n, 96, rng)[:1, :], n, axis=0) * 0.5 + 0.5  # vetas a lo largo
    col = col * (0.90 + 0.14 * blot[..., None])                     # variación de color
    col = col * (0.95 + 0.07 * fine[..., None] * streak[..., None])  # grano fino
    silver = np.array([0.90, 0.91, 0.84])
    col = col + (silver - col) * (0.10 * fine * (1 - d))[..., None]  # pelusa plateada
    col = col + (np.array([0.94, 0.93, 0.82]) - col) * (0.22 * mid + 0.10 * vein)[..., None]
    col = col + (np.array(edge) - col) * (edge_amt * rim)[..., None]
    col = col * ao[..., None]
    height = 0.55 * mid + 0.22 * vein + 0.10 * fine + 0.08 * blot
    height *= np.clip((1 - d) / 0.15, 0, 1)                          # plano junto al borde
    return np.clip(col, 0, 1), height


def height_to_normal(h, strength):
    gy, gx = np.gradient(h)
    nx, ny = -gx * strength, -gy * strength
    nz = np.ones_like(h)
    ln = np.sqrt(nx * nx + ny * ny + nz * nz)
    return np.stack([nx / ln, ny / ln, nz / ln], axis=-1) * 0.5 + 0.5


def save_image(name, rgb, path):
    h, w, _ = rgb.shape
    rgba = np.ones((h, w, 4), dtype=np.float32)
    rgba[..., :3] = rgb
    img = bpy.data.images.new(name, w, h, alpha=False)
    img.pixels.foreach_set(rgba.ravel())
    img.filepath_raw = path
    img.file_format = "PNG"
    img.save()
    img.source = "FILE"
    img.filepath = path
    img.reload()
    return img


def make_textures():
    os.makedirs(TEX_DIR, exist_ok=True)
    rng = np.random.default_rng(SEED)
    T = 512
    atlas = np.zeros((2 * T, 2 * T, 3), dtype=np.float32)
    nrm = np.zeros((2 * T, 2 * T, 3), dtype=np.float32)
    for tile, (base, tip, edge, amt) in LEAF_TILES.items():
        tx, ty = tile % 2, tile // 2
        col, h = leaf_tile(T, base, tip, edge, amt, rng)
        atlas[ty * T:(ty + 1) * T, tx * T:(tx + 1) * T] = col
        nrm[ty * T:(ty + 1) * T, tx * T:(tx + 1) * T] = height_to_normal(h, 6.0)
    leaf_img = save_image("T_LeafAtlas", atlas, os.path.join(TEX_DIR, "leaf_atlas.png"))
    # El relieve es muy discreto: basta un normal map de 512 (2x2 promediado)
    nrm = nrm.reshape(T, 2, T, 2, 3).mean(axis=(1, 3)) * 2.0 - 1.0
    nrm /= np.linalg.norm(nrm, axis=-1, keepdims=True)
    nrm = nrm * 0.5 + 0.5
    leaf_nrm = save_image("T_LeafNormal", nrm, os.path.join(TEX_DIR, "leaf_normal.png"))
    leaf_nrm.colorspace_settings.name = "Non-Color"

    P = 256
    C = P // 4
    pal = np.zeros((P, P, 3), dtype=np.float32)
    pal[:] = (0.5, 0.5, 0.5)
    noise = smooth_noise(P, 32, rng)
    for name, ((cx, cy), lo, hi) in PALETTE.items():
        v = (np.arange(C) + 0.5) / C
        k = v * v * (3 - 2 * v)
        cell = np.array(lo)[None, :] * (1 - k[:, None]) + np.array(hi)[None, :] * k[:, None]
        block = np.repeat(cell[:, None, :], C, axis=1)
        block = block * (0.96 + 0.08 * noise[cy * C:(cy + 1) * C, cx * C:(cx + 1) * C][..., None])
        pal[cy * C:(cy + 1) * C, cx * C:(cx + 1) * C] = block
    body_img = save_image("T_BodyPalette", np.clip(pal, 0, 1), os.path.join(TEX_DIR, "body_palette.png"))
    return leaf_img, leaf_nrm, body_img


def tile_uv(tile, u, v):
    tx, ty = tile % 2, tile // 2
    return ((tx + 0.03 + 0.94 * u) / 2.0, (ty + 0.03 + 0.94 * v) / 2.0)


def pal_uv(cell, h):
    (cx, cy), _, _ = PALETTE[cell]
    h = min(max(h, 0.0), 1.0)
    return ((cx + 0.5) / 4.0, (cy + 0.08 + 0.84 * h) / 4.0)


# ----------------------------------------------------------------------------
# Materiales PBR compatibles con glTF
# ----------------------------------------------------------------------------


def _new_material(name):
    m = bpy.data.materials.new(name)
    if bpy.app.version < (5, 0, 0):   # en Blender 5+ los materiales siempre usan nodos
        m.use_nodes = True
    m.use_backface_culling = True
    return m, m.node_tree.nodes.get("Principled BSDF")


def make_materials(leaf_img, leaf_nrm, body_img):
    mats = []
    for name, img, rough in (("M_Leaf", leaf_img, 0.92), ("M_Body", body_img, 0.78)):
        m, bsdf = _new_material(name)
        bsdf.inputs["Roughness"].default_value = rough
        bsdf.inputs["Metallic"].default_value = 0.0
        tex = m.node_tree.nodes.new("ShaderNodeTexImage")
        tex.image = img
        tex.location = (-400, 200)
        m.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
        if name == "M_Leaf":
            # Bump muy discreto: normal map (glTF normalTexture, scale 0.35)
            nt = m.node_tree.nodes.new("ShaderNodeTexImage")
            nt.image = leaf_nrm
            nt.location = (-600, -150)
            nm = m.node_tree.nodes.new("ShaderNodeNormalMap")
            nm.inputs["Strength"].default_value = 0.35
            nm.location = (-300, -150)
            m.node_tree.links.new(nt.outputs["Color"], nm.inputs["Color"])
            m.node_tree.links.new(nm.outputs["Normal"], bsdf.inputs["Normal"])
        mats.append(m)

    m, bsdf = _new_material("M_Glow")
    glow = srgb_to_lin((1.0, 0.90, 0.60))
    bsdf.inputs["Base Color"].default_value = (*glow, 1.0)
    bsdf.inputs["Roughness"].default_value = 0.5
    bsdf.inputs["Metallic"].default_value = 0.0
    bsdf.inputs["Emission Color"].default_value = (*glow, 1.0)
    bsdf.inputs["Emission Strength"].default_value = 1.0   # emissiveFactor <= 1 (sin extensiones)
    mats.append(m)
    return mats


# ----------------------------------------------------------------------------
# Constructor de la malla única
# ----------------------------------------------------------------------------


class Builder:
    def __init__(self):
        self.bm = bmesh.new()
        self.uv = self.bm.loops.layers.uv.new("UVMap")
        self.dl = self.bm.verts.layers.deform.verify()
        # índice de anillo de los tallos de antena (0 = no es tallo); lo usa el clipcheck
        self.ring_layer = self.bm.verts.layers.int.new("stalk_ring")
        self.groups = []

    def gi(self, name):
        if name not in self.groups:
            self.groups.append(name)
        return self.groups.index(name)

    def add(self, verts, faces, mat, uvs, weights, ring_ids=None):
        nv = []
        for i, (co, w) in enumerate(zip(verts, weights)):
            v = self.bm.verts.new(co)
            if ring_ids is not None:
                v[self.ring_layer] = ring_ids[i]
            tot = sum(x for x in w.values() if x > 1e-4)
            for g, x in w.items():
                if x > 1e-4:
                    v[self.dl][self.gi(g)] = x / tot
            nv.append(v)
        for f in faces:
            try:
                face = self.bm.faces.new([nv[i] for i in f])
            except ValueError:
                continue
            face.material_index = mat
            face.smooth = True
            for loop, idx in zip(face.loops, f):
                loop[self.uv].uv = uvs[idx]

    def bvh(self):
        bmesh.ops.recalc_face_normals(self.bm, faces=self.bm.faces[:])
        self.bm.normal_update()
        return BVHTree.FromBMesh(self.bm)


def leaf_profile(t, peak=0.42, tip_start=0.74, tip_w=0.78):
    """Anchura relativa de una hoja lanceolada de Espeletia (estilizada)."""
    if t <= peak:                                    # base estrecha -> cuerpo carnoso
        return 0.18 + 0.82 * math.sin((t / peak) * math.pi / 2) ** 0.8
    if t <= tip_start:                               # afinado suave
        k = (t - peak) / (tip_start - peak)
        return 1.0 - (1.0 - tip_w) * k * k
    return tip_w                                     # (la punta se resuelve aparte)


def leaf_stations(body_rows=7, tip_rows=5, tip_start=0.74):
    """Estaciones a lo largo de la hoja: (t, anchura relativa 0..1).
    Base estrecha -> cuerpo ancho -> afinado -> punta elíptica redondeada."""
    st = []
    for i in range(body_rows + 1):
        k = i / body_rows
        t = tip_start * (k ** 1.1)
        st.append((t, leaf_profile(t, tip_start=tip_start)))
    w0 = leaf_profile(tip_start, tip_start=tip_start)
    for i in range(1, tip_rows + 1):
        phi = math.radians(82.0 * i / tip_rows)          # muestreo por ángulo: punta redonda
        st.append((tip_start + (1 - tip_start) * math.sin(phi), w0 * math.cos(phi)))
    return st


def add_organic_leaf(B, rng, root, L, W, N, length, width, tile, weight_fn,
                     thick=0.020, bend=0.10, cup=0.10, droop=0.0, twist=0.0,
                     ring=12, body_rows=7, tip_rows=5, clear_fn=None):
    """Hoja de frailejón paramétrica y carnosa.

    Sección transversal elíptica (bordes redondeados, centro elevado), anchura
    progresiva con punta redondeada, curvatura longitudinal (bend/droop),
    curvatura transversal (cup), giro suave (twist) y bordes irregulares.
    UV: u = (s+1)/2 de borde a borde en ambas caras, v = t (sin costuras)."""
    st = leaf_stations(body_rows, tip_rows)
    # Irregularidad del borde: distinta a cada lado
    ph = [rng.uniform(0, 6.283) for _ in range(4)]
    fr = [rng.uniform(9, 14), rng.uniform(17, 25)]
    amp = rng.uniform(0.035, 0.06)

    def edge_irr(t, side):
        return amp * (0.65 * math.sin(fr[0] * t + ph[side * 2]) + 0.35 * math.sin(fr[1] * t + ph[side * 2 + 1]))

    verts, uvs, wts, centers = [], [], [], []
    for t, wrel in st:
        hw = 0.5 * width * wrel
        # grosor carnoso: máximo en el tercio inferior, se afina hacia la punta
        h = 0.5 * thick * (0.55 + 0.45 * math.sin(math.pi * min(1.0, t * 1.4 + 0.15))) * (1.0 - 0.55 * t)
        h = max(h, 0.0012) * (0.6 + 0.4 * wrel)
        q = Quaternion(L, twist * t)
        Wt, Nt = q @ W, q @ N
        center = root + L * (t * length) - Nt * (bend * length * t * t)
        center.z -= droop * length * t * t * t
        centers.append(center)
        for j in range(ring):
            th = 2.0 * math.pi * j / ring
            s = math.cos(th)
            side = 1 if s >= 0 else 0
            x = s * hw * (1.0 + edge_irr(t, side) * abs(s))
            mid = cup * hw * s * s                              # bordes hacia arriba (curva transversal)
            y = math.sin(th) * h * (1.0 + 0.35 * (1 - s * s))   # centro elevado
            verts.append(center + Wt * x + Nt * (mid + y))
            uvs.append(tile_uv(tile, (s + 1) * 0.5, t))
            wts.append(weight_fn(t, center))
    n_st = len(st)
    # Separar la hoja de una superficie (p. ej. el vestido): cada sección se
    # desplaza en bloque lo justo; el desplazamiento se suaviza a lo largo de la hoja.
    offs = [Vector()] * n_st
    if clear_fn is not None:
        # la raíz (t < 0.12) nace del vestido, como cosida: no se empuja ni contagia su empuje
        offs = [clear_fn(centers[i], verts[i * ring:(i + 1) * ring]) if st[i][0] >= 0.12 else Vector()
                for i in range(n_st)]
        for _ in range(3):
            offs = [max((offs[k] * f for k, f in ((i, 1.0), (i - 1, 0.75), (i + 1, 0.75))
                         if 0 <= k < n_st), key=lambda o: o.length) for i in range(n_st)]
        offs = [o * smoothstep(0.0, 0.12, st[i][0]) for i, o in enumerate(offs)]
        for i in range(n_st):
            for j in range(ring):
                verts[i * ring + j] = verts[i * ring + j] + offs[i]
    faces = []
    for i in range(n_st - 1):
        for j in range(ring):
            a, b = i * ring + j, i * ring + (j + 1) % ring
            faces.append([a, b, b + ring, a + ring])
    # tapa de la base (queda dentro de la cabeza/cuerpo) y vértice de la punta
    c0 = len(verts)
    verts.append(root + offs[0])
    uvs.append(tile_uv(tile, 0.5, 0.0))
    wts.append(weight_fn(0.0, root))
    t_end = 1.0
    q = Quaternion(L, twist)
    tip = root + L * length - (q @ N) * (bend * length)
    tip.z -= droop * length
    tip = tip + offs[-1]
    c1 = len(verts)
    verts.append(tip)
    uvs.append(tile_uv(tile, 0.5, t_end))
    wts.append(weight_fn(t_end, tip))
    last = (n_st - 1) * ring
    for j in range(ring):
        faces.append([c0, (j + 1) % ring, j])
        faces.append([c1, last + j, last + (j + 1) % ring])
    B.add(verts, faces, MAT_LEAF, uvs, wts)


def add_palette_part(B, verts, faces, unit, cell, weights, hrange=None):
    if hrange is None:
        hs = [(u.z + 1.0) * 0.5 for u in unit]
    else:
        z0, z1 = hrange
        hs = [(v.z - z0) / (z1 - z0) for v in verts]
    uvs = [pal_uv(cell, h) for h in hs]
    wts = [weights(v) if callable(weights) else weights for v in verts]
    B.add(verts, faces, MAT_BODY, uvs, wts)


# ----------------------------------------------------------------------------
# Partes del personaje
# ----------------------------------------------------------------------------


def build_body(B):
    # Torso (casi oculto bajo la capa; baja resolución)
    v, f, u = ellipsoid((0, 0, 0.31), (0.082, 0.080, 0.15), 12, 8)
    add_palette_part(B, v, f, u, "skin", {"spine": 1.0})

    for side, sx in (("L", 1), ("R", -1)):
        # Pierna corta y redondeada
        v, f, u = ellipsoid((sx * LEG_X, 0.0, 0.12), (0.046, 0.046, 0.095), 12, 8)
        add_palette_part(B, v, f, u, "legs", {"leg." + side: 1.0}, hrange=(0.0, 0.22))
        # Pie pequeño
        v, f, u = ellipsoid((sx * (LEG_X + 0.002), -0.022, 0.03), (0.048, 0.066, 0.031), 12, 6)
        add_palette_part(B, v, f, u, "legs", {"leg." + side: 1.0}, hrange=(0.0, 0.22))

        # Brazo (cápsula) con mezcla de pesos hombro/antebrazo
        S, E, Wr = ARMS[side]
        d = Wr - S
        ln = d.length
        dn = d.normalized()
        rot = Vector((0, 0, 1)).rotation_difference(dn).to_matrix()
        v, f, u = ellipsoid(S + d * 0.5, (0.029, 0.029, ln * 0.5 + 0.012), 10, 8, rot)

        def arm_w(p, S=S, dn=dn, ln=ln, side=side):
            t = (p - S).dot(dn) / ln
            wl = smoothstep(0.38, 0.62, t)
            return {"upperarm." + side: 1.0 - wl, "forearm." + side: wl}

        add_palette_part(B, v, f, u, "skin", arm_w)
        # Mano
        v, f, u = ellipsoid(Wr + dn * 0.012, (0.031, 0.027, 0.033), 10, 6, rot)
        add_palette_part(B, v, f, u, "skin", {"forearm." + side: 1.0})


def cape_weights(p, sleeve=None):
    """Pesos del manto. sleeve = (lado, peso) asigna la hoja al hueso auxiliar
    cape.L / cape.R, que sigue al brazo como una manga (sin estirar la hoja)."""
    w = {"cape": smoothstep(0.42, 0.16, p.z) * 0.85}
    if sleeve and sleeve[1] > 1e-3:
        w = {k: v * (1.0 - sleeve[1]) for k, v in w.items()}
        w["cape." + sleeve[0]] = sleeve[1]
    w["spine"] = max(0.0, 1.0 - sum(w.values()))
    return w


def sleeve_for(phi_deg, strength):
    """Cercanía angular de una hoja (ángulo phi alrededor del cuerpo) al brazo."""
    # Sector centrado entre el lado y el frente: los brazos gesticulan hacia delante.
    best = None
    for side, arm_phi in (("L", -30.0), ("R", -150.0)):
        d = abs((phi_deg - arm_phi + 180.0) % 360.0 - 180.0)
        behind = math.sin(math.radians(phi_deg)) > 0.0   # hojas de la espalda
        w = (smoothstep(60.0, 30.0, d) if behind else smoothstep(85.0, 40.0, d)) * strength
        if best is None or w > best[1]:
            best = (side, w)
    return best


# (z, radio): el vestido cabe dentro del anillo inferior de hojas (no las atraviesa)
CAPE_CONE = [(0.475, 0.072), (0.40, 0.100), (0.29, 0.128), (0.15, 0.170)]
CAPE_GAP = 0.006   # holgura hoja/vestido


def cone_x_scale(z):
    """Estrechamiento en X de la base cónica bajo el hombro (sitio para los brazos)."""
    return 1.0 - 0.24 * smoothstep(0.44, 0.30, z)


def cone_radius(z):
    for (z0, r0), (z1, r1) in zip(CAPE_CONE, CAPE_CONE[1:]):
        if z1 <= z <= z0:
            return r0 + (r1 - r0) * (z0 - z) / (z0 - z1)
    return None


def cone_clearance(center, pts):
    """Desplazamiento radial que saca toda la sección de hoja fuera del vestido."""
    radial = Vector((center.x, center.y, 0.0))
    if radial.length < 1e-6:
        return Vector()
    radial.normalize()
    shift = 0.0
    for _ in range(6):
        need = 0.0
        for p in pts:
            q = p + radial * shift
            r = cone_radius(q.z)
            if r is None:
                continue
            # dentro de la elipse (aplastada en X) del vestido + holgura
            cur = math.hypot(q.x / cone_x_scale(q.z), q.y)
            need = max(need, r + CAPE_GAP - cur)
        if need < 1e-4:
            break
        shift += need
    return radial * shift


def build_cape(B, rng):
    # Base cónica (rellena huecos entre hojas)
    rings = CAPE_CONE
    S = 16
    verts, faces = [], []
    for z, r in rings:
        for j in range(S):
            a = 2 * math.pi * j / S
            verts.append(Vector((r * math.cos(a), r * math.sin(a), z)))
    for k in range(len(rings) - 1):
        for j in range(S):
            faces.append([k * S + j, (k + 1) * S + j, (k + 1) * S + (j + 1) % S, k * S + (j + 1) % S])
    # Estrechar la base en X por debajo del hombro: deja sitio a los brazos
    for v in verts:
        v.x *= cone_x_scale(v.z)
    verts, faces = make_shell(verts, faces, lambda v: Vector((v.x * 0.9, v.y * 0.9, v.z)))
    add_palette_part(B, verts, faces, None, "capeinner", cape_weights, hrange=(0.17, 0.48))

    def ring(count, z, r0, flare, length, width, tiles, phase, sleeve_strength):
        for i in range(count):
            phi_deg = -90.0 + phase + 360.0 * i / count + rng.uniform(-6, 6)
            phi = math.radians(phi_deg)
            sl = sleeve_for(phi_deg, sleeve_strength)

            def wfn(t, p, sl=sl):          # la base queda unida al cuerpo
                return cape_weights(p, (sl[0], sl[1] * smoothstep(0.0, 0.35, t)))
            fl = math.radians(flare + rng.uniform(-5, 5))
            radial = Vector((math.cos(phi), math.sin(phi), 0.0))
            L = Vector((math.sin(fl) * radial.x, math.sin(fl) * radial.y, -math.cos(fl)))
            W = Vector((-math.sin(phi), math.cos(phi), 0.0))
            N = L.cross(W).normalized()                  # cara superior hacia fuera
            root = radial * r0 + Vector((0, 0, z + rng.uniform(-0.01, 0.01)))
            add_organic_leaf(
                B, rng, root, L, W, N,
                length * rng.uniform(0.86, 1.12), width * rng.uniform(0.92, 1.08),
                tiles[i % len(tiles)], wfn,
                thick=0.016, bend=-rng.uniform(0.04, 0.09),       # la punta se abre hacia fuera
                cup=-rng.uniform(0.10, 0.20),                     # bordes curvados hacia el cuerpo
                twist=math.radians(rng.uniform(-10, 10)),
                clear_fn=cone_clearance)

    # Anillo inferior: hojas anchas y largas que caen hasta las rodillas.
    # 10 hojas con fase 0 -> deja huecos exactamente a los lados para los brazos.
    ring(10, 0.398, 0.084, 22, 0.300, 0.170, [3, 2, 0, 3, 1, 3, 2, 0, 3, 1], 0, 0.22)
    # Anillo superior (esclavina): las hojas junto al hombro siguen al brazo
    ring(8, 0.462, 0.080, 42, 0.185, 0.145, [3, 0, 3, 2, 3, 0, 1, 3], 22.5, 1.0)


def build_scarf_ring(B):
    R, r, segs, sides = 0.097, 0.030, 18, 8
    c = Vector((0, 0, 0.452))
    verts, faces, hs = [], [], []
    for i in range(segs):
        a = 2 * math.pi * i / segs
        for j in range(sides):
            b = 2 * math.pi * j / sides
            verts.append(c + Vector(((R + r * math.cos(b)) * math.cos(a),
                                     (R + r * math.cos(b)) * math.sin(a) * 0.96,
                                     r * 1.25 * math.sin(b))))
            hs.append((math.sin(b) + 1) * 0.5)
    for i in range(segs):
        for j in range(sides):
            faces.append([i * sides + j, i * sides + (j + 1) % sides,
                          ((i + 1) % segs) * sides + (j + 1) % sides, ((i + 1) % segs) * sides + j])
    uvs = [pal_uv("scarf", h) for h in hs]
    B.add(verts, faces, MAT_BODY, uvs, [{"spine": 1.0}] * len(verts))


def build_scarf_tail(B, bvh):
    pts = []
    for x, z in ((0.030, 0.447), (0.044, 0.405), (0.054, 0.362), (0.060, 0.322), (0.063, 0.292)):
        hit = bvh.ray_cast(Vector((x, -1.0, z)), Vector((0, 1, 0)), 2.0)
        y = (hit[0].y if hit[0] is not None else -0.15) - 0.011
        pts.append(Vector((x, y, z)))
    verts, faces = tube(pts, lambda t: (0.026 - 0.008 * t, 0.008), 8, Vector((0, -1, 0)))
    uvs = [pal_uv("scarf", (v.z - 0.29) / 0.17) for v in verts]
    B.add(verts, faces, MAT_BODY, uvs, [cape_weights(v) for v in verts])


def build_emblem(B, bvh):
    """Flor luminosa del pecho (6 pétalos)."""
    hit = bvh.ray_cast(Vector((0.0, -1.0, 0.33)), Vector((0, 1, 0)), 2.0)
    loc = hit[0] if hit[0] is not None else Vector((0, -0.17, 0.33))
    n = hit[1] if hit[1] is not None else Vector((0, -1, 0))
    if n.y > 0:
        n = -n
    n = (n + Vector((0, -1, 0))).normalized()
    up = (Vector((0, 0, 1)) - n * n.z).normalized()
    right = up.cross(n).normalized()
    base = loc + n * 0.006
    for k in range(6):
        a = 2 * math.pi * k / 6
        pd = (up * math.cos(a) + right * math.sin(a)).normalized()
        wd = n.cross(pd).normalized()
        rot = Matrix((wd, n, pd)).transposed()
        v, f, _ = ellipsoid(base + pd * 0.019, (0.0085, 0.0035, 0.017), 8, 5, rot)
        B.add(v, f, MAT_GLOW, [(0.5, 0.5)] * len(v), [{"spine": 1.0}] * len(v))
    v, f, _ = ellipsoid(base + n * 0.001, (0.0075, 0.004, 0.0075), 8, 5,
                        Matrix((right, n, up)).transposed())
    B.add(v, f, MAT_GLOW, [(0.5, 0.5)] * len(v), [{"spine": 1.0}] * len(v))


def head_surface(x, dz):
    rx, ry, rz = HEAD_R
    k = max(1e-4, 1.0 - (x / rx) ** 2 - (dz / rz) ** 2)
    y = -ry * math.sqrt(k)
    n = Vector((x / rx ** 2, y / ry ** 2, dz / rz ** 2)).normalized()
    return Vector((x, y, HEAD_C.z + dz)), n


MOUTH_DZ = -0.045   # altura de la boca respecto al centro de la cabeza


def build_head(B):
    # Cabeza/rostro (marrón oscuro)
    v, f, u = ellipsoid(HEAD_C, HEAD_R, 22, 14)
    add_palette_part(B, v, f, u, "skin", {"head": 1.0})

    # Capucha crema: esfera algo mayor, abierta por delante, con grosor
    hc = HEAD_C + Vector((0, 0.014, 0.004))
    hr = tuple(r * 1.10 for r in HEAD_R)
    # Esfera con el polo orientado hacia delante (-Y): al quitar los anillos del
    # polo la abertura del rostro queda como una elipse limpia.
    unit, faces = unit_sphere(24, 14)
    to_front = Matrix.Rotation(math.radians(90), 3, "X")
    unit = [to_front @ p for p in unit]
    keep = []
    for fc in faces:
        cy = sum(unit[i].y for i in fc) / len(fc)
        if cy < -0.62:
            continue
        keep.append(fc)
    verts = [hc + Vector((p.x * hr[0], p.y * hr[1], p.z * hr[2])) for p in unit]
    sv, sf = make_shell(verts, keep, lambda p: hc + (p - hc) * 0.93)
    add_palette_part(B, sv, sf, None, "hood", {"head": 1.0}, hrange=(HEAD_C.z - 0.17, HEAD_C.z + 0.17))

    # Ojos ovalados emisivos
    for sx in (1, -1):
        p, n = head_surface(0.063 * sx, 0.002)
        up = (Vector((0, 0, 1)) - n * n.z).normalized()
        x = n.cross(up).normalized()
        rot = Matrix((x, n, up)).transposed()
        v, f, _ = ellipsoid(p - n * 0.003, (0.027, 0.012, 0.041), 14, 10, rot)
        B.add(v, f, MAT_GLOW, [(0.5, 0.5)] * len(v), [{"eyes": 1.0}] * len(v))

    # Boca: pequeña sonrisa tubular
    pts = []
    for k in range(9):
        th = math.radians(200 + 140 * k / 8)
        p, n = head_surface(0.021 * math.cos(th), MOUTH_DZ + 0.021 * math.sin(th))
        pts.append(p + n * 0.0015)
    verts, faces = tube(pts, lambda t: (0.0042, 0.0042), 6, Vector((0, -1, 0)))
    B.add(verts, faces, MAT_BODY, [pal_uv("mouth", 0.5)] * len(verts), [{"mouth": 1.0}] * len(verts))


def build_crown(B, rng):
    """Roseta de hojas de frailejón alrededor de la cabeza."""
    """Roseta de 30 hojas carnosas alrededor de la cabeza, en 4 capas:
    posterior (pequeñas, cubren la nuca), intermedia (medianas), exterior
    (grandes, abiertas e inclinadas hacia fuera) y superior (crecen hacia arriba
    enmarcando la frente). Ángulos, tamaños, giros y curvaturas con jitter para
    evitar la simetría. 'a' = ángulo en el plano frontal (0 = arriba),
    'b' = inclinación hacia atrás."""
    C = HEAD_C
    Y = Vector((0, 1, 0))
    layers = [
        # nombre, n, a_min, a_max, b, largo, ancho, raíz(fn), tiles, droop
        ("nuca", 4, -135, 135, 14, 0.19, 0.095,
         lambda u: C + Vector((0, 0.19, 0.0)) + u * 0.02, [1, 0, 2, 0], 0.0),
        ("posterior", 7, -150, 150, 56, 0.22, 0.100,
         lambda u: C + Vector((0, 0.11, 0.0)) + u * 0.05, [1, 0, 2, 0], 0.03),
        ("intermedia", 9, -112, 112, 30, 0.28, 0.125,
         lambda u: C + Vector((0, 0.045, 0.0)) + u * 0.065, [0, 2, 1, 0, 2], 0.05),
        ("exterior", 9, -126, 126, 10, 0.33, 0.138,
         lambda u: C + Vector((0, -0.005, 0.0)) + u * 0.085, [2, 0, 1, 2, 0, 0, 2, 1, 0], 0.13),
        ("superior", 4, -28, 28, -4, 0.25, 0.098,
         lambda u: C + Vector((0, -0.045, 0.095)) + u * 0.03, [0, 2, 1, 0], 0.0),
    ]
    for name, count, amin, amax, b, length, width, rootfn, tiles, droop in layers:
        for i in range(count):
            a_deg = amin + (amax - amin) * i / (count - 1) + rng.uniform(-7, 7)
            a = math.radians(a_deg)
            bb = math.radians(b + rng.uniform(-6, 6))
            u = Vector((math.sin(a), 0.0, math.cos(a)))
            L = (u * math.cos(bb) + Y * math.sin(bb)).normalized()
            W = Vector((math.cos(a), 0.0, -math.sin(a)))
            N = W.cross(L).normalized()
            q = Quaternion(L, math.radians(rng.uniform(-16, 16)))   # giro asimétrico
            W, N = q @ W, q @ N
            if name in ("posterior", "nuca"):
                group = "leaf_back"
            elif a_deg > 38:
                group = "leaf.L"
            elif a_deg < -38:
                group = "leaf.R"
            else:
                group = "leaf_top"

            def wfn(t, p, group=group):
                wl = min(1.0, t ** 1.3) * 0.9
                return {group: wl, "head": 1.0 - wl}

            add_organic_leaf(
                B, rng, rootfn(u), L, W, N,
                length * rng.uniform(0.86, 1.12), width * rng.uniform(0.90, 1.12),
                tiles[i % len(tiles)], wfn,
                thick=0.022,
                bend=rng.uniform(0.06, 0.16),            # la punta se curva hacia atrás
                cup=rng.uniform(0.06, 0.16),
                droop=droop * abs(math.sin(a)) * rng.uniform(0.7, 1.3),
                twist=math.radians(rng.uniform(-14, 14) * (1.8 if name == "superior" else 1.0)))


def bezier(P, t):
    u = 1.0 - t
    return P[0] * (u ** 3) + P[1] * (3 * u * u * t) + P[2] * (3 * u * t * t) + P[3] * (t ** 3)


def bezier_tangent(P, t):
    u = 1.0 - t
    return ((P[1] - P[0]) * (3 * u * u) + (P[2] - P[1]) * (6 * u * t) + (P[3] - P[2]) * (3 * t * t)).normalized()


_SOLVED_ANTENNA = {}   # curvas resueltas por build_antennae (las usa el rig)
STALK_RINGS = 13


def antenna_points(side):
    if side in _SOLVED_ANTENNA:
        return tuple(p.copy() for p in _SOLVED_ANTENNA[side])
    return tuple(p.copy() if side == "L" else mirror_x(p) for p in ANTENNA_L)


def inside_hood(p):
    """True si p queda dentro de la capucha (ahí el tallo no se ve)."""
    hc = HEAD_C + Vector((0, 0.014, 0.004))
    rx, ry, rz = (r * 1.10 for r in HEAD_R)
    d = p - hc
    return (d.x / rx) ** 2 + (d.y / ry) ** 2 + (d.z / rz) ** 2 <= 1.0


def stalk_collisions(P, bvh, margin, n=56):
    """Muestras visibles del tallo que tocan o cruzan una hoja (0 = libre)."""
    hits = 0
    prev = None
    for k in range(n + 1):
        p = bezier(P, k / n)
        if inside_hood(p):
            prev = None
            continue
        d = bvh.find_nearest(p)[3]
        if d is not None and d < margin:
            hits += 1
        if prev is not None:
            seg = p - prev
            if bvh.ray_cast(prev, seg.normalized(), seg.length)[0] is not None:
                hits += 1
        prev = p
    return hits


def solve_stalk(side, bvh, rng):
    """Busca, cerca del diseño original, una curva de tallo que no atraviese
    ninguna hoja. Prueba márgenes decrecientes (más margen = más holgura para
    que tampoco choquen cuando hojas y antenas se mueven en las animaciones)."""
    base = antenna_points(side)
    sx = 1.0 if side == "L" else -1.0
    cands = [base]
    for _ in range(1500):
        j = (Vector((sx * rng.uniform(-0.03, 0.02), rng.uniform(-0.04, 0.05), 0.0)),
             Vector((sx * rng.uniform(-0.06, 0.06), rng.uniform(-0.09, 0.08), rng.uniform(-0.05, 0.04))),
             Vector((sx * rng.uniform(-0.06, 0.05), rng.uniform(-0.09, 0.06), rng.uniform(-0.05, 0.04))),
             Vector((sx * rng.uniform(-0.03, 0.03), rng.uniform(-0.03, 0.03), rng.uniform(-0.02, 0.02))))
        cands.append(tuple(b + d for b, d in zip(base, j)))
    for margin in (0.020, 0.016, 0.012, 0.009):
        best, best_cost = None, None
        for P in cands:
            if stalk_collisions(P, bvh, margin) > 0:
                continue
            dev = sum((a - b).length for a, b in zip(P, base))
            if best is None or dev < best_cost:
                best, best_cost = P, dev
        if best is not None:
            print("ANTENNA", side, "margen %.3f m, desviación %.3f m" % (margin, best_cost))
            return best
    print("ANTENNA", side, "AVISO: sin recorrido libre, se usa el diseño original")
    return base


def leaf_bvh(B):
    bm = B.bm
    bm.verts.index_update()
    verts = [v.co.copy() for v in bm.verts]
    polys = [[v.index for v in f.verts] for f in bm.faces if f.material_index == MAT_LEAF]
    return BVHTree.FromPolygons(verts, polys)


def build_antennae(B, rng):
    """Dos antenas-flor: pedúnculo curvo + cabezuela (capítulo) de frailejón con
    brácteas lanosas, disco anaranjado y lígulas amarillas. Cada una se ata al
    hueso antenna.L / antenna.R (el tallo se dobla con un degradado de pesos).
    El recorrido del tallo se resuelve para no atravesar ninguna hoja."""
    bvh = leaf_bvh(B)
    srng = random.Random(SEED + 101)
    for side in ("L", "R"):
        _SOLVED_ANTENNA[side] = solve_stalk(side, bvh, srng)
    for side, sx in (("L", 1.0), ("R", -1.0)):
        P = antenna_points(side)
        bone = "antenna." + side
        n_pts = STALK_RINGS
        ts = [k / (n_pts - 1) for k in range(n_pts)]
        pts = [bezier(P, t) for t in ts]
        sides = 8
        verts, faces = tube(pts, lambda t: (0.0075 - 0.0025 * t, 0.0075 - 0.0025 * t), sides,
                            Vector((0, -1, 0)))
        wts, uvs, rings = [], [], []
        ring_base = 1 if side == "L" else 101
        for i in range(len(verts)):
            if i < n_pts * sides:
                k = i // sides
            else:
                k = 0 if i == n_pts * sides else n_pts - 1
            t = ts[k]
            wb = smoothstep(0.0, 0.9, t)
            wts.append({bone: wb, "head": 1.0 - wb})
            uvs.append(pal_uv("stalk", 0.3 + 0.6 * t))
            rings.append(ring_base + k)
        B.add(verts, faces, MAT_BODY, uvs, wts, ring_ids=rings)

        # Orientación de la cabezuela: mira hacia delante y un poco hacia fuera/arriba
        tip = P[3]
        tan = bezier_tangent(P, 1.0)
        n = (tan * 0.45 + Vector((0, -1, 0)) * 0.75 + Vector((sx, 0, 0)) * 0.2).normalized()
        up = (Vector((0, 0, 1)) - n * n.z).normalized()
        right = up.cross(n).normalized()
        S = FLOWER_SCALE
        center = tip + tan * 0.012 * S
        rot_n = Matrix((right, up, n)).transposed()        # z local = n
        head_w = {bone: 1.0}

        # Brácteas lanosas por detrás (gris verdoso)
        for k in range(6):
            a = 2 * math.pi * k / 6 + 0.3
            pd = (up * math.cos(a) + right * math.sin(a)).normalized()
            d = (pd * 0.8 - n * 0.6).normalized()           # hacia fuera y hacia atrás
            wd = n.cross(pd).normalized()
            nd = d.cross(wd).normalized()
            rot = Matrix((wd, nd, d)).transposed()
            v, f, u = ellipsoid(center - n * 0.006 * S + d * 0.014 * S,
                                (0.008 * S, 0.004 * S, 0.016 * S), 8, 4, rot)
            add_palette_part(B, v, f, u, "stalk", head_w)

        # Disco central (cúpula)
        v, f, u = ellipsoid(center, (0.024 * S, 0.024 * S, 0.013 * S), 12, 6, rot_n)
        add_palette_part(B, v, f, u, "disc", head_w)

        # Lígulas amarillas radiales, ligeramente acopadas hacia delante
        n_rays = 13
        for k in range(n_rays):
            a = 2 * math.pi * k / n_rays + rng.uniform(-0.08, 0.08)
            pd = (up * math.cos(a) + right * math.sin(a)).normalized()
            ln = 0.030 * S * rng.uniform(0.9, 1.1)
            d = (pd + n * 0.28).normalized()                  # copa hacia delante
            wd = n.cross(pd).normalized()
            nd = d.cross(wd).normalized()
            rot = Matrix((wd, nd, d)).transposed()
            c = center + pd * 0.020 * S + d * (ln * 0.5) - n * 0.002 * S
            v, f, u = ellipsoid(c, (0.0085 * S, 0.0028 * S, ln * 0.5), 8, 4, rot)
            add_palette_part(B, v, f, u, "petal", head_w)


# ----------------------------------------------------------------------------
# Ensamblado
# ----------------------------------------------------------------------------


# ----------------------------------------------------------------------------
# Icono «?» de la animación Thinking
# ----------------------------------------------------------------------------
# En reposo el «?» está encogido (QUESTION_REST_SCALE) y escondido dentro de la
# cabeza, así no se ve en el modelo estático ni en Idle/Blink/Greeting. Thinking
# escala el hueso "question" por 1/QUESTION_REST_SCALE y lo lleva junto a la cabeza.
QUESTION_PIVOT = HEAD_C + Vector((0.0, 0.02, 0.0))
QUESTION_REST_SCALE = 0.01


def question_target():
    """Dónde flota el «?»: al lado de la flor-antena izquierda, sobre las hojas."""
    tip = antenna_points("L")[3]
    return Vector((max(0.37, tip.x + 0.14), -0.06, min(1.02, tip.z - 0.08)))


def build_question(B):
    pts = []
    for k in range(15):                                   # gancho superior
        th = math.radians(160 - 210 * k / 14)
        pts.append(Vector((0.033 * math.cos(th), 0.0, 0.040 + 0.033 * math.sin(th))))
    for x, z in ((0.012, 0.006), (0.004, -0.006), (0.0, -0.018), (0.0, -0.030)):   # tallo
        pts.append(Vector((x, 0.0, z)))
    r = 0.0105
    parts = [tube(pts, lambda t: (r, r), 10, Vector((0, -1, 0)))]
    for c in (pts[0], pts[-1]):                           # extremos redondeados
        v, f, _ = ellipsoid(c, (r, r, r), 10, 6)
        parts.append((v, f))
    v, f, _ = ellipsoid((0, 0, -0.060), (0.0135, 0.0135, 0.0135), 12, 8)   # punto
    parts.append((v, f))
    for v, f in parts:
        v = [QUESTION_PIVOT + p * QUESTION_REST_SCALE for p in v]
        B.add(v, f, MAT_GLOW, [(0.5, 0.5)] * len(v), [{"question": 1.0}] * len(v))


def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    s.unit_settings.system = "METRIC"
    s.render.fps = 24


def build():
    reset_scene()
    _SOLVED_ANTENNA.clear()
    rng = random.Random(SEED)
    leaf_img, leaf_nrm, body_img = make_textures()
    mats = make_materials(leaf_img, leaf_nrm, body_img)

    B = Builder()
    build_body(B)
    build_cape(B, rng)
    build_scarf_ring(B)
    bvh = B.bvh()
    build_scarf_tail(B, bvh)
    build_emblem(B, bvh)
    build_head(B)
    build_crown(B, rng)
    build_antennae(B, rng)
    build_question(B)

    bm = B.bm
    loose = [v for v in bm.verts if not v.link_faces]
    if loose:
        bmesh.ops.delete(bm, geom=loose, context="VERTS")
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])

    me = bpy.data.meshes.new("Frailejon")
    bm.to_mesh(me)
    bm.free()
    obj = bpy.data.objects.new("Frailejon", me)
    bpy.context.scene.collection.objects.link(obj)
    for g in B.groups:
        obj.vertex_groups.new(name=g)
    for m in mats:
        me.materials.append(m)
    try:
        me.set_sharp_from_angle(angle=math.radians(55))
    except Exception as exc:  # versiones antiguas
        print("set_sharp_from_angle no disponible:", exc)
    me.validate()
    me.update()
    return obj


def stats(obj):
    me = obj.data
    me.calc_loop_triangles()
    return {"vertices": len(me.vertices), "triangles": len(me.loop_triangles),
            "materials": [m.name for m in me.materials]}


if __name__ == "__main__":
    o = build()
    print("FRAILEJON_MODEL", stats(o))

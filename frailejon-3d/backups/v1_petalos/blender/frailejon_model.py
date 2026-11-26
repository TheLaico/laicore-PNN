"""
frailejon_model.py — Frailejón IA (PNN Los Nevados)
====================================================
Construye de forma procedural y reproducible la geometría, UVs, texturas y
materiales de la mascota. Todo en una sola malla skinnable con 3 materiales:

    M_Leaf  -> atlas 1024x1024 (4 variantes de hoja: dorada, crema, oliva, salvia)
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
ELBOW_L = Vector((0.142, -0.006, 0.330))
WRIST_L = Vector((0.172, -0.012, 0.258))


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
}

LEAF_TILES = {
    # tile: (base, punta, borde aterciopelado, intensidad del borde)
    0: ((0.64, 0.55, 0.20), (0.99, 0.86, 0.45), (1.00, 0.95, 0.72), 0.40),  # dorado crema
    1: ((0.74, 0.65, 0.32), (1.00, 0.92, 0.62), (1.00, 0.98, 0.84), 0.35),  # crema pálido
    2: ((0.54, 0.53, 0.20), (0.92, 0.83, 0.38), (0.99, 0.93, 0.66), 0.40),  # oliva dorado
    3: ((0.35, 0.45, 0.27), (0.60, 0.68, 0.44), (0.92, 0.88, 0.66), 0.55),  # salvia (capa)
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


def leaf_tile(n, base, tip, edge, edge_amt, rng):
    u = (np.arange(n) + 0.5) / n
    U, V = np.meshgrid(u, u)               # filas = v (a lo largo de la hoja)
    k = np.clip(V, 0, 1) ** 0.8
    k = k * k * (3 - 2 * k)
    base = np.array(base)
    tip = np.array(tip)
    col = base[None, None, :] * (1 - k[..., None]) + tip[None, None, :] * k[..., None]
    d = np.abs(U - 0.5) * 2.0              # 0 = nervio central, 1 = borde
    mid = np.exp(-(d / 0.035) ** 2) * (1 - 0.7 * V)
    phase = V * 9.0 - d * 2.2
    vein = ((np.cos(2 * np.pi * phase) + 1) / 2) ** 14
    vein *= np.clip(d * 4, 0, 1) * (1 - d) ** 0.7 * (0.4 + 0.6 * (1 - V))
    rim = np.clip((d - 0.70) / 0.30, 0, 1) ** 1.5
    ao = 1 - 0.35 * np.clip(1 - V / 0.18, 0, 1)
    noise = smooth_noise(n, 12, rng) * 0.6 + smooth_noise(n, 48, rng) * 0.4
    col = col * (0.93 + 0.12 * noise[..., None])
    light = np.array([1.0, 0.97, 0.85])
    col = col + (light - col) * (0.45 * mid + 0.25 * vein)[..., None]
    col = col + (np.array(edge) - col) * (edge_amt * rim)[..., None]
    col = col * ao[..., None]
    return np.clip(col, 0, 1)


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
    for tile, (base, tip, edge, amt) in LEAF_TILES.items():
        tx, ty = tile % 2, tile // 2
        atlas[ty * T:(ty + 1) * T, tx * T:(tx + 1) * T] = leaf_tile(T, base, tip, edge, amt, rng)
    leaf_img = save_image("T_LeafAtlas", atlas, os.path.join(TEX_DIR, "leaf_atlas.png"))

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
    return leaf_img, body_img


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


def make_materials(leaf_img, body_img):
    mats = []
    for name, img, rough in (("M_Leaf", leaf_img, 0.82), ("M_Body", body_img, 0.75)):
        m, bsdf = _new_material(name)
        bsdf.inputs["Roughness"].default_value = rough
        bsdf.inputs["Metallic"].default_value = 0.0
        tex = m.node_tree.nodes.new("ShaderNodeTexImage")
        tex.image = img
        tex.location = (-400, 200)
        m.node_tree.links.new(tex.outputs["Color"], bsdf.inputs["Base Color"])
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
        self.groups = []

    def gi(self, name):
        if name not in self.groups:
            self.groups.append(name)
        return self.groups.index(name)

    def add(self, verts, faces, mat, uvs, weights):
        nv = []
        for co, w in zip(verts, weights):
            v = self.bm.verts.new(co)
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


def add_leaf(B, root, L, W, N, length, width, tile, cup, bend, droop, thick, weight_fn,
             rows=7, cols=4):
    """Hoja volumétrica: superficie superior + inferior + bordes (sólido cerrado)."""
    ss = [-1.0 + 2.0 * j / cols for j in range(cols + 1)]
    verts, uvs, wts = [], [], []
    T = [[0] * (cols + 1) for _ in range(rows + 1)]
    Bo = [[0] * (cols + 1) for _ in range(rows + 1)]
    for i in range(rows + 1):
        t = i / rows
        prof = math.sin(math.pi * (t ** 0.72)) if t < 1.0 else 0.0
        w = max(width * 0.5 * (0.10 + 0.90 * prof) if t < 1.0 else 0.0, 0.0015)
        for j, s in enumerate(ss):
            off = cup * w * abs(s) ** 1.6 - bend * length * t * t
            p = root + L * (t * length) + W * (s * w) + N * off
            p.z -= droop * length * t * t
            th = thick * (1.0 - 0.65 * s * s) * (1.0 - 0.7 * t) + 0.0012
            uv = tile_uv(tile, (s + 1) * 0.5, t)
            wt = weight_fn(t, p)
            T[i][j] = len(verts)
            verts.append(p + N * (th * 0.5))
            uvs.append(uv)
            wts.append(wt)
            Bo[i][j] = len(verts)
            verts.append(p - N * (th * 0.5))
            uvs.append(uv)
            wts.append(wt)
    faces = []
    for i in range(rows):
        for j in range(cols):
            faces.append([T[i][j], T[i][j + 1], T[i + 1][j + 1], T[i + 1][j]])
            faces.append([Bo[i][j], Bo[i + 1][j], Bo[i + 1][j + 1], Bo[i][j + 1]])
    for i in range(rows):
        faces.append([T[i][0], T[i + 1][0], Bo[i + 1][0], Bo[i][0]])
        faces.append([T[i][cols], Bo[i][cols], Bo[i + 1][cols], T[i + 1][cols]])
    for j in range(cols):
        faces.append([T[0][j], Bo[0][j], Bo[0][j + 1], T[0][j + 1]])
        faces.append([T[rows][j], T[rows][j + 1], Bo[rows][j + 1], Bo[rows][j]])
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
    v, f, u = ellipsoid((0, 0, 0.31), (0.105, 0.095, 0.15), 12, 8)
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


def cape_weights(p):
    w = {"cape": smoothstep(0.42, 0.16, p.z) * 0.85}
    for side, (S, E, _) in ARMS.items():
        d = dist_point_segment(p, S, E)
        wa = max(0.0, 1.0 - d / 0.075) * 0.75
        if wa > 0:
            w["upperarm." + side] = wa
    w["spine"] = max(0.0, 1.0 - sum(w.values()))
    return w


def build_cape(B, rng):
    # Base cónica (rellena huecos entre hojas)
    rings = [(0.475, 0.072), (0.40, 0.103), (0.29, 0.152), (0.15, 0.188)]
    S = 16
    verts, faces = [], []
    for z, r in rings:
        for j in range(S):
            a = 2 * math.pi * j / S
            verts.append(Vector((r * math.cos(a), r * math.sin(a), z)))
    for k in range(len(rings) - 1):
        for j in range(S):
            faces.append([k * S + j, (k + 1) * S + j, (k + 1) * S + (j + 1) % S, k * S + (j + 1) % S])
    verts, faces = make_shell(verts, faces, lambda v: Vector((v.x * 0.9, v.y * 0.9, v.z)))
    add_palette_part(B, verts, faces, None, "capeinner", cape_weights, hrange=(0.17, 0.48))

    def ring(count, z, r0, flare, length, width, tiles, phase, cup, bend, jitter=1.0):
        for i in range(count):
            phi = math.radians(-90.0 + phase + 360.0 * i / count + rng.uniform(-5, 5) * jitter)
            fl = math.radians(flare + rng.uniform(-4, 4))
            radial = Vector((math.cos(phi), math.sin(phi), 0.0))
            L = Vector((math.sin(fl) * radial.x, math.sin(fl) * radial.y, -math.cos(fl)))
            W = Vector((-math.sin(phi), math.cos(phi), 0.0))
            N = L.cross(W).normalized()                  # hacia fuera
            root = radial * r0 + Vector((0, 0, z))
            add_leaf(B, root, L, W, N,
                     length * rng.uniform(0.92, 1.08), width * rng.uniform(0.92, 1.08),
                     tiles[i % len(tiles)], cup, bend * rng.uniform(0.7, 1.3), 0.0, 0.010,
                     lambda t, p: cape_weights(p))

    # Anillo inferior: hojas largas salvia y crema que forman el borde del manto
    ring(10, 0.395, 0.088, 29, 0.300, 0.150, [1, 0, 3, 1, 3, 0, 1, 3, 0, 3], 18, -0.15, -0.10)
    # Anillo superior: hojas salvia más cortas tipo esclavina
    ring(8, 0.458, 0.080, 40, 0.165, 0.115, [3], 0, -0.12, -0.08)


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
        p, n = head_surface(0.021 * math.cos(th), -0.045 + 0.021 * math.sin(th))
        pts.append(p + n * 0.0015)
    verts, faces = tube(pts, lambda t: (0.0042, 0.0042), 6, Vector((0, -1, 0)))
    B.add(verts, faces, MAT_BODY, [pal_uv("mouth", 0.5)] * len(verts), [{"head": 1.0}] * len(verts))


def build_crown(B, rng):
    """Roseta de hojas de frailejón alrededor de la cabeza."""
    C = HEAD_C
    Y = Vector((0, 1, 0))
    layers = [
        # nombre, n, a_min, a_max, b(inclinación atrás), largo, ancho, raíz(fn), tiles, cup, bend
        ("nape", 7, -150, 150, 12, 0.16, 0.10,
         lambda u: C + Vector((0, 0.195, 0.0)) + u * 0.03, [2, 0, 1], 0.20, 0.0),
        ("rear", 9, -150, 150, 55, 0.24, 0.12,
         lambda u: C + Vector((0, 0.10, 0.0)) + u * 0.05, [2, 0, 2, 1], 0.25, 0.10),
        ("back", 13, -118, 118, 36, 0.31, 0.135,
         lambda u: C + Vector((0, 0.05, 0.0)) + u * 0.05, [0, 2, 0, 1], 0.28, 0.12),
        ("mid", 11, -106, 106, 16, 0.27, 0.12,
         lambda u: C + Vector((0, 0.0, 0.0)) + u * 0.07, [1, 0, 2, 0], 0.28, 0.11),
        ("front", 7, -72, 72, -14, 0.19, 0.095,
         lambda u: C + Vector((0, -0.075, 0.085)) + u * 0.055, [1, 0, 1], 0.24, 0.08),
    ]
    for name, count, amin, amax, b, length, width, rootfn, tiles, cup, bend in layers:
        for i in range(count):
            a = math.radians(amin + (amax - amin) * i / (count - 1) + rng.uniform(-4, 4))
            bb = math.radians(b + rng.uniform(-5, 5))
            u = Vector((math.sin(a), 0.0, math.cos(a)))
            L = (u * math.cos(bb) + Y * math.sin(bb)).normalized()
            W = Vector((math.cos(a), 0.0, -math.sin(a)))
            N = W.cross(L).normalized()
            q = Quaternion(L, math.radians(rng.uniform(-9, 9)))
            W, N = q @ W, q @ N
            if name in ("rear", "nape"):
                group = "leaf_back"
            elif math.degrees(a) > 38:
                group = "leaf.L"
            elif math.degrees(a) < -38:
                group = "leaf.R"
            else:
                group = "leaf_top"

            def wfn(t, p, group=group):
                wl = min(1.0, t ** 1.3) * 0.9
                return {group: wl, "head": 1.0 - wl}

            add_leaf(B, rootfn(u), L, W, N,
                     length * rng.uniform(0.88, 1.10), width * 1.25 * rng.uniform(0.90, 1.10),
                     tiles[i % len(tiles)], cup * rng.uniform(0.8, 1.2), bend * rng.uniform(0.7, 1.4),
                     0.06 * abs(math.sin(a)), 0.011, wfn,
                     rows=5 if name == "nape" else 7)


# ----------------------------------------------------------------------------
# Ensamblado
# ----------------------------------------------------------------------------


def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    s.unit_settings.system = "METRIC"
    s.render.fps = 24


def build():
    reset_scene()
    rng = random.Random(SEED)
    leaf_img, body_img = make_textures()
    mats = make_materials(leaf_img, body_img)

    B = Builder()
    build_body(B)
    build_cape(B, rng)
    build_scarf_ring(B)
    bvh = B.bvh()
    build_scarf_tail(B, bvh)
    build_emblem(B, bvh)
    build_head(B)
    build_crown(B, rng)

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

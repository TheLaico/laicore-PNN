"""
frailejon_clipcheck.py — Medición de clipping brazo/manto
==========================================================
Para cada animación y cada fotograma evalúa la malla deformada y cuenta los
vértices de antebrazos/manos que quedan DENTRO de alguna pieza cerrada del manto
(cada hoja y la base cónica), con prueba de paridad de rayos por pieza.

Escribe exports/clipping.json.  Uso:
    blender -b --factory-startup -P frailejon_clipcheck.py
"""
import json
import os
import sys

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import bpy
from mathutils import Vector
from mathutils.bvhtree import BVHTree

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
BLEND = os.path.join(ROOT, "blender", "frailejon.blend")
OUT = os.path.join(ROOT, "exports", "clipping.json")

ARM_GROUPS = {"upperarm.L", "upperarm.R", "forearm.L", "forearm.R"}
HEAD_GROUPS = {"head", "eyes", "leaf_top", "leaf.L", "leaf.R", "leaf_back"}
TOL = 0.0015   # penetraciones menores de 1,5 mm no se ven


def weight(obj, v, names):
    return sum(g.weight for g in v.groups if obj.vertex_groups[g.group].name in names)


def classify(obj):
    me = obj.data
    uv = me.uv_layers.active.data
    leaf_v, body_v = set(), set()
    for p in me.polygons:
        if p.material_index == 0:
            leaf_v.update(p.vertices)
        elif p.material_index == 1:
            body_v.update(p.vertices)
    cape_leaf_v = {i for i in leaf_v if weight(obj, me.vertices[i], HEAD_GROUPS) < 1e-3}
    # Solo antebrazo + mano: el hombro nace bajo el poncho a propósito (oculto).
    arm_v = sorted(i for i in body_v
                   if weight(obj, me.vertices[i], ARM_GROUPS) > 0.9
                   and weight(obj, me.vertices[i], {"forearm.L", "forearm.R"}) > 0.5)
    cape_polys = []
    for p in me.polygons:
        if p.material_index == 0 and all(v in cape_leaf_v for v in p.vertices):
            cape_polys.append(p.index)
        elif p.material_index == 1:
            u, vv = uv[p.loop_start].uv           # celda "capeinner" de la paleta
            if abs(u - 0.125) < 0.01 and 0.25 <= vv <= 0.5:
                cape_polys.append(p.index)
    return arm_v, cape_polys


def islands(obj, polys):
    """Agrupa las caras del manto en piezas cerradas (cada hoja, la base cónica)."""
    me = obj.data
    parent = {}

    def find(a):
        while parent.setdefault(a, a) != a:
            parent[a] = parent[parent[a]]
            a = parent[a]
        return a

    for pi in polys:
        vs = me.polygons[pi].vertices
        for v in vs[1:]:
            parent[find(v)] = find(vs[0])
    groups = {}
    for pi in polys:
        groups.setdefault(find(me.polygons[pi].vertices[0]), []).append(pi)
    return list(groups.values())


RAY_DIRS = (Vector((0.31, 0.43, 0.85)).normalized(), Vector((-0.6, 0.2, -0.77)).normalized(),
            Vector((0.82, -0.51, 0.25)).normalized())


def inside_closed(bvh, p):
    """Paridad de cruces de rayo (mayoría de 3 direcciones) contra una pieza cerrada."""
    votes = 0
    for d in RAY_DIRS:
        o, hits = p.copy(), 0
        for _ in range(16):
            loc, _, _, dist = bvh.ray_cast(o, d, 1.0)
            if loc is None:
                break
            hits += 1
            o = loc + d * 1e-5
        votes += hits % 2
    return votes >= 2


def count_inside(obj, arm_v, pieces):
    dg = bpy.context.evaluated_depsgraph_get()
    ev = obj.evaluated_get(dg)
    m = ev.to_mesh()
    co = [v.co.copy() for v in m.vertices]
    bvhs = []
    for piece in pieces:
        pv = [list(m.polygons[i].vertices) for i in piece]
        pts = [co[v] for f in pv for v in f]
        lo = Vector((min(p.x for p in pts), min(p.y for p in pts), min(p.z for p in pts)))
        hi = Vector((max(p.x for p in pts), max(p.y for p in pts), max(p.z for p in pts)))
        bvhs.append((lo, hi, BVHTree.FromPolygons(co, pv)))
    n = 0
    deepest = 0.0
    for i in arm_v:
        p = co[i]
        for lo, hi, bvh in bvhs:
            if not (lo.x <= p.x <= hi.x and lo.y <= p.y <= hi.y and lo.z <= p.z <= hi.z):
                continue
            if inside_closed(bvh, p):
                depth = bvh.find_nearest(p)[3]
                if depth > TOL:
                    n += 1
                    deepest = max(deepest, depth)
                    break
    ev.to_mesh_clear()
    return n, deepest


STALK_R = 0.0075   # radio del tallo en la base (en la punta 5 mm)


def stalk_rings(obj):
    """{id_anillo: [vértices]} y si el anillo en reposo queda dentro de la capucha."""
    import frailejon_model as fm
    me = obj.data
    attr = me.attributes.get("stalk_ring")
    if attr is None:
        return {}, {}
    rings = {}
    for i, a in enumerate(attr.data):
        if a.value:
            rings.setdefault(a.value, []).append(i)
    hidden = {}
    for rid, vs in rings.items():
        c = sum((me.vertices[i].co for i in vs), Vector()) / len(vs)
        hidden[rid] = fm.inside_hood(c)
    return rings, hidden


def crown_leaf_polys(obj):
    me = obj.data
    return [p.index for p in me.polygons if p.material_index == 0
            and all(weight(obj, me.vertices[v], HEAD_GROUPS) > 1e-3 for v in p.vertices)]


def stalk_check(obj, rings, hidden, leaf_polys):
    """Cruces del eje del tallo con hojas de la corona y holgura mínima (m)."""
    dg = bpy.context.evaluated_depsgraph_get()
    ev = obj.evaluated_get(dg)
    m = ev.to_mesh()
    co = [v.co.copy() for v in m.vertices]
    bvh = BVHTree.FromPolygons(co, [list(m.polygons[i].vertices) for i in leaf_polys])
    crossings, touching, clearance = 0, 0, 1.0
    for base in (1, 101):
        ids = sorted(r for r in rings if base <= r < base + 100)
        prev = None
        for rid in ids:
            if hidden[rid]:
                prev = None
                continue
            c = sum((co[i] for i in rings[rid]), Vector()) / len(rings[rid])
            d = bvh.find_nearest(c)[3]
            if d is not None:
                clearance = min(clearance, d)
                if d < STALK_R:
                    touching += 1
            if prev is not None:
                seg = c - prev
                if bvh.ray_cast(prev, seg.normalized(), seg.length)[0] is not None:
                    crossings += 1
            prev = c
    ev.to_mesh_clear()
    return crossings, touching, clearance


def main():
    bpy.ops.wm.open_mainfile(filepath=BLEND)
    obj = bpy.data.objects["Frailejon"]
    arm = bpy.data.objects["Rig_Frailejon"]
    arm_v, cape_polys = classify(obj)
    pieces = islands(obj, cape_polys)
    ad = arm.animation_data
    for tr in ad.nla_tracks:
        tr.mute = True
    rings, hidden = stalk_rings(obj)
    leaf_polys = crown_leaf_polys(obj)
    result = {"arm_vertices": len(arm_v), "cape_pieces": len(pieces), "tolerance_m": TOL,
              "stalk_rings": len(rings), "actions": {}}
    for act in bpy.data.actions:
        ad.action = act
        try:
            if ad.action_slot is None and act.slots:
                ad.action_slot = act.slots[0]
        except AttributeError:
            pass
        f0, f1 = (int(x) for x in act.frame_range)
        frames = {}
        st_cross, st_touch, st_clear = 0, 0, 1.0
        for f in range(f0, f1 + 1):
            bpy.context.scene.frame_set(f)
            n, deep = count_inside(obj, arm_v, pieces)
            frames[f] = (n, round(deep * 1000, 1))
            if rings:
                c, t, cl = stalk_check(obj, rings, hidden, leaf_polys)
                st_cross += c
                st_touch += t
                st_clear = min(st_clear, cl)
        worst = max(frames.items(), key=lambda kv: kv[1][0])
        result["actions"][act.name] = {
            "max_vertices_inside": worst[1][0],
            "worst_frame": worst[0],
            "max_depth_mm": max(v[1] for v in frames.values()),
            "frames_with_clipping": sum(1 for v in frames.values() if v[0] > 0),
            "frames": f1 - f0 + 1,
            "stalk_leaf_crossings": st_cross,
            "stalk_rings_touching_leaf": st_touch,
            "stalk_min_clearance_mm": round(st_clear * 1000, 1),
        }
    ad.action = None
    with open(OUT, "w", encoding="utf-8") as fh:
        json.dump(result, fh, indent=2, ensure_ascii=False)
    print("FRAILEJON_CLIP " + json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()

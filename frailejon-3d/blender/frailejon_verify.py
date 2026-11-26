"""
frailejon_verify.py — Verifica exports/frailejon.glb
=====================================================
* Lee el contenedor GLB directamente (JSON + BIN) y calcula los datos que
  verá la GPU: vértices, triángulos, materiales, texturas, huesos, animaciones.
* Reimporta el GLB con el importador glTF de Blender para confirmar que abre.
* Escribe exports/metrics.json.

Uso:
    blender -b --factory-startup -P frailejon_verify.py
"""
import json
import os
import struct
import sys

import bpy

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
GLB = os.path.join(ROOT, "exports", "frailejon.glb")
OUT = os.path.join(ROOT, "exports", "metrics.json")


def read_glb(path):
    with open(path, "rb") as fh:
        data = fh.read()
    magic, version, length = struct.unpack_from("<III", data, 0)
    assert magic == 0x46546C67, "No es un GLB"
    off, js, binchunk = 12, None, None
    while off < length:
        clen, ctype = struct.unpack_from("<II", data, off)
        chunk = data[off + 8: off + 8 + clen]
        if ctype == 0x4E4F534A:
            js = json.loads(chunk.decode("utf-8"))
        elif ctype == 0x004E4942:
            binchunk = chunk
        off += 8 + clen
    return version, js, binchunk


def png_size(blob):
    if blob[:8] == b"\x89PNG\r\n\x1a\n":
        return struct.unpack(">II", blob[16:24])
    return None


def main():
    version, g, binchunk = read_glb(GLB)
    acc = g["accessors"]
    gpu_verts = gpu_tris = 0
    prims = []
    for mesh in g.get("meshes", []):
        for p in mesh["primitives"]:
            nv = acc[p["attributes"]["POSITION"]]["count"]
            nt = acc[p["indices"]]["count"] // 3
            gpu_verts += nv
            gpu_tris += nt
            prims.append({"material": g["materials"][p["material"]]["name"], "vertices": nv,
                          "triangles": nt, "attributes": sorted(p["attributes"].keys())})
    images = []
    for img in g.get("images", []):
        bv = g["bufferViews"][img["bufferView"]]
        blob = binchunk[bv.get("byteOffset", 0): bv.get("byteOffset", 0) + bv["byteLength"]]
        images.append({"name": img.get("name"), "mime": img.get("mimeType"),
                       "size": png_size(blob), "bytes": bv["byteLength"]})
    anims = []
    for a in g.get("animations", []):
        tmax = 0.0
        for s in a["samplers"]:
            tmax = max(tmax, max(acc[s["input"]].get("max", [0])))
        anims.append({"name": a["name"], "channels": len(a["channels"]), "duration_s": round(tmax, 3)})
    skins = g.get("skins", [])
    metrics = {
        "file": os.path.relpath(GLB, ROOT),
        "file_bytes": os.path.getsize(GLB),
        "file_mb": round(os.path.getsize(GLB) / (1024 * 1024), 3),
        "gltf_version": g["asset"].get("version"),
        "generator": g["asset"].get("generator"),
        "extensions_used": g.get("extensionsUsed", []),
        "gpu_vertices": gpu_verts,
        "triangles": gpu_tris,
        "primitives": prims,
        "materials": [m["name"] for m in g.get("materials", [])],
        "images": images,
        "joints": len(skins[0]["joints"]) if skins else 0,
        "joint_names": [g["nodes"][j]["name"] for j in skins[0]["joints"]] if skins else [],
        "animations": anims,
    }

    # Reimportación en Blender
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=GLB)
    meshes = [o for o in bpy.context.scene.objects if o.type == "MESH"]
    arms = [o for o in bpy.context.scene.objects if o.type == "ARMATURE"]
    tris = 0
    for o in meshes:
        o.data.calc_loop_triangles()
        tris += len(o.data.loop_triangles)
    metrics["blender_reimport"] = {
        "ok": bool(meshes and arms),
        "mesh_objects": len(meshes),
        "armatures": len(arms),
        "triangles": tris,
        "actions": sorted(a.name for a in bpy.data.actions),
        "dimensions_m": [round(x, 3) for x in meshes[0].dimensions] if meshes else None,
    }
    with open(OUT, "w", encoding="utf-8") as fh:
        json.dump(metrics, fh, indent=2, ensure_ascii=False)
    print("FRAILEJON_VERIFY " + json.dumps(metrics, ensure_ascii=False))
    ok = (metrics["blender_reimport"]["ok"] and len(anims) == 4 and gpu_tris <= 25000
          and metrics["file_mb"] < 5 and len(metrics["materials"]) <= 5)
    print("FRAILEJON_VERIFY_RESULT", "OK" if ok else "FALLA")
    sys.stdout.flush()


if __name__ == "__main__":
    main()

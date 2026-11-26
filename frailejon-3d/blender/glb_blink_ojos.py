"""
Deja el clip «Blink» del GLB solo con la escala del hueso «eyes».

El exportador de Blender hornea todos los huesos en cada acción, así que «Blink» también fija la pose del
cuerpo y no se puede mezclar encima de «Idle», «Thinking» o «Greeting». Con este ajuste la app reproduce
el parpadeo en capa (después de la animación base) y solo se cierran los ojos.

Es Python puro (no necesita Blender) e idempotente. frailejon_rig.py lo llama al exportar; también se puede
correr a mano:

    python frailejon-3d/blender/glb_blink_ojos.py [ruta/al/frailejon.glb]
"""
import json
import os
import struct
import sys

CLIP = "Blink"
HUESO = "eyes"
CANAL = "scale"


def ajustar(ruta):
    datos = open(ruta, "rb").read()
    magia, version, _ = struct.unpack("<III", datos[:12])
    assert magia == 0x46546C67, "no es un GLB"
    largo_json, tipo = struct.unpack("<II", datos[12:20])
    assert tipo == 0x4E4F534A, "el primer bloque no es JSON"
    gltf = json.loads(datos[20:20 + largo_json])
    resto = datos[20 + largo_json:]   # bloque BIN (con su cabecera), sin cambios

    nodos = gltf["nodes"]
    cambiado = False
    for anim in gltf.get("animations", []):
        if anim.get("name") != CLIP:
            continue
        quedan = [c for c in anim["channels"]
                  if nodos[c["target"]["node"]].get("name") == HUESO and c["target"]["path"] == CANAL]
        if not quedan:
            raise SystemExit(f"[blink] «{CLIP}» no tiene la escala de «{HUESO}»")
        if len(quedan) == len(anim["channels"]):
            print(f"[blink] {os.path.basename(ruta)}: «{CLIP}» ya anima solo {HUESO}.{CANAL}")
            return
        # Renumera los samplers que siguen en uso (los demás se descartan).
        usados = sorted({c["sampler"] for c in quedan})
        nuevo = {viejo: i for i, viejo in enumerate(usados)}
        anim["samplers"] = [anim["samplers"][i] for i in usados]
        for c in quedan:
            c["sampler"] = nuevo[c["sampler"]]
        print(f"[blink] «{CLIP}»: {len(anim['channels'])} canales -> {len(quedan)} ({HUESO}.{CANAL})")
        anim["channels"] = quedan
        cambiado = True
    if not cambiado:
        raise SystemExit(f"[blink] no se encontró el clip «{CLIP}»")

    js = json.dumps(gltf, separators=(",", ":")).encode("utf-8")
    js += b" " * ((4 - len(js) % 4) % 4)    # el bloque JSON se rellena con espacios hasta múltiplo de 4
    total = 12 + 8 + len(js) + len(resto)
    with open(ruta, "wb") as f:
        f.write(struct.pack("<III", magia, version, total))
        f.write(struct.pack("<II", len(js), 0x4E4F534A))
        f.write(js)
        f.write(resto)


if __name__ == "__main__":
    raiz = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    ajustar(sys.argv[1] if len(sys.argv) > 1 else os.path.join(raiz, "exports", "frailejon.glb"))

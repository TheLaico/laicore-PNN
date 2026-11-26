"""
frailejon_rig.py — Rig sencillo, animaciones y exportación GLB del Frailejón IA
=============================================================================
1. Construye el modelo (frailejon_model.build()).
2. Crea un esqueleto ligero (17 huesos) y skinning por grupos de vértices.
3. Genera 4 acciones horneadas por muestreo: Idle, Blink, Greeting, Thinking.
4. Guarda blender/frailejon.blend y exporta exports/frailejon.glb (glTF 2.0).

Uso:
    blender -b --factory-startup -P frailejon_rig.py
"""
import bpy
import math
import os
import sys

from mathutils import Vector, Quaternion

sys.dont_write_bytecode = True
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import frailejon_model as fm  # noqa: E402

ROOT = fm.ROOT
BLEND_PATH = os.path.join(ROOT, "blender", "frailejon.blend")
GLB_PATH = os.path.join(ROOT, "exports", "frailejon.glb")
FPS = 24

HC = fm.HEAD_C
AL, AR = fm.ARMS["L"], fm.ARMS["R"]


def _hand_tip(arm):
    S, E, W = arm
    return W + (W - E).normalized() * 0.03


# nombre, cabeza, cola, padre
BONES = [
    ("root", (0, 0, 0), (0, 0, 0.08), None),
    ("spine", (0, 0, 0.17), (0, 0, 0.44), "root"),
    ("head", (0, 0, 0.46), (0, 0, 0.80), "spine"),
    ("eyes", (0, -0.13, HC.z + 0.002), (0, -0.13, HC.z + 0.07), "head"),
    ("leaf_top", (0, 0.02, 0.72), (0, 0.02, 0.98), "head"),
    ("leaf.L", (0.06, 0.02, 0.66), (0.34, 0.04, 0.72), "head"),
    ("leaf.R", (-0.06, 0.02, 0.66), (-0.34, 0.04, 0.72), "head"),
    ("leaf_back", (0, 0.06, 0.68), (0, 0.32, 0.68), "head"),
    ("cape", (0, 0, 0.42), (0, 0, 0.16), "spine"),
    ("upperarm.L", AL[0], AL[1], "spine"),
    ("forearm.L", AL[1], _hand_tip(AL), "upperarm.L"),
    ("upperarm.R", AR[0], AR[1], "spine"),
    ("forearm.R", AR[1], _hand_tip(AR), "upperarm.R"),
    ("leg.L", (fm.LEG_X, 0, 0.21), (fm.LEG_X, 0, 0.03), "root"),
    ("leg.R", (-fm.LEG_X, 0, 0.21), (-fm.LEG_X, 0, 0.03), "root"),
]
PARENT = {b[0]: b[3] for b in BONES}

# ----------------------------------------------------------------------------
# Esqueleto
# ----------------------------------------------------------------------------


def build_armature(mesh_obj):
    data = bpy.data.armatures.new("Rig_Frailejon")
    arm = bpy.data.objects.new("Rig_Frailejon", data)
    bpy.context.scene.collection.objects.link(arm)
    bpy.context.view_layer.objects.active = arm
    arm.select_set(True)
    bpy.ops.object.mode_set(mode="EDIT")
    for name, h, t, parent in BONES:
        eb = data.edit_bones.new(name)
        eb.head = Vector(h)
        eb.tail = Vector(t)
        eb.roll = 0.0
        eb.use_deform = name != "root"
        if parent:
            eb.parent = data.edit_bones[parent]
            eb.use_connect = False
    bpy.ops.object.mode_set(mode="OBJECT")
    data.display_type = "STICK"
    arm.show_in_front = True

    mesh_obj.parent = arm
    mod = mesh_obj.modifiers.new("Armature", "ARMATURE")
    mod.object = arm
    for pb in arm.pose.bones:
        pb.rotation_mode = "QUATERNION"
    return arm


# ----------------------------------------------------------------------------
# Pose a partir de rotaciones expresadas en el espacio del armature
# ----------------------------------------------------------------------------


def rot(axis, deg):
    ax = {"X": (1, 0, 0), "Y": (0, 1, 0), "Z": (0, 0, 1)}[axis]
    return Quaternion(ax, math.radians(deg))


def ss(e0, e1, x):
    return fm.smoothstep(e0, e1, x)


def apply_pose(arm, spec):
    """spec[bone] = {'D': Quaternion (delta en ejes del armature),
                     'aim': Vector (dirección deseada en espacio armature),
                     'aim_w': peso del aim, 'loc': (...), 'scale': (...)}"""
    totals = {}
    for name, _, _, parent in BONES:
        pb = arm.pose.bones[name]
        bone = pb.bone
        Mq = bone.matrix_local.to_quaternion()
        ptot = totals[parent] if parent else Quaternion()
        s = spec.get(name, {})
        D = Quaternion()
        if "aim" in s:
            rest_dir = (bone.tail_local - bone.head_local).normalized()
            target = ptot.inverted() @ Vector(s["aim"]).normalized()
            D = Quaternion().slerp(rest_dir.rotation_difference(target), s.get("aim_w", 1.0))
        if "D" in s:
            D = s["D"] @ D
        totals[name] = ptot @ D
        pb.rotation_quaternion = Mq.inverted() @ D @ Mq
        pb.location = s.get("loc", (0, 0, 0))
        pb.scale = s.get("scale", (1, 1, 1))


def reset_pose(arm):
    for pb in arm.pose.bones:
        pb.rotation_quaternion = Quaternion()
        pb.location = (0, 0, 0)
        pb.scale = (1, 1, 1)


# ----------------------------------------------------------------------------
# Definición de las animaciones (funciones de pose por fotograma)
# ----------------------------------------------------------------------------

IDLE_LEN, BLINK_LEN, GREET_LEN, THINK_LEN = 72, 12, 60, 72


def pose_idle(f):
    ph = 2 * math.pi * f / IDLE_LEN
    s = math.sin
    br = s(ph)
    return {
        "spine": {"D": rot("X", 1.0 * s(ph)), "scale": (1 + 0.012 * br, 1 + 0.006 * br, 1 + 0.012 * br)},
        "head": {"D": rot("Y", 1.8 * s(ph + 0.9)) @ rot("X", 1.2 * s(2 * ph + 0.3))},
        "leaf_top": {"D": rot("X", 2.5 * s(ph + 1.6))},
        "leaf.L": {"D": rot("Y", -3.0 * s(ph + 0.4))},
        "leaf.R": {"D": rot("Y", 3.0 * s(ph + 1.1))},
        "leaf_back": {"D": rot("X", 2.5 * s(ph + 2.0))},
        "cape": {"D": rot("X", -1.5 * s(ph + 1.0))},
        "upperarm.L": {"D": rot("Y", -2.5 * s(ph + 0.5))},
        "upperarm.R": {"D": rot("Y", 2.5 * s(ph + 0.5))},
    }


BLINK_CURVE = [(0, 1.0), (1, 0.85), (2, 0.45), (3, 0.12), (4, 0.06), (5, 0.08),
               (6, 0.3), (7, 0.6), (8, 0.85), (9, 0.97), (10, 1.0), (12, 1.0)]


def _interp(curve, f):
    for (f0, v0), (f1, v1) in zip(curve, curve[1:]):
        if f0 <= f <= f1:
            return v0 + (v1 - v0) * (f - f0) / (f1 - f0)
    return curve[-1][1]


def pose_blink(f):
    return {"eyes": {"scale": (1.0, _interp(BLINK_CURVE, f), 1.0)}}


GREET_UP_DIR = Vector((0.75, -0.55, 0.37))   # brazo hacia fuera y al frente, delante de las hojas


def pose_greeting(f):
    up = ss(0, 12, f) * (1 - ss(48, 60, f))
    fade = ss(12, 16, f) * (1 - ss(44, 48, f))
    wave = math.sin(2 * math.pi * (f - 12) / 12) * fade
    bounce = math.sin(2 * math.pi * f / 12) * up
    return {
        "spine": {"D": rot("Y", -3.0 * up)},
        "head": {"D": rot("Y", 7.0 * up) @ rot("X", -3.0 * up)},
        "eyes": {"scale": (1.0, 1.0 - 0.3 * up, 1.0)},       # ojos "sonrientes"
        "upperarm.L": {"aim": GREET_UP_DIR, "aim_w": up},
        "forearm.L": {"D": rot("Y", -55.0 * up + 22.0 * wave)},   # codo doblado, mano arriba
        "upperarm.R": {"D": rot("Y", 4.0 * up)},
        "leaf_top": {"D": rot("X", 4.0 * bounce)},
        "leaf.L": {"D": rot("Y", -4.0 * bounce)},
        "leaf.R": {"D": rot("Y", 4.0 * bounce)},
        "cape": {"D": rot("X", -2.0 * up)},
    }


THINK_ELBOW = Vector((-0.105, -0.095, 0.36))
THINK_CHIN = Vector((-0.03, -0.15, 0.47))


def pose_thinking(f):
    k = ss(0, 14, f) * (1 - ss(58, 72, f))
    sway = math.sin(2 * math.pi * f / 36) * k
    S = AR[0]
    return {
        "spine": {"D": rot("X", 3.0 * k) @ rot("Y", 2.0 * k)},
        "head": {"D": rot("Y", -9.0 * k + 2.0 * sway) @ rot("X", -5.0 * k)},
        "eyes": {"scale": (1.0, 1.0 - 0.12 * k, 1.0)},
        "upperarm.R": {"aim": THINK_ELBOW - S, "aim_w": k},
        "forearm.R": {"aim": THINK_CHIN - THINK_ELBOW, "aim_w": k},
        "upperarm.L": {"D": rot("Y", -4.0 * k)},
        "leaf_top": {"D": rot("X", -4.0 * k + 1.5 * sway)},
        "leaf.L": {"D": rot("Y", -3.0 * k)},
        "leaf.R": {"D": rot("Y", 3.0 * k)},
    }


ANIMS = [
    # nombre, duración (fotogramas), función, paso de muestreo
    ("Idle", IDLE_LEN, pose_idle, 2),
    ("Blink", BLINK_LEN, pose_blink, 1),
    ("Greeting", GREET_LEN, pose_greeting, 2),
    ("Thinking", THINK_LEN, pose_thinking, 2),
]


def bake_action(arm, name, length, fn, step):
    act = bpy.data.actions.new(name)
    act.use_fake_user = True
    ad = arm.animation_data or arm.animation_data_create()
    ad.action = act
    frames = list(range(0, length + 1, step))
    if frames[-1] != length:
        frames.append(length)
    last = {}
    for f in frames:
        reset_pose(arm)
        apply_pose(arm, fn(f))
        for pb in arm.pose.bones:
            q = pb.rotation_quaternion.copy()
            if pb.name in last and last[pb.name].dot(q) < 0:   # continuidad del cuaternión
                q.negate()
                pb.rotation_quaternion = q
            last[pb.name] = q
            for path in ("location", "rotation_quaternion", "scale"):
                pb.keyframe_insert(path, frame=f, group=pb.name)
    # Una pista NLA por acción (el exportador glTF las exporta por separado)
    track = ad.nla_tracks.new()
    track.name = name
    strip = track.strips.new(name, 0, act)
    strip.name = name
    track.mute = True        # no se mezclan en el viewport; el exportador ignora el mute de pista
    ad.action = None
    reset_pose(arm)
    return act


def export_glb(mesh_obj, arm):
    os.makedirs(os.path.dirname(GLB_PATH), exist_ok=True)
    bpy.ops.object.select_all(action="DESELECT")
    mesh_obj.select_set(True)
    arm.select_set(True)
    bpy.context.view_layer.objects.active = arm
    kwargs = dict(
        filepath=GLB_PATH,
        export_format="GLB",
        use_selection=True,
        export_yup=True,
        export_apply=False,
        export_texcoords=True,
        export_normals=True,
        export_tangents=False,
        export_materials="EXPORT",
        export_image_format="AUTO",
        export_skins=True,
        export_animations=True,
        export_animation_mode="ACTIONS",
        export_force_sampling=True,
        export_optimize_animation_size=True,
        export_reset_pose_bones=True,
        export_cameras=False,
        export_lights=False,
        export_extras=False,
        export_draco_mesh_compression_enable=False,
    )
    try:
        bpy.ops.export_scene.gltf(**kwargs)
    except TypeError as exc:
        print("Opción no soportada, exportando con opciones mínimas:", exc)
        bpy.ops.export_scene.gltf(filepath=GLB_PATH, export_format="GLB", use_selection=True,
                                  export_animation_mode="ACTIONS")


def main():
    mesh_obj = fm.build()
    arm = build_armature(mesh_obj)
    scene = bpy.context.scene
    scene.render.fps = FPS
    scene.frame_start = 0
    scene.frame_end = IDLE_LEN
    for name, length, fn, step in ANIMS:
        bake_action(arm, name, length, fn, step)
    scene.frame_set(0)

    os.makedirs(os.path.dirname(BLEND_PATH), exist_ok=True)
    bpy.context.preferences.filepaths.save_version = 0   # sin copias .blend1
    bpy.ops.wm.save_as_mainfile(filepath=BLEND_PATH, compress=True, relative_remap=True)
    try:
        bpy.ops.file.make_paths_relative()
        bpy.ops.wm.save_mainfile(compress=True)
    except Exception as exc:
        print("No se pudieron relativizar rutas:", exc)
    export_glb(mesh_obj, arm)
    st = fm.stats(mesh_obj)
    print("FRAILEJON_RIG", st, "bones:", len(arm.data.bones),
          "actions:", [a.name for a in bpy.data.actions],
          "glb_bytes:", os.path.getsize(GLB_PATH))


if __name__ == "__main__":
    main()

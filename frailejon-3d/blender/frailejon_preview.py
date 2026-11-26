"""
frailejon_preview.py — Renders de previsualización del Frailejón IA
====================================================================
Abre blender/frailejon.blend, monta un estudio sencillo (cámara, 3 luces
direccionales cálidas/frías, fondo nocturno del páramo) y renderiza:

    previews/front.png, side.png, back.png        (pose de reposo)
    previews/three_quarter.png                    (vista 3/4)
    previews/greeting.png, thinking.png           (poses clave de animación)

El estudio no forma parte del GLB (la exportación usa solo la selección).

Uso:
    blender -b --factory-startup -P frailejon_preview.py
"""
import math
import os

import bpy

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
BLEND = os.path.join(ROOT, "blender", "frailejon.blend")
OUT = os.path.join(ROOT, "previews")
RES = 1024


def set_engine(scene):
    for eng in ("BLENDER_EEVEE", "BLENDER_EEVEE_NEXT"):
        try:
            scene.render.engine = eng
            break
        except TypeError:
            continue
    try:
        scene.eevee.taa_render_samples = 64
    except Exception:
        pass


def setup_studio(scene):
    world = bpy.data.worlds.new("PreviewWorld")
    scene.world = world
    if bpy.app.version < (5, 0, 0):
        world.use_nodes = True
    bg = world.node_tree.nodes.get("Background")
    bg.inputs[0].default_value = (0.045, 0.06, 0.09, 1.0)
    bg.inputs[1].default_value = 1.0

    col = bpy.data.collections.new("Preview_Studio")
    scene.collection.children.link(col)

    rig = bpy.data.objects.new("LightRig", None)
    col.objects.link(rig)

    def sun(name, energy, color, rx, rz, angle=8):
        ld = bpy.data.lights.new(name, "SUN")
        ld.energy = energy
        ld.color = color
        ld.angle = math.radians(angle)
        ob = bpy.data.objects.new(name, ld)
        ob.rotation_euler = (math.radians(rx), 0.0, math.radians(rz))
        ob.parent = rig
        col.objects.link(ob)

    sun("Key", 3.2, (1.0, 0.88, 0.70), 50, -32)       # cálida, frontal-izquierda
    sun("Rim", 5.0, (1.0, 0.82, 0.52), -58, 28, 4)    # contraluz dorado
    sun("Fill", 0.9, (0.62, 0.72, 0.95), 70, 65, 20)  # relleno frío del páramo

    # Disco de suelo
    bpy.ops.mesh.primitive_circle_add(vertices=48, radius=0.55, fill_type="NGON", location=(0, 0, 0))
    ground = bpy.context.active_object
    ground.name = "Preview_Ground"
    for c in ground.users_collection:
        c.objects.unlink(ground)
    col.objects.link(ground)
    gm = bpy.data.materials.new("M_PreviewGround")
    if bpy.app.version < (5, 0, 0):
        gm.use_nodes = True
    p = gm.node_tree.nodes.get("Principled BSDF")
    p.inputs["Base Color"].default_value = (0.05, 0.06, 0.055, 1.0)
    p.inputs["Roughness"].default_value = 0.9
    ground.data.materials.append(gm)

    cam_data = bpy.data.cameras.new("PreviewCam")
    cam_data.lens = 85
    cam = bpy.data.objects.new("PreviewCam", cam_data)
    col.objects.link(cam)
    scene.camera = cam
    return rig, cam


def place_camera(cam, rig, yaw_deg, dist=3.35, height=0.85, target_z=0.56):
    yaw = math.radians(yaw_deg)
    # yaw 0 = frente (cámara en -Y). Positivo = gira hacia el lado izquierdo del personaje (+X)
    x, y = dist * math.sin(yaw), -dist * math.cos(yaw)
    cam.location = (x, y, height)
    pitch = math.atan2(height - target_z, dist)
    cam.rotation_euler = (math.radians(90) - pitch, 0.0, yaw)
    rig.rotation_euler = (0.0, 0.0, yaw)


def set_pose(arm, action_name=None, frame=0):
    ad = arm.animation_data
    if ad:
        for tr in ad.nla_tracks:
            tr.mute = True
        ad.action = None
    for pb in arm.pose.bones:
        pb.location = (0, 0, 0)
        pb.rotation_quaternion = (1, 0, 0, 0)
        pb.scale = (1, 1, 1)
    if action_name:
        act = bpy.data.actions[action_name]
        ad = arm.animation_data or arm.animation_data_create()
        ad.action = act
        try:
            if act.slots and ad.action_slot is None:
                ad.action_slot = act.slots[0]
        except AttributeError:
            pass
    bpy.context.scene.frame_set(frame)
    bpy.context.view_layer.update()


def render(scene, name):
    scene.render.filepath = os.path.join(OUT, name + ".png")
    bpy.ops.render.render(write_still=True)
    print("PREVIEW", scene.render.filepath)


def comparison_sheet():
    """previews/comparison_v1_v2.png: columna izquierda = v1 (backup), derecha = actual."""
    import numpy as np
    old_dir = os.path.join(ROOT, "backups", "v1_petalos", "previews")
    if not os.path.isdir(old_dir):
        return
    rows = []
    for name in ("front", "side", "back"):
        pair = []
        for d in (old_dir, OUT):
            img = bpy.data.images.load(os.path.join(d, name + ".png"), check_existing=False)
            w, h = img.size
            a = np.array(img.pixels[:], dtype=np.float32).reshape(h, w, 4)[::2, ::2]
            pair.append(a)
            bpy.data.images.remove(img)
        sep = np.ones((pair[0].shape[0], 6, 4), dtype=np.float32)
        rows.append(np.concatenate([pair[0], sep, pair[1]], axis=1))
    sheet = np.concatenate(rows[::-1], axis=0)        # pixels de Blender empiezan abajo
    H, W, _ = sheet.shape
    out = bpy.data.images.new("comparison", W, H, alpha=True)
    out.pixels.foreach_set(sheet.ravel())
    out.filepath_raw = os.path.join(OUT, "comparison_v1_v2.png")
    out.file_format = "PNG"
    out.save()
    print("PREVIEW", out.filepath_raw)


def main():
    bpy.ops.wm.open_mainfile(filepath=BLEND)
    scene = bpy.context.scene
    set_engine(scene)
    scene.render.resolution_x = RES
    scene.render.resolution_y = RES
    scene.render.image_settings.file_format = "PNG"
    scene.render.film_transparent = False
    try:
        scene.view_settings.view_transform = "AgX"
        scene.view_settings.look = "AgX - Medium High Contrast"
    except Exception:
        pass
    os.makedirs(OUT, exist_ok=True)
    rig, cam = setup_studio(scene)
    arm = bpy.data.objects["Rig_Frailejon"]

    set_pose(arm)
    for name, yaw in (("front", 0), ("side", 90), ("back", 180), ("three_quarter", -32)):
        place_camera(cam, rig, yaw)
        render(scene, name)

    place_camera(cam, rig, 28)          # lado del brazo que saluda (izquierdo del personaje)
    set_pose(arm, "Greeting", 18)
    render(scene, "greeting")
    place_camera(cam, rig, 25)
    set_pose(arm, "Thinking", 36)
    render(scene, "thinking")

    set_pose(arm)
    comparison_sheet()


if __name__ == "__main__":
    main()

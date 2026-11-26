# Frailejón IA — Mascota 3D del PNN Los Nevados

Modelo 3D real (no sprites ni planos), construido de forma **100 % procedural con Python en Blender 5.3**, optimizado para una app móvil offline y exportado como **GLB (glTF 2.0)** con rig y 4 animaciones.

![frente](previews/front.png)

| Vista | Archivo |
|---|---|
| Frontal | [previews/front.png](previews/front.png) |
| Lateral | [previews/side.png](previews/side.png) |
| Posterior | [previews/back.png](previews/back.png) |
| 3/4 | [previews/three_quarter.png](previews/three_quarter.png) |
| Pose *Greeting* | [previews/greeting.png](previews/greeting.png) |
| Pose *Thinking* | [previews/thinking.png](previews/thinking.png) |

---

## Estructura

```
frailejon-3d/
├── build_all.ps1                 # reconstruye todo (modelo → rig → GLB → verificación → previews)
├── blender/
│   ├── frailejon_model.py        # geometría, UVs, texturas procedurales, materiales
│   ├── frailejon_rig.py          # esqueleto, skinning, animaciones, .blend y exportación GLB
│   ├── frailejon_verify.py       # analiza el GLB (JSON/BIN) y lo reimporta en Blender
│   ├── frailejon_preview.py      # estudio de luz y renders de previsualización
│   └── frailejon.blend           # archivo editable (con las 4 acciones en pistas NLA)
├── exports/
│   ├── frailejon.glb             # MODELO FINAL
│   └── metrics.json              # métricas medidas sobre el GLB exportado
├── textures/
│   ├── leaf_atlas.png            # 1024×1024 — 4 variantes de hoja (2×2)
│   └── body_palette.png          # 256×256  — paleta con degradados (piel, capucha, bufanda…)
└── previews/                     # renders 1024×1024 (EEVEE)
```

## Métricas finales (medidas en `exports/frailejon.glb`)

| Dato | Valor | Objetivo |
|---|---|---|
| Peso del GLB | **1,39 MB** (1.458.748 bytes) | < 5 MB ✅ |
| Triángulos | **14.300** | 10.000–15.000 ✅ |
| Vértices en GPU | **10.520** (7.324 en Blender, antes de dividir por costuras UV/normales) | — |
| Materiales | **3** (`M_Leaf`, `M_Body`, `M_Glow`) | 3–5 ✅ |
| Texturas | 1024² (hojas) + 256² (paleta), PNG | ≤ 1024² ✅ |
| Draw calls | 3 (una malla, 3 primitivas) | — |
| Huesos | 15 | rig sencillo ✅ |
| Animaciones | `Idle` 3,0 s · `Blink` 0,5 s · `Greeting` 2,5 s · `Thinking` 3,0 s | 4 ✅ |
| Extensiones glTF | ninguna (máxima compatibilidad) | — |
| Transparencias / partículas / físicas / luces | ninguna | ✅ |
| Dimensiones | 0,65 × 0,59 × 0,96 m (ancho × fondo × alto) | — |

Desglose por material: hojas 9.860 tris · cuerpo/capucha/bufanda/capa 3.488 tris · ojos + emblema 952 tris.

Verificación automática: el GLB se reimporta en Blender sin errores (malla + armature + 4 acciones).

## Diseño a partir de la referencia

Tomado de la hoja de personaje: rostro marrón oscuro dentro de una **capucha crema**, **ojos ovalados luminosos**, sonrisa pequeña, **roseta radial de hojas de frailejón** en tonos dorado/crema/oliva, **bufanda salvia** con una punta colgante, **manto de hojas superpuestas** (salvia y crema), **emblema floral luminoso** en el pecho, y piernas y pies cortos de color marrón tierra. Sin piezas robóticas ni tecnológicas.

- **Hojas**: 65 hojas (47 en la corona y 18 en el manto) con volumen real (cara superior, cara inferior y bordes), con pliegue en el nervio central, curvatura, caída lateral y variaciones aleatorias con semilla fija de tamaño, giro y color. Están dispuestas en 5 capas radiales (frente, media, trasera, posterior y nuca) para que la silueta funcione desde cualquier ángulo.
- **Aspecto aterciopelado** sin shaders pesados: las texturas llevan horneados el nervio, las venas laterales, un borde más claro (efecto *velvet*) y una oclusión suave en la base de cada hoja.
- **Ojos y emblema**: material `M_Glow` con `emissiveFactor` ≤ 1 y sin luces en el modelo. El brillo se controla desde el motor.

## Rig y animaciones

Huesos: `root, spine, head, eyes, leaf_top, leaf.L, leaf.R, leaf_back, cape, upperarm.L/R, forearm.L/R, leg.L/R` (máx. 3 influencias por vértice).

| Animación | Duración | Bucle | Contenido |
|---|---|---|---|
| `Idle` | 72 f / 3 s | Sí (sin costura) | respiración, balanceo de la cabeza, oscilación desfasada de las hojas y la capa |
| `Blink` | 12 f / 0,5 s | Puntual | escala vertical del hueso `eyes` |
| `Greeting` | 60 f / 2,5 s | Puntual (empieza y termina en reposo) | levanta el brazo izquierdo y saluda 3 veces, inclina la cabeza, ojos sonrientes y rebote de las hojas |
| `Thinking` | 72 f / 3 s | Puntual (empieza y termina en reposo) | mano en la barbilla, cabeza ladeada mirando arriba y leve vaivén |

`Blink` solo anima el hueso `eyes`, así que puede reproducirse **en capa aditiva** encima de `Idle` cada 3–6 s al azar.

## Reconstruir

Requisito: Blender ≥ 4.4 (probado con 5.3.0). Desde PowerShell:

```powershell
.\build_all.ps1
```

O por pasos:

```powershell
& "C:\Program Files\Blender Foundation\Blender 5.3\blender.exe" -b --factory-startup -P blender\frailejon_rig.py
```

```powershell
& "C:\Program Files\Blender Foundation\Blender 5.3\blender.exe" -b --factory-startup -P blender\frailejon_verify.py
```

```powershell
& "C:\Program Files\Blender Foundation\Blender 5.3\blender.exe" -b --factory-startup -P blender\frailejon_preview.py
```

Los parámetros artísticos (colores en `PALETTE` y `LEAF_TILES`, capas de hojas en `build_crown`, proporciones en las constantes del inicio) están en `frailejon_model.py`. La semilla `SEED` fija la variación aleatoria.

## Integración en la app móvil

Datos comunes a cualquier motor:

- **Ejes**: glTF Y-up; el personaje mira hacia **+Z**, con los pies en Y = 0 y unos 0,96 m de altura.
- **Clips**: `Idle`, `Blink`, `Greeting`, `Thinking`. Se buscan por nombre.
- **Brillo de ojos**: material `M_Glow`. Para variarlo, cambia `emissive` / `emissiveIntensity` (Three.js) o el *emission* equivalente. También sirve para que "hable" o "piense" (pulsos suaves).
- **Bloom**: es opcional y va en el post-proceso del motor. El modelo no depende de él.
- **Offline**: incluye el `.glb` en los assets del bundle. No usa CDN ni texturas externas. El GLB no usa Draco ni KTX2, así que no necesita decodificadores.

### React Native / Expo (three.js + @react-three/fiber)

```tsx
import { useGLTF, useAnimations } from '@react-three/drei/native';
import { useEffect, useRef } from 'react';

export function Frailejon({ action = 'Idle' }) {
  const group = useRef(null);
  const { scene, animations, materials } = useGLTF(require('./assets/frailejon.glb'));
  const { actions } = useAnimations(animations, group);

  useEffect(() => {
    actions[action]?.reset().fadeIn(0.25).play();
    return () => { actions[action]?.fadeOut(0.25); };
  }, [action]);

  useEffect(() => {                                  // parpadeo aleatorio en capa
    const blink = actions.Blink;
    if (!blink) return;
    blink.setLoop(2200 /* THREE.LoopOnce */, 1);
    const id = setInterval(() => blink.reset().play(), 3000 + Math.random() * 3000);
    return () => clearInterval(id);
  }, [actions]);

  materials.M_Glow.emissiveIntensity = 1.2;         // brillo controlable
  return <primitive ref={group} object={scene} />;
}
```
Añade `glb` a `assetExts` en `metro.config.js`.

### Flutter

- `flutter_scene` (renderizado nativo con Impeller) o `model_viewer_plus` con `src: 'assets/frailejon.glb'`, `autoPlay: true`, `animationName: 'Idle'`. `model_viewer_plus` carga el visor localmente cuando se usa el asset empaquetado.

### Unity (Android/iOS)

- Importa con **glTFast** (`com.unity.cloud.gltfast`). Las animaciones se convierten en clips de `Animation` o `Animator`. Usa *Unlit* o *URP Lit* y controla `_EmissionColor` de `M_Glow`.

### Android nativo (Kotlin)

- **SceneView** (Filament): `modelLoader.createModelInstance("models/frailejon.glb")` y `modelNode.playAnimation("Idle")`.

### iOS nativo

- **GLTFKit2** (SceneKit/RealityKit). Otra opción es convertir a USDZ con `usdzconvert` o Reality Converter (se conservan las animaciones de esqueleto).

### Optimización adicional (opcional)

- Para reducir aún más el peso: `npx gltf-transform optimize exports/frailejon.glb out.glb --compress meshopt --texture-compress webp` (requiere un loader que soporte `EXT_meshopt_compression` y `EXT_texture_webp`).
- Para la memoria de GPU, las texturas pueden pasarse a KTX2/Basis (`--texture-compress ktx2`), siempre que el motor lo soporte.
- Para un LOD lejano, en `add_leaf` se puede bajar `rows=7` a `rows=4` (≈ −35 % de triángulos en hojas).

## Notas y límites conocidos

- En `Greeting` y `Thinking`, el brazo puede atravesar un poco las hojas del manto cercanas. El skinning por proximidad mueve parte del manto con el hombro para disimularlo. Para un acabado de producción se podría añadir un hueso de manto lateral.
- La reimportación en Blender muestra 2 objetos de malla: el segundo es el icosaedro que el importador crea para mostrar los huesos. No viene del GLB.
- Los renders usan un estudio (luces, suelo y cámara) que existe solo en el `.blend` de previsualización y no se exporta.

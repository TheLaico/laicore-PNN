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
| **Comparación v1 → v2** | [previews/comparison_v1_v2.png](previews/comparison_v1_v2.png) (izquierda v1, derecha v2) |

## Historial

- **v2 — hojas orgánicas** (actual): roseta y manto reconstruidos con hojas paramétricas carnosas de Espeletia, material aterciopelado con normal map discreto. Se conservan el rostro, el cuerpo, la capucha, el rig y las animaciones.
- **v1 — pétalos**: primera versión, guardada íntegra en [backups/v1_petalos/](backups/v1_petalos/README.md) (scripts, .blend, GLB, texturas y previews).

---

## Estructura

```
frailejon-3d/
├── build_all.ps1                 # reconstruye todo (modelo → rig → GLB → verificación → previews)
├── blender/
│   ├── frailejon_model.py        # geometría, UVs, texturas procedurales, materiales
│   ├── frailejon_rig.py          # esqueleto, skinning, animaciones, .blend y exportación GLB
│   ├── frailejon_verify.py       # analiza el GLB (JSON/BIN) y lo reimporta en Blender
│   ├── frailejon_clipcheck.py    # mide clipping brazo/manto y tallo/hojas fotograma a fotograma → exports/clipping.json
│   ├── frailejon_preview.py      # estudio de luz y renders de previsualización
│   └── frailejon.blend           # archivo editable (con las 4 acciones en pistas NLA)
├── exports/
│   ├── frailejon.glb             # MODELO FINAL
│   └── metrics.json              # métricas medidas sobre el GLB exportado
├── textures/
│   ├── leaf_atlas.png            # 1024×1024 — 4 variantes de hoja (2×2)
│   ├── leaf_normal.png           # 512×512   — relieve discreto (nervadura + grano aterciopelado)
│   └── body_palette.png          # 256×256  — paleta con degradados (piel, capucha, bufanda…)
├── previews/                     # renders 1024×1024 (EEVEE) + comparison_v1_v2.png
└── backups/v1_petalos/           # copia completa de la versión anterior
```

## Métricas finales (medidas en `exports/frailejon.glb`)

| Dato | Valor | Objetivo |
|---|---|---|
| Peso del GLB | **2,49 MB** (2.615.248 bytes) | < 5 MB ✅ |
| Triángulos | **23.580** | 15.000–25.000 ✅ |
| Vértices en GPU | **14.190** (11.646 en Blender, antes de dividir por costuras UV/normales) | — |
| Materiales | **3** (`M_Leaf`, `M_Body`, `M_Glow`) | ≤ 5 ✅ |
| Texturas | 1024² albedo de hojas + 512² normal de hojas + 256² paleta, PNG | ≤ 1024² ✅ |
| Draw calls | 3 (una malla, 3 primitivas) | — |
| Huesos | 21 (15 + 2 de manga + 2 de antena + `mouth` + `question`) | rig sencillo ✅ |
| Clipping brazo/manto | 0 vértices en Idle y Blink · Greeting: 2 vértices a ≤ 2,5 mm en 6 fotogramas · Thinking: 1 vértice a 2 mm en 4 fotogramas | imperceptible ✅ |
| Animaciones | `Idle` 3,0 s · `Blink` 0,5 s · `Greeting` 2,5 s · `Thinking` 3,0 s | 4 ✅ |
| Extensiones glTF | ninguna (máxima compatibilidad) | — |
| Transparencias / partículas / físicas / luces | ninguna | ✅ |
| Dimensiones | 0,79 × 0,54 × 1,20 m (ancho × fondo × alto, con antenas) | — |

Desglose por material: hojas 15.912 tris (51 hojas × 312) · cuerpo/capucha/bufanda/base del manto/antenas-flor 5.968 tris · ojos + emblema + icono «?» 1.700 tris.

Verificación automática: el GLB se reimporta en Blender sin errores (malla + armature + 4 acciones).

## Diseño a partir de la referencia

Tomado de la hoja de personaje: rostro marrón oscuro dentro de una **capucha crema**, **ojos ovalados luminosos**, sonrisa pequeña, **roseta radial de hojas de frailejón** en tonos dorado/crema/oliva, **bufanda salvia** con una punta colgante, **manto de hojas superpuestas** (salvia y crema), **emblema floral luminoso** en el pecho, y piernas y pies cortos de color marrón tierra. Sin piezas robóticas ni tecnológicas.

- **Hoja orgánica** (`add_organic_leaf`): un tubo aplanado paramétrico con **sección elíptica**, así que los bordes son redondeados y el centro queda elevado y carnoso. Combina:
  - **Perfil de anchura** (`leaf_profile`): base estrecha → cuerpo ancho → afinado suave → **punta elíptica redondeada**, muestreada por ángulo para que quede suave.
  - **Curvatura longitudinal** (`bend`, `droop`), **curvatura transversal** (`cup`) y **giro** (`twist`).
  - **Bordes irregulares**: dos senos de frecuencia y fase aleatorias, distintos en cada lado.
  - Grosor real, mayor en el tercio inferior.
  - 12 secciones × 12 vértices por anillo = 312 triángulos por hoja. La densidad se genera directamente, como una subdivisión ya aplicada, así que no quedan modificadores por aplicar.
  - UV sin costuras: `u` va de borde a borde (0,5 = nervio) y `v` de la base a la punta.
- **Roseta de la cabeza**: 33 hojas en 5 capas.
  - Nuca: 4 hojas pequeñas que cubren la parte posterior de la capucha.
  - Posterior: 7 hojas pequeñas.
  - Intermedia: 9 hojas medianas.
  - Exterior: 9 hojas grandes, abiertas y caídas hacia fuera.
  - Superior: 4 hojas que crecen hacia arriba enmarcando la frente.
  - Cada hoja varía en ángulo, inclinación, tamaño, giro, curvatura y color, así que no hay simetría. Las hojas dejan libre el rostro.
- **Antenas-flor** (`build_antennae`): dos pedúnculos finos y curvos, uno a cada lado, que salen de la roseta. Siguen una curva Bézier definida en `ANTENNA_L` (el lado derecho es su espejo) y terminan en una **cabezuela de frailejón**:
  - 6 brácteas lanosas gris verdosas por detrás.
  - Un disco central anaranjado-marrón en cúpula.
  - 13 lígulas amarillas radiales, ligeramente acopadas hacia delante.
  - Usan la paleta de `M_Body`, así que no añaden materiales. Cuestan unos 1.240 triángulos por antena. `FLOWER_SCALE` ajusta el tamaño de la flor.
  - **Recorrido sin choques** (`solve_stalk`): `ANTENNA_L` es solo el diseño de partida. Al construir, se prueban 1.500 variantes de la curva cerca de ese diseño y se elige la más parecida que no toca ninguna hoja con 2 cm de holgura (si no existe, se baja el margen a 1,6 / 1,2 / 0,9 cm). El tramo oculto dentro de la capucha no cuenta. La consola imprime `ANTENNA L/R margen … desviación …`. El rig coloca los huesos de antena sobre la curva resuelta. Si cambias la corona, el tallo se reacomoda solo al reconstruir.
- **Manto**: 18 hojas anchas y alargadas con la punta redondeada, en dos anillos (10 + 8), de largos distintos y caída natural. Las puntas se abren hacia fuera y los bordes se curvan hacia el cuerpo. Los anillos dejan huecos exactamente a los lados para que se vean brazos y manos.
  - **Vestido (base cónica)**: su perfil está en `CAPE_CONE` y queda dentro del anillo inferior de hojas. Como red de seguridad, `cone_clearance` empuja hacia fuera lo justo cada sección de hoja que quedara dentro del cono, dejando 6 mm de holgura (`CAPE_GAP`). Ese empuje se suaviza a lo largo de la hoja. La raíz (el primer 12 % de la hoja, oculta bajo la esclavina) nace del vestido como si estuviera cosida y no se empuja, así las hojas no se acercan a los brazos.
- **Material aterciopelado** (inspirado en los tricomas del frailejón), sin pelo ni partículas:
  - Roughness 0,92.
  - Albedo con variación de color a baja frecuencia, grano fino con vetas longitudinales, pelusa plateada sobre la lámina, borde claro tipo *velvet*, nervadura suave y oclusión en la base.
  - Normal map de 512 con intensidad 0,35 (relieve muy discreto).
  - Paleta: verde grisáceo plateado, oliva, salvia y algunas hojas con matiz dorado cálido.
- **Ojos, emblema e icono «?»**: material `M_Glow` con `emissiveFactor` ≤ 1 y sin luces en el modelo. El brillo se controla desde el motor.

## Rig y animaciones

Huesos: `root, spine, head, eyes, mouth, question, leaf_top, leaf.L, leaf.R, leaf_back, antenna.L/R, cape, cape.L/R, upperarm.L/R, forearm.L/R, leg.L/R` (máx. 3 influencias por vértice).

**Antenas (`antenna.L` / `antenna.R`)**: hijas de `head`, con el pivote en la raíz del tallo. El tallo se dobla con un degradado de pesos y la flor va rígida en la punta.
- `Idle`: vaivén suave y desfasado entre las dos, como flores movidas por el viento.
- `Greeting`: rebotan al ritmo del saludo.
- `Thinking`: la izquierda se inclina hacia delante, como un signo de interrogación.

**Mangas (`cape.L` / `cape.R`)** — así se evita que el brazo atraviese el manto:
- Las hojas del manto entre el hombro y el frente, que es la zona por donde gesticulan los brazos, están asignadas enteras a un hueso auxiliar con pivote en el hombro. Su base sigue unida al cuerpo con una transición suave.
- Este hueso copia por defecto el 90 % de la rotación del hombro (`SLEEVE_FOLLOW`), así que esas hojas acompañan al brazo como una manga en lugar de dejarse atravesar.
- En `Greeting` y `Thinking`, además, la manga se abre hacia el costado para dejar pasar el antebrazo sin subir hacia la cara. En `Thinking` la manga derecha no sigue al brazo: se abre y se inclina hacia atrás, porque el antebrazo sube hasta el mentón.

**Icono «?» y expresiones de `Thinking`**:
- **Hueso `question`** (hijo de `root`): el «?» está modelado encogido al 1 % (`QUESTION_REST_SCALE`) y escondido dentro de la cabeza. Así no se ve en el modelo estático ni en `Idle`, `Blink` o `Greeting`. `Thinking` lo lleva junto a la flor-antena izquierda (`question_target()`), lo escala ×100 con un rebote (*ease-out back*), lo hace flotar y oscilar, y lo encoge antes de terminar.
- **Ojos**: el hueso `eyes` tiene el pivote en el centro de la cabeza, así que al rotar los ojos se deslizan sobre la cara (miradas). El parpadeo sigue siendo su escala vertical.
- **Hueso `mouth`**: la sonrisa se encoge, se ladea y se corre a un lado ("mmm…").
- Las hojas de la espalda apenas siguen al brazo; así no se cruzan por delante.
- En reposo, la mano queda fuera del manto: la base cónica es más estrecha en el eje X y el anillo inferior está algo más cerrado.

`frailejon_clipcheck.py` comprueba el resultado. En cada fotograma de cada animación cuenta los vértices de antebrazo y mano que quedan dentro de alguna pieza cerrada del manto (las 18 hojas y la base), con una prueba de paridad de rayos por pieza. El hombro no se cuenta, porque nace bajo el poncho a propósito.

| Animación | Duración | Bucle | Contenido |
|---|---|---|---|
| `Idle` | 72 f / 3 s | Sí (sin costura) | respiración, balanceo de la cabeza, oscilación desfasada de las hojas y la capa |
| `Blink` | 12 f / 0,5 s | Puntual | escala vertical del hueso `eyes` |
| `Greeting` | 60 f / 2,5 s | Puntual (empieza y termina en reposo) | levanta el brazo izquierdo y saluda 3 veces, inclina la cabeza, ojos sonrientes y rebote de las hojas |
| `Thinking` | 72 f / 3 s | Puntual (empieza y termina en reposo) | mano en el mentón, cabeza ladeada hacia el «?», ojos entrecerrados mirando arriba con un parpadeo lento, boquita de «mmm…» y un «?» luminoso que aparece con rebote, flota y se desvanece |

`Blink` solo anima el hueso `eyes`, así que puede reproducirse **en capa** encima de `Idle` cada 3–6 s al azar.
El exportador de Blender hornea todos los huesos en cada acción, así que al exportar `frailejon_rig.py` corre
`blender/glb_blink_ojos.py`, que deja `Blink` solo con `eyes.scale` en el GLB (Python puro, idempotente; también
se puede correr a mano: `python blender/glb_blink_ojos.py`). La app lo usa cada 2,5–6 s al azar.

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

Los parámetros artísticos están en `frailejon_model.py`:
- Colores en `PALETTE` y `LEAF_TILES`.
- Forma de la hoja en `leaf_profile` y `add_organic_leaf`.
- Capas de la roseta en `build_crown`.
- Anillos del manto en `build_cape`.
- Proporciones en las constantes del inicio. La semilla `SEED` fija la variación aleatoria.

## Páramo 3D (escenario de la app)

`blender/paramo_escena.py` construye por código el paisaje donde se para la mascota en la pantalla de inicio de
KumandAI y lo exporta a `exports/paramo.glb` (~5 MB): cielo degradado, nevados lejanos y mar de nubes **sin luz**
(KHR_materials_unlit, colores por vértice con la bruma ya pintada) y una colina **con luz** que recibe la sombra
del frailejón. La cima de la colina es el origen: ahí va la mascota a escala real.

- **Pasto de la colina**: manchas de pajonal dorado y de musgo más un grano fino (`variar_pasto`), y una sombra
  de contacto horneada bajo los pies (`sombra_contacto`).
- **Matas de pajonal** (`crear_pasto`, 700 matas de 6–10 hojas): bajitas junto a los pies y más altas detrás, donde
  se recortan contra el cielo. Delante de los pies cada mata se limita a la altura que no los tapa desde la cámara
  de la app (`camaras_app` / `altura_maxima`, mismos encuadres que `Encuadre`). Cada hoja va por los dos lados con
  la normal hacia arriba (no `doubleSided`: Filament oscurecía la cara de atrás).
- **Flores del páramo** (`crear_flores`, 240 en grupitos de 1–3; colores en `FLORES`): amarillas, lila, blancas
  y moradas, con tallo corto y la corola inclinada hacia la cámara (si miraran al cielo se verían de canto).
  Siguen la misma regla de altura que las matas para no tapar los pies.

```
blender -b --factory-startup -P blender/paramo_escena.py              # solo el GLB
blender -b --factory-startup -P blender/paramo_escena.py -- preview   # y previews/paramo_vertical.png, paramo_horizontal.png
```

Las montañas del fondo están en `MONTANAS`: los 5 nevados del parque en un arco alrededor de la mascota (Cisne
−20°, Ruiz 3°, Santa Isabel 21°, Quindío 48°, Tolima 75°) y paramillos sin nieve entre ellos. El Cisne y el Quindío
van `apagado` (glaciar extinto: bajos, casi sin nieve y con mucha bruma). En la app la cámara gira con el dedo entre
`ORBITA_MIN` y `ORBITA_MAX` (los mismos valores en `ui/EscenaParamo.kt`); las nubes cubren todo ese arco y el pasto
se recorta para que no tape los pies desde ningún giro. Al exportar se imprimen las cumbres en ejes glTF: si las
mueves, copia esos valores a `NEVADOS` en `ui/EscenaParamo.kt`, que dibuja sus nombres encima.

Las luces (`LUCES`) y el encuadre de las previews son los mismos que usa la app (`ui/EscenaParamo.kt`): si cambias
unos, cambia los otros.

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
- Para un LOD lejano, en `add_organic_leaf` se puede usar `ring=8, body_rows=5, tip_rows=3` (≈ −55 % de triángulos en hojas).
- Para mapear normales, el GLB no incluye tangentes: three.js, Filament y glTFast las calculan. Si un motor las necesita, exporta con `export_tangents=True` (+≈0,2 MB).

## Notas y límites conocidos

- Los tallos de las antenas no cruzan ninguna hoja de la corona en ningún fotograma de las 4 animaciones. Su holgura mínima es de 19,7 mm (campos `stalk_*` de `clipping.json`).
- El clipping brazo/manto está resuelto con las mangas (ver *Rig y animaciones*). Si creas animaciones nuevas, vuelve a ejecutar `frailejon_clipcheck.py`. Para gestos hacia delante, la manga se abre con una rotación sobre el eje vertical (Z), como en `pose_thinking`.
- Al levantar el brazo, entre las hojas del anillo inferior se ve algo más de la base verde del manto. Es la capa interior, no un error de malla.
- La reimportación en Blender muestra 2 objetos de malla: el segundo es el icosaedro que el importador crea para mostrar los huesos. No viene del GLB.
- Los renders usan un estudio (luces, suelo y cámara) que existe solo en el `.blend` de previsualización y no se exporta.

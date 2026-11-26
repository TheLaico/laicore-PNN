/**
 * <kumandai-relieve>: relieve 3D del PNN Los Nevados, liviano para celulares.
 *
 * Cómo se mantiene liviano:
 *   - Al cargar la página solo se ve una imagen fija (vista-previa.webp, ~50 KB).
 *   - three.js y el mapa de alturas se piden SOLO cuando hace falta:
 *       · computador con buen equipo → cuando el bloque entra en pantalla;
 *       · celular, "ahorro de datos" o equipo modesto → cuando la persona toca "Ver en 3D".
 *   - No se descarga ninguna malla: la forma sale de un mapa de alturas (WebP sin pérdida,
 *     52 KB en celular / 179 KB en computador) y la malla se arma aquí.
 *   - Solo se dibuja cuando algo cambia (arrastrar o la animación de entrada); en reposo no
 *     gasta batería. Resolución de pantalla limitada (1,5x en celular).
 *   - Si no hay WebGL o algo falla, queda la imagen fija.
 *
 * Datos generados por web-descargas/terreno.py (ver ese archivo para la fuente).
 */

const THREE_URL = "https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.module.min.js";
const BASE = new URL("../assets/terreno/", import.meta.url);

const EXAGERACION = 1.6;          // relieve vertical exagerado para que se lea a esta escala
const FONDO_RESPALDO = "#171A19";  // si la sección no define --fondo

/* Rampa de color por altura (la misma de la vista previa), con colores vivos:
   bosque andino → bosque alto → páramo dorado → roca rojiza → roca gris → nieve */
const RAMPA = [
  [1800, [28, 92, 46]], [2800, [46, 124, 52]], [3400, [104, 146, 58]],
  [3900, [176, 158, 72]], [4350, [150, 104, 70]], [4700, [128, 118, 112]],
  [4900, [236, 240, 244]],
];

const estilos = `
  *, *::before, *::after { box-sizing: border-box; }
  :host {
    display: block; position: relative;
    aspect-ratio: 16 / 10;
    border: 1px solid color-mix(in srgb, var(--texto, #E3E2DC) 14%, transparent); border-radius: 14px;
    overflow: hidden; background: var(--fondo, #171A19);
    font-family: var(--fuente-ui, Inter, system-ui, sans-serif);
    color: var(--texto, #E3E2DC);
    contain: content;
  }
  @media (max-width: 700px) { :host { aspect-ratio: 4 / 5; } }

  .previa, canvas { position: absolute; inset: 0; width: 100%; height: 100%; display: block; }
  .previa { object-fit: cover; transition: opacity .6s ease; }
  /* Funde los bordes de la imagen con el fondo, igual que el 3D */
  .velo {
    position: absolute; inset: 0; pointer-events: none;
    background: radial-gradient(ellipse 75% 70% at 50% 50%, transparent 55%, color-mix(in srgb, var(--fondo, #171A19) 85%, transparent) 100%);
  }
  canvas { opacity: 0; transition: opacity .6s ease; touch-action: pan-y; cursor: grab; }
  canvas:active { cursor: grabbing; }
  :host([listo]) canvas { opacity: 1; }
  :host([listo]) .previa { opacity: 0; }

  .ver {
    position: absolute; left: 50%; top: 50%; transform: translate(-50%, -50%);
    display: inline-flex; align-items: center; gap: 10px;
    padding: 12px 20px; border-radius: 999px;
    font: inherit; font-size: 14px; letter-spacing: .02em; color: inherit;
    background: color-mix(in srgb, var(--fondo, #171A19) 70%, transparent);
    -webkit-backdrop-filter: blur(8px); backdrop-filter: blur(8px);
    border: 1px solid color-mix(in srgb, var(--texto, #E3E2DC) 25%, transparent); cursor: pointer;
    transition: border-color .2s ease, opacity .3s ease;
  }
  .ver svg { width: 18px; height: 18px; }
  @media (hover: hover) { .ver:hover { border-color: color-mix(in srgb, var(--texto, #E3E2DC) 50%, transparent); } }
  .ver:focus-visible { outline: 1px solid var(--destacado, #B49B62); outline-offset: 3px; }
  :host([cargando]) .ver, :host([listo]) .ver { opacity: 0; pointer-events: none; }

  .estado {
    position: absolute; left: 16px; bottom: 14px; margin: 0;
    font-size: 12px; color: var(--texto-2, #AEB5B4);
  }
  .ayuda { opacity: 0; transition: opacity .4s ease; }
  :host([listo]) .ayuda { opacity: 1; }

  /* Botones de zoom (arriba a la derecha) */
  .zoom {
    position: absolute; top: 12px; right: 12px; display: grid; gap: 6px;
    opacity: 0; pointer-events: none; transition: opacity .4s ease;
  }
  :host([listo]) .zoom { opacity: 1; pointer-events: auto; }
  .zoom button {
    width: 36px; height: 36px; display: grid; place-items: center; padding: 0;
    color: var(--texto, #E3E2DC); background: color-mix(in srgb, var(--fondo, #171A19) 70%, transparent);
    -webkit-backdrop-filter: blur(8px); backdrop-filter: blur(8px);
    border: 1px solid color-mix(in srgb, var(--texto, #E3E2DC) 20%, transparent); border-radius: 8px; cursor: pointer;
    transition: border-color .2s ease;
  }
  .zoom button svg { width: 16px; height: 16px; }
  @media (hover: hover) { .zoom button:hover { border-color: color-mix(in srgb, var(--texto, #E3E2DC) 50%, transparent); } }
  .zoom button:focus-visible { outline: 1px solid var(--destacado, #B49B62); outline-offset: 2px; }
  @media (pointer: coarse) { .zoom button { width: 42px; height: 42px; } }

  /* Aviso al usar la rueda sin Ctrl (la rueda sola sigue desplazando la página) */
  .aviso {
    position: absolute; inset: 0; display: grid; place-items: center; margin: 0;
    font-size: 14px; background: color-mix(in srgb, var(--fondo, #171A19) 60%, transparent);
    opacity: 0; pointer-events: none; transition: opacity .25s ease;
  }
  :host([aviso]) .aviso { opacity: 1; }

  /* Etiquetas de los picos (HTML sobre el canvas, se reubican en cada cuadro) */
  .etiquetas { position: absolute; inset: 0; pointer-events: none; opacity: 0; transition: opacity .6s ease; }
  :host([listo]) .etiquetas { opacity: 1; }
  .pico {
    position: absolute; left: 0; top: 0;
    display: flex; flex-direction: column; align-items: center;
    transform: translate(-50%, -100%);
    font-size: 11px; line-height: 1.3; white-space: nowrap; text-align: center;
    text-shadow: 0 1px 6px color-mix(in srgb, var(--fondo, #171A19) 90%, transparent);
  }
  .pico b { font-weight: 500; }
  .pico span { color: var(--texto-2, #AEB5B4); }
  .pico i { width: 1px; height: 18px; margin-top: 3px; background: color-mix(in srgb, var(--texto, #E3E2DC) 60%, transparent); }
  .pico[hidden] { display: none; }
  @media (max-width: 700px) { .pico { font-size: 10px; } }

  @media (prefers-reduced-motion: reduce) {
    .previa, canvas, .etiquetas, .ayuda, .ver, .zoom, .aviso { transition: none; }
  }
`;

const ICONO_3D = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 3 20 7.5v9L12 21l-8-4.5v-9z"/><path d="M4 7.5 12 12l8-4.5M12 12v9"/></svg>';

const svg = (d) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${d}</svg>`;
const ICONO_MAS = svg('<path d="M12 5v14M5 12h14"/>');
const ICONO_MENOS = svg('<path d="M5 12h14"/>');
const ICONO_CENTRAR = svg('<path d="M4 12a8 8 0 1 0 2.4-5.7"/><path d="M4 4v4h4"/>');
const TACTIL = matchMedia("(pointer: coarse)").matches;
const VISTA_INICIAL = { azimut: 0.35, elevacion: 0.62, distancia: 52 };   // radianes / km
const DIST_MIN = 8, DIST_MAX = 70;   // más cerca de 8 km el relieve (un punto cada ~80 m) se ve borroso

/** ¿Equipo y conexión dan para cargar el 3D solo, sin que la persona lo pida? */
function puedeAutoCargar() {
  const c = navigator.connection;
  if (c && (c.saveData || /2g/.test(c.effectiveType || ""))) return false;
  if (matchMedia("(prefers-reduced-motion: reduce)").matches) return false;
  if (!matchMedia("(pointer: fine) and (min-width: 900px)").matches) return false;  // celulares: a pedido
  if ((navigator.deviceMemory ?? 8) < 4 || (navigator.hardwareConcurrency ?? 8) < 4) return false;
  return true;
}

/** Equipo modesto → malla y resolución menores. */
function esLiviano() {
  return matchMedia("(max-width: 900px), (pointer: coarse)").matches
    || (navigator.deviceMemory ?? 8) < 4;
}

function colorPara(h, out) {
  if (h <= RAMPA[0][0]) return out.set(RAMPA[0][1]);
  for (let i = 1; i < RAMPA.length; i++) {
    const [a, ca] = RAMPA[i - 1], [b, cb] = RAMPA[i];
    if (h <= b) {
      const t = (h - a) / (b - a);
      for (let k = 0; k < 3; k++) out[k] = ca[k] + (cb[k] - ca[k]) * t;
      return out;
    }
  }
  return out.set(RAMPA[RAMPA.length - 1][1]);
}

/** Lee el WebP de alturas sin que el navegador toque los colores (valores exactos). */
async function leerAlturas(url, datos) {
  const blob = await (await fetch(url)).blob();
  const bmp = await createImageBitmap(blob, { colorSpaceConversion: "none", premultiplyAlpha: "none" });
  const lienzo = new OffscreenCanvas(bmp.width, bmp.height);
  const ctx = lienzo.getContext("2d", { willReadFrequently: true });
  ctx.drawImage(bmp, 0, 0);
  const px = ctx.getImageData(0, 0, bmp.width, bmp.height).data;
  const n = bmp.width * bmp.height, h = new Float32Array(n), agua = new Uint8Array(n);
  const rango = datos.altura_max - datos.altura_min;
  for (let i = 0; i < n; i++) {
    h[i] = datos.altura_min + ((px[i * 4] << 8) | px[i * 4 + 1]) / 65535 * rango;
    agua[i] = px[i * 4 + 2] > 127;                 // canal azul = agua (Laguna del Otún)
  }
  bmp.close?.();
  return { h, agua, lado: Math.round(Math.sqrt(n)) };
}

class KumandaiRelieve extends HTMLElement {
  #raiz; #observador; #limpiar = [];
  #three; #renderer; #escena; #camara; #picos = [];
  #vista = { ...VISTA_INICIAL };
  #malla; #guia; #ancho = 42; #alto = 42; #rayo; #plano; #punto; #animacion = 0;
  #pendiente = false;

  connectedCallback() {
    if (this.#raiz) return;
    this.#raiz = this.attachShadow({ mode: "open" });
    this.#raiz.innerHTML = `
      <style>${estilos}</style>
      <img class="previa" src="${new URL("vista-previa.webp", BASE)}" width="720" height="720"
           alt="Relieve del Parque Nacional Natural Los Nevados visto desde arriba" loading="lazy" decoding="async">
      <div class="velo"></div>
      <div class="etiquetas" aria-hidden="true"></div>
      <button class="ver" type="button">${ICONO_3D}<span>Ver en 3D</span></button>
      <div class="zoom">
        <button type="button" data-zoom="acercar" aria-label="Acercar">${ICONO_MAS}</button>
        <button type="button" data-zoom="alejar" aria-label="Alejar">${ICONO_MENOS}</button>
        <button type="button" data-zoom="centrar" aria-label="Volver a la vista inicial">${ICONO_CENTRAR}</button>
      </div>
      <p class="aviso" aria-hidden="true">Usa Ctrl + rueda para acercar</p>
      <p class="estado" aria-live="polite"><span class="ayuda">${TACTIL
        ? "Arrastra para girar · pellizca para acercar"
        : "Arrastra para girar · Ctrl + rueda o doble clic para acercar"}</span></p>`;
    this.#raiz.querySelector(".ver").addEventListener("click", () => this.#cargar());

    if (puedeAutoCargar()) {
      this.#observador = new IntersectionObserver((e) => {
        if (e.some((x) => x.isIntersecting)) { this.#observador.disconnect(); this.#cargar(); }
      }, { rootMargin: "200px 0px" });
      this.#observador.observe(this);
    }
  }

  disconnectedCallback() {
    this.#observador?.disconnect();
    this.#limpiar.forEach((f) => f());
    this.#renderer?.dispose();
  }

  #estado(texto) {
    const p = this.#raiz.querySelector(".estado");
    p.firstChild.nodeType === 3 ? (p.firstChild.textContent = texto) : p.prepend(texto);
  }

  async #cargar() {
    if (this.hasAttribute("cargando") || this.hasAttribute("listo")) return;
    this.toggleAttribute("cargando", true);
    this.#estado("Cargando relieve… ");
    try {
      const liviano = esLiviano();
      const [THREE, datos] = await Promise.all([
        import(THREE_URL),
        fetch(new URL("terreno.json", BASE)).then((r) => r.json()),
      ]);
      const alturas = await leerAlturas(new URL(`alturas-${liviano ? 256 : 512}.webp`, BASE), datos);
      this.#three = THREE;
      this.#armar(datos, alturas, liviano);
      this.toggleAttribute("listo", true);
      this.#estado("");
      this.#entrada();
    } catch (err) {
      console.warn("Relieve 3D no disponible:", err);
      this.#estado("El 3D no está disponible en este dispositivo. ");
    } finally {
      this.removeAttribute("cargando");
    }
  }

  #armar(datos, { h, agua, lado }, liviano) {
    const THREE = this.#three;
    const canvas = document.createElement("canvas");
    this.#raiz.insertBefore(canvas, this.#raiz.querySelector(".velo"));

    const renderer = new THREE.WebGLRenderer({ canvas, antialias: !liviano, alpha: false, powerPreference: "low-power" });
    renderer.setPixelRatio(Math.min(devicePixelRatio || 1, liviano ? 1.5 : 2));
    // El 3D usa el mismo fondo que la sección donde está (oscuro o claro)
    const fondo = new THREE.Color(getComputedStyle(this).getPropertyValue("--fondo").trim() || FONDO_RESPALDO);
    renderer.setClearColor(fondo);
    this.#renderer = renderer;

    const escena = new THREE.Scene();
    escena.fog = new THREE.Fog(fondo, 45, 95);
    this.#escena = escena;

    // Malla: un plano subdividido levantado con el mapa de alturas (unidades = km)
    const ancho = datos.ancho_km, alto = datos.alto_km;
    this.#ancho = ancho; this.#alto = alto;
    const geo = new THREE.PlaneGeometry(ancho, alto, lado - 1, lado - 1);
    geo.rotateX(-Math.PI / 2);                     // fila 0 del mapa (norte) queda al fondo
    const pos = geo.attributes.position, colores = new Float32Array(pos.count * 4);
    const c = new Float32Array(3), centro = (lado - 1) / 2, col = new THREE.Color();
    for (let i = 0; i < pos.count; i++) {
      const alt = h[i];
      // Bordes: el terreno baja y se oscurece hasta el fondo (círculo, sin el corte del cuadrado)
      const x = (i % lado) - centro, y = Math.floor(i / lado) - centro;
      const r = Math.hypot(x, y) / centro;
      const f = Math.min(1, Math.max(0, (0.97 - r) / 0.3));
      const suave = f * f * (3 - 2 * f);
      pos.setY(i, (alt - datos.altura_min) / 1000 * EXAGERACION * (0.35 + 0.65 * suave));
      if (agua[i]) c.set(datos.color_agua ?? [38, 120, 168]);
      else colorPara(alt, c);
      // Los colores de la rampa están en sRGB; three.js trabaja en lineal. El 4.º valor es la
      // transparencia: en el borde el terreno se desvanece y deja ver el fondo.
      col.setRGB(c[0] / 255, c[1] / 255, c[2] / 255, THREE.SRGBColorSpace);
      colores[i * 4] = col.r; colores[i * 4 + 1] = col.g; colores[i * 4 + 2] = col.b; colores[i * 4 + 3] = suave;
    }
    geo.setAttribute("color", new THREE.BufferAttribute(colores, 4));
    geo.computeVertexNormals();
    this.#malla = new THREE.Mesh(geo, new THREE.MeshLambertMaterial({ vertexColors: true, transparent: true }));
    escena.add(this.#malla);

    // Copia gruesa (64×64) solo para saber qué punto del terreno señala el cursor al hacer zoom:
    // calcularlo sobre la malla completa tarda ~60 ms por paso; sobre esta, menos de 1 ms.
    const G = 64, guia = new THREE.PlaneGeometry(ancho, alto, G - 1, G - 1);
    guia.rotateX(-Math.PI / 2);
    const gp = guia.attributes.position;
    for (let i = 0; i < gp.count; i++) {
      const fila = Math.round(Math.floor(i / G) / (G - 1) * (lado - 1));
      const colm = Math.round((i % G) / (G - 1) * (lado - 1));
      gp.setY(i, pos.getY(fila * lado + colm));
    }
    guia.computeBoundingSphere();
    this.#guia = new THREE.Mesh(guia);
    this.#guia.updateMatrixWorld();

    escena.add(new THREE.HemisphereLight(0xe8f0ff, 0x24301f, 1.0));
    const sol = new THREE.DirectionalLight(0xfff0d4, 2.6);
    sol.position.set(-30, 40, -20);                // desde el noroeste, como la vista previa
    escena.add(sol);

    this.#camara = new THREE.PerspectiveCamera(34, 1, 0.2, 200);
    this.#objetivo = new THREE.Vector3(0, 1.2, 0);
    this.#rayo = new THREE.Raycaster();
    this.#plano = new THREE.Plane(new THREE.Vector3(0, 1, 0), -1.2);
    this.#punto = new THREE.Vector3();

    // Picos: punto 3D + etiqueta HTML
    const capa = this.#raiz.querySelector(".etiquetas");
    this.#picos = datos.picos.map((p) => {
      const el = document.createElement("div");
      el.className = "pico";
      const b = document.createElement("b"); b.textContent = p.nombre;
      const s = document.createElement("span"); s.textContent = `${p.altura.toLocaleString("es-CO")} m`;
      el.append(b, s, document.createElement("i"));
      capa.append(el);
      const punto = new THREE.Vector3(
        (p.u - 0.5) * ancho,
        (p.altura - datos.altura_min) / 1000 * EXAGERACION + 0.15,
        (p.v - 0.5) * alto,
      );
      return { el, punto };
    });

    this.#tamano();
    const ro = new ResizeObserver(() => { this.#tamano(); this.#pedirCuadro(); });
    ro.observe(this);
    this.#limpiar.push(() => ro.disconnect());
    this.#controles(canvas);
  }

  #tamano() {
    const { width, height } = this.getBoundingClientRect();
    if (!width || !height) return;
    this.#renderer.setSize(width, height, false);
    this.#camara.aspect = width / height;
    // En pantallas angostas (más altas que anchas) se aleja un poco para que entre todo
    this.#camara.zoom = Math.min(1, width / height * 1.1);
    this.#camara.updateProjectionMatrix();
  }

  /* Arrastrar: horizontal gira, vertical inclina (en táctil solo gira: el desplazamiento
     vertical de la página queda libre gracias a touch-action: pan-y).
     Zoom: botones, Ctrl/⌘ + rueda (y el pellizco del trackpad), doble clic y pellizco táctil.
     El zoom se acerca hacia el punto señalado, así se puede llegar a la Laguna del Otún. */
  #controles(canvas) {
    const dedos = new Map();
    let previo = null, pinza = null;

    const abajo = (e) => {
      dedos.set(e.pointerId, { x: e.clientX, y: e.clientY });
      canvas.setPointerCapture(e.pointerId);
      if (dedos.size === 2) { previo = null; pinza = this.#datosPinza(dedos); }
      else previo = { x: e.clientX, y: e.clientY, tactil: e.pointerType === "touch" };
    };
    const mover = (e) => {
      if (!dedos.has(e.pointerId)) return;
      dedos.set(e.pointerId, { x: e.clientX, y: e.clientY });
      if (pinza && dedos.size === 2) {
        const ahora = this.#datosPinza(dedos);
        this.#zoom(pinza.dist / ahora.dist, ahora.x, ahora.y);
        pinza = ahora;
        return;
      }
      if (!previo) return;
      const dx = e.clientX - previo.x, dy = e.clientY - previo.y;
      this.#vista.azimut -= dx * 0.006;
      if (!previo.tactil) this.#vista.elevacion = Math.min(1.35, Math.max(0.22, this.#vista.elevacion + dy * 0.004));
      previo.x = e.clientX; previo.y = e.clientY;
      this.#pedirCuadro();
    };
    const arriba = (e) => {
      dedos.delete(e.pointerId);
      if (dedos.size < 2) pinza = null;
      previo = null;
    };
    canvas.addEventListener("pointerdown", abajo);
    canvas.addEventListener("pointermove", mover);
    canvas.addEventListener("pointerup", arriba);
    canvas.addEventListener("pointercancel", arriba);

    canvas.addEventListener("dblclick", (e) => this.#zoom(0.55, e.clientX, e.clientY, true));

    let temporizador;
    canvas.addEventListener("wheel", (e) => {
      if (!(e.ctrlKey || e.metaKey)) {
        // Rueda sola: la página sigue desplazándose; solo se avisa cómo hacer zoom
        this.toggleAttribute("aviso", true);
        clearTimeout(temporizador);
        temporizador = setTimeout(() => this.removeAttribute("aviso"), 1200);
        return;
      }
      e.preventDefault();
      this.removeAttribute("aviso");
      const delta = e.deltaMode === 1 ? e.deltaY * 16 : e.deltaY;
      this.#zoom(Math.exp(Math.max(-60, Math.min(60, delta)) * 0.004), e.clientX, e.clientY);
    }, { passive: false });
    this.#limpiar.push(() => clearTimeout(temporizador));

    this.#raiz.querySelector(".zoom").addEventListener("click", (e) => {
      const accion = e.target.closest("button")?.dataset.zoom;
      if (accion === "acercar") this.#zoom(0.65, null, null, true);
      else if (accion === "alejar") this.#zoom(1 / 0.65, null, null, true);
      else if (accion === "centrar") this.#animarA({ ...VISTA_INICIAL }, new this.#three.Vector3(0, 1.2, 0));
    });
  }

  #datosPinza(dedos) {
    const [a, b] = [...dedos.values()];
    return { dist: Math.max(1, Math.hypot(a.x - b.x, a.y - b.y)), x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 };
  }

  /* Cambia la distancia por `factor` (<1 acerca). Si hay un punto de pantalla, el centro de la
     vista se desplaza hacia él en la misma proporción (zoom hacia el cursor o los dedos).
     Al alejarse, la vista vuelve poco a poco al centro del parque. */
  #zoom(factor, cx, cy, animar = false) {
    if (!this.#renderer) return;
    const d0 = this.#vista.distancia;
    const d1 = Math.min(DIST_MAX, Math.max(DIST_MIN, d0 * factor));
    const objetivo = this.#objetivo.clone();
    if (cx != null && d1 < d0) {
      const caja = this.#renderer.domElement.getBoundingClientRect();
      const ndc = { x: (cx - caja.left) / caja.width * 2 - 1, y: -((cy - caja.top) / caja.height) * 2 + 1 };
      this.#rayo.setFromCamera(ndc, this.#camara);
      const choque = this.#rayo.intersectObject(this.#guia, false)[0]?.point
        ?? this.#rayo.ray.intersectPlane(this.#plano, this.#punto);
      if (choque) objetivo.lerp(choque, 1 - d1 / d0);
    }
    if (d1 > d0) {
      const k = Math.min(1, (d1 - d0) / Math.max(1, VISTA_INICIAL.distancia - d0));
      objetivo.lerp(new this.#three.Vector3(0, 1.2, 0), k);
    }
    objetivo.x = Math.max(-this.#ancho * 0.42, Math.min(this.#ancho * 0.42, objetivo.x));
    objetivo.z = Math.max(-this.#alto * 0.42, Math.min(this.#alto * 0.42, objetivo.z));
    if (animar) return this.#animarA({ ...this.#vista, distancia: d1 }, objetivo);
    this.#vista.distancia = d1;
    this.#objetivo.copy(objetivo);
    this.#pedirCuadro();
  }

  /* Transición corta (350 ms) a una vista y un centro nuevos. */
  #animarA(vista, objetivo) {
    const reducido = matchMedia("(prefers-reduced-motion: reduce)").matches;
    const v0 = { ...this.#vista }, o0 = this.#objetivo.clone(), t0 = performance.now(), dur = reducido ? 0 : 350;
    const id = ++this.#animacion;
    const paso = (t) => {
      if (id !== this.#animacion) return;
      const k = dur ? Math.min(1, (t - t0) / dur) : 1, e = 1 - Math.pow(1 - k, 3);
      for (const c of ["azimut", "elevacion", "distancia"]) this.#vista[c] = v0[c] + (vista[c] - v0[c]) * e;
      this.#objetivo.lerpVectors(o0, objetivo, e);
      this.#dibujar();
      if (k < 1) requestAnimationFrame(paso);
    };
    requestAnimationFrame(paso);
  }

  /* Pequeño giro de entrada (1,6 s) y luego quieto. */
  #entrada() {
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) return this.#pedirCuadro();
    const desde = { ...this.#vista, azimut: this.#vista.azimut - 0.5, distancia: this.#vista.distancia + 14 };
    const hasta = { ...this.#vista };
    const t0 = performance.now(), dur = 1600;
    const paso = (t) => {
      const k = Math.min(1, (t - t0) / dur), e = 1 - Math.pow(1 - k, 3);
      this.#vista.azimut = desde.azimut + (hasta.azimut - desde.azimut) * e;
      this.#vista.distancia = desde.distancia + (hasta.distancia - desde.distancia) * e;
      this.#dibujar();
      if (k < 1) requestAnimationFrame(paso);
    };
    requestAnimationFrame(paso);
  }

  #pedirCuadro() {
    if (this.#pendiente || !this.#renderer) return;
    this.#pendiente = true;
    requestAnimationFrame(() => { this.#pendiente = false; this.#dibujar(); });
  }

  #dibujar() {
    const { azimut, elevacion, distancia } = this.#vista;
    const cam = this.#camara, objetivo = this.#objetivo;
    cam.position.set(
      objetivo.x + Math.sin(azimut) * Math.cos(elevacion) * distancia,
      objetivo.y + Math.sin(elevacion) * distancia,
      objetivo.z + Math.cos(azimut) * Math.cos(elevacion) * distancia,
    );
    cam.lookAt(objetivo);
    this.#renderer.render(this.#escena, cam);

    // Reubicar etiquetas
    const { width, height } = this.#renderer.domElement.getBoundingClientRect();
    const v = this.#vec ??= new this.#three.Vector3();
    const lista = this.#picos.map((p) => {
      v.copy(p.punto).project(cam);
      return { p, x: (v.x + 1) / 2 * width, y: (1 - v.y) / 2 * height, z: v.z,
               dentro: v.z < 1 && Math.abs(v.x) < 0.95 && Math.abs(v.y) < 0.95 };
    }).sort((a, b) => a.z - b.z);                 // primero los más cercanos
    const puestas = [];
    for (const e of lista) {
      // Si choca con una etiqueta más cercana, se oculta (evita textos encimados)
      const choca = puestas.some((o) => Math.abs(o.x - e.x) < 120 && Math.abs(o.y - e.y) < 34);
      const visible = e.dentro && !choca;
      e.p.el.hidden = !visible;
      if (!visible) continue;
      puestas.push(e);
      e.p.el.style.transform = `translate(${e.x}px, ${e.y}px) translate(-50%, -100%)`;
    }
  }
  #objetivo; #vec;
}

customElements.define("kumandai-relieve", KumandaiRelieve);

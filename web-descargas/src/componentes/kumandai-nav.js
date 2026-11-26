/**
 * <kumandai-nav>: barra de navegación transparente con líneas finas.
 *
 * Responsabilidades (solo estas):
 *   1. Pintar la marca y un enlace por cada sección de datos/secciones.js.
 *   2. Marcar como activo el apartado que se está viendo (IntersectionObserver).
 *   3. Abrir/cerrar el menú en pantallas angostas.
 * No conoce el contenido de las secciones; solo sus id.
 */
import "./kumandai-marca.js";
import { icono } from "./iconos.js";
import { SECCIONES } from "../datos/secciones.js";

// Líneas derivadas del color de texto: se adaptan solas sobre secciones claras
const LINEA = "color-mix(in srgb, var(--texto, #E3E2DC) 14%, transparent)";
const LINEA_FUERTE = "color-mix(in srgb, var(--texto, #E3E2DC) 30%, transparent)";

const estilos = `
  :host {
    position: fixed; inset: 0 0 auto 0; z-index: 10;
    display: block;
    font-family: var(--fuente, system-ui, sans-serif);
  }
  /* Al bajar, un velo que se desvanece hacia abajo (sin franja ni borde) para que los
     enlaces se lean sobre el contenido sin tapar el cielo con un bloque gris. */
  :host::before {
    content: ""; position: absolute; inset: 0 0 -28px 0; z-index: -1;
    background: linear-gradient(180deg, rgb(23 26 25 / .62) 0%, rgb(23 26 25 / .3) 55%, rgb(23 26 25 / 0) 100%);
    -webkit-backdrop-filter: blur(10px); backdrop-filter: blur(10px);
    -webkit-mask-image: linear-gradient(180deg, #000 45%, transparent 100%);
            mask-image: linear-gradient(180deg, #000 45%, transparent 100%);
    opacity: 0; transition: opacity .35s ease;
    pointer-events: none;
  }
  :host([desplazado])::before { opacity: 1; }

  /* Sobre una sección clara (.seccion--clara): velo claro, texto y emblema oscuros */
  :host([sobre-claro]) {
    --texto: #1C211F; --texto-2: #5A6360;
    --emblema-filtro: brightness(0) opacity(.82);
  }
  :host([sobre-claro])::before {
    background: linear-gradient(180deg, rgb(245 244 239 / .9) 0%, rgb(245 244 239 / .6) 55%, rgb(245 244 239 / 0) 100%);
  }
  :host([sobre-claro]) a.enlace { text-shadow: none; }

  nav {
    max-width: var(--ancho-max, 1440px); margin: 0 auto;
    padding: 18px var(--margen, 24px);
    display: flex; align-items: center; gap: clamp(24px, 4vw, 64px);
    transition: padding .3s ease;
  }
  :host([desplazado]) nav { padding-block: 10px; }

  .marca { flex: none; display: block; border-radius: 8px; }
  .marca kumandai-marca { --ancho: 150px; transition: width .3s ease; }
  :host([desplazado]) .marca kumandai-marca { --ancho: 118px; }

  ul {
    list-style: none; margin: 0; padding: 0;
    display: flex; gap: clamp(20px, 3vw, 48px);
    flex: 1;
  }

  /* Enlace de solo texto; el activo se marca con una línea fina sobre la línea de la barra */
  a.enlace {
    position: relative; display: block;
    padding: 12px 0 14px;
    color: var(--texto-2, #AEB5B4); text-decoration: none;
    font-family: var(--fuente-ui, Inter, system-ui, sans-serif);
    font-size: 14px; font-weight: 600; letter-spacing: .02em; white-space: nowrap;
    /* sombra apenas perceptible: mantiene legibles los enlaces sobre la parte clara del cielo */
    text-shadow: 0 1px 10px rgb(23 26 25 / .55);
    transition: color .2s ease;
  }
  a.enlace::after {
    content: ""; position: absolute; left: 0; right: 0; bottom: -1px; height: 1px;
    background: var(--destacado, #B49B62);
    transform: scaleX(0); transform-origin: left;
    transition: transform .3s ease;
  }
  a.enlace[aria-current="true"] { color: var(--texto, #E3E2DC); }
  a.enlace[aria-current="true"]::after { transform: scaleX(1); }
  @media (hover: hover) {
    a.enlace:hover { color: var(--texto, #E3E2DC); }
  }
  /* Descargar: píldora pequeña a la derecha (la única acción de la barra) */
  li.li-pildora { margin-left: auto; align-self: center; }
  a.enlace.pildora {
    padding: 8px 18px; border-radius: 999px;
    background: #F4F3EE; color: #171A19; font-weight: 500;
    text-shadow: none;
    transition: background .2s ease, transform .2s ease;
  }
  a.enlace.pildora::after { display: none; }
  a.enlace.pildora[aria-current="true"] { color: #171A19; }
  :host([sobre-claro]) a.enlace.pildora { background: #1C211F; color: #F4F3EE; }
  @media (hover: hover) {
    a.enlace.pildora:hover { color: #171A19; background: #E8CD8C; }
    :host([sobre-claro]) a.enlace.pildora:hover { color: #171A19; }
  }

  /* En PC los enlaces de las secciones están abajo a la derecha de la portada (index.html):
     en la barra solo queda «Descargar». En pantallas angostas siguen en el menú. */
  @media (min-width: 1001px) {
    li:not(.li-pildora) { display: none; }
  }

  a:focus-visible, button:focus-visible { outline: 1px solid var(--destacado, #B49B62); outline-offset: 3px; }

  button.abrir {
    display: none; margin-left: auto;
    width: 44px; height: 44px; padding: 0;
    place-items: center;
    background: transparent; color: var(--texto, #E3E2DC);
    border: 1px solid ${LINEA_FUERTE}; cursor: pointer;
  }
  button.abrir svg { width: 20px; height: 20px; }

  /* Pantallas angostas: los enlaces pasan a un panel desplegable */
  @media (max-width: 1000px) {
    nav { flex-wrap: wrap; gap: 0; padding-block: 12px; }
    .marca kumandai-marca, :host([desplazado]) .marca kumandai-marca { --ancho: 112px; }
    button.abrir { display: grid; }
    ul {
      flex-basis: 100%; flex-direction: column; gap: 4px;
      margin-top: 12px; padding: 10px 0 4px;
      border-bottom: 0; border-top: 1px solid ${LINEA};
    }
    :host(:not([abierto])) ul { display: none; }
    :host([abierto]) {
      background: rgb(23 26 25 / .88);
      -webkit-backdrop-filter: blur(14px); backdrop-filter: blur(14px);
      border-bottom-color: ${LINEA};
    }
    :host([sobre-claro][abierto]) { background: rgb(245 244 239 / .94); }
    a.enlace { padding: 14px 0 14px 16px; font-size: 15px; }
    /* En la lista vertical, la marca del activo es una línea fina a la izquierda */
    a.enlace::after { left: 0; right: auto; top: 10px; bottom: 10px; width: 1px; height: auto; transform: scaleY(0); transform-origin: top; }
    a.enlace[aria-current="true"]::after { transform: scaleY(1); }
    li.li-pildora { margin: 10px 0 6px 16px; align-self: flex-start; }
    a.enlace.pildora { padding: 10px 22px; }
  }

  @media (prefers-reduced-motion: reduce) {
    :host::before, nav, a.enlace, a.enlace::after, .marca kumandai-marca { transition: none; }
  }
`;

class KumandaiNav extends HTMLElement {
  #observador;
  #alDesplazar = () => this.toggleAttribute("desplazado", window.scrollY > 24);

  constructor() {
    super();
    const raiz = this.attachShadow({ mode: "open" });
    raiz.innerHTML = `
      <style>${estilos}</style>
      <nav aria-label="Principal">
        <a class="marca" href="#${SECCIONES[0].id}" aria-label="KumandAI, inicio"><kumandai-marca></kumandai-marca></a>
        <button class="abrir" type="button" aria-expanded="false" aria-controls="enlaces" aria-label="Abrir menú">${icono("menu")}</button>
        <ul id="enlaces">
          ${SECCIONES.map((s) => `<li${s.boton ? ' class="li-pildora"' : ""}><a class="enlace${s.boton ? " pildora" : ""}" href="#${s.id}" data-id="${s.id}">${s.texto.replace("KumandAI", '<span translate="no">KumandAI</span>')}</a></li>`).join("")}
        </ul>
      </nav>`;

    raiz.querySelector("button.abrir").addEventListener("click", () => this.#alternarMenu());
    raiz.querySelector("ul").addEventListener("click", (e) => {
      if (e.target.closest("a")) this.#alternarMenu(false);
    });
  }

  connectedCallback() {
    this.#alDesplazar();
    window.addEventListener("scroll", this.#alDesplazar, { passive: true });
    this.#vigilarSecciones();
    this.#vigilarClaras();
  }

  disconnectedCallback() {
    window.removeEventListener("scroll", this.#alDesplazar);
    this.#observador?.disconnect();
    this.#observadorClaras?.disconnect();
  }

  #alternarMenu(abrir = !this.hasAttribute("abierto")) {
    this.toggleAttribute("abierto", abrir);
    const boton = this.shadowRoot.querySelector("button.abrir");
    boton.setAttribute("aria-expanded", String(abrir));
    boton.setAttribute("aria-label", abrir ? "Cerrar menú" : "Abrir menú");
    boton.innerHTML = icono(abrir ? "cerrar" : "menu");
  }

  #marcarActivo(id) {
    for (const a of this.shadowRoot.querySelectorAll("a.enlace")) {
      a.setAttribute("aria-current", String(a.dataset.id === id));
    }
  }

  /* La sección activa es la que cruza la franja central de la pantalla. */
  #vigilarSecciones() {
    const secciones = SECCIONES.map((s) => document.getElementById(s.id)).filter(Boolean);
    this.#marcarActivo(SECCIONES[0].id);
    this.#observador = new IntersectionObserver(
      (entradas) => {
        for (const e of entradas) if (e.isIntersecting) this.#marcarActivo(e.target.id);
      },
      { rootMargin: "-45% 0px -50% 0px" }
    );
    secciones.forEach((s) => this.#observador.observe(s));
  }

  /* ¿La barra está encima de algo claro (sección blanca o cielo de la portada, marcados con
     .seccion--clara o [data-fondo-claro])? Se mira solo la franja superior (8 %). */
  #vigilarClaras() {
    const claras = document.querySelectorAll(".seccion--clara, [data-fondo-claro]");
    if (!claras.length) return;
    const debajo = new Set();
    this.#observadorClaras = new IntersectionObserver((entradas) => {
      for (const e of entradas) e.isIntersecting ? debajo.add(e.target) : debajo.delete(e.target);
      this.toggleAttribute("sobre-claro", debajo.size > 0);
    }, { rootMargin: "0px 0px -92% 0px" });
    claras.forEach((s) => this.#observadorClaras.observe(s));
  }
  #observadorClaras;
}

customElements.define("kumandai-nav", KumandaiNav);

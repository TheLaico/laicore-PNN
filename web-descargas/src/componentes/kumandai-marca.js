/**
 * <kumandai-marca>: emblema del nevado + nombre "KumandAI".
 *
 * Única responsabilidad: mostrar la marca. No sabe dónde se usa (navegación, portada...).
 * Atributos:
 *   ancho   ancho del bloque en px (por defecto 240). Todo escala a partir de él.
 *   sin-texto   muestra solo el emblema (favicon, tamaños pequeños).
 * Colores: toma los tokens --texto, --texto-2 y --destacado si la página los define.
 */
const EMBLEMA = new URL("../assets/marca/kumandai-emblema.webp", import.meta.url).href;

const plantilla = document.createElement("template");
plantilla.innerHTML = `
  <style>
    :host {
      --ancho: 240px;
      display: inline-flex;
      flex-direction: column;
      align-items: center;
      width: var(--ancho);
      font-family: Montserrat, Poppins, "Segoe UI", system-ui, sans-serif;
      line-height: 1;
    }
    /* --emblema-filtro: quien usa la marca puede oscurecer el emblema (p. ej. sobre fondo claro) */
    img { display: block; width: 100%; height: auto; filter: var(--emblema-filtro, none); transition: filter .3s ease; }
    .nombre {
      margin-top: calc(var(--ancho) * .03);
      font-size: calc(var(--ancho) * .16);
      font-weight: 600;
      letter-spacing: -.01em;
      color: var(--texto, #E3E2DC);
    }
    /* «AI» siempre blanco y en negrita; una sombra suave lo separa del cielo claro */
    .nombre span { color: #FFFFFF; font-weight: 700; text-shadow: 0 1px 3px rgb(14 16 15 / .45); }
    :host([sin-texto]) .nombre { display: none; }
  </style>
  <img src="${EMBLEMA}" alt="" width="1200" height="365">
  <div class="nombre" translate="no">Kumand<span>AI</span></div>
`;

class KumandaiMarca extends HTMLElement {
  static observedAttributes = ["ancho"];

  constructor() {
    super();
    this.attachShadow({ mode: "open" }).append(plantilla.content.cloneNode(true));
  }

  connectedCallback() {
    this.setAttribute("role", "img");
    this.setAttribute("translate", "no"); // nombre propio: el traductor del navegador no lo toca
    this.setAttribute("aria-label", "KumandAI");
    this.#aplicarAncho();
  }

  attributeChangedCallback() {
    this.#aplicarAncho();
  }

  #aplicarAncho() {
    const ancho = Number(this.getAttribute("ancho"));
    if (ancho > 0) this.style.setProperty("--ancho", `${ancho}px`);
  }
}

customElements.define("kumandai-marca", KumandaiMarca);

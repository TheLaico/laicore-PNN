/**
 * <kumandai-pie>: pie de página con el aviso de app no oficial y los créditos de las fotos.
 * Los créditos vienen de datos/creditos.js; el componente solo los presenta.
 */
import { CREDITOS } from "../datos/creditos.js";

const estilos = `
  :host {
    display: block;
    background: var(--fondo, #171A19);
    border-top: 1px solid rgb(227 226 220 / .1);
    font-family: var(--fuente, system-ui, sans-serif);
    font-size: 12px; line-height: 1.7;
    color: var(--texto-2, #AEB5B4);
  }
  footer {
    max-width: var(--ancho-max, 1440px); margin: 0 auto;
    padding: 28px var(--margen, 24px) 36px;
    display: grid; gap: 6px;
  }
  p { margin: 0; opacity: .8; }
  a { color: inherit; text-underline-offset: 3px; text-decoration-color: rgb(174 181 180 / .4); }
  a:hover { color: var(--texto, #E3E2DC); }
  a:focus-visible { outline: 1px solid var(--destacado, #B49B62); outline-offset: 2px; }
`;

const enlace = (url, texto) => {
  const a = document.createElement("a");
  a.href = url; a.textContent = texto; a.target = "_blank"; a.rel = "noopener";
  return a;
};

class KumandaiPie extends HTMLElement {
  connectedCallback() {
    if (this.shadowRoot) return;
    const raiz = this.attachShadow({ mode: "open" });
    raiz.innerHTML = `<style>${estilos}</style><footer>
      <p><span translate="no">KumandAI</span> es un proyecto de hackatón. No es una aplicación oficial de Parques Nacionales Naturales de Colombia.</p>
    </footer>`;
    const pie = raiz.querySelector("footer");
    // Los créditos se arman con nodos de texto, nunca con HTML
    for (const c of CREDITOS) {
      const p = document.createElement("p");
      p.append(`${c.que} · `, enlace(c.fuente, c.autor), " · ", enlace(c.urlLicencia, c.licencia), ` · ${c.cambios}.`);
      pie.append(p);
    }
  }
}

customElements.define("kumandai-pie", KumandaiPie);

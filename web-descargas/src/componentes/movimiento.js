/**
 * Movimiento de la portada y la galería (opcional: la página se ve completa sin esto).
 *   1. Descenso en dron: las 4 capas del fondo suben a distinta velocidad según el scroll
 *      (la más cercana, más rápido y un poco más grande), y el título se apaga.
 *   2. Entrada escalonada de las fotos de la galería al aparecer en pantalla.
 *   3. Enlaces de las secciones (solo PC): quietos abajo durante el descenso; luego suben con la
 *      página y se quedan pegados en la barra.
 * Si la persona pidió menos movimiento, 1 y 2 no se hacen (3 sí: solo sigue al scroll).
 */
const menosMovimiento = matchMedia("(prefers-reduced-motion: reduce)").matches;

/* Cuánto sube (en % del alto de pantalla) y cuánto crece cada capa al final del descenso.
   Más cerca = más movimiento; el cielo casi no se mueve.
   sigue: al pasar a la galería la loma de adelante sube con la página; las demás capas la
   acompañan con esta fracción de su recorrido, así todo el paisaje se va junto (en profundidad). */
const CAPAS = [
  { sel: ".capa--cielo",  sube: 2,  crece: 0,    sigue: 0.15 },
  { sel: ".capa--atras",  sube: 6,  crece: 0.02, sigue: 0.3 },
  { sel: ".capa--medio",  sube: 13, crece: 0.05, sigue: 0.55 },
  { sel: ".capa--frente", sube: 24, crece: 0.1,  sigue: 1 },
];

/* 3. Enlaces de las secciones (solo PC). Se quedan quietos abajo a la derecha, en la fila de
   «Desliza», mientras dura el descenso. Cuando la portada termina suben con la página, como
   cualquier contenido, y al llegar a la barra se quedan pegados en ella, a la izquierda de
   «Descargar» (en el último tramo se corren hacia ese lugar). Todo depende solo del scroll. */
const viajeros = document.querySelector(".enlaces-viajeros");
const barra = document.querySelector("kumandai-nav");
const pieDatos = document.querySelector(".portada-pie");
const portadaAlta = document.querySelector(".seccion--portada");
const TRAMO_CORRIDA = 160; // px finales del recorrido en los que se corren hacia «Descargar»
const colocarEnlaces = () => {
  if (!viajeros || getComputedStyle(viajeros).display === "none") return;
  const pildora = barra?.shadowRoot?.querySelector("a.pildora");
  if (!pildora || !portadaAlta) return;
  const p = pildora.getBoundingClientRect();
  const w = viajeros.offsetWidth, h = viajeros.offsetHeight;
  const abajo = pieDatos ? parseFloat(getComputedStyle(pieDatos).paddingBottom) : 32;
  const x0 = p.right - w, y0 = innerHeight - abajo - h + 6;           // abajo, en la fila de datos
  const x1 = p.left - 40 - w, y1 = p.top + p.height / 2 - h / 2;        // en la barra
  // cuánto ha subido la página desde que terminó el descenso
  const finPortada = Math.max(0, portadaAlta.offsetHeight - innerHeight);
  const subido = Math.max(0, scrollY - finPortada);
  const y = Math.max(y1, y0 - subido);
  const falta = y - y1;                                                   // px hasta la barra
  const t = Math.min(1, Math.max(0, 1 - falta / TRAMO_CORRIDA));
  const e = t * t * (3 - 2 * t);
  viajeros.style.transform = `translate3d(${x0 + (x1 - x0) * e}px, ${y}px, 0)`;
  viajeros.classList.add("colocados");
  viajeros.classList.toggle("sobre-claro", falta < 1 && barra.hasAttribute("sobre-claro"));
};
if (barra && viajeros) {
  let pendienteEnlaces = false;
  const alScroll = () => {
    if (!pendienteEnlaces) { pendienteEnlaces = true; requestAnimationFrame(() => { pendienteEnlaces = false; colocarEnlaces(); }); }
  };
  addEventListener("scroll", alScroll, { passive: true });
  addEventListener("resize", alScroll);
  // la barra cambia de alto al bajar (desplazado) y de color (sobre-claro): seguirla un momento
  new MutationObserver(() => {
    const fin = performance.now() + 450;
    const paso = () => { colocarEnlaces(); if (performance.now() < fin) requestAnimationFrame(paso); };
    requestAnimationFrame(paso);
  }).observe(barra, { attributes: true, attributeFilter: ["desplazado", "sobre-claro"] });
  colocarEnlaces();
}

if (!menosMovimiento) {
  // 1. Descenso: solo transform y opacity (no recalculan el diseño).
  const portada = document.querySelector(".seccion--portada");
  const centro = document.querySelector("[data-parallax]");
  const pie = document.querySelector(".portada-pie");
  const capas = CAPAS.map((c) => ({ ...c, el: document.querySelector(c.sel) })).filter((c) => c.el);
  const galeriaArriba = document.querySelector(".galeria");
  // Fila (en fracción del ancho mostrado de la foto) donde el fundido de la loma ya es negro
  // puro. Debe coincidir con el .69 de .capa--frente::after en fondo.css.
  const NEGRO_LOMA = 0.69;

  if (portada && capas.length) {
    // El avance real sigue al scroll con un poco de inercia: el descenso se siente suave, como
    // un dron, y no a saltos de rueda del ratón.
    let objetivo = 0, actual = 0, animando = false;

    const leerObjetivo = () => {
      const recorrido = portada.offsetHeight - innerHeight;
      objetivo = recorrido > 0 ? Math.min(1, Math.max(0, scrollY / recorrido)) : 0;
    };

    const pintar = () => {
      actual += (objetivo - actual) * 0.12;
      if (Math.abs(objetivo - actual) < 0.0005) actual = objetivo;
      const alto = innerHeight;
      // Al salir de la portada, la loma de adelante sigue subiendo pegada a la galería: su pie
      // negro queda siempre por encima del negro propio de la galería, así el negro «es» la
      // loma y no una cortina que tapa las montañas. Las capas de atrás la acompañan más lento.
      let sigue = 0;
      const frente = capas.find((c) => c.sel === ".capa--frente");
      if (frente && galeriaArriba) {
        const cg = getComputedStyle(galeriaArriba);
        const arriba = galeriaArriba.getBoundingClientRect().top;
        const ancho = Math.max(innerWidth, alto * 16 / 9);
        const yFrente = (-frente.sube / 100) * alto * actual;
        const negro = alto + (ancho * NEGRO_LOMA - alto) * (1 + frente.crece * actual) + yFrente; // fila negra en pantalla
        // sube a la par del contenido desde que acaba la portada, hasta que el negro llena la pantalla
        sigue = Math.min(0, Math.max(arriba - alto, -negro));
        // y nunca por debajo del negro propio de la galería (pantallas muy anchas)
        const limite = arriba + parseFloat(cg.paddingTop) - parseFloat(cg.getPropertyValue("--antes") || 0);
        if (limite < negro + sigue) sigue = Math.max(limite - negro, -negro);
      }
      for (const c of capas) {
        const y = (-c.sube / 100) * alto * actual + sigue * c.sigue;
        const escala = 1 + c.crece * actual;
        c.el.style.transform = `translate3d(0, ${y}px, 0) scale(${escala})`;
      }
      if (centro) {
        // El título no se apaga: queda quieto en el cielo (baja apenas) y la loma, que va encima
        // y sube más rápido, lo tapa. Al acabar la portada la escena sube con la página, pero el
        // título se queda en su sitio (compensa ese scroll) hasta que la loma y su negro lo cubren.
        const pasado = galeriaArriba ? Math.max(0, alto - galeriaArriba.getBoundingClientRect().top) : 0;
        centro.style.transform = `translate3d(0, ${actual * alto * 0.04 + pasado}px, 0) scale(${1 - actual * 0.04})`;
      }
      // los datos de las esquinas se apagan primero, para no quedar flotando sobre el descenso
      if (pie) {
        const op = Math.max(0, 1 - actual * 5);
        pie.style.opacity = String(op);
        pie.style.visibility = op < 0.02 ? "hidden" : ""; // apagado: que sus enlaces no se puedan pulsar
      }
      if (actual !== objetivo) requestAnimationFrame(pintar);
      else animando = false;
    };

    // Después de la portada el avance ya está en 1, pero la loma sigue a la galería en cada scroll
    const alMover = () => {
      leerObjetivo();
      if (!animando) { animando = true; requestAnimationFrame(pintar); }
    };
    addEventListener("scroll", alMover, { passive: true });
    addEventListener("resize", alMover);
    leerObjetivo();
    actual = objetivo; // al recargar a mitad de página, sin animar desde arriba
    animando = true;
    pintar();
  }

  // 2. Entrada escalonada de la galería
  const galeria = document.querySelector(".galeria");
  if (galeria && "IntersectionObserver" in window) {
    galeria.querySelectorAll(".galeria-foto").forEach((f, i) => f.style.setProperty("--i", i));
    galeria.toggleAttribute("data-entrada", true);
    const obs = new IntersectionObserver((entradas) => {
      if (entradas.some((e) => e.isIntersecting)) {
        galeria.classList.add("visible");
        obs.disconnect();
      }
    }, { rootMargin: "0px 0px -15% 0px" });
    obs.observe(galeria.querySelector(".galeria-fotos"));
  }
}

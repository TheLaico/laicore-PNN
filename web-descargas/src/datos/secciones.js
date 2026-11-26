/**
 * Secciones de la página. Agregar, quitar o renombrar un apartado se hace solo aquí:
 * la navegación se construye a partir de esta lista.
 *   id     → id del <section> en index.html (y ancla #id)
 *   texto  → lo que se lee en la barra
 */
export const SECCIONES = [
  { id: "inicio", texto: "Inicio" },
  { id: "acerca", texto: "Acerca de KumandAI" },
  { id: "caracteristicas", texto: "Características" },
  { id: "descargar", texto: "Descargar", boton: true }, // boton: se ve como píldora a la derecha
];

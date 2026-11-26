/**
 * Iconos de trazo fino (24×24, línea de 1.5, color = currentColor).
 * Solo devuelve el SVG como texto; quien lo usa decide tamaño y color.
 */
const TRAZOS = {
  menu: '<path d="M4 7h16M4 12h16M4 17h16"/>',
  cerrar: '<path d="M6 6l12 12M18 6 6 18"/>',
  // Funciones de la app
  pulso: '<path d="M12 20s-7-4.4-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.6-7 10-7 10z"/><path d="M5.5 12h3l1.5-2.5 2 5 1.5-2.5h5"/>',
  altitud: '<path d="M2.5 19.5 9 9l3.5 5.5 2-3 5 8z"/><path d="M18 4v6M15.8 6.2 18 4l2.2 2.2"/>',
  reloj: '<circle cx="12" cy="12" r="8.5"/><path d="M12 7.5V12l3 2"/>',
  hoja: '<path d="M5 19c0-8 5-13.5 14-14 .3 9-5.2 14-13 14"/><path d="M5 19c2.5-4 5.5-7 9-9"/>',
  // Descarga
  descarga: '<path d="M12 4v11"/><path d="m7.5 10.5 4.5 4.5 4.5-4.5"/><path d="M4.5 19.5h15"/>',
  flecha: '<path d="m9.5 6 6 6-6 6"/>',
  escudo: '<path d="M12 3.5 19 6v5.5c0 4.3-3 7.6-7 9-4-1.4-7-4.7-7-9V6z"/><path d="m9 12 2 2 4-4"/>',
  android: '<path d="M6.5 10.5h11v6.5a1.5 1.5 0 0 1-1.5 1.5H8a1.5 1.5 0 0 1-1.5-1.5z"/><path d="M6.5 9.5a5.5 5.5 0 0 1 11 0z"/><path d="M8.5 5 7.3 3.5M15.5 5l1.2-1.5"/><circle cx="10" cy="7.5" r=".4"/><circle cx="14" cy="7.5" r=".4"/>',
};

export function icono(nombre) {
  const trazo = TRAZOS[nombre];
  if (!trazo) throw new Error(`Icono desconocido: ${nombre}`);
  return `<svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${trazo}</svg>`;
}

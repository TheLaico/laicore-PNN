// Utilidades compartidas por las pantallas de la estación.

/** Llama a la API y devuelve el JSON. Lanza un Error con un mensaje legible si falla. */
async function api(ruta, opciones = {}) {
  const resp = await fetch(ruta, {
    headers: { "Content-Type": "application/json" },
    ...opciones,
    body: opciones.body ? JSON.stringify(opciones.body) : undefined,
  });
  if (resp.ok) return resp.json();
  let mensaje = `Error ${resp.status}`;
  try {
    const datos = await resp.json();
    if (typeof datos.detail === "string") mensaje = datos.detail;
    else if (Array.isArray(datos.detail)) mensaje = traducirValidacion(datos.detail[0]);
  } catch (_) { /* respuesta sin JSON */ }
  throw new Error(mensaje);
}

const CAMPOS = {
  responsable: "el nombre del responsable",
  personas: "el número de personas",
  sendero: "el sendero",
  contacto: "el contacto",
  regreso_estimado: "la hora de regreso",
};

function traducirValidacion(error) {
  const campo = CAMPOS[error?.loc?.at(-1)] ?? "un dato";
  return `Revisa ${campo}.`;
}

/** "14:05" a partir de un ISO con zona. */
function horaCorta(iso) {
  return iso ? iso.slice(11, 16) : "—";
}

/** "1 h 05 min" */
function duracion(minutos) {
  const h = Math.floor(minutos / 60);
  const m = minutos % 60;
  if (!h) return `${m} min`;
  return `${h} h ${String(m).padStart(2, "0")} min`;
}

function escapar(texto) {
  const d = document.createElement("div");
  d.textContent = texto ?? "";
  return d.innerHTML;
}

"""Arma la base de conocimiento con la que la IA del celular responde preguntas (sin internet).

Lee los documentos de documentos/ (.md, .txt y .pdf) y el catálogo ../especies/especies.json,
los corta en fragmentos cortos y los guarda en fragmentos.json. El build de la app lo copia
dentro del APK; ahí la app busca los fragmentos que tienen que ver con la pregunta (BM25) y
se los pasa al modelo Gemma para que responda solo con esa información.

- .md: un fragmento por sección "## …" (si es muy larga, se parte por párrafos).
- .txt / .pdf: por párrafos, juntando hasta ~900 caracteres. Para .pdf hace falta `pip install pypdf`.

Uso:  python construir.py
"""
import json
import re
from pathlib import Path

AQUI = Path(__file__).parent
DOCS = AQUI / "documentos"
SALIDA = AQUI / "fragmentos.json"
ESPECIES = AQUI.parent / "especies" / "especies.json"
MAX = 900


def partir(texto: str) -> list[str]:
    """Junta párrafos hasta ~MAX caracteres."""
    trozos, actual = [], ""
    for p in (x.strip() for x in re.split(r"\n\s*\n", texto)):
        if not p:
            continue
        if actual and len(actual) + len(p) > MAX:
            trozos.append(actual)
            actual = ""
        actual = f"{actual}\n{p}".strip()
    if actual:
        trozos.append(actual)
    return trozos


def desde_markdown(f: Path) -> list[dict]:
    texto = f.read_text(encoding="utf-8")
    m = re.search(r"^#\s+(.+)$", texto, re.M)
    doc = m.group(1).strip() if m else f.stem
    sal = []
    for sec in re.split(r"^##\s+", texto, flags=re.M)[1:]:
        titulo, _, cuerpo = sec.partition("\n")
        for t in partir(cuerpo):
            sal.append({"fuente": doc, "titulo": titulo.strip(), "texto": t})
    if not sal:   # documento sin secciones
        sal = [{"fuente": doc, "titulo": doc, "texto": t} for t in partir(re.sub(r"^#.*$", "", texto, flags=re.M))]
    return sal


def desde_texto(f: Path, texto: str) -> list[dict]:
    return [{"fuente": f.stem, "titulo": f.stem, "texto": t} for t in partir(texto)]


def desde_pdf(f: Path) -> list[dict]:
    try:
        from pypdf import PdfReader
    except ImportError:
        print(f"  (omitido {f.name}: instala pypdf para leer PDF)")
        return []
    texto = "\n\n".join(p.extract_text() or "" for p in PdfReader(f).pages)
    return desde_texto(f, texto)


def desde_especies() -> list[dict]:
    """Una ficha por especie del catálogo (misma fuente que usa la tarjeta de la app)."""
    cat = json.loads(ESPECIES.read_text(encoding="utf-8"))
    sal = []
    for e in cat["especies"]:
        que = {"ave": "un ave", "mamífero": "un mamífero", "planta": "una planta"}.get(e["grupo"], e["grupo"])
        # Los rasgos traen palabras en MAYÚSCULAS para el modelo de visión; aquí se leen mejor en minúscula.
        rasgos = re.sub(r"\b[A-ZÁÉÍÓÚÑ]{2,}\b", lambda m: m.group(0).lower(), e["rasgos"])
        partes = [
            f"{e['nombre']} ({e['cientifico']}) es {que} del Parque Los Nevados.",
            f"Cómo reconocerlo: {rasgos}.",
            f"Estado: {e['estado']}.",
            e["dato"],
        ]
        if e.get("consejos"):
            partes.append("Cómo comportarse: " + " ".join(e["consejos"]))
        sal.append({"fuente": "Catálogo de especies", "titulo": e["nombre"], "texto": " ".join(partes)})
    return sal


def main():
    frags = []
    for f in sorted(DOCS.iterdir()):
        suf = f.suffix.lower()
        if suf == ".md":
            frags += desde_markdown(f)
        elif suf == ".txt":
            frags += desde_texto(f, f.read_text(encoding="utf-8"))
        elif suf == ".pdf":
            frags += desde_pdf(f)
    frags += desde_especies()
    for i, fr in enumerate(frags):
        fr["id"] = i
    SALIDA.write_text(json.dumps({"fragmentos": frags}, ensure_ascii=False, indent=1), encoding="utf-8")
    fuentes = sorted({f["fuente"] for f in frags})
    print(f"{len(frags)} fragmentos de {len(fuentes)} fuentes -> {SALIDA.name}")
    for s in fuentes:
        print("  -", s, sum(1 for f in frags if f["fuente"] == s))


if __name__ == "__main__":
    main()

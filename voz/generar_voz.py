"""Pregraba con ElevenLabs los textos fijos que la app lee en voz alta.

La app funciona sin internet, así que la voz no se puede generar en el momento: se graban antes
y van dentro del APK.

Todo con un mismo tono, cercano y tranquilo (eleven_multilingual_v2):
- Especies: UNA toma por especie y variante (segura / "posiblemente"), con el guion hablado de
  guiones.json (no la ficha leída tal cual). La clave de una toma es la de "especie\\n<frase>", con la
  frase = título, dato y consejo de la tarjeta unidos por saltos de línea (igual que VozGrabada en la app).
- Triaje: un FRAGMENTO por texto (título, mensaje, cada acción, aviso) que la app reproduce en orden:
  así cualquier combinación de reglas queda cubierta.

Si algo que la app quiere decir no tiene audio (p. ej. un texto nuevo), la app usa la voz del
sistema para la frase completa, para no mezclar dos voces.

Uso:  python generar_voz.py            (graba lo que falta o cuyo guion cambió)
      python generar_voz.py --simular  (muestra qué grabaría y cuántos caracteres gasta)

La clave se lee de la variable ELEVENLABS_API_KEY o de la línea que empieza por sk_ en ../key.md
(no se imprime). Salida: audios/<clave>.mp3 e indice.json. La clave = primeros 16 caracteres del
SHA-1 del texto sin espacios al borde (la app calcula la misma).
"""
import argparse
import hashlib
import json
import os
import time
import urllib.error
import urllib.request
from pathlib import Path

AQUI = Path(__file__).parent
RAIZ = AQUI.parent
AUDIOS = AQUI / "audios"
INDICE = AQUI / "indice.json"
GUIONES = AQUI / "guiones.json"

VOZ = "pKLbIquQxrb0w4VGBvlq"          # Lis Acevedo: colombiana, clara y dinámica
FORMATO = "mp3_44100_64"              # voz clara y archivos livianos (~8 KB por segundo)
# estilo -> (modelo, ajustes). Un solo estilo: calma y claridad.
ESTILOS = {
    "sereno": ("eleven_multilingual_v2",
               {"stability": 0.5, "similarity_boost": 0.75, "style": 0.2, "use_speaker_boost": True}),
}

# Debe coincidir con IdentificadorEspecies.NO_RECONOZCO (app-android).
NO_RECONOZCO = "No reconozco esta especie. Pregúntale a un guardaparques."


def clave(texto: str) -> str:
    return hashlib.sha1(texto.strip().encode("utf-8")).hexdigest()[:16]


def frase(partes: list[str]) -> str:
    """Igual que VozGrabada.frase (app): las partes unidas por saltos de línea."""
    return "\n".join(p.strip() for p in partes)


def toma(partes: list[str], guion: str) -> dict:
    """Toma completa de una especie: la clave sale de lo que muestra la tarjeta (igual que en la app),
    lo que se graba es el guion hablado."""
    return {"texto": f"especie\n{frase(partes)}", "guion": guion, "estilo": "sereno"}


def tomas() -> list[dict]:
    """Todo lo que la app puede decir: {texto (lo que pide la app), guion (lo que se graba), estilo}."""
    g = json.loads(GUIONES.read_text(encoding="utf-8"))
    sal = [toma([NO_RECONOZCO], g["no_reconozco"])]
    sueltos = []
    esp = json.loads((RAIZ / "especies/especies.json").read_text(encoding="utf-8"))
    for e in esp["especies"]:
        s = g["especies"].get(e["id"])
        if s is None or not all(k in s for k in ("intro", "dudoso", "cuerpo")):
            raise SystemExit(f"Falta el guion de {e['id']} (intro, dudoso y cuerpo) en guiones.json")
        cola = [e["dato"]] + e.get("consejos", [])[:1]
        segura, dudosa = [e["nombre"], *cola], [f"Posiblemente: {e['nombre']}", *cola]
        sal.append(toma(segura, f"{s['intro']} {s['cuerpo']}"))
        sal.append(toma(dudosa, f"{s['dudoso']} {s['cuerpo']}"))
    tx = json.loads((RAIZ / "triaje/textos.json").read_text(encoding="utf-8"))
    sueltos.append(tx["aviso"])
    for n in tx["niveles"].values():
        sueltos += [n["titulo"], n["mensaje"], *n["acciones"]]
    for acciones in tx["condiciones"].values():
        sueltos += acciones
    sal += [{"texto": t.strip(), "guion": t.strip(), "estilo": "sereno"} for t in sueltos if t.strip()]
    vistas, unicas = set(), []
    for t in sal:
        if t["texto"] not in vistas:
            vistas.add(t["texto"])
            unicas.append(t)
    return unicas


def leer_clave_api() -> str:
    k = os.environ.get("ELEVENLABS_API_KEY")
    if not k:
        lineas = (RAIZ / "key.md").read_text(encoding="utf-8").splitlines()
        k = next((l.strip() for l in lineas if l.strip().startswith("sk_")), "")
    if not k:
        raise SystemExit("Falta la clave de ElevenLabs (ELEVENLABS_API_KEY o ../key.md)")
    return k


def grabar(texto: str, estilo: str, api: str) -> bytes:
    modelo, ajustes = ESTILOS[estilo]
    cuerpo = json.dumps({"text": texto, "model_id": modelo, "language_code": "es",
                         "voice_settings": ajustes}).encode("utf-8")
    req = urllib.request.Request(
        f"https://api.elevenlabs.io/v1/text-to-speech/{VOZ}?output_format={FORMATO}",
        data=cuerpo, method="POST",
        headers={"xi-api-key": api, "Content-Type": "application/json", "Accept": "audio/mpeg"})
    for intento in range(4):
        try:
            with urllib.request.urlopen(req, timeout=180) as r:
                return r.read()
        except urllib.error.HTTPError as e:
            if e.code in (429, 500, 502, 503) and intento < 3:
                time.sleep(5 * (intento + 1))
                continue
            raise SystemExit(f"ElevenLabs respondió {e.code}: {e.read()[:300]!r}")
    raise SystemExit("ElevenLabs no respondió")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--simular", action="store_true")
    args = ap.parse_args()

    AUDIOS.mkdir(exist_ok=True)
    todas = tomas()
    vigentes = {clave(t["texto"]): t for t in todas}
    indice = json.loads(INDICE.read_text(encoding="utf-8")) if INDICE.exists() else {}
    # Si cambió la voz, todo se vuelve a grabar (si no, quedarían dos voces mezcladas).
    previo = indice.get("tomas", {}) if indice.get("voz") == VOZ else {}
    hecho = {k: v for k, v in previo.items() if (AUDIOS / f"{k}.mp3").exists()}

    def al_dia(t: dict) -> bool:
        h = hecho.get(clave(t["texto"]))
        return h is not None and h.get("guion") == t["guion"] and h.get("estilo") == t["estilo"]

    def guardar_indice():
        INDICE.write_text(json.dumps({"voz": VOZ, "tomas": {k: v for k, v in hecho.items() if k in vigentes}},
                                     ensure_ascii=False, indent=1), encoding="utf-8")

    # Se graba lo que no tiene audio o cuyo guion o modelo cambió.
    faltan = [t for t in todas if not al_dia(t)]
    print(f"{len(todas)} tomas; faltan {len(faltan)} ({sum(len(t['guion']) for t in faltan)} caracteres)")
    if args.simular:
        return
    if faltan:
        api = leer_clave_api()
        for i, t in enumerate(faltan, 1):
            k = clave(t["texto"])
            (AUDIOS / f"{k}.mp3").write_bytes(grabar(t["guion"], t["estilo"], api))
            hecho[k] = t
            guardar_indice()
            print(f"  {i}/{len(faltan)} [{t['estilo']}] {t['guion'][:70]}", flush=True)

    # Los audios de textos que ya no existen se borran.
    for f in AUDIOS.glob("*.mp3"):
        if f.stem not in vigentes:
            f.unlink()
    guardar_indice()
    print("Índice:", INDICE)


if __name__ == "__main__":
    main()

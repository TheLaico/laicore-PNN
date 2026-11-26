"""Mide qué dice el clasificador ante animales domésticos (perro, vaca, caballo…).

Lo correcto es "No la reconozco": que gane "otro" o que la mejor especie quede bajo el 25 %,
igual que decide la app (IdentificadorEspecies.kt). Usa el mismo preprocesamiento que la app:
lado corto a 224 y recorte central.

Uso:  python evaluar_domesticos.py [--modelo ../especies/clasificador.onnx] [--solo-validacion]
      --solo-validacion: solo las fotos que el entrenamiento NO vio (el ~15 % de validación).
"""
import argparse
import csv
import json
import zlib
from collections import Counter, defaultdict
from pathlib import Path

import numpy as np
import onnxruntime as ort
from PIL import Image

AQUI = Path(__file__).parent
DATOS = AQUI / "datos"
UMBRAL_MINIMO = 0.25   # IdentificadorEspecies.UMBRAL_MINIMO
DOMESTICOS = {"Canis familiaris": "perro", "Bos taurus": "vaca", "Equus caballus": "caballo",
              "Felis catus": "gato", "Ovis aries": "oveja", "Capra hircus": "cabra",
              "Equus asinus": "burro", "Gallus gallus": "gallina", "Lama glama": "llama",
              "Cavia porcellus": "cuy"}


def es_validacion(foto: Path) -> bool:   # igual que entrenar.py
    return zlib.crc32(foto.stem.split("_")[0].encode()) % 100 < 15


def comun(taxon: str) -> str | None:
    """'Canis familiaris' o una subespecie ('Gallus gallus domesticus') -> nombre común."""
    for t, c in DOMESTICOS.items():
        if taxon == t or taxon.startswith(t + " "):
            return c
    return None


def preparar(f: Path, tam: int) -> np.ndarray:
    im = Image.open(f).convert("RGB")
    lado = min(im.size)
    x0, y0 = (im.width - lado) // 2, (im.height - lado) // 2
    im = im.crop((x0, y0, x0 + lado, y0 + lado)).resize((tam, tam), Image.BILINEAR)
    return (np.asarray(im, dtype=np.float32) / 255.0).transpose(2, 0, 1)[None]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--modelo", default=str(AQUI.parent / "especies" / "clasificador.onnx"))
    ap.add_argument("--solo-validacion", action="store_true")
    args = ap.parse_args()

    modelo = Path(args.modelo)
    info = json.loads(modelo.with_suffix(".json").read_text(encoding="utf-8"))
    clases, tam = info["clases"], info["tam"]
    sesion = ort.InferenceSession(str(modelo), providers=["CPUExecutionProvider"])
    entrada = sesion.get_inputs()[0].name

    with open(DATOS / "creditos.csv", encoding="utf-8") as f:
        fotos = [(DATOS / r["archivo"], comun(r["taxon"])) for r in csv.DictReader(f)
                 if r["clase"] == "otro" and comun(r["taxon"])]
    if args.solo_validacion:
        fotos = [(f, c) for f, c in fotos if es_validacion(f)]

    bien, total = Counter(), Counter()
    confusiones = defaultdict(Counter)
    for f, animal in fotos:
        if not f.exists():
            continue
        p = sesion.run(None, {entrada: preparar(f, tam)})[0][0]
        i = int(p.argmax())
        total[animal] += 1
        if clases[i] == "otro" or p[i] < UMBRAL_MINIMO:
            bien[animal] += 1
        else:
            confusiones[animal][f"{clases[i]} ({'posiblemente' if p[i] < 0.45 else 'seguro'})"] += 1

    print(f"Modelo: {modelo.name} · {'solo validación' if args.solo_validacion else 'todas las fotos'}")
    for a in sorted(total, key=lambda a: -total[a]):
        peor = ", ".join(f"{k} ×{n}" for k, n in confusiones[a].most_common(3))
        print(f"  {a:8} {bien[a]:3}/{total[a]:<3} 'no la reconozco'   {peor}")
    print(f"  TOTAL    {sum(bien.values())}/{sum(total.values())} "
          f"({sum(bien.values()) / max(1, sum(total.values())):.0%})")


if __name__ == "__main__":
    main()

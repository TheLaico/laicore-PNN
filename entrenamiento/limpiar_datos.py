"""Quita de datos/ las fotos cuyo taxón no corresponde a su clase.

Uso:  python limpiar_datos.py           (muestra qué borraría)
      python limpiar_datos.py --borrar  (borra las fotos y sus filas en creditos.csv)

Una foto se queda si el género de su taxón (según creditos.csv) es uno de los géneros pedidos
para esa clase en descargar.TAXONES, o un sinónimo aceptado en SINONIMOS.
En "otro" se quitan los géneros que ahora son una clase.
"""
import argparse
import csv
from collections import Counter

from descargar import DATOS, GENEROS_PROPIOS, SINONIMOS, TAXONES


def generos_validos(clase: str) -> set[str]:
    return {t.split()[0].lower() for t in TAXONES[clase]} | SINONIMOS.get(clase, set())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--borrar", action="store_true")
    args = ap.parse_args()

    ruta = DATOS / "creditos.csv"
    with open(ruta, encoding="utf-8") as f:
        filas = list(csv.DictReader(f))
        campos = list(filas[0].keys())

    quedan, fuera = [], Counter()
    for fila in filas:
        clase = fila["clase"]
        genero = fila["taxon"].split(" ")[0].lower()
        # En "otro" no puede haber géneros que ahora son una clase (p. ej. Lupinus, que antes era trampa).
        propio_en_otro = clase == "otro" and genero in GENEROS_PROPIOS
        if (clase in TAXONES and genero not in generos_validos(clase)) or propio_en_otro:
            fuera[(clase, fila["taxon"].split(" ")[0])] += 1
            if args.borrar:
                (DATOS / fila["archivo"]).unlink(missing_ok=True)
        else:
            quedan.append(fila)

    for (clase, genero), n in sorted(fuera.items()):
        print(f"{clase:<20} {genero:<16} {n:>4}")
    print(f"Total fuera: {sum(fuera.values())} de {len(filas)}")

    if args.borrar:
        with open(ruta, "w", newline="", encoding="utf-8") as f:
            w = csv.DictWriter(f, fieldnames=campos)
            w.writeheader()
            w.writerows(quedan)
        print("Borradas. Ahora corre: python descargar.py")
    else:
        print("(simulación; agrega --borrar para aplicarlo)")


if __name__ == "__main__":
    main()

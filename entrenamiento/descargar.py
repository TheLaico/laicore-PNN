"""Descarga fotos de iNaturalist para entrenar el clasificador de flora y fauna.

Solo observaciones "research grade" con licencia libre (CC0, CC-BY, CC-BY-NC).
Guarda créditos en datos/creditos.csv.

Uso:  python descargar.py [--por-clase 300]
Se puede interrumpir y volver a correr: salta lo que ya está descargado.

Orden para cada especie (para que las fotos se parezcan a lo que verá un visitante del parque):
  1. observaciones de los Andes del norte (Colombia, Ecuador, Venezuela, Perú, Bolivia), 1 foto c/u;
  2. del resto del mundo, 1 foto c/u;
  3. si aún faltan (especies raras), hasta 3 fotos por observación (archivo <obs>_2.jpg, <obs>_3.jpg).

La clase "otro" lleva fauna y flora general de Colombia y además TRAMPAS: especies que se parecen a las
del catálogo (gallinazos, otras rapaces, otras bromelias, otros musgos…), para que el modelo aprenda a
no confundirlas.

Importante: cada taxón se busca por su id exacto de iNaturalist, no por nombre. Buscar por
nombre traía homónimos: "Polylepis" traía la mamba negra (Dendroaspis polylepis) y peces;
"Espeletia" traía girasoles de EE. UU. Además se descarta toda foto cuyo taxón no desciende
del pedido. Para limpiar datos viejos: python limpiar_datos.py
"""
import argparse
import csv
import json
import time
import urllib.parse
import urllib.request
from itertools import islice
from pathlib import Path

AQUI = Path(__file__).parent
DATOS = AQUI / "datos"
API = "https://api.inaturalist.org/v1/observations"
API_TAXA = "https://api.inaturalist.org/v1/taxa"
AGENTE = "nevados-clasificador/0.1 (proyecto educativo de hackatón)"
LICENCIAS = "cc0,cc-by,cc-by-nc"

# id del catálogo (especies/especies.json) -> taxones de iNaturalist, en orden de preferencia.
# Donde la especie tiene pocas fotos se completa con el género (se ven muy parecidas).
TAXONES = {
    "oso_andino": ["Tremarctos ornatus"],
    "danta_montana": ["Tapirus pinchaque"],
    "puma": ["Puma concolor"],
    "venado_cola_blanca": ["Odocoileus virginianus"],
    "conejo_paramo": ["Sylvilagus"],
    "condor_andino": ["Vultur gryphus"],
    "aguila_paramuna": ["Geranoaetus melanoleucus"],
    # Phalcoboenus se unió a Daptrius; se completa con los otros caracaras de montaña (muy parecidos)
    "caracara_paramuno": ["Daptrius carunculatus", "Daptrius megalopterus", "Daptrius albogularis", "Phalcoboenus"],
    "periquito_nevados": ["Bolborhynchus ferrugineifrons", "Bolborhynchus"],
    "chivito_nevados": ["Oxypogon"],
    "pato_torrentes": ["Merganetta armata"],
    "frailejon": ["Espeletia"],
    "polylepis": ["Polylepis"],
    "puya": ["Puya"],
    "cojines": ["Distichia", "Plantago rigida", "Oreobolus"],
    # Muchas Calamagrostis andinas pasaron al género Cinnagrostis
    "pajonal": ["Calamagrostis effusa", "Cinnagrostis", "Calamagrostis"],
    "musgo_sphagnum": ["Sphagnum"],
    "palma_cera": ["Ceroxylon quindiuense", "Ceroxylon"],
    # Flores del páramo agregadas el 25-nov: antes eran "trampas" de la clase otro, y la app no reconocía
    # un chocho de páramo. Primero la especie del páramo; el género completa (pasada de los Andes primero).
    "lupino_paramo": ["Lupinus alopecuroides", "Lupinus"],
    "chite": ["Hypericum"],
    "genciana": ["Gentianella", "Gentiana"],
}

# Géneros que iNaturalist usa hoy para las mismas especies (cambios de taxonomía)
SINONIMOS = {
    "caracara_paramuno": {"daptrius"},        # Phalcoboenus se unió a Daptrius
    "periquito_nevados": {"psilopsiagon"},    # periquitos andinos muy parecidos
    "pajonal": {"cinnagrostis", "paramochloa"},  # pastos de páramo separados de Calamagrostis
    "cojines": {"oxychloe", "patosia"},       # plantas en cojín andinas, parientes de Distichia
    "musgo_sphagnum": {"acutifolia"},         # sección de Sphagnum (iNaturalist la nombra sola)
}

# Clase "otro": de todo un poco en Colombia, para que el modelo aprenda a decir "no es ninguna".
OTRO = ["Plantae", "Aves", "Mammalia", "Insecta", "Fungi", "Reptilia", "Amphibia"]
# Trampas: se parecen a alguna especie del catálogo pero NO son. (No se ponen otros pastos de
# páramo ni otras Asteraceae en roseta: se ven igual que pajonal y frailejón, y confundirían.)
TRAMPAS = [
    "Coragyps atratus", "Cathartes aura",          # gallinazos (vs. cóndor)
    "Buteo", "Falco",                              # otras rapaces (vs. águila y caracara)
    "Rupornis magnirostris", "Parabuteo unicinctus", "Caracara plancus",  # rapaces comunes en Colombia
    "Turdus fuscater",                             # mirla grande: ave oscura muy común en el páramo
    "Mazama", "Pudu",                              # otros venados
    "Leopardus", "Nasua",                          # otros felinos, coatíes (vs. puma, oso)
    "Psittacara", "Pyrrhura",                      # otros pericos (vs. periquito)
    "Metallura", "Aglaeactis",                     # colibríes de páramo (vs. chivito)
    "Anas",                                        # patos (vs. pato de torrentes)
    "Bromeliaceae",                                # bromelias que no son Puya
    "Arecaceae",                                   # palmas que no son de cera
    "Bryophyta",                                   # musgos que no son Sphagnum
    "Hesperomeles", "Rubus", "Escallonia",         # arbustos de páramo (vs. polylepis)
    "Castilleja", "Bomarea", "Valeriana",          # otras flores de páramo (vs. lupino, genciana)
]
# Animales domésticos: en las fincas del parque hay perros, ganado y caballos, y un visitante puede
# fotografiar su mascota. iNaturalist los marca "cautivo/cultivado" (calidad "casual", no "research"),
# así que antes no entraban a "otro" y el modelo, que nunca vio un perro, lo confundía con venado u oso.
DOMESTICOS = {"Canis familiaris": 90, "Bos taurus": 70, "Equus caballus": 60, "Felis catus": 50,
              "Ovis aries": 40, "Capra hircus": 30, "Equus asinus": 30, "Gallus gallus": 40,
              "Lama glama": 30, "Cavia porcellus": 25}
# Las rapaces del catálogo se confunden entre sí y con otras aves oscuras: llevan más fotos,
# y sus trampas también.
POR_CLASE_EXTRA = {"condor_andino": 450, "aguila_paramuna": 450, "caracara_paramuno": 450}
TRAMPA_EXTRA = {"Coragyps atratus": 60, "Cathartes aura": 60, "Buteo": 50, "Falco": 40,
                "Rupornis magnirostris": 40, "Parabuteo unicinctus": 30, "Caracara plancus": 30,
                "Turdus fuscater": 40}
GENEROS_PROPIOS ={t.split()[0].lower() for ts in TAXONES.values() for t in ts} | set().union(*SINONIMOS.values())
COLOMBIA = 7196  # place_id de Colombia en iNaturalist
ANDES = "7196,7512,1303,7513,6783"  # Colombia, Ecuador, Venezuela, Perú, Bolivia


def pedir(params: dict, api: str = API) -> dict:
    url = api + "?" + urllib.parse.urlencode(params)
    req = urllib.request.Request(url, headers={"User-Agent": AGENTE})
    # Si se cae el internet, esperar y reintentar (hasta ~10 min) en vez de abortar todo.
    for intento in range(12):
        try:
            with urllib.request.urlopen(req, timeout=60) as r:
                datos = json.load(r)
            time.sleep(1.1)  # iNaturalist pide no pasar de ~1 consulta por segundo
            return datos
        except Exception as e:
            espera = min(60, 5 * (intento + 1))
            print(f"   sin conexión ({e}); reintento en {espera} s", flush=True)
            time.sleep(espera)
    raise SystemExit("Sin conexión con iNaturalist. Vuelve a correr el script: sigue donde quedó.")


def bajar(url: str, destino: Path) -> bool:
    req = urllib.request.Request(url, headers={"User-Agent": AGENTE})
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            destino.write_bytes(r.read())
        time.sleep(0.2)
        return True
    except Exception as e:
        print("   falló", url, e)
        return False


def id_taxon(nombre: str) -> int | None:
    """Id de iNaturalist del taxón activo cuyo nombre científico es exactamente `nombre`."""
    r = pedir({"q": nombre, "per_page": 30}, API_TAXA)
    exactos = [t for t in r.get("results", []) if t.get("name", "").lower() == nombre.lower()]
    activos = [t for t in exactos if t.get("is_active")]
    elegido = (activos or exactos or [None])[0]
    return elegido["id"] if elegido else None


def fotos_de(params: dict, excluir_propios=False, desciende_de: int | None = None, por_obs: int = 1,
             calidad: str = "research"):
    """Genera (clave, url_mediana, licencia, atribución, taxón). La clave es el id de la observación
    para su 1.ª foto y "<id>_<n>" para las siguientes. Con `desciende_de`, descarta toda observación
    cuyo taxón no sea ese id o un descendiente. Recorre hasta 10 páginas de 100 observaciones."""
    for pagina in range(1, 11):
        r = pedir({**params, "quality_grade": calidad, "photos": "true", "photo_license": LICENCIAS,
                   "per_page": 100, "page": pagina, "order_by": "votes"})
        resultados = r.get("results", [])
        for o in resultados:
            taxon = o.get("taxon") or {}
            nombre = taxon.get("name", "")
            if desciende_de and desciende_de != taxon.get("id") and desciende_de not in (taxon.get("ancestor_ids") or []):
                continue
            if excluir_propios and nombre.split(" ")[0].lower() in GENEROS_PROPIOS:
                continue
            fotos = [f for f in o.get("photos", []) if (f.get("license_code") or "") in LICENCIAS.split(",")]
            for n, f in enumerate(fotos[:por_obs], start=1):
                clave = str(o["id"]) if n == 1 else f"{o['id']}_{n}"
                yield clave, f["url"].replace("/square.", "/medium."), f["license_code"], f.get("attribution", ""), nombre
        if not resultados or pagina * 100 >= r.get("total_results", 0):
            return


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--por-clase", type=int, default=300)
    ap.add_argument("--otro", type=int, default=50, help="fotos por grupo general de la clase 'otro'")
    ap.add_argument("--trampa", type=int, default=20, help="fotos por taxón trampa de la clase 'otro'")
    args = ap.parse_args()

    DATOS.mkdir(exist_ok=True)
    creditos_path = DATOS / "creditos.csv"
    ya = set()
    if creditos_path.exists():
        with open(creditos_path, encoding="utf-8") as f:
            ya = {(row["clase"], row["obs_id"]) for row in csv.DictReader(f)}
    nuevo = not creditos_path.exists()
    creditos = open(creditos_path, "a", newline="", encoding="utf-8")
    w = csv.writer(creditos)
    if nuevo:
        w.writerow(["clase", "obs_id", "taxon", "licencia", "atribucion", "archivo"])

    def guardar(clase, fuente, cuantas):
        """Baja fotos nuevas de `fuente` hasta sumar `cuantas` nuevas. Devuelve cuántas bajó."""
        carpeta = DATOS / clase
        carpeta.mkdir(exist_ok=True)
        nuevas = 0
        for clave, url, lic, attr, taxon in fuente:
            if nuevas >= cuantas:
                break
            if (clase, clave) in ya:
                continue
            archivo = carpeta / f"{clave}.jpg"
            if bajar(url, archivo):
                w.writerow([clase, clave, taxon, lic, attr, archivo.relative_to(DATOS).as_posix()])
                creditos.flush()
                ya.add((clase, clave))
                nuevas += 1
        return nuevas

    pasadas = [("Andes", {"place_id": ANDES}, 1), ("mundo", {}, 1), ("mundo, varias fotos", {}, 3)]
    for clase, taxones in TAXONES.items():
        carpeta = DATOS / clase
        tiene = len(list(carpeta.glob("*.jpg"))) if carpeta.exists() else 0
        meta = max(args.por_clase, POR_CLASE_EXTRA.get(clase, 0))
        for t in taxones:
            if tiene >= meta:
                break
            tid = id_taxon(t)
            if tid is None:
                print(f"{clase}: no encontré el taxón exacto '{t}' en iNaturalist; lo salto", flush=True)
                continue
            for lugar, extra, por_obs in pasadas:
                falta = meta - tiene
                if falta <= 0:
                    break
                print(f"{clase}: {t} (id {tid}) · {lugar} · faltan {falta}", flush=True)
                tiene += guardar(clase, fotos_de({"taxon_id": tid, **extra}, desciende_de=tid, por_obs=por_obs), falta)
        print(f"  -> {clase}: {tiene} fotos", flush=True)

    # En "otro" se toman las primeras N observaciones de cada grupo (las ya bajadas cuentan):
    # así, correr el script otra vez no agrega N más.
    for grupo in OTRO:
        print(f"otro: {grupo}", flush=True)
        fuente = fotos_de({"iconic_taxa": grupo, "place_id": COLOMBIA}, excluir_propios=True)
        guardar("otro", islice(fuente, args.otro), args.otro)
    for t in TRAMPAS:
        tid = id_taxon(t)
        if tid is None:
            print(f"otro: no encontré la trampa '{t}'; la salto", flush=True)
            continue
        fuente = fotos_de({"taxon_id": tid, "place_id": ANDES}, excluir_propios=True, desciende_de=tid)
        cuantas = TRAMPA_EXTRA.get(t, args.trampa)
        n = guardar("otro", islice(fuente, cuantas), cuantas)
        print(f"otro (trampa): {t} +{n}", flush=True)
    for t, cuantas in DOMESTICOS.items():
        tid = id_taxon(t)
        if tid is None:
            print(f"otro: no encontré el doméstico '{t}'; lo salto", flush=True)
            continue
        n = 0
        for lugar in ({"place_id": ANDES}, {}):    # primero los de los Andes, luego del mundo
            fuente = fotos_de({"taxon_id": tid, "captive": "true", **lugar}, desciende_de=tid, calidad="casual")
            n += guardar("otro", islice(fuente, cuantas - n), cuantas - n)
            if n >= cuantas:
                break
        print(f"otro (doméstico): {t} +{n}", flush=True)
    print("  -> otro:", len(list((DATOS / "otro").glob("*.jpg"))), "fotos")
    creditos.close()


if __name__ == "__main__":
    main()

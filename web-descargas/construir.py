"""Arma la carpeta publicar/ con la página de descargas lista para subir al hosting.

  publicar/index.html            página (desde plantilla.html)
  publicar/guardian-altura.apk   el APK más reciente de app-android
  (el QR con la dirección de la página va incrustado en index.html)

Uso (con el Python de la estación, que ya trae qrcode):
  ..\\estacion\\.venv\\Scripts\\python.exe construir.py --url https://guardian.laicoore.com/
"""
import argparse
import base64
import datetime
import hashlib
import re
import shutil
from pathlib import Path

import qrcode
import qrcode.image.svg

AQUI = Path(__file__).parent
RAIZ = AQUI.parent
APK_DEBUG = RAIZ / "app-android/app/build/outputs/apk/debug/app-debug.apk"
APK_RELEASE = RAIZ / "app-android/app/build/outputs/apk/release/app-release.apk"
GRADLE = RAIZ / "app-android/app/build.gradle.kts"
NOMBRE_APK = "guardian-altura.apk"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--url", required=True, help="dirección pública de la página")
    ap.add_argument("--apk", type=Path, help="APK a publicar (por defecto: release si existe, si no debug)")
    args = ap.parse_args()

    apk = args.apk or (APK_RELEASE if APK_RELEASE.exists() else APK_DEBUG)
    if not apk.exists():
        raise SystemExit(f"No encuentro el APK: {apk}. Compila primero la app.")

    salida = AQUI / "publicar"
    salida.mkdir(exist_ok=True)
    shutil.copy2(apk, salida / NOMBRE_APK)

    datos = apk.read_bytes()
    sha = hashlib.sha256(datos).hexdigest()
    mb = len(datos) / 1_000_000
    version = re.search(r'versionName\s*=\s*"([^"]+)"', GRADLE.read_text(encoding="utf-8"))
    version = version.group(1) if version else "?"
    hoy = datetime.date.today().strftime("%d-%m-%Y")

    # QR dentro del HTML (data URI): la página queda en un solo archivo.
    svg = qrcode.make(args.url, image_factory=qrcode.image.svg.SvgPathImage, box_size=10, border=2).to_string()
    qr_uri = "data:image/svg+xml;base64," + base64.b64encode(svg).decode()

    html = (AQUI / "plantilla.html").read_text(encoding="utf-8")
    for clave, valor in {
        "QR": qr_uri,
        "APK": NOMBRE_APK,
        "VERSION": version + (" (prueba)" if apk == APK_DEBUG else ""),
        "TAMANO": f"{mb:.0f} MB".replace(".", ","),
        "URL": args.url,
        "FECHA": hoy,
        "SHA_CORTO": sha[:16],
    }.items():
        html = html.replace("{{" + clave + "}}", valor)
    if "{{" in html:
        raise SystemExit("Quedó un marcador sin reemplazar en la plantilla.")
    (salida / "index.html").write_text(html, encoding="utf-8")
    (salida / "qr.svg").unlink(missing_ok=True)
    # Hostinger usa Apache/LiteSpeed: sin esto algunos celulares bajan el APK como .zip o texto.
    (salida / ".htaccess").write_text(
        "AddType application/vnd.android.package-archive .apk\n"
        "<Files \"*.apk\">\n  Header set Content-Disposition \"attachment\"\n  Header set Cache-Control \"no-cache\"\n</Files>\n"
        "<Files \"index.html\">\n  Header set Cache-Control \"no-cache\"\n</Files>\n"
        "Options -Indexes\n",
        encoding="utf-8",
    )

    print(f"Listo en {salida}")
    print(f"  APK: {apk.name} -> {NOMBRE_APK} ({mb:.1f} MB, sha256 {sha[:16]}…)")
    print(f"  URL del QR: {args.url}")


if __name__ == "__main__":
    main()

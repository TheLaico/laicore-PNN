"""Servidor local para revisar src/ sin caché: cada recarga trae los archivos recién editados."""
import sys
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path


class SinCache(SimpleHTTPRequestHandler):
    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        super().end_headers()


if __name__ == "__main__":
    puerto = int(sys.argv[1]) if len(sys.argv) > 1 else 8090
    raiz = Path(__file__).parent / "src"
    ThreadingHTTPServer(("127.0.0.1", puerto), partial(SinCache, directory=str(raiz))).serve_forever()

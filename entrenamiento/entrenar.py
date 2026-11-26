"""Entrena el clasificador de flora y fauna y lo exporta a ONNX para la app.

MobileNetV3-Large preentrenado en ImageNet, ajustado con las fotos de datos/<clase>/.
Clases: los ids de especies/especies.json + "otro".

Salidas (en ../especies/, que el build de Android copia al APK):
  - clasificador.onnx      entrada "imagen" [1,3,224,224] RGB en 0..1 (la normalización va dentro)
                           salida "probabilidades" [1, n_clases]
  - clasificador.json      orden de las clases, tamaño de entrada y precisión de validación
Además: reporte.json (precisión por clase y confusiones) en esta carpeta.

Uso:  .venv\\Scripts\\python.exe entrenar.py [--epocas-cabeza 6 --epocas-todo 6]
"""
import argparse
import json
import random
import time
import zlib
from collections import Counter, defaultdict
from pathlib import Path

import torch
import torch.nn as nn
from PIL import Image
from torch.utils.data import DataLoader, Dataset
from torchvision import models, transforms

AQUI = Path(__file__).parent
DATOS = AQUI / "datos"
SALIDA = AQUI.parent / "especies"
TAM = 224
MEDIA, DESV = [0.485, 0.456, 0.406], [0.229, 0.224, 0.225]


def es_validacion(foto: Path) -> bool:
    """~15 % de las observaciones van a validación, decidido por el número de observación.
    Así la separación no cambia al agregar fotos, y las fotos de una misma observación
    (archivo 123.jpg, 123_2.jpg…) quedan siempre del mismo lado."""
    obs = foto.stem.split("_")[0]
    return zlib.crc32(obs.encode()) % 100 < 15


def clases() -> list[str]:
    catalogo = json.loads((SALIDA / "especies.json").read_text(encoding="utf-8"))
    return [e["id"] for e in catalogo["especies"]] + ["otro"]


class Fotos(Dataset):
    def __init__(self, items, tf):
        self.items, self.tf = items, tf

    def __len__(self):
        return len(self.items)

    def __getitem__(self, i):
        ruta, y = self.items[i]
        return self.tf(Image.open(ruta).convert("RGB")), y


# Aumentos pensados para fotos de celular en el páramo... y fotos de una pantalla en la demo.
ENTRENO = transforms.Compose([
    transforms.RandomResizedCrop(TAM, scale=(0.45, 1.0)),
    transforms.RandomHorizontalFlip(),
    transforms.RandomApply([transforms.RandomPerspective(0.25, p=1.0)], p=0.3),
    transforms.RandomRotation(12),
    transforms.ColorJitter(0.35, 0.35, 0.3, 0.04),
    transforms.RandomApply([transforms.GaussianBlur(5, (0.1, 1.8))], p=0.25),
    transforms.ToTensor(),
    transforms.Normalize(MEDIA, DESV),
])
VALIDA = transforms.Compose([
    transforms.Resize(TAM),
    transforms.CenterCrop(TAM),
    transforms.ToTensor(),
    transforms.Normalize(MEDIA, DESV),
])


class ParaApp(nn.Module):
    """Lo que se exporta: recibe RGB 0..1, normaliza y devuelve probabilidades."""

    def __init__(self, red):
        super().__init__()
        self.red = red
        self.register_buffer("media", torch.tensor(MEDIA).view(1, 3, 1, 1))
        self.register_buffer("desv", torch.tensor(DESV).view(1, 3, 1, 1))

    def forward(self, x):
        return torch.softmax(self.red((x - self.media) / self.desv), dim=1)


def evaluar(red, cargador):
    red.eval()
    total, bien = 0, 0
    pares = []
    with torch.no_grad():
        for x, y in cargador:
            p = red(x).argmax(1)
            bien += (p == y).sum().item()
            total += len(y)
            pares += list(zip(y.tolist(), p.tolist()))
    return bien / max(total, 1), pares


def epoca(red, cargador, opt, perdida):
    red.train()
    suma, n = 0.0, 0
    for x, y in cargador:
        opt.zero_grad()
        l = perdida(red(x), y)
        l.backward()
        opt.step()
        suma += l.item() * len(y)
        n += len(y)
    return suma / n


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--epocas-cabeza", type=int, default=6)
    ap.add_argument("--epocas-todo", type=int, default=6)
    ap.add_argument("--lote", type=int, default=32)
    args = ap.parse_args()
    random.seed(7)
    torch.manual_seed(7)
    torch.set_num_threads(max(1, torch.get_num_threads()))

    nombres = clases()
    por_clase = defaultdict(list)
    for i, c in enumerate(nombres):
        for f in sorted((DATOS / c).glob("*.jpg")):
            por_clase[i].append(f)
    entreno, valida = [], []
    for i, fs in por_clase.items():
        for f in fs:
            (valida if es_validacion(f) else entreno).append((f, i))
    print("fotos por clase:", {nombres[i]: len(fs) for i, fs in sorted(por_clase.items())})
    faltan = [c for i, c in enumerate(nombres) if len(por_clase[i]) < 10]
    if faltan:
        raise SystemExit(f"Clases con menos de 10 fotos: {faltan}")

    # Pesos por clase: compensa las que tienen pocas fotos.
    cuenta = Counter(y for _, y in entreno)
    pesos = torch.tensor([len(entreno) / (len(nombres) * cuenta[i]) for i in range(len(nombres))])
    perdida = nn.CrossEntropyLoss(weight=pesos, label_smoothing=0.1)

    ce = DataLoader(Fotos(entreno, ENTRENO), batch_size=args.lote, shuffle=True, num_workers=2, persistent_workers=True)
    cv = DataLoader(Fotos(valida, VALIDA), batch_size=64, num_workers=2, persistent_workers=True)

    red = models.mobilenet_v3_large(weights=models.MobileNet_V3_Large_Weights.IMAGENET1K_V2)
    red.classifier[3] = nn.Linear(red.classifier[3].in_features, len(nombres))

    # 1) Solo la cabeza (rápido).
    for p in red.features.parameters():
        p.requires_grad = False
    opt = torch.optim.AdamW(red.classifier.parameters(), lr=2e-3, weight_decay=1e-4)
    for e in range(args.epocas_cabeza):
        t = time.time()
        l = epoca(red, ce, opt, perdida)
        acc, _ = evaluar(red, cv)
        print(f"[cabeza {e+1}/{args.epocas_cabeza}] pérdida {l:.3f} · validación {acc:.1%} · {time.time()-t:.0f} s", flush=True)

    # 2) Ajuste fino de los últimos bloques.
    for p in red.features[-5:].parameters():
        p.requires_grad = True
    params = [p for p in red.parameters() if p.requires_grad]
    opt = torch.optim.AdamW(params, lr=3e-4, weight_decay=1e-4)
    sched = torch.optim.lr_scheduler.CosineAnnealingLR(opt, max(1, args.epocas_todo))
    mejor, estado = -1.0, None
    for e in range(args.epocas_todo):
        t = time.time()
        l = epoca(red, ce, opt, perdida)
        sched.step()
        acc, _ = evaluar(red, cv)
        print(f"[ajuste {e+1}/{args.epocas_todo}] pérdida {l:.3f} · validación {acc:.1%} · {time.time()-t:.0f} s", flush=True)
        if acc > mejor:
            mejor, estado = acc, {k: v.clone() for k, v in red.state_dict().items()}
    if estado:
        red.load_state_dict(estado)

    # Reporte por clase.
    acc, pares = evaluar(red, cv)
    por = defaultdict(lambda: [0, 0])
    confusiones = Counter()
    for y, p in pares:
        por[y][1] += 1
        if y == p:
            por[y][0] += 1
        else:
            confusiones[(nombres[y], nombres[p])] += 1
    reporte = {
        "validacion": round(acc, 4),
        "por_clase": {nombres[i]: f"{b}/{t}" for i, (b, t) in sorted(por.items())},
        "confusiones": [f"{a} -> {b}: {n}" for (a, b), n in confusiones.most_common(15)],
    }
    (AQUI / "reporte.json").write_text(json.dumps(reporte, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(reporte, ensure_ascii=False, indent=2))

    # Exportar.
    app = ParaApp(red).eval()
    torch.onnx.export(
        app, torch.rand(1, 3, TAM, TAM), SALIDA / "clasificador.onnx",
        input_names=["imagen"], output_names=["probabilidades"], opset_version=17, dynamo=False,
    )
    (SALIDA / "clasificador.json").write_text(json.dumps({
        "clases": nombres, "tam": TAM, "entrada": "RGB 0..1, NCHW", "validacion": round(acc, 4),
        "modelo": "MobileNetV3-Large (ImageNet) ajustado con fotos de iNaturalist",
    }, ensure_ascii=False, indent=2), encoding="utf-8")
    print("Exportado:", SALIDA / "clasificador.onnx")


if __name__ == "__main__":
    main()

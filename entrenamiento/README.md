# Entrenamiento del clasificador de flora y fauna

Gemma 4 E2B no reconoce a simple vista las plantas del páramo (a un frailejón le dijo "pasto andino").
Por eso la app usa un **clasificador de imágenes entrenado** con fotos de las especies del catálogo
(`../especies/especies.json`) más una clase **"otro"**.

- Modelo: **MobileNetV3-Large** preentrenado en ImageNet, ajustado con fotos de **iNaturalist**.
- Formato: **ONNX** → `../especies/clasificador.onnx` + `clasificador.json` (orden de las clases).
- En el celular: ONNX Runtime, **sin conexión**, sin necesitar el modelo de lenguaje.
- La app no afirma nada con poca seguridad: por debajo de 25 % o si gana "otro" dice "No la reconozco";
  si la segunda especie está cerca, dice "Posiblemente: …" y "O quizá: …".

## Pasos

```powershell
python -m venv .venv
```

```powershell
.venv\Scripts\python.exe -m pip install torch torchvision --index-url https://download.pytorch.org/whl/cpu
```

```powershell
.venv\Scripts\python.exe -m pip install onnx onnxscript onnxruntime requests pillow
```

```powershell
python -I descargar.py
```

```powershell
.venv\Scripts\python.exe entrenar.py
```

Luego recompilar la app: el build copia `../especies/*.onnx` y `*.json` al APK.

## Fotos (`datos/`, fuera del control de versiones)

- Solo observaciones **research grade** con licencia **CC0, CC-BY o CC-BY-NC**, una foto por observación.
- `datos/creditos.csv` guarda autor, licencia y número de observación de cada foto.
  **Si se publica el modelo o se muestran las fotos, hay que dar crédito**; CC-BY-NC no permite uso comercial.
- Donde la especie tiene pocas fotos se usa el género (ver `TAXONES` en `descargar.py`), p. ej.
  periquito de los nevados (29 observaciones) → *Bolborhynchus*; pajonal → *Calamagrostis*.
- "otro": plantas, aves, mamíferos, insectos, hongos, reptiles y anfibios de Colombia que no son del catálogo.

## Limitaciones

- Las fotos de iNaturalist son de buena calidad; las del celular en el páramo (niebla, contraluz) pueden ir peor.
- Para agregar una especie: añadirla a `especies.json` y a `TAXONES`, descargar y volver a entrenar.
- `reporte.json` muestra la precisión por clase y las confusiones más comunes.

# Base de conocimiento – "Pregúntale al páramo"

La app responde preguntas en lenguaje natural ("¿cuántos años puede tener un frailejón?") con la
información de estos documentos, **sin internet**:

1. `construir.py` corta los documentos en fragmentos cortos y los guarda en `fragmentos.json`.
2. El build de la app copia `fragmentos.json` dentro del APK.
3. En el celular, cada pregunta busca los 4 fragmentos que más tienen que ver (BM25: palabras en
   común, pesando más las raras y los títulos) y se los pasa al modelo Gemma con la instrucción de
   responder **solo** con esa información. La respuesta muestra las fuentes que usó.
4. Si el modelo no está cargado, la app muestra el fragmento más cercano tal cual.

## Agregar o cambiar documentos

1. Pon archivos en `documentos/`:
   - `.md` (lo mejor): un título `# …` y secciones `## …`. Cada sección es un fragmento, así que
     conviene que cada una trate un solo tema y que su título lo nombre ("Cómo crece un frailejón").
   - `.txt`: se parte por párrafos.
   - `.pdf`: se parte por párrafos (requiere `pip install pypdf`).
2. Corre `python conocimiento/construir.py`.
3. Compila la app de nuevo.

Las fichas de `../especies/especies.json` se agregan solas (una por especie).

## Consejos

- Los títulos de sección pesan mucho en la búsqueda: que nombren el tema ("Qué come el oso andino") y eviten
  verbos genéricos ("Cómo vive el cóndor" ganaba la pregunta "¿cuánto vive un frailejón?").
- La búsqueda es por palabras, no por significado: si la gente pregunta "hojas peludas" y el texto
  dice "pelos finos", conviene escribir las dos formas en el documento.
- Los documentos actuales son un punto de partida escrito a partir de información general del parque;
  **revísalos con el parque** (normas, cifras, senderos) antes de usarlos con visitantes.
- Las respuestas de salud siempre remiten a "Dime qué sientes" y, en emergencia, al 123.

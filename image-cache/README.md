# image-cache (bandeja de entrada)

Aquí se dejan las imágenes recién generadas (PNG, JPG…). Claude las revisa, las convierte a `.webp`,
les pone nombre de recurso Android (minúsculas y `_`) y las mueve a la app. Esta carpeta queda vacía.

| Tipo de imagen | Destino |
|---|---|
| Para celular (vertical) | `app-android/app/src/main/res/drawable-nodpi/<nombre>.webp` |
| Para pantalla ancha (horizontal) | `app-android/app/src/main/res/drawable-land-nodpi/<nombre>.webp` (mismo nombre: Android elige sola según la orientación) |

Ya movidas:

- `fondo_inicio.webp`: fondo de la pantalla de inicio, en versión vertical y horizontal.

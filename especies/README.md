# Catálogo de flora y fauna (idea 9)

`especies.json` es la **lista cerrada** de especies que la app puede reconocer con la cámara.
El modelo del celular (Gemma 4 E2B, que acepta imágenes) solo puede responder con un `id` de esta lista
o con `ninguna`. Así no inventa especies que no viven en el parque.

El build de Android copia este archivo a los assets del APK (igual que `triaje/`).

## Campos

| Campo | Uso |
|---|---|
| `id` | Lo que devuelve el modelo |
| `nombre`, `cientifico` | Tarjeta en pantalla |
| `rasgos` | Se le pasan al modelo para que distinga las especies (describirlas por lo que **se ve en una foto**) |
| `estado` | Estado de conservación |
| `dato` | Dato curioso, se lee en voz alta |
| `consejos` | Cómo comportarse frente a la especie |

## Estado: BORRADOR

- [ ] Confirmar con el parque qué especies incluir y en qué sectores se ven.
- [ ] Confirmar categorías de amenaza (UICN y Libro Rojo de Colombia), sobre todo chivito de los nevados y cóndor.
- [ ] Revisar el nombre local que usan los guardaparques para cada especie.
- [ ] Agregar especies comunes que la gente fotografía (colibríes, lagartijas, flores del páramo).

Para agregar una especie basta editar el JSON y recompilar: no hay que entrenar nada.

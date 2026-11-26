# Espejo del emulador

Muestra la pantalla **real** de la app KumandAI (en el emulador) dentro de un navegador, para diseñar
la interfaz y mandarle a Claude pedidos sobre componentes concretos.

## Abrir

1. Encender el emulador (`KumandAI_Pixel7`) con la app instalada (`.\gradlew.bat :app:installDebug -Pemulador`).
2. En Claude Code (app de escritorio): pedir «abre el espejo». Usa la configuración `espejo-emulador` de
   `.claude/launch.json` y lo abre en el navegador integrado.
   A mano: `python espejo-emulador/servidor.py` y abrir <http://localhost:8765>.

Usa solo Python estándar y `adb`. Se conecta al primer `emulator-XXXX`; nunca a un celular o tablet real
(para otro dispositivo: variable `ESPEJO_SERIAL`).

## Modos

- **Usar:** clic = tocar · arrastrar o rueda = deslizar · Atrás, Inicio, Abrir y Reiniciar app.
  El campo «Escribir» manda texto al campo enfocado del teléfono (`adb` no acepta tildes ni ñ: se quitan).
- **Inspeccionar** (tecla **I**): la imagen queda quieta. Al pasar el mouse se marca el componente; clic lo elige
  y muestra su texto, tamaño y **dónde está en el código** (`MainActivity.kt:331`). Arrastrar marca un área libre.
  Se escribe qué mejorar y «Enviar pedido a Claude».

## Pedidos

Cada pedido queda en `pedidos/` como `AAAAMMDD-HHMMSS.md` (nota, componente, líneas de código, textos cercanos)
más el recorte `.png` y la pantalla completa con el componente marcado. Para que Claude los haga:
**«revisa los pedidos del espejo»**. Al terminar uno, Claude cambia `estado: pendiente` a `estado: hecho`.

## Limitaciones

- Si Gemma está instalado en el emulador, al abrir la app se carga en la GPU del PC y la pantalla se congela
  varios minutos (la imagen sale negra). Para diseñar, conviene un emulador **sin** el modelo: la app funciona igual
  con palabras clave y cuestionario.
- La imagen se refresca cada ~1 s (captura con `adb`): sirve para diseñar, no para ver animaciones fluidas.

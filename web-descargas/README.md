# Página de descargas (temporal, para la presentación)

Dirección: **https://guardian.laicoore.com/** (hosting de Hostinger).

## Actualizar

1. Compilar la app (`app-android`).
2. Armar la carpeta `publicar/`:

```powershell
..\estacion\.venv\Scripts\python.exe construir.py --url https://guardian.laicoore.com/
```

3. Subir a `public_html` del subdominio (hPanel → Administrador de archivos) los 3 archivos de `publicar/`:
   `index.html`, `guardian-altura.apk` y `.htaccess` (oculto: en el Explorador de Windows, Vista → Elementos ocultos).

## Primera vez en Hostinger

1. hPanel → **Sitios web** → laicoore.com → **Dominios → Subdominios** → crear `guardian`.
2. Activar **SSL** para `guardian.laicoore.com` (hPanel → Seguridad → SSL), para que abra con `https://`.
3. Subir los archivos (paso 3 de arriba).

## Notas

- `noindex`: la página no aparece en Google. Para retirarla después del evento, borrar el subdominio.
- El APK es de depuración ("prueba"). Para el evento conviene firmar una versión release.

# Guardián de altura – PNN Los Nevados

Sistema de seguridad para el visitante que funciona **100 % sin conexión** (modo avión).

- **Guardián de altura:** asistente de IA en el celular que orienta sobre mal de altura, hipotermia y deshidratación.
- **¿Quién sigue en la montaña?:** check-in y check-out en la entrada, con alertas para quien no ha vuelto.
- **Estación solar:** Raspberry Pi con WiFi local que gestiona las visitas y distribuye la app.

Documentos de referencia: [evento.md](evento.md) · [ideas.md](ideas.md) · [arquitectura.md](arquitectura.md)

## Estructura

```
├── triaje/          # Reglas verde/amarillo/rojo + textos revisados (JSON). Fuente única de verdad.
├── app-android/     # App Kotlin "Guardián de altura" (modelo en el celular, voz, GPS)
├── app-liviana/     # Versión sin modelo de lenguaje (PWA o APK pequeño)
├── estacion/
│   ├── backend/     # FastAPI + SQLite: check-in, check-out, alertas, energía
│   ├── frontend/
│   │   ├── checkin/         # Pantalla de check-in en la tablet
│   │   └── guardaparques/   # Panel de alertas
│   └── descargas/   # APK + versión liviana servidos por la estación
└── docs/
    └── protocolos/  # Fuentes de las reglas y textos (primeros auxilios, parque)
```

> `triaje/` no está en la arquitectura original: se separó para que la app Android y la versión liviana
> usen **exactamente las mismas reglas y textos**.

## Prioridades (regla de oro)

1. Guardián de altura funcionando en modo avión.
2. Check-in y alerta de quién no ha vuelto.
3. Todo lo demás.

> La app **no reemplaza atención médica**.

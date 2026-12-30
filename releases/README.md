# APK v57

Versión de Reproductor de Video LG (Android 13 a 16, minSdk 33 / targetSdk 36).

Cambios v57: brillo al deslizar instantáneo y más rápido (x2.2),
botones de velocidad un poco más chicos (128x38dp), vídeo en
calidad/resolución original (búfer nativo), rojo 20% más claro
(8B0000 -> A70000).

El APK va codificado en base64: [`ReproductorVideoLG-v57.apk.b64`](ReproductorVideoLG-v57.apk.b64)

Descarga directa del archivo codificado:
https://raw.githubusercontent.com/creepyaea/Reproductor-de-Video-LG/main/releases/ReproductorVideoLG-v57.apk.b64

```sh
base64 -d ReproductorVideoLG-v57.apk.b64 > ReproductorVideoLG.apk
```

- Tamaño: 817502 bytes
- SHA-256: `f319ffceb02056e5d5fc72d100bd413a77c41482c82cbcfa2f63c0915497a448`
- Compatibilidad: Android 13 (API 33) a Android 16 (API 36).
- Firma: clave debug nueva (la de v56 no estaba en el repo), así que
  para instalar v57 hay que desinstalar v56 primero.

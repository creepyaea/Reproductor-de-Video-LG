# APK v45

El conector de GitHub de Muse solo sube archivos de texto y no
permite crear Releases con binarios, así que el APK va codificado
en base64: [`ReproductorVideoLG-v45.apk.b64`](ReproductorVideoLG-v45.apk.b64)

Descarga directa del archivo codificado:
https://raw.githubusercontent.com/creepyaea/Reproductor-de-Video-LG/main/releases/ReproductorVideoLG-v45.apk.b64

Para obtener el APK instalable:

```sh
base64 -d ReproductorVideoLG-v45.apk.b64 > ReproductorVideoLG.apk
```

- Tamaño: 797022 bytes
- SHA-256: `057da7e9bc9c6b554fe777f7abdbe83f1c9e212e98f087415e5aa708ae5f7de3`
- Compatibilidad: Android 10 (API 29) a Android 16 (API 36);
  Android 17+ sin garantía hasta probarlo.

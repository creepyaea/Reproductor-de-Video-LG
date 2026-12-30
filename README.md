## v59 (2026-12-30) — mínimo de brillo, barras de nivel, barra baja, rojo transparente
- Velocidad del brillo v58 confirmada bien por Tadeo, pero el
  mínimo quedaba ultra bajo: piso de brillo 18% (antes 1%) y capa
  máxima 90% (antes 94%); diálogo de brillo 18-100%.
- Vertical: barras de nivel (brillo/volumen) más cortas
  (32% -> 24% de la altura) y más anchas (36 -> 48dp).
  Horizontal sin cambio.
- Barra de reproducción 6dp más abajo, sin mover panel ni
  controles (margen inferior negativo compensa).
- Rojo del panel otro 10% más transparente: alfa 30% -> 27%
  (0x4D -> 0x45, mismo A70000).
- Misma firma que v57/v58: actualiza encima.
- Pendiente prueba en teléfono.

## v58 (2026-12-30) — brillo como el LG original, instantáneo
- Tadeo probó v57: el brillo todavía subía/bajaba muy lento.
  Referencia: video del LG original, un deslizamiento corto
  recorre todo el brillo al instante.
- Sensibilidad: rango completo 0-100% en solo 130dp de dedo
  (v57 era x2.2 sobre toda la altura de pantalla). Umbral del
  gesto vertical 4dp.
- Sin retraso del sistema: el nivel se aplica con una capa negra
  translúcida sobre el vídeo (alfa pintada por GPU en el mismo
  fotograma), ventana al máximo una sola vez. Antes cada cambio
  iba por screenBrightness y el sistema lo animaba con rampa.
  Controles encima de la capa: se siguen viendo al bajar brillo.
- Misma firma que v57: actualiza encima sin desinstalar.
- Pendiente prueba en teléfono.

## v57 (2026-12-30) — brillo instantáneo, calidad original, rojo más claro
- Brillo al deslizar: se decide a los 6dp (antes 12dp + diagonal;
  zona roja 24dp -> 8dp), sensibilidad x2.2 (rango completo en menos
  de media pantalla, antes toda la altura), sin guardar prefs ni
  relayout en cada movimiento (se guarda al soltar): sin retraso.
- Botones de velocidad un poco más chicos: −/+ 44->38dp, etiqueta
  60x44->52x38dp, total 152x44->128x38dp, letra 26/18->22/16.
- Calidad original: búfer de la superficie fijado a la resolución
  real del vídeo (al preparar, al cambiar tamaño y al girar) +
  TextureView opaca; captura en resolución original (tope 4K).
  Antes el decodificador renderizaba al tamaño de la vista y la
  GPU estiraba: vídeos borrosos.
- Rojo 20% más claro: 8B0000 -> A70000 (letras de menú y panel
  inferior), porque se veía muy oscuro.
- OJO firma: esta compilación usa una clave debug nueva (la de v56
  no está en el repo); para instalar v57 hay que desinstalar v56
  primero. Los ajustes/posiciones locales se pierden al desinstalar.
- Pendiente prueba en teléfono.


## v50 (2026-12-29)
Sin recuadro central al cambiar velocidad (solo etiqueta − x1.0 +). Favoritos compartidos con la Galería v46 vía su FavoritesProvider (solo Galería/Reproductor, URI canónica); opción Favoritos en el desplegable verde: videos favoritos y, en vista Carpeta, álbumes con favoritos. Sin subir a GitHub.
## v46 restaurada (2026-12-29)

La v45 Android 10+ se cerraba al abrir en Android 16; v46 restaura el código v44 (minSdk 33, Android 13-16) sin la capa Compat. Pendiente prueba de Tadeo.

# Reproductor de vídeo LG — recreación para Android 10–16

Recreación desde cero (código original, sin assets ni código de LG) del
reproductor de vídeo de LG de la época KitKat, a partir del APK
`ReproductorDeVideosLGL70.apk` que envió Tadeo.

## El original (inventario)

- Paquete `com.lge.videoplayer`, versión 4.6.18, minSdk 15 / targetSdk 17,
  etiqueta «Vídeos» (es-MX), actividad principal
  `com.lge.videoplayer.list.VideoPlayerActivity`.
- Trae `classes.dex` (2.1 MB) y recursos completos, pero depende de
  bibliotecas y servicios LG muertos: `com.lge.media`, `com.lge.divx`,
  `com.lge.sound`, `com.lge.app.floating`, SmartShare/DLNA, nube LG,
  DRM DivX, QSlide. Por eso no se parcha el original: se recrea.
- Pantallas según sus layouts/menús: lista de vídeos
  (`videoplayerlist`), cuadrícula (`videoplayergridlist`), carpetas
  (`videoplayerfolderitem`), búsqueda, selección múltiple, bloqueo de
  archivos (filelock), información del archivo (`video_file_info`),
  ajustes (`setting_list`) y reproductor (`mediaview` +
  `mediacontroller`) con brillo, volumen por gesto, velocidad
  (`videospeedctrl`), subtítulos y su sincronía, audio zoom, zoom para
  seguir, DSDR y guías de gestos.

## Esta recreación (v1.0)

Paquete `com.creepyaea.lgvideoplayer`, minSdk 29 (Android 10),
targetSdk 36 (Android 16), Java puro sin AndroidX ni Gradle
(`build.sh`: aapt2 + javac + d8 + zipalign + apksigner, JDK 17 y SDK en
`../android-sdk`). APK: `ReproductorVideoLG.apk`, etiqueta «Vídeos».

- **Lista** estilo LG: barra azul pizarra, pestañas Todos / Carpetas /
  Recientes, búsqueda, vista de lista o cuadrícula, orden por fecha,
  nombre, tamaño o duración. Miniatura, duración, carpeta, tamaño y
  fecha en cada vídeo. Presión larga: Reproducir, Compartir, Detalles,
  Eliminar (papelera del sistema).
- **Reproductor**: controles pizarra/turquesa que se ocultan solos,
  reproducir/pausar, anterior/siguiente, ±10 s, barra de búsqueda con
  tiempos, relación de aspecto (ajustar / llenar / estirar), girar
  pantalla, candado de controles, velocidad 0.5x–2.0x, subtítulos
  integrados si el vídeo los trae, compartir y detalles.
- **Gestos** como el original: deslizar a la izquierda = brillo, a la
  derecha = volumen, horizontal = buscar, doble toque a los lados =
  ±10 s, toque = mostrar/ocultar controles.
- **Reanuda** donde iba cada vídeo y guarda **Recientes**.
- Se registra como reproductor para `video/*`: al abrir un vídeo desde
  otra app (p. ej. la Galería), Android puede ofrecer «Vídeos».
- Permiso `READ_MEDIA_VIDEO` (con acceso parcial de Android 14+).

## Limitaciones honestas

- Sin SmartShare/DLNA/Miracast, nube LG, DRM/DivX, QSlide, audio zoom,
  zoom para seguir, DSDR ni bloqueo de archivos con contraseña: dependen
  del framework LG o quedan fuera de esta primera versión.
- Subtítulos solo integrados en el archivo; no carga .srt externos aún.
- Formatos: los que decodifica Android (MP4/H.264/H.265, etc.); códecs
  exóticos del LG original (DivX) pueden no reproducirse.
- Firma debug: instala y actualiza, no es publicable sin clave release.
- Sin emulador ni dispositivo en la VM: verificado por compilación,
  firma y badging; la prueba real la hace Tadeo en su teléfono.

## Compilar

```sh
./build.sh   # genera ReproductorVideoLG.apk
```

## v2.0 — referencia LG Leon (Android 5) y corrección de cierre

Tadeo envió también `ReproductordeVideoLGLeon.apk`: paquete
`com.lge.videoplayer` v4.40.17, min/targetSdk 21 (Android 5.0),
etiqueta «Video» (singular, frente a «Vídeos» del L70). Layouts
`mediaview`/`mediacontroller`, `videoplayerlistitem`,
`thumbnailplist_item`, `videospeedctrl`, `subtitlesynccontrol`,
`touch_unlock`, `brightness_dialog`, `volume_controlex`: misma familia
de interfaz que el L70, con el botón de **captura de pantalla del
vídeo** en los controles del reproductor.

Cambios v2.0:
- Etiqueta y título «Video» como el Leon; botón 📷 de captura en la
  barra del reproductor (y en el menú ⋮): guarda el fotograma actual
  como `Captura_yyyyMMdd_HHmmss.jpg` en `Pictures/Video`, en pausa o
  reproduciendo, con aviso en español.
- Corrección del cierre al abrir un vídeo: la lista completa ya no
  viaja en el Intent (con muchos vídeos superaba el límite de Binder,
  TransactionTooLargeException, y la app se salía); viaja en memoria y
  el Intent solo lleva índice + URI. Audio con AudioAttributes y foco
  de audio modernos (fuera setAudioStreamType), init del reproductor
  protegido con diálogo de error en español con el motivo exacto, y
  códec no compatible ofrece «Abrir con otro reproductor» excluyendo
  esta app. Guardas de nulos en subtítulos/intent/posición.

## v3.0 — interfaz del vídeo de Tadeo, sin candado

Del vídeo de pantalla que envió Tadeo (reproductor en horizontal):
- **Sin botón de candado** (eliminado por completo).
- Arriba: ★ favorito + título en verde-amarillo, captura ⧉ y ⋮ a la
  derecha. Botón circular de proporción a la izquierda sobre la
  barra de búsqueda.
- Abajo translúcido: barra de búsqueda blanca con pulgar redondo,
  tiempo actual + bocina (silencio) a la izquierda, ◂◂ ▶/❚❚ ▸▸ en
  círculos blancos centrados, tiempo total a la derecha.
- Menú ⋮ blanco con texto verde, orden exacto: Proporción de
  pantalla, Subtítulo, Compartir, Ajustes, Detalles. Detalles:
  Título, Día y hora, Tipo, Duración, Resolución, Tamaño, Ruta,
  Cerrar. Ajustes: velocidad, gestos, reanudar, captura.
- Gestos: vertical **izquierda = brillo ☀**, **derecha = volumen 🔊**,
  barra vertical delgada verde pálido (#9FE8C8) con icono arriba;
  horizontal = buscar con tiempo grande verde al centro. Toque
  muestra/oculta controles, doble toque ±10 s.

## v4.0 — fotos de Tadeo: botones, barras turquesa, Ajustes exactos

- Botones dibujados como en las fotos: círculos blancos finos con
  ◂◂ ▶/❚❚ ▸▸, estrella gris, captura (rectángulos con flecha), ⋮,
  proporción con esquinas, bocina. Sin candado.
- Barras de brillo (izquierda, ☀) y volumen (derecha, bocina):
  delgadas, relleno turquesa brillante #14D8D8, pista gris, icono
  blanco arriba, sin panel, ~45% de la altura.
- Toque en cualquier parte del vídeo esconde/muestra toda la
  interfaz; otro toque la regresa. Auto-ocultado a los 3.5 s.
- Menú blanco con divisores: Proporción de pantalla, Subtítulo,
  Compartir, Ajustes, Detalles.
- Ajustes como la foto (cabecera azul grisácea, título + resumen):
  Después de reproducir el video (siguiente/repetir/detener,
  funcional), Reproducir con pantalla bloqueada (audio sigue en
  segundo plano con wake lock; al volver se reengancha la imagen),
  Captura de pantalla (muestra/oculta el botón), Cerrar Videos
  automáticamente, Brillo con % y deslizador (persistente, en
  sincronía con el gesto). Debajo: velocidad, gestos, reanudar.
- Detalles como la foto: cabecera, Título, Día y hora
  dd/MM/yyyy h:mm a.m., Tipo, Duración MM:SS, Resolución 1280x720,
  Tamaño, Ruta completa, botón Cerrar de ancho completo.
- La fuente verde pixelada de las fotos es el tema del teléfono de
  Tadeo y no se replica; solo el título va en verde-amarillo.

## v5.0
- Iconos enviados por Tadeo (fondo negro → transparencia por luminancia, en `res/drawable-nodpi/`): play, pausa, retroceder, adelantar, bocina, menú, compartir, carpeta y play en círculo (miniaturas). Estado normal blanco; **al presionar se muestra la versión con brillo turquesa** (StateListDrawable), al soltar vuelve al blanco.
- Dobles flechas ◂◂ ▸▸: ya no saltan de vídeo; cada toque retrocede/adelanta **5 segundos** (aviso «-5 s / +5 s» con el tiempo), presión larga repite.
- Botón de captura (videoscreenshot) bien visible en la barra superior con círculo translúcido, junto a compartir y ⋮; visible por defecto (Ajustes → Captura de pantalla).
- Velocidad en la barra de controles: **− 1.0x +**, pasos de 0.25x entre 0.25x y 2.0x, aplica al instante y se guarda; tocar la etiqueta abre la lista completa.

## v6.0
- Botones sin encimar y sin círculos/colores detrás: iconos limpios blancos, brillo turquesa solo al presionar; fila de controles con anchos fijos para izquierda/derecha y centro flexible (sin solapar en vertical ni horizontal).
- Fuera el botón circular de proporción (llenar/ajustar) de la izquierda; en su lugar va el botón de captura (screenshot). La proporción sigue en ⋮ → Proporción de pantalla.
- Velocidad − 1.0x + abajo a la derecha, sin encimar el tiempo total.
- Barra de reproducción: parte reproducida rojo claro, bola verde, línea restante amarilla.
- Transición al tocar la pantalla: la interfaz (controles y línea de reproducción) aparece/desaparece con fundido de 250 ms.
- Botón de ajustes (3 líneas) corregido en lista y reproductor: menú en diálogo fiable y gestos solo sobre el vídeo, para que ningún toque se robe a los botones.

## v7.0
- Pantalla completa inmersiva al reproducir: se esconden barra de estado y de navegación (WindowInsetsController, reaparecen transitorias al deslizar desde el borde y se vuelven a esconder).
- Barra superior bajada 26dp para que en Redmi la barra de estado no tape los botones; menú de 3 líneas más grande (52dp) y presionable.
- Fuera la flecha flotante de compartir arriba a la derecha (Compartir sigue en el menú ⋮).
- Velocidad visible abajo a la derecha: la v6 la dejaba bajo la barra de navegación y recortada en una columna de 104dp; ahora pastilla − 1.0x + de 152×48dp sobre la navegación, con pasos 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5 y 3.0x.

## v8.0
- Barra superior de vuelta arriba (margen 2dp; el inmersivo esconde la barra de estado, así nombre/estrella/3 líneas quedan arriba y presionables).
- Controles centrales recoloreados desde los iconos de Tadeo, una sola capa limpia (sin brillo encimado, en especial la flecha derecha): ◂◂ morado, ▶/❚❚ azul, ▸▸ rosa; al presionar, brillo del mismo color.
- Nombre de la app: «Reproductor de Video LG»; icono nuevo con la imagen enviada por Tadeo (adaptive icon + mipmaps legacy, recorte cuadrado centrado).
- Barras de brillo/volumen proporcionales en vertical: alto 32% de la pantalla (45% en horizontal), más delgadas y con icono menor.

## v9.0

- Controles centrales planos dibujados en canvas, sin bitmap ni brillo
  encimado: ◂◂ morado sólido, ▶/❚❚ azul sólido, ▸▸ rosa sólido; al
  presionar solo se aclara el mismo color.
- Botón de captura bajado, justo arriba de la barra de reproducción a la
  izquierda, con el icono 🖼️ que envió Tadeo y los blancos transparentes
  (`ic_screenshot.png`, esquinas con alfa 0 verificadas).

## v10.0

- Icono de la app regenerado desde la imagen cuadrada de Tadeo para que se
  vea completo, sin recorte: foreground adaptativo con la imagen al ~65%
  del lienzo (zona segura, centrada, fondo #D3CCC5 tomado de los bordes de
  la imagen) y mipmaps legacy fit-center con la imagen completa y margen.

## v11.0 — bola verde limpia, fuente Olde English, iconos grandes

- Bola verde de la barra sin cuadrado negro ni orillas: fondo
  transparente, sin splitTrack, sin borde blanco, 28dp sobresaliendo
  de la línea.
- Título del vídeo en verde con la fuente OldeEnglish.ttf de Tadeo
  (assets/fonts, 26sp); también el tiempo grande al buscar (76sp).
- Iconos centrales más grandes: ◂◂/▸▸ 66dp, ▶/❚❚ 78dp.
- Barra de reproducción más baja, pegada a los controles.

## v12.0 — contorno negro, deslizamiento fino, nombres reales

- Título del vídeo y números grandes al deslizar (Olde English verde)
  con **contorno negro** para distinguirse sobre el vídeo
  (`OutlineTextView`: trazo negro + relleno verde).
- Deslizamiento horizontal fino: **~40dp = 1 segundo**, según cuánto
  deslice el dedo (antes el gesto era proporcional a la duración
  total y saltaba de a 5 s o más). Las dobles flechas siguen ±5 s.
- Nombres de vídeo: era la columna `TITLE` de MediaStore (metadatos
  incrustados, en muchos vídeos la fecha de grabación antigua). Ahora
  se usa `DISPLAY_NAME` (nombre real del archivo, sin extensión) en
  lista, título del reproductor y Detalles; `TITLE` solo de respaldo.
  Al abrir desde otra app se consulta `OpenableColumns.DISPLAY_NAME`.

## v13.0 — contorno rojo delgado, menú ⋮ verde/azul Olde English

- Título del vídeo y números grandes al deslizar: el contorno negro de
  v12 se veía muy grueso; ahora **contorno rojo muy delgado**
  (trazo ~0.035× el tamaño de letra) con relleno verde Olde English.
- Menú ⋮ (Proporción de pantalla / Subtítulo / Compartir / Ajustes /
  Detalles, según foto de Tadeo): **fondo verde completo** (#5FBF6B,
  cabecera #3E9B4F), **letras azules** (#0A1FCC) en **Olde English**,
  más grandes (27sp; títulos 30sp).
- Misma familia verde/azul/Olde English en los submenús Proporción,
  Subtítulo, Ajustes completo (filas 24sp, resúmenes 20sp), Después de
  reproducir, Brillo y Velocidad. Detalles y errores quedan como antes.

## v14.0 — lista exactamente como las fotos/vídeo de Tadeo

Referencias inventariadas: 4 fotos (lista, selección, menú de orden,
menú de vista, con toast «Copiado a la carpeta.») y vídeo de 20 s
(carpeta Camera → menús → cuadrícula → lista → selección → cancelar →
reproducir). Spec ledger de la lista:

- Barra superior pizarra #3A4149: claqueta azul con play blanco
  (dibujada), caja desplegable oscura «Videos» en Olde English con
  triangulito en la esquina inferior derecha (despliega
  Videos/Carpetas/Recientes), icono cuadrícula con triangulito,
  icono orden (líneas + flecha abajo) con triangulito e icono
  compartir a la derecha. Iconos blancos dibujados en canvas.
- Fondo blanco. Al ordenar por Título, secciones con letra turquesa
  en cursiva (# para nombres numéricos) y línea turquesa.
- Filas: miniatura a la izquierda a todo el alto de la fila, título
  turquesa #2FA8BE en negrita cursiva grande, duración turquesa
  pequeña debajo (00:04), a la derecha círculo mitad turquesa/mitad
  oscuro y tarjeta SD azul con contactos amarillos (dibujados).
- Menú de vista (popup blanco, Olde English negro, ✓ turquesa):
  Cuadrícula / Lista / Carpeta. Cuadrícula: mosaicos 2 columnas
  (4 en horizontal) con miniatura, nombre+duración sobre degradado
  abajo e iconos chicos arriba. Carpeta: filas con miniatura,
  nombre, «N video(s)» e icono SD; tocar abre la carpeta (barra
  muestra su nombre, retroceso vuelve a Carpetas).
- Menú de orden (popup blanco, Olde English negro, ✓ turquesa):
  Título / Fecha / Tamaño / Tipo, funcional y persistente.
- Compartir entra a selección como la foto: barra con casilla +
  «Selec. todo» blanco en negrita cursiva, «N seleccionado(s)» en
  Olde English a la derecha, casillas sobre las miniaturas, barra
  inferior gris con Cancelar (blanco, negro cursiva) y Compartir
  (gris deshabilitado hasta seleccionar; comparte uno o varios).
- Toast propio: caja oscura con texto blanco en Olde English,
  fundido de entrada/salida.
- Transiciones: menús con fundido + bajada desde su icono, cambio
  de vista/orden/carpeta con fundido cruzado, barra de selección
  sube desde abajo. Reproductor v13 sin cambios (colores, Olde
  English, gestos, captura, velocidad). Presión larga: Reproducir /
  Compartir / Detalles / Eliminar (ahora permanente, sin papelera).
- Fuera de la lista (no se ven en las referencias): pestañas,
  búsqueda y menú de 3 líneas de v13. Ajustes siguen en el
  reproductor (⋮ → Ajustes).

## v15.0 — almacenamiento real, línea fina, retroceso y eliminar carpeta

- **Icono según almacenamiento real**: se lee `VOLUME_NAME` de MediaStore
  (confirmado con `StorageManager`/`isRemovable`). Interno = solo el
  círculo mitad turquesa; tarjeta SD = solo el icono SD azul. Aplica a
  lista, cuadrícula y carpetas; la misma carpeta en interno y en SD son
  álbumes distintos y la fila de carpeta dice «Almacenamiento interno»
  o «Tarjeta SD». La URI de cada vídeo es la de su volumen real.
- **Línea de reproducción más delgada** (2dp; antes el `setSize` quedaba
  dentro de un comentario `//` y nunca se aplicaba), bola verde visible.
- **Solo desaparece la barra de estado**, como la Galería; la de
  navegación queda visible y el panel inferior se apoya sobre ella.
  Iconos superiores bajados y un poco más chicos.
- **Retroceso arreglado**: el manifiesto activa
  `enableOnBackInvokedCallback` pero nadie registraba el callback, así
  que Android 13+ se saltaba `onBackPressed` y salía de la app. Ahora
  retroceso: selección → carpeta → salir (también en el reproductor).
- **Eliminar**: permanente con `createDeleteRequest` sobre la URI del
  volumen correcto, resultado comprobado (cancelar ya no dice
  «Eliminado») y error en diálogo en español con la excepción exacta,
  nunca cierre.
- **Eliminar carpeta**: presión larga en una carpeta → «Eliminar
  carpeta» borra permanente todos sus vídeos con consentimiento e
  intenta quitar la carpeta física si quedó vacía.
- **Panel bajo la línea**: rojo oscuro transparente, 30% alpha
  (`0x4D8B0000`).

## v16.0 — captura visible, iconos chicos, inmersivo total, gestos y cubo/cascada

- **Botón de captura arriba de la barra**: quedaba escondido tras el
  panel inferior; ahora se posiciona con la altura real del panel,
  justo arriba de la línea de reproducción a la izquierda, al frente.
- **Botones superiores más chicos**: estrella 32dp, menú ⋮ 34dp,
  título 22sp, captura 44dp.
- **Barras escondidas al entrar al vídeo**: estado y navegación se
  ocultan (inmersivo total) desde `onCreate`; deslizar desde el borde
  las muestra transitorias y se re-esconden.
- **Brillo/volumen solo arriba de la línea**: el gesto vertical solo
  se activa si el toque empieza arriba de la barra de nivel de
  reproducción; abajo de la línea ya no sube brillo/volumen por error.
- **Transiciones cubo/cascada**: entrar al reproductor gira tipo cubo
  3D (rotationY) y al regresar gira de vuelta; cambiar de
  pantalla/vista/carpeta en la lista entra en cubo y las
  filas/mosaicos visibles caen en cascada escalonada.

## v17.0 — barra bajo el inset, cubo al regresar, título y símbolos grandes

- **Lista**: la interfaz se baja bajo el inset de la barra de estado
  (`OnApplyWindowInsetsListener` en la raíz, fondo pizarra tras la
  barra) y estado/navegación van en color pizarra #3A4149, no el
  color verde del tema/navbar del teléfono que tapaba la barra en la
  foto de Tadeo. Iconos superiores más chicos: claqueta 36dp,
  vista/orden/compartir 42×40dp, caja «Videos» 40dp de alto.
- **Cubo al regresar**: retroceso desde selección o carpeta y el
  regreso del reproductor a la lista giran con cubo invertido
  (rotationY +38° desde la derecha); avanzar sigue desde la izquierda.
- **Reproductor**: título verde Olde English mucho más grande
  (22→34sp) con **mini contorno rojo** (trazo 0.025×); los números
  verdes al deslizar llevan el mismo mini contorno. Estrella y ⋮
  más chicos (28dp). Inmersivo total de v16 se mantiene.
- **Símbolos centrales < ❚❚ > más grandes**: glifo ×1.8 dentro del
  botón y botones 72/84/72dp (antes el glifo ocupaba ~1/3 del botón).

## v18.0 — ◂◂/▸▸ acumulados sin trabarse, botones que se hunden

- Causa del trabe: cada toque hacía `seekTo(posición actual ± 5 s)`,
  pero `getCurrentPosition()` durante un seek asíncrono sigue
  devolviendo la posición vieja, así que los toques rápidos se
  pisaban. Ahora cada toque suma ±5 s sobre el **destino acumulado**
  (`stepTarget`), la barra/tiempo/aviso muestran ese destino
  («+15 s  01:23») y el `seekTo` se hace **una sola vez** 220 ms
  después del último toque (debounce). Al completar el seek
  (`OnSeekComplete`) el destino se limpia. La presión larga repite
  cada 350 ms y también acumula.
- Adelantar más allá del final salta al **vídeo siguiente** de la
  lista, empezando en el excedente (p. ej. pasarse 3 s → siguiente
  en 00:03); si el excedente también pasa ese vídeo, sigue al otro.
  Retroceder antes del inicio va al **vídeo anterior** cerca de su
  final. Los toques mientras carga el otro vídeo siguen acumulando.
  En el último vídeo se queda al final y en el primero al inicio.
- **Efecto presionar/sumir** en todo el reproductor: el botón se
  encoge a 0.92 y se oscurece al tocar, regresa al soltar. Aplica a
  ◂◂ ▶/❚❚ ▸▸, estrella, ⋮, captura, bocina, velocidad −/etiqueta/+,
  filas de menús/Ajustes y botones OK/Cerrar; en la lista, a la caja
  Videos, iconos vista/orden/compartir, Selec. todo, filas de menú y
  Cancelar/Compartir. No roba el click ni la presión larga.

## v19.0 — seek instantáneo (repetición v18), barra exacta, ⋮ grande

- **Repetición del fallo de ◂◂/▸▸**: en v18 solo se veía la
  etiqueta −10/−15/−20 sin que el vídeo se moviera al tocar, por el
  debounce de 220 ms. Ahora **sin debounce**: cada toque hace
  `seekTo(destino acumulado, SEEK_CLOSEST_SYNC)` **al instante** y
  actualiza barra/tiempo en el momento. Se mantiene la acumulación
  ±5 s por toque, el salto al vídeo siguiente/anterior al pasar el
  final/inicio y la presión larga repitiendo (cada repetición busca
  al instante). El acumulado no se limpia mientras sigan los toques.
- **Barra de reproducción exacta**: toque/arrastre calcula el tiempo
  desde la X del dedo sobre el ancho útil de la barra (ms exactos,
  sin cuantizar a segundos), con seek al instante en ACTION_DOWN y
  al soltar. `max` = duración en ms desde que prepara. Antes, en
  vídeos cortos, tocar la barra regresaba al principio (destino
  calculado con el max/thumb por defecto ≈ 0 ms / keyframe anterior;
  `SEEK_CLOSEST_SYNC` evita caer al keyframe previo).
- **Botón ⋮ (3 líneas) más grande** dentro del vídeo: 28→52dp, con
  su efecto de sumirse al presionar y sin encimar el título (el
  título lleva peso 1 y se recorta con elipsis).

## v20.0 — controles centrados en vertical, velocidad arriba

- En vertical los < ❚❚ > se veían a la izquierda: la columna de
  velocidad de 152dp a la derecha empujaba los controles. Ahora el
  panel inferior es: barra de reproducción a todo el ancho, fila de
  tiempos (actual + bocina a la izquierda, total a la derecha),
  velocidad − 1.0x + centrada ARRIBA de los controles centrales, y
  < ❚❚ > en tres celdas de igual peso con cada botón centrado
  (repartidos y en medio, como la foto de Tadeo), en vertical y
  horizontal. La captura sigue arriba de la barra a la izquierda
  (su posición se calcula con la altura real del panel).

## v21.0 — títulos Branda rojos, círculo con % de almacenamiento

- Títulos de vídeo FUERA del reproductor (lista, cuadrícula y nombre
  de carpeta) con la fuente **Branda.ttf** de Tadeo
  (`assets/fonts/Branda.ttf`), relleno **rojo** con **contorno azul
  claro delgado** (`OutlineTextView` en la lista, trazo 0.05×).
  La duración sigue turquesa y el título dentro del reproductor
  sigue verde Olde English con mini contorno rojo (v17).
- Círculo de almacenamiento interno: ya no es el medio círculo
  turquesa/oscuro; ahora es un círculo con anillo turquesa
  proporcional a lo usado y el **porcentaje usado del almacenamiento
  interno** del dispositivo al centro («NN%», `StatFs` del volumen
  primario, se recalcula al abrir y al volver a la lista). Más
  grande para leerse: 38dp en lista/carpetas, 32dp en cuadrícula.
  El icono SD de la tarjeta no cambia.

## v22.0 — velocidad arriba SOLO en vertical; ◂◂/▸▸ al tocar (repetición)

- Corrección de v20/v21: la velocidad arriba de los controles y los
  < || > repartidos en tres celdas son **solo en vertical**. En
  **horizontal queda como antes de v20**: una fila con tiempo actual
  + bocina a la izquierda, < || > agrupados en el centro y, a la
  derecha, tiempo total con la velocidad − 1.0x + abajo.
- Al girar el teléfono la actividad no se recrea (el manifiesto trae
  `configChanges="orientation|screenSize|keyboardHidden"`):
  `onConfigurationChanged` solo rearma el panel inferior
  (`buildBottomContents`), conservando posición, velocidad, icono
  play/pausa, silencio, tiempos y progreso de la barra.
- **REPETICIÓN del fallo de ◂◂/▸▸** (v18/v19, reportado otra vez en
  v21: ya no atrasaban ni adelantaban nada). Ahora actúan en
  **ACTION_DOWN**, al instante, sin depender de que el click se
  dispare al soltar: el toque se consume en el botón, se impide que
  el padre lo intercepte (`requestDisallowInterceptTouchEvent`), el
  efecto de sumirse se hace en el mismo listener y la presión larga
  repite cada 350 ms tras 450 ms. El seek de ±5 s es el plano
  `seekTo(target)` (con `SEEK_CLOSEST_SYNC` solo de respaldo; en
  algunos códecs no movía la posición) y `seekExact` de la barra
  cae al seek plano si el modo sync falla. Si el vídeo aún carga,
  tocar ◂◂/▸▸ muestra «Cargando…», nunca silencio. La barra de
  nivel (brillo/volumen) y el mensaje central ya no pueden robar
  toques (`setClickable(false)`) y el panel va al frente.
- Se mantienen títulos Branda rojos con contorno azul claro y el
  círculo con % de almacenamiento de v21.

## v23.0 — tocar la zona roja esconde la interfaz

- Se restaura lo que se perdió: tocar la **zona roja** (panel
  inferior) en sus áreas vacías esconde/muestra la interfaz con
  fundido de 250 ms, igual que tocar el vídeo. También la zona
  vacía de la barra superior. Causa: el panel era `clickable` y
  consumía el toque sin hacer nada, sin dejarlo llegar al vídeo.
- Los botones (< || >, estrella, ⋮, captura, bocina), la barra de
  reproducción y la velocidad − 1.0x + consumen su propio toque y
  actúan normal; arrastrar o presión larga sobre el panel no
  alterna la interfaz. Con la interfaz escondida, tocar el vídeo
  la regresa como antes.
- Sin cambios: seek instantáneo ±5 s al tocar, velocidad arriba
  solo en vertical / abajo a la derecha en horizontal (v22).

## v24.0 — tocar muestra solo la barra de navegación, velocidad pistache, estrella grande

- Tocar la pantalla dentro del vídeo alterna la interfaz y con ella
  **solo la barra de navegación**: interfaz visible = navegación
  visible (para entrar/salir fácil sin deslizar desde el borde, en
  vertical y horizontal); interfaz escondida (toque o auto-ocultado
  a los 3.5 s) = navegación escondida. La barra de **estado sigue
  siempre escondida** en el reproductor. Mientras la interfaz está
  visible la navegación no se auto-esconde sola
  (`BEHAVIOR_DEFAULT` + `show(navigationBars)`; al esconder,
  `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` + `hide(navigationBars)`),
  y `applyImmersive()` (entrada, `onResume`, foco) sincroniza con
  el estado de la interfaz en vez de esconder todo siempre.
- Botón de velocidad − 1.0x + con fondo **pistache** `#B8D98A`
  (antes negro), borde verde y texto verde oscuro legible, en
  vertical (arriba) y horizontal (abajo a la derecha).
- Icono **estrella** de favorito dentro del vídeo más grande:
  28→44dp, sin encimar el título (peso 1 con elipsis).
- Sin cambios: zona roja alterna interfaz (v23), seek instantáneo
  ±5 s y velocidad arriba solo en vertical (v22).

## v25.0 — navegación no tapa nada, pistache claro con contorno turquesa

- La barra de navegación (abajo en vertical, a un lado en
  horizontal, como en la foto de Tadeo tapando el + de velocidad)
  ya no tapa la barra de reproducción ni la velocidad: se reservan
  los insets de barras del sistema + corte de pantalla en todos
  los lados (`applyBarInsets`) para el panel inferior, la barra
  superior, la captura y la barra de nivel, en ambas orientaciones
  y al girar (`requestApplyInsets` en `onConfigurationChanged`).
- Botón de velocidad con fondo **pistache claro tipo aguacate**
  `#DDE8B0` (antes `#B8D98A`, demasiado verde) y **contorno
  turquesa** `#14B8A6` de 2dp.
- Sin cambios: tocar muestra solo la navegación (v24), zona roja
  alterna interfaz (v23), seek instantáneo ±5 s (v22).

## v26.0 — barra pegada a la navegación, brillo/volumen desde la zona roja

- En horizontal quedaba un hueco entre la barra de reproducción y la
  barra de navegación: el panel reservaba inset + 14dp por lado y la
  barra otros 14dp de padding. Ahora el panel usa solo el inset
  exacto + 2dp de respiro y la barra 8dp de padding lateral, así
  queda pegada a la navegación sin quedar tapada (también abajo en
  vertical: inset + 6dp).
- Reactivado a petición: deslizar verticalmente sobre la **zona
  roja** (panel inferior, áreas vacías) sube/baja **brillo** si el
  dedo empieza en la mitad izquierda y **volumen** en la derecha,
  igual que sobre el vídeo. El toquito en la zona roja sigue
  escondiendo/mostrando la interfaz y los botones, la barra de
  reproducción y la velocidad consumen su propio toque sin cambios.
- Barras de nivel de brillo/volumen un poco más anchas: ancho
  36dp en vertical / 52dp en horizontal (antes 28/40) y trazo
  ~1/6 del ancho (antes ~1/13).
- Sin cambios: tocar muestra solo la navegación (v24), velocidad
  pistache claro con contorno turquesa (v25), seek instantáneo ±5 s.

## v27.0 — ocultar álbumes, menús en ciclo de colores, fondo amarillo claro, velocidad arriba en vertical

- **Ocultar álbumes** en la interfaz de lista: en el desplegable
  «Videos» → «Ocultar álbumes» se seleccionan carpetas/álbumes con
  casillas (conteo y almacenamiento) y Guardar; quedan ocultos en
  Videos, Cuadrícula, Lista, Carpeta y Recientes, persistente.
  «Mostrar álbumes ocultos» los vuelve a mostrar (marcados «Oculto»
  en Carpeta) y la misma opción los vuelve a esconder. Presión larga
  en una carpeta también trae «Ocultar álbum» / «Mostrar álbum».
- **Menús en ciclo de colores**: cada opción/menú que se abre con un
  botón cambia el fondo en orden **verde → azul rey → rosa** y se
  repite: desplegables de la lista (Videos/vista/orden), presión
  larga, Detalles, Eliminar, Ocultar álbumes, menú ⋮ del reproductor,
  Proporción, Subtítulo, Ajustes, Brillo, Velocidad y errores.
  Letras en contraste (blanco; oscuro sobre rosa).
- **Fondo general amarillo muy claro** `#FFF8D6` rellenando todo:
  raíz, cuerpo, lista, cuadrícula, carpetas, filas, encabezados de
  sección, vacío y barra de selección. No solo columnas.
- **Solo vertical**: el botón de velocidad − 1.0x + ya no estorba
  dentro del panel; va **arriba de la barra de nivel, a la derecha**,
  del lado contrario del botón screenshot (izquierda), a su misma
  altura, y se esconde/muestra con la interfaz. **Horizontal sin
  cambios**: velocidad abajo a la derecha como v22–v26.

## v28.0 — velocidad enfrente en horizontal, panel vertical bajo, Gothik Steel, proporción guardada

- Horizontal igual que vertical: velocidad − 1.0x + arriba de la barra
  a la derecha, enfrente del botón screenshot (izquierda); ya no va
  dentro del panel abajo a la derecha.
- Vertical: panel rojo más chico y pegado abajo (barra 22dp, tiempos/
  bocina 28dp, controles 60/70/60dp; antes 30/36/72/84/72), para que
  estorbe menos sobre el vídeo. Captura y velocidad bajan con él.
- Letras de opciones de menú (fondos verde/azul rey/rosa en ciclo):
  fuente Gothik_Steel.ttf de Tadeo (assets/fonts), turquesa
  #14D8D8 con contorno verde claro #B8F5A0 muy delgado y más grandes
  (menú ⋮/proporción/subtítulo/velocidad 32sp, cabeceras 34sp,
  Ajustes 29/24sp, desplegables de lista 31sp, ocultar álbumes
  33/29sp, Detalles y diálogos simples igual vía recolor).
- Proporción de pantalla guardada: la opción elegida (incluida
  «Pantalla completa») se guarda en preferencias y se aplica a todos
  los vídeos al entrar, al cambiar de vídeo y al reabrir la app.

## v29.0 — contorno negro en menús, velocidad circular neón, girar pantalla

- Letras turquesa Gothik Steel de los menús verde/azul rey/rosa:
  contorno **negro** (antes verde claro de v28), en lista y
  reproductor (`MENU_OUTLINE_BLACK`).
- Velocidad como la foto de Tadeo: sin pastilla pistache; círculos
  transparentes/oscuros **−  x1.0  +**, el de la izquierda (−) con
  contorno **verde neón brilloso** `#39FF14`, el de la derecha (+)
  con contorno **amarillo neón brilloso** `#FFFF00`, etiqueta
  blanca en formato `x1.0`. Sigue arriba de la barra a la derecha,
  enfrente de la captura, en ambas orientaciones (v27/v28).
- Botón nuevo de **girar pantalla** (rectángulo inclinado con
  flechas, como la foto) en **rojo neón brilloso**, justo a un lado
  del botón de 3 líneas ⋮ en la barra superior. Al tocarlo alterna
  vertical ↔ horizontal fijando la orientación; la actividad no se
  recrea (configChanges), se conserva posición/velocidad y el panel
  se rearma como al girar el teléfono.
- Sin cambios confirmados: seek ±5 s instantáneo al tocar, tocar
  alterna interfaz + solo barra de navegación, zona roja
  brillo/volumen, velocidad arriba de la barra en ambas
  orientaciones y proporción/Pantalla completa guardada.

## v30.0 — contorno negro visible en menús, + naranja, girar con contorno

- Repetición v29: en la foto de Tadeo las letras turquesa Gothik
  Steel de los menús se veían como mancha sin contorno negro. Causa:
  el trazo era 0.03× el tamaño de letra y el relleno tapa la mitad
  interior, así que fuera solo quedaba ~0.015×, invisible. Ahora el
  trazo total es 0.14× (visible ~0.07× fuera del relleno), negro,
  dibujado detrás del relleno turquesa, con capa de software en
  `OutlineTextView` (lista y reproductor) para que el trazo se
  renderice tal cual, y sombra negra proporcional (0.07×) como
  respaldo en textos planos recoloreados. Padding de menú mayor
  para que el contorno no se recorte.
- Velocidad: el círculo **+** pasa de amarillo neón a **naranja
  neón brilloso** `#FF7A00`; el **−** sigue verde neón `#39FF14`,
  etiqueta blanca `x1.0`, arriba de la barra enfrente de la captura
  en ambas orientaciones.
- Botón de girar pantalla: **contorno negro delgado** detrás del
  icono rojo neón (pasada negra de 5dp bajo el halo y el trazo
  rojo), junto al ⋮, alterna vertical ↔ horizontal como v29.
- Sin cambios en rutas confirmadas v29.

## v31.0 — pegado a la orilla, proporción inmediata, letras negras

- Estrella, título y barra inferior pegados a la orilla del celular:
  solo el inset exacto de navegación/corte (para que nada quede
  tapado), sin margen extra; barra de reproducción de orilla a
  orilla (padding lateral 0) con el tramo amarillo extendido hasta
  el borde; captura y velocidad a 2dp de su orilla.
- Proporción de pantalla inmediata: se aplica al instante esté el
  vídeo pausado o corriendo (redibujo forzado de la TextureView y,
  en pausa, seek a la misma posición para generar fotograma; antes
  solo se veía al dar play). El diálogo se queda abierto y la marca
  ● se mueve a la opción elegida al tocarla; sigue guardada para
  todos los vídeos (v28).
- Letras de menús verde/azul rey/rosa: relleno NEGRO con contorno
  TURQUESA (intercambio; el relleno turquesa se veía como mancha),
  en lista y reproductor, también en diálogos recoloreados.
- Sin cambios en rutas confirmadas: seek ±5 s instantáneo, tocar
  alterna interfaz + solo navegación, zona roja brillo/volumen,
  velocidad − verde / + naranja arriba de la barra, girar pantalla.

## v32.0 — Vampire Wars turquesa/rojo, horizontal a la esquina

- Letras de opciones de menús (verde/azul rey/rosa, lista y
  reproductor): fuente `Vampire_Wars.ttf` de Tadeo embebida en
  `assets/fonts/`, relleno turquesa #14D8D8 con contorno rojo
  delgado #FF1A1A (trazo 0.08x, sombra roja fina en textos planos).
- SOLO horizontal: estrella, título, barra de reproducción (amarillo
  hasta el borde), captura y velocidad pegados a la esquina/orilla,
  sin reservar inset lateral. Vertical sin cambio (v31).

## v33.0 — barra como antes, seek sin mensajes, letras rojo oscuro

- Barra de reproducción como antes de v32: insets laterales v31 en
  el panel y velocidad con margen de navegación; la extensión a la
  esquina de v32 tapaba los botones del lado derecho. Estrella/
  título/captura a la esquina se quedan.
- REPETICIÓN seek < >: aparecía «Cargando…» y no se movía. Causa:
  seekStep dependía solo del flag `prepared`; si quedaba en false
  (preparando, salto de vídeo o superficie) el toque solo mostraba
  el mensaje. Ahora sin mensaje «Cargando…» y sin etiqueta
  ±5/-10/-15/-20: cada toque busca ±5 s al instante; si aún
  prepara, se acumula en `queuedStepMs` y se aplica en onPrepared;
  si el reproductor ya tiene duración se reactiva el flag. Pausado
  o corriendo, toques rápidos acumulan, desborde al siguiente/
  anterior como antes.
- Letras de menús Vampire Wars: ROJO OSCURO #8B0000 SIN contorno
  (el contorno turquesa/rojo no se veía en su teléfono), lista y
  reproductor, también diálogos recoloreados sin sombra.

## v34.0 — ⋮ no tapado, barra solo a la izquierda, Olde English

- Barra superior del reproductor: inset derecho de navegación
  aplicado siempre (antes en horizontal era 0 y la barra de
  navegación tapaba las 3 líneas ⋮ y el botón de girar). Girar y
  ⋮ quedan completos y presionables en ambas orientaciones.
- Barra de reproducción: el tramo amarillo se extiende SOLO hasta
  la orilla izquierda (padding izquierdo 0 y margen izquierdo
  negativo igual al inset del panel). El lado derecho no se tocó:
  mismo inset/margen v33, sin tapar velocidad ni botones derechos.
- Letras de menús verde/azul rey/rosa: fuente de vuelta a
  Olde English ("oldondon" de Tadeo), rojo oscuro #8B0000 sin
  contorno como v33, en lista y reproductor.
- Sin cambios: seek < > ±5 s sin mensajes, tocar alterna interfaz
  + solo navegación, zona roja brillo/volumen, proporción guardada.

## v35.0 — deslizamiento continuo, bajada rápida en vertical, carpetas ordenadas

- Deslizar horizontal sobre el vídeo busca de forma continua siguiendo
  el dedo, proporcional a distancia y velocidad (lento ~40dp=1s,
  rápido hasta x4), con seek en vivo limitado a cada 90ms y seek final
  al soltar; funciona corriendo y en pausa y ya no depende solo del
  flag `prepared` que lo dejaba trabado.
- SOLO en vertical la interfaz (incluida la barra roja inferior)
  aparece/desaparece en 120ms; en horizontal sigue en 250ms.
- Las carpetas/álbumes se ordenan con la misma opción que los vídeos:
  Título por nombre, Fecha por el vídeo más nuevo de la carpeta,
  Tamaño por el total de sus vídeos y Tipo por el tipo dominante.

## v36.0 — deslizamiento sin trabarse, números con contorno negro

- REPETICIÓN del deslizamiento horizontal (vídeo de Tadeo): la v35
  hacía seek en vivo cada 90 ms durante el arrastre y MediaPlayer se
  saturaba/trababa. Ahora es un scrubber estándar: al empezar el
  gesto horizontal se pausa si estaba corriendo, durante el arrastre
  solo se actualiza al instante la vista previa (barra, tiempo actual
  y números grandes, proporcional a distancia y velocidad del dedo,
  sin ningún seekTo), y al soltar se hace UN solo seek exacto al
  destino y se reanuda si estaba corriendo. Si el gesto se cancela,
  la vista previa vuelve al inicio y se reanuda. El padre no puede
  interceptar el gesto (requestDisallowInterceptTouchEvent).
- Números grandes al deslizar: verde Olde English con contorno NEGRO
  delgado visible tras el relleno (trazo 0.08x), para distinguirse
  del fondo claro del vídeo, como pidió Tadeo.
- Sin cambios en rutas confirmadas: < > ±5 s sin mensajes, tocar
  alterna interfaz + solo navegación, zona roja brillo/volumen,
  proporción inmediata/guardada, carpetas ordenadas, bajada rápida
  solo en vertical.

## v37.0 — letras verdes sin contorno
- Título del vídeo y números grandes al deslizar: verde Olde English
  sin contorno, como antes (se quitó el contorno negro de v36 a
  petición de Tadeo). Sin cambios en el scrubber de v36 ni en las
  rutas confirmadas.

## v38.0 — siguiente video del álbum de la Galería
- La lista que viene en el Intent (uris/titles/index, álbum de la
  Galería v42) manda sobre la lista estática interna; antes la
  estática vieja ganaba y al terminar el video se detenía o no era
  el siguiente del álbum. Auto-siguiente, desborde de < > y títulos
  usan esa lista; el permiso de lectura llega por ClipData.

## v39.0 — línea delgada sin sobresalir, deslizamiento que sí busca (repetición)
- Foto de Tadeo: la barra amarilla sobresalía a la izquierda del panel
  rojo y se veía gruesa. Causa: margen izquierdo negativo (-inset, v34)
  con clipChildren=false, y el drawable de la pista se estiraba a casi
  todo el alto de la vista (padding 8/0 en 30dp). Ahora margen 0,
  clipChildren=true (nada sale del panel), padding lateral 13dp (la bola
  de 26dp queda completa dentro) y padding vertical simétrico para una
  línea de 4dp centrada, claramente más delgada; bola verde igual (26dp).
- REPETICIÓN deslizamiento: números verdes pero el video no se movía.
  Causa exacta: seekExact (deslizamiento y barra) usaba
  SEEK_CLOSEST_SYNC, el modo que en v22 ya se comprobó que en algunos
  códecs del Redmi no mueve la posición; < > usan seek plano y sí
  funcionan. Además si `prepared` quedaba en false el seek se descartaba
  en silencio. Ahora seek plano como < >, recuperación del flag si hay
  duración, destino encolado si aún prepara (se aplica en onPrepared),
  reanudación en OnSeekComplete (respaldo 700ms) en vez de start
  inmediato tras seekTo, y la barra/tiempo mantienen el destino hasta
  completar el seek (el ticker ya no regresa a la posición vieja).

## v40.0 — deslizamiento reimplementado, línea sin franja roja (repetición)
- REPETICIÓN deslizamiento (video de Tadeo: números saltaban
  00:18→00:11→00:01→00:23 y el video se quedaba/regresaba). Causas:
  destino incremental con multiplicador por velocidad del dedo (hasta
  ×4), base = getCurrentPosition() vieja al deslizar otra vez con un
  seek en curso, coordenadas locales y umbral diagonal 1.15×.
  Ahora gesto reimplementado: coordenadas crudas de pantalla, bloqueo
  de dirección al primer movimiento claro (|dx|≥|dy|, 10dp), padre sin
  interceptar, destino = posición de inicio + distancia total del dedo
  (40dp = 1s, SIN multiplicador de velocidad; sigue al dedo 1:1 y es
  reversible), base = destino en curso si lo hay, un solo seek al
  soltar, pausado se queda pausado y corriendo reanuda. seekExact
  verifica la posición real ~1.1s después y reintenta UNA vez si quedó
  >1s atrás del destino (o ≠ destino en pausa). Lógica probada con
  casos sintéticos (monótona, reversible, clamp antes del final,
  base = destino en curso).
- Barra: la franja roja arriba de la línea amarilla era el borde
  superior del panel (la línea iba centrada 12-14dp abajo). Ahora el
  centro de la línea y de la bola queda exacto en la orilla superior
  del panel (margen superior negativo, sin recorte), una sola línea
  alineada rojo claro/amarillo sin capa desalineada, de 6dp (un poco
  más ancha que los 4dp de v39); bola verde igual (26dp), sin
  sobresalir a izquierda/derecha.

## v41.0 — barra a las esquinas en horizontal, deslizamiento como v39
- Tadeo: el ancho de la línea ya quedó y ya no sobresale, pero la
  barra se había movido de lugar; pidió volverla a la orilla
  izquierda y al lado derecho señalado en su foto. SOLO horizontal:
  márgenes negativos iguales a los insets del panel y padding
  lateral 0, línea de 6dp de orilla a orilla en ambas esquinas,
  bola verde igual (26dp). Los botones de abajo conservan el
  padding/inset del panel (no quedan tapados). Vertical como v40.
- Deslizamiento: "ya quedó peor, se para el video al deslizar,
  déjalo como estaba antes". Se revierte el gesto a la
  implementación de v39 (scrubber v36: coordenadas locales, umbral
  diagonal, destino incremental proporcional a distancia y
  velocidad, vista previa sin seekTo y un solo seek al soltar
  reanudando si corría) y se quita la verificación/reintento de
  v40. Se conserva seekExact de v39 (seek plano como < >).

## v42.0 — derecha de la barra antes de navegación, seek único (repetición)
- Foto de Tadeo: izquierda ya quedó como v41 y NO se tocó
  (margen -insetL, padding izquierdo 0, línea a la orilla). Derecha
  restaurada como antes de v41: sin margen negativo, padding
  derecho 13dp, la línea termina antes del inset de navegación y
  la bola verde de 26dp se ve completa (thumbOffset progresivo
  0→13dp solo para alinear la bola al acercarse al final).
- REPETICIÓN seek: < > no movían ±5 s y al deslizar los números
  verdes se movían pero el vídeo se quedaba en un fragmento. Causa
  común en el código: varias rutas emitían seekTo encima de un seek
  todavía en curso (barra en ACTION_DOWN y otra vez en ACTION_UP,
  < > rápidos acumulando, aspecto en pausa con SEEK_CLOSEST,
  reanudar posición + toques/deslizamiento encolados en onPrepared)
  y start()/pause() antes de OnSeekComplete; además quedaban
  pendientes (seekHold/resume/stepTarget) al cambiar de vídeo y los
  fallos de estado se tragaban en silencio. Ahora hay una ruta
  única: un solo seekTo plano en vuelo, destinos nuevos guardados
  como último pendiente y aplicados en OnSeekComplete, watchdog de
  1 s con un reintento si el aviso nunca llega, estado limpio al
  cambiar/liberar/error/completar, callbacks de vídeos anteriores
  ignorados y reapertura en el destino si el MediaPlayer ya no
  admite seek. < >, deslizamiento, barra, aspecto y seek inicial
  pasan por esa ruta; pausado se queda pausado y corriendo reanuda.

## v43.0 — < > buscan directo en cada toque (repetición)
- Tadeo: las flechas < y > solo funcionaban tocándolas dos veces
  muy rápido, sin adelantar/atrasar los 5 segundos; pidió detectar
  toques rápidos y adelantar rápidamente de 5 en 5.
- Causa en el código: el toque ya actuaba en ACTION_DOWN (v22),
  pero la cola de seek único de v42 retenía el destino de cada
  toque hasta OnSeekComplete (o el watchdog de 1 s) si había un
  seek en vuelo, así que un solo toque no se notaba y solo al
  segundo toque rápido salía el destino acumulado.
- Ahora < > usan seekStepNow: player.seekTo plano DIRECTO en cada
  ACTION_DOWN, sin esperar a que complete el seek anterior; toques
  rápidos acumulan el destino 5 en 5 (5, 10, 15...) sobre
  stepTarget y cada toque emite su seek al instante. Presión larga
  sigue repitiendo cada 350 ms tras 450 ms y también acumula.
  Un completado de un seek anterior de < > ya no limpia ni pausa
  si la posición aún está lejos del último destino. Barra,
  deslizamiento, aspecto y seek inicial conservan la cola única
  de v42; barra como v42 (izquierda intacta, derecha antes de la
  navegación). Pausado se queda pausado y corriendo reanuda.

## v44.0 — < > buscan en pausa, sin doble trabón (repetición)
- Tadeo: sigue igual; un solo toque se traba dos veces y adelanta
  después, debe adelantar/retrasar a un toque sin trabarse y servir
  presionando rápido, porque se queda en la misma escena con
  repetición de sonido.
- Sin librerías ExoPlayer/Media3 en caché en el workspace y el
  build es sin Gradle/red, así que se sigue con MediaPlayer pero
  cambia la estrategia: buscar con el vídeo corriendo en los
  códecs de su Redmi repetía escena/sonido mientras el seek lento
  a keyframe completaba, y el watchdog de v42/v43 reintentaba un
  segundo seek (el segundo trabón). Además la guarda de v43
  retenía la reanudación si el keyframe caía lejos del destino.
- Ahora el primer toque en < > pausa al instante (si corría) y
  emite un único seekTo plano; OnSeekComplete reanuda de inmediato
  si corría o se queda en pausa si estaba en pausa, sin reintentos
  de watchdog para flechas y sin retener por distancia al destino.
- Toques rápidos (y presión larga) con un seek en vuelo NO emiten
  seeks encimados: solo acumulan el destino 5 en 5 sobre
  stepTarget/pendiente y sale un único seek final al completar el
  actual (o al aquietarse 180 ms si ya no hay seek en vuelo).
  Barra, deslizamiento, aspecto y seek inicial sin cambio (cola
  única de v42); barra como v42. Desborde a siguiente/anterior
  del álbum intacto.

## v45.0 — compatibilidad Android 10 en adelante (2026-12-29)
Tadeo confirmó la v44 («ya quedaron las 2») y pidió compatibilidad
desde Android 10 hasta Android 17 y futuros sin cambiar nada.
minSdk 33 -> 29 (Android 10), target/compileSdk 36 (Android 16),
mismo paquete y clave: instala como actualización. Sin cambios
visuales ni de comportamiento en Android 13/16.

| Android | Permiso | Borrar ajenos | Barras/insets | Retroceso |
|---|---|---|---|---|
| 10 (API 29) | READ/WRITE_EXTERNAL_STORAGE + legacy | delete directo + consentimiento por elemento | banderas SYSTEM_UI + insets/corte | onBackPressed |
| 11-12 (API 30-32) | READ_EXTERNAL_STORAGE | diálogo en lote | WindowInsetsController/Type | onBackPressed |
| 13 (API 33) | READ_MEDIA_VIDEO | diálogo en lote | idem | predictivo |
| 14-16 (API 34-36) | + acceso parcial | diálogo en lote | idem | predictivo |
| 17+ (futuro) | target 36; sin garantía hasta probarlo | idem | idem | idem |

- Auditoría de bytecode contra api-versions.xml: referencias
  >API 29 solo en `Compat.java`, protegidas por versión
  (createDeleteRequest, getDirectory, WindowInsetsController,
  WindowInsets.Type, setDecorFitsSystemWindows).
- Iconos y fuentes binarios van en `assets-b64/` (base64) y
  `build.sh` los restaura si faltan, para poder subirlos a GitHub.
- APK en el repo: `releases/ReproductorVideoLG-v45.apk.b64`
  (decodificar con `base64 -d`). SHA-256 en `releases/README.md`.
- Android 10-12 sin probar en dispositivo (Tadeo prueba 13 y 16).

## v47.0
Fundido de interfaz sin trabón: insets reservados estables (la barra amarilla ya no se reacomoda al aparecer/desaparecer la navegación) y un solo animador para todas las barras. Misma transición (120ms vertical, 250ms horizontal). No subida a GitHub.

## v48.0 — panel inferior completo al instante, sin recorte (repetición)
Tadeo: sigue igual, se ve trabado y no se ve completo (video
2026-12-29). En su video la bola verde se ve cortada a la mitad
exacto en la orilla del panel rojo. Causa: en v47 el panel
inferior fundía con alpha + LAYER_TYPE_HARDWARE; la capa de
hardware recorta todo lo que sobresale de los límites de la vista,
y la línea amarilla/roja y la bola van con margen superior
negativo sobre la orilla del panel (v40), así que quedaban
recortadas durante y tras la transición.
Arreglo distinto: el panel inferior (con la barra de nivel) ya no
entra al fundido: aparece/desaparece COMPLETO al instante, alpha
siempre 1, sin capa de hardware y sin translation (auditado: no
hay translationY en PlayerActivity). Solo funden la barra
superior, captura y velocidad (120ms vertical / 250ms horizontal,
como antes), también sin capas de hardware, desde el alpha actual
y con estado final forzado (alpha destino, visibilidad) solo por
el animador vigente. Insets estables de v47 se conservan.
Seek < >/deslizar/barra sin cambio. No subida a GitHub.

## v49.0 — opciones de menú en Vampire Wars
Tadeo (foto 2026-12-29, menú verde con Abrir/Ocultar álbum/
Eliminar carpeta en fuente por defecto): cambiar esa fuente por
la última que mandó, no Olde English = Vampire_Wars.ttf.
- Opciones de menú/diálogo en Vampire Wars, rojo oscuro sin
  contorno, mismo tamaño: desplegables de la lista (Videos/
  Carpetas/Recientes, Cuadrícula/Lista/Carpeta, Título/Fecha/
  Tamaño/Tipo), Ocultar álbumes, presión larga en video/carpeta,
  Detalles/Eliminar, y en el reproductor menú ⋮, Proporción,
  Subtítulo, Velocidad, Ajustes, Brillo y errores.
- Causa de la foto: las filas de AlertDialog.setItems las crea
  el ListView después de show() y el recoloreo no las alcanzaba;
  ahora showColored recolorea otra vez tras el layout (y a los
  80ms), agrandando el texto una sola vez (tag de guarda).
- Títulos como ya se veían (Olde English): título de diálogo,
  cabeceras Ocultar álbumes/Proporción/Ajustes/Detalles/Brillo y
  demás menús con título; título del video y números verdes sin
  cambio. Vampire Wars trae acentos/ñ; ✓/●/○ caen a la fuente
  del sistema.
- Sin cambios en seek/barra/interfaz v48. No subida a GitHub.

## v51.0 — Favoritos verde, Olde English vista/orden, sync
- Favoritos sigue en desplegable Videos (verde): Videos/Carpetas/Recientes/Favoritos/Ocultar/Mostrar; vista Carpeta muestra álbumes con favoritos.
- Solo desplegables vista (Cuadrícula/Lista/Carpeta) y orden (Título/Fecha/Tamaño/Tipo) en Olde English; demás menús Vampire Wars.
- Causa sync: canonicalFav revisaba segmento -2 ("media") en vez de -3 ("video/images"), así URI external_primary del reproductor no coincidía con external de Galería. Corregido en ambas; favoritos viejos se canonicalizan al leer. Sin GitHub.

## v52.0 (2026-12-29)
- **Favoritos en el recuadro verde de vista**: Cuadrícula / Lista / Carpeta / **Favoritos** (además del desplegable Videos). Muestra álbumes con favoritos; tocar uno muestra sus vídeos.
- Sincronización de ★ con Galería por tres vías: proveedor, broadcast explícito a `FavoritesReceiver` y archivo compartido `Download/LGApps/favoritos.txt` (MediaStore). Al abrir el Reproductor reenvía todos los favoritos conocidos.
- Vista/orden en Olde English; demás menús Vampire Wars. Sin subir a GitHub.

## v53.0 (2026-12-29)
- Videos copiados por PC a Pictures/<carpeta>/<subcarpeta> no aparecían
  (ni en Recientes): no estaban indexados en MediaStore.Video; la
  consulta nunca excluyó subcarpetas. Al cargar se pide escaneo
  (MediaScannerConnection) de Pictures/Movies/DCIM/Download (máx. 1/min)
  y al terminar se recarga una vez. Respaldo MediaStore.Files
  (media_type/mime/extensión video, Pictures/Movies/DCIM/Download
  anidado, MATCH_PENDING incluido) con URI Files. Recientes/Fecha usa
  max(DATE_MODIFIED, DATE_ADDED): copiar por PC conserva fecha vieja.
- Recuadro Videos/Carpetas/Recientes/Favoritos/Ocultar/Mostrar en
  Olde English (como vista/orden). Sin subir a GitHub.

## v54.0 (2026-12-29) — audio de grabaciones de iPhone
- Tadeo: unos MP4 grabados con iPhone se ven pero no se escuchan;
  los demás sí. No puede enviar muestra. Galería no se tocó.
- Detalles (lista y reproductor) muestra pistas totales
  (video/audio), códec de video y de audio con nombre y mime
  (H.264/HEVC, AAC, AC-3/E-AC-3, ALAC, Opus...), canales, Hz y
  kbps; si el archivo no trae pista de audio lo dice tal cual.
- Selección de audio: al abrir elige la mejor pista (AAC primero;
  a igualdad más canales/muestreo y la última). Menú ⋮ nuevo
  apartado Audio para cambiar de pista si trae varias.
- Si MediaPlayer no selecciona ninguna pista pero el archivo sí
  trae audio, se intenta decodificar aparte con
  MediaCodec+AudioTrack sincronizado con la posición (solo en ese
  caso; el audio normal no se toca). Si el teléfono no trae
  decodificador para ese códec, diálogo claro nombrándolo en vez
  de silencio, con opción de abrir con otro reproductor.
- Sin subir a GitHub.

## v55.0 (2026-12-29) — menú ⋮ Olde English, subtítulos ES/EN
- Recuadro del menú ⋮ dentro del video (Proporción de pantalla /
  Subtítulo / Audio / Compartir / Ajustes / Detalles) en
  Olde English; demás menús siguen en Vampire Wars.
- Subtítulo: Automático (español/inglés) / Español / Inglés /
  Apagado, guardado para todos los videos. Automático detecta el
  idioma del audio y pone el otro (audio inglés -> español,
  audio español -> inglés), con respaldo a la pista disponible.
- Fuentes: pista de subtítulos integrada (timed text) o archivo
  externo .srt/.vtt con el mismo nombre del video en su carpeta
  (variantes .es/.esp/.en/.eng), buscado por archivo físico y
  MediaStore.Files. Estilo película: Olde English mediano (24sp),
  amarillo con contorno negro, abajo al centro sobre el panel.
- Sin reconocimiento de voz: si el video no trae pista ni
  archivo .srt/.vtt, aviso claro; no se inventan subtítulos.
- Galería no se tocó. Sin subir a GitHub.

## v56.0 (2026-12-29) — sin Subtítulo, audio MKV DTS/AC-3
- Tadeo: dejarlo sin opción de subtítulos y quitarla del recuadro
  ⋮; la letra de ese recuadro en Olde English. No puede enviar el
  video sin sonido (muy pesado), pero recuerda que lo grabó de un
  .mkv: audio probablemente DTS/AC-3.
- Menú ⋮: Proporción de pantalla / Audio / Compartir / Ajustes /
  Detalles (sin Subtítulo; Audio se queda). Todas las filas en
  Olde English (verificado: menuDialog oldeRows=true aplica la
  fuente a cada fila). Subtítulos forzados apagados: no se carga
  .srt/.vtt ni pista integrada, y se quitó el diálogo Subtítulo.
- Audio MKV reforzado: antes el fallback MediaCodec solo entraba
  si MediaPlayer no seleccionaba ninguna pista; en DTS/AC-3 puede
  seleccionarla y quedarse mudo. Ahora si la pista es DTS/DTS-HD/
  TrueHD/AC-3/E-AC-3 y el teléfono trae decodificador
  (MediaCodecList.findDecoderForFormat), se deselecciona el audio
  de MediaPlayer y se decodifica aparte con el decodificador
  exacto para el formato (csd del MKV), con mezcla 5.1/7.1 o PCM
  float a estéreo PCM16. Igual al elegir la pista en Audio.
- Si es DTS/TrueHD y el teléfono NO trae decodificador: aviso
  claro nombrando el códec (con opción de otro reproductor) en
  vez de silencio. AC-3/E-AC-3 sin decodificador listado se deja
  a MediaPlayer (algunos fabricantes lo decodifican).
- Detalles nombra DTS/DTS-HD/TrueHD/PCM y, en códecs surround,
  si el teléfono trae decodificador o no.
- Galería no se tocó. Sin subir a GitHub.

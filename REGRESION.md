## v46 restaurada

- Abrir en Android 16 y 13; lista, reproducir, < > y deslizar como v44.
- No afirmar corregido antes de prueba en teléfono.

# Regresión — Reproductor de Video LG

Marcar cerrado solo cuando Tadeo lo confirme en su Redmi.

## Lista v14 (fotos/vídeo 2026-12-28)
- [ ] Barra: claqueta azul, caja «Videos» con triangulito, iconos
      vista/orden con triangulito, compartir; desplegable
      Videos/Carpetas/Recientes funciona.
- [ ] Secciones #/letras turquesa con línea al ordenar por Título;
      filas título turquesa cursiva + duración + círculo/SD.
- [ ] Menú vista Cuadrícula/Lista/Carpeta con ✓ turquesa; las tres
      vistas funcionan, carpeta abre y retroceso vuelve.
- [ ] Menú orden Título/Fecha/Tamaño/Tipo reordena de verdad.
- [ ] Compartir → selección: Selec. todo, contador, casillas,
      Cancelar/Compartir (gris sin selección), comparte varios.
- [ ] Transiciones: menús bajan con fundido, vista funde, barra de
      selección sube; sin cierres al tocar primera fila/mosaico.

## Reproductor (v11–v13, sin cambios en v14)
- [ ] Bola verde sin cuadrado, título/números Olde English verde
      con contorno rojo muy delgado, iconos centrales grandes
      morado/azul/rosa, barra baja.
- [ ] Deslizar corto = 1 s, proporcional; dobles flechas ±5 s.
- [ ] Nombres reales de archivo (no fechas de metadatos).
- [ ] Menú ⋮ verde con letras azules Olde English; Ajustes igual.
- [ ] Captura junto a la barra, velocidad −/+ hasta 3.0x,
      inmersivo, gestos brillo/volumen, toque esconde interfaz.

## v15 (reporte 2026-12-28 noche)
- [ ] Vídeo interno muestra solo círculo; vídeo en SD solo icono SD;
      carpeta dice interno/SD y misma carpeta en ambos se separa.
- [ ] Línea de reproducción delgada con bola verde visible.
- [ ] Solo desaparece barra de estado; navegación visible; iconos
      superiores bajados/chicos sin sobresalir.
- [ ] Retroceso en selección vuelve a la lista (no sale); en carpeta
      vuelve a carpetas.
- [ ] Eliminar un vídeo (interno y SD) permanente; cancelar no dice
      eliminado; sin error ni cierre.
- [ ] Presión larga en carpeta → Eliminar carpeta borra vídeos y
      carpeta; panel inferior rojo oscuro 30% alpha.

## v16 (reporte 2026-12-28 noche)
- [ ] Captura visible arriba de la barra, a la izquierda, no escondida.
- [ ] Botones superiores chicos (estrella, ⋮, título).
- [ ] Al entrar a un vídeo se esconden barra de estado y navegación;
      deslizar desde el borde las muestra y se re-esconden.
- [ ] Deslizar vertical abajo de la línea NO cambia brillo/volumen;
      arriba de la línea sí (izquierda brillo, derecha volumen).
- [ ] Entrar/regresar del reproductor y cambiar vista/carpeta con
      efecto cubo; filas/mosaicos en cascada.

## v17 (foto 2026-12-28 21:30)
- [ ] Lista: barra pizarra completa bajo la barra de estado, sin el
      color verde del navbar tapándola; iconos superiores chicos.
- [ ] Retroceso desde selección/carpeta y regreso del reproductor
      con cubo invertido; avanzar con cubo normal.
- [ ] Título verde grande con mini contorno rojo; números al
      deslizar igual; estrella/⋮ chicos; inmersivo al entrar.
- [ ] Símbolos < ❚❚ > grandes y presionables sin encimar velocidad.

## v18 (reporte 2026-12-28 21:45)
- [ ] Tocar ▸▸ muchas veces rápido: avanza 5 s por toque acumulado
      (+10/+15 s…) sin trabarse; igual ◂◂ hacia atrás.
- [ ] Adelantar hasta pasar el final: salta al vídeo siguiente;
      retroceder antes del inicio: va al anterior cerca del final.
- [ ] Presión larga en ◂◂/▸▸ repite acumulando.
- [ ] Todos los botones se hunden al presionar (centrales, estrella,
      ⋮, captura, bocina, velocidad, menús, lista, Cancelar/
      Compartir) y regresan al soltar, sin perder el click.

## v19 (repetición v18, reporte 2026-12-28 23:02)
- [ ] REPETICIÓN: tocar ▸▸/◂◂ mueve el vídeo AL INSTANTE en cada
      toque (no solo la etiqueta −10/−15/−20); toques rápidos
      acumulan ±5 s y se ven reflejados sin esperar.
- [ ] Adelantar más allá del final salta al siguiente; retroceder
      antes del inicio va al anterior; presión larga repite al
      instante.
- [ ] Tocar la barra en un vídeo corto (4 s / 20 s) pone el vídeo
      justo en el tiempo señalado (mitad, 3/4), sin regresar al
      principio; arrastrar y soltar igual de exacto.
- [ ] Botón ⋮ de 3 líneas grande (52dp), se hunde al presionar y
      no encima el título.

## v20 (foto 2026-12-28 23:30, vertical)
- [ ] En vertical < ❚❚ > centrados y repartidos en todo el ancho,
      ya no a la izquierda; en horizontal igual de centrados.
- [ ] Velocidad − 1.0x + arriba de los controles centrales, centrada,
      visible y presionable sin encimar barra ni captura.
- [ ] Barra a todo el ancho; tiempo actual/total visibles; captura
      arriba de la barra a la izquierda, no escondida.
- [ ] Seek instantáneo ±5 s, barra exacta, ⋮ grande y demás de v19
      siguen igual.

## v21 (reporte 2026-12-28 23:31)
- [ ] Títulos en lista/cuadrícula/carpetas con fuente Branda, rojos
      con contorno azul claro delgado, legibles sobre blanco y sobre
      la miniatura; duración sigue turquesa.
- [ ] Vídeo interno: círculo con anillo y «NN%» = porcentaje usado
      del almacenamiento interno (comparar con Ajustes del teléfono);
      vídeo en SD sigue con icono SD, sin círculo.
- [ ] Título dentro del reproductor sigue verde Olde English;
      controles centrados/velocidad arriba de v20 sin cambios.

## v22 (corrección 2026-12-28 23:34 + REPETICIÓN ◂◂/▸▸ en v21)
- [ ] En VERTICAL: velocidad − 1.0x + arriba de los controles,
      centrada; < || > repartidos en tres celdas; tiempos visibles.
- [ ] En HORIZONTAL: como antes de v20 — velocidad abajo a la
      derecha bajo el tiempo total, < || > agrupados en el centro,
      tiempo actual + bocina a la izquierda; NADA de velocidad arriba.
- [ ] Girar vertical↔horizontal reproduciendo: no se pierde la
      posición ni la velocidad, no se reinicia el vídeo, el panel
      cambia de forma y la captura queda arriba de la barra.
- [ ] REPETICIÓN: tocar ▸▸ mueve el vídeo +5 s AL TOCAR (no al
      soltar) en vertical Y en horizontal; ◂◂ igual −5 s; toques
      rápidos acumulan; presión larga repite; pasar el final salta
      al siguiente y retroceder antes del inicio va al anterior.
- [ ] Títulos Branda y círculo % de v21 sin cambios.

## v23 (reporte 2026-12-28 23:39, vídeo)
- [ ] Tocar la zona roja vacía del panel inferior esconde la
      interfaz con fundido; tocar el vídeo la regresa.
- [ ] Tocar zona vacía de la barra superior también alterna.
- [ ] Botones < || >, barra de reproducción, velocidad −/+,
      bocina, estrella, ⋮ y captura actúan normal y NO esconden
      la interfaz al tocarlos.
- [ ] Arrastrar sobre el panel rojo no esconde la interfaz.
- [ ] Seek ±5 s instantáneo y orientación v22 sin cambios.

## v24 (reporte 2026-12-28 23:48)
- [ ] Tocar el vídeo con interfaz escondida: aparece la interfaz y
      SOLO la barra de navegación (la de estado sigue escondida),
      en vertical Y en horizontal; la navegación no se va sola
      mientras la interfaz está visible.
- [ ] Tocar otra vez (o esperar auto-ocultado): se esconden
      interfaz y navegación; salir con el botón de navegación
      funciona sin deslizar desde el borde.
- [ ] Botón de velocidad − 1.0x + fondo pistache con texto legible
      en vertical y horizontal; −/+ y lista de velocidad funcionan.
- [ ] Estrella de favorito grande (44dp), se rellena al marcar y no
      encima el título.
- [ ] Zona roja, seek ±5 s instantáneo y orientación v22/v23 igual.

## v25 — rutas a probar
- [ ] Horizontal con navegación a la derecha: el + de velocidad y
      el final de la barra se ven completos, nada tapado.
- [ ] Horizontal girando al otro lado y vertical: igual, sin tapar.
- [ ] Velocidad pistache claro con contorno turquesa, legible.

## v26 — rutas a probar
- [ ] Horizontal con navegación a un lado: la barra de reproducción
      queda pegada a la navegación, sin hueco grande y sin taparse
      el + de velocidad; girando al otro lado igual.
- [ ] Deslizar vertical en la zona roja izquierda: sube/baja el
      brillo; en la derecha: el volumen. Toquito en zona roja
      sigue escondiendo la interfaz.
- [ ] Botones < || >, barra y velocidad actúan normal, sin que el
      gesto de nivel les robe el toque.
- [ ] Barras de brillo/volumen un poco más anchas y legibles.

## v27 — rutas a probar
- [ ] Desplegable Videos → Ocultar álbumes: marcar carpetas, Guardar;
      desaparecen de Videos/Lista/Cuadrícula/Carpeta/Recientes y al
      reabrir la app siguen ocultos.
- [ ] Mostrar álbumes ocultos: reaparecen marcados «Oculto» en
      Carpeta; Ocultar álbumes ocultos los esconde otra vez.
- [ ] Presión larga en carpeta: Ocultar/Mostrar álbum funciona.
- [ ] Abrir menús seguidos (vista, orden, presión larga, ⋮, Ajustes):
      fondo verde, luego azul rey, luego rosa, y se repite; letras
      legibles en los tres.
- [ ] Fondo general amarillo muy claro en toda la lista/cuadrícula/
      carpetas/selección, sin franjas blancas.
- [ ] VERTICAL: velocidad arriba de la barra a la derecha, captura a
      la izquierda, no estorba; se esconde/muestra con la interfaz.
- [ ] HORIZONTAL: nada cambió, velocidad abajo a la derecha.

## v28 — rutas a probar
- [ ] HORIZONTAL: velocidad arriba de la barra a la derecha, enfrente
      del screenshot a la izquierda; −/+ y lista funcionan; no tapa
      la navegación ni el tiempo total; se esconde/muestra con la
      interfaz y al tocar la zona roja.
- [ ] VERTICAL: panel rojo más bajo/chico pegado abajo, estorba menos;
      velocidad arriba a la derecha y captura a la izquierda como v27;
      < || > y barra exactos/seek instantáneo sin cambios.
- [ ] Girar vertical↔horizontal: velocidad queda enfrente de la
      captura en ambas, sin perder posición ni velocidad.
- [ ] Menús seguidos verde→azul rey→rosa: letras Gothik Steel
      turquesa con contorno verde claro muy delgado, más grandes y
      legibles en los tres fondos (lista, ⋮, Ajustes, Detalles,
      ocultar álbumes, eliminar).
- [ ] ⋮ → Proporción de pantalla → Pantalla completa: salir del
      vídeo, entrar a otro y reabrir la app; sigue en pantalla
      completa en todos. Cambiar a Ajustar también se guarda.

## v29 — rutas a probar
- [ ] Menús seguidos verde→azul rey→rosa (lista, ⋮, Ajustes,
      Detalles, ocultar álbumes): letras Gothik turquesa con
      contorno NEGRO, legibles en los tres fondos.
- [ ] Velocidad como la foto: círculos − x1.0 + sin pastilla,
      − con contorno verde neón, + amarillo neón, etiqueta blanca;
      −/+ y tocar x1.0 (lista) funcionan en vertical y horizontal,
      arriba de la barra enfrente de la captura, sin tapar navegación.
- [ ] Botón girar pantalla rojo neón junto al ⋮: tocar en vertical
      pasa a horizontal y viceversa, sin perder posición ni
      velocidad; panel/velocidad/captura quedan bien en ambas.
- [ ] Confirmadas sin cambio: < > seek instantáneo, tocar alterna
      interfaz + solo navegación, deslizar zona roja brillo/volumen,
      Pantalla completa guardada entre vídeos.

## v30 — rutas a probar
- [ ] REPETICIÓN v29: desplegable Videos/Carpetas (foto de Tadeo) y
      menús verde→azul rey→rosa: letras Gothik turquesa CON
      contorno negro visible alrededor, legibles, sin mancha.
- [ ] Velocidad: − verde neón, + NARANJA neón (ya no amarillo),
      etiqueta x1.0; −/+ funcionan en vertical y horizontal.
- [ ] Botón girar pantalla rojo neón CON contorno negro delgado
      junto al ⋮; gira vertical↔horizontal sin perder posición.
- [ ] Confirmadas sin cambio: < > seek instantáneo, tocar alterna
      interfaz + solo navegación, zona roja brillo/volumen,
      Pantalla completa guardada.

## v31 — rutas a probar
- [ ] Estrella y título pegados a la orilla izquierda; barra de
      reproducción de orilla a orilla con el amarillo extendido,
      en vertical y horizontal, sin que la navegación tape nada.
- [ ] ⋮ → Proporción de pantalla con el vídeo PAUSADO: tocar cada
      opción, la marca ● se mueve a esa opción y la imagen cambia
      al instante sin dar play; igual corriendo; salir/entrar a
      otro vídeo conserva la opción marcada.
- [ ] Menús verde→azul rey→rosa: letras Gothik NEGRAS con contorno
      TURQUESA, legibles (lista, ⋮, Ajustes, Detalles, ocultar).
- [ ] Confirmadas sin cambio: < > seek instantáneo, tocar alterna
      interfaz + solo navegación, zona roja brillo/volumen,
      velocidad − verde / + naranja, girar pantalla.

## v32 — rutas a probar
- [ ] Menús verde→azul rey→rosa (lista, ⋮, Ajustes, Detalles,
      ocultar): letras Vampire Wars TURQUESA con contorno ROJO
      delgado, legibles.
- [ ] SOLO horizontal: estrella/título en la esquina, barra con
      amarillo hasta el borde, captura a la esquina izquierda y
      velocidad a la derecha, sin hueco de la orilla.
- [ ] Vertical igual que v31 (no se movió nada).
- [ ] Confirmadas sin cambio: < > seek instantáneo, tocar alterna
      interfaz + solo navegación, zona roja brillo/volumen,
      proporción inmediata y guardada, girar pantalla.

## v33 — rutas a probar
- [ ] Horizontal: barra de reproducción como antes de v32, sin tapar
      velocidad/botones derechos; estrella/título/captura esquina.
- [ ] REPETICIÓN seek: tocar > y < pausado y corriendo, rápido
      varias veces: se mueve ±5 s por toque al instante, SIN
      mensaje «Cargando…» ni etiqueta -10/-15/-20; desborde al
      siguiente/anterior; tocar mientras carga otro vídeo también
      cuenta.
- [ ] Menús verde→azul rey→rosa: letras Vampire Wars ROJO OSCURO
      sin contorno, legibles.
- [ ] Confirmadas: tocar alterna interfaz + solo navegación, zona
      roja brillo/volumen, proporción inmediata/guardada, girar.

## v34 — rutas a probar
- [ ] Horizontal y vertical: ⋮ (3 líneas) y girar pantalla arriba a
      la derecha completos, sin que la navegación los tape; ambos
      presionables.
- [ ] Barra amarilla extendida hasta la orilla IZQUIERDA; lado
      derecho igual que v33, velocidad/botones sin tapar.
- [ ] Menús verde→azul rey→rosa: letras Olde English rojo oscuro
      sin contorno, legibles (lista, ⋮, Ajustes, Detalles, ocultar).
- [ ] Confirmadas: < > ±5 s sin mensajes, tocar alterna interfaz
      + solo navegación, zona roja brillo/volumen, proporción.

## v35 — rutas a probar
- [ ] Deslizar horizontal lento y rápido, corriendo y en pausa: el
      vídeo sigue el dedo y avanza/retrocede según la velocidad,
      sin quedarse trabado; al soltar queda en el tiempo mostrado.
- [ ] SOLO vertical: tocar esconde/muestra la interfaz y la barra
      roja baja rápido; horizontal igual que v34.
- [ ] Vista Carpeta: cambiar Título/Fecha/Tamaño/Tipo y ver que las
      carpetas se reordenan (fecha = vídeo más nuevo, tamaño = total).
- [ ] Confirmadas: < > ±5s sin mensajes, zona roja brillo/volumen,
      tocar alterna interfaz + solo navegación, proporción guardada.

## v36 — rutas a probar
- [ ] REPETICIÓN deslizamiento: deslizar horizontal lento y rápido,
      corriendo y en pausa: la barra/números siguen el dedo al
      instante sin trabarse, el vídeo se pausa durante el arrastre
      si corría, y al soltar salta UNA vez al tiempo mostrado y
      reanuda si estaba corriendo.
- [ ] Números grandes al deslizar: verdes Olde English CON contorno
      negro delgado visible sobre fondo claro y oscuro.
- [ ] Confirmadas: < > ±5s sin mensajes, tocar alterna interfaz +
      solo navegación, zona roja brillo/volumen, proporción
      guardada, carpetas ordenadas por fecha/tamaño/tipo.

## v37 — rutas a probar
- [ ] Título y números al deslizar verdes Olde English sin contorno.
- [ ] Deslizamiento horizontal como v36 (vista previa sigue el dedo,
      un solo seek al soltar, reanuda si corría).

## v38 — rutas a probar
- [ ] Desde Galería v42 abrir un video que NO sea el último del álbum: al terminar reproduce el siguiente del álbum solo.
- [ ] Adelantar con > más allá del final: salta al siguiente del álbum; retroceder antes del inicio: anterior.
- [ ] Abrir desde la lista propia del reproductor: sigue su lista como antes.
- [ ] Confirmadas: < > ±5s sin mensajes, scrubber v36, tocar alterna interfaz + solo navegación, proporción guardada.

## v39 — rutas a probar
- [ ] Horizontal y vertical: la línea amarilla/roja delgada (4dp) sin
      sobresalir del panel rojo a la izquierda; bola verde del mismo
      tamaño, completa en los extremos.
- [ ] REPETICIÓN deslizamiento: deslizar pocos segundos y muchos,
      corriendo y en pausa, desde la lista propia y desde Galería:
      al soltar el video queda en el tiempo de los números verdes y
      reanuda si corría; la barra no regresa a la posición vieja.
- [ ] Tocar/arrastrar la barra: mismo destino exacto (seek plano).
- [ ] Confirmadas: < > ±5s sin mensajes, siguiente del álbum Galería,
      tocar alterna interfaz + solo navegación, zona roja
      brillo/volumen, proporción guardada, velocidad − verde/+ naranja.

## v40 — rutas a probar
- [ ] REPETICIÓN deslizamiento: deslizar pocos segundos y muchos,
      lento y rápido, corriendo y en pausa, ida y vuelta sin soltar
      (números siguen al dedo sin saltos) y deslizar otra vez
      enseguida: al soltar el video queda en el tiempo de los números
      verdes, no regresa a la parte anterior; en pausa se queda en
      pausa en el destino.
- [ ] Barra: una sola línea rojo/amarillo de 6dp en la orilla superior
      del panel, SIN franja roja arriba de la amarilla, bola verde del
      mismo tamaño sobresaliendo limpia, sin sobresalir a los lados.
- [ ] Confirmadas: < > ±5s sin mensajes, tocar la barra tiempo
      exacto, tocar alterna interfaz + solo navegación, zona roja
      brillo/volumen (vertical sigue siendo brillo/volumen, no seek),
      siguiente del álbum Galería, proporción guardada, velocidad
      − verde/+ naranja, menús Olde English rojo oscuro.

## v41 — rutas a probar
- [ ] SOLO horizontal: línea rojo/amarillo de 6dp pegada a la
      orilla izquierda Y derecha (esquinas de la foto), bola verde
      igual, sin franja roja arriba; botones de abajo y velocidad
      sin tapar. Vertical como v40.
- [ ] Deslizamiento como v39: deslizar pocos y muchos segundos,
      corriendo y en pausa; al soltar busca una vez y reanuda si
      corría, sin quedarse parado.
- [ ] Confirmadas: < > ±5s sin mensajes, tocar la barra tiempo
      exacto, tocar alterna interfaz + solo navegación, zona roja
      brillo/volumen, siguiente del álbum Galería, proporción
      guardada, velocidad − verde/+ naranja.

## v42 — rutas a probar
- [ ] SOLO horizontal: orilla IZQUIERDA de la línea exacta como v41
      (no se tocó); derecha como antes de v41, la línea termina
      antes de la barra de navegación y la bola verde se ve
      completa también cerca del final, sin quedar tapada.
- [ ] REPETICIÓN seek < >: tocar > y < una vez y rápido varias
      veces, corriendo y en pausa: cada toque suma ±5 s, el vídeo
      sale del fragmento y queda en el destino; desborde al
      siguiente/anterior del álbum sigue funcionando.
- [ ] REPETICIÓN deslizamiento: deslizar pocos y muchos segundos,
      corriendo y en pausa, y deslizar otra vez enseguida: al
      soltar el vídeo queda donde marcan los números verdes y
      reanuda solo si corría.
- [ ] Tocar/arrastrar la barra, cambiar proporción en pausa y
      luego < > o deslizar: ningún seek deja el vídeo trabado.
- [ ] Confirmadas: tocar alterna interfaz + solo navegación, zona
      roja brillo/volumen, siguiente del álbum Galería, proporción
      inmediata/guardada, velocidad − verde/+ naranja, menús
      Olde English rojo oscuro, vertical como v41.

## v43 — rutas a probar
- [ ] REPETICIÓN < >: UN solo toque en > y en <, corriendo y en
      pausa: el vídeo se mueve ±5 s al instante, sin necesitar
      doble toque.
- [ ] Toques rápidos seguidos en > (y en <): acumula de 5 en 5
      (10, 15, 20 s...) sin esperar entre toques; presión larga
      repite y acumula; desborde al siguiente/anterior del álbum.
- [ ] Confirmadas: barra como v42 (izquierda a la orilla, derecha
      antes de la navegación, bola completa), deslizar pocos y
      muchos segundos, tocar la barra tiempo exacto, tocar alterna
      interfaz + solo navegación, zona roja brillo/volumen,
      siguiente del álbum Galería, proporción inmediata/guardada,
      velocidad − verde/+ naranja, menús Olde English rojo oscuro.

## v44 — rutas a probar
- [ ] REPETICIÓN < >: UN solo toque en > y en < corriendo: avanza/
      retrocede 5 s de una vez, SIN trabarse dos veces, SIN repetir
      escena ni sonido; en pausa se mueve 5 s y se queda en pausa.
- [ ] Presionar > rápido varias veces seguidas (y <): acumula de
      5 en 5 y queda en el destino final sin quedarse en la misma
      escena; presión larga repite y acumula; desborde al
      siguiente/anterior del álbum.
- [ ] Confirmadas: barra como v42 (izquierda a la orilla, derecha
      antes de la navegación, bola completa), deslizar pocos y
      muchos segundos, tocar la barra tiempo exacto, tocar alterna
      interfaz + solo navegación, zona roja brillo/volumen,
      siguiente del álbum Galería, proporción inmediata/guardada,
      velocidad − verde/+ naranja, menús Olde English rojo oscuro.

## v45 — compatibilidad Android 10+ (2026-12-29)
- [ ] Android 13 y 16 (los de Tadeo): todo igual que la versión
      confirmada; instala como actualización conservando ajustes.
- [ ] Android 10-12 (sin dispositivo para probar): permiso de
      almacenamiento, lista/álbumes, abrir, borrar permanente
      (en 10 puede pedir consentimiento por elemento), retroceso
      pantalla por pantalla, barras sin tapar controles.
- [ ] Android 17+: sin garantía hasta que exista y se pruebe;
      targetSdk 36.

## v47 (2026-12-29) — fundido de interfaz sin trabón
- Causa: al mostrar/esconder la navegación con la interfaz cambiaban los insets y el panel inferior (barra amarilla) se reacomodaba a mitad del fundido; además había un animador de alpha por barra y el alpha se reiniciaba a 0.
- Arreglo: insets reservados = máximo visto por orientación (sin reacomodo durante el fade; se reinician al girar), UN solo ValueAnimator para todas las barras desde el alpha actual, capa de hardware durante la animación. Transición conservada (120ms vertical / 250ms horizontal).
- Sin subir a GitHub (pedido de Tadeo). Probar: tocar mostrar/esconder varias veces seguidas en ambas orientaciones, auto-ocultado, < > y deslizar.

## v48 (2026-12-29) — panel inferior completo, sin recorte (repetición)
- Causa: capa de hardware del fundido v47 recortaba la línea y la
  bola que sobresalen sobre la orilla del panel (bola cortada a la
  mitad en el video de Tadeo).
- Arreglo: panel inferior fuera del fundido, aparece/desaparece
  completo al instante (alpha 1, sin capa, sin translation); solo
  funden superior/captura/velocidad sin capas de hardware.
- [ ] Tocar mostrar/esconder varias veces seguidas en vertical y
      horizontal: panel y barra amarilla completos al instante,
      bola verde entera sobre la orilla, sin trabón ni recorte.
- [ ] Auto-ocultado 3.5s igual; tocar a mitad del fundido de las
      otras barras no reinicia ni deja alpha a medias.
- [ ] Confirmadas: < > ±5s, deslizar, barra como v42, siguiente
      del álbum, proporción guardada, velocidad − verde/+ naranja.
- Sin subir a GitHub (pedido de Tadeo).

## v49 (2026-12-29) — opciones de menú en Vampire Wars
- Pedido: la fuente de las opciones (foto: Abrir/Ocultar álbum/
  Eliminar carpeta en fuente por defecto sobre verde) por la
  última que mandó Tadeo, no Olde English = Vampire_Wars.ttf.
- Causa de la foto: filas de setItems creadas tras show(), fuera
  del recoloreo; ahora recoloreo tras layout + 80ms, tamaño
  agrandado una sola vez.
- Alcance: todas las opciones de menú/diálogo en lista y
  reproductor, rojo oscuro sin contorno, mismo tamaño. Títulos
  se quedan en Olde English como ya se veían.
- [ ] Presión larga en carpeta: Abrir/Ocultar álbum/Eliminar
      carpeta en Vampire Wars rojo oscuro legible, título igual.
- [ ] Presión larga en video y desplegables Videos/vista/orden.
- [ ] Menú ⋮ del reproductor y Proporción/Subtítulo/Velocidad/
      Ajustes/Brillo: opciones Vampire Wars, títulos igual.
- [ ] Confirmadas: panel inferior completo al instante (v48),
      < > ±5s, deslizar, barra como v42, siguiente del álbum.
- Sin subir a GitHub (pedido de Tadeo, sigue vigente).

## v50 (2026-12-29) — sin recuadro de velocidad + Favoritos compartidos
- Pedido: quitar el cuadro central 1.75/1.00 al cambiar velocidad
  (estorba en medio); la estrella debe guardarse en Favoritos de
  la Galería; opción Favoritos en el desplegable verde con
  álbumes y videos.
- Causa estrella: guardaba un booleano local por hash, no
  aparecía en ningún lugar. Ahora favoritos compartidos vía
  FavoritesProvider de la Galería v46 (solo Galería/Reproductor),
  URI canónica external; sin Galería, conjunto local migrable.
- Favoritos (scope 3): lista/cuadrícula de videos favoritos;
  vista Carpeta = álbumes con favoritos; retroceso regresa a
  Favoritos. Ocultar álbumes se movió un lugar en el menú.
- [ ] Cambiar velocidad −/+ y desde diálogo: SIN recuadro central,
      solo cambia la etiqueta − x1.0 +.
- [ ] ★ en un video → aparece en Galería → Favoritos y en
      Reproductor → Favoritos; quitar ★ lo quita de ambos.
- [ ] Favoritos en vista Carpeta: álbumes con favoritos, abrir
      uno muestra solo sus favoritos, retroceso vuelve a Favoritos.
- [ ] Confirmadas: panel inferior completo (v48), menús Vampire
      Wars (v49), < > ±5s, deslizar, barra como v42, siguiente
      del álbum, proporción guardada.
- Sin subir a GitHub (pedido de Tadeo, sigue vigente).

## v51
- [ ] Desplegable Videos muestra Favoritos; Favoritos lista y Carpeta álbumes.
- [ ] Vista/orden Olde English; Videos y demás menús Vampire Wars.
- [ ] ★ reproductor aparece en Galería Favoritos y viceversa.

## v52
- [ ] Recuadro vista: Cuadrícula/Lista/Carpeta/Favoritos, ✓ en Favoritos al estar ahí; álbumes favoritos y vídeos dentro.
- [ ] ★ en reproductor aparece en Galería → Favoritos (instalar Galería v48).
- [ ] Confirmadas: panel inferior completo, < > ±5 s, deslizar, barra v42, siguiente del álbum.

## v53
- [ ] Carpeta PC en Pictures con 2 subcarpetas: abrir app, esperar
  segundos (escaneo+recarga), aparecen en Carpetas y Recientes.
- [ ] Recuadro Videos/... en Olde English; vista/orden igual.
- [ ] Favoritos sync, < > ±5s, deslizar, siguiente del álbum.

## v54 (2026-12-29) — audio iPhone sin sonido
- [ ] Video iPhone que no se oía: abrir y escuchar; si sigue sin
      sonido, Detalles y reportar Pistas/Códec de audio exactos.
- [ ] Menú ⋮ → Audio: si trae varias pistas, cambiar y oír cuál suena.
- [ ] Video normal con AAC: sonido igual que v53, sin eco/duplicado.
- [ ] Confirmadas: < > ±5s, deslizar, barra v42, panel inferior
      completo, Favoritos, siguiente del álbum, proporción guardada.
- Galería no se tocó. Sin subir a GitHub.

## v55 (2026-12-29) — menú ⋮ Olde English, subtítulos ES/EN
- [ ] Menú ⋮ en el video: opciones en Olde English; submenús y
      demás menús como antes (Vampire Wars).
- [ ] Video con subtítulos integrados ES/EN: Automático según
      idioma del audio; Español/Inglés fuerzan; Apagado los quita.
- [ ] Video con .srt/.vtt del mismo nombre en su carpeta:
      subtítulos amarillos Olde English con contorno negro,
      abajo al centro, sincronizados tras buscar con < >.
- [ ] Video sin subtítulos: aviso claro, sin texto inventado.
- [ ] Confirmadas: < > ±5s, deslizar, barra v42, panel inferior
      completo, Favoritos, siguiente del álbum, audio v54.
- Galería no se tocó. Sin subir a GitHub.

## v56 (2026-12-29) — sin Subtítulo, audio MKV
- [ ] Menú ⋮ en el video: Proporción/Audio/Compartir/Ajustes/
      Detalles, SIN Subtítulo, todas en Olde English.
- [ ] Video grabado de MKV que no se oía: abrir y escuchar
      (DTS/AC-3 decodificado aparte si el teléfono trae
      decodificador); si no, aviso claro con el códec y Detalles
      dice códec + decodificador sí/no.
- [ ] Video normal AAC: sonido igual, sin eco (fallback no entra).
- [ ] Confirmadas: < > ±5s, deslizar, barra v42, panel inferior
      completo, Favoritos, siguiente del álbum.
- Galería no se tocó. Sin subir a GitHub.

## v57 (2026-12-30) — brillo instantáneo, calidad original, rojo claro
- [ ] Deslizar vertical a la izquierda: el brillo cambia al
      instante, muy rápido, sin retraso; a la derecha volumen igual.
- [ ] Deslizar en la zona roja: brillo/volumen igual de rápido.
- [ ] Horizontal sigue buscando (scrub) y el toque sigue
      mostrando/escondiendo la interfaz.
- [ ] Botones − x1.0 + un poco más chicos, no estorban y se
      siguen tocando bien en vertical y horizontal.
- [ ] Vídeos que se veían borrosos: ahora nítidos en calidad
      original; girar pantalla no los vuelve borrosos.
- [ ] Rojo de menús/panel 20% más claro, ya no tan oscuro.
- [ ] Confirmadas: < > ±5s, barra v42, panel inferior completo,
      Favoritos, siguiente del álbum, audio v54/v56.
- Galería no se tocó.

## v58 (2026-12-30) — brillo instantáneo como el LG original
- [ ] Deslizar corto a la izquierda: brillo de mínimo a máximo
      (y al revés) al instante, siguiendo el dedo sin retraso,
      como en el video del LG original.
- [ ] Zona roja: brillo igual de rápido. Derecha: volumen igual.
- [ ] Al bajar el brillo los controles se siguen viendo.
- [ ] Horizontal sigue buscando; toque muestra/esconde interfaz.
- [ ] Confirmadas v57: velocidad chica, calidad original, rojo claro.

## v59 (2026-12-30)
- [ ] Brillo al mínimo: bajo pero visible, ya no ultra bajo/casi negro.
- [ ] Vertical: barras de brillo/volumen más cortas y anchas.
- [ ] Barra de reproducción un poco más abajo; controles igual.
- [ ] Panel rojo un poco más transparente.
- [ ] Brillo sigue rápido como v58; horizontal busca; toque alterna.

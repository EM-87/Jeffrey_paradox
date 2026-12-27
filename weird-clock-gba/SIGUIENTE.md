# Por dónde seguir

Para continuar el lunes 28 de diciembre a las 11. Rama
`claude/amazing-hopper-uv2q0p`; lo último hecho es `4a7acff`, la cara de la Luna.

## Siguiente paso

Los guiones del banco todavía cuentan cinco caras y ahora hay seis: agujas,
digital, sol/nocturnal, Tierra, **Luna**, planetas.

1. `tools/shots.sh`: corregir `caras` y `nochevieja_caras` (hay una pulsación más
   entre la Tierra y los planetas), repasar las demás escenas que cuentan
   pulsaciones de L/R y añadir una escena `luna`.
2. `tools/bench/busy.sh`, línea 23: `earth-planets` es ahora Tierra–Luna. Añadir
   la Luna quieta, viajando, y Luna–planetas.
3. `make shots measure wakes` y mirar las fotos.

## Cómo está

Comprobado, en el ordenador y en el emulador:

- `make test`: 6.290 comprobaciones, 0 fallos. Un clon limpio compila la ROM.
- La Luna abre, viaja por los días y vuelve a hoy; unos 6 fotogramas por imagen
  mientras viaja. Pila: 4.688 de 6.360 bytes en el peor recorrido.
- Las cuentas de la Luna, contra 400 instantes de una efeméride independiente:
  salidas y puestas a 38 s como mucho.

Sin comprobar desde que está la Luna:

- `make shots`, `make wakes` y las cargas de `make measure` (la pila sí).
- Encender directamente en ella; dormir y Nochevieja con ella delante; lugares
  polares y del sur en la ROM (en las pruebas sí están).
- Cuánto tarda en abrirse el calendario con la fase verdadera, y los textos de las
  esquinas de las demás caras, que ahora se cortan con «…» si no caben.
- `tools/gen_sky.c` necesita enlazar también `src/turns.c` y `src/moonsky.c`; no se
  ha vuelto a generar `src/skytab.h`.

En la consola de verdad no se ha confirmado nada posterior a la fase 8: dormir y
despertar, sonido, ciudades, Nochevieja, amanecer, cuenta, arranque y Luna.

## Lo que queda después

1. ROM de la fase 11 para probarla en la SP.
2. Vídeo de 60–90 s con la imagen y el sonido de la ROM (`rec:` y `wav:` del banco,
   y ffmpeg).
3. README como manual completo, `PLAN.md` y `capturas/`, que aún cuentan las fases
   antiguas: caras y botones, ajustes, sonidos, dormir, ciudades, la Luna,
   Nochevieja y su ensayo (START → Reloj → Nochevieja → A), el amanecer y la cuenta
   (editor de la alarma → A), compilar y el banco. Créditos: lobos, National Park
   Service / MSU Acoustic Atlas, Jennifer Jerrett (dominio público); Luna, NASA
   Scientific Visualization Studio, CGI Moon Kit (dominio público); Roboto
   (Apache 2.0), Noto Serif (OFL 1.1), zonas horarias de IANA. Falta mirar la
   licencia de `yautja.ttf`.
4. La comparativa con imágenes lado a lado, por el chat.

Idea suelta: la sombra de la Tierra sobre la Luna en los eclipses.

## Decidido

- Referencia: Weird Clock de Android 40.40. Fuera el módulo ETA, la clave de la Play
  Store y el reloj de un electrón.
- Se trabaja solo en esta rama, y sin pull request mientras no se pida.

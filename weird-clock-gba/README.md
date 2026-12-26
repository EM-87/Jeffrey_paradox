# Weird Clock para GBA

El port de Weird Clock (la app de Android de `weird-clock/`) a Game Boy
Advance. Las decisiones están en [`PLAN.md`](PLAN.md); la maqueta gráfica
que las midió, congelada tal como se midió, en [`mockup/`](mockup/).

Versión de referencia de Android: **40.40** (`a982a8b`, 25-12-2026). Lo que
vino después (el módulo ETA, la clave de Play Store) es de Android y no se
porta, como cualquier detalle que solo tenga sentido en el móvil.

## Estado

**Fase 1 hecha: reloj del cartucho y esfera básica.**

- La tarjeta del reloj: esfera de 160 a la derecha con la hora real, y a la
  izquierda la hora en siete segmentos, la fecha y de dónde sale la hora.
- **Con RTC** (cartucho con reloj, o mGBA con el reloj activado): se lee el
  chip en cada fotograma. El segundero salta en el instante en que cambia el
  segundo del chip.
- **Sin RTC** (EZ-Flash IV): la ROM lo detecta, arranca en «poner en hora»
  con la fecha de compilación, y cuenta el tiempo con los ciclos de la
  consola. Al apagarla se pierde la hora.
- **Chip que perdió la alimentación:** se reinicia y se abre «poner en hora».
- **Poner en hora:** START desde la tarjeta del reloj.

  | Botón | Hace |
  |---|---|
  | ↑ ↓ | Minutero (arrastra la horaria, y la fecha al pasar la medianoche) |
  | A + ↑ ↓ | Horaria |
  | ← → | Un día |
  | A + ← → | Un mes |
  | L R | Un año |
  | START | Guarda (segundos a cero) |
  | B | Sale sin guardar |

  Mantener una dirección la repite, cada vez más rápido.
- **SELECT** enseña las medidas (de desarrollo):
  - `DIB`: lo que cuesta dibujar;
  - `COP`: lo que cuesta copiar a pantalla;
  - `RTC`: los ciclos de una lectura del chip;
  - `DESF`: el desfase, si escribir el chip no funcionó.

**Fase 2 hecha: dar cuerda y el muelle.**

- En la tarjeta del reloj:

  | Botón | Hace |
  |---|---|
  | ↑ ↓ | Da cuerda al segundero (↑ horario) |
  | A + ↑ ↓ | Al minutero |
  | B + ↑ ↓ | A la horaria |

  Mientras se da cuerda, la hora mostrada se queda quieta. Al soltar, un
  muelle la devuelve a la hora real, como en el móvil: rigidez 38 y
  amortiguamiento 0,30, el mismo `SpringForce` de la 40.40, con su rebote.
  Volver a pulsar a medio camino atrapa las manecillas donde están.
- Al mantener, la cuerda empieza despacio (⅛ de vuelta por segundo) y a los
  3 s llega a dos vueltas por segundo. Como mucho se aleja tres días.
- El panel, la fecha y la ventana de la esfera siguen a las manecillas.

Siguiente: la fase 3 (cronómetro, cuenta atrás y reloj de arena).

## Compilar

```bash
make
```

Pasa las pruebas del núcleo (con AddressSanitizer y UBSan) y deja las
pantallas en `build/png/`.

```bash
make gba
```

Deja `build/weirdclock.gba`, que arranca en hardware.

```bash
make shots
```

La ROM en mGBA, con el RTC activado, pulsando botones y sacando fotos a
`build/shots/`. Con `NORTC=1 ./tools/shots.sh build/weirdclock.gba
build/shots_nortc` se ve sin RTC.

Herramientas: `gcc`, ImageMagick, `arm-none-eabi-gcc` (en Ubuntu,
`gcc-arm-none-eabi` y `libnewlib-arm-none-eabi`), y para las fotos
`mgba-sdl`, `xvfb` y `xdotool`.

## El RTC en mGBA

mGBA solo activa el reloj del cartucho en los juegos que conoce (Pokémon,
Boktai) o en los que su `config.ini` nombra por código de juego. El de esta
ROM es `CWCE`:

```ini
[override.CWCE]
hardware=1
```

`tools/shots.sh` lo hace en una configuración temporal. mGBA no deja
escribir el chip: la ROM lo comprueba leyendo después de escribir, y si no
cambió se guarda la diferencia (como hacen los Pokémon, que nunca escriben
el chip). Por ahora esa diferencia vive en la RAM; con el guardado (fase 4)
irá al cartucho.

## Estructura

- `src/`: el núcleo, C99 sin nada de GBA.
  - `render.c`, `font.c`, `sintab.h`: el dibujo de la maqueta.
  - `civil.c`: fechas.
  - `setclock.c`: la lógica de poner en hora.
  - `wind.c`, `spring.h`: la cuerda y el muelle.
  - `screens.c`: lo que hay en cada pantalla.
- `gba/`: la consola.
  - `main.c`: el bucle, la hora y el dibujo por rectángulos.
  - `rtc.c`: el chip S-3511.
  - `crt0.s`, `gba.ld`: del Tetris, con un hueco en 0x0C0–0x0CF para el
    puerto del RTC.
- `host/`: las pantallas a PNG en el PC.
- `tests/`: las pruebas del núcleo.
- `tools/`: `gbafix` (devkitPro, LGPL), la tabla de senos, la matriz del
  muelle (`gen_spring.py`) y las fotos en mGBA.

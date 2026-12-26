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
- **START + SELECT** enseña las medidas (de desarrollo; en la fase 1 era
  SELECT sola, que ahora lleva a los cronómetros):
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

**Fase 3 hecha: cronómetro, cuenta atrás y reloj de arena.**

SELECT pasa de la tarjeta del reloj a la fila de los cronómetros y vuelve;
dentro de la fila, ← → pasan de una tarjeta a otra, y SELECT recuerda la
última (la fase 7 lo cambia: ver la rejilla más abajo). Los pulsadores son los hombros, como los del reloj de pulsera:

| Botón | Cronómetro | Cuenta atrás | Reloj de arena |
|---|---|---|---|
| R | Marcha / para | Marcha / para | Marcha / para |
| L | Vuelta en marcha; a cero parado | A cero | A cero |
| B (pulsar y soltar) | Corona | Corona | Corona |
| ↑ ↓ | Cuerda (A minutero, B horaria) | Parada: la pone | En marcha: le da la vuelta |

- **Cronómetro:** segundero que se desliza, aguja de décimas (una vuelta por
  segundo) con su escala, y los fantasmas de las últimas 7 vueltas en la
  esfera. En el panel, la lectura y la escalera de vueltas.
- **Hacer trampa:** dar más de una vuelta de cuerda hacia delante con el
  cronómetro en marcha, o marcar una vuelta que se aleje más de 0,4 s de la
  real, estampa CHEATER (girado, en rojo) durante 10 minutos; cada vuelta lo
  desvanece un 10 %, y las vueltas falsas salen en rojo. La corona quita las
  falsas y el sello. Con el cronómetro a cero, devuelve la última carrera.
- **Cuenta atrás:** empieza en 5 minutos. Parada, ↑↓ la pone con los imanes
  del segundero (0, 5, 10, 15, 20, 25, 30 y 45 s), A + ↑↓ con los del minutero
  (de 1 en 1 hasta 5 min, de 5 hasta 30, de 15 hasta 2 h, luego horas) y
  B + ↑↓ por horas; mantener repite. Como mucho, un día. A cero, la corona
  devuelve la última duración puesta.
- **Reloj de arena:** la misma cuenta atrás, en un reloj de arena. La arena
  de arriba es la raíz de la fracción que queda (dos conos). En marcha, ↑↓
  le dan la vuelta: lo que había caído pasa a ser lo que queda.
- **Al acabar** pita (canal cuadrado, cuatro pitidos por segundo durante un
  minuto) y la pantalla destella; desde otra tarjeta se salta a la cuenta
  atrás. Cualquier botón lo calla.

**Fase 4, primera parte: alarmas y guardado.**

Las tarjetas principales son ahora dos, el reloj y las alarmas: ← → pasan de
una a otra, y SELECT va a los cronómetros y vuelve a la última de ellas
(hasta la fase 7).

- **La tarjeta de alarmas:** la lista, por hora. A la derecha, la esfera con
  la hora de la seleccionada y, en la ventana, cuánto falta («EN 7H12»).

  | Botón | Hace |
  |---|---|
  | ↑ ↓ | Elige la alarma |
  | A | La edita |
  | R | Una nueva, a la próxima hora en punto |
  | L | La enciende o la apaga |

  Al apagar una que se repite, durante 4 s se ofrece «L SOLO PRÓXIMA»: otra
  L la deja encendida y se salta solo la siguiente vez (la burbuja de
  Android). Una alarma de una vez se apaga sin más.
- **El editor**, campo a campo como al poner en hora:

  | Botón | Hace |
  |---|---|
  | L R | Campo anterior / siguiente |
  | Hora: ↑↓, A+↑↓ | Minuto, hora |
  | Hora: ← →, A | Cuál de sus horas (hasta 4); A añade una o quita la que se ve |
  | Días: ← →, A, ↑↓ | El día, ponerlo o quitarlo; cada día, laborables, fin de semana, una vez |
  | Posponer | Nada, 5 o 10 minutos |
  | Límite | Sin límite, o 1, 2, 3, 5 o 10 veces |
  | Borrar | A |
  | START / B | Guarda (y la enciende) / sale sin guardar |
- **Cuando suena:** pita y destella, desde cualquier tarjeta, hasta 3 minutos.
  **L o R** la pospone; **L+R** la apaga (con la tapa de la SP cerrada son los
  únicos botones a mano). Una sola tecla espera 150 ms por si llega la otra; si ya no se puede
  posponer (sin posponer, o en su límite), L o R la apaga sin más.
  Una alarma de una vez se apaga sola cuando han sonado todas sus horas.
- **En la tarjeta del reloj:** la siguiente alarma (o la pospuesta) en el
  panel, y un punto en el borde de la esfera por cada una que suena en las
  próximas 12 horas, donde estará la horaria.
- **Guardado en la SRAM del cartucho:** las alarmas, la última duración de la
  cuenta atrás y el desfase del RTC cuando no se deja escribir (mGBA).
  Se escribe al cambiar algo.

**Fase 4, segunda parte: calendario y recordatorios.**

Las tarjetas principales son tres: ← desde el reloj abre el calendario, →
las alarmas.

- **El calendario** ocupa toda la pantalla: el mes, semanas de lunes a
  domingo, y en cada día su número, su luna (a mediodía) y un punto por los
  recordatorios, amarillo antes de mediodía y azul después. Hoy va resaltado.

  | Botón | Hace |
  |---|---|
  Se abre hojeando los meses; A baja el cursor a los días (fase 7).

  | Botón | Hojeando | En los días |
  |---|---|---|
  | ↑↓ | Mes anterior / siguiente | Una semana |
  | ← → | → vuelve al reloj | Un día |
  | L R | Mes anterior / siguiente | Mes anterior / siguiente |
  | START | Hoy | Hoy |
  | A | Baja a los días | Abre el día |
  | B | Vuelve al reloj | Sube a los meses |
- **El día:** sus recordatorios por hora, a la izquierda; en la esfera, un
  punto por cada uno y las agujas en el elegido. ↑↓ elige, A edita, R crea
  uno (a la próxima hora en punto) y B vuelve al mes.
- **El editor de recordatorios**, campo a campo como el de alarmas:

  | Campo | Botones |
  |---|---|
  | Hora | ↑↓ el minuto, A+↑↓ la hora |
  | Fecha | ↑↓ el día, A+↑↓ el mes |
  | Nombre | A abre el teclado |
  | Suena | A: suena, o solo marca el calendario y el día |
  | Aviso | A la hora, 5', 10', 15', 30', 1 h, 2 h, un día o una semana antes |
  | Repetir | Una vez, cada semana, cada mes, cada año |
  | Borrar | A |
- **El teclado** (también para el nombre de las alarmas, que ahora lo
  tienen): 7×6 teclas con la Ñ, dígitos, punto, guion, espacio, borrar y OK.
  La cruceta mueve, A escribe, B borra, START (u OK) vale. Hasta 12 letras.
- **Cuando suena un recordatorio** pita y destella como una alarma, con su
  hora y su nombre; no se pospone: L o R lo apaga. Uno que suena a la misma
  hora que una alarma suena después de ella.
- **En la tarjeta del reloj,** los recordatorios que suenan en las próximas
  12 horas son puntos amarillos en el borde, junto a los de las alarmas.
- **Guardado, versión 2:** se añaden los recordatorios (hasta 40) y los
  nombres. Una partida de la versión 1 se lee y se reescribe en la nueva sin
  perder las alarmas. Los de una vez se borran solos a los 366 días.

**Fase 5, primera parte: la esfera digital.**

La tarjeta del reloj tiene ahora dos esferas, las agujas y la digital:
**L o R** pasa de una a otra. Las dos se guardan, con el mecanismo elegido.

- **La esfera digital:** la hora grande, los segundos pequeños, la fecha y
  la siguiente alarma. **↑ ↓** cambia el mecanismo:

  | Mecanismo | Cómo cambia un número |
  |---|---|
  | Segmentos | Barras encendidas, con las apagadas tenues detrás |
  | Imprenta | Cifras de trazo, sin mecanismo |
  | Paletas | La hoja de arriba cae sobre su bisagra y rebota (640 ms) |
  | Rodillos | El tambor gira con un muelle que se pasa un poco (520 ms) |
  | Lumitime | Neón tras un obturador que barre la cifra (540 ms); los segundos son la estrella de los dos discos |

  ← → siguen llevando al calendario y a las alarmas, y START a poner en
  hora.
- **Guardado, versión 3:** la esfera y el mecanismo.

**Fase 5, segunda parte: el reloj de sol.**

La tercera esfera (**L o R** hasta llegar a ella). Un reloj horizontal,
redondo, puesto como debe, con el mediodía hacia el polo:

- **Las líneas horarias son las de la latitud** (tan θ = sen φ · tan H),
  con sus números romanos y las medias horas en el borde.
- **La sombra cae donde la pone el sol**, tan larga como la hace, y de
  noche no hay. En el ecuador el reloj no sirve, y lo dice.
- **Sin lema:** el del día, en latín, ocupaba el borde; quitado para que
  la placa sea más grande (radio 76, probado en la SP).
- **A** enciende la sombra azul de la hora oficial: donde caería la
  sombra si el sol llevara la hora del reloj. La distancia entre las dos
  es la ecuación del tiempo, el sitio dentro del huso y el horario de
  verano.
- **A la izquierda, la hora solar**, el lugar y la salida y puesta del sol
  (o el sol de medianoche, o la noche polar).
- **↑ ↓ cambian el lugar**, entre 58 ciudades: las españolas primero, y el
  resto del mundo de oeste a este. Cada una lleva su huso y su horario de
  verano, que hacen falta porque el RTC guarda la hora local y el cielo va
  en hora universal.
- **El sol** es el `Ephemeris` de Android: la órbita de la Tierra por
  Kepler, precesión, oblicuidad y ΔT. En doubles, que la consola hace por
  software, así que se calcula una vez por minuto.
- **Guardado, versión 4:** el lugar y la sombra azul.

**Fase 5, tercera parte: el nocturnal.**

Cuando se pone el sol, el reloj de sol no tiene sombra. Con el crepúsculo
aparece encima un nocturnal, que da la hora por las estrellas. Empieza a
verse con el sol 2° bajo el horizonte y lo cubre todo a los 10°:

- **El cielo de verdad alrededor del polo que se ve desde el lugar.** Son
  426 estrellas del Bright Star Catalogue, llevadas a la fecha por la
  precesión y giradas por la hora sidérea. Cada una tiene el color de su
  temperatura, y el suelo tapa lo que está bajo el horizonte.
- **Las figuras**, tenues, debajo de las estrellas.
- **El brazo** pasa por las Guardas de la Osa Mayor (en el sur, por Acrux).
  Donde corta el anillo de horas, girado para la fecha, se lee la hora del
  sol. Las horas de noche del anillo se encienden.
- **SEPTENTRIO o MERIDIES** al pie, según el hemisferio.
- **El panel** sigue dando la hora solar de noche.

El minuto se redibuja en poco más de un fotograma. La placa, el cielo y el
anillo se dibujan una vez por lugar y día, y luego cada minuto solo lo que
se mueve. Los bucles por píxel van en IWRAM, en ARM y con enteros.

Fuera de la fase 5 quedan el reloj de un electrón y, de momento, las
burbujas del reloj mundial.

**Fase 6, primera parte: el hemisferio.**

La cuarta esfera: la Tierra como reloj. No hay manecillas. El sol está
clavado a la derecha y el mundo gira debajo; el punto rojo, donde estás,
da una vuelta al día. Visto desde el polo norte gira al revés que un
reloj, y desde el sur, como uno.

- **Tres vistas, con A:** sobre el polo norte, bajo el polo sur (cada una
  un hemisferio, con el anillo de las 24 horas del sol alrededor) y el
  globo, inclinado 24°.
- **Los mapas de la NASA:** el Blue Marble del mes, con su nieve, y la
  Tierra de noche con sus luces. Se iluminan por donde está el sol en lo
  alto, con el crepúsculo de Android.
- **La luna** en el anillo, a la hora de su meridiano y con su fase.
- **Tú**, con cuentas rojas hasta tu hora de sol y azules hasta la hora
  de tu reloj. La distancia entre las dos es tu huso.
- **↑ ↓ el lugar**, el mismo que el del reloj de sol.
- **El panel:** la hora del reloj, el lugar, la hora del sol allí y la
  vista.
- **Guardado, versión 5:** la vista.

El mundo se redibuja cada minuto (gira un cuarto de grado) en unos 9
fotogramas. El anillo y el sol se dibujan una vez por vista. Los mapas,
512×256 a 256 colores, ocupan 1,7 MB de la ROM, que pasa a pesar 1,9 MB.

La ROM pone ahora los estados de espera del cartucho que usan los juegos
comerciales (WAITCNT 0x4317: ROM 3/1 con prefetch). Antes se quedaban en
los del arranque, más lentos.

Tras probarlas en la SP, las esferas redondas crecen: el reloj de sol y
el nocturnal pasan de radio 68 a 76 (sin el lema del borde), y el
hemisferio, de 56 a 62 en los polos y de 67 a 76 en el globo.

**Fase 6, segunda parte: el orrery.**

La quinta esfera, a la izquierda de las manecillas con L: el sistema
solar como un mecanismo, con un solo eje para todo.

- **Ocho planetas y la Luna**, en anillos equidistantes alrededor del
  sol, desde el equinoccio de 2000 a la derecha, girando al revés que un
  reloj. Las órbitas son elipses de verdad: la ecuación de Kepler con los
  elementos de Standish (de 3000 a. C. a 3000 d. C.), los términos de
  Júpiter y Saturno entre sí y cada órbita tumbada sobre la eclíptica. La
  Luna, con sus trece desigualdades mayores.
- **↑ ↓ dan cuerda al tiempo:** un día por pulsación; mantenidos, cada vez
  más rápido, hasta veinte años por paso. Todos los planetas a la vez, cada
  uno a la velocidad de su año: Mercurio da vueltas mientras Neptuno
  apenas se mueve. **A vuelve a hoy**, acelerando y frenando como la cuerda. Del año 1 al 2999.
- **Tres planetas o más en 12°** se marcan con una línea desde el sol y
  «3 EN LÍNEA» en el panel.
- **El panel:** el año, la fecha (con su día de la semana) y cuántos días
  de hoy.
- **Recortes:** el zoom y el año de días alrededor, arrastrar un planeta,
  los cometas, el futuro lejano (el sol rojo y Mercurio tragado), las
  voces del cielo, el zodiaco y el año escrito en la escritura de su
  época.
- La cuerda no se guarda en el cartucho: al encender, hoy.

**Fase 7: la navegación.**

Las seis tarjetas son una rejilla, como en Android:

```
CALENDARIO      ESFERA        ALARMAS
RELOJ DE ARENA  CRONÓMETRO    CUENTA ATRÁS
```

- **← →** van por la fila, donde la tarjeta no usa la cruceta para otra
  cosa (en el calendario, mientras se hojean los meses). Sin dar la vuelta:
  en los bordes no hacen nada.
- **SELECT** pasa a la otra fila, en la misma columna: de la esfera al
  cronómetro, de las alarmas a la cuenta atrás, del calendario al reloj de
  arena.
- **La tarjeta nueva entra deslizándose** desde donde está, frenando, en
  una sexta de segundo; la vieja se queda debajo.
- **Un mapa** de 3×2 cuadritos en la esquina de abajo a la derecha dice en
  qué tarjeta estás.
- **L R** siguen cambiando de esfera en la tarjeta del medio, y los
  editores no cambian: B sale, START guarda.

**El horario de verano**, por fin: el RTC guarda la hora local y no sabe
de veranos, así que el reloj recuerda en qué desfase está esa hora
(guardado, versión 6) y, el minuto en que su lugar cambia de hora, se
adelanta o se atrasa una hora él solo, con las reglas de `place.c` (UE,
EE. UU., Australia, Nueva Zelanda, Chile, Egipto). Al poner en hora, o al
cambiar de lugar en el reloj de sol o el hemisferio, toma el desfase de
ese lugar en ese momento. El orrery usa ya tu lugar, no Madrid.

**Fase 8: los ajustes.**

START, en la tarjeta de la esfera, abre los ajustes (suben desde abajo).
A la izquierda, la lista; a la derecha, el reloj en marcha con lo elegido
puesto, así que cada cambio se ve en el acto.

| Fila | ← → |
|---|---|
| Hora | A: poner en hora, y de vuelta a los ajustes |
| Lugar | Las 59 ciudades (el mismo del reloj de sol y el hemisferio) |
| Tema | Medianoche, marfil, neón, terminal, atardecer, día |
| Forma | Redonda, cuadrada, hexágono, octógono, dodecágono |
| Horas | 12 o 24 |
| Números | Arábigos (en 24 horas, en letra pequeña), romanos (en 24 horas, cada tres), ninguno |

↑↓ eligen fila; B o START vuelven a la esfera. Todo se guarda al cambiar
(versión 7). El tema y la forma los llevan todas las esferas de agujas;
las horas y los números, las que dan la hora (no los cronómetros, que
cuentan minutos). Las marcas de alarmas y recordatorios siguen a las 24
horas.

Cada paso de la cuerda se dibuja en unos 2 fotogramas. Las efemérides
van en enteros: ángulos en vueltas de 32 bits, senos de tabla
interpolados, arcotangentes por CORDIC y las longitudes medias en 64
bits. En dobles por software tardaban 9 fotogramas.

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

```bash
SCENE=alarmas ./tools/shots.sh build/weirdclock.gba build/shots_a
```

El escenario de las alarmas: crea dos para dentro de tres y cuatro minutos,
reinicia el emulador para comprobar el guardado, y espera a que suenen
(unos cinco minutos). Cada pasada empieza con la partida en blanco.

```bash
SCENE=calendario ./tools/shots.sh build/weirdclock.gba build/shots_c
```

```bash
SCENE=digital ./tools/shots.sh build/weirdclock.gba build/shots_d
```

El de la esfera digital: los cinco mecanismos con las medidas en pantalla,
el cambio de minuto en las paletas, y el emulador reiniciado (se guarda).

```bash
SCENE=sol ./tools/shots.sh build/weirdclock.gba build/shots_s
```

El del reloj de sol: Madrid, el cambio de minuto (de noche, con el
nocturnal), McMurdo con su sol de medianoche, la sombra azul, el
redibujado del minuto y el emulador reiniciado.

```bash
SCENE=hemi ./tools/shots.sh build/weirdclock.gba build/shots_h
```

El del hemisferio: las tres vistas, el cambio de minuto, McMurdo y el
emulador reiniciado.

```bash
SCENE=orrery ./tools/shots.sh build/weirdclock.gba build/shots_o
```

El del orrery: tres días adelante, la cuerda mantenida, hacia atrás, A a
hoy y R de vuelta a las manecillas.

El del calendario: cambia de mes, crea un recordatorio con nombre para
dentro de dos o tres minutos y otro que solo marca, reinicia el emulador,
espera a que suene, lo apaga y lo borra (unos tres minutos).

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
  - `chrono.c`: cronómetro, vueltas y trampas, cuenta atrás, imanes y reloj
    de arena, en milisegundos y sin dibujo.
  - `alarm.c`: las alarmas y cuándo suenan; `alarmui.c`, su tarjeta, su
    editor y la pantalla de sonar.
  - `reminder.c`: los recordatorios y cuándo caen; `remindui.c`, el día y
    su editor; `calendar.c`, el mes con sus lunas; `keyboard.c`, el
    teclado.
  - `digital.c`: la esfera digital y sus mecanismos; `mechtab.h`, cómo se
    mueven (`tools/gen_mech.py`).
  - `place.c`: las ciudades, sus husos y sus horarios de verano.
  - `sun.c`: dónde está el sol; `sundial.c`, el reloj de sol;
    `nocturnal.c`, el nocturnal (estrellas en `startab.h`, de
    `tools/gen_stars.py`).
  - `hemisphere.c`: la Tierra como reloj; sus mapas y proyecciones salen
    de `assets/earth/` con `tools/gen_earth.py` (la cabecera
    `earthtab.h` va en git; el binario se genera al compilar).
  - `save.c`: lo guardado, empaquetado con suma de control.
  - `screens.c`: lo que hay en cada pantalla.
- `gba/`: la consola.
  - `main.c`: el bucle, la hora y el dibujo por rectángulos.
  - `rtc.c`: el chip S-3511.
  - `sound.c`: el pitido de la alarma.
  - `sram.c`: la SRAM del cartucho.
  - `crt0.s`, `gba.ld`: del Tetris, con un hueco en 0x0C0–0x0CF para el
    puerto del RTC.
- `host/`: las pantallas a PNG en el PC.
- `tests/`: las pruebas del núcleo.
- `tools/`: `gbafix` (devkitPro, LGPL), la tabla de senos, la matriz del
  muelle (`gen_spring.py`) y las fotos en mGBA.

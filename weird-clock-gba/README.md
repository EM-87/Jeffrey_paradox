# Weird Clock para Game Boy Advance

[English](README.en.md)

<img src="capturas/caras.png" alt="Las seis esferas: agujas con cuatro ciudades, dígitos, nocturlabio, la Tierra, la Luna y los planetas">

Un reloj para la mesilla, en una Game Boy Advance: seis esferas, doce alarmas,
un calendario con recordatorios, cronómetro, cuenta atrás y reloj de arena. Habla
español e inglés. Es el port de Weird Clock, la app de Android de
[`weird-clock/`](../weird-clock/), hecho a partir de su versión 40.40.

Las capturas son de la ROM, al doble de su tamaño.

- **Usarlo:** [qué hace falta](#qué-hace-falta) ·
  [la primera vez](#la-primera-vez) ·
  [tarjetas y botones](#tarjetas-y-botones) ·
  [las seis esferas](#las-seis-esferas) · [alarmas](#alarmas) ·
  [calendario y recordatorios](#calendario-y-recordatorios) ·
  [cronómetro, cuenta atrás y reloj de arena](#cronómetro-cuenta-atrás-y-reloj-de-arena) ·
  [ajustes](#ajustes) · [dormir](#dormir) · [Nochevieja](#nochevieja) ·
  [la hora](#la-hora)
- **Por dentro:** [estado](#estado) · [compilar](#compilar) ·
  [el banco de pruebas](#el-banco-de-pruebas) ·
  [mGBA](#el-reloj-del-cartucho-en-mgba) · [estructura](#estructura) ·
  [créditos y licencias](#créditos-y-licencias)

## Qué hace falta

- **Una consola:** Game Boy Advance o GBA SP, y un cartucho con reloj (RTC) y
  32 KB de SRAM. La ROM ocupa 4 MB.
- **O un emulador.** En mGBA hay que
  [activar antes el reloj del cartucho](#el-reloj-del-cartucho-en-mgba).

Con un cartucho sin reloj también funciona, pero pide la hora cada vez que se
enciende.

## La primera vez

<img src="capturas/bienvenida.png" width="400" alt="El nombre, el reloj y los dos idiomas a los lados"> <img src="capturas/donde_estas.png" width="400" alt="¿Dónde estás?: el mapa y la lista de lugares">

El reloj pregunta dos cosas: el idioma y dónde estás. Del lugar salen el horario de
verano, el sol, las estrellas, la Luna y si las horas van en 12 o en 24. La hora solo
la pide si el cartucho no la sabe.

Todo se puede cambiar después, en los [ajustes](#ajustes).

## Tarjetas y botones

Son seis tarjetas, en dos filas:

| | | |
|:-:|:-:|:-:|
| Calendario | **Reloj** | Alarmas |
| Reloj de arena | Cronómetro | Cuenta atrás |

| Botón | Hace |
|---|---|
| ← → | La tarjeta de al lado |
| SELECT | La otra fila |
| L R | En el reloj, la esfera anterior o la siguiente |
| START | En el reloj, los ajustes |

Lo que hace cada botón aparece escrito junto al reloj las tres primeras veces
que se abre una tarjeta, y siempre que se pulsa uno que allí no hace nada. Las
listas y los editores lo llevan escrito debajo. En los editores, START guarda y B
sale sin guardar.

## Las seis esferas

### Agujas

<img src="capturas/agujas.png" width="480" alt="La esfera de agujas, con Nueva York, Tokio, Londres y Sídney en las esquinas">

| Botón | Hace |
|---|---|
| ↑ ↓ | Da cuerda al segundero |
| A + ↑ ↓ | Al minutero |
| B + ↑ ↓ | A la aguja de las horas |

Al soltar, un muelle devuelve las agujas a su hora, con su rebote. Si se vuelve a
pulsar a medio camino, se quedan donde se cogen.

- **Los puntos del borde** son lo que suena en las próximas doce horas: llenos,
  las alarmas; huecos, los recordatorios. Verdes por la mañana, azules por la
  tarde.
- **Dentro de la esfera,** la fecha y, según la hora, el sol o la luna con su
  fase.
- **En las esquinas,** hasta cuatro ciudades. Su esfera es más clara donde es de
  día.

Hay seis temas y cinco formas, con doce o veinticuatro horas y tres clases de
números:

<img src="capturas/temas.png" alt="Los seis temas: medianoche, marfil, neón, terminal, atardecer y día">

### Dígitos

<img src="capturas/digital_segmentos.png" width="270" alt="Segmentos"> <img src="capturas/digital_imprenta.png" width="270" alt="Imprenta"> <img src="capturas/digital_paletas.png" width="270" alt="Paletas"> <img src="capturas/digital_rodillos.png" width="270" alt="Rodillos"> <img src="capturas/digital_lumitime.png" width="270" alt="Lumitime">

**↑ ↓** cambian el mecanismo:

| Mecanismo | Cómo cambia un número |
|---|---|
| Segmentos | Barras que se encienden, con las apagadas detrás |
| Imprenta | Cifras impresas: cambian y ya está |
| Paletas | La hoja de arriba cae sobre su bisagra y rebota |
| Rodillos | El tambor gira y se pasa un poco |
| Lumitime | Neón tras un obturador; los segundos son una estrella |

Debajo van la fecha, la siguiente alarma si es en las próximas veinticuatro horas
y, al pie, las otras ciudades. A doce horas, una luna acompaña a las de la mañana y un
sol a las de la tarde, como en la app.

### Reloj de sol y nocturlabio

<img src="capturas/sol.png" width="400" alt="El reloj de sol de Madrid en junio, con la sombra azul de la hora oficial"> <img src="capturas/nocturnal.png" width="400" alt="El nocturlabio, con las estrellas alrededor del polo norte">

| Botón | Hace |
|---|---|
| ↑ ↓ | El reloj de otra ciudad; B vuelve a la tuya |
| A | La sombra azul de la hora oficial |

Las líneas son las de la latitud y la sombra cae donde la pone el sol. La
distancia hasta la sombra azul es lo que separa la hora del sol de la del reloj.
Alrededor, el lema del día.

Cuando se pone el sol aparece encima un nocturlabio, que da la hora por las
estrellas. Es el cielo de verdad alrededor del polo, con 426 estrellas. El brazo
pasa por las dos de la Osa Mayor que apuntan a la Polar (en el sur, por Acrux) y
señala la hora en el anillo.

### La Tierra

<img src="capturas/tierra.png" width="400" alt="El hemisferio norte de noche, con cinco ciudades"> <img src="capturas/globo.png" width="400" alt="El globo, a mediodía en Madrid">

| Botón | Hace |
|---|---|
| ↑ ↓ | Otra ciudad; B vuelve a la tuya |
| A | La vista: desde el polo norte, desde el polo sur o el globo |

El sol está quieto a la derecha y el mundo gira debajo: el punto rojo, donde
estás, da una vuelta al día. Las cuentas rojas van hasta tu hora solar y las
azules hasta la oficial. El mapa es el del mes, con su nieve, y en la mitad de
noche se encienden las luces de las ciudades.

### La Luna

<img src="capturas/luna.png" width="480" alt="La Luna, gibosa creciente, sobre Madrid">

| Botón | Hace |
|---|---|
| ↑ ↓ | Viaja por los días |
| B | Viaja al próximo eclipse |
| A | Vuelve a hoy |

La Luna de esta noche, inclinada como se ve en el cielo desde tu ciudad, con la
luz cayendo sobre su relieve. En las esquinas, la fase, cuánto está iluminado, a
qué altura y en qué dirección buscarla, y a qué hora sale y se pone.

<img src="capturas/eclipse.png" width="400" alt="La sombra de la Tierra, entrando en la Luna el 20 de diciembre de 2029"> <img src="capturas/eclipse_total.png" width="400" alt="El eclipse total del 31 de diciembre de 2028, rojo">

En un eclipse, la sombra de la Tierra le pasa por encima a su hora, minuto a minuto. Lo
anuncia desde un día antes.

### Los planetas

<img src="capturas/planetas.png" width="480" alt="El sistema solar, con Venus, Marte y Júpiter alineados">

| Botón | Hace |
|---|---|
| ↑ ↓ | Viaja por los días, cada vez más deprisa |
| A | Vuelve a hoy |

Los ocho planetas y la Luna donde están, vistos desde el norte, entre los años 1
y 2999. Cuando tres o más quedan en línea con el sol, lo dice.

## Alarmas

<img src="capturas/alarmas.png" width="400" alt="La lista de alarmas"> <img src="capturas/alarma.png" width="400" alt="El editor de una alarma">

Hasta doce, con hasta cuatro horas cada una.

| Botón | En la lista |
|---|---|
| ↑ ↓ | Elige |
| A | La edita |
| R | Una nueva |
| L | La enciende o la apaga |

Al apagar una que se repite, durante cuatro segundos se ofrece saltar solo la
próxima vez: otra L, y las demás siguen en pie.

| Campo | Qué se puede poner |
|---|---|
| Hora | ↑ ↓ el minuto, A + ↑ ↓ la hora; ← → sus otras horas, que A añade o quita |
| Días | ← → y A, día a día; ↑ ↓ cada día, laborables, fin de semana o una vez |
| Nombre | Hasta doce letras |
| Sonido | Campanas, pitido, ring, gallo, serpiente, lobos, perro o bebé; A lo hace oír |
| Amanecer | No, o de 1 a 10 minutos; A lo enseña |
| Posponer | No, 5 o 10 minutos |
| Como mucho | Cuántas veces se puede posponer |
| Misión | No, o una cuenta de nivel 1 a 5; A la prueba |
| Eliminar | A |

<img src="capturas/amanecer.png" width="270" alt="El amanecer, tres minutos antes de la alarma"> <img src="capturas/suena.png" width="270" alt="La alarma sonando"> <img src="capturas/mision.png" width="270" alt="La cuenta que hay que resolver">

- **Amanecer:** antes de que suene, la pantalla pasa de noche cerrada a pleno
  día.
- **Cuando suena,** L o R la posponen y **L+R** la apagan: son los dos botones
  que quedan a mano con la SP cerrada. El volumen sube durante un minuto, y suena
  hasta tres.
- **Con misión,** no se apaga hasta resolver la cuenta. Si se deja sin resolver,
  vuelve a los cinco minutos.

**Lo que no puede fallar en un despertador:**

- Dos cosas a la vez no se tapan: lo que toca mientras otra suena, espera y suena
  después. Cada alarma guarda su propia cuenta de lo pospuesto.
- La noche de marzo en que las dos pasan a ser las tres, una alarma de las 02:30
  suena a las 03:30. La de octubre, en que las tres vuelven a ser las dos, suena
  una sola vez, la primera.
- Todo se guarda dos veces, por turnos: si la consola se apaga mientras guarda,
  queda la copia anterior.
- Lo único que se pierde al apagar la consola es lo que estuviera pospuesto.

## Calendario y recordatorios

<img src="capturas/calendario.png" width="270" alt="Diciembre de 2026, con la luna de cada día"> <img src="capturas/dia.png" width="270" alt="Los recordatorios de un día"> <img src="capturas/recordatorio.png" width="270" alt="El editor de un recordatorio">

| Botón | Sobre los meses | Sobre los días |
|---|---|---|
| ↑ ↓ | Otro mes | Una semana |
| ← → | → vuelve al reloj | Un día |
| L R | Otro mes | Otro mes |
| A | Baja a los días | Abre el día |
| B | Vuelve al reloj | Sube a los meses |
| START | Hoy | Hoy |

En cada día, su luna; en verde y en azul, si hay recordatorios por la mañana o por
la tarde; y las marcas de los eclipses, las lluvias de estrellas y los planetas
en oposición. Va del año 2000 al 2099.

Dentro de un día, R crea un recordatorio. Caben cuarenta. Cada uno tiene hora,
día, nombre y si suena o solo queda anotado, y puede:

- avisar a la hora, 5, 10, 15 o 30 minutos antes, una o dos horas, el día antes o
  una semana antes;
- repetirse cada semana, cada mes o cada año. Los que no se repiten se borran
  solos al cabo de un año.

## Cronómetro, cuenta atrás y reloj de arena

<img src="capturas/cronometro.png" width="400" alt="El cronómetro, con tres vueltas y sus fantasmas"> <img src="capturas/cuenta_atras.png" width="400" alt="La cuenta atrás">

| Botón | Cronómetro | Cuenta atrás | Reloj de arena |
|---|---|---|---|
| R | Marcha o para | Marcha o para | Marcha o para |
| L | Vuelta; parado, a cero | A cero | A cero |
| ↑ ↓ | Da cuerda | Los segundos | Le da la vuelta |
| A | Con ↑ ↓, el minutero | Con ↑ ↓, los minutos | Parado, cuánto dura |
| B | Con ↑ ↓, las horas; sola, la corona | Con ↑ ↓, las horas; sola, la corona | La corona |

- **Siguen con la consola apagada,** si el cartucho tiene reloj.
- **Cada vuelta deja su fantasma** en la esfera, donde estaban las agujas.
- **La corona,** con el cronómetro a cero, devuelve la última carrera; en la cuenta
  atrás, la última duración.
- **Al acabar la cuenta** suena un minuto, esté la tarjeta que esté. Cualquier
  botón la calla.

<img src="capturas/arena.png" width="270" alt="El reloj de arena"> <img src="capturas/arena_vuelta.png" width="270" alt="El reloj de arena, dándose la vuelta"> <img src="capturas/tramposo.png" width="270" alt="El sello ¡TRAMPOSO!">

El reloj de arena es de 3, 5, 10 o 15 minutos. Dándole la vuelta en marcha, lo que
había caído es lo que queda. Y el cronómetro no se deja engañar: darle una vuelta
de cuerda en marcha, o marcar una vuelta falsa, deja un sello de «¡TRAMPOSO!» durante
diez minutos. La corona lo quita.

## Ajustes

START, desde el reloj. L y R cambian de pestaña, ↑ ↓ eligen y ← → cambian; a la
derecha se ve cómo queda. En los sonidos, A los hace oír.

<img src="capturas/ajustes_reloj.png" width="400" alt="Ajustes: Reloj"> <img src="capturas/ajustes_esfera.png" width="400" alt="Ajustes: Esfera">

| Reloj | |
|---|---|
| Hora | A: poner en hora; ← →: en 12 o en 24 horas |
| Lugar | Tu ciudad, entre 677 |
| Ciudad 1 a 4 | Las que se ven junto al reloj |
| Idioma | Español o inglés |

| Esfera | |
|---|---|
| Tema | Medianoche, marfil, neón, terminal, atardecer o día |
| Forma | Redonda, cuadrada, hexágono, octógono o dodecágono |
| Horas | 12 o 24 por vuelta |
| Números | Arábigos, romanos o ninguno |
| Segundero | De cuarzo (a saltos), mecánico (a pasitos) o continuo |
| Fecha, Sol y luna | Si se ven en la esfera |

<img src="capturas/ajustes_sonido.png" width="400" alt="Ajustes: Sonido"> <img src="capturas/ajustes_noche.png" width="400" alt="Ajustes: Noche">

| Sonido | |
|---|---|
| Campanadas | A la hora, y la media, y los cuartos |
| Campana | De pared, de barco (guardias de cuatro horas), gong, pitidos o cuerno |
| Tictac | Con las agujas |
| Bip | Uno o doble cada segundo, con los dígitos |
| Tarjetas | El golpe de las paletas |
| Alarmas | Crecientes, o fuertes desde el principio |
| Nochevieja | Si se celebra; A la ensaya |

| Noche | |
|---|---|
| Dormir ahora | La tarjeta de [dormir](#dormir) |
| Dormir sola | Al minuto, a los 5, a los 15 o a la hora de no tocarla |
| Atenuar | Un poco o mucho |
| Sonidos | Los del reloj: igual, bajos o ninguno. Las alarmas suenan siempre |
| Desde las, Hasta las | Qué horas son de noche |

**Los lugares** se eligen sobre un mapa con su día y su noche: ↑ ↓ de uno en uno,
← → por páginas, L y R por letras.

<img src="capturas/lugares.png" width="400" alt="La lista de lugares, con su mapa"> <img src="capturas/en_hora.png" width="400" alt="Poner en hora">

## Dormir

<img src="capturas/dormir.png" width="480" alt="La tarjeta de dormir: a oscuras o dormida">

START y luego SELECT, o **Noche → Dormir ahora**. Dormida, la consola apenas gasta,
y se despierta con cualquier botón.

Para que además la despierte una alarma, el cartucho tiene que saber llamarla, y
casi ninguno sabe. El programa lo averigua solo y lo dice. Si no puede, deja elegir:

- **A oscuras:** la pantalla se apaga pero la consola sigue despierta. Gasta más, y
  la alarma suena.
- **Dormida:** gasta lo mínimo, y la alarma no suena.

## Nochevieja

<img src="capturas/campanadas.png" width="400" alt="Las campanadas: quedan once uvas"> <img src="capturas/feliz.png" width="400" alt="Feliz 2027, con confeti">

El 31 de diciembre nieva todo el día sobre el reloj. En los últimos doce minutos
las horas se convierten en uvas, y a medianoche suenan la bola, los cuartos y las
doce campanadas de la Puerta del Sol.

Se puede ver cualquier día: **START → Sonido → Nochevieja → A**. B lo termina.

## La hora

- **Quién la lleva:** el reloj del cartucho, también con la consola apagada. Si el
  cartucho no deja que se le escriba la hora, el programa guarda la diferencia.
- **Ponerla:** START → Reloj → Hora. L y R eligen el campo, ↑ ↓ mueven el minutero
  y A + ↑ ↓ la aguja de las horas. Al guardar, los segundos empiezan en cero.
- **El horario de verano** se cambia solo, con las reglas de tu ciudad.
- **Al cambiar de lugar** a uno con otra hora, pregunta si el reloj cambia con él o
  ya estaba en la de allí.

## Estado

Todo lo que cuenta este manual está hecho.

- **En una GBA SP** (AGS-101) con un EZ-Flash IV se han probado las tarjetas, las
  esferas menos la Luna, las alarmas, el calendario y los primeros ajustes, tal
  como estaban antes del aspecto actual.
- **Solo en el emulador** se han probado el aspecto actual, los sonidos, dormir y
  despertar, las otras ciudades, los ajustes de Sonido y Noche, el amanecer, la
  misión, Nochevieja, la Luna, el inglés y el primer arranque.

En reposo, cada tarjeta usa entre el 1 y el 4 % del procesador (el reloj de arena,
un 14 %); el resto del tiempo está parado.

## Compilar

```bash
make gba
```

Deja la ROM en `build/weirdclock.gba`.

```bash
make test
```

Las pruebas del núcleo, en el ordenador, con AddressSanitizer y UBSan.

Hacen falta `gcc`, ImageMagick, Python 3 con Pillow y numpy, y
`arm-none-eabi-gcc`. En Ubuntu:

```bash
sudo apt install gcc make imagemagick python3-pil python3-numpy gcc-arm-none-eabi libnewlib-arm-none-eabi libmgba-dev ffmpeg
```

## El banco de pruebas

[`tools/bench/`](tools/bench/) ejecuta la ROM con `libmgba`, sin pantalla y
fotograma a fotograma: pulsa botones en el fotograma exacto, saca fotos, graba el
sonido y mide el procesador. Un minuto de reloj tarda un segundo.

| Orden | Hace |
|---|---|
| `make shots` | Recorre todas las pantallas y deja las fotos en `build/shots/` |
| `make wakes` | Comprueba que suena todo lo que tiene que sonar: dormida, en los cambios de hora y con varias cosas a la vez |
| `make measure` | Mide cuánto procesador usa cada tarjeta y cuánta pila |
| `make pictures` | Vuelve a hacer las capturas del manual, en los dos idiomas |
| `make film` | Hace un vídeo de la ROM, con su sonido, en cada idioma |

Lo que se le puede pedir está al principio de
[`tools/bench/bench.c`](tools/bench/bench.c).

## El reloj del cartucho en mGBA

mGBA solo activa el reloj en los juegos que conoce, o en los que nombra su
`config.ini`. El código de esta ROM es `CWCE`:

```ini
[override.CWCE]
hardware=1
```

## Estructura

| Carpeta | Qué hay |
|---|---|
| `src/` | El núcleo, en C99 y sin nada de la consola: dibujo, texto, fechas, alarmas, efemérides, formularios |
| `gba/` | La consola: el bucle, las tarjetas, el reloj del cartucho, el sonido, el guardado, dormir |
| `tests/` | Las pruebas del núcleo |
| `tools/` | Lo que genera las tablas, los tipos, los mapas y los sonidos; y el banco |
| `assets/` | Los mapas, la Luna, los iconos, las grabaciones y lo generado que va en la ROM |
| `host/` | Las pantallas a PNG, sin consola |
| `mockup/` | La maqueta con la que se decidió cómo dibujar, tal como quedó |

Cada `.h` empieza explicando qué hace su módulo. Las decisiones y sus porqués
están en [`PLAN.md`](PLAN.md).

## Créditos y licencias

- **Mapas de la Tierra:** NASA, Blue Marble y luces nocturnas. Dominio público.
- **La Luna:** NASA's Scientific Visualization Studio,
  [CGI Moon Kit](https://svs.gsfc.nasa.gov/4720). Dominio público.
- **Los eclipses:** calculados con los *Astronomical Algorithms* de Jean Meeus, y
  comprobados uno a uno con los catálogos de la NASA, de Fred Espenak y Jean Meeus.
- **Las estrellas:** Hoffleit y Warren, *The Bright Star Catalogue*.
- **Husos y horarios de verano:** base de datos de zonas horarias de la IANA.
  Dominio público.
- **Los lobos:** National Park Service y MSU Acoustic Atlas / Jennifer Jerrett,
  grabados en Yellowstone. Dominio público.
- **El bebé:** grabación de «the_yura», en Wikimedia Commons. CC0.
- **Tipos de letra:** Roboto (Apache 2.0) y Noto Serif (SIL OFL 1.1), de Google.
- **`gbafix`:** devkitPro. LGPL.

Los demás sonidos están calculados, como en la app.

# Weird Clock para Game Boy Advance

[English](README.en.md)

<img src="capturas/caras.png" alt="Las seis caras: agujas con cuatro ciudades, dígitos, nocturlabio, la Tierra, la Luna y los planetas">

Un reloj para la mesilla, en una Game Boy Advance: seis caras, doce alarmas, un
calendario con notas, cronómetro, cuenta atrás y reloj de arena. Habla español e inglés.
Es el port de Weird Clock, la app de Android de [`weird-clock/`](../weird-clock/), hecho a
partir de su versión 40.40 y con varias cosas de la 40.45.

Las capturas son de la ROM, al doble de su tamaño.

- **Usarlo:** [qué hace falta](#qué-hace-falta) · [la primera vez](#la-primera-vez) ·
  [tarjetas y botones](#tarjetas-y-botones) · [las seis caras](#las-seis-caras) ·
  [alarmas](#alarmas) · [calendario y notas](#calendario-y-notas) ·
  [cronómetros](#cronómetros) · [ajustes](#ajustes) ·
  [dormir y batería](#dormir-y-batería) · [la hora](#la-hora)
- **Por dentro:** [estado](#estado) · [compilar](#compilar) ·
  [el banco de pruebas](#el-banco-de-pruebas) ·
  [mGBA](#el-reloj-del-cartucho-en-mgba) · [estructura](#estructura) ·
  [créditos y licencias](#créditos-y-licencias)

## Qué hace falta

- **Una consola:** Game Boy Advance o GBA SP, y un cartucho con reloj (RTC) y 32 KB de
  SRAM. La ROM ocupa algo más de 4 MB.
- **O un emulador.** En mGBA hay que
  [activar antes el reloj del cartucho](#el-reloj-del-cartucho-en-mgba).

Con un cartucho sin reloj también funciona, pero pide la hora cada vez que se enciende.

## La primera vez

<img src="capturas/bienvenida.png" width="400" alt="El nombre, el reloj y los dos idiomas a los lados"> <img src="capturas/donde_estas.png" width="400" alt="¿Dónde estás?: el mapa y la lista de lugares">

El reloj pregunta dos cosas: el idioma y dónde estás. Del lugar salen el horario de
verano, el sol, las estrellas, la Luna y si las horas van en 12 o en 24. La hora solo la
pide si el cartucho no la sabe.

Todo se puede cambiar después, en los [ajustes](#ajustes).

## Tarjetas y botones

| | | |
|:-:|:-:|:-:|
| Calendario | **La cara del reloj** | Alarmas |
| | Cronómetro | Cuenta atrás |

| Botón | En el reloj |
|---|---|
| L R | La cara anterior o la siguiente |
| ← → | El calendario o las alarmas |
| SELECT | El cronómetro, y de vuelta al reloj |
| START | Los ajustes |
| ↑ ↓ A B | Lo propio de cada cara |

Lo que hace cada botón aparece escrito junto al reloj las tres primeras veces que se abre
una tarjeta, y siempre que se pulsa uno que allí no hace nada. Las listas y los editores
lo llevan escrito.

### La cara se hace a un lado

<img src="capturas/a_un_lado.png" alt="Las agujas y la Luna, apartadas, con los datos del día; el reloj de sol y la Tierra, con la hora, la próxima alarma y otras ciudades">

Con las agujas, el reloj de sol, la Tierra y la Luna, la primera pulsación de ← o → no
cambia de tarjeta: aparta la cara y enseña al lado lo que no cabía.

- **←** El día: la fecha, el sol, la luna y lo próximo que hay que ver en el cielo. Con la
  Luna y con la Tierra, lo de esa Luna y lo de ese lugar.
- **→** La hora en grande, lo próximo que suena y la hora en las otras ciudades.

La segunda pulsación va a la tarjeta, y la contraria devuelve la cara al centro. Si se
deja apartada, así se queda. Los dígitos y los planetas ocupan toda la pantalla: con ellos
basta una pulsación.

### Cada cara tiene su calendario y su cronómetro

| Cara | Calendario | Cronómetro |
|---|---|---|
| Agujas | Con la luna de cada día y lo que hay en el cielo | De agujas |
| Dígitos | Solo los números, lo más grandes que caben | De gráficos |
| Reloj de sol | En latín y con números romanos | Un reloj de arena |
| La Tierra y los planetas | El de las agujas | De gráficos |
| La Luna | De lunas en vez de meses | De gráficos |

## Las seis caras

### Agujas

<img src="capturas/agujas.png" width="480" alt="La esfera de agujas, con Nueva York, Tokio, Londres y Sídney en las esquinas">

| Botón | Hace |
|---|---|
| ↑ ↓ | Da cuerda al segundero |
| A + ↑ ↓ | Al minutero |
| B + ↑ ↓ | A la aguja de las horas |

Al soltar, un muelle devuelve las agujas a su hora, con su rebote. Si se vuelve a pulsar a
medio camino, se quedan donde se cogen.

- **Los puntos del borde** son lo que suena en las próximas doce horas: llenos, las
  alarmas; huecos, las notas. Verdes por la mañana, azules por la tarde.
- **Dentro de la esfera,** la fecha y, según la hora, el sol o la luna con su fase.
- **En las esquinas,** hasta cuatro ciudades. Su esfera es más clara donde es de día.

Hay seis temas y cinco formas, con doce o veinticuatro horas y tres clases de números:

<img src="capturas/temas.png" alt="Los seis temas: medianoche, marfil, neón, terminal, atardecer y día">

### Dígitos

<img src="capturas/digitos.png" alt="Segmentos celestes, paletas blancas, rodillos verdes, imprenta roja, segmentos naranjas y, con el aspecto claro, paletas azules sobre blanco">

| Botón | Hace |
|---|---|
| ↑ ↓ | El mecanismo |
| A | El color: celeste, blanco, verde, rojo o naranja |
| B | La letra: media, fina o negra. Los segmentos no la usan |

| Mecanismo | Cómo cambia un número |
|---|---|
| Segmentos | Barras que se encienden, con las apagadas detrás |
| Imprenta | Cifras impresas: cambian y ya está |
| Paletas | La hoja de arriba cae sobre su bisagra y rebota |
| Rodillos | El tambor gira y se pasa un poco |

Debajo van la fecha, la siguiente alarma si es en las próximas veinticuatro horas y, al
pie, las otras ciudades. A doce horas, una luna acompaña a las de la mañana y un sol a las
de la tarde, como en la app.

### Reloj de sol y nocturlabio

<img src="capturas/sol.png" width="270" alt="El reloj de sol de Madrid en junio, con la sombra azul de la hora oficial"> <img src="capturas/crepusculo.png" width="270" alt="El nocturlabio, a medio abrir sobre el plato"> <img src="capturas/nocturnal.png" width="270" alt="El nocturlabio, con las estrellas alrededor del polo norte">

| Botón | Hace |
|---|---|
| ↑ ↓ | Corre el día, y la sombra con él. Al soltar, vuelve a su hora |
| A | La sombra azul de la hora oficial |
| A + ↑ ↓ | El reloj de otra ciudad; B vuelve a la tuya |

Las líneas son las de la latitud y la sombra cae donde la pone el sol. La distancia hasta
la sombra azul es lo que separa la hora del sol de la del reloj. Alrededor, el lema del
día.

Cuando se pone el sol, sobre el plato se abre un nocturlabio, que da la hora por las
estrellas. Es el cielo de verdad alrededor del polo, con 426 estrellas. El brazo pasa por
las dos de la Osa Mayor que apuntan a la Polar (en el sur, por Acrux) y señala la hora en
el anillo.

### La Tierra

<img src="capturas/tierra.png" width="270" alt="Desde encima de Madrid, de noche, con cuatro ciudades más"> <img src="capturas/globo.png" width="270" alt="El globo de lado, por la mañana"> <img src="capturas/polo.png" width="270" alt="Desde el polo norte, con el anillo de las horas">

| Botón | Hace |
|---|---|
| A | Otra vista: desde encima de ti, el globo de lado, el polo norte o el polo sur |
| A + la cruceta | Gira el globo con la mano. Al soltarlo, vuelve solo |
| ↑ ↓ | Otra ciudad, y el globo rueda hasta ella; B vuelve a la tuya |
| B | Desde los polos, pone o quita el anillo de las horas |

- **Desde encima de ti,** tú estás quieto y pasan el día y la noche.
- **De lado,** el quieto es el sol, y el mundo gira debajo.
- **Desde los polos,** tu punto rojo da una vuelta al día. Las cuentas rojas van hasta tu
  hora solar y las azules hasta la oficial. Sin el anillo, la Tierra se ve más grande.

De lado y desde los polos, girar el globo es correr el día, y las horas van con él. El
mapa es el del mes, con su nieve, y en la mitad de noche se encienden las luces de las
ciudades.

### La Luna

<img src="capturas/luna.png" width="480" alt="La Luna, gibosa creciente, sobre Madrid">

| Botón | Hace |
|---|---|
| ↑ ↓ | Viaja por los días |
| B | Viaja al próximo eclipse |
| A | Vuelve a hoy |

La Luna de esta noche, inclinada como se ve en el cielo desde tu ciudad, con la luz
cayendo sobre su relieve. En las esquinas, la fase, cuánto está iluminado, a qué altura y
en qué dirección buscarla, y a qué hora sale y se pone.

<img src="capturas/eclipse.png" width="400" alt="La sombra de la Tierra, entrando en la Luna el 20 de diciembre de 2029"> <img src="capturas/eclipse_total.png" width="400" alt="El eclipse total del 31 de diciembre de 2028, rojo">

En un eclipse, la sombra de la Tierra le pasa por encima a su hora, minuto a minuto. Lo
anuncia desde un día antes.

### Los planetas

<img src="capturas/planetas.png" width="400" alt="El sistema solar, con Venus, Marte y Júpiter alineados"> <img src="capturas/acorde.png" width="400" alt="Los seis planetas de Kepler en un acorde de mi menor: sus anillos y el Sol, encendidos">

| Botón | Hace |
|---|---|
| ↑ ↓ | Viaja por los días, cada vez más deprisa. Al soltar, frena poco a poco |
| B | Viaja al próximo acorde de los seis |
| A | Vuelve a hoy |

Los ocho planetas y la Luna donde están, vistos desde el norte, entre los años 3995 a. C.
y 2999.

- **Cantan al viajar.** Kepler le dio a cada planeta sus notas en 1619, más agudas cuanto
  más deprisa va. Suenan los seis que él conocía. Los que están afinados entre sí encienden
  su anillo; cuando lo están los seis, se enciende el Sol. Pasa veinte veces en siete mil
  años.
- **Se alinean.** Cuando tres o más quedan en línea con el Sol, lo dice, y suenan copas.

#### Todo el tiempo que hay

<img src="capturas/tiempo.png" alt="Seis de las paradas: el principio, el Sol empieza a brillar, el último día de los dinosaurios, el último eclipse total, el Sol gigante y Andrómeda">

El calendario de los planetas se acaba, pero el viaje sigue. Más allá de sus dos extremos hay
treinta paradas: dieciocho hacia atrás, hasta el principio del universo, y doce hacia
delante, hasta que ya no queda nada con que contar el tiempo. En cada una ocurre algo, y se
cuenta qué. Después del final viene otra vez el principio.

Se llega manteniendo ↓, unos diecisiete segundos, o ↑, unos nueve.

| Botón | Hace |
|---|---|
| ↑ ↓ | La parada siguiente. Mantenido, pasa de largo |
| B | Lo cuenta otra vez |
| A | Vuelve a hoy |

## Alarmas

<img src="capturas/alarmas.png" width="400" alt="La lista de alarmas"> <img src="capturas/alarma.png" width="400" alt="El editor de una alarma">

Hasta doce, con hasta cuatro horas cada una. Ya trae cinco hechas, todas apagadas:
despertar, finde, gimnasio, evento único y basura.

| Botón | En la lista |
|---|---|
| ↑ ↓ | Elige |
| A | La enciende o la apaga |
| SELECT | La edita |
| START | Una nueva |

Al apagar una que se repite, durante cuatro segundos se puede saltar solo la próxima vez,
con →, y las demás siguen en pie.

Los dibujos de cada alarma dicen de un vistazo si es de la mañana (un sol) o de la tarde
(una luna), si se puede posponer, si amanece antes y si lleva misión.

| Campo | Qué se puede poner |
|---|---|
| Hora | La hora; con A se pasa a los minutos |
| + | Otras horas para la misma alarma: A las pone y las quita |
| Días | ← → y A, uno a uno. SELECT: cada día, laborables, fin de semana o una vez |
| Nombre | Hasta doce letras |
| Sonido | Campanas, pitido, ring, gallo, serpiente, lobos, perro o bebé. A lo hace oír |
| Amanecer | No, o 1, 3, 5 o 10 minutos. A lo enseña |
| Posponer | No, o 5, 10 o 15 minutos |
| Como mucho | Cuántas veces se puede posponer |
| Misión | No, o una cuenta de nivel 1 a 5. A la prueba |
| Eliminar | A |

En todos los editores, ↑ ↓ van de campo en campo y ← → cambian el valor; START guarda y B
sale sin guardar. En el teclado, A escribe, B borra, SELECT es el espacio y L da las
mayúsculas y los signos.

<img src="capturas/amanecer.png" width="270" alt="El amanecer, tres minutos antes de la alarma"> <img src="capturas/suena.png" width="270" alt="La alarma sonando"> <img src="capturas/mision.png" width="270" alt="La cuenta que hay que resolver">

- **Amanecer:** antes de que suene, la pantalla pasa de noche cerrada a pleno día.
- **Cuando suena,** A, B, L o R la posponen y **L+R** la apagan: L y R son los dos botones
  que quedan a mano con la SP cerrada. El volumen sube durante un minuto, y suena hasta
  tres.
- **Con misión,** no se apaga hasta resolver la cuenta. Si se deja sin resolver, vuelve a
  los cinco minutos.

**Lo que no puede fallar en un despertador:**

- Dos cosas a la vez no se tapan: lo que toca mientras otra suena, espera y suena después.
  Cada alarma guarda su propia cuenta de lo pospuesto.
- La noche de marzo en que las dos pasan a ser las tres, una alarma de las 02:30 suena a
  las 03:30. La de octubre, en que las tres vuelven a ser las dos, suena una sola vez, la
  primera.
- Todo se guarda dos veces, por turnos: si la consola se apaga mientras guarda, queda la
  copia anterior.
- Lo único que se pierde al apagar la consola es lo que estuviera pospuesto.

## Calendario y notas

<img src="capturas/calendarios.png" alt="Diciembre de 2026 en cuatro calendarios: el de las agujas, el de los dígitos, el del reloj de sol y el de la Luna">

| Botón | Sobre los meses | Sobre los días |
|---|---|---|
| ↑ ↓ | Otro mes | Una semana |
| ← → | → vuelve al reloj | Un día |
| L R | Otro mes | Otro mes |
| A | Baja a los días | Abre el día |
| B | Vuelve al reloj | Sube a los meses |
| START | Una nota para hoy | Una nota para ese día |
| SELECT | Hoy | Hoy |

Va del año 2000 al 2099. Un punto verde o azul es una nota con hora, de la mañana o de la
tarde; uno naranja, una sin hora. Los días que ya han pasado salen atenuados: sus notas
solo se pueden leer y borrar.

- **El de las agujas** marca además los eclipses, las lluvias de estrellas y los planetas
  en oposición.
- **El de la Luna** va de luna nueva a luna nueva: la nueva arriba, la llena abajo, y en
  medio la del día elegido. Cada una tiene su nombre y su número.

### Las notas

<img src="capturas/nota.png" width="270" alt="Una nota en su papel, sobre el reloj"> <img src="capturas/dia.png" width="270" alt="Las notas de un día"> <img src="capturas/editor_nota.png" width="270" alt="El editor de una nota">

Una nota es un texto para un día. Ese día el reloj la enseña en un papel la primera vez que
hay alguien delante: al encenderlo, al despertarlo o al tocar un botón después de un rato.
**A** la da por leída y **B** la deja para una hora después.

| Campo | Qué se puede poner |
|---|---|
| El texto | Hasta 72 letras |
| Día | Cuándo se enseña |
| Se repite | Nunca, o cada semana, cada mes o cada año |
| Hora | Ninguna, o una |
| Suena | No, a la hora o antes: 5, 10, 15 o 30 minutos, una o dos horas, un día o una semana |
| Eliminar | A |

Caben cuarenta. Las que no se repiten se borran solas al cabo de un año.

## Cronómetros

<img src="capturas/cronometro.png" width="270" alt="El cronómetro de agujas, con tres vueltas y sus fantasmas"> <img src="capturas/carta.png" width="270" alt="El cronómetro de gráficos"> <img src="capturas/arena.png" width="270" alt="El reloj de arena">

SELECT, desde el reloj. Con ← → se pasa del cronómetro a la cuenta atrás.

| Botón | Cronómetro | Cuenta atrás | Reloj de arena |
|---|---|---|---|
| A, o R | Marcha o para | Marcha o para | Marcha o para |
| B, o L | Vuelta; parado, a cero | La cuenta, otra vez entera | La arena, otra vez arriba |
| ↑ ↓ | Le da cuerda | Parada, la cambia | Parado, cuánto dura; en marcha, le da la vuelta |
| START | | Parada, si se cambian minutos, horas o segundos | |

- **Siguen con la consola apagada,** si el cartucho tiene reloj.
- **Cada vuelta deja su fantasma** en la esfera, donde estaban las agujas.
- **Con el cronómetro a cero,** B devuelve la última carrera.
- **Al acabar la cuenta** suena un minuto, esté la tarjeta que esté. Cualquier botón la
  calla.

<img src="capturas/cuenta_atras.png" width="270" alt="La cuenta atrás"> <img src="capturas/arena_vuelta.png" width="270" alt="El reloj de arena, dándose la vuelta"> <img src="capturas/tramposo.png" width="270" alt="El sello ¡TRAMPOSO!">

El reloj de arena es de 3, 5, 10 o 15 minutos. Dándole la vuelta en marcha, lo que había
caído es lo que queda. Y el cronómetro no se deja engañar: darle una vuelta de cuerda en
marcha, o marcar una vuelta falsa, deja un sello de «¡TRAMPOSO!» durante diez minutos. B,
con el cronómetro a cero, lo quita.

## Ajustes

START, desde el reloj. L y R cambian de pestaña, ↑ ↓ eligen y ← → cambian; a la derecha se
ve cómo queda. A abre lo que se abre y hace oír lo que suena. B vuelve al reloj.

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
| Campanadas | No, a la hora, y la media, y los cuartos |
| Campana | De pared, de barco (guardias de cuatro horas), gong, pitidos o cuerno |
| Tictac | Con las agujas |
| Bip | Uno o doble cada segundo, con los dígitos |
| Tarjetas | El golpe de las paletas |
| Planetas | Lo que cantan |
| Alarmas | Crecientes, o de golpe |

| Noche | |
|---|---|
| Aspecto | Según el sol, oscuro o claro |
| Atenuar | Un poco o mucho, por la noche |
| Sonidos | Los del reloj, por la noche: igual, bajos o ninguno. Las alarmas suenan siempre |
| Desde las, Hasta las | Qué horas son de noche |

**El aspecto** cambia el fondo, las tarjetas, los dígitos y el reloj de sol; y las agujas, si
su tema es medianoche. «Según el sol» es claro desde que sale en tu ciudad hasta que se pone.
La Tierra, la Luna y los planetas son siempre oscuros.

<img src="capturas/aspectos.png" alt="El mismo reloj, con el aspecto oscuro y con el claro">

**Los lugares** se eligen sobre un mapa con su día y su noche: ↑ ↓ de uno en uno, ← → por
páginas, L y R por letras.

<img src="capturas/lugares.png" width="400" alt="La lista de lugares, con su mapa"> <img src="capturas/en_hora.png" width="400" alt="Poner en hora">

## Dormir y batería

<img src="capturas/ajustes_bateria.png" width="400" alt="Ajustes: Batería"> <img src="capturas/dormir.png" width="400" alt="La tarjeta de dormir: dormida o a oscuras">

| Batería | |
|---|---|
| Dormir ahora | La tarjeta de dormir. También con START y SELECT, desde el reloj |
| Dormir sola | Al minuto, a los 5, a los 15 o a la hora de no tocarla |
| Ahorro | Sin segundero y sin más sonidos que las alarmas: la pantalla cambia una vez por minuto |

Dormida, la consola apenas gasta, y se despierta con cualquier botón.

Para que además la despierte una alarma, el cartucho tiene que saber llamarla, y casi
ninguno sabe. El programa lo averigua solo y lo dice.

- **Si sabe,** la consola se despierta un minuto antes de una alarma o de las campanadas,
  suena y se vuelve a dormir.
- **Si no sabe** y hay algo que tiene que sonar, deja elegir: **dormida**, que gasta lo
  mínimo y no suena, o **solo a oscuras**, que gasta más y suena. Si se duerme sola, se
  queda a oscuras.

## La hora

- **Quién la lleva:** el reloj del cartucho, también con la consola apagada. Si el cartucho
  no deja que se le escriba la hora, el programa guarda la diferencia.
- **Ponerla:** START → Reloj → Hora → A. Al guardar, los segundos empiezan en cero.
- **El horario de verano** se cambia solo, con las reglas de tu ciudad.
- **Al cambiar de lugar** a uno con otra hora, pregunta si el reloj cambia con él o ya
  estaba en la de allí.

## Estado

Todo lo que cuenta este manual está hecho.

- **En una GBA SP** (AGS-101) con un EZ-Flash IV se ha probado hasta la ROM 13b.
- **Solo en el emulador** se ha probado lo que trajo la 14: los mandos nuevos de las listas
  y los editores, las notas, los calendarios y los cronómetros de cada cara, el aspecto
  claro, las caras que se apartan, el globo que gira, los planetas que cantan y todo su
  tiempo, y el ahorro de batería.

En reposo, cada tarjeta usa entre el 0,3 y el 2,5 % del procesador; los dígitos, que mueven
sus segundos, un 11 %. El resto del tiempo está parado.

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
- **Los planetas:** los elementos orbitales de E. M. Standish, del JPL. Lo que cantan,
  según *Harmonices Mundi*, de Johannes Kepler (1619).
- **Las costas de hace 66 y 540 millones de años:** Merdith y otros (2021), *Extending
  full-plate tectonic models into deep time*, por el servicio web de GPlates, simplificadas.
  [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.es).
- **Marte, Mercurio y la primera luz del universo:** NASA, de las sondas Viking, MESSENGER
  y WMAP. Dominio público. Los demás mundos de aquel tiempo son inventados: nadie sabe cómo
  eran.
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

# Weird Clock para GBA: las decisiones

Qué se decidió y por qué. Cómo se usa está en el [`README.md`](README.md), y lo que
hace cada módulo, al principio de su `.h`.

El port se hizo entre el 26 y el 29 de diciembre de 2026. Las ocho primeras fases
se probaron en la consola, una a una; lo que vino después, solo en el emulador.

| Fase | Qué trajo |
|---|---|
| 0 | La [maqueta](mockup/README.md): si las esferas se ven bien y caben en el procesador |
| 1 | El reloj del cartucho y la esfera |
| 2 | La cuerda y el muelle |
| 3 | Cronómetro, cuenta atrás y reloj de arena |
| 4 | Alarmas, guardado, calendario y recordatorios |
| 5 | Dígitos, reloj de sol y nocturlabio |
| 6 | La Tierra y los planetas |
| 7 | La rejilla de tarjetas y el horario de verano |
| 8 | Los primeros ajustes |
| 9 a 12 | El aspecto de la app, los sonidos, dormir, 677 ciudades, el reloj mundial, Nochevieja, el amanecer, la misión y la Luna |
| 13 | El inglés, las doce horas, el primer arranque y los eclipses |

## Qué se porta

La referencia es la 40.40 de Android (`a982a8b`, 25-12-2026). Su código y sus
pruebas son la especificación: se copian, no se reinterpretan. Lo posterior (el
módulo ETA, la clave de Play Store) es cosa de Android.

Se quedó fuera:

- **Lo que pide sensores:** golpear el reloj, la gravedad de las piezas y de la
  arena, la brújula, el barómetro.
- **Lo que se descarga:** el tiempo, las nubes, la foto del día.
- **Lo que es del teléfono:** widgets, asistente, notificaciones, Wear OS, la
  agenda, alarmas con cualquier archivo de audio.
- **Lo que no aportaba en esta pantalla:** el zoom de los planetas, sus cometas y
  su futuro lejano; los relojes de sol de pared y ecuatorial; el calendario del año
  entero.
- **El reloj de un electrón.**

El amanecer, la misión y dar la vuelta al reloj de arena también estaban en la lista
de lo descartado. Volvieron cuando se vio cómo hacerlos con botones.

## Hardware

- **El cartucho necesita reloj.** Sin él la ROM funciona, pero apagada no sabe qué
  hora es. El EZ-Flash IV de las pruebas lo tiene, o lo imita: la ROM lo encontró a
  la primera.
- **La consola de referencia es una GBA SP AGS-101.** Se fotografió una carta de
  color en ella: a ojo se distingue hasta el primer escalón de gris sobre el negro.
  Por eso no hay corrección de color y los temas son los de Android, tal cual.
- **Multiboot, descartado:** la ROM ocupa 4 MB, y sin cartucho no hay reloj.

## El aspecto

Hasta la fase 8, las letras eran de píxeles y a la izquierda del reloj había un panel
con cifras. Se leía bien, pero no se parecía a la app. Se rehízo entero:

- **El instrumento ocupa la pantalla** y lo que hay que decir de él va en las
  esquinas. Lo pidió la prueba en la consola: las esferas se quedaban pequeñas.
- **Roboto, suavizada y colocada al cuarto de píxel.** A siete píxeles de alto, lo
  que hace legible una letra no es su dibujo, sino dónde cae.
- **Una letra y un color para cada papel** ([`text.h`](src/text.h),
  [`shape.h`](src/shape.h)), los mismos de la app.
- **Lo que hacen los botones se dice al entrar y se quita.** Vuelve si alguien pulsa
  uno que no hace nada.
- **Nada salta:** las tarjetas se deslizan, giran o se funden, y volver a hoy acelera
  y frena.

## Navegación

- **Una rejilla de 3×2, la de Android.** ← → van por la fila y SELECT cambia de fila
  en la misma columna. En los bordes no se da la vuelta: el espacio se entiende mejor
  si tiene paredes.
- **L y R cambian de esfera:** es la misma tarjeta con otra cara.
- **↑ es siempre adelante.** Sin nada, la aguja más rápida; con A, la siguiente; con
  B, la de las horas. Vale para la cuerda, para poner en hora y para los editores.
- **L o R posponen la alarma y L+R la apagan,** porque son los únicos botones a mano
  con la SP cerrada. Al primero se esperan 150 ms por si llega el otro: si no, alguien
  medio dormido que quisiera apagarla la pospondría.
- **El calendario tiene dos niveles:** se abre sobre los meses, A baja a los días y B
  sube.
- **Una pulsación no se pierde** aunque la pantalla se esté dibujando: las recoge la
  interrupción del borrado vertical.

## Los ajustes

La app tiene más de cien. Aquí están los que cambian lo que se ve o se oye, con sus
mismos nombres, en cuatro pestañas que caben enteras sin desplazarse. Cada cambio se
ve o se oye en el acto y se guarda solo.

## Los idiomas

- **Español e inglés, los de la app,** y con las palabras de sus dos `strings.xml` donde
  las hay. En el código van juntas, `T("Alarmas", "Alarms")`: así ninguna se queda sin
  traducir, ni se cambia una sin ver la otra.
- **Los lugares tienen su nombre, su país y su orden** en cada idioma: Londres está en la
  L, y Germany en la G.
- **La hora en 12 o en 24 no depende del idioma, sino del lugar,** según el CLDR: en
  México se escriben 12, y en Londres, 24. Se puede cambiar.
- **La primera vez se pregunta,** porque la consola no sabe qué idioma habla su dueño. Lo
  que se responde se guarda al final: apagada a mitad, vuelve a preguntar.
- **Lo que no cabe se ve en las pruebas,** que escriben cada pantalla en los dos idiomas y
  con las dos horas, y fallan si algo se corta o pisa a otra cosa. También encontraron
  cinco cortes que ya estaban en español.

## Cómo se dibuja

- **Modo 3,** en el que cada píxel es su color. Con una paleta no se puede mezclar un
  segundero rojo sobre un minutero blanco.
- **Se compone en la memoria externa** y en el borrado vertical se copia solo lo que
  ha cambiado. Hay tres copias de la pantalla: el fotograma, la escena sin lo que se
  mueve y otra para lo que cada tarjeta necesite. Son 225 de los 256 KB.
- **Lo que hace el hardware sale gratis:** mover y girar la imagen entera, fundirla, y
  los sprites de las pistas, la nieve y el confeti.
- **Los bucles por píxel van en ARM en la memoria interna,** sin divisiones ni coma
  flotante.
- **El procesador se para hasta el siguiente fotograma.** En reposo trabaja entre el 1
  y el 4 % del tiempo.
- **Un cambio de tarjeta cuesta un cuarto de segundo de cálculo, como mucho.** Se dibuja
  mientras la anterior se va.

## La hora

- **El chip guarda la hora local,** como en Pokémon, y el programa recuerda en qué
  desfase está. En el minuto en que su ciudad cambia de hora, se adelanta o se atrasa
  él solo.
- **El segundo se mide,** no se supone: al encender se espera a que cambie en el chip,
  y desde ahí se cuentan ciclos. Así las agujas, el tictac y las campanadas caen en su
  sitio.
- **Si el cartucho no deja escribir la hora,** se nota al leerla de vuelta y se guarda
  la diferencia.
- **Las ciudades y sus reglas** salen de la base de datos de la IANA. Son las de hoy:
  un reloj que no se actualiza tiene que conformarse.

## Lo que suena

En un despertador, lo peor es que no suene. Ante la duda, suena.

- **En la noche de marzo,** lo que caía en la hora que se salta suena esa misma hora
  más tarde. **En la de octubre,** lo que ya sonó en la hora repetida no vuelve a sonar.
- **Se mira un minuto hacia atrás,** porque una consola recién despierta puede enterarse
  tarde de que ha llegado la hora.
- **Lo que toca mientras suena otra cosa, espera** y suena después. Las alarmas del
  mismo minuto suenan como una, igual que en el móvil.
- **Cada alarma lleva su propia cuenta** de lo pospuesto. Una alarma le quita el sitio al
  pitido de la cuenta atrás, nunca al revés.

## Dormir

La consola parada solo despierta por un botón, por el cable o porque la llama el
cartucho, y casi ninguno lo hace. Por eso el programa no lo da por hecho: hace una
prueba. Si la llamada llega, la consola duerme del todo y la alarma la despierta. Si no,
lo que propone es quedarse a oscuras y despierta, que gasta más pero suena.

## Guardado

- **Al cambiar algo,** nunca cada segundo. Del cronómetro se guarda qué marcaba y a qué
  hora, y al encender se pone al día.
- **Dos copias, por turnos,** con un número que sube. Si la consola se apaga a mitad de
  escribir, queda la anterior.
- **Con suma de control,** así que una memoria en blanco o de otro juego se lee como
  nada.
- **Las versiones antiguas se siguen leyendo:** cada una añade al final. Las ciudades se
  guardan por su número, y por eso la lista solo crece por el final.

## El cielo

- **El sol** es el de Android, a una centésima de grado del de la NOAA. Va en doubles por
  software, así que se calcula una vez por minuto.
- **La Luna** y **los planetas** van en enteros: ángulos en vueltas de 32 bits, senos por
  tabla y arcotangentes por CORDIC. En doubles los planetas viajaban a tirones; así, un
  paso son unos dos fotogramas.
- **Los eclipses van en una tabla,** hecha en el ordenador (`make sky`): 431, de 2000 a
  2099. La app trae escritos los de cinco años. Los penumbrales, que apenas se ven, no se
  marcan en el calendario ni se viaja a ellos; la Luna sí los dice esa noche.
- **Se comprueban contra otra fuente.** Las salidas y puestas de la Luna, contra 400
  instantes de una efeméride independiente: 38 segundos de diferencia en el peor caso. Los
  eclipses, contra los catálogos de la NASA desde 2001: los mismos días y las mismas
  clases, y las horas a minuto y medio como mucho.

## El sonido

Las campanas, el tictac, las tarjetas y los animales no son grabaciones: son la
aritmética de la app, calculada en el PC y guardada en la ROM. Se mezclan hasta ocho a la
vez, y lo que tiene que sonar en un instante exacto se pide con antelación. Las dos
grabaciones, los lobos y el bebé, son las del móvil.

## Las pruebas

- **`make test`** prueba el núcleo en el ordenador: más de seis mil comprobaciones, contra
  valores de la app, almanaques y la base de datos de husos leída por Python.
- **El banco** ([`tools/bench/`](tools/bench/)) prueba la ROM entera: fotos, sonido, carga
  del procesador, pila, y si despierta para lo que tiene que sonar.
- **Una prueba nueva se prueba también:** se rompe el código a propósito y se mira que lo
  vea.

## Lo aprendido

Trampas de esta consola en las que se cayó una vez:

- **Las divisiones.** No hay instrucción de dividir, y las de 64 bits cuestan miles de
  ciclos. Una por píxel convirtió un hexágono en seis segundos de espera.
- **Una función que el compilador deja en el cartucho,** llamada desde la memoria interna
  para cada píxel, lo hace todo casi el doble de lento.
- **El `memcpy` de newlib** copia byte a byte, y el `errno` de `libm` arrastra 30 KB de
  entrada y salida que nadie usa.
- **`WAITCNT` arranca en lo más lento.** Con los estados de espera de los juegos
  comerciales y la prelectura, el código del cartucho va bastante más deprisa.
- **Una copia larga por DMA para el procesador,** y con él el sonido. Se hacen a trozos.
- **La primera transferencia del reloj se pierde** si la dirección de las líneas se fija
  después de empezarla. Los Pokémon lo hacen así y no lo notan.

## Lo que falta

- **Probarlo en la consola:** todo lo posterior a la fase 8. Lo que más, dormir y
  despertar, el sonido por el altavoz y escribir la hora en un chip de verdad.
- **Una idea suelta:** el calendario del año entero con sus lunas.

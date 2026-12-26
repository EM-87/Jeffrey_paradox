# Weird Clock para GBA — evaluación y decisiones

Estado: **port empezado el 26-12-2026; fases 1 y 2 hechas** (ver
[`README.md`](README.md)). Este documento recoge lo decidido en la
conversación de diciembre de 2026 y lo que midió la maqueta gráfica
([`mockup/`](mockup/)). Para retomarlo en una sesión nueva, ver
[`PROMPT_ARRANQUE.md`](PROMPT_ARRANQUE.md).

## Qué se porta

Weird Clock tal como está en la rama `claude/analog-clock-android-fhmquw` (la
40.27 del 17 de diciembre al evaluar; la 40.42 el 26 de diciembre): unas 68.000 líneas de Kotlin, cuatro esferas
(agujas, digital, reloj de sol, hemisferio) y siete tarjetas. `main` es de
octubre y no la tiene.

**Versión de referencia: la 40.40** (`a982a8b`, 25-12-2026, en
`analog-clock-android-fhmquw`). Lo posterior (el módulo ETA, la clave de
Play Store) es propio de Android y no se porta, como cualquier detalle que
solo tenga sentido en el móvil. `nifty-galileo-5ayywt` (40.25) es una rama
divergente que no se sigue. Lo que cambie en Android después de congelar no
llega solo a la GBA: mantener dos bases de código es probablemente el coste
más alto a largo plazo.

## Hardware

- **Reloj de tiempo real: obligatorio.** Sin él la app no tiene sentido. El
  destino es un cartucho con RTC (el Seiko S-3511 de Pokémon Rubí, Zafiro y
  Esmeralda, y de Boktai).
- **Pruebas en EZ-Flash IV.** Hasta donde sé, el EZ-Flash IV no tiene RTC (lo
  añadió el Omega): **comprobarlo**. Si es así, en el EZ IV la app tiene que
  funcionar con la hora puesta a mano, y el RTC solo se prueba en mGBA hasta
  tener el cartucho definitivo. Ese modo de hora a mano sirve también de
  respaldo.
- **Hay que verificar pronto** cómo detectan el RTC una ROM casera mGBA y el
  cartucho definitivo.
- **La app solo funciona con la consola encendida.** Una alarma suena si la
  GBA está encendida con la ROM en marcha. Para la mesita: una SP enchufada (la
  GBA original no tiene luz).
- **Para el futuro** (no condiciona nada hoy, salvo lo dicho del multiboot):
  - **Multiboot por cable link:** al final. Si cabe en 256 KB, bien; si no,
    una versión más recortada; si sigue dando problemas, tijera. Sin cartucho no hay RTC: la hora
    tendría que ponerse a mano o mandarla la consola emisora.
  - **Sueño profundo:** la consola solo despierta con un botón, el cable o una
    interrupción del cartucho, así que una alarma solo la despertaría si la
    salida de interrupción del RTC está cableada. Problema del futuro.
  - **Hardware propio.**

## Navegación

| En el móvil | En la GBA |
|---|---|
| Deslizar entre tarjetas | Cruceta izquierda / derecha, siempre |
| Ir a los cronómetros | SELECT |
| Ajustes | START |
| Mover un cursor dentro de una tarjeta (día del calendario, planeta, campo de un editor) | A entra en modo cursor (el selector se ve con un fundido); B sale |
| Listas (alarmas, ajustes) | Cruceta arriba / abajo, sin entrar en modo cursor |
| Cerrar editores y menús | B |
| Pellizcar para hacer zoom | L y R |
| Escribir etiquetas y ciudades | Teclado en pantalla corto; ciudades de una lista |
| Pantalla que amanece | Fundido desde negro con el registro de brillo |
| Posponer la alarma | L o R |
| Apagar la alarma | L+R |

**Manecillas** (al soltar, vuelven con el muelle, como en el móvil):
- **En la tarjeta del reloj:** arriba / abajo mueven el segundero; minutero y
  horaria van con combinaciones.
- **Al poner en hora** (la hora del cartucho, alarmas, recordatorios), sin
  segundero: arriba / abajo mueven el minutero y A + arriba / abajo la horaria.
  Hace falta una pantalla nueva para poner en hora el RTC (en el móvil la hora
  la daba el sistema); se hace dando cuerda a la esfera.
- **En el cronómetro:** la combinación más cómoda.

Giro relativo (un sentido horario y otro antihorario) y con aceleración al
mantener el botón.

**Alarma:** L o R pospone y L+R apaga, porque en la SP son los únicos botones
accesibles con la tapa cerrada. Al primer botón de hombro se esperan unos
150 ms antes de decidir si es uno solo o los dos: si no, alguien medio dormido
que pulsa L y R con unos milisegundos de diferencia pospondría en vez de
apagar.

**Decidido en la fase 1:**
- **Arriba es horario** (adelante); abajo, atrás. Al poner en hora, ← → mueven
  el día, A + ← → el mes y L R el año; START guarda y B sale sin guardar. La
  repetición al mantener empieza a los 0,4 s (a los 0,3 s una pulsación
  normal contaba dos veces).

**Decidido en la fase 2:**
- **En la tarjeta del reloj,** ↑↓ da cuerda al segundero, A + ↑↓ al minutero
  y B + ↑↓ a la horaria. Es la misma regla que al poner en hora: sin nada, la
  manecilla más rápida; A, la siguiente. B no tiene otro uso en esa tarjeta.
- **A sola no hace nada,** para que el modo cursor pueda usarla.

**Decidido en la fase 7** (tras probar las fases 5 y 6 en la SP: «la
navegación no es nada intuitiva»):
- **Una rejilla de 3×2, la de Android:** calendario, esfera y alarmas
  arriba; reloj de arena, cronómetro y cuenta atrás debajo. ← → por la fila,
  SELECT a la otra fila en la misma columna. Antes las alarmas volvían con ←
  y con →, el calendario solo con B, y SELECT llevaba a «el último
  cronómetro», que podía estar en cualquier columna.
- **Sin dar la vuelta** en los bordes: el espacio se entiende mejor si
  tiene paredes.
- **El calendario con modo cursor**, el de la tabla de arriba: se abre
  sobre los meses (↑↓), y A baja a los días; B sube.
- **Las transiciones deslizan** la tarjeta nueva sobre la vieja (sin
  segundo búfer, que no cabe: solo copias de filas con desplazamiento).
- **Un mapa diminuto** en la esquina, en cada tarjeta de la rejilla.
- **Las esferas siguen en L R:** son la misma tarjeta con otra cara.

**Por decidir:**
- **El doble sentido de A:** pulsar y soltar entra en modo cursor, y mantener y
  mover la cruceta da cuerda. Hay que probarlo.
- **Globo y orrery:** que giren con los mismos botones que las manecillas, por
  coherencia.
- ~~**La entrada al reloj de un electrón**~~: fuera (decidido el 26-12-2026).

## Pantalla y distribución

Medido en la maqueta (ver más abajo):
- **Por defecto: esfera de 160 + panel de 80.** La esfera ocupa toda la altura.
  El panel lleva la hora en siete segmentos, la fecha y la siguiente alarma.
- **Esfera de 160 + subesfera de 80:** para dos cosas redondas (el globo junto
  al orrery, un reloj mundial). Es como las subesferas de un reloj de verdad;
  un botón las podría intercambiar.
- **Dos esferas de 120:** caben (sobran 40 px de alto), pero solo como opción.
- **El mes completo con sus lunas necesita la pantalla entera** (unos 34×24 px
  por día). En el panel de 80 solo cabe una lista o un mes sin lunas.

## Qué se queda, qué se adapta y qué se va

**Se queda, casi igual** (es aritmética y dibujo):
- **Esfera:** temas, formas poligonales, de 2 a 24 horas, numerales, espejo,
  fecha y sus escrituras, fase lunar, alarmas sobre la esfera, velocidad del
  tiempo, hora solar, modo noche, sombras de las manecillas por el sol real y
  lume.
- **Dar cuerda con muelle.**
- **Cronógrafo:** cronómetro con vueltas fantasma y CHEATER, cuenta atrás con
  imanes, reloj de arena.
- **Digital:** segmentos, paletas, rodillos, Lumitime y cometa romano.
- **El resto:** reloj de sol y nocturnal, calendario de mes y año con lunas,
  alarmas, recordatorios y el ciclo.
- **Hemisferio y orrery:** al final, con los mapas fijos (Blue Marble y luces
  nocturnas de la NASA). Los planetas se pueden seleccionar.
- **Burbujas del reloj mundial:** fijas en su rejilla, sin física. Aparcadas:
  no está claro dónde encajan.
- **Sonidos:** campanas, ding, tic, pitido digital y las grabaciones de
  dominio público.

**Tijera:**
- **Sin acelerómetro no hay juego:** golpear el reloj, la gravedad de las
  piezas caídas y de la arena, recoger piezas y llevarlas a su sitio, y lanzar
  burbujas.
- **La explosión a las 10 vueltas:** sin el motor de piezas no hay nada que
  enseñar. La cuerda tiene tope, o el muelle devuelve lo que sea. Si vuelve la
  física, vuelve con ella.
- **Lo que solo se hacía tocando la pantalla:** tocar el sol o la luna, la
  corona (cuco, sobrecarga) o un numeral.
- **Dar la vuelta al reloj de arena:** queda un botón de reiniciar.
- **Las misiones de la alarma:** dormido no se escriben números con la
  cruceta.
- **El tiempo:** la tarjeta, su widget, el glifo sobre el sol y la luna, y el
  barómetro y el termómetro.
- **Todo lo descargado:** nubes por satélite, foto del día, luces de anoche.
- **IFTTT** y el aviso a la casa.
- **Lo propio de Android:**
  - widgets y ajustes rápidos;
  - asistente y notificaciones;
  - reloj de arena flotante, y cuenta atrás y campanas en segundo plano;
  - Material You y Wear OS;
  - copia de seguridad a archivo (la sustituye el guardado del cartucho).
- **Lo que el móvil lee de su entorno:** agenda, llamadas, residencia
  aprendida, mesita al cargar, sensor de luz, rotación.
- **Una alarma con cualquier archivo de audio.**

**No es «la UI ya está hecha».** El flujo de tarjetas se mantiene, pero hay
pantallas pensadas para el dedo que hay que rediseñar:
- **Los ajustes:** el XML avanzado son 30 KB de opciones. Es el trabajo de
  interfaz más grande del port.
  Primera tanda hecha en la fase 8: lo que la esfera ya sabía dibujar.
- **Los editores:** alarmas, recordatorios, teclado y ciudades.
- **Las cadenas:** unos 60 KB por idioma, con muchas explicaciones de ajustes
  que acortar, y una fuente con tildes, ñ, ¿ y ¡.

## Cómo se haría

1. **La forma del port del Tetris.** Un núcleo en C99 sin nada de GBA,
   probado en el PC con `make test`, y una capa `gba/` (vídeo, botones,
   sonido, guardado, RTC). Del Tetris se reutilizan `crt0.s`, `gba.ld`,
   `gbafix`, el guardado y el CI. Están en la historia de este repositorio
   (commit `d1f252b`); el Tetris ya vive en su propio repositorio.
2. **Los tests de Kotlin son la especificación.** Un programa en la JVM
   llama al código Kotlin real y vuelca valores de referencia a CSV
   (efemérides, hora solar, reloj de sol, próxima alarma, campanas,
   calendarios), y los tests en C los comparan.
3. **Precisión a la medida de la pantalla.** En una esfera de 160 px un píxel
   es casi un grado. Lo que se anima va en punto fijo; lo que se calcula una
   vez por minuto o por día, en coma flotante por software.
4. **Gráficos:** lo que dice la maqueta, abajo.
5. **Sonido:** las campanas, sintetizadas en el PC con el algoritmo de
   `ChimePlayer` y guardadas como PCM de 8 bits; el tic y el pitido, con los
   canales de onda cuadrada y ruido.
6. **Guardado:** alarmas, recordatorios, ajustes, ciudad y cronómetro, en la
   SRAM o Flash del cartucho. No se escribe cada segundo: se guarda al cambiar
   algo, y del cronómetro su hora de inicio, no lo transcurrido.
7. **Zona horaria:** el RTC no sabe de zonas ni de horario de verano. Hay que
   decidir si guarda la hora UTC o la local; si guarda la local, alguien la
   cambia dos veces al año.

**Fases** (cada una acaba en una ROM que arranca en mGBA):
1. Pincho del RTC y esfera básica. **Hecha** (26-12-2026, ver abajo).
2. Cuerda y muelle. **Hecha** (26-12-2026, ver abajo).
3. Cronómetro, cuenta atrás y reloj de arena. **Hecha** (26-12-2026, ver abajo).
4. Alarmas, recordatorios y calendario, con guardado. **Hecha** (26-12-2026,
   ver abajo).
5. Digital, reloj de sol y nocturnal. **Hecha** (26-12-2026, ver abajo).
   El reloj de un electrón queda fuera; las burbujas, aparcadas.
6. Hemisferio y orrery. **Hechos** (26-12-2026, ver abajo).
7. La navegación, como una rejilla. **Hecha** (26-12-2026, ver «Navegación»).
8. Los ajustes: lugar, tema, forma, horas y números. **Hecha** (26-12-2026).
   El horario de verano, solo.

**Coste, por analogía:** el port del Tetris fueron unas 25.000 líneas de C en
unos 17 días y 66 commits.
- **Fases 1–4:** algo parecido.
- **Fase 5:** la mitad más.
- **Fase 6:** otro tanto, y es la de más dudas de rendimiento.

No es un desglose.

**La fase 1, en detalle:**
- **El RTC se lee en cada fotograma:** unos 6.400 ciclos, el 2,3 % de un
  fotograma. Así el segundero salta justo cuando cambia el segundo del chip.
  Si hace falta ese tiempo, se puede leer menos a menudo y estimar el resto.
- **El chip guarda la hora local**, como los Pokémon. Queda pendiente decidir
  el horario de verano.
- **Poner en hora escribe el chip y lo vuelve a leer.** Si no cambió (mGBA no
  deja escribirlo), se guarda la diferencia, como hacen los Pokémon, que
  nunca escriben el chip. Por ahora en la RAM; con el guardado de la fase 4,
  en el cartucho.
- **El driver tenía un fallo que el código de Pokémon tapa:** fijan la
  dirección de las líneas después de iniciar la transferencia, y la primera
  transferencia de la sesión se pierde. Aquí se fija antes.
- **La ROM deja vacíos los bytes 0x0C0–0x0CF**, donde responde el puerto del
  RTC. En un cartucho sin chip, las escrituras del driver caen ahí y no sobre
  el código de arranque.
- **Sin RTC**, la consola cuenta sus ciclos desde una hora puesta a mano, y
  arranca en «poner en hora» con la fecha de compilación.
- **mGBA solo activa el RTC** para los juegos que conoce o para los que su
  `config.ini` nombra (`[override.CWCE]`, `hardware=1`). `make shots` lo hace.
- **Probado en la SP con el EZ-Flash IV: el cartucho emula el RTC.** La ROM
  lo encontró, con la fecha bien y la hora algo desfasada. El camino sin RTC
  queda para otros cartuchos; mGBA lo prueba con `NORTC=1`.

**La fase 2, en detalle:**
- **El muelle es el de Android:** `SpringForce` con rigidez 38 y
  amortiguamiento 0,30 (`ClockView.startSpringBack`). Tiene solución exacta,
  y en un paso de un fotograma es una matriz de 2×2 fija sobre la posición y
  la velocidad. `tools/gen_spring.py` la calcula, y las pruebas la comparan
  con la fórmula cerrada: menos de medio segundo de error sobre una hora.
  Se para cuando lo haría androidx: 0,015 s y 0,94 s/s.
- **El muelle es lento desde lejos:** desde una hora tarda casi 7 s en parar,
  igual que en el móvil, aunque los últimos 4 s se mueve menos de un segundo.
  Rebota un 37 %.
- **Como en el móvil, la hora se congela mientras se sujeta,** y al soltar el
  muelle vuelve a la hora de ahora. Pulsar a medio camino lo atrapa.
- **Al mantener,** ⅛ de vuelta por segundo durante el primer medio segundo,
  luego más rápido, y dos vueltas por segundo desde los 3 s. Como mucho, tres
  días de desfase. Se ajusta en la consola.
- **La cuerda y el muelle avanzan por fotogramas reales.** Si dibujar se pasa
  de un fotograma, avanzan dos pasos, y la velocidad no depende del dibujo.
- **Rendimiento,** medido en mGBA (dibujar + copiar, en % de un fotograma):

  | Situación | Coste |
  |---|---|
  | En reposo | 3 % + 7 % |
  | Cuerda al segundero | 68 % + 7 % (60 fps) |
  | Cuerda al minutero o la horaria | 92–97 % + 16 % (entre 30 y 60 fps) |

  Antes de optimizar llegaba al 300 %.

  Lo que lo bajó:
  - **Los dígitos de siete segmentos,** dibujados una vez y copiados: antes
    eran 14 trazos por dígito.
  - **El panel** repinta solo lo que cambia.
  - **Las manecillas** se restauran y se copian solo en sus filas (`Mask`),
    no en el rectángulo de la esfera entera.
  - **La división de libgcc** va a la RAM interna.

  Queda caro preparar cada trazo antialiasado: unos 8.000 ciclos por trazo.
  Es lo siguiente que mirar si hace falta.

**La fase 3, en detalle:**
- **El modelo es el de la 40.40, copiado** (`Chronograph`, `Countdown`,
  `Laps`, `Hourglass`, `CountdownMagnets`) en `src/chrono.c`, con sus pruebas.
  Vueltas falsas a más de 400 ms de la verdad, CHEATER 10 minutos, fundido
  de 0,1 por vuelta, cuerda de una vuelta entera hacia delante en marcha,
  imanes, tope de un día, la raíz de la arena.
- **Navegación:** SELECT cambia entre el reloj y la fila de cronómetros
  (actúa al soltarse, y START con ella es la de las medidas); ← → dentro de
  la fila. R y L son los pulsadores de arriba y abajo del móvil (subir y
  bajar volumen). B pulsada y soltada sola es la corona; si se usa como
  modificador de ↑↓, no cuenta.
- **La cuenta atrás se pone con imanes, no con cuerda:** en el móvil se
  arrastra la manecilla y se pega a los imanes; aquí cada pulsación salta al
  siguiente, con la repetición de poner en hora.
- **El tiempo de los cronómetros** son milisegundos sacados de los ciclos,
  que solo avanzan. Ni el RTC ni ponerlo en hora los tocan.
- **Recortes:**
  - **Fantasmas:** las últimas 7 vueltas, no las 40: son tres trazos cada una.
  - **El sello CHEATER** va en la esfera, debajo de las manecillas; en el
    móvil va encima de todo. Así no hay que redibujarlo con ellas.
  - **La alarma** pita con el canal cuadrado; las campanas muestreadas
    vendrán con las alarmas (fase 4).
  - **La escalera de vueltas** tiene 6 peldaños y en texto de 5×7.
- **Memoria:** una tercera pantalla en EWRAM, `plain`: la esfera del
  cronómetro sin fantasmas ni sello. Con `cache`, `back` y los dígitos, 247 KB de 256.
- **Rendimiento,** medido en mGBA (dibujar + copiar):

  | Situación | Coste |
  |---|---|
  | Cuenta atrás o cronómetro en marcha | 84 % + 13 % |
  | Reloj de arena en marcha | 60–68 % + 22–27 % |
  | Al marcar una vuelta | 360 % (una vez) |
  | Al estampar CHEATER | 530 % (una vez) |

  Una vuelta recompone la esfera: copiar `plain`, los fantasmas (unos
  145.000 ciclos cada uno, en EWRAM), el sello (470.000) y las manecillas.
  Con siete fantasmas y el sello son unos siete fotogramas, una vez; las
  manecillas se paran ese rato y luego se ponen al día, porque el tiempo
  sale de los ciclos, no de los fotogramas.

  Lo que lo bajó:
  - **El sello girado** recorría un cuadro de 101×101 px con dos divisiones
    por muestra (4.700 %). Ahora avanza por pasos, cada fila solo donde cae
    el texto, y va en la RAM interna.
  - **El reloj de arena** hacía una división de 64 bits por fila (115 %).
  - **La lectura del panel** se calcula en 32 bits.
- **Probado solo en mGBA.** Falta la SP: el pitido, el destello y el tirón
  al marcar vueltas.

**La fase 4, alarmas y guardado:**
- **El modelo es el de la 40.40** (`Alarm`, `AlarmScheduler`,
  `AlarmReceiver.retireIfOnce`) en `src/alarm.c`, con sus pruebas:
  - **Siguiente vez:** el minuto exacto de ahora ya ha pasado (un segundo de
    gracia); se salta a los días que no suena.
  - **Hasta cuatro horas por alarma.**
  - **Una de una vez** suena en cada una de sus horas y luego se apaga
    (`armedAt`, `sinceWhen`, diez minutos de margen).
  - **Saltar solo la próxima** guarda el instante que se salta.
- **Recortes:**
  - La etiqueta llegó con el teclado de los recordatorios.
  - Sin archivos de sonido, vibración, linterna, misiones, amanecer gradual,
    notas ni la cuña de duración.
  - Sin orden a mano: la lista va por hora.
  - Una sola alarma pospuesta a la vez: en Android también es una sola
    `PendingIntent`.
  - Si la consola está apagada, no suena: el S-3511 tiene salida de
    interrupción, pero los cartuchos no la conectan. Con la tapa de la SP
    cerrada la consola sigue encendida y sí suena.
  - Una alarma que llega con más de un minuto de retraso (la hora se puso
    por delante) no suena: se busca la siguiente.
- **Navegación decidida:**
  - **Tarjetas principales:** ← → entre el reloj y las alarmas, y SELECT a
    los cronómetros y de vuelta a la última principal.
  - **En la lista:** A edita, R crea y L enciende o apaga.
  - **«Solo la próxima»:** en Android es una burbuja tras apagar; aquí, L
    otra vez durante 4 s.
  - **En el editor:** L y R cambian de campo, y A sola es una acción, como
    la corona.
  - **Al guardar, la alarma se enciende.**
- **Sonar:** L o R pospone y L+R apaga, con la espera de 150 ms decidida en
  la navegación. Tres minutos como mucho (`RING_TIMEOUT_MS`). Pita como la
  cuenta atrás y destella con el registro de brillo.
- **El guardado:** SRAM de 8 bits en 0x0E000000, con la firma `SRAM_V113` en
  la ROM, como el Tetris.
  - **Formato:** una cabecera `WCLK`, versión 1, y suma de control. Una
    partida en blanco o ajena se lee como nada.
  - **Contenido:** las alarmas, la duración de la cuenta atrás y el desfase
    del RTC.
  - **Se escribe al cambiar algo,** y solo los bytes que difieren.
  - El cronómetro en marcha aún no se guarda. Con RTC podría seguir
    corriendo con la consola apagada, guardando su inicio en hora del reloj.
- **Probado en mGBA** (`SCENE=alarmas make shots`):
  - dos alarmas creadas, el emulador cerrado y abierto (siguen ahí), y las
    marcas en la esfera;
  - la primera suena y se pospone; la segunda suena y se apaga con L+R, y se
    retira sola por ser de una vez;
  - apagar con la oferta, y borrar.

**La fase 4, recordatorios y calendario:**
- **El modelo es `Reminder.kt`** en `src/reminder.c`, con las pruebas de
  `ReminderTest` portadas una a una:
  - cada vez se calcula desde la fecha original, así un día 31 mensual salta
    los meses cortos y un 29 de febrero anual espera al bisiesto;
  - uno semanal guarda su día de la semana;
  - el aviso adelantado suena antes sin mover el recordatorio;
  - los que no se repiten se quedan un año en el calendario (366 días) y
    luego se borran.
- **Recortes:** sin sonido propio, notas ni la cuña de duración; sin vista
  de año, ni ciclo, ni eventos del cielo en el calendario; sin agenda del
  teléfono. Un recordatorio no se pospone (en Android tampoco).
- **La luna** es la de `CalendarPageView.drawMiniMoon`: el mes sinódico
  medio desde la luna nueva del 6 de enero de 2000. Con la hora local en vez
  de UTC el error es de horas, menos de un píxel en una luna de 8 px. Se
  dibuja con antialias exacto en horizontal y cuatro submuestras en vertical.
- **Navegación decidida:**
  - ← desde el reloj abre el calendario (con el cursor en hoy) y → las
    alarmas; B vuelve del calendario al reloj, porque la cruceta es del
    cursor. La flecha que abrió el calendario no mueve el cursor hasta que se
    suelta.
  - En el calendario el cursor está siempre a la vista, sin modo cursor:
    no hay otra cosa que mover.
  - En el día y el editor, los mismos gestos que en las alarmas (A edita, R
    crea, L R campos, START guarda, B sale).
  - Al sonar sin posponer posible (un recordatorio, o una alarma sin
    posponer o en su límite), L o R apaga sin esperar a la otra.
- **El teclado** está en el panel de 86 px: 7×6 teclas de 12 px. Los nombres
  van en UTF-8 (la Ñ son dos bytes), hasta 12 letras.
- **Guardado, versión 2:** 2560 bytes (unos 2100 usados): las alarmas con su
  nombre y 40 recordatorios. La versión 1 se sigue leyendo.
- **Probado en mGBA** (`SCENE=calendario`): meses atrás y adelante, el
  cursor cruzando de mes, un recordatorio nuevo con nombre escrito en el
  teclado y otro que solo marca, el emulador cerrado y abierto (siguen, con
  su punto en el mes y su marca en la esfera), el aviso sonando y apagado
  con L, y el borrado desde su día.

**La fase 5, la esfera digital:**
- **Lo que se porta de `DigitalClockView` y `DigitalReadout`:**
  - cinco mecanismos (segmentos, imprenta, paletas, rodillos, Lumitime);
  - la hora siempre en 24 horas y con cero delante;
  - los segundos, pequeños, o la estrella en el Lumitime;
  - debajo, la fecha y la siguiente alarma.
- **Los movimientos son los de Android, en tablas** (`tools/gen_mech.py`):
  - la hoja cae como una placa sobre un pivote, aterriza al 64 % y rebota
    dos veces;
  - el tambor sigue la respuesta de un muelle amortiguado, y se pasa un 6–7 %;
  - el obturador acelera y frena.
- **Cómo se dibuja:**
  - la caché tiene la esfera como va a quedar y `plain` las celdas que
    cambian como eran (en la esfera digital no hay esfera de agujas que
    guardar);
  - cada fotograma compone desde las dos: por filas en las paletas y los
    rodillos, con la curva del tambor y su luz en tablas, y por un mapa de
    ángulos en el obturador.
- **La estrella del Lumitime** (`NeonStar`): un disco de 16 lágrimas que da
  la vuelta en 8 minutos sobre una placa de 14, y un anillo de 40 agujeros
  sobre los 12 de las horas. La luz pasa donde coinciden, y el lado
  brillante da la vuelta una vez por minuto.
  - La placa no se mueve y se calcula una vez; del disco, los anchos por
    radio van en tablas, y un fotograma no divide.
  - Se redibuja cada 100 ms.
  - Sin el gancho de las lágrimas largas.
- **Las cifras de imprenta son trazos** (rectas y arcos de elipse con
  antialias), porque no hay tipo grande en la consola. Un arco es una
  cuerda cada 24°: a un cuarto de píxel de la curva y la mitad de coste que
  cada 12°.
- **Medido en mGBA** (dibujo, el peor fotograma de cada segundo):

  | Mecanismo | Dibujo |
  |---|---|
  | Segmentos | 31 % |
  | Imprenta | 47 % |
  | Paletas | 70–104 % (al cambiar el minuto) |
  | Rodillos | 45 % |
  | Lumitime | 49 % (la primera estrella costaba un 1331 %) |
- **Recortes:**
  - el panel del cometa (sus nueve barras curvas y las fechas romanas);
  - el zoom de mesita y las ciudades;
  - quemar barras;
  - poner en hora girando los tambores;
  - los dos puntos que parpadean o respiran;
  - las 12 horas.
- **Navegación decidida:** L y R cambian de esfera en la tarjeta del reloj,
  donde estaban libres; ↑ ↓ el mecanismo, porque en la digital no hay
  manecillas a las que dar cuerda.

**La fase 5, el reloj de sol:**
- **Lo que se porta de `Sundial`, `SundialView`, `SolarTime` y `Ephemeris`:**
  - el reloj horizontal y redondo, con las líneas de la latitud, los
    números romanos, las medias horas y el gnomon en planta (el lema se
    quitó tras probarlo en la SP: su sitio es ahora radio, de 68 a 76);
  - la sombra en tres pasadas que se desvanece en la punta;
  - la sombra azul de la hora oficial;
  - «AQVI ESTE RELOJ ES PLANO» en el ecuador.
- **El lugar.** La consola no sabe dónde está ni tiene base de datos de
  husos, así que hay una lista de 58 ciudades (`place.c`), cada una con su
  posición, su huso y su regla de verano: UE, EE. UU., Australia, Nueva
  Zelanda, Chile, Egipto o ninguna. Las reglas son las de hoy y no se
  pueden actualizar.
  - El RTC guarda la hora local; la hora universal sale del lugar.
  - En la hora que se repite al atrasar, la primera.
  - La lista solo crece por el final, porque se guarda el índice.
  - Servirá para las burbujas del reloj mundial.
- **El sol.** El `Ephemeris` de Android, en C, con doubles de libm: queda a
  0,003° y 0,05 min del de NOAA en todo el siglo del RTC.
  - Coste: unos 30 KB de ROM (libm y los doubles por software).
  - newlib metía además su stdio por el `errno` de libm; un `__errno`
    propio lo evita.
  - Se calcula una vez por minuto, con la placa entera; cada segundo solo
    la hora solar, sin trigonometría.
- **Cambios para la pantalla:**
  - las horas en la fuente pequeña, porque las de 5×7 se pisaban junto al
    mediodía;
  - las sombras más oscuras (150 de 255, por 70 y 96): en una placa oscura
    y en la pantalla de la consola no se encontraban.
- **Recortes:**
  - los relojes de pared y ecuatorial;
  - las placas cuadrada y octogonal;
  - la brújula y el reloj en la mano;
  - el barómetro y el termómetro (no hay sensores);
  - la latitud a mano (va con el lugar).
- **Navegación decidida:** L y R recorren las tres esferas, ↑ ↓ el lugar,
  A la sombra azul.
- **Medido en mGBA:** el minuto, con el sol y la placa enteros, entra en un
  fotograma.

**La fase 5, el nocturnal:**
- **Lo que se porta de `Nocturnal`:** el de pie sobre la placa,
  - las 426 estrellas (V ≤ 4 a menos de 55° del polo, y las débiles de la
    Osa Menor), la precesión IAU 2006 y la hora sidérea IERS 2010;
  - la proyección estereográfica mirando al polo, el color por B−V, el
    cielo según la altura y el suelo;
  - las figuras, el brazo por las Guardas o por Acrux, el anillo de horas
    girado para la fecha y encendido en las horas de noche;
  - el fundido con el crepúsculo, de −2° a −10°.
- **Cambios para la pantalla:**
  - los números del anillo, derechos: girados, a cinco píxeles de alto,
    eran manchas;
  - SEPTENTRIO y MERIDIES en la fuente pequeña, que ganó sus letras.
- **Recortes:**
  - el nocturnal en la mano (apuntar al cielo, los nombres, la luna, los
    cuartos);
  - el movimiento propio: una vigésima de grado en el siglo del RTC.
- **Rendimiento.** La primera versión tardaba 35 fotogramas en el cambio
  de minuto. Ahora tarda 1,3:
  - el dibujo se parte en dos capas: lo fijo de un lugar, un día y un
    régimen (la placa con sus líneas, o el cielo y el anillo del
    nocturnal) va en `plain`, y cada minuto solo se dibuja encima lo que
    se mueve;
  - en el crepúsculo, el nocturnal entero se dibuja en `back`, que luego
    se repone desde la caché;
  - los bucles por píxel (placa, sombra, anillo, cielo, estrellas, brazo)
    van en IWRAM, en ARM;
  - sin doubles ni divisiones por píxel: hay tablas de recíprocos y de
    tamaños de estrella, y los ángulos del anillo usan la tabla de senos.

**La fase 6, el hemisferio:**
- **Lo que se porta de `Hemisphere` y `HemisphereView`:**
  - las vistas norte, sur y globo, con las proyecciones de Android;
  - el sol clavado a la derecha, el mundo girando debajo, el punto rojo y
    sus cuentas, y las cuentas azules del meridiano de tu huso;
  - el Blue Marble de cada mes y la Tierra de noche con sus luces, bajo
    la cortina de Android (deja 0x75 de 0xFF), con su crepúsculo: de
    0,03 sobre el horizonte a 0,10 bajo él, en coseno;
  - el anillo de 24 horas, la luna con su fase en él y el borde.
- **Cómo se dibuja.** Para cada vista, `tools/gen_earth.py` calcula en el
  PC, píxel a píxel, la fila del mapa y el ángulo desde el sol (en la
  ROM, unos 100 KB). Así, que el mundo gire es solo sumar una columna, y
  la luz es una multiplicación por fila y un coseno de tabla. Los mapas
  van a 512×256 y 256 colores; las paletas se copian a IWRAM.
- **Recortes:**
  - el zoom y girar el mundo con el dedo (y la luna, y el sol);
  - las nubes y la foto del satélite, la aurora, la luz de la luna, el
    resplandor del aire y el brillo del sol en el mar;
  - la vista desde encima de ti;
  - las ciudades del reloj mundial (van con las burbujas, aparcadas);
  - el pulso de radar alrededor del punto.
- **Más grande tras la SP:** el anillo pegado al mundo, en píxeles y no en
  las proporciones de Android: radio 62 en los polos (era 56) y 76 en el
  globo (era 67), que se queda sin la marca del sol.
- **Medido en mGBA:** el cambio de minuto, unos 10 fotogramas. Entrar en la
  esfera o cambiar de vista, unos 12.
- **Navegación:** pendiente de hacerla natural; las tarjetas primero.
- **Encontrado por el camino:**
  - la ROM no ponía WAITCNT: ahora 0x4317, como los juegos comerciales;
  - un borde de círculo con raíz en double tardaba 4,7 s: ahora enteros.

**La fase 6, el orrery:**
- **Lo que se porta de `Orrery` y `OrreryDial`:**
  - los elementos de Standish de 3000 a. C. a 3000 d. C., con los términos
    adicionales de los gigantes y la proyección sobre la eclíptica;
  - la Luna de `Ephemeris`, con sus trece términos en longitud;
  - los anillos de 0,20 a 0,88 del radio, los colores y tamaños de los
    planetas, el anillo de Saturno, la Luna en su anillito y la línea de
    tres o más planetas en 12°.
- **Cómo se maneja:** ↑ ↓ dan cuerda al tiempo, acelerando; A vuelve a
  hoy, acelerando y frenando (pedido tras probarlo en la SP: saltaba). La
  cuerda no se guarda en el cartucho.
- **Cómo se calcula:** en enteros. Los ángulos son u32 de vuelta, los senos
  salen de la tabla de la esfera interpolada (Q30), las arcotangentes por
  CORDIC, Kepler por iteración sin divisiones y las longitudes medias con
  productos de 64 bits de días por una tasa en 2^-40 de vuelta. Solo los
  términos lentos (excentricidad, perihelio, desigualdades) van en floats.
  Las pruebas, contra el almanaque: oposiciones de Marte y Júpiter,
  conjunción de Venus, lunas llena y nueva, todo a menos de 0,3–0,5°.
- **Recortes:** el zoom y el año de días, agarrar un planeta, los cometas,
  el futuro (sol rojo, Mercurio tragado, Lagrange), las voces de Kepler,
  el zodiaco y los nombres de los meses en el borde, y `OrreryYear` (el
  año en cuneiforme, egipcio, romano…).
- **Medido en mGBA:** un paso de la cuerda, unos 2 fotogramas (3 cuando
  cambia el año). Antes, en dobles: 25.
- **Encontrado por el camino:** el `memcpy` de newlib copiaba byte a byte;
  `copy_rect` es ahora una copia por palabras en IWRAM, y las capas fijas
  del reloj de sol y el hemisferio se copian más deprisa.

## La maqueta gráfica

[`mockup/`](mockup/) dibuja cinco escenas con el mismo código en el PC (PNG) y
en la GBA (ROM), con las proporciones, colores y tamaños de la app de Android:
- largos y anchos de las manecillas, de `ClockView`;
- colores de `ClockTheme`;
- `DIAL_FILL` de 0,92.

| Escena | PC | mGBA |
|---|---|---|
| Esfera de 160 + panel | ![](mockup/capturas/escena_1.png) | ![](mockup/capturas/mgba_1_panel.png) |
| Esfera de 160 + subesfera de 80 | ![](mockup/capturas/escena_2.png) | |
| Dos esferas de 120 | ![](mockup/capturas/escena_3.png) | ![](mockup/capturas/mgba_3_dos_de_120.png) |
| 24 horas, numerales de 3×5 | ![](mockup/capturas/escena_4.png) | |
| Hexágono romano | ![](mockup/capturas/escena_5.png) | ![](mockup/capturas/mgba_5_hexagono_claro.png) |

### Cómo dibuja

- **Modo 3:** la pantalla es un mapa de bits RGB555, para que el antialias
  mezcle colores de verdad. Una paleta de 256 colores no puede mezclar un
  segundero rojo sobre un minutero blanco.
- **Dos copias de la pantalla en la RAM externa:** la escena sin manecillas,
  dibujada una vez al entrar o cambiar de tema, y el fotograma que se compone.
- **Cada fotograma solo toca rectángulos:** donde estaba y donde está cada
  manecilla que se movió, y los segundos del panel. Se copian a la pantalla en
  el borrado vertical.
- **El bucle de cada trazo va en código ARM en la RAM interna**, como la IA del
  Tetris.

### Medidas

Tomadas en mGBA 0.10.2 con el contador de ciclos de la consola. **En una GBA
de verdad (EZ-Flash IV, 26-12-2026) coinciden**: escena 1, panel 36 % igual,
esfera 243 ms frente a 239 ms. Las manecillas dieron 46 %; el peor caso
depende del ángulo del segundero, así que la tabla vale para planificar.

| Escena | Manecillas (peor fotograma) | Panel | Esfera al entrar |
|---|---|---|---|
| 1. 160 + panel, a saltos | 88 % | 36 % los segundos, 131 % al cambiar el minuto | 0,24 s |
| 1. Segundero continuo, ×60 | 121 % | | |
| 2. 160 + subesfera de 80 | 70 % | 37 % | 0,32 s |
| 3. Dos de 120 | 73 % | 1 % | 0,31 s |
| 4. 24 horas | 49 % | 36 % | 0,26 s |
| 5. Hexágono | 48 % | 36 % | 0,54 s |

Un trazo cuesta unos **2.600 ciclos de preparación** (casi todo, divisiones
por software: la GBA no tiene instrucción de dividir) y unos **44 ciclos por
píxel**. Con el bucle leído del cartucho en Thumb, en vez de en la RAM interna
en ARM, todo iba entre 1,6 y 2 veces más lento.

Por el camino salieron cuatro trampas que el port tiene que evitar desde el
principio:
- **Divisiones por fila de cada trazo:** costaban 8 fotogramas por tic.
- **Divisiones de 64 bits:** miles de ciclos cada una.
- **Una función que el compilador dejó en el cartucho**, llamada desde la RAM
  interna para cada píxel.
- **Una división por píxel al dibujar el hexágono:** 6 segundos.

Todas están corregidas, y cada corrección se comprobó idéntica píxel a píxel a
la imagen original.

### Conclusiones

**Aspecto:**
- **La esfera de 160 se lee bien** con numerales de 5×7, marcas de minuto y
  las proporciones de Android. Los temas y el hexágono funcionan.
- **Los numerales de 3×5** (24 horas y subesfera) se leen, en el emulador y
  en la consola.
- **Los romanos a 120 px** caben justos.
- **El segundero de la subesfera de 80** es una línea de un píxel.
- **En una GBA SP AGS-101 se ve bien** (tema Medianoche, a simple vista). Se
  lee todo, el rojo del segundero y el cian destacan, y el antialias se ve
  suave.
- **La carta de color** se fotografió en los cuatro modos con tres luces
  (brillo bajo a oscuras, brillo alto a oscuras, brillo alto con la
  habitación iluminada). Conclusiones:
  - **A ojo, la pantalla distingue el primer escalón de la rampa de grises
    (nivel 1 de 31) del negro**, a oscuras con brillo bajo, con la
    habitación iluminada y brillo bajo, y aún mejor con brillo alto. El gris
    azulado y los oscuros fundidos de las fotos son de la cámara, no de la
    pantalla.
  - **Decisión: sin corrección de color y temas tal cual.** La corrección de
    gamma solo junta niveles oscuros en el negro (en las fotos, con gamma
    1,6 y 2,0, la esfera de Medianoche y la página quedan del mismo color),
    así que no se usa.
  - **Para leer fotos de la pantalla:** la carta (R, sin corrección) sirve de
    referencia de calibración de la cámara. Lo que en una foto parezca
    fundido o grisáceo se compara con la carta en la misma luz antes de
    tocar un color.
  - Los colores claros y saturados se ven bien en las tres luces.

**Rendimiento:**
- **Un reloj que marca segundos a saltos cabe:** un fotograma pesado por
  segundo, que no se ve porque no se mueve nada más.
- **Con el segundero continuo a 60 fps, tal como está, no**: va a unos 30 fps.
  En la SP se ve bien y sin fallos, pero para una animación de verdad a
  60 fps (cuerda, muelle) hay margen que ganar.
  Opciones, por orden de rentabilidad:
  1. Dígitos de siete segmentos dibujados una vez y copiados, en vez de
     trazados cada vez: el panel pasaría del 36 % a casi nada.
  2. Tablas de recíprocos en vez de divisiones al preparar cada trazo.
  3. Rectángulos sucios más ajustados: una manecilla en diagonal hoy marca
     todo su cuadrado.
  4. El segundero como sprite afín por hardware: coste cero, pero sin
     antialias.
- **Dibujar la esfera tarda entre un cuarto y medio segundo:** aceptable al
  cambiar ajustes. Si molesta, se mueve a la RAM interna.

**Memoria:**
- **El modo 3 con dos copias en la RAM externa ocupa 150 de sus 256 KB.** Es
  incompatible con el multiboot. Si el multiboot importa, la alternativa es el
  modo 4 (paleta, 38 KB por página) con rampas de color por tinta, o sprites.
  Se decide antes de escribir el renderizador del port.

## Pendiente de evaluar

1. ~~Versión de referencia~~ (la 40.40). Queda la estrategia para mantener
   las dos bases de código.
2. Si el EZ-Flash IV tiene RTC (la ROM lo dirá: «SIN RTC» o «CARTUCHO»), y
   cómo detecta el RTC el cartucho definitivo. mGBA: resuelto (fase 1).
3. La maqueta en una GBA de verdad. **Arranca en el EZ-Flash IV** y mide lo
   mismo que mGBA. Hecho: escena 1, tema Medianoche (ver Conclusiones).
   Consola: GBA SP AGS-101. Hecha también la carta de color (ver
   Conclusiones): a ojo se distinguen todos los niveles. También probados en
   la consola los otros temas, el 3×5 (escenas 2 y 4) y el segundero
   continuo: todo funciona y no se ve ningún fallo. **La maqueta queda
   validada en hardware.**
4. ~~RTC en UTC o en hora local~~: local, con el desfase guardado, y el
   cambio de hora lo hace el reloj solo (26-12-2026).
5. Tipo de guardado del cartucho definitivo.
6. Rendimiento con todo a la vez: arena, sombras de manecillas, burbujas.
   Aparte, el globo inclinado.
7. Licencia de `yautja.ttf` antes de convertirla a mapa de bits. Los mapas de
   la NASA y las grabaciones son de dominio público.
8. Pruebas: valores de referencia desde Kotlin y mGBA sin pantalla en el CI
   (la maqueta ya lo hace con `make shots`).

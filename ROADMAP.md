# Weird Clock — hoja de ruta

## Pendiente de la efeméride (tras la 40.16)

Lo que quedó medido y no hecho al unificar el Sol y la Luna:

- ~~**La Luna tiene seis términos**~~: trece, y ocho de latitud, desde la 40.31.
  Lo que decía: (los seis primeros de la tabla 47.A de
  Meeus). Contra Horizons, día a día durante tres años enteros (−584, 1000
  y 2026): 0,09° de error cuadrático medio (0,12° en −584) y 0,36° el peor
  día; las fases de 2026 caen a 17 minutos como mucho. Los siguientes
  términos de la tabla son de 0,06° o menos cada uno.
- **Arrastrar la Luna en el orrery** sigue la longitud media, no la
  perturbada: el dedo y el punto dibujado pueden diferir hasta 7° durante
  el arrastre (vuelven a coincidir al soltar).
- **ΔT reciente**: el polinomio 2005–2050 da 75 s en 2026 frente a los
  69,2 s que usa Horizons; 6 s son 0,003° de Luna, nada visible, pero es un
  número conocido que se podría fijar con la tabla del IERS. En −584
  Horizons usa 18 282 s y el canon de la NASA 18 384 s: 0,016° de Luna.
- ~~**Curva del velo lunar**: con la Luna corregida, la noche del 2 de
  noviembre de 2026 estaba iluminada al 43 %, no al 50 %; el cubo da 0,08
  del camino de nueva a llena y las fotos 0,145 (el cuadrado daría 0,19).
  El dato sugiere un exponente ~2,3; la prueba se mantiene a 0,08 de margen~~:
  hecho en la 40.42, con la curva medida en 32 noches y no con una potencia.
- **Dos pruebas con flaqueza por reloj real**: `ColonBreathTest` (parpadeo
  medido contra la hora de pared) y `FurnitureFadeTest` (1 LSB).

## Rigor histórico del orrery (lo que queda sin hacer)

La escala de escrituras de la fecha quedó así: dígitos encendidos desde
1970, las mismas cifras en tipo de imprenta de 1600 a 1969, fechas
romanas del año 1 a 1599, jeroglíficos de −3000 a 0, marcas de caña en
arcilla de −3500 a −3001 y nada antes. Lo que sigue sin ser riguroso, medido contra las
fuentes y no corregido:

- ~~**La fecha romana es la nuestra con otras letras**: día·mes·año contados
  desde el año 1, cuando la era cristiana se propuso en 525 y no fue de uso
  corriente hasta el siglo VIII. Un romano fechaba por cónsules y contaba
  los días hacia las calendas, nonas e idus ("a. d. III Id. Mart."). Hacerlo
  como se hizo con Egipto (año de reinado, estaciones del Nilo) es un
  calendario romano entero~~: hecho en la 40.34.
- ~~**Las cuñas son tres mil años más jóvenes que su ventana**: el sistema
  posicional en sesentas es de hacia −2000; entre −3500 y −3000 los números
  eran marcas redondas impresas (protocuneiforme)~~: hecho en la 40.34.
- **Los nombres latinos de los planetas acaban en 1600**, con los numerales,
  para que toda la pantalla cruce una sola línea; Kepler y Newton todavía
  escribieron en latín.
- **1600 es una convención**: no hubo un día en que Europa cambiara de
  numerales. "Ampliamente adoptados a mediados del siglo XVI" (Wikipedia) y
  "en gran parte sustituidos hacia el siglo XVII" (Britannica); las portadas
  de los libros siguieron dando el año en romanos hasta el XVIII.
- ~~**El día empieza a medianoche en todos los siglos**, la del teléfono. En
  Mesopotamia empezaba al ponerse el sol y en Egipto al amanecer~~: hecho en la
  40.38. En Roma empezaba a medianoche, y ahí sigue la del teléfono.

## Para después de la 40.35: el reloj analógico que se derrite

Encargo de Eduardo del 23 de diciembre de 2026, hecho en la 40.37. Con sus palabras:

> El reloj analógico se derrite como los de Dalí. En su aniversario, todo el
> día. Y también cuando la temperatura pase de 30 °C, más derretido cuanto más
> calor. Que se siga pudiendo leer la hora, y con un interruptor.

- **Solo el reloj analógico**, y nunca a costa de la hora: la esfera, los
  números y las agujas se deforman juntos, de modo que cada aguja siga
  señalando su número.
- **El aniversario es el de su muerte**, el 23 de enero (Dalí murió ese día de
  1989): lo decidió Eduardo el mismo día del encargo. Las veinticuatro horas,
  haga frío o calor. Ese día se derrite del todo.
- **El resto del año manda la temperatura de la calle**, la misma que enseña la
  tarjeta de clima (`Weather.kt`, `temperatureC`): desde 30 °C, y más derretido
  con cada grado. No la del teléfono ni la de casa.
- **Esa temperatura solo existe con «Clima» encendido y un sitio puesto.** Sin
  eso queda solo el 23 de enero, y los ajustes tienen que decirlo.
- **Un interruptor** en los ajustes del reloj analógico.

## Para la próxima app: los planetas de tu cumpleaños

Idea de Eduardo del 25 de diciembre de 2026. Con sus palabras:

> Una app para ver los planetas en la fecha de tu cumpleaños y también ver cómo sonaban (quizás para la
> próxima app que hagamos, podríamos reutilizar código).

Lo que ya está hecho y se puede llevar tal cual, porque no tiene nada de Android ni de esta app:

- `KeplerVoices.kt` y `KeplerTables.kt`: la nota de cada planeta cualquier día entre el 3993 a. C. y el 3000,
  y si están en un acorde.
- `KeplerOrgan.kt`: el órgano que las toca.
- La página `regalos/pregunta-de-kepler` hace lo mismo en un navegador, con la partitura de cada planeta.

Para el sonido basta con la fecha, sin la hora: en un día entero la nota de Mercurio cambia como mucho 55
centésimas de semitono, y las de los otros cinco, 3 o menos.

## v41 (congelado hasta enero)

Ideas apuntadas durante el pulido de la 40.6. No se tocan hasta enero.

- ~~**Nubes iluminadas por la Luna** (nube × velo)~~: hecho en la 40.24. La
  cima de la nube lleva cuatro veces el velo del suelo, que es lo que mide
  la foto del satélite en una noche de luna llena.
- ~~**Arrastrar la Luna para girar la Tierra**~~: hecho en la 40.18. La
  Luna del borde es la manecilla lenta: llevarla da cuerda al globo por días
  (12,19° por día) y al soltarla el mundo vuelve a hoy.
- ~~**Mapa diurno diario**~~: hecho en la 40.19 como tercera clase de nubes
  («La propia foto de ayer»): la foto diaria de VIIRS en NOAA-20 a
  1024×512, el tamaño de los mapas, puesta sobre el mapa del mes allí donde
  hay foto. No sustituye a los doce Blue Marble, como se apuntó aquí: donde
  la foto se acaba (la noche del polo de invierno) y en todo el lado de
  noche sigue estando el mapa.
- ~~**Inclinación de 5° de la órbita lunar**~~: hecho en la 40.31. El punto
  que tiene la Luna justo encima se movía hasta cinco grados de su sitio.

## Gráficos del globo: lo hecho en la 40.19 y lo que queda

Revisión pedida de la esfera hemisférica (resolución, cortes, nubes en
tiempo real, fusión). Las tres cosas que la 40.18 dejó medidas y sin hacer
están hechas; debajo, lo que sigue sin hacerse.

Hecho en la 40.19:

- **Cuñas entre pasadas**. Los huecos de la foto diaria de MODIS Terra se
  rellenan con la foto del día anterior. Medido en los mosaicos del 20, 21
  y 22 de noviembre de 2026: del 11,8–12,3 % de la franja 0–15° sin
  fotografiar al 0,0 %, y del 5,2 % de la 15–30° al 0,0 %.
- **Nubes en tiempo real** («En directo, hora a hora»). No el mosaico de
  tres peticiones a dos servicios que se apuntó aquí, sino el GMGSI de la
  NOAA (cinco geoestacionarios, servido sin clave por nowCOAST): una
  petición por imagen, horario, publicado unos 40 minutos después de su
  hora. Dos imágenes por hora, la visible y la infrarroja, 45 kB. Cada sitio
  es la visible en la medida en que el sol estaba alto al tomarse y la
  infrarroja en el resto. Las dos reglas se ajustaron contra la foto MODIS
  del mismo día en la franja que el satélite sobrevolaba a cada hora (24 de
  noviembre de 2026, 25 000 píxeles entre 45° N y 45° S): correlación 0,65
  con las dos imágenes, 0,53 solo con el infrarrojo.
- **Fusión con la foto del día** («La propia foto de ayer»). Ver arriba.
  Se eligió VIIRS de NOAA-20 y no la foto del velo porque no deja cuñas:
  0,2 % del trópico sin fotografiar (tres días medidos) frente al 12 %.

Lo que queda:

- ~~**Nubes de noche**~~: hechas en la 40.24, apagando las ciudades de debajo.
- **El borde de la mañana, en directo**: a medias desde la 40.38. Donde el sol
  aún no había salido cuando se compuso el fotograma solo hay infrarrojo, que
  no ve las nubes bajas. Lo que hacía escalón era otra cosa: medía el frío de
  las nubes con la misma vara en el trópico y en el mar del Norte, y daba casi
  el doble de nube en uno y la mitad en el otro. Ahora la vara va con la
  latitud. Quedan sin ver las nubes bajas del océano Austral (más de la cuarta
  parte de la nube que hay) y no hay de dónde sacarlas: probadas otras dos fuentes, no ayudan.
- ~~**Suelo frío como nube**, también en el infrarrojo~~: hecho en la 40.30.
- ~~**Sin polos en directo**. El mosaico acaba a 72,7° de latitud y el
  servicio solo responde de él hasta 60°~~: desde la 40.30, más allá hay la
  nube de la noche anterior, que ve el Aqua de la NASA. No es de la hora.
- **El velo salía de MODIS Terra**, con el relleno. Desde la 40.29 sale
  primero de NOAA-20, que no deja cuñas, porque Terra solo manda negro
  desde el 2 de diciembre de 2026. ~~La regla del velo estaba ajustada a ojo
  sobre MODIS y no se ha vuelto a ajustar: con ella, VIIRS da un 20 %
  menos de nube (24 % del globo frente a 30 %)~~: igualada en la 40.31.
- ~~**Costura de la foto del día**. Donde la foto se acaba se funde con el
  mapa a lo largo de 4°; el mar de la foto y el del mapa no son del mismo
  azul y el cambio se ve como una banda~~: hecho en la 40.31.
- ~~**La descarga no tiene prueba**~~: la tiene desde la 40.30, contra un
  servidor de verdad montado dentro de la prueba (`DownloadTest`).
- ~~**Resolución**. Los mapas son de 1024×512 y el disco se proyecta a 512
  píxeles para una pantalla donde el mundo mide de 767 a 1080. En las dos
  vistas polares el mapa se lee ya entre píxeles; en la de globo sigue
  leyéndose del píxel más cercano, porque allí se vuelve a proyectar a
  cada grado y medio de giro y leer entre píxeles cuesta siete veces más
  (7,0 ms frente a 1,0 por proyección, medido en esta máquina). Para más
  nitidez: proyectar a 768 en las vistas polares (+10 MB de memoria) y
  mapas de 2048×1024 (+1,5 MB de APK y unos 24 MB más de memoria); la foto
  del día tendría que pedirse entonces al mismo tamaño (unas cuatro veces
  más datos al día)~~: hecho en la 40.35 de otra
  manera, sin pagarlo al girar. La foto del día sigue a 1024×512.
- ~~**Auroras con Luna**~~: desde la 40.30, donde la foto no se puede leer se
  dibuja la que corresponde a la actividad magnética de esa hora.
- ~~**Crepúsculo sobre el casquete**~~: lo que la foto lea de más se limita,
  desde la 40.30, a lo que pudo haber con el índice de esa noche.

## El globo como una bola iluminada: lo hecho en la 40.20 y lo que queda

La pregunta fue por qué el globo de otro teléfono es bonito y este no. Porque
aquel es una bola con luz y este era un mapa con la noche puesta sobre la
mitad. Se eligieron tres cosas que acortan la distancia sin dibujar la Tierra
de otra manera: cada una es una imagen más sobre el disco, calculada una vez
para donde está el sol (`GlobeLight`).

Hecho en la 40.20:

- **Luz según la altura del sol**. El suelo y la nube conservan toda su luz
  bajo el sol y el 40 % en el terminador, con una curva que sube deprisa
  (71 % con el sol a 15°, 82 % a 30°): no la ley del coseno, que deja media
  Europa a oscuras un mediodía de invierno. Medido en el cristal, en las
  tres vistas: a 0,002–0,005 de la regla de media, 0,020 como mucho.
- **Aire en el borde**. Un azul (`#78B6FF`) que tapa hasta el 55 % justo en
  el borde iluminado, se adelgaza hacia dentro y llega un 3,5 % del radio
  hacia fuera; nada en el borde de noche. Medido: a 0,012 de la regla fuera
  del mundo y a dos tonos dentro, hasta el último píxel.
- **Nubes con la misma luz y con sombra**. La sombra es la propia nube en
  negro, al 45 %, corrida 0,012 radios en sentido contrario al sol: 76 km,
  unas diez veces lo real, como el relieve de un globo de escritorio.
  Medido con una nube sola sobre suelo gris en las tres vistas, a tres
  horas y con el sol fijado a los dos lados: el suelo oscurecido queda del
  lado contrario al sol, a menos de un píxel del eje, y conserva el 61 % de
  su luz bajo la nube más espesa (la regla dice 62 %).
- **La noche, como estaba**: ni un píxel distinto en el lado oscuro (de
  411 000 a 631 000 píxeles, según la vista), salvo el contorno.

Dos fallos que salieron al medir lo anterior, corregidos:

- **El mapa de la vista sur giraba al revés**, desde la 30.0. El disco de
  las dos vistas polares se pinta una vez y se gira; se giraba como el del
  norte en las dos. En la sur la noche, el marcador y las horas estaban en
  su sitio y debajo había la mitad equivocada del mundo, con un error del
  doble de la longitud del sol: solo acertaba con el sol sobre Greenwich o
  sobre el antimeridiano. A la una de la madrugada UTC, en una pantalla de
  1080, el suelo estaba a 202 píxeles de su sitio y las luces a 172; con el
  dedo, el mundo giraba al contrario. Ninguna prueba preguntaba dónde se
  dibuja un lugar del mapa: ahora lo pregunta una por capa (suelo, nube,
  mapa nocturno, luces) en las tres vistas (`PlacesOnTheGlassTest`).
- **La noche se adelgazaba en su propio borde**: la máscara de la noche se
  quedaba vacía fuera del disco y, al estirarla, el vacío entraba en los
  últimos siete píxeles del mundo, por donde asomaba el mapa de día.

Lo que queda:

- **Sin ver en un teléfono**. Ni el aspecto ni lo que cuesta por fotograma
  (tres imágenes más por cuadro, y 80 000 píxeles de cálculo cada vez que el
  sol cambia un cuarto de grado de latitud). Todo lo medido es sobre
  imágenes generadas en las pruebas.
- ~~**El brillo del sol en el mar**. El océano es el del mapa, mate~~: hecho
  en la 40.33.
- ~~**La sombra no es una proyección**: es un desplazamiento fijo en el plano
  de la pantalla. No se alarga con el sol bajo ni se acorta con el sol
  alto, y junto al borde del mundo debería encogerse con la curvatura~~: hecho
  en la 40.33.
- ~~**Las nubes siguen siendo planas**: tienen luz y sombra en el suelo, no
  volumen ni lado oscuro propio~~: hecho en la 40.33.
- ~~**El terminador no tiene color**. La penumbra va del 40 % de luz a la
  noche sin el rojo del crepúsculo, y el aire del borde es de un solo azul~~:
  hecho en la 40.33.
- **Con el zoom al máximo** la luz (una imagen de 128 píxeles de lado) y el
  aire (256) se estiran el doble; solo están medidos sin zoom.
- **El contorno**: un anillo de dos o tres píxeles donde el recorte
  suavizado del mundo mezcla la noche con lo que hay debajo. Ya estaba.
- **El velo de la Luna** sigue adelgazándose en el último píxel del borde,
  igual que hacía la noche; se dejó como estaba porque no tapa nada. (Desde la
  40.42 adelgaza además según baja la Luna, que es otra cosa.)

## Veintisiete cosas pedidas desde el teléfono: lo hecho en la 40.21 y lo que queda

Una lista de veinticinco, reloj por reloj, y dos más que llegaron mientras
se hacía. Cada una es un cambio con su prueba, y cada mecanismo nuevo se
rompió después a propósito para ver si alguna prueba lo notaba.

Hecho en la 40.21, el reloj de agujas:

- **La transición a la cuenta atrás y al cronómetro iba a tirones.** Durante
  los 700 ms del relevo cada esfera funde sus adornos a través de capas
  fuera de pantalla, y cada capa era del tamaño de la tarjeta entera: seis
  por fotograma, seis veces la vista. Ahora cada una se recorta a lo que se
  dibuja en ella y la que no tiene nada no se pide: dos capas que cubren
  0,14 de la vista en una esfera desnuda, cinco que cubren 0,32 en una con
  todo puesto. 1515 fotogramas dibujados de las dos maneras: 1327 iguales
  al píxel, el resto a 25 píxeles como mucho, en bordes de curvas.
- **El reloj de arena ya no está en el de agujas**, solo junto al de sol. Su
  widget y el aviso de una cuenta atrás en marcha abren allí la cuenta
  atrás.
- **El parpadeo al volver del tiempo**: un salto que cambia de página y de
  fila a la vez es un corte, no un deslizamiento con la tarjeta equivocada
  a la vista.

El reloj de sol:

- **La escritura de los días del mes es de cada esfera**, y bajo el de sol
  empieza en números romanos sin cambiar la de los otros dos.
- **El barómetro y el termómetro del pedestal vienen apagados.** Quien ya
  tocó el interruptor conserva su respuesta; quien no, los pierde.
- **La sombra en la mano es tan larga como la hace el sol.** Hacia dónde
  apunta ya salía de cómo se sostiene el teléfono; cuánto mide se tiraba.
  Un mediodía de San Juan en Madrid, en una tarjeta de 1000: 241 píxeles
  con el teléfono plano, 168 con la parte de arriba levantada 25° hacia el
  sol y 338 inclinado 25° al otro lado; menos de medio píxel con el estilo
  apuntando al sol. Sobre una mesa, los 171 de siempre.
- **Un cuerno de pastor da las horas**, y es la respuesta del reloj de sol
  a la pregunta de las campanadas: cuenta la hora en toques, el último más
  largo; la media es un toque una quinta más alto y cada cuarto, tantos
  cortos como cuartos. El mediodía dura 11,7 s donde la campana 17,6.
- **Girarlo con el dedo: no se hizo.** Lo pedido acabó siendo lo contrario
  («no se debería poder rotar»): el disco ya gira con la brújula, y un dedo
  no lo mueve.

El reloj de dígitos:

- **El bip del segundero** es una nota de monitor de cabecera: 110 ms a
  700 Hz, con entrada y salida lentas y una sola senoide (nada más llega a
  100 dB de la nota), a dos tercios de la altura del pitido de antes.
- **Los dos puntos, al respirar, se apagan del todo** y descansan a oscuras
  un sexto de cada respiración: 83, 167 y 333 ms según la velocidad.
- **Un pellizco a pantalla completa**: hacia fuera hasta el borde del
  cristal (a 13 píxeles en barras, de 6 a 18 en tipografía, al píxel en
  tarjetas y rodillos) y hacia dentro hasta seis décimas. En un teléfono
  tumbado gana entre un 4 y un 11 %; no había más margen que ese.
- **La cuenta atrás se fija con dos cuentas en el bisel**, la grande para
  los minutos y la pequeña para los segundos, y ya no hay agujas invisibles
  de las que tirar. En marcha, el mismo anillo es lo que queda.
- **El mes de detrás de los dígitos es una tabla de números**: sin lunas ni
  marcas del cielo, y con los días un tercio más grandes (el 8 mide 43
  píxeles donde medía 32).
- **Color y tipografía de los dígitos**: el del tema o uno de nueve, cada
  uno en dos tonos (lámpara sobre esfera oscura, tinta sobre clara), y diez
  familias del propio teléfono para el texto, las tarjetas y los rodillos.
  El peor contraste es el ámbar sobre marfil, 4,0 a 1.

El reloj del mundo:

- **La fecha a la que se gira el mundo va debajo de él**, como leyenda.
- **Los tirones al pasar de un día al siguiente**: el tiempo de ese día se
  pedía a los almacenes dentro del fotograma en que cambiaba el día. Un
  mundo que se está girando pregunta en otro hilo y sigue con lo que lleva
  hasta que llega la respuesta.
- **Toda la pantalla de esa esfera es de noche**: el planetario, las
  alarmas y los cronógrafos. En un teléfono en modo claro, sobre 255: la
  tarjeta del mundo 12, el planetario 17, las alarmas 19, los cronógrafos
  23; las alarmas del reloj de agujas en el mismo teléfono, 242.
- **El punto de donde estás se ve a través del mundo** cuando queda detrás,
  a un tercio de su fuerza y sin el destello; la vista lateral no tiene
  líneas horarias.
- **El cronómetro y la cuenta atrás son gráficos planos**, sin caja, corona
  ni pulsadores. Tres anillos, que son las tres agujas dobladas en barra
  (segundos fuera, minutos, horas), cortados en doce: una décima de segundo
  son 4,5 píxeles del exterior en una tarjeta de 1000. Una barra recta en
  escala logarítmica de un segundo a un día, 104 píxeles por cada diez
  veces, con las vueltas marcadas encima y la duración fijada de la cuenta
  atrás. Los dígitos en el centro, sobre nada. Dos signos bajo los anillos
  que dicen lo que harán ahora. La barra que se llenaba una vez por minuto,
  que fue la primera respuesta, desapareció: el anillo exterior es eso, seis
  veces más largo.
- **Modo escritorio**: con el teléfono tumbado, el mundo a la izquierda y
  el planetario a la derecha, media pantalla cada uno y al mismo radio. Un
  pellizco en cualquiera de los dos es el tamaño de ambos, entre el mundo
  con su anillo de horas (437,7 píxeles en una pantalla de 2673×1233) y lo
  más que cabe el planetario en su mitad (548,7; 567,2 sin la marca de la
  luna en el borde). Medido sobre la imagen, no preguntado: en seis filas
  del cristal, la cuerda del mundo y la del planetario difieren seis
  píxeles como mucho. El tamaño se guarda. Los botones y las barras del
  sistema se apartan y un toque junto al mundo los devuelve unos segundos
  (un toque: un dedo, quieto y breve; no un deslizamiento, ni un pellizco,
  ni un dedo sobre la marca de la luna).
  La fecha bajo el planetario y el anillo de horas ceden cuando no caben.

Los widgets:

- **De noche o de día, cada uno**, haga lo que haga el teléfono o la app.
  La tarjeta y lo escrito en ella se preguntan por separado: los dígitos
  son cian de noche y verde azulado de día (162 y 83 sobre 255) en tarjetas
  de 29 y 255. El del globo es siempre de noche.
- **Los dos puntos de los dígitos, quietos, parpadeando o respirando.** Una
  imagen enviada al lanzador no puede parpadear, así que la fila se dibuja
  con los puntos apagados, los puntos se entregan aparte y los muestra y
  oculta una pieza del propio lanzador: dos veces por segundo, o un segundo
  creciendo y otro apagándose. A la app no le cuesta nada.
- **Cada globo, su vista**: norte, sur o lateral, sin tocar la de la app.
  Tres en una pantalla son tres imágenes, a 30 000–43 000 píxeles unas de
  otras sobre 129 600.
- Lo que se le dice a un widget se va con él y no entra en las copias de
  seguridad.

Sonidos y alarmas:

- **Lobos, coyotes y un zorro rojo, grabados** (biblioteca de sonidos de
  Yellowstone, del Servicio de Parques Nacionales, que declara de dominio
  público todo lo que contiene): 18,6, 13,2 y 9,3 s, 272 kB entre los tres.
  «Lobo» en una alarma ya existente es ahora la grabación de la manada.
- **El bebé no estaba roto donde importaba**: la alarma siempre tocó la
  grabación; la lista donde se elige tocaba la imitación sintetizada. Ahora
  la lista toca lo que tocará la alarma.
- **Seis alarmas de ejemplo para quien abre la app por primera vez**, todas
  apagadas.

Fallos que salieron por el camino, corregidos:

- **Agujas fantasma tras una vuelta** en los cronógrafos con pantalla: los
  fantasmas de una vuelta se dibujaban como agujas en una esfera que nunca
  ha tenido ninguna. 13 026 píxeles en una esfera de agujas, ninguno ya en
  una de pantalla.
- **La noche se decía dos veces** a la pantalla del mundo y una de las dos
  no hacía nada: se midió quitándola y se quitó.
- **La capa del lector de la pantalla** era un cuadrado del ancho de la
  esfera; ahora es su cristal, exacto.
- **Tres copias de la cuenta del radio del mundo**: la que dibuja y la que
  informa preguntan ya al mismo sitio.

Roto a propósito: 389 roturas, una a una, sobre los mecanismos nuevos — 42
en las capas del relevo; 104 en el mundo, el reloj de sol, las tarjetas, el
cuerno, los dígitos y las alarmas de ejemplo; 92 en los cronógrafos; 16 en
las grabaciones; 9 en la sombra; 58 en los widgets y 68 en el modo
escritorio. 31 pasaron la primera vez sin que ninguna prueba lo notara.
Cada una tiene ahora su prueba y se volvió a romper para verla caer, salvo
dos que resultaron ser código que no hacía nada y se quitó (el envoltorio
de la noche y una guarda de la sombra). Una más se queda como equivalente:
en el toque junto al mundo hay dos guardas para lo mismo y cada una basta
sola. Lo que más se repitió: comprobaciones que no podían fallar — un
widget «de noche» por lo oscuro del conjunto, que es casi todo tarjeta, con
la tinta del teléfono encima; un tamaño que el mundo y el planetario se
preguntaban a sí mismos en vez de medirse en la imagen; una pregunta hecha
después de que tres pellizcos hubieran deshecho lo que se preguntaba.

Lo que queda:

- **Nada de esto se ha visto en un teléfono.** Todo lo medido es sobre
  imágenes y sonidos generados en las pruebas: las capas del relevo, la
  noche, el pellizco, las cuentas, el modo escritorio, los widgets en un
  lanzador de verdad.
- **Las grabaciones no las ha oído nadie.** El tramo de cada una se eligió
  midiendo (el más fuerte que es todo animal), no escuchando.
- **No hay puma**: la página del parque no tiene grabación.
- **Los puntos de un widget no van al segundo del reloj**: el lanzador
  empieza a alternarlos cuando recibe la imagen, no en el cambio de
  segundo.
- **Las demás opciones de un widget siguen siendo de su clase** (fondo,
  opacidad, mecanismo): solo son de cada uno la noche, la vista y los
  puntos.
- **El modo escritorio no tiene interruptor**: es lo que hace esa esfera
  tumbada. Y el planetario de al lado no puede desmontarse de un golpe,
  porque ahí no hay caja de herramientas para recomponerlo.
- **La hoja del día del reloj de dígitos** puede seguir listando sucesos
  del cielo aunque su mes ya no los marque.
- **«sans-serif-black»** es igual que la negrita en la máquina de pruebas;
  en un teléfono puede no serlo.

## Treinta y tantas cosas pedidas desde el teléfono: lo hecho en la 40.22 y lo que queda

La lista del 12 de diciembre, reloj por reloj. Cada cosa es un cambio con
su prueba escrita antes (fallando) y cada mecanismo nuevo se rompió después
a propósito, en una copia aparte, para ver si alguna prueba lo notaba.

Widgets y general:

- **Un widget abre siempre el reloj**, aunque la app se dejara en el
  calendario, las alarmas o la arena (seguido desde la pulsación misma en
  los cinco widgets de reloj). Los que piden su tarjeta —el tiempo, la
  cuenta atrás, el sistema solar— siguen yendo a ella.
- **Los ajustes son los del reloj que está en pantalla**, también el que
  presta un widget: su fila de esferas, sus filas y sus campanas.
- **Cada reloj tiene su propia brújula**: medido de cuatro maneras, la del
  solar no mueve el globo ni al revés.
- **Durante una llamada no suena nada del reloj** (horas, cuartos, cuerno,
  tic, bip, cuerda, agujas que caen). Una alarma no es el reloj hablando y
  suena siempre.
- **El widget de planetas puede mostrar solo el año**: una fila propia en
  su panel, «el sistema solar entero» o «solo el año, de cerca» (la órbita
  de la Tierra en el borde, con meses y días).
- **Las teclas de volumen se enseñan sin palabras** en los cronógrafos: las
  tres primeras veces que se llega a uno, un balancín de dos teclas medio
  fuera del borde derecho (donde está el de casi todos los teléfonos) se
  pulsa por turnos y al lado de cada tecla aparece su signo (▶❙❙; bandera
  de vuelta o flecha de puesta a cero). Cuatro segundos; nunca más cuando
  ya se han usado; no coge toques; en palabras solo para el lector de
  pantalla.
- **Los ajustes, reordenados**: la clase de reloj, debajo «Opciones
  avanzadas», luego las de todos los días y abajo, donde estaba, «Opciones
  demasiado avanzadas». Y en el globo, «Cómo se ve el mundo» en la primera
  pantalla, junto a esas dos, a un toque como en el panel del widget.
- **La tarjeta del tiempo entra animada**: la temperatura y las cuatro
  lecturas cuentan desde cero (como una aguja lanzada que se frena), las
  temperaturas del día siguiente suben desde el pie de su fila columna tras
  columna (1 − e^(−t/τ), τ = 180 ms: rápidas al salir y frenando al
  llegar; a un tercio del camino van por el 65–87 % de su altura), y la
  ficha sube sobre su horizonte o, de noche, recorre las fases desde la
  luna nueva anterior (buscada donde la fase es cero con pasos de Newton
  sobre la fase verdadera). Todo acaba exactamente en su valor.

El reloj de agujas:

- **La cuña del gimnasio** estaba bien: seguido desde su interruptor, a las
  nueve de un miércoles está de 17:00 a 18:00; un sábado no (es de lunes a
  viernes) y a las siete de la tarde ya se ha consumido porque la aguja la
  ha cruzado. Queda como prueba.
- **La misión antisueño de primer nivel** es de una cifra (hasta 7 + 2) y el
  teclado ya no tapa la casilla: se aparta lo que mide el teclado.
- **Tumbado es un reloj de mesilla**: sin botones ni barras, la esfera del
  tamaño que tiene de pie (567 px de radio en 1233); un toque donde no
  significa nada devuelve los botones un momento. Los cronógrafos piden
  vertical.
- **El tic que se salta**: no se puede medir aquí. Causa más probable: era
  un sonido más corto que un búfer del mezclador y empezaba en su primera
  muestra. Ahora empieza 20 ms dentro y dura lo que el bip, que nunca se
  ha oído saltar. Es una hipótesis, no una medida.
- **Entrar y salir de los cronógrafos es siempre un fundido** de 0,7 s, en
  las cuatro esferas y en los doce movimientos.

El reloj de sol:

- **El barómetro es de mercurio** (Torricelli, 1643), con sus tres
  correcciones de la guía de la OMM: dilatación del mercurio, de la escala
  de latón y la gravedad de la latitud. Y viene apagado de verdad: la
  pantalla de ajustes lo daba por pedido al abrirse.
- **En la placa solo las horas y el lema**: fuera la fecha y la latitud.
- **El mes en números romanos está en latín**: AVGVSTVS MMXXVI, días por sus
  planetas, calendas, nonas e idus.
- **El reloj de arena está a un deslizamiento a la derecha**, donde las
  otras esferas tienen las alarmas, y solo escucha al teléfono cuando se
  le mira.
- **Fijar la hora de una alarma** en el globo y en el reloj de sol presta
  una esfera de agujas sin segundero que aparece con un pequeño rebote:
  07:30 arrastrado un cuarto de vuelta es 07:45 en las dos.

El reloj de dígitos:

- **Volumen propio del bip y del tic**, con deslizadores en decibelios: el
  bip podía no sonar más alto porque su muestra era 0,08 de la escala.
- **Bip cada 1 a 10 segundos y doble bip** de monitor (180 ms entre notas).
- **Segundos a media altura**, de serie.
- **Negro puro con el tema de noche** (y con cualquiera oscuro de noche): el
  96,6 % de la pantalla a cero.
- **Solo los dos puntos de la hora palpitan**; los de la próxima alarma y
  los de otras ciudades, quietos y encendidos.
- **Rome y Comet, saneados**: los arcos dibujados como arcos (tangentes de
  círculo y asas de Bézier óptimas), separación mínima de 2,4 px entre
  segmentos a todo tamaño y peso, sin pliegues. Rome normal a 115 px: 6
  pares fundidos → 0; pesado: 16–18 → 0. Borde del suelo del Comet: 0,121
  → 0,036; peor faceta 1,322 → 0,037 px. Los dos puntos, de 0,151 a 0,084
  del dígito. El guion del 4 solo en el 4; para que el 0 no fuera un 8, el 0
  del Comet es de media altura, como en el Sharp EL-8 de ocho segmentos.
- **La cuenta atrás por cuentas es un deslizador**: se para en 00:00:00, sin
  campana ni rebote.

El reloj hemisférico:

- **Modo escritorio**: planetario a la izquierda y tierra a la derecha, sin
  fecha, sin calendario ni alarmas, y la tierra sin su esfera (518 px de
  radio donde eran 438).
- **Nubes**: el mosaico horario acaba a 73° y el globo llevaba un casquete
  despejado en cada polo; ahora la foto del día sigue donde los satélites
  horarios dejan de ver, fundida en los mismos 4°. Entre 74 y 80 °S: antes
  0, ahora 205,8 (lo mismo que la foto). Y los saltos al girar: cada hora y
  cada día se guardan hechos en memoria (con presupuesto) y se preparan en
  un hilo propio al abrir el globo; una nube nueva ya no tira el mundo
  entero (solo se repinta su disco, de ~+40 ms a ~+12 ms en las pruebas) y
  en las vistas desde los polos se pinta donde se busca y solo se copia;
  y el globo pregunta por cada hora, no una vez por segundo.
- **La fecha del cielo desde 2013 va en la tipografía del teléfono**
  (Roboto en la mayoría de Android), con cifras de ancho fijo y sin ceros
  delante: 2013 es el año en que los smartphones vendieron más que los
  demás teléfonos por primera vez (Gartner). De 1970 a 2012, segmentos.
- **Entrada con zoom**: al encenderse, el globo muestra su anillo y el sol
  0,9 s y se abre sobre ellos en 1,3 s; el calendario muestra el sistema
  solar entero 0,7 s y entra hasta el año en 1,5 s. Un dedo lo para.
- **Una vista desde encima de ti, quieta**: proyección ortográfica centrada
  en tu posición (ecuaciones de Snyder, ida y vuelta con error 4·10⁻¹²°),
  el norte arriba; el suelo se pinta una vez y no se mueve, la noche, la
  luz y el aire giran, y la marca del sol da la vuelta al mundo una vez al
  día. Sin posición, la vista de siempre, en la app y en los widgets.

Fallos que salieron por el camino, corregidos:

- **Dos pruebas de widgets dependían de la hora real** (fallaban ya en el
  commit de la 40.21 según la hora a la que se pasaran).
- **PitchBlackTest** fallaba a veces según el orden de las pruebas.

Lo que queda:

- **No hecho: la esfera Lumitime** (segmentos por barrido y la estrella
  psicodélica de segundero), **las tarjetas y rodillos «a lo Apple»** y **los
  cronógrafos de dígitos con forma de pera y botones grandes.** Los tres
  son trabajo grande de dibujo; el último tiene ya el plan (contorno
  polar de huevo r(θ) = E(θ)·(1 + k·abajo)/(1 + k), botones en los hombros
  a ±38°, la pista de cuentas siguiendo el contorno).
- **La neblina al entrar en el globo** no se ha podido reproducir aquí.
- **El hielo y el hielo marino son tan blancos como una nube en la foto del
  día**: más allá del mosaico horario, el casco antártico y el hielo marino
  entran como un velo suave donde acaban los satélites horarios.
- **De noche no se dibujan nubes**, tampoco las del infrarrojo horario, que
  sí las ve.
- **La pista de las teclas de volumen** está donde están en casi todos los
  teléfonos; Android no dice dónde están las de cada uno.
- **Nada de esto se ha visto en un teléfono.**

## Lo que faltaba de la lista: la 40.23

Las tres cosas grandes que la 40.22 dejó sin hacer. Igual que siempre: cada
una con su prueba escrita antes, y luego rota a propósito, pieza a pieza, en
una copia aparte; lo que ninguna prueba notaba se probó o se quitó.

Los cronógrafos del reloj de dígitos:

- **Tienen forma de pera**, ancha arriba, donde el pulgar busca los botones,
  y estrecha abajo, donde se cierra el puño. La curva es el huevo universal
  de Narushin, Romanov y Griffin (2021) en su forma piriforme, con la punta
  hacia abajo. Tal cual, la fórmula estrechada hacia la punta sale un 0,44 %
  más ancha de lo pedido y con lo más ancho más arriba, así que su anchura y
  su desplazamiento propios se resuelven por Newton en dos incógnitas hasta
  que lo más ancho de la curva es exactamente lo pedido y donde se pidió. El
  contorno son cúbicas con las tangentes de la curva (a 0,0003 px de ella a
  600 px de radio); dónde corta cada rumbo, una tabla y luego Newton (a una
  milmillonésima del radio). Tan ancha como la caja redonda (928 px contra
  929) y más alta (1005).
- **Botones grandes y holgados**: 0,40 del radio donde los pulsadores eran
  0,12 y 0,08, en los hombros, perpendiculares a la caja (la normal de la
  curva, a 0,58° del radio), saliendo de un collar más oscuro y con el
  extremo brillante; se hunden al pulsarlos y el de arranque se pone del
  color de la marcha. Uno pequeño entre ellos hace lo que hacía la corona.
  Junto a cada uno, impresos en la caja, los signos con los que se enseñan
  las teclas de volumen (▶❙❙, bandera y vuelta, o solo vuelta en la cuenta
  atrás, y el de recuperar). Debajo de la pantalla, los siete agujeros del
  zumbador.
- **Las cuentas de la cuenta atrás** ruedan por una pista paralela al borde
  (una curva paralela de verdad, no el borde encogido): a 55,83 px del borde
  en todo el contorno, con sus marcas y su tramo iluminado siguiéndola en
  los dos sentidos.

El reloj de dígitos tiene un quinto mecanismo, **el Lumitime de neón**, a
partir del reloj de Tamura de los setenta, que no tenía electrónica:

- **Dígitos de neón** detrás de una máscara: naranja, con su resplandor en
  el cristal ahumado y el centro más caliente (hacia el blanco de su propio
  brillo, para que de noche se atenúe como todo lo demás), y las barras
  apagadas apenas visibles.
- **Cambian por barrido**: el borde de un obturador da una vuelta alrededor
  del dígito, en el sentido de las agujas desde las doce, en 0,54 s; lo que
  ha pasado el borde es el número nuevo y lo que no, el viejo, así que una
  barra a medio cruzar está medio encendida.
- **Los segundos son una estrella**: dos ruedas de radios, 72 en un sentido
  y 66 en el otro, y la luz que pasa por las dos. Donde coinciden sus
  rendijas salen seis rayos que dan una vuelta por minuto (una punta a las
  doce en el minuto y a las tres en el cuarto) mientras las ruedas se
  arrastran a 0,25 y 0,27 grados por segundo, unas veintitrés veces más
  despacio. Cada rueda gira un número entero de sus rendijas en un minuto,
  así que cada minuto empieza exactamente donde acabó el anterior.
- El día de la semana es un número, como en los segmentos, porque una
  pantalla que enciende números no sabe escribir JUE. El color elegido para
  los dígitos sustituye al del neón.

**Las tarjetas y los rodillos**, a la altura del globo:

- **La hoja cae como una placa sobre un pivote**: por la conservación de la
  energía gira a √(2k(1 + c − cos θ)), integrado una vez numéricamente e
  invertido; está horizontal al 74,90 % de su caída (calculado aparte, por
  Simpson: 74,89 %), llega al tope al 64 % del cambio y rebota 8,7° y luego
  menos. **Gira en perspectiva** alrededor de la bisagra (estenopo a 3,2
  alturas: el borde libre un 12 % más ancho a 45°), **se oscurece** al
  apartarse de la luz (Lambert, luz de arriba y de delante) y **da sombra**
  a la mitad de detrás cuando se inclina y a la de abajo cuando baja. Debajo
  sigue el número viejo hasta que aterriza, como en una de paletas.
- **La tarjeta** está iluminada desde arriba, sobre su propia sombra, con la
  ranura oscura, el labio de la hoja de abajo y los ejes asomando por los
  lados. El día de la semana va en una igual.
- **El rodillo es un tambor**: cada fila del número está donde la pone un
  cilindro de 1,2 alturas de radio visto por un estenopo (una malla sobre
  el número plano), más corta y más oscura según se aparta (coseno); el
  papel, con su degradado calculado invirtiendo la proyección por Newton. La
  ventana tiene los labios en sombra y el reflejo de la luz en la parte de
  arriba del cristal. **Gira con un muelle amortiguado** (ζ = 0,65): se pasa
  un 6,8 % y vuelve. Cambios de 0,64 s y 0,52 s.
- Y **más estrecho** según se aparta, porque lo que está más lejos del ojo
  se ve más pequeño también de lado: la línea del medio de un cero a 18°
  mide 0,9861 de lo que medía de frente; el estenopo dice 0,9857.

Roto a propósito: 28 piezas de la pera, de las que cuatro no las notaba
ninguna prueba (el ajuste por Newton, el apotema, la inclinación de los
botones según la normal y la de los signos) y ahora sí. 25 del Lumitime:
tres eran equivalentes (pintar los radios del color de la esfera es lo
mismo que quitarlos; el tramo de un dígito es siempre uno; la proporción del
neón y la de los dígitos son las dos 0,55), una que no se veía se quitó (el
resplandor hacia abajo) y otra pedía prueba (el día de la semana en neón).
28 de las tarjetas y los rodillos, de las que tres no las notaba ninguna
prueba —la luz a lo largo de las dos mitades de la tarjeta, los labios de
la ventana del tambor (la prueba miraba fuera de la ventana, en la esquina
redondeada) y el estrechamiento— y ahora tienen la suya.

Fallos que salieron por el camino:

- **Los dos puntos de una alarma que se está fijando latían.** La fila de
  la próxima alarma estaba quieta desde la 40.22, pero al fijar una alarma
  girando los dígitos grandes esos dígitos son la alarma, y latían como la
  hora. Ahora laten las horas que pasan —la nuestra y la de cada ciudad del
  reloj mundial, que es la nuestra una zona más allá, como se pidió en el
  mismo mensaje— y se quedan quietos y encendidos los de una hora que no es
  ahora: la próxima alarma, la que se está fijando y la carita que está por
  una en la lista.
- Una prueba de los cronógrafos planos contaba como «barras apagadas» los
  bordes suavizados de los dígitos encendidos; ahora cuenta las barras.

Lo que queda:

- **La neblina al entrar en el globo**, por fin con una captura: cada
  píxel del globo exactamente como se dibuja, bajo blanco al 16 %. El
  amarillo del sol, 255 201 60, sale 255 210 91, que es eso y nada más; el
  espacio, 5 7 13, sale 45 47 52. Nada de lo que dibuja la aplicación es
  blanco sobre toda la pantalla, y dibujada aquí por todos los caminos por
  los que se llega a esa esfera (primera vez, desde los ajustes por los
  dos caminos) sale limpia. Lo que la quitaba en el teléfono era pasar al
  calendario y volver, y lo único que eso le hace a la ventana es
  devolverla al sistema para que la vuelva a colocar (la pantalla se
  mantiene encendida en el reloj y no en el calendario); tocar el globo lo
  vuelve a dibujar y no la quitaba. Así que lo más probable es una capa que
  deja el paso del sistema desde los ajustes a una pantalla reconstruida
  detrás de ellos, y ahora la pantalla devuelve ella misma su ventana al
  sistema dos veces al llegar, a los 0,8 s y a los 2,4 s. **No se ha visto
  funcionar en un teléfono**: si vuelve a salir, eso descarta esta causa.
- **El hielo y el hielo marino** entran como un velo donde acaban los
  satélites horarios; **de noche no se dibujan nubes**.
- **La pista de las teclas de volumen** está donde la tienen casi todos los
  teléfonos.
- **La estrella del Lumitime** pide treinta fotogramas por segundo mientras
  se ve (como los dos puntos que respiran); no se ha medido lo que cuesta de
  batería en un teléfono.
- **Nada de esto se ha visto en un teléfono.**

## Lo pedido en diciembre: la 40.24

Veintidós cosas pedidas en cuatro mensajes, y una revisión general al final.
Igual que siempre: cada una con su prueba escrita antes y luego rota a
propósito, pieza a pieza, en una copia aparte; lo que ninguna prueba notaba
se probó o se quitó.

**El solar de noche es un nocturlabio** — el instrumento con que se leía la
hora en las estrellas entre los siglos XIII y XVIII:

- **El cielo de verdad** alrededor del polo que está arriba: las 426
  estrellas del Bright Star Catalogue de Yale (Hoffleit y Warren, 1991) de
  magnitud 4,5 o más brillantes a menos de 55° del polo, más las débiles que
  dibujan la Osa Menor; llevadas a la fecha por su movimiento propio y la
  precesión IAU 2006 (Capitaine, Wallace y Chapront, 2003), giradas por el
  tiempo sidéreo de las IERS Conventions 2010, y dibujadas mirando al polo
  en proyección estereográfica, que conserva la forma de las figuras (el
  Carro, la Osa Menor, Casiopea, Cefeo; la Cruz y los Punteros en el sur).
  Mirando al norte el cielo gira al revés de las agujas; mirando al sur, a
  favor. Lo que está bajo el horizonte queda bajo un suelo.
- **Cada estrella del color de su temperatura**: su índice B−V a kelvin
  (Ballesteros, 2012), al color del cuerpo negro por el lugar de Planck
  (splines de Kim et al., 2002) y a sRGB (IEC 61966-2-1), pálido como se
  ve con los ojos hechos a la oscuridad; con un perfil gaussiano, no un
  disco.
- **El cielo más claro hacia el horizonte por su propia luz**: el
  resplandor del aire visto a través de más de sí mismo cuanto más bajo, y
  apagado por el aire de debajo (Krisciunas y Schaefer, 1991: B = X·10^
  (−0,4·0,172·(X−1)), X = (1 − 0,96 sen²Z)^−½), calculado píxel a píxel sin
  tomar un solo ángulo, en luz lineal y tramado por una matriz de Bayer de
  8×8 para que no salgan anillos.
- **El anillo de las horas girado para la fecha** de modo que el brazo,
  tendido por Dubhe (por Acrux en el sur), lee la hora del sol, la misma que
  da el cuadrante de día. Las horas grabadas a lo largo del anillo, como en
  los instrumentos, y encendidas según la noche de esa fecha: brillantes las
  de noche, tenues las del día, a medias las del crepúsculo. El brazo,
  remachado en el polo con un remache hueco que es el agujero de mira (la
  Polar dentro); su punta se detiene en las marcas, sin tapar el número que
  señala; su línea se interrumpe alrededor de cada estrella brillante que
  cruza (Dubhe y Merak).
- **Entra con el crepúsculo** (nada con el sol a −2°, todo a −10°, suave en
  medio), baja al 30 % con el modo noche como el resto, y también en el
  ecuador, donde el cuadrante horizontal no funciona.
- Medido: el tiempo sidéreo es el de SOFA (las propias pruebas de la IAU) a
  una billonésima de radián, y el de Meeus a 0,05″, que es lo que separa la
  fórmula de 1982 de la de 2006; θ Persei llevado a 2028 como Meeus, a
  0,07″ y 0,04″ (y a medio segundo de arco desde el catálogo, que redondea
  a eso); el Iluminante A de la CIE desde los splines a 0,0005; el Sol
  (B−V 0,653) a 5767 K frente a 5772; el anillo frente a la ascensión recta
  del Sol a 1,7 segundos; el cielo dibujado, 2,307 veces más luz a 10° que a
  70°, frente a 2,311 del modelo; el suelo sobre exactamente las estrellas
  bajo el horizonte (5 debajo y 207 encima comprobadas).
- Roto a propósito: 32 piezas; se escapó una, dibujar la noche de día (con
  opacidad cero no se ve, pero son 426 estrellas calculadas en cada
  fotograma), que ahora se cuenta.

**La exposición es un escenario.** Con el teléfono tumbado, la tarjeta del
reloj ya no se deja con el deslizamiento: el deslizamiento mueve cosas sobre
ella.

- **El analógico tiene tres posiciones**: el mes y la esfera; un
  deslizamiento a la izquierda expulsa el mes y centra la esfera; otro la
  lleva a la mitad izquierda y entran las alarmas por la derecha; a la
  derecha, al revés; más allá de los extremos, nada. Se queda donde se dejó.
- **El digital da la vuelta**: el reloj a pantalla completa, y un
  deslizamiento a cualquier lado trae la tarjeta del mes junto a las alarmas
  desde el lado del que viene el dedo; otro a cualquier lado devuelve el
  reloj.
- Sigue al dedo y se asienta una posición adelante o atrás como el
  paginador (lanzado o pasado de la mitad); arriba y abajo es de lo que se
  desplaza. Las alarmas son la propia tarjeta de alarmas, prestada al
  escenario y devuelta, así que hay una sola lista. Una hora fijada desde el
  escenario se fija donde está el reloj (en el digital, los dígitos vienen
  a pantalla) y el escenario vuelve a donde estaba.
- Recoge lo hecho antes en esta misma versión: **el mes junto a la esfera** (N4: mitad
  izquierda el mes, mitad derecha la esfera, la esfera igual de grande, 567,2
  px de radio en su mitad y en la pantalla entera) y **el mes junto a las
  alarmas** en la tarjeta de alarmas tumbada (D16), que sigue ahí cuando se
  llega a ella por otro camino. Los tres meses son la misma página, y el
  inicio de semana cambiado en uno cambia los otros dos.
- Roto a propósito: 29 piezas; cinco escapes, que eran pruebas flojas (un
  lanzamiento hacia atrás tras arrastrar al revés, un deslizamiento casi
  vertical sobre la esfera, toques enviados por la ventana y no directamente
  al contenedor, volver de la tarjeta de alarmas con su mes a la vista, el
  digital ignorando la posición del analógico) y ahora se notan.

**El globo:**

- **Las ciudades del reloj mundial** son un punto de su color donde están,
  con su sarta de cuentas hasta su hora en el borde (el meridiano de su zona,
  con horario de verano). Dónde está cada una sale de 518 zonas de la base
  de datos tz de la IANA (2026f).
- **Desde encima de ti se puede coger el sol y llevarlo**, y el reloj va con
  él: la hora que da ese rumbo, por el método de Brent, esperando en el
  punto donde da la vuelta en los trópicos (sección áurea); al soltarlo
  vuelve a ahora.
- **El escritorio pequeño** recupera el anillo de horas del globo y la fecha
  del planetario, desvaneciéndose al agrandarlo; en su tamaño máximo, abrir
  más el planetario lo lleva al calendario del año.
- **Nubes**: el corte del satélite del Índico a 66-70° N, la raya blanca del
  JPEG en cada borde y el brillo del sol en el mar a 93° E (Cox-Munk, mar a
  7 m/s) ya no cortan la nube: de 65-126 a 0-31 de salto. **De noche la nube
  apaga las ciudades** de debajo y sus cimas llevan la luz de la luna.

**El analógico:**

- **Segundero de calibre mecánico** (ocho golpes por segundo, 28 800 a la
  hora) como tercera forma junto al salto y el barrido.
- **Pintura luminiscente de noche**: tiras en las agujas y puntos en las
  horas, que se apagan como la pintura real (ley de potencias, no
  exponencial) vistos por la raíz cúbica de Stevens. **Tumbado, conserva
  sus candelas** al bajar el brillo de la pantalla (curva ajustada a las
  medidas DIN 67510-1 de Honeywell Lumilux SN-F25: 0,690, 0,350 y 0,050
  cd/m² a 5, 10 y 60 minutos), la esfera baja alrededor por debajo de un 10
  % de brillo y al 1 % solo queda la pintura; medido, el punto de las doce a
  0,344 cd/m² del 60 % al 0 % del deslizador.
- **El reflejo del cristal**: una cúpula con su borde redondeado, Fresnel
  por Schlick, que se mueve con la inclinación; **casi imperceptible**, con
  **dos fuentes**, el plafón de una habitación o un cielo cubierto CIE, y la
  intensidad del sensor de luz decidida por Bayes (dentro o fuera).

**El digital:**

- **La estrella del Lumitime** son sus dos discos, como en las fotos: 16
  lágrimas girando sobre una placa de 14; **rectas**, solo las largas llegan
  al centro iluminado, girando 30° en su último décimo (resuelto en forma
  cerrada para que el extremo caiga en la cuenta), y cuarenta agujeros en el
  disco con las horas encendidas por la lente que comparten.
- **Los rodillos** son una banda impresa sobre un rodillo detrás de una
  ventana cortada en cuadro, sin esquinas redondeadas; se ven el número
  anterior y el siguiente, la banda se estrecha al pasar por encima, con su
  sombra y su reflejo (Blinn-Phong).
- **El cronómetro digital**: su reflejo solo sobre la pantalla y plano, y
  las cuentas de la cuenta atrás en un anillo redondo y no en la pera.
- **La arena es color arena**: cuatro tonos de cuarzo tamizado, por granos.
- **Los dos puntos de la próxima alarma** no laten en ninguno de los seis
  estilos; los de las otras ciudades sí.
- **El solar no fija alarmas**, **el globo fija las horas con teclado** y
  **la cuenta atrás de cuentas pita** al pasar una hora.

**El lugar donde vives**, solo en el teléfono: cada posición que el teléfono
ya tiene, más las que piden otras aplicaciones mientras el reloj está
delante (el proveedor pasivo, sin radio nuestra), anotada con la hora, el
cargador, si lleva veinte minutos quieto y un resumen con sal de la red; se
agrupan en lugares (150 m más lo seguras que sean), cuentan las noches
dormidas allí (vida media de 30 días), la casa necesita tres noches y la
mitad más que la siguiente; distancias de Vincenty y centros sobre el
elipsoide WGS-84. Con una posición fresca en casa se usa el centro de la
casa, más seguro que cualquier posición. Nunca sale de la aplicación ni
entra en las copias de seguridad; un interruptor la apaga y la olvida. La
ubicación precisa se ofrece junto a la aproximada, nunca se exige; una
aproximada no puede de-ofuscarse promediando (Android desplaza la suya
despacio, con memoria), y no se ha prometido.

Roto a propósito, además de lo dicho: el escritorio 14 de 14; el mes junto
a las alarmas 21, tres pruebas reforzadas y un término que sobraba quitado;
el lugar donde vives 35, cuatro reforzadas; las lágrimas del Lumitime 16 de
16; el cronómetro digital 13, una reforzada; las candelas 23 de 23; los
rodillos 20, una reforzada; la arena 8, dos reforzadas; el reflejo de dos
fuentes 68, y una guarda que nada podía observar, quitada.

**La revisión general**, mirando el lote entero con ojos nuevos:

- **El reflejo plano del cronómetro digital se recalculaba en cada
  fotograma** con el teléfono en la mano (unos 30 000 téxeles y un mapa
  nuevo cada vez que la gravedad suavizada se movía): ahora, como el
  redondo, solo si la vertical gira un cuarto de grado o la luz cambia lo
  bastante para mover algún téxel medio nivel, con la pendiente de la luz
  exacta desde la curva del propio cristal.
- **El inicio de semana** cambiado en uno de los tres meses no cambiaba
  todos los demás.
- **La cabecera del mes mezclaba nombres enteros e iniciales** (SUNDAY
  MONDAY TUESDAY W THURSDAY) cuando no cabía uno solo; ahora una regla para
  la fila entera.
- **Una hora fijada desde el escenario** se fijaba con los dígitos fuera de
  pantalla y al terminar el paginador iba a la tarjeta de alarmas
  desmontando el escenario (encontrado al revisar D18; arreglado arriba).
- Arrays nuevos en cada fotograma en los rodillos y el reflejo, y dos
  notas que ya no describían lo que tenían debajo: quitados.
- **La prueba del pitido** fallaba solo en la suite completa (19 notas por
  18): buscaba el hilo del pulso por su nombre entre todos los del proceso
  y daba con uno que había dejado la pantalla de otra prueba. Ahora toma el
  más reciente vivo; el conjunto de clases que lo provocaba pasa.

Suite completa: 2073 pruebas, ninguna falla. Lint sin errores.

Lo que queda:

- **El nocturlabio cerca del ecuador** se lee por una estrella que a menudo
  está bajo el horizonte (el Carro, en Quito a las siete de la tarde de
  diciembre): la lectura es correcta y la estrella se ve tenue bajo el
  suelo, pero un nocturlabio de verdad no serviría allí.
- **La neblina** al entrar en el globo sigue sin verse en un teléfono.
- **Nada de esto se ha visto en un teléfono.**

## Lo pedido el 15 de diciembre: la 40.25

Ocho cosas pedidas desde el teléfono, casi todas del teléfono tumbado, y
dos más encontradas buscando lo mismo. Una verdad incómoda primero:
ninguna prueba giraba la pantalla. Todas tumbaban el teléfono cambiando el
ancho y el alto, nunca la rotación del dibujo, y por eso la gravedad iba de
lado en horizontal y ninguna revisión lo vio. Ahora hay pruebas que giran
la pantalla las cuatro maneras.

**La gravedad, con el teléfono tumbado** — "si inclino el móvil, se me van
a la derecha… se ha perdido la paridad gravitatoria". Los sensores dan sus
lecturas en los ejes del propio teléfono, gire como gire el dibujo; todo lo
que cae, fluye o gira las leía como los de la pantalla, cosa que solo es
cierta en vertical. Ahora se giran por la rotación de la pantalla (y la
matriz de rotación con `remapCoordinateSystem`, los mismos ejes): las
agujas caídas, el reflejo del cristal, las burbujas, la arena, el golpe que
tira las agujas y el empujón a las burbujas, y la brújula, cuyo rumbo es
ahora hacia donde apunta lo alto del dibujo. Si el teléfono está boca abajo
(para el reloj de arena) y si está quieto (para el lugar donde vives) siguen
siendo cosas del teléfono, no de la pantalla. Medido con el teléfono
inclinado 30° en las cuatro rotaciones: las agujas caen (1300, 2252) px/s²,
lo que corresponde, en todas; antes, tumbado, caían (−2600, 0), de lado. Un
golpe tumbado lanza las agujas hacia abajo de la pantalla (−28, 1162) px/s.
Roto a propósito: 12; se escapó una (los cuartos de vuelta intercambiados
de lado) porque todas las lecturas eran del teléfono derecho, sin
componente lateral, y por eso las pruebas lo inclinan ahora 30°.

**Medio centímetro de tarjeta asomando, y la raya en medio del globo** —
la misma causa. El escenario, el escritorio del globo y el mes junto a las
alarmas se colocaban en la primera maquetación tras girar, con la barra de
navegación aún ocupando su franja, y las mitades se daban en píxeles de ese
ancho. Al irse las barras la pantalla crecía la franja y nadie volvía a
colocar nada: la tarjeta mes|alarmas asomaba 144 px (48 dp, el medio
centímetro) por la derecha del digital, entre el cielo y el globo quedaban
145 px de fondo, y la esfera del analógico quedaba fuera de su mitad. Y dos
mitades de un ancho impar, redondeadas las dos hacia abajo, dejaban un
píxel suelto en medio. Ahora las mitades se miden a la mitad del ancho que
haya en cada pasada de maquetación (la de la izquierda el ancho entre dos
redondeado hacia abajo, la de la derecha el resto: se tocan y llegan a los
dos bordes), y el escenario se recoloca cada vez que cambia de tamaño.
Roto a propósito: 8 de 8.

**En el escenario, las alarmas solo se encienden y se apagan** — "esta
pantalla es solo para activar o desactivar alarmas, no para configurar".
Fuera, en el analógico y en el digital: el título, «mostrar alarmas en la
esfera» con su interruptor, la raya de debajo, el botón para añadir y el
hueco que se le guardaba al pie de la lista, el «toca + para añadir una»
del texto vacío y el «Añade una etiqueta…» de cada tarjeta sin etiqueta.
Tocar una tarjeta trae los botones (como cualquier toque en el escenario)
en vez de abrir el editor; mantenerla pulsada no la levanta para
reordenarla; un día del mes junto a las alarmas trae los botones en vez de
abrir un recordatorio. En su propia tarjeta, todo vuelve. Roto a propósito:
15; se escapó uno, un aviso de redibujar que nada podía notar (las
tarjetas se vuelven a vincular solas al pasar la lista de un sitio a
otro), quitado, y la prueba gira ahora el teléfono con la aplicación
abierta, que es como se monta de verdad el escenario.

**El mes, centrado** — "es necesario centrar el calendario, está alzado".
Se dibujaba desde arriba reservando seis filas de días las tuviera o no, en
una tarjeta que acababa lejos del borde de abajo: un mes de cinco filas
tenía una fila y pico de tarjeta vacía debajo. Los dos meses que solo
existen con el teléfono tumbado (junto a la esfera y junto a las alarmas)
tienen ahora la tarjeta tan lejos del borde de abajo como del de arriba, y
lo que hay en ella tan lejos de arriba hasta lo alto de las mayúsculas del
título como de lo más bajo de su última fila (el pie de los números, o las
lunitas debajo) hasta abajo, para las filas que tenga ese mes, medido sobre
la propia tipografía. Un mes de otro número de filas se desliza a su centro
mientras entra, sin saltar. Los días y las flechas se tocan donde se
dibujan. El mes de la tarjeta del calendario sigue como estaba. Medido en
píxeles, meses de cuatro, cinco y seis filas con lunas y sin ellas: 246/246,
175/175, 105/104, 231/232, 160/161 y 90/90 px por encima y por debajo.
Roto a propósito: 10; se escapó un cambio en la tarjeta de la vista del año
que nadie puede ver (la del mes se dibuja debajo, del mismo color), y se
quitó.

**Sin reloj digital bajo la esfera en la exposición** — al tirar las agujas
de un golpe junto al mes, la esfera ya no deletrea la hora debajo, donde no
hay sitio. De pie sí, como siempre; y la lectura de una hora que se está
fijando no cambia.

**El escenario suelto se asienta como un muelle** — "que una vez llegados a
un punto si sueltas ya vayan ellos solos a su posición animadamente y sin
saltos… si haces el swipe como un lanzamiento, abruptamente se posicionan".
Se llevaba a su sitio por una curva fija, en un tiempo calculado solo con
la distancia, arrancando a la velocidad de la curva fuera cual fuera la del
dedo: un toque suave soltado cerca del principio salía a 6,6 posiciones por
segundo con el dedo a 2,5. Ahora es un muelle críticamente amortiguado que
arranca donde se soltó y a la velocidad que llevaba, u(t) = (u₀ + (v₀ +
ωu₀)t)e^(−ωt); donde eso lo llevaría a pasarse, ω sube a |v₀/u₀|, que lo
deja en u₀e^(−ωt): sigue arrancando a v₀ y nunca se pasa. Y al empezar a
arrastrar ya no salta los 96 px de holgura que el dedo tiene que recorrer
antes de que el arrastre sea del escenario. Medido recorriendo la
animación a mano: toque suave 2,59 con el dedo a 2,50; lanzamiento fuerte
14,1 con el dedo a 15,0; nada pasado de su sitio. Roto a propósito: 9 de 9.

**El sensor de luz** — "lo podemos identificar, ¿verdad? Si tiene o no
tiene LDR y si da o no señal". El reflejo se ilumina con lo que lee el
sensor, y un sensor que está pero solo dice cero (tapado por una pantalla
puesta encima, o muerto) se leía como una habitación a oscuras: nunca
había reflejo. Ahora el sensor solo se cree si se le ha visto ver luz (10
lux o más) en los dos últimos días, cosa que uno que funciona hace a
diario; mientras tanto el cristal se ilumina como en un teléfono sin
sensor. Se anota cuándo vio luz por última vez (como mucho cada diez
minutos), así que se le cree desde la primera lectura al día siguiente, y
uno que deja de ver se suelta a los dos días. Bajo «Reflejo en el
cristal», una fila nueva dice en vivo si el teléfono tiene sensor de luz,
su nombre y fabricante, lo que lee y si se le cree. Roto a propósito: 12;
se escaparon tres por defectos de la prueba (el reloj de la prueba no
avanzaba entre lecturas, comparaba el texto con la misma función que lo
escribe, y no comprobaba que la fila no salga en el digital), corregidos.

**Dos liebres más**, buscando lo que se rompe al tumbar el teléfono:

- **Las burbujas del reloj mundial se salían de la pantalla.** Las
  aparcadas se colocan al elegir las ciudades, tocar la corona o recoger, y
  nunca más; con cuatro ciudades o más, la fila de debajo de la esfera,
  puesta en vertical, quedaba bajo el borde al tumbar el teléfono (y = 2157
  en una pantalla de 1233 de alto), para siempre; y una en vuelo chocaba
  con un borde que no había tocado. Ahora cada una conserva su centro en la
  misma proporción del ancho y del alto, y entera dentro. Roto a propósito:
  5 de 5.
- **Lo caído de la esfera quedaba fuera de la caja.** Las piezas se guardan
  en píxeles de la vista, y la esfera se dibuja en su centro tan grande como
  deja su lado corto: al girar cambian el centro y el tamaño, y las piezas
  se quedaban donde estaban, a 1,1–1,5 radios del centro y del tamaño de la
  esfera vieja. Ahora se llevan con la esfera, como ya se hacía al
  agrandarla con los dedos. Roto a propósito: 3; se escapó uno porque la
  prueba giraba sin cambiar el lado corto, y ahora lo cambia.

**Tres pruebas de los widgets solo pasaban de día.** Desde la 40.24 la
piedra del cuadrante queda bajo el cielo nocturno cuando el sol se pone,
diga lo que diga el widget, y esas pruebas fijaban el reloj a la hora a la
que se ejecutaban; la suite de la 40.24 pasó porque se ejecutó de día, la
primera de esta, a las seis de la tarde de diciembre, no. Lo que preguntan
es por los colores que se le piden a un widget, así que ahora se ejecutan a
mediodía. Y otras dos, más viejas, que se vieron fallar en la segunda
pasada de esta: el Lumitime sin su estrella espera al siguiente segundo del
reloj real, que a menos de un trigésimo de segundo de él es tan corto como
el fotograma de la estrella (una vez de cada treinta, más o menos), y la
del deslizamiento leía el reloj real dos veces queriendo el mismo
milisegundo. La primera pregunta lejos del cambio de segundo; la segunda
admite el milisegundo o dos entre sus lecturas.

Suite completa, sobre el código del APK: 2097 pruebas, ninguna falla (y
otra pasada igual antes del último cambio). Lint sin errores; de sus 113
avisos, los dos que tocaban código de esta versión (un `Gravity.RIGHT` y un
rectángulo nuevo en cada fotograma del mes) quitados.

Lo que queda:

- **Fijar una hora junto al mes.** Con el teléfono tumbado, al fijar la
  hora de una alarma girando la esfera (se llega desde la tarjeta de
  alarmas tumbada), la lectura «07:30» se dibuja sobre el pie de la esfera,
  encima del 6 y cortada por el aro (la esfera ocupa todo el alto y no hay
  sitio debajo), y el letrero «Fijar la hora ✓ ✗» se centra en la pantalla
  entera, pisando la esfera por arriba. Encontrado al mirarlo al cerrar,
  sin arreglar: hay que decidir dónde van letrero y lectura en cada una de
  las tres posiciones del escenario (en la del medio no queda una mitad
  libre). **Resuelto en la 40.38**: tumbado, los dos van al lado de la
  esfera, en el sitio de la lista.
- **Leer la rotación de la pantalla en cada lectura del sensor** cuesta una
  llamada al sistema en Android 10 o anterior; no está medido en un
  teléfono.
- **Un sensor de luz que, tapado, diga una cantidad fija de 10 lux o más**
  (la luz de fondo de una pantalla LCD que se cuele, por ejemplo) se
  creería; la fila nueva de los ajustes lo enseñaría.
- **La raya del escritorio del globo**: la causa encontrada (el hueco de la
  barra de navegación y el píxel de los anchos impares) da una raya del
  color de la tarjeta justo en medio; si en el teléfono sigue viéndose, era
  otra cosa.
- **El nocturlabio cerca del ecuador** y **la neblina** al entrar en el
  globo, como en la 40.24.
- **Nada de esto se ha visto en un teléfono.**

## Lo pedido el 17 de diciembre: la 40.26

"¿Sería posible lanzar la app cuando se detecte carga? … La idea es poner
el modo exposición, pero que solo ocurra (opcionalmente) en los horarios
del modo nocturno, y haciendo uso de la detección de domicilio. De esta
manera salta solo cuando te vas a la cama, y como dices no en el coche ni
cuando le pides al del bar que te lo cargue un rato."

**El reloj de mesilla al cargar.** Al ponerlo a cargar de noche, en casa,
con la pantalla apagada o bloqueada, el teléfono se enciende solo como el
reloj tumbado (el escenario con el mes y las alarmas en el analógico y el
digital, el escritorio en el globo), por encima del bloqueo, y sigue
encendido hasta que lo desenchufas.

- **Cómo se entera de que lo has enchufado.** Android no le dice a una app
  dormida que ha entrado un cargador: ese aviso dejó de llegar a las apps
  en segundo plano en Android 8, y lo que ofrece a cambio (un trabajo
  "mientras carga") espera a que la batería gane un uno por ciento y luego
  un cuarto de hora más. Así que mira: un vistazo cada dos minutos con el
  reloj que no despierta al teléfono, que con el teléfono dormido no cuesta
  nada y que Android entrega en cuanto algo lo despierta (y enchufarlo
  enciende la pantalla); y una ronda cada diez minutos que sí lo despierta,
  para los teléfonos cuya pantalla no se enciende al enchufar (con la
  pantalla siempre activa, por ejemplo), que el sueño profundo retiene y
  el propio cargador, al acabar con él, deja pasar. El vistazo es exacto
  y de los que Android deja pasar en reposo, que son los únicos que no
  raciona a las apps que no se han abierto hace poco. Fuera del horario
  nocturno, si se pide, una sola llamada al empezar la noche.
- **Una vez por enchufada.** Sale al enchufarlo, y solo si se enchufó con
  la vigilancia en marcha: un teléfono que ya cargaba cuando empezó la
  noche, o cuando encendiste el interruptor, no cuenta. Si lo quitas (atrás,
  inicio, otra app) no vuelve hasta que lo desenchufes y lo vuelvas a
  enchufar. Si lo apagas con el botón de encendido sigue siendo el reloj
  al volver a pulsarlo.
- **Nunca con el teléfono en la mano**, ni en una llamada ni con una alarma
  sonando: si lo enchufas mientras lo usas, espera mirando cada minuto y
  sale cuando lo bloqueas.
- **Solo en casa**: por la red de casa o por una posición de hace menos de
  veinte minutos. No saberlo no es estar en casa: en el coche (datos
  móviles) o en el bar (otra wifi) no sale. Aquí había un problema de
  verdad: desde segundo plano Android no dice a qué punto de acceso está
  conectado el teléfono (hace falta la ubicación con la app delante), y
  con la ubicación precisa permitida la red de casa se había aprendido
  justo por eso. Ahora, con la app delante y en la red de casa, se apunta
  al lado lo que esa red dice de sí misma (sus routers, sus servidores de
  nombres, quién da las direcciones y su dominio), que es lo que se puede
  leer desde detrás, en el mismo archivo que no se copia ni se envía. Y se
  lee la red del edificio aunque Android le esconda a una app en segundo
  plano cuál es la red en uso, y la del edificio y no la de un túnel (VPN)
  por encima de ella.
- **Sobre el bloqueo, solo para mirar.** Con un bloqueo de PIN, patrón o
  huella, tocar el reloj pide desbloquear (la pantalla de Android) y el
  toque no llega a nada: ni se apaga una alarma ni se pasa el mes. Ni se
  pregunta nada encima del bloqueo: ni permisos, ni la salida de una alarma
  que insiste, ni avisos de una vez. Un bloqueo que cualquiera desliza no
  deja fuera a nadie, y ahí el reloj se toca como siempre. Desbloqueado,
  todo funciona.
- **Se acaba** al desenchufar (lo oye el propio reloj, o lo descubre al
  volver si se desenchufó sin que nada escuchara), y al dejarlo por otra
  app. Al rehacerse la pantalla por los colores de la hora sigue siendo el
  reloj; restaurada desde las recientes después de acabado, no.
- **Ajustes.** «Reloj de mesilla al cargar», en General de la primera
  pantalla, apagado de serie. «Solo en horario nocturno» y «Solo en casa»,
  en las opciones avanzadas justo debajo del horario nocturno, encendidos de
  serie y atenuados mientras el interruptor está apagado. Necesita
  «Mostrar sobre otras apps» (Android 10 y posteriores no dejan que una app
  abra su pantalla desde detrás sin él): al encenderlo sin ese permiso se
  abre la pantalla de Android para darlo. La línea del interruptor dice qué
  espera: el permiso, un horario nocturno con horas, saber dónde vives, la
  red de tu casa; cuándo salió la última vez; o que lo intentó a tal hora y
  Android no le dejó abrirse, que es lo primero que hay que mirar si no
  sale.

Roto a propósito: la decisión 13 de 13; la casa desde detrás 16 de 16; la
vigilancia 21 de 21; la pantalla 30, de los que se escaparon cuatro: una
línea que fijaba la orientación dos veces (quitada), una prueba que soltaba
al oyente del cargador antes de destruir la pantalla (ahora la destruye
dormida, que es cuando importa), el tragarse el resto de un toque después
del primer dedo, que resultó ser lo que el propio marco de la ventana ya
hace (comprobado con un segundo dedo; quitado), y un salto a la tarjeta
del reloj que la pantalla nueva ya hacía (quitado, y la prueba de pedirlo
con la app abierta parte ahora de otra tarjeta); los ajustes 25, de los
que uno no compilaba (reescrito, atrapado), uno era equivalente (el orden
de dos ramas que no pueden darse a la vez), una lectura repetida de la
línea (quitada) y una prueba que no separaba las dos pantallas (separada).

**Dos cosas que pilló la suite completa**: las pruebas nuevas movían la
zona horaria a mano en vez de por `PhoneZone` (corregido), y el título en
inglés no cabía en su fila (ahora «Bedside clock on charge»). Y al medir
en español los títulos nuevos salieron **cinco títulos viejos cortados** con
puntos suspensivos: «Registrar como alarma del sistema» y «Alarma de
cuenta atrás persistente» perdían ocho letras, y otros tres dos. Ahora:
«Como alarma del sistema», «Cuenta atrás persistente», «Volumen
creciente», «Ver las barras apagadas» y «Pellizcar para escalar»; y la
prueba que mide las filas corre también en español.

Suite completa, sobre el código del APK: 2143 pruebas, ninguna falla. Lint
sin errores, y los mismos 113 avisos de antes: ninguno en código de esta
versión. APK 40.26 (versión 207), firmado con la misma clave.

Lo que queda:

- **Nada de esto se ha visto en un teléfono**, y la mitad de esta función
  es cómo se porta un teléfono de verdad. En particular el momento de
  enchufar: cuenta con que el teléfono encienda la pantalla al enchufarlo,
  que es lo normal; con la pantalla siempre activa algunos no lo hacen, y
  entonces sale con la ronda, hasta diez minutos después (o en cuanto el
  cargador saque al teléfono del sueño profundo).
- **Samsung puede dormir la app** («Aplicaciones en suspensión»): dormida,
  sus alarmas no llegan y no sale nada, y la línea de los ajustes no lo
  puede decir, porque solo sabe de las veces que lo intentó. Si no sale,
  lo primero es poner el reloj en «Aplicaciones que nunca entran en
  suspensión».
- **La casa por la red, con la ubicación precisa permitida**: el nombre de
  la red que se lee desde detrás se aprende la primera vez que se abre la
  app en casa con esta versión; hasta entonces «Solo en casa» solo
  reconoce la casa por una posición de hace minutos. Con el wifi apagado
  de noche no sabe dónde está y no sale.
- **Siempre tumbado**: un teléfono de pie en un soporte vería el reloj de
  lado.
- **La pantalla, encendida toda la noche** con el brillo del teléfono
  (automático o no) y la atenuación nocturna de la app si está puesta;
  nada más la baja.
- **Sobre el bloqueo se ven los nombres de las alarmas** en la mitad de las
  alarmas del escenario; solo se ven, no se tocan.
- **Batería**: desenchufado de noche, la ronda despierta al teléfono cada
  diez minutos hasta que entra en sueño profundo; el vistazo no cuesta
  nada mientras duerme.
- **Fijar una hora junto al mes**, de la 40.25: sigue esperando que elijas
  dónde van el letrero y la lectura. (Resuelto en la 40.38.)

## La navideña: la 40.27 (22 de diciembre)

El plan del propietario para el APK de Navidad, por este orden: "primero
los fallos (X8 y la búsqueda), luego X7 y X10, que son lo más pesado. Si
los tokens se acaban, lo que importa ya estará dentro." Cada pieza, con
sus pruebas escritas antes y saboteada en una copia gemela, en la rama
`claude/analog-clock-android-fhmquw`.

De antes de la pausa del 17 (ver la 40.26 y el resumen de entonces):
exposición sin nada al tocar, muelle más suave y a qué posición lleva
tumbar cada tarjeta (`OnItsSide`); reloj mundial del digital tumbado sin
descentrar y burbujas del analógico con golpe háptico (X4, X9);
hemisférico: escritorio desde el orrery, alarmas solo de pie, opción del
reloj mundial recuperada, meses y fondos (X5, X6).

Lo hecho después, con su sabotaje (casos, escapados):

- **X11 — la luminiscencia nocturna no salía** (eff6a78): la pintura trae
  su propia noche, sin depender del modo noche. Sabotaje repetido entero:
  17, 0.
- **X18 — el analógico tumbado perdía la luminiscencia** (62c9a46).
- **X19 — mes y alarmas de la exposición, de noche, oscuros** (120924e):
  dan tanta luz como la esfera de al lado, no más. 8, 0.
- **X14 — Rome Comet: el 4, el 6 y el 9** según la foto del tubo
  (815cefd). 5, 0.
- **X15 — deslizador amplio para lo que dura un parpadeo** (2861281). 5, 0.
- **X17 — «Test the bells» no sonaba** (a738f1c). 2, 0.
- **X13 — reloj mundial de las tarjetas**: cada hora centrada en sus
  tarjetas y cada nombre en su letra (8ff49b0). 5, 0.
- **X12 — las tarjetas del digital suenan al pasar** (3772045). El sonido
  sale del modelo de la hoja: una placa de Rayleigh–Ritz con polinomios de
  Legendre (sus modos libres dan los de Leissa), golpeada con contacto de
  Hertz; el golpe se oye cuando la hoja llega, medido sobre el dibujo
  (inicio a 430,6 ms con la hoja dibujada a 429,6). Interruptor y volumen
  propios en ajustes (solo con tarjetas). 28, 0; tres guardas de signo que
  ninguna prueba podía ver, quitadas.
- **X8 — solar en la mano: sombra estable y con peso, flecha rápida**
  (baebbe4). Filtro One-Euro sobre SO(3) (cuaterniones) y un muelle
  críticamente amortiguado con la rigidez de las agujas; la flecha lee el
  rumbo tal cual. Quieto, el temblor de la sombra baja de 1,03° a 0,17°; un
  cuarto de vuelta llega al 90 % en 1,1 s sin pasarse. 13, 3 (guardas
  muertas, quitadas). El "eje cambiado al arrancar" se atribuye a la
  brújula sin calibrar del teléfono: documentado, sin cambio.
- **X7 — solar tumbado: el mes junto a un reloj de pared** (1de8e6d).
  Desde la esfera o desde el mes, el mes a la izquierda y el reloj a la
  derecha, y el reloj el de pared sea cual sea el elegido (de pie vuelve
  el elegido); sin deslizar ni pellizcar (ni el del mes; sus flechas
  siguen pasándolo); sin botones ni barras, y de noche a oscuras como la
  exposición. El reloj de arena, en la tarjeta de las alarmas de las otras
  esferas, siempre de pie. Y en la brújula, la figura: la flecha es ahora
  tan larga como ancha (la de antes, casi equilátera, se leía a veces como
  "▼") y arriba del anillo está su sitio, su misma forma mayor y pálida,
  quieta; llevada allí se posa encima y las dos se ponen verdes. 24, 0
  (uno escapó al principio porque el pellizco de la prueba era más corto
  que el mínimo que Android lee, 27 mm; alargado, cazado).
- **X16 — ocho marcas en la esfera**: cancelado por el propietario.
- **Búsqueda de fallos (B-N2, B-N3)**: 11 160 combinaciones de un ajuste
  cada vez, sin una excepción; 56 pantallas miradas. Lo único visual
  fuera de sitio era lo del solar tumbado (X7). Tabla de los 169 ajustes en
  `docs/AJUSTES.md`; respuestas en `docs/PREGUNTAS.md`.
- **Una prueba con la expectativa vieja**: `WatchesStandUprightTest`
  esperaba que las alarmas del hemisférico se tumbaran, y desde X5 están
  de pie. Fallaba desde el 17; corregida.

**X10 — el futuro imaginado (FUTURO.md), revisado y sin implementar.** Es
un documento de diseño completo de otra sesión (`claude/zen-planck-yyw477`,
fe85c27), sin una línea de código: pasado el año 3000 el orrery se llena
de lo que se ha propuesto construir, trece fases que se desbloquean de una
en una por día y se acreditan sin fechas. Revisado: sus anclajes en el
código siguen valiendo tras la 40.27 y sus números cuadran (Mercurio
repartido en una esfera de 1 UA, 1,2 kg/m²; la luz que llega con un Sol
un 10 % más ligero, M⁶ = 53 %; el ápex solar en eclípticas, λ ≈ 280°,
β ≈ 53°; el anillo de la Tierra a 1,05 UA, 0,4055 del radio). Coste
estimado: entre 1 600 y 2 300 líneas con sus pruebas, en cinco pasos (el
esqueleto con las fases 1 y 2; Mercurio y el enjambre; el resto de fases;
pulso, burbuja y catálogo; capturas): de cuatro a seis bloques del tamaño
de X7, cada uno con su sabotaje. Y tiene cinco decisiones del propietario
por tomar (sección 6 del documento: si va activo por defecto, la luz de la
Tierra con el Sol aligerado, la sombra del espejo de Shkadov, el ritmo y
el catálogo). No cabía con cuidado antes del APK navideño; propuesto para
enero, empezando por el paso 1 cuando estén las decisiones.

Suite completa: 2225 pruebas, dos fallos. Uno, real, de X12: el título
en español «Tarjetas que suenan al pasar» no cabía en su fila (le faltaban
dos letras); queda «Tarjetas que suenan», y su prueba y las de las tarjetas
pasan. El otro, `BubblesOnTheStageTest`, la prueba que falla de vez en
cuando (B-N6); repetida, pasa. Lint sin errores y 114 avisos (113 en la
40.26): el nuevo es de X12, una lista pequeña creada al final del
fotograma en que empieza a girar una tarjeta, como mucho una vez por
segundo; se deja. APK 40.27 (versión 208), 7 318 155 bytes, md5
`8f22e4976b6c3d609217893274be5c20`, firmado con la misma clave de siempre
(CN=Weird Clock, O=EM-87), para que se instale encima.

Lo que queda, y lo que conviene saber:

- **La clave de firma está en este repositorio, que es público**, con su
  contraseña en el script de compilación (B-N5): hay que tratarla como
  comprometida. Este APK va firmado con ella, como los anteriores, para
  que se instale encima. Crear una clave nueva fuera del repo lleva un
  cuarto de hora, pero cambia la firma y obliga a desinstalar: no se ha
  hecho sin el visto bueno del propietario.
- **Nada de esto se ha visto en un teléfono.** En especial el sonido de
  las tarjetas (su volumen frente a los bips) y el reloj de pared tumbado.
- **El solar tumbado es siempre el reloj de pared**, se haya elegido el
  que se haya elegido, dibujado como si mirara al ecuador; la brújula no
  sale en él (un reloj de pared no se orienta girando el teléfono).
- **La letra N de la flecha se corta en los bordes** de la pantalla cuando
  el teléfono mira a 90° del meridiano: ya pasaba antes; no se ha tocado.
- **La Luna salta al soltarla** (B-N4): diagnosticado (el dedo se lee como
  longitud media y la Luna se dibuja en la verdadera; arreglo de unas
  veinte líneas invirtiendo la longitud por Newton), sin hacer.
- **Las cuentas del reloj mundial del globo** siguen el meridiano de la
  zona y no el de la ciudad (Sídney en verano, 14°): propuesta en B-N2,
  sin hacer.
- **El velo lunar "un poco fuerte"** (A2.6) y **la predescarga de los
  mapas del año pasado** (A2.7, entre 55 y 110 MB al año): respondidos con
  datos en B-N4, a la espera de decisión.
- **`BubblesOnTheStageTest` falla de vez en cuando** (B-N6).
- Siguen abiertos de antes: la neblina (A7/H11, sin reproducir), la
  elección A/B del rótulo de la hora de alarma (40.25) y la plantilla de
  primera instalación, que espera la copia de seguridad del propietario.
  (De esta lista se cerraron después la neblina, en la 40.37, y el rótulo, en la 40.38.)

## Lo pedido el 22 de diciembre: la 40.28

Después del APK navideño, el propietario: "Continua: el salto de la Luna
al soltarla (son unas 20 líneas); las cuentas del reloj mundial del
globo; el velo lunar, que ves algo fuerte; descargar por adelantado los
mapas del año pasado (entre 55 y 110 MB al año). Futuro.md". Cada pieza,
con sus pruebas escritas antes y saboteada en la copia gemela (casos,
escapados):

- **Y1 — la Luna ya no salta al soltarla** (7d8c49f). El giro del dedo se
  pasaba a tiempo como si la órbita fuera circular (longitud media),
  pero la Luna se dibuja en su longitud verdadera. Ahora se invierte la
  verdadera de las efemérides por Newton: el primer paso, con el
  movimiento medio; luego tres iteraciones con la pendiente medida a una
  hora a cada lado. En 60 fechas, cuartos de vuelta a pasos de 2° en los
  dos sentidos: antes, hasta 11,95° entre el dedo y la Luna; ahora, como
  mucho 0,0000016°. Medido por iteración: una deja 0,30°, dos 0,00011°,
  tres 0,0000015°. 6, 1: escapó "la pendiente medida a un día en vez de
  a una hora", que también converge en tres pasos; es un parámetro libre,
  no un error.
- **Y2 — las cuentas del reloj mundial del globo salen de cada ciudad**
  (97f3f26). Antes iban del centro al borde por el meridiano de la zona y
  se separaban de su punto (Sídney en verano, 14°). Ahora cada ciudad
  tiende sus cuentas desde su punto hasta su hora en el borde. Medido en
  Madrid, en invierno y en verano, y en Sídney desde el sur: las cuentas
  van por la recta del punto a su hora y por el camino viejo no queda
  ninguna; detrás del mundo, a menos de un tercio de su fuerza. 5, 0.
- **Y3 — el velo lunar, un tercio más suave** (2e09dca). La opacidad con
  luna llena baja de 38/255 a 26/255 (y las nubes siguen cuatro veces
  más claras que el suelo bajo ellas); el exponente 3 se queda, y con
  media luna ya casi no se ve. Elegido comparando las imágenes de la prueba, sin las capturas
  que se pidieron: si sigue fuerte, es un número (`Moonlight.MAX_ALPHA`).
- **Y4 — el año anterior de fotos del satélite, por adelantado y con
  wifi** (c8395b2). La semana se sigue bajando como siempre; con una red
  sin medir (wifi), además, el año anterior, 60 días en cada
  actualización, del más cercano al más lejano: el año entero (366 días)
  en seis vueltas. Con datos móviles, solo la semana. Lo que pasa del año
  se borra. Por día, el velo (MODIS) pesa unos 80 kB y la foto (NOAA-20)
  unos 150 kB: el año, unos 30 MB con el velo o las nubes en directo, o
  unos 55 MB con la foto; se baja solo el de la que esté elegida. (La
  cifra de 55 a 110 MB era una estimación con 0,15–0,3 MB por foto.) Los
  textos de ajustes lo dicen. 10, 0.
- **Y5 — el futuro imaginado (FUTURO.md)** (d8285d4). Pasado el año 3000,
  en el planetario, cada doscientos años es un tramo de una construcción
  imaginada del sistema solar, trece en total (hasta el 5600): el anillo
  orbital de la Tierra, cilindros de O'Neill en los puntos de Lagrange de
  la Luna, ciudades en las nubes de Venus, Marte templado, minas de
  helio-3 en los planetas exteriores, hábitats del cinturón, el parasol
  de Venus, Mercurio deshecho en un enjambre de Dyson, la Tierra
  alejada (su órbita a 0,4055 del radio), el Sol aligerado (un 8 % más
  pequeño y más naranja), el espejo de Shkadov, el motor de Caplan y las
  conchas del cerebro Matrioshka. Solo se construye lo que se alcanza: al
  dejar quieto el dial en el futuro, al final de lo construido o más
  allá, se construye la fase siguiente (la primera en el acto; entre una
  y la siguiente, veinte horas por lo menos) y el dial la lleva al final
  de su tramo, para verla acabada. Cada pieza nueva late hasta que se pregunta por ella; al
  tocarla, una burbuja de cuatro segundos dice qué es y quién la imaginó.
  Tocar la fecha en el futuro lleva al final del siguiente tramo ya
  construido, o construye uno, o dice "El futuro se construye de día en
  día". Ajustes avanzados: "Futuro imaginado" (activo) y "Volver a empezar
  el futuro" (pide confirmación). Medido: cada fase cambia de 86 a 19 076
  píxeles del dibujo; con el enjambre y las conchas, el Sol se separa del
  cielo de alrededor 108 y 107 en vez de 274. 20, 0 (al principio escapó
  el latido, que ninguna prueba miraba; con su prueba, cazado). Unas
  1 250 líneas con sus pruebas, por debajo de las 1 600–2 300 estimadas.
  Las cinco decisiones del documento se tomaron como él recomendaba:
  activo por defecto; el Sol aligerado se dibuja menor y más naranja,
  pero la Tierra no se oscurece (la opción a); sin sombra del espejo;
  una fase cada veinte horas, sin arranque rápido; y sin catálogo, solo
  la burbuja. Todas se pueden cambiar.

Suite completa: 2253 pruebas, ninguna falla (también pasó
`BubblesOnTheStageTest`, la que falla de vez en cuando). Lint sin
errores y 114 avisos, los mismos que en la 40.27. APK 40.28 (versión
209), 7 344 643 bytes, md5 `3e95fdb0b04f79e2b1d19b711a32b36c`, firmado
con la misma clave de siempre (CN=Weird Clock, O=EM-87), para que se
instale encima.

Lo que queda, y lo que conviene saber:

- **La clave de firma sigue en este repositorio, que es público** (B-N5):
  este APK va firmado con ella, como los anteriores. Crear otra fuera del
  repo espera el visto bueno del propietario.
- **Nada de esto se ha visto en un teléfono.** El futuro, solo en las
  imágenes de las pruebas; la descarga del año, sin red de verdad (las
  pruebas cuentan las peticiones y los días guardados).
- **La primera vez con wifi y el globo en pantalla** se bajan los 60 días
  más cercanos del año anterior: unos 5 MB con el velo, unos 9 MB con la
  foto. El año entero llega en seis actualizaciones.
- **Las cinco decisiones del futuro** se tomaron como recomendaba el
  documento, sin que el propietario las viera; cualquiera se cambia.
  ~~Como no hay catálogo, lo que el documento quería contar en él (que con
  el Sol aligerado a la Tierra le llega la mitad de la luz) no se cuenta
  en ninguna parte: la burbuja solo dice qué es y quién lo imaginó~~: hay
  catálogo desde la 40.34, y ahí se cuenta.
- **El velo lunar se eligió sin capturas.**
- **En la Luna, un sabotaje escapó**: la anchura con que se mide la
  pendiente es libre (de una hora a un día da lo mismo en tres pasos).
- Siguen abiertos de antes: la neblina (A7/H11, sin reproducir), la
  elección A/B del rótulo de la hora de alarma (40.25), la plantilla de
  primera instalación (espera la copia de seguridad del propietario), la
  letra N de la flecha del solar cortada en los bordes y el arranque con
  el eje cambiado (atribuido a la brújula del teléfono). Y el bloque de
  enero: la auditoría para Play (B-Enero), el módulo wear y la
  minificación.
  (De esta lista se cerraron después la neblina, en la 40.37, y el rótulo y la letra N, en la 40.38.)

## Lo que falló en el teléfono: la 40.29 (22 de diciembre)

Probada la 40.28 en su teléfono, el propietario: que se revise a fondo el
modo hemisférico; que no funcionan ni el reloj mundial ni FUTURO.md, que
debería ir "avanzando miles o cientos de años" y no con el reloj de
pared; que la app se cerró por primera vez y luego no abría (pantalla en
blanco) hasta bloquear el wifi y borrar la caché; que las nubes iban
cerrando un círculo alrededor del polo "a velocidad de vídeo", como si
descargara el historial; que con el wifi de vuelta no cargan; y que al ir
al futuro saltan nubes.

Lo primero fue un teléfono: un Android 11 emulado en esta máquina, sin
aceleración, entre diez y veinte veces más lento que uno de verdad. Todo
lo que sigue se ha visto ahí, además de en las pruebas.

- **La pantalla en blanco, reproducida** (b09a4a3, 9c9fabd). Con las
  fotografías de casi un año en la caché (274 días) y wifi, la 40.28 tuvo
  el primer fotograma parado 85 segundos en el teléfono emulado (89 s
  hasta enseñar algo); la 40.29, con los mismos datos, abre en 14 (media de
  cuatro veces), y la app no pasa de 100 MB.
  La causa: al abrir, y en el hilo que dibuja, se convertían en cielo
  todas las fotografías del teléfono, dos veces; y con el año entrando a
  foto por segundo, no se acababa nunca. Ahora todo eso va en otro hilo:
  el mundo sale al momento con su mapa (basto hasta que su proyección está
  lista) y el tiempo se pone encima cuando llega. Lo que se hace de cada
  hora se guarda en el disco: releerlo cuesta 4 ms donde hacerlo costaba
  51. No se puede asegurar que el cierre del teléfono fuera exactamente
  esto: por eso la app **apunta por qué se cierra** (`LastFall`; Ajustes →
  muy avanzados → "Por qué se cerró"), y si una vez no llega a abrir, la
  siguiente tira las fotografías ella sola.
- **El widget del globo, igual** (8d8ab7a): se pintaba en ese mismo hilo
  cada cinco minutos y al coger el teléfono. En el emulado, Android dio
  la app por muerta antes de que el widget tuviera nada. Ahora tiene su
  propio hilo.
- **Las nubes.** El satélite Terra, del que salía el velo, solo manda
  negro desde el 2 de diciembre; el velo sale ahora de NOAA-20, NOAA-21,
  Aqua y Terra, en ese orden. Un día sin foto en su semana no lleva
  ninguna: antes llevaba la más antigua del disco, que con el año
  bajando hacia atrás era una película del otoño cerrándose sobre el
  polo. Por delante de ahora las nubes se deshacen en seis horas: en el
  futuro no hay. Y las nubes en directo de Europa en diciembre a las once
  de la mañana eran una sexta parte de las que tiene la foto (11 de media
  sobre 255, contra 62): se
  daba por hecho que el satélite ya corregía la altura del sol y no lo
  hace (1c156cd). Ahora cada gris se lleva a lo que sería con el sol en lo
  alto (solución de dos corrientes) y se descuenta hacia dónde tira la luz
  una nube (Kokhanovsky). Contra la fotografía, en 106 000 sitios:
  concordancia de 0,69 a 0,79, y el error según la altura del sol, de 30 a
  6 (sobre 255). En Europa, de 0,55 a 0,73, y ahora se pasa un poco: 121
  de media donde la foto tiene 62.
- **El futuro va por siglos, no por días** (3c002cd). La fecha del
  planetario lleva una flecha a cada lado: tocada, salta al cambio del
  siglo siguiente; mantenida, corre cada vez más, y frena mientras algo se
  está construyendo para que se vea crecer. Desde el año 3000, una obra
  por siglo, trece. Al parar, el cielo dice en qué año está (la fecha,
  pasado el 3000, va en los signos de Yautja), qué es y quién la imaginó:
  "3112 · Orbital ring, imagined by Tsiolkovsky and Birch". El Sol lleva de
  vuelta a hoy. "Volver a empezar el
  futuro" hace que vuelva a contarlas todas.
- **El reloj mundial del globo** (b09a4a3, 23abfb7, 9df0196): cada ciudad
  dice su nombre en el idioma del teléfono, su hora (en 12 o 24 horas, como
  el resto de la app) y el día si es otro; tres ciudades para empezar en
  vez de UTC, y un buscador para elegir otra.
- **Las animaciones hechas a mano** (`HandClocked`). En el teléfono del
  propietario están apagadas las animaciones del sistema, y las cinco
  entradas hechas con el animador de Android se acababan en su primer
  fotograma: eso eran los "teletransportes". Van con el reloj del teléfono.
- **Las alarmas en el aro del globo** (4e2499c): una marca por cada hora
  que va a sonar en las veinticuatro siguientes al instante que enseña el
  mundo, y al momento de encenderla. Había una por alarma, la primera de
  sus horas, todos los días de la semana, y solo al volver a abrir la app.
- **Tres fallos de las propias alarmas**, encontrados al hacerlo: una alarma
  "Una vez" con varias horas se apagaba al sonar la primera; un
  recordatorio repetido que avisa con antelación, una vez que avisaba, no
  volvía a armarse hasta que se abría la app; y una alarma "Una vez" cuya
  hora pasó con el teléfono apagado se quedaba encendida sin que fuera a
  sonar nunca: vuelve a armarse para la próxima (a28355f).
- **Y lo menor**: el escritorio, con la fecha del cielo siempre fuera de su
  borde (230cac3); los puntos del widget de agujas, que no miraban el día de
  la semana, y la mañana libre, que seguía marcada (4e2499c); el sol y la
  luna de una tarjeta de alarma en dígitos, que son los del cielo
  (8ec0433); las filas que empezaban por "Apagado." estando encendidas
  (23abfb7); la primera pregunta, con sus respuestas separadas (8d8ab7a).

Y luego, una revisión que no depende de lo que a uno se le ocurra mirar.
Dos pruebas de usar y tirar (no van en la suite):

- **La app abierta contra la app recién abierta.** Se cambia un puñado de
  ajustes con la app abierta, como se hace (abrir Ajustes, volver), y se
  compara píxel a píxel con la app abierta de cero con esos mismos
  ajustes. En el globo, 195 estados que cubren todas las ternas de sus 31
  opciones (62 582), de pie y tumbado: 1 167 pantallazos. En los otros
  tres relojes, todas las parejas: 2 140.
- **Paseos al azar**: dieciséis gestos seguidos (tarjetas, giros del
  mundo, flechas, pellizcos, tumbar, dejarlo un rato, salir y volver) y la
  misma comparación al final. 342 paseos, 1 695 pantallazos.
- Y cada opción del menú de cada reloj, cambiada sola, a ver qué mueve.

Lo que encontraron, arreglado:

- **Tumbado, el mundo y el planetario dejaban de ser del mismo tamaño** al
  cambiar en los ajustes la vista, el aro o la luna, hasta reabrir la app
  (b69329b): 220 de 585 pantallazos distintos; ahora ninguno.
- **"Mostrar alarmas en la esfera"** está en los ajustes y en la tarjeta de
  las alarmas, y cambiado en un sitio el otro decía lo contrario
  (655e01c).
- **Opciones que no hacían nada donde salían**: los numerales "Ninguna" del
  calendario (se veía igual que "Arábiga"); en el globo, "Cómo se hacen
  las lecturas" y "Mostrar las barras apagadas"; en el globo y en el
  solar, "Día o mes primero". Fuera (655e01c, 0d53937).
- **Doce horas**: el reloj puesto a doce horas seguía escribiendo las
  alarmas y los recordatorios en veinticuatro (0d53937).
- **Las burbujas del reloj mundial del analógico**, amontonadas al poner el
  teléfono de pie viniendo de otra tarjeta (ff594ec).
- **El cronómetro se apunta en cada pulsación** y no solo al salir: si la
  app se cae, la carrera no se pierde (0d53937).
- **De noche, las obras del futuro** en Venus y en Marte y sus tintes se
  pintaban con el brillo del día (176fc1a). Esto lo encontró el sabotaje.
- Y nada retenido en memoria: abierta y cerrada cuarenta veces, no queda
  ninguna de sus pantallas.

Y lo último, mirando con el perfilador de Android en qué se iba el tiempo
al abrir, porque en una de las veces Android dio la app por colgada:

- **Al abrir, el globo se pinta primero basto y luego fino, y el fino
  tardaba más de cinco segundos** en el teléfono emulado, que es lo que
  Android aguanta (ef7cacf). A cada punto de cada imagen se le preguntaba el
  ancho del mapa, y la noche, la luna y el aire se calculaban por latitud y
  longitud. Ahora son un producto; punto por punto, lo mismo que antes.
  Abrir pasa de 17,4 s a 14,0 de media allí. Desde "Sobre ti", además, esas
  imágenes se rehacen en cada fotograma mientras se gira. En un teléfono de
  verdad serán décimas: no explica el cierre de su teléfono.
- **Tocar el cronómetro o la cuenta atrás desde el globo congelaba la app**
  (74ade27), desde la 40.22: 22 segundos y 12 en el teléfono emulado; en uno
  de verdad, calculo que entre medio segundo y dos, cada vez. Sin medir en
  ninguno. El fundido empieza por una foto de la
  tarjeta que se va, y esa foto se pintaba con el procesador en el hilo que
  dibuja; con el globo son una docena de capas a pantalla completa. Ahora se
  anota lo que hay que dibujar y lo pinta la gráfica: 1,1 s y 0,6 allí, y es
  la misma tarjeta punto por punto en las esferas de agujas, dígitos y
  globo. Al volver, el globo se ponía de golpe las nubes, las luces y la
  noche que le hubieran llegado mientras tanto: ese pintado se reparte ahora
  entre los núcleos del teléfono, y también cada paso al girar el mundo en
  la vista lateral.
- **La cuenta atrás en pausa volvía como 05:00** (c203d82) al salir de los
  ajustes con otro reloj, o al reabrir la app. Se guarda en cada pulsación,
  como el cronómetro.
- **El teléfono apagado con una cuenta atrás en marcha**: al volver, la app,
  el azulejo y el widget le daban de más todo lo que el teléfono llevara
  encendido antes, horas o días. Vuelve parada, con su duración. Y el
  cronómetro se paraba si se cambiaba la hora del teléfono: creía que era un
  reinicio. Ahora los dos cuentan los encendidos con el contador de Android.
  Visto reiniciando el teléfono emulado: 25:00 y 00:20, parados los dos.
- **La copia de seguridad se llevaba el cronómetro** a otro teléfono. Ya no.
- Y medido el parón de cada puerta del globo en el teléfono emulado
  (calendario, alarmas, los dos relojes, girar el tiempo, ajustes, tumbar y
  poner de pie): todas por debajo de un segundo menos abrir, entrar en los
  ajustes (2,8 s) y tumbar (3 a 5 s, casi todo del sistema recolocándose).

277 roturas a propósito en total. A la primera escaparon 43; cada una
tiene ya su prueba, o se quitó el código que no servía para nada.

Suite completa sobre el código final: 2378 pruebas, ninguna falla. Lint sin
errores y 113 avisos (uno menos que en la 40.28). APK 40.29 (versión 210),
7 378 807 bytes, md5 `f9445b7a26814af0b97c8282a0f819b2`, firmado con la
misma clave de siempre (CN=Weird Clock, O=EM-87), para que se instale
encima.

Lo que queda, y lo que conviene saber:

- **No se sabe qué cerró la app en el teléfono del propietario.** Lo
  reproducido (el primer fotograma parado minuto y medio) da una pantalla
  en blanco y un cierre de Android, y encaja con lo que contó, pero no se
  ha visto su error. Si vuelve a pasar, está escrito en Ajustes → muy
  avanzados → "Por qué se cerró", y se puede compartir.
- **Nada de esto se ha visto en su teléfono.** En el emulado, casi todo;
  los arreglos de la revisión de arriba, solo en las pruebas.
- **La clave de firma sigue en este repositorio, que es público** (B-N5).
- ~~**Las nubes en directo, de noche**, no ven las bajas, y un suelo helado
  puede pasar por nube~~: el suelo, hecho en la 40.30; las bajas, medidas
  allí, y no era para tanto. ~~El widget del globo no lleva nubes~~: desde la
  40.33, sí.
- ~~**En el planetario**, una obra sin contar late, y mientras late se
  dibuja sin parar. Y los cometas, justo en el perihelio, quedan detrás
  del disco del Sol: se ve la cola y no la cabeza~~: las dos cosas, hechas en
  la 40.31.
- ~~**Abrir se puede acortar más.** De lo que queda, cerca de la mitad es
  crear las tarjetas del calendario y de las alarmas, que al abrir no se
  ven, y arrancar la tarjeta gráfica, que es de Android. Lo primero se
  podría dejar para después del primer fotograma~~: hecho en la 40.31. Lo
  segundo sigue siendo de Android.
- **En el globo, los temas claros** (Daylight, Classic ivory) no cambian
  nada: es siempre de noche, como se pidió.
- `BubblesOnTheStageTest` falla de vez en cuando con la máquina cargada, y
  repetida pasa.
- Siguen abiertos de antes: la neblina (A7/H11, sin reproducir), la
  elección A/B del rótulo de la hora de alarma (40.25), la plantilla de
  primera instalación (espera la copia de seguridad del propietario), la
  letra N de la flecha del solar cortada en los bordes y el arranque con
  el eje cambiado. Y el bloque de enero: la auditoría para Play (B-Enero),
  el módulo wear y la minificación.
  (De esta lista se cerraron después la neblina, en la 40.37, y el rótulo y la letra N, en la 40.38.)

## Probada en su teléfono: la 40.29 es la navideña (22 de diciembre)

El propietario se queda con ella para Navidad. Vio cuatro cosas pequeñas,
para después; miradas sin tocar el código de la versión:

- **Digital en exposición: el reloj ya no se agranda con dos dedos.** Desde
  la 40.27 (5710749): al quitar el toque que sacaba los botones, nadie se
  queda con el primer dedo y el segundo no llega nunca. Comprobado con dos
  dedos sobre la pantalla entera: de 1,0 a 1,0. La prueba que había
  (`BedsidePinchTest`) le daba los dedos al reloj en la mano, no a la
  pantalla, y por eso pasaba. Es una línea en
  `DigitalClockView.onTouchEvent`, quedarse el dedo cuando está a pantalla
  completa: probada en una copia, de 1,0 a 0,6 y vuelta, con las pruebas del
  escenario pasando.
- **Digital en exposición: la tarjeta calendario|alarmas se apaga más que el
  reloj.** De noche y con el teléfono en modo claro, el mes se queda en una
  hoja gris (76 sobre 255) con la tinta oscura encima, mientras los dígitos
  son tinta de 54 sobre negro y las alarmas de al lado sí se vuelven del
  revés. Es lo que X19 arregló en el analógico. En modo oscuro, sin medir.
- **Analógico en exposición: las burbujas del reloj mundial aparecen para
  irse** al pasar de reloj|alarmas a calendario|reloj. Leído, sin medir:
  suben en cuanto el escenario se para en el centro, y el centro está de
  camino entre los dos lados. Que esperen a que lleve un rato quieto.
- **El planetario se ve muy oscuro.** De día sus órbitas ya van a entre 21 y
  38 sobre 255, con el fondo a 7 (medido en el teléfono emulado). De 22 a 7
  todo baja al 30 % menos el mapa del mundo, que no baja: al lado, las
  órbitas quedan casi en nada.

Tres de las cuatro son del modo exposición, que hoy es un caso aparte en cada
esfera. Convendría que fuera una sola cosa antes de añadirle nada (lo es desde
la 40.31).

## Las cuatro tonterías, las nubes y las auroras: la 40.30 (23 de diciembre)

La navideña sigue siendo la 40.29. Esta es para después: primero las cuatro
cosas pequeñas de arriba y luego, como se pidió, las nubes y las auroras del
globo.

**Las cuatro tonterías** (9c96289), todas del modo exposición o de al lado:

- **El reloj digital vuelve a cambiar de tamaño con dos dedos.**
- **La tarjeta calendario|alarmas del digital** no se apaga más que los
  dígitos. El mes se bajaba dos veces por la noche.
- **Las burbujas del reloj mundial** esperan segundo y medio junto a la
  esfera sola antes de subir, así que pasar de largo no saca ninguna; y
  pilladas a medio entrar vuelven por donde venían.
- **El planetario** ya no baja de noche más que el mundo que tiene al lado,
  y sus órbitas se distinguen.
- Y tres más que estaban al lado: la noche que llega con el teléfono tumbado
  dejaba las alarmas con la tinta del día, el reloj tumbado que se abría
  desde un widget recuperaba el engranaje y los botones, y el aviso de las
  teclas de volumen era lo único encendido en un reloj atenuado.

**Las nubes:**

- **Hay nubes sobre el polo donde no llega el sol** (39dba9b). La foto diaria
  se hace con luz, y en diciembre no hay ninguna al norte de 56°: visto desde
  el norte, un disco despejado hasta más de medio camino del borde, y de 68°
  en adelante también en las nubes en directo. El Aqua de la NASA ve los
  mismos sitios de noche y dice a qué altura está la cima de cada nube, o que
  no la hay. La foto le da paso a lo largo de sus ocho últimos grados. Al
  norte de 60°, de 0 a 20 sobre 255 de nube media; el mayor salto entre dos
  paralelos baja de 22 a 8. Son 60 kB al día y solo en los meses de noche.
- **El suelo helado no es nube** (3f29d09). De noche el directo ve frío, y el
  cielo despejado se tomaba de lo más templado de cada paralelo: en invierno,
  en el de Irkutsk, el Pacífico. Toda Siberia, Mongolia y el Tíbet estaban
  cada noche bajo una nube que no existía, con sus ciudades apagadas. La app
  lleva ahora doce mapas de lo frío que está el suelo de noche en cada mes
  (39 kB, medias de la NASA de 2021 a 2025). Donde el Aqua dice que estaba
  despejado, la nube de la noche del 22 de diciembre baja de 75 a 0,3 sobre
  255, y la nube alta se queda igual (129 y 125). En noches de enero, abril,
  julio y octubre: de 92, 30, 6 y 10 a 4, 3, 1 y 1.
- **Las nubes bajas, de noche, no se pierden más que de día.** Era lo que
  se creía (40.29) y no es así: medidas contra el Aqua, a uno o dos
  kilómetros de altura quedan en 11 sobre 255 con la regla de noche y en 11
  con la de día. El canal de 3,9 micras solo añadía de 3 a 9 grises sobre
  ellas, y no se ha usado.

**Las auroras** (29aebe6). Hasta ahora se veía la de la última foto que tuviera
el teléfono, puesta en cualquier fecha a la que se girase el mundo, un año
atrás o un año adelante; tapada por las nubes; y ninguna con la Luna alta, una
semana o más de cada mes.

- **Cada noche lleva la suya.** Donde hay foto que se pueda leer, la foto, con
  sus arcos. Donde no, la que corresponde al índice Kp de esa hora: el óvalo
  de Starkov, en coordenadas magnéticas de 2027, con el brillo que tienen 62
  noches fotografiadas de 2026. Cae a menos de 2° de las fotos y a 2,6° como
  mucho de la previsión de la NOAA.
- **El índice** es el de la NOAA para la última semana, ahora y los tres días
  siguientes, y el del GFZ de Potsdam para el año que hay detrás. Unos
  kilobytes a la hora, y solo con el tiempo encendido. En los ajustes, la
  línea de las luces dice cuánto es ahora y hasta cuánto llegará.
- **Una tormenta que empieza hoy** se ve hoy, encima de la foto tranquila de
  anoche. Y pasados los tres días de previsión no hay aurora, como no hay
  nubes.
- **Va por encima de las nubes** y es solo luz: está a cien kilómetros de
  altura y ellas a diez.
- **La mejor tormenta de 2026 se tapaba a sí misma.** La del 20 de enero bajó
  hasta los 45°, y el fondo oscuro contra el que se mide se tomaba hasta los
  50°. Se pintaba el 17 % de ella y ahora el 90 %.
- **El anillo de bloques a 78° N**, que es el sol colándose en el
  instrumento, se queda en lo que pudo haber con el índice de esa noche: en
  la noche tranquila del 8 de diciembre, del 37 % pintado al 0,4 %.

**Y de paso:**

- **Las descargas tienen prueba** (94c2c03): los cuatro sitios donde la app abre
  una conexión, contra un servidor montado en la propia prueba. No apareció
  ningún fallo.
- **Mirada en un Android emulado**, instalada encima de la 40.29 con su año de
  fotos: abre, baja el índice de un año entero (3 kB), dibuja las nubes de la
  hora y la aurora de ahora. Ahí salieron dos cosas que ninguna prueba decía:
  - **Calcular la aurora era dos tercios del trabajo de cada fotograma al
    girar el mundo** (e923b4f, 342b2fa): se hacía para los dos polos aunque
    solo se vea uno, y con una potencia por cada sitio. Cada paso cuesta ahora
    un tercio, de 1,05 a 0,38 ms en esta máquina, y la imagen es la misma a
    medio gris.
  - **Lo que comprime cada hora de nubes no se cerraba** (48e25a5): un cuarto
    de megabyte por hora fuera de la cuenta, hasta que pasara el recolector.
- **Los textos largos de los ajustes ya no se cortan** (5b3ea5a). La app
  enseñaba 16 líneas de cada fila y se comía el resto sin avisar. La de las
  luces, con todo descargado, necesitaba 26, y la última es la que dice cuánta
  aurora habrá. Los textos son más cortos, y el tope se ha quitado: con la
  letra grande de Android también se cortaban otros.

202 roturas a propósito en total. A la primera escaparon 31; cada una tiene ya
su prueba, o se quitó el código que no servía para nada.

Suite completa sobre el código final: 2455 pruebas, ninguna falla. Lint sin
errores y con los mismos 113 avisos. APK 40.30 (versión 211), 7 450 180 bytes,
md5 `2fb8dad344d62faf38d0d35b09d087c3`, firmado con la misma clave de siempre
(CN=Weird Clock, O=EM-87), para que se instale encima.

Lo que queda, y lo que conviene saber:

- **La aurora calculada no es la de esa noche.** Dice dónde está y cuánto brilla
  en una noche corriente de esa actividad; los arcos y los pliegues solo salen
  en la foto. El índice es uno para todo el planeta cada tres horas, y a tres
  días vista es una previsión: puede no cumplirse.
- **El Aqua se acaba.** La NASA espera despedirlo en el otoño de 2027. Ese día
  el polo de invierno vuelve a quedarse sin nubes, salvo que haya relevo: la
  altura que publican los satélites nuevos llama nube a 97 partes de cada 100
  del hielo.
- **Las nubes de la noche polar son de anoche**, no de la hora, aunque se elija
  el directo.
- ~~**Con la clase «La propia foto de ayer»** el cielo del polo sigue vacío en
  invierno: allí la foto se acaba y sigue el mapa~~: hecho en la 40.31.
- **En una ola de frío** el suelo desnudo puede pasar por nube fina: se compara
  con lo normal del mes, no con el día.
- ~~**El widget del globo sigue sin nubes, y es una decisión del propietario.**
  Dibujarlas ya sería barato; bajarlas no: el widget tendría que pedirlas por su
  cuenta aunque la app no se abra, 1 MB al día en directo o de 80 a 200 kB con
  la foto diaria~~: decidido que sí, con la foto diaria y un interruptor, y hecho
  en la 40.33.
- **Nada de esto se ha visto en su teléfono.** En el emulado y en las pruebas.
- Siguen abiertos de antes los de la lista de la 40.29: la clave de firma en
  este repositorio, que es público; la neblina (A7/H11, sin reproducir), la
  elección A/B del rótulo de la hora de alarma, la plantilla de primera
  instalación, la letra N de la flecha del solar, y el bloque de enero.
  (De esta lista se cerraron después la neblina, en la 40.37, y el rótulo y la letra N, en la 40.38.)

## Un solo modo exposición, y lo que quedaba a medias: la 40.31 (23 de diciembre)

La primera de cinco entregas. El propietario dio por buena la navideña (la
40.29) y pasó una lista; el plan, aprobado con luz verde: esta, la
luminiscencia (40.32), la luz del globo (40.33), el planetario (40.34) y la
nitidez de los mapas (40.35).

**Por dentro:**

- **Un modo exposición para todos los relojes** (1b82c12). Eran cuatro: el del
  analógico, el del digital, el del globo y el de pared del solar, cada uno
  con su manera de entrar, de salir y de oscurecerse, repartidos por la
  pantalla principal. Ahora hay una regla (`Exhibit.wanted`) y una habitación
  (`ExhibitRoom`) que cuelga en ella lo que lleve cada reloj: la pantalla
  principal pierde 860 líneas. 760 fotografías de los cuatro, de día, de noche,
  en claro, en oscuro y abiertos ya tumbados, son las de antes. Lo que salió al
  hacerlo:
  - poniendo una hora con el teléfono tumbado, el engranaje y los dos botones
    se quedaban encima del reloj al terminar, y volvían solos al ponerlo de pie;
  - mientras se ponía, deslizar el dedo se llevaba la esfera a otra tarjeta;
  - de noche, al levantar el teléfono, la tarjeta de las alarmas volvía un
    momento casi apagada.
- **El reloj se ve antes** (7888e93). Las tres tarjetas se hacían antes de
  enseñar nada, y el calendario y las alarmas son nueve décimas partes de ese
  trabajo. Ahora se hace y se dibuja el reloj, y después las otras dos, de una en
  una, dejando sitio para un fotograma entre medias. Antes si hacen falta antes:
  un dedo en el cristal, un widget que pide otra tarjeta, o el teléfono tumbado.
  En el Android emulado, por turnos con la 40.30: el analógico enseña su primer
  fotograma en 7,0 s de media donde tardaba 9,6 (seis aperturas de cada una) y
  el globo en 8,2 donde tardaba 9,7 (seis y dos). Un teléfono de verdad es entre
  diez y veinte veces más rápido que ese.

**El globo:**

- **La Luna está donde está** (17fd1d2). El punto de la Tierra que la tiene
  justo encima salía de la eclíptica, y la órbita está inclinada cinco grados.
  Contra Horizons, día a día: de 3,3° de media y 5,3° el peor a 0,02° y 0,06°.
  Y con más términos, las lunas nuevas y llenas de 2026 caen a menos de 5
  minutos (eran hasta 17).
- **El velo, con la nube de siempre** (ef85842). El NOAA-20 y el NOAA-21 sacan
  la misma nube más oscura que el Terra, sobre todo la fina. Se mide sobre nueve
  días de noviembre en que volaban los tres: con la regla de siempre, el 77 y el
  74 % de la nube del Terra; ahora, el 101 y el 98 %. La foto se reconoce por sus
  pasadas, que en estos satélites se tocan en el ecuador, así que sirve también
  para el año que ya esté en el teléfono.
- **La propia foto de ayer ya no acaba en una banda** (d843004). Donde la foto
  se acaba porque allí es de noche todo el día, el mar del mapa toma el tono que
  tiene el de la foto en el borde y lo va soltando camino del polo, y encima va la
  nube que ve el Aqua en infrarrojo, en el blanco de la propia foto. El 21 de
  diciembre, el mar mide 169/167/175 antes del borde y 159/159/165 después (era
  9/18/44), y de una fila a la siguiente no hay más de 8 sobre 255. Una pasada
  perdida del Aqua se rellena con sus vecinas, y el pico que la foto deja en el
  polo de verano queda cerrado.

**El planetario:**

- **Los cometas rodean el Sol** (2a79e82). Los cuatro pasan más cerca de él de
  lo que el Sol mide en la esfera, y el día del perihelio la cabeza quedaba
  detrás. El camino se abre lo justo para pasar por fuera: una cabeza más allá
  del borde en el punto más cercano, y un 5 % en la órbita de Mercurio.
- **Las obras sin contar respiran tres veces y se quedan quietas** (d166682), con
  el anillo a la vista. Antes se redibujaba el cielo entero 60 veces por segundo
  mientras se mirara.

95 roturas a propósito en total. A la primera escaparon 10; cada una tiene ya
su prueba, o se quitó el código que no servía para nada.

Suite completa sobre el código final: 2475 pruebas, ninguna falla. Lint sin
errores y con los mismos 113 avisos. APK 40.31 (versión 212), 7 459 196 bytes,
md5 `c19c365b966b866f6d9de311b70a9ccc`, firmado con la misma clave de siempre
(CN=Weird Clock, O=EM-87), para que se instale encima. Instalado encima de la
40.30 en el Android emulado: abre en los cuatro relojes, se desliza a las
alarmas y al calendario en cuanto se ve el reloj, se tumba y se levanta, y baja
la foto de ayer con su noche polar. Ni un cierre.

Lo que queda, y lo que conviene saber:

- **Nada de esto se ha visto en su teléfono.** En el emulado y en las pruebas.
- **La foto diaria descarga más**: 60 kB al día por cada polo a oscuras (el
  norte, de septiembre a mediados de abril), y el año por wifi sube de unos 55
  a unos 85 MB.
- **En el globo tumbado**, tocar al lado del mundo sigue enseñando los botones
  cuatro segundos; en los otros relojes, no. Igualarlo es una línea, si se
  quiere.
- **Los cometas no están a escala junto al Sol**, y ahora menos: el camino se
  aparta para que se vea la cabeza. Las fechas y las longitudes son las mismas.
- Siguen abiertos de antes los de la lista de la 40.30.

## La pintura se carga con la luz que hay: la 40.32 (23 de diciembre)

La segunda de las cinco. Lo pedido: que una luz fuerte en el sensor del teléfono
recargue la luminiscencia, que brille mucho más unos segundos, y poder elegir
otras pinturas de reloj, el tritio entre ellas.

- **Una sola fórmula para las dos cosas** (5f66b83): el apagarse despacio y el
  fogonazo son lo mismo. La pintura es aluminato de estroncio: la luz sube
  electrones a unas trampas y el calor de la habitación los va soltando. Las
  trampas poco hondas devuelven en segundos lo que las hondas guardan días. Aquí
  hay 24, de un segundo a seis días, y la luz las llena todas a la vez. Una
  lámpara apenas llena las poco hondas; una linterna sí, y por eso deslumbra
  unos segundos. Dos números ajustados a las hojas de seis fabricantes, de un
  minuto a cuarenta horas a oscuras, que salen con un 5,4 % de error, y
  comprobados con nueve pinturas medidas en 2025.
- **El ojo también cuenta.** A oscuras ve con los bastones, que ven mejor el azul
  que el verde: la regla de la CIE para la penumbra (su informe 191) reparte
  entre bastones y conos según la luz que hay.
- **La noche de siempre, casi igual.** Del brillo a todo color: al minuto 0,90
  (era 0,83), a los diez 0,51 (0,47), a la hora 0,29 (0,26) y a las nueve horas
  0,14 (0,12).
- **La linterna.** Cuatro horas después de empezar la noche la pintura está en
  0,18. Cinco segundos de linterna pegada al teléfono (20 000 lux) la ponen en
  2,8 a los dos segundos, 1,8 a los diez, 0,9 al minuto y 0,4 a los diez
  minutos. Lo que pasa de 1 no cabe en el color y se derrama alrededor de cada
  marca. Una lámpara encendida la va subiendo poco a poco.
- **Cuatro pinturas** (Ajustes, «Con qué brilla»):
  - verde, como la Super-LumiNova C3: la que más brilla al irse la luz;
  - azul, como la BGW9: empieza un 5 % más floja y acaba la noche más viva;
  - tubos de tritio, el de las doce naranja: 0,40 toda la noche, sin cargarse;
  - radio, como recién puesto: 0,24 toda la noche, sin cargarse.

50 roturas a propósito. A la primera escaparon 6: dos eran líneas que no servían
para nada, y se quitaron; las otras cuatro tienen ya su prueba.

Suite completa sobre el código final: 2491 pruebas. Falló una, la que lleva
escrito el inventario de filas de Ajustes, porque le faltaba la fila nueva;
corregida y vuelta a pasar, ninguna falla. Lint sin errores y con los mismos 113
avisos. APK 40.32 (versión 213), 7 469 996 bytes, md5
`200a8ad812a79103610760401aa5cac1`, firmado con la misma clave de siempre
(CN=Weird Clock, O=EM-87), para que se instale encima.

Lo que queda, y lo que conviene saber:

- **Nada de esto se ha visto en su teléfono**, y esta vez tampoco en el Android
  emulado: sale de las pruebas y de las láminas que dibujan.
- **Falta afinarla con su sensor.** Cada teléfono lee una linterna a su manera, y
  los hay que se quedan en 10 000 lux o menos. Hacen falta las cuatro lecturas
  apuntadas en `docs/PREGUNTAS.md`.
- **El sensor solo se escucha** de noche, con el reloj a la vista y con una
  pintura que se cargue con la luz. Con la app fuera de la pantalla se da por
  hecho que la pintura está a oscuras.
- **La carga vive en la memoria**: si Android cierra la app, la noche vuelve a
  empezar por la curva de siempre desde su hora.
- **El tritio y el radio no salen de medir un reloj.** El tritio, de los 25
  milicurios que puede llevar uno como mucho, entre quince tubos; el radio, de una
  tabla de 1926.

## El globo tiene atardecer, y su widget nubes: la 40.33 (23 de diciembre)

La tercera de las cinco. Lo pedido: el color que le faltaba a la franja entre el
día y la noche, el brillo del sol en el mar, volumen y una sombra que se alargue
en las nubes, y las nubes del día en el widget, con la opción de quitarlas.

**La luz del globo** (1a561ac):

- **El atardecer.** La luz que llega a cada sitio se calcula en rojo, verde y
  azul según el aire que atraviesa (la fórmula de Kasten y Young): la del sol, la
  del cielo y la que el propio aire devuelve hacia arriba. En el suelo es un poco
  de oro en los últimos diez grados. En la cima de las nubes, que ven el sol casi
  tres grados más y con menos aire por medio, es oro y luego rojo. La nieve sigue
  blanca hasta el final, como se ve desde el espacio, y el aire del borde del
  mundo se calienta donde el sol está bajo.
- **El sol en el mar.** Un espejo roto en olas. Cuánto se inclinan es la ley de
  Cox y Munk (1954), sacada de fotos de este mismo reflejo, con todos los vientos
  que soplan en el océano según lo que soplan (siete metros por segundo de
  media); y cuánta luz devuelve cada ola, la de Fresnel. Sale una mancha de plata
  apagada en medio del mundo y de oro vivo cerca del borde. Solo sobre el mapa:
  la foto del día trae la suya. Se queda quieta en el cristal, como el sol, y la
  tierra la recorta al pasar.
- **Nubes con volumen.** La foto dice cuánta nube hay en cada punto, y la gruesa
  es más alta que la fina: son lomas de hasta doce kilómetros, y cada ladera
  tiene la luz que le da su inclinación. A mediodía casi no se nota; con el sol
  bajo, las tormentas sobresalen.
- **Y la sombra se alarga**, por la tangente de la altura del sol: debajo de la
  nube a mediodía y hasta un 4 % del radio del mundo al anochecer. A tamaño real
  no se vería (una quinta parte de un píxel): las nubes están tres veces más
  altas de lo que llega a estar ninguna, como las montañas de un globo de relieve.

**El widget del globo** (b18658b):

- Lleva las nubes del día, de la clase elegida para el globo de la app: el velo o
  la propia foto. Con «En directo», el velo, porque una imagen cada hora es 1 MB
  al día y un widget está a la vista todo él.
- Si la del día no está en el teléfono, la pide: solo esa, por el sistema, en
  cuanto hay red, y como mucho un intento por hora. Son unos 150 kB los días en
  que no se abre la app; si se abre, nada, porque es la misma imagen.
- Se quitan y se ponen en los ajustes del widget («Las nubes del día»), a la vez
  para todos los globos de la pantalla de inicio. Si en la app están apagados el
  clima o las nubes, la fila dice dónde se encienden.

91 roturas a propósito. A la primera escaparon 14: cada una tiene ya su prueba, o
se quitó el código que no servía para nada.

Suite completa sobre el código final: 2521 pruebas. Fallaron tres, y no por la
app: abrían el globo con los gráficos de mentira del simulador, que no saben
escribir una imagen de un byte por punto. Con los de verdad pasan, y no falla
ninguna. Lint sin errores y con los mismos 113 avisos. APK 40.33 (versión 214),
7 480 480 bytes, md5 `1aba168b6379c38a74940ac3f5e8c103`, firmado con la misma clave de
siempre (CN=Weird Clock, O=EM-87), para que se instale encima.
En el Android emulado se han visto el sol en el mar y el anochecer, en tres de
las cuatro vistas. Las nubes y el encargo del widget no: a los diez minutos de
arrancar, una tarea de ese Android lo bloquea y se reinicia él solo. Se ven en
las pruebas y en las láminas, y quedan para la vuelta de la 40.35.

Lo que queda, y lo que conviene saber:

- **Nada de esto se ha visto en su teléfono.**
- **Girar el globo con nubes cuesta más.** En esta máquina, 6,7 ms por fotograma
  en la vista de globo (eran 4,4), 6,4 desde encima de ti (eran 2,6) y unos 3,5 en
  las dos polares, donde no costaba casi nada. Con el mapa o con la foto, lo mismo
  que antes. La 40.35 lo tiene que abaratar mientras se gira.
- **Con «La propia foto de ayer» la franja del atardecer se ilumina entera como
  nube**, también la tierra despejada: en la foto no se sabe siempre cuál es cuál,
  y casi todo lo que hay en ella es nube.
- **El widget necesita** encendidos en la app el clima y las nubes de satélite: son
  los mismos permisos de red que usa ella.
- Siguen abiertos de antes los de la lista de la 40.30.

## Fechas de verdad en el planetario, y sus obras reunidas: la 40.34 (23 de diciembre)

La cuarta de las cinco. Lo pedido: la fecha romana de verdad, signos de la edad de
los años en los que salen, y un catálogo con las obras del futuro.

- **La fecha, como la decía Roma.** Dos líneas. Arriba, el día, contado hacia la
  próxima de sus tres fechas señaladas —calendas, nonas e idus— con los dos
  extremos incluidos: el 24 de agosto es `A·D·VIIII·KAL·SEP`, y la víspera,
  `PRID`. En año bisiesto se dice dos veces el sexto antes de las calendas de
  marzo, que es de donde viene la palabra bisiesto. Abajo, de quién era el año:
  sus cónsules, del 1 al 541 (`VESPASIANO·VIIII·ET·TITO·VII·COS`), y desde el 542,
  cuando ya no se nombraron más, `ANNO·DOMINI`. Debajo sigue diciendo qué día es
  en nuestro calendario, ahora hasta 1599.
- **De dónde sale.** La lista es la que un calígrafo de Roma copió para el año 354,
  corregida con la moderna; los 541 años están repasados en las dos, uno a uno. Los
  números, como los escribían ellas (IIII, VIIII). Las reglas del día se prueban con
  la bula que arregló el calendario en 1582, que da siete fechas, y con las que
  dejaron escritas Plinio, Suetonio y el propio libro del 354.
- **De −3500 a −3001, arcilla y no cuñas.** Las cuñas son mil años posteriores. Ahora
  hay lo que dejaba entonces la punta redonda de una caña: la uña de una fina vale
  uno; su agujero, diez; la uña de una gruesa, sesenta, y con un agujero dentro,
  seiscientos. Y desde −3350, cuando aparecen los signos, el del sol entre las
  montañas: con el número detrás son días; con el número dentro, meses; y con un
  trazo delante, años. Antes de −3350 solo hay números, como en las tablillas.
- **Las obras del futuro, reunidas.** Una página (Ajustes → Opciones avanzadas →
  «Obras del futuro», bajo «Futuro imaginado», o tocando la burbuja que cuenta una)
  con las trece: su dibujo sacado del propio cielo, qué sería, quién la imaginó y
  dónde lo publicó. Las que no se han encontrado son un disco oscuro y «???». Ahí se
  cuenta por fin lo que no se contaba en ningún sitio: que con el Sol aligerado a la
  Tierra le llega la mitad de la luz.

106 roturas a propósito. A la primera escaparon 16: quince tienen ya su prueba, y
la otra está en una pantalla de barras que ningún reloj usa. Al taparlas salió un
fallo de verdad: con el teléfono apaisado, la línea que dice qué día es en nuestro
calendario se salía por debajo de la pantalla.

Suite completa sobre el código final: 2546 pruebas, y no falla ninguna.
Lint sin errores y con 114 avisos, uno más: propone un plural para «3 de 13
vistas», que no lo necesita. APK 40.34 (versión 215), 7 514 600 bytes, md5
`96e0ed919036a98d550962d244d713ce`, firmado con la misma clave de siempre (CN=Weird
Clock, O=EM-87), para que se instale encima.
En el Android emulado no se ha pasado: se hará con la 40.35, que lleva lo mismo.

Lo que queda, y lo que conviene saber:

- **Nada de esto se ha visto en su teléfono.**
- **Los primeros años pueden ir un día fuera.** Los pontífices se equivocaron con
  los bisiestos al estrenar el calendario de César, y no volvieron a ser uno de
  cada cuatro hasta el año 4 o el 8, según a quién se lea. Aquí lo son siempre.
- **El año empieza el 1 de enero**, como para los cónsules. En la Edad Media, según
  el sitio, empezaba en Navidad, el 1 o el 25 de marzo o en Pascua: un `ANNO DOMINI`
  de enero o febrero puede ser, en un documento de entonces, el año de antes.
- **En arcilla, el número del año es nuestro**: los que faltan hasta el año 1. Nadie
  contaba los años así; las tablillas dicen cuántos, no cuáles.
- **La fila de las obras solo sale en los ajustes del reloj del globo**, que es el que
  lleva el planetario en su tarjeta.

## El globo se pone nítido al pararse: la 40.35 (23 de diciembre)

La quinta y última de la lista. Lo pedido: mapas del doble de tamaño.

El globo se vuelve a pintar entero cada grado y medio que gira, sesenta veces por
segundo bajo un dedo, y en ese tiempo solo cabe un mundo con la mitad de puntos, a
lo ancho y a lo alto, que el cristal. Nadie lo nota en algo que se mueve; y casi
siempre está quieto. Así que hay dos:

- **Mientras gira**, el de siempre, igual de rápido, con mapas de 1024×512.
- **Quieto**, a los dos décimos de segundo se pinta otro, aparte y sin frenar nada,
  con los mapas de 2048×1024 y un punto suyo por cada punto del cristal, y entra en
  foco en un cuarto de segundo. Si se vuelve a coger, en ese mismo fotograma manda el
  rápido. El paso de los minutos no lo desenfoca: cada seis se cambia uno por otro.
- **Las luces de las ciudades** tienen mapa propio, del mismo tamaño, sacado de la
  foto nocturna de la NASA (Black Marble, 2016): puntos donde había manchas.
- **Los doce meses** están hechos de nuevo a partir de los originales de la NASA
  (Blue Marble, 5400×2700), los grandes y los pequeños del mismo sitio, para que al
  entrar en foco no cambie el color.
- **Y girar con nubes vuelve a costar menos.** Con el dedo encima, las nubes se
  iluminan con la mitad de puntos a lo ancho y a lo alto, y con todos en cuanto se
  para. En esta máquina, un fotograma del giro baja de 7,2 a 4,9 ms en la vista de globo, de
  6,7 a 4,4 desde encima de ti y de 3,8 a 1,3 en las dos polares; sin nubes cuesta lo
  mismo que antes. Pintar el mundo fino son unos 100 ms la primera vez y unos 30 las
  siguientes, en otro hilo.

En los teléfonos que dan menos de 192 MB a cada app no hay mundo fino: ocupa unos
cuarenta y cinco, y se queda el de siempre. En el widget tampoco, que es pequeño y se pinta
una vez.

### Y Egipto, repasado

Al dar la última vuelta por el planetario salió «año 83 de Sobekneferu», que no llegó a
reinar cinco. Se ha comprobado todo contra fechas que siguen grabadas y se pueden leer:

- **El calendario estaba bien y los años no.** Mes, estación y día clavan los de Kadesh,
  Megiddo, el decreto de Canopo y la piedra de Rosetta. Pero el año del rey iba hasta dos
  de más (Kadesh salía en el séptimo de Ramsés II y es el quinto), y donde faltaba un rey,
  el de antes seguía contando muerto: hasta 223 años llegó a tener Pepi II.
- **La lista está entera**: todos los reyes a los que la *Oxford History of Ancient Egypt*
  (Shaw, 2000) da años. Donde no se sabe de quién era un año, el día va sin año y sin rey.
  La primera dinastía, por el carbono 14 de sus tumbas (Dee y otros, 2013) y sin número,
  porque sus años no lo tenían: se llamaban por lo que había pasado en ellos. Shebitku va
  delante de Shabaka (Broekman, 2017) y Ramsés X acaba en su cuarto año (Demarée, 2023).
- **El año cambia cuando cambiaba**: el 1 de Thot, y en el Imperio Nuevo el día en que el
  rey subió al trono, cuando se sabe. Desde Cambises, según el canon de Ptolomeo, que es
  exacto al día.
- **Sirio volvía al revés.** El día en que se le ve otra vez al alba («Sopdet») avanza por
  el calendario egipcio un día cada cuatro años, y aquí retrocedía: en 1250 a. C. salía
  cinco semanas antes de tiempo. Ahora cae el 1 de Payni en 238 a. C., como dice el decreto de Canopo, y a un
  día como mucho del cálculo de verdad en tres mil años.
- **Los reyes, en español**: Ramsés, Tutankamón, Keops, Ptolomeo.
- **Lo de debajo respira**: el nombre ya no toca los jeroglíficos ni la arcilla; y con el
  teléfono tumbado, la segunda línea se salía por abajo y ahora va al lado de la primera.

En el globo, 45 roturas a propósito. A la primera escaparon seis: cinco tienen ya su prueba, y la
otra enseñó que el suelo de noche pintado fino no se distingue del otro ni
aclarándolo tres veces, así que se quitó. Antes de eso, las pruebas habían
encontrado ya dos fallos en el borrador: en la vista de globo, que es la que más se
usa, las nubes no se aligeraban al girar; y al entrar en foco, las luces de las
ciudades perdían un cuarto de su brillo a medio camino.

En Egipto, otras 34: cazadas todas menos una, que era un parámetro que no servía para
nada y se ha quitado.

Suite completa sobre el código final: 2572 pruebas, y no falla ninguna. Lint sin errores y con 115 avisos, uno más que antes. APK 40.35 (versión 216),
8 971 449 bytes (1,46 MB más que la 40.34), md5 `70e9167d308dca0d27507a81af2d3d4a`,
firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87), para que se instale
encima.
En el Android emulado, con la app de verdad: las nubes reales llegan y tienen su
volumen y su color de tarde, el sol brilla en el mar, el globo parado es el nítido y la
página de las obras se abre y se lee. Y lo que quedaba por ver de la 40.33: el
encargo del widget lo ejecutó el sistema, que bajó en tres segundos la imagen que
faltaba (la del día 22, 73 kB) y terminó bien. Y el planetario, llevado hacia atrás con su
flecha, escribe allí la fecha romana (los cónsules del año 300) y la arcilla. Lo que
tumbaba a ese Android a los diez minutos era una tarea suya, que se le ha quitado; y una
vez dio la app por colgada mientras pintaba un widget: con un solo procesador, el hilo
que pintaba esperó seis minutos su turno, y no había nada bloqueado. Esa pasada fue antes
del repaso de Egipto, que está probado pero no se ha visto en ese Android.

Lo que queda, y lo que conviene saber:

- **Los años de Egipto son «hacia»**: antes de 690 a. C. pueden bailar una década en el
  Imperio Nuevo y un siglo en el Antiguo. Es lo que se sabe.
- **Nada de esto se ha visto en su teléfono.**
- **«La propia foto de ayer» sigue a su tamaño** (1024×512). Pedirla al doble serían
  unas cuatro veces más datos al día.
- **Las nubes tampoco son más finas**: en su foto no hay más detalle que el que ya se
  ve.

## La corona de meses y la fecha en arcilla, como se escribían entonces: la 40.36 (23 de diciembre)

Encargo de Eduardo, del mismo día:

> Mira qué escribe la corona de los meses del planetario en los años de la arcilla y de
> Egipto. […] Cambia también la fecha en arcilla. Ahora son nuestro día, mes y año
> escritos con sus números; que sea la que habría puesto un escriba de Uruk. […] No queda
> claro cómo gestionar los años históricos: en principio esto debería servir para «viajar
> en el tiempo» y que entiendan la fecha.

**Qué escribía la corona**: nada. Se callaba antes del año 1, pero sus rayas largas seguían
marcando el día 1 de cada uno de *nuestros* meses.

**Qué escribe ahora**: los meses de entonces, donde cayeron ese año.

- **En arcilla**, el sol con el número del mes dentro, uno por cada luna; trece los años que
  los tuvieron. Antes de 3351 a. C., cuando no había signos, el número solo.
- **En Egipto**, el mes y su estación, y una estrella en los cinco días de más. Como su año
  no tenía bisiesto, los meses se corren un día en el cielo cada cuatro años, y se ve.
- **La fecha en arcilla** es el mes y el día, por la Luna que dibuja el planetario: el uno,
  un creciente recién salido; hacia el catorce, luna llena. Sin año.

**Los años.** La fila la escribe cada siglo a su manera. Debajo van siempre dos líneas en el
idioma del teléfono: lo que dicen los signos («Mes 9, día 22 de la Luna»; «Año 5 de Ramsés
II, mes 3 de la cosecha, día 9») y nuestra fecha, con su año («12 may 1274 a. C.,
juliano»). Antes de que hubiera escritura no hay fila, pero nuestra fecha sí está: hasta
ahora, más allá de 3501 a. C. no había manera de saber en qué año se estaba. Y mientras se
mantiene la flecha y corren los siglos, se lee el año a secas («1274 a. C.»).

### Qué está en las tablillas y qué se supone

| | En las tablillas de Uruk | Supuesto, por lo que se sabe después |
|---|---|---|
| **Signos** | El sol con el número detrás, días; con el número dentro, meses; con rayas delante, años (Vaiman, Englund). | |
| **Orden** | Todo número, de mayor a menor. En la única anotación que parece llevar año y mes, el año primero. | Mes y luego día: no he encontrado ninguna que lleve los dos. |
| **El mes** | De treinta días, para calcular raciones y «nunca para fechar» (Brack-Bernsen, 2007). | De un primer creciente al siguiente. Lo cree casi todo el que las lee, y «no hay prueba escrita»; la hay desde hacia 2600 a. C. |
| **El mes de más** | Una tablilla cuenta 37 meses, tres años y uno. Nissen se ha preguntado si será ese. | Uno cada dos o tres años. El primero seguro es de Lagash, del siglo XXIV a. C. |
| **El comienzo del año** | Nada. | La primera luna nueva tras el equinoccio de primavera, como en Babilonia. |
| **El número del año** | En Uruk, nada. En Jemdet Nasr, ya al final, un «primero» a un «cuarto» que Englund cree que podrían ser de algún gobernante. | |

**Lo lunar se sostiene**, y por eso no ha hecho falta el año de los contables: ese era para
hacer cuentas, y un mes redondo de treinta días es el redondeo de algo. Es, entonces, el
calendario de Babilonia llevado hacia atrás, y se ha comprobado con lo que Babilonia sí
fechó: la misma regla da el 16 del mes séptimo para la caída de la ciudad, el 3 del octavo
para la entrada de Ciro, el 24 del sexto para Gaugamela, el 29 del segundo para la muerte
de Alejandro y el 1 del primero para el diario del año 37 de Nabucodonosor. Las cinco, al
día. Y los meses de 29 y de 30 salen en la proporción que Huber calculó para los
crecientes de Babilonia: 47 y 53 de cada cien.

### Lo que ha salido por el camino

- **La corona cambia de mano el mismo día que la fecha.** Iba por el solsticio en que
  empieza, que es del año anterior: todo el año 1 se quedaba sin meses, y todo 1600 los
  llevaba en latín con la fecha ya en cifras.
- **Se cortaba en otoño.** Antes de 1300 a. C. el solsticio de diciembre cae en enero, y la
  corona empezaba el año en el equinoccio de septiembre. Ahora va por el Sol y no por el
  calendario; y el mes que el solsticio parte en dos se escribe una vez, en su centro.
- **Más allá de 4801 a. C. el calendario daba meses que no existen**, y al escribir ahí
  nuestra fecha la app se habría cerrado. Lo encontró una prueba antes de salir.

56 roturas a propósito. A la primera se escaparon tres: dos enseñaron que la prueba de
los meses de Egipto comparaba un dibujo consigo mismo, y ahora se cuentan sus trazos uno
a uno; y la tercera, que una línea del calendario no servía para nada, y se ha quitado.

Suite completa sobre el código final: 2593 pruebas, y no falla ninguna. Lint sin errores y con 114 avisos. APK 40.36 (versión 217), 8 980 853 bytes (9 kB más que la 40.35), md5
`3a5a088f92e5f66a6bdfbeb2fcda9693`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).

En el Android emulado, con esta misma APK y el teléfono en inglés: en 1800 a. C., el año 32
de Amenemhat III con su mes y su estación, y en la corona los doce meses y la estrella; en
3401, los números solos; en 3301, el sol con el ocho dentro y el día treinta, con la Luna
nueva en el dibujo y la Tierra al final del octavo de trece meses; y en 3813, nuestra fecha
sola. La flecha ha llegado a sus dos topes, 4001 a. C. y el año 9900, sin que la app se
cayera. Android la cerró una vez, y fue por congelarla a propósito para fotografiarla con el
dedo puesto. Lo que no se ha llegado a ver ahí es el año a secas mientras corren los siglos:
eso solo lo han visto las pruebas.

Lo que queda, y lo que conviene saber:

- ~~**El día cambia a medianoche**, la del teléfono. En Mesopotamia empezaba al ponerse el
  sol y en Egipto al amanecer~~: desde la 40.38 cambia cuando cambiaba allí.
- **La luna puede bailar un día.** Hace cinco mil años la Tierra giraba algo más deprisa, y
  no se sabe cuánto al minuto.
- **«Mes 13» es nuestro nombre** para el añadido; cómo lo llamarían, no se sabe.
- **Nada de esto se ha visto en su teléfono.**

## El reloj blando, la Polar en la mano y una lista de arreglos: la 40.37 (24 de diciembre)

Encargo de Eduardo, tras probar la 40.36. Con sus palabras, y lo que era cada cosa:

### El reloj se derrite como los de Dalí

> El reloj analógico se derrite como los de Dalí. […] El día de su muerte mejor. Para el
> resto del año, la temperatura de la tarjeta de clima, la de la calle.

- **El 23 de enero, todo el día y del todo**; y cualquier día en que la calle pase de 30 °C,
  más blando cuanto más calor, hasta los 45 °C. Vuelve a cuajar 0,7 °C por debajo, para que
  un termómetro en la raya no lo tenga derritiéndose y cuajando toda la tarde.
- **Es el reloj de la izquierda del cuadro**: media esfera tumbada en una repisa y la otra
  media colgando del borde. Escurre hacia abajo según se tenga el móvil: si se tumba,
  escurre hacia el otro lado.
- **La hora se sigue leyendo** porque todo lo que hay en la esfera pasa por el mismo molde:
  la aguja que estaba en el cuatro sigue en el cuatro. Nunca se pliega sobre sí misma, y por
  eso el dedo que toca una aguja derretida tiene esa aguja y no la que habría debajo.
- **Interruptor** en los ajustes del analógico, avanzados: «Reloj blando, como los de Dalí»,
  encendido de fábrica. Al encenderlo se enseña catorce segundos.
- Sin el clima encendido solo queda el 23 de enero, y el ajuste lo dice.
- Se derrite el reloj que da la hora: ni los cronógrafos, ni las esferas pequeñas de las
  alarmas, ni el widget.

### El noctulabio, en la mano

> ¿A lo Sky Maps es mucho fliparse? Que tuvieras que buscar tú la estrella como con el reloj
> solar el norte.

- Con «Sostenerlo en la mano» encendido, de noche y de pie, **al levantar el móvil la ventana
  enseña el cielo al que apunta**: las estrellas de verdad en cualquier dirección (479 más,
  del mismo catálogo), las figuras más conocidas, los nombres de las brillantes, la Luna con
  su fase, y el suelo con los cuatro puntos cardinales en latín.
- El brazo cuelga suelto y el anillo de las horas también, siempre derechos. Una flecha dice
  hacia dónde queda la Polar, y un aro del tamaño del agujero la marca. **Al llevarla al
  agujero, el móvil da un toque, el cielo se engancha y el brazo sube a señalar la hora.**
- Al bajar el móvil vuelve a ser el de antes, quieto y en hora. De lado no hace nada de esto.
- La brújula del teléfono dentro de una casa puede equivocarse unos cuantos grados: el juego
  funciona igual, pero la estrella puede no caer donde está la de verdad.

### El planetario y el globo, un solo instante

> En el modo horizontal orrery|globo deberían estar interconectados, al menos la Luna, el Sol
> también estaría bien.

- De lado, **mover uno mueve el otro**: la Luna, la línea del día y la noche con su estación,
  y la hora. Se gira el globo y el planetario va con él; al soltarlo vuelven los dos a donde
  estaba el planetario.
- Cuando los años pasan muy deprisa, el globo no intenta seguirlos vuelta a vuelta, que sería
  un parpadeo: se queda como estaba y, al pararse el planetario, va a su sitio por el camino
  corto en un segundo.
- **Las ciudades se apagan al ir hacia atrás**: en 1950 brillan un tercio y antes de 1878, el
  año de la primera calle con luz eléctrica, no hay ninguna. De 1992 a 2017 es lo medido por
  satélite (Sánchez de Miguel y otros, 2021: un 49 % más, como poco); lo anterior es una
  suposición, un 4 % al año.
- Tras tres minutos sin tocarlos vuelven a ahora: el globo es el reloj, y un reloj parado en
  el año 3000 no da la hora.
- La deriva continental no hace falta: entre los dos topes del planetario, 4001 a. C. y el
  año 9900, los continentes no llegan a moverse un kilómetro y medio, y un píxel del globo son
  trece.

### Lo que fallaba

- **Entrar por un widget con los ajustes abiertos detrás.** Android traía al frente lo que
  hubiera encima del reloj, o ponía un segundo reloj encima. Repetida su receta en un Android
  de verdad con la 40.36, el widget del globo abría los ajustes, las dos veces. Ahora todas
  las entradas (widgets, avisos, azulejos, la próxima alarma) van al reloj que ya está abierto
  y cierran lo que haya encima.
- **Una visita por widget enseña esa esfera y no cambia nada más**: ni el reloj elegido, ni
  ahora sus campanadas. Antes, mirar el solar desde su widget dejaba la bocina.
- **La neblina** (abierta desde la 40.22) era de Android: la luz que pone encima de lo que tiene el foco
  del teclado. Una pantalla construida detrás de los ajustes no sabe que se usa con el dedo, y
  el foco iba a parar a la lista de páginas, que es la pantalla entera. Vista en el emulador
  con la 40.36 y quitada. El arreglo anterior, que no arreglaba nada, se ha borrado.
- **Auroras en el futuro**: eran la previsión de tres días de la NOAA. Hacia el futuro ya no
  aparece nada que no esté ahora: las auroras se van con las nubes, en seis horas.
- **El digital de noche** no bajaba su luz si se había elegido un color de cifras: daba la
  misma que de día. Ahora baja como el calendario y las alarmas, que sí lo hacían.
- **El reflejo en el cristal** se perdía con poca luz: con los 7 u 8 lux del salón de Eduardo
  quedaba en una milésima. Ahora sale con la misma fuerza que en un reloj a su lado.
- **El botón de recoger los planetas** quedaba debajo de la tarjeta del planetario: se veía a
  través, pero el dedo no llegaba.

### Las lecturas del sensor

A oscuras, 0,0 lux. El salón de noche, 7 u 8. La linterna, de 200 a un palmo a 10 000 sobre el
sensor. Con ellas la pintura luminiscente queda como estaba: un golpe de linterna encima del
sensor la carga más que nada, y a un palmo la deja a media carga.

Y de día, la que faltaba: 100 lux de espaldas a la ventana y de 500 a 1500 hacia ella, que da al
norte. Pasadas por las tres fórmulas, no hay nada que tocar. **La pintura** entra en la noche
cargada como la prueba de los fabricantes, mil lux cinco minutos, y un día en ese salón la deja
igual al cabo de una hora a oscuras: 0,27 del brillo pleno la supuesta, de 0,28 a 0,34 la de
verdad. **El techo o el cielo** en el cristal: en casa las cuatro salen como interior, con 0,88 de
probabilidad en el peor caso (1500 lux y el sol a cinco grados); sin wifi, pegado a la ventana y
con el sol bajo, puede tomarlo por la calle. **El reflejo** solo crece junto a la ventana si la
pantalla está baja, que es lo que hace un cristal de verdad.

Rotas a propósito 68 cosas de lo nuevo, alguna prueba nota 68; de ellas nueve, después de escribir la que faltaba.

Las 258 pruebas de lo tocado pasan. Suite entera, en tandas: 2649 pruebas. A la primera fallaron tres: dos pruebas nuevas mal medidas, y un texto de los ajustes del globo que se cortaba en las pantallas más estrechas; corregidas, pasan todas. Lint: 0 errores y 114 avisos (114 en la 40.36). APK 40.37 (versión 218), 9 017 113 bytes (36260 más que la 40.36), md5
`f0114f89fe9368d1554fdf3a332849d8`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).
En el emulador (Android 11) se vieron la neblina y el fallo de los widgets con la 40.36, y que la nueva trae el reloj al frente; el APK final no se ha visto en él.

Lo que queda, y lo que conviene saber:

- **El widget no se derrite**: es una imagen que se pinta una vez por minuto.
- **La luz de las ciudades antes de 1992 es una suposición**; de ese año a 2017 está medida.
- **En el APK de la 40.37 la explicación de las luces del globo pierde su última línea en las
  pantallas más estrechas** (320 puntos; la de Eduardo tiene 411). Corregido en la 40.38.
- **Eduardo la ha probado por encima en su M31** el 24 de diciembre y no ha encontrado fallos.
- **Esta versión se hizo dos veces**: la máquina de trabajo se reinició con todo sin guardar y
  se rehízo el mismo día. Desde entonces se guarda en la rama a cada avance, y las
  herramientas de probar y de romper están en `weird-clock/tools`.

## Curro para Navidad: la 40.38 (encargada el 24 de diciembre)

Con las palabras de Eduardo:

> «Poner una alarma girando las agujas en horizontal», editar, no se deberían configurar o crear
> en horizontal, solo activar o desactivar; te pillo la idea, es buena, ya tenemos la esfera y las
> tarjetas lado a lado, quizás una pulsación larga sobre el minireloj para que la esfera grande
> entre en modo configuración?
>
> Reloj solar, Ajustes del globo y Nubes en directo, te doy libre albedrío en estos asuntos […]
> haz lo que consideres apropiado, ya entiendes el leitmotiv de esta app.
>
> «Que en el planetario el día empiece al atardecer en Mesopotamia y al amanecer en Egipto». No sé
> si te refieres a una corrección histórica, pero si es así ya sabes, fidelidad.

Lo hecho:

- **Alarmas en horizontal**: ni crear ni abrir la ficha; solo encender y apagar. Con una
  pulsación larga en el minireloj de una tarjeta, la esfera grande entra en modo de poner la
  hora y al lado, en el sitio de la lista, sale su tarjeta con el minireloj girando a la vez, la
  hora en cifras y el ✓ y la ✗, siempre en el mismo sitio. En una alarma con varias horas se
  cambia la que se mantiene pulsada. Al aceptar se guarda sin más preguntas, y la alarma se
  queda encendida o apagada como estaba. Si el teléfono estaba en otro reparto (el mes, o la
  esfera sola) la esfera va a su sitio y vuelve. También en digital, donde la hora se toca en
  las cifras. De paso: al tumbar el teléfono desde la página de alarmas, las tarjetas en
  pantalla se quedaban como en vertical.
- **Solar**: la N de la flecha se cortaba en el borde de la pantalla y a los lados quedaba fuera.
  Va pegada a la punta, igual de cerca por todos los rumbos, y la placa es una vigésima parte
  más pequeña mientras la brújula está puesta.
- **Globo, los ajustes**: la línea que se cortaba, más corta.
- **Globo, «En directo»**: la nube de noche se lee por el frío de su cima, y una nube gorda está
  mucho más fría en el ecuador, donde el aire sube dieciséis kilómetros, que cerca de los polos,
  donde sube la mitad. Con una sola vara salía casi el doble de nube en el trópico y la mitad en
  el océano Austral, y se notaba en la raya del amanecer, donde toma el relevo la foto con luz.
  Medido en cuatro días de las cuatro estaciones contra lo que se ve allí tres horas después, ya
  con sol (240 000 sitios): el error de cantidad baja de 17 a 10 sobre 255 y el acierto en el
  sitio sube de 0,56 a 0,62. Sin bajar nada más. Se probaron y se dejaron otras dos ideas: una
  tercera imagen del servicio (infrarrojo de onda corta) no dice más que la latitud, y lo último
  que se vio allí con sol ya no vale trece horas después.
- **Planetario**: la fecha en arcilla cambia al ponerse el sol en Uruk, y la de los jeroglíficos,
  con la primera luz en Menfis (el sol doce grados por debajo del horizonte). Es corrección
  histórica: en Mesopotamia el día empezaba con la tarde, como el mes con su creciente
  ([LMU de Múnich](https://www.lmu.de/en/about-lmu/structure/central-university-administration/media-relations-and-communications/research-magazine/rhythm-01-2026/mesopotamia/)),
  y en Egipto al alba, antes de salir el sol, según la mayoría
  ([Museo Metropolitano](https://www.metmuseum.org/essays/telling-time-in-ancient-egypt)). Dos cosas son
  suposición: que en el Uruk de los primeros signos ya fuera así (lo escrito es de siglos
  después) y cuánta luz es un alba, que no lo dice nadie.

Rotas a propósito 55 cosas de lo nuevo, alguna prueba nota las 55; de ellas tres, después de
escribir la que faltaba. Otra no la notaba nadie porque sobraba (la longitud de Uruk y la de
Menfis para saber de qué día se parte), y se quitó.

Suite entera, en cuatro tandas: 2677 pruebas, y no falla ninguna. Lint: 0 errores y 115 avisos
(114 en la 40.37; el nuevo, que al tumbar el teléfono se rehacen todas las tarjetas, que es lo que
se quiere). APK 40.38 (versión 219), 9 026 861 bytes (9748 más que la 40.37), md5
`b1388b8208225fb1ddcce44035b28243`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).

Lo que queda, y lo que conviene saber:

- **Eduardo la ha probado en su M31** el mismo 24 de diciembre: el cambio de hora de las alarmas en
  horizontal, «excelente, sin bugs», y de momento no ha visto neblina. A su familia le han gustado
  mucho la versión navideña y las campanadas horarias. Aquí no se había visto en ningún teléfono:
  el emulador, en dos intentos, no terminó de arrancar.
- **Nubes bajas del océano Austral, de noche**: falta más de la cuarta parte.

## El regalo de Navidad: la 40.39 (24 de diciembre)

Con las palabras de Eduardo:

> Tenemos también una lista de cosas que hacer, pero como es Navidad la sigues si quieres, si te
> apetece meterle nieve el día 31 o cualquier tontería que se te ocurra tienes vía libre. […] Lo que
> quieras, no te bases en mí, haz lo que tú desees, lo que a ti te guste.

Salieron dos cosas. Una, fuera de la app: «Si nadie mira», un reloj de un solo electrón (en
[`regalos/`](regalos/README.md)). Y la Nochevieja en el reloj, que es esta versión:

- **Las doce uvas.** En los últimos doce minutos del año las horas de la esfera se van volviendo
  uvas, una por minuto, y con cada campanada se come una. En los relojes sin agujas cuelgan en un
  racimo debajo, que se come desde la punta; con el teléfono tumbado van en fila, medio hundidas en
  la nieve.
- **La bola** baja por las agujas, que a esa hora están las dos en las doce y le hacen de mástil.
- **Las campanas de la Puerta del Sol, medidas y no supuestas.** El tono salió primero de los
  diámetros de las tres campanas y de las de la misma fundición, y daba un sol: era un **mi bemol**.
  Todo está tomado del sonido de tres retransmisiones guardadas en el Internet Archive
  ([2017](https://archive.org/details/campanadas-antena-3-2017-18),
  [2020](https://archive.org/details/campanadas-antena-3-2020-21), con la plaza vacía, y
  [2025](https://archive.org/details/campanadas-atresmedia-2025-26)): qué líneas tiene cada campana,
  cuánto tarda en morir cada una y a qué segundo cae cada golpe. La campanilla de la bola, de −26,8 a
  −17,8 s; los cuatro cuartos desde −15,6 s; las doce, una cada 3,12 s, y la última a los 34,3 s. Cuadra
  con lo que cuenta su relojero, Jesús López-Terradas: que el año empieza con la primera, y que hay
  tres segundos entre una y otra para dar tiempo a comerse la uva
  ([Libertad Digital](https://www.libertaddigital.com/cultura/historia/2019-12-18/dos-caracteristicas-que-hacen-al-reloj-de-la-puerta-del-sol-diferente-al-resto-1276649560/),
  [El Debate](https://www.eldebate.com/espana/madrid/20251221/interior-reloj-sol-cuando-suena-ultima-campanada-satisfaccion-total-nosotros_366191.html)).
  Las grabaciones no están en la app ni en el repositorio: las campanas se calculan.
- **«Los cuartos: ¡todavía no!»**, escrito mientras suenan, que media España se ha comido las uvas en
  los cuartos algún año. Y al tragar la última, «¡Feliz 2027!». Con TalkBack se dice en voz alta.
- **Nieve todo el 31.** Hay tanta posada como día se ha ido: a las doce, en la esfera, toca la punta
  del segundero. Es nieve de verdad en lo que cabe: se amontona, resbala si se pone cuesta arriba, se va
  al lado que se inclina el teléfono y se levanta si se sacude (con menos fuerza que la que suelta las
  agujas). Cae minuto y medio cuando se abre el reloj, se toca o se agita; un poco al empezar cada
  minuto; y sin parar desde las doce menos trece. Entre medias está quieta y no gasta.
- **Papelillos** después de la última, hasta las doce y diez.
- **Cuándo suena.** Con el reloj abierto, siempre, aunque las campanadas horarias estén apagadas o
  sea hora de noche; menos en la mesilla con la noche en silencio, en una llamada o con una alarma
  sonando. Con la app cerrada, solo si las campanadas en segundo plano están puestas, y con las mismas
  horas de silencio de siempre: el teléfono se despierta medio minuto antes, porque los cuartos van
  delante.
- **«Ensayar las campanadas»**, en Ajustes avanzados, para verlo cualquier día en los cuatro relojes:
  las agujas o las cifras se van al último medio minuto del año, pasa todo y vuelven solas.

Lo que cazaron las pruebas por el camino: con la app cerrada, despertado antes de hora, el reloj daba
unas doce corrientes a las 23:59:29; en los relojes sin agujas la nieve no volvía a caer al minuto
siguiente; con un tema oscuro elegido por su nombre y el teléfono en modo claro nevaba blanco sobre
blanco; y al abrir la app las horas eran números un segundo y uvas al siguiente.

Rotas a propósito 182 cosas de lo nuevo, alguna prueba nota las 182; varias, después de escribir la
que faltaba. Seis no las notaba nadie porque sobraban, y se quitaron.

**La suite, pasada como si fuera 31 de diciembre.** Hay pruebas que miran la hora de verdad, así que
se pasaron todas con el reloj de la máquina puesto en Nochevieja: una vez a las cinco de la tarde, con
nieve, y otra desde las doce menos diez, con uvas. Salió un texto de los ajustes que hablaba de «la
esfera» en los relojes que no la tienen, y cuatro pruebas que ese día habrían fallado porque nieva
encima de lo que miran. Ningún choque de la nieve con lo demás.

Suite entera, a día de hoy: 2760 pruebas, y no falla ninguna. Lint: 0 errores y 115 avisos, como en
la 40.38. APK 40.39 (versión 220), 9 071 825 bytes (44 964 más que la 40.38), md5
`5bc7e03719930519b7e7e02fe5fcb085`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).

Lo que queda, y lo que conviene saber:

- **No la ha visto ningún teléfono.** Lo que se ha mirado son dibujos de la propia app en las pruebas.
  Un fotograma de nieve cuesta aquí una décima de milisegundo; en el M31 costará varias veces más, y
  tiene dieciséis.
- **La tele va con retraso**: de cuatro a siete segundos por la TDT y de quince a cuarenta, o más, por
  internet, según [AVPasión](https://www.avpasion.com/tdt-vs-streaming-final-mundial-sin-spoilers/),
  que lo dice sin medirlo. Con los dos al lado, el reloj da las campanadas antes, y el que va en hora
  es él.
- **En horizontal, con el calendario junto al reloj solar o con el planetario junto al globo,** la nieve
  cae por toda la pantalla y la fila de uvas queda en medio, entre los dos: centrada en la esfera
  taparía los números de abajo.

## El planetario canta: la 40.40 (25 de diciembre)

Con las palabras de Eduardo, después de oír la página de Kepler:

> Lo que me ha dado pie a si no podríamos integrar este motor en el orrery para darle sonido
> mientras rotas los planetas. […] Pues sí, claro, prueba a ver.

- **Un planeta cogido canta su canción.** Kepler dio a cada uno una voz en 1619: lo deprisa que va
  visto desde el Sol, más aguda cuanto más corre. Al llevar a Mercurio alrededor sube y baja más de una
  octava; Venus casi no se mueve de su nota. El que se lleva suena delante y los otros cinco detrás. Al
  soltarlo, el acorde se queda un momento y se apaga. La Luna canta aparte, con la Tierra debajo, como en
  la nota al pie de Kepler: «Luna seorsim suam monodiam cantillat, Terris ut cunis assidens». Urano y
  Neptuno no tienen voz: no se conocían.
- **En los viajes también**: con las flechas, la fecha o el Sol. A trescientos años por segundo nadie puede
  seguir una canción, así que los que van demasiado deprisa tararean cerca de su nota media y vuelven a la
  suya según frena, los lentos primero.
- **Los anillos de los que están afinados entre sí se encienden**, cada uno con el color de su planeta, de
  tres en adelante. Con los seis se enciende el Sol y se nota en el dedo, así que un acorde se
  puede encontrar a mano: con Mercurio cogido, un día es un milímetro de anillo.
- **El dedo mantenido en el Sol** lleva a la próxima vez que los seis hacen un acorde: deprisa hasta mes y
  medio antes, y luego cada vez más despacio, para oír cómo se van afinando. La primera es la noche del 11 al
  12 de septiembre de 2075. El planetario enseña diecinueve de las veinte, porque antes del 3000 a. C. no
  tiene planetas; pasada la del 2986 vuelve a la primera, en el 2466 a. C. Debajo de la fecha dice qué
  acorde es; las del 570 y el 617, que llevan la fecha a la romana, con las palabras de Kepler: «Harmonia sex
  planetarum, generis mollis». Donde la fecha va en signos y no queda sitio, lo dice sobre el cielo.
- **Cuándo calla**: en una llamada, mientras dan las campanadas, con una alarma sonando y si hay música
  puesta. No suena al mirar, ni al volver el planetario solo a hoy. De noche, más bajo, como lo demás.
- **En Opciones avanzadas, «Sistema solar»**: «Planetas que cantan» y su volumen, que se oye al moverlo.

Las notas son las de la página ([`regalos/pregunta-de-kepler`](regalos/README.md)), comprobadas contra las
órbitas del JPL en cuatrocientos días al azar: ninguna se va más de un cuarto de centésima de semitono. El
sonido se calcula en el teléfono mientras suena: seis tubos de órgano y la iglesia en la que están.

Lo que cazaron las pruebas por el camino:

- Una llamada con el dedo en un planeta: el coro callaba y volvía a empezar cada quinto de segundo.
- Las luces de un acorde se quedaban encendidas cuando el planetario se iba solo a casa, o pasado el día.
- El eco de la iglesia seguía sonando después de mandarla callar.
- El hilo que canta podía arrancar antes de estar apuntado como el que canta, y marcharse en silencio. Salió
  una vez, con la máquina muy cargada.
- Un teléfono que no pudiera dar una pista de audio la habría pedido sesenta veces por segundo. Ahora, una.

Rotas a propósito 109 cosas de lo nuevo, veintidós no las notaba ninguna prueba. Dieciocho tienen ya la
suya: que un acorde que pasa a toda prisa no cuente, que al encender la pantalla no canten solos, la lámpara y el
tope de volumen del órgano… Las otras cuatro no las notaba nadie porque no se notan, medido, y se quitaron.

Suite entera, a día de hoy: 2820 pruebas. En la última pasada falló una, de las nubes del widget, y era la
prueba la que se adelantaba a sí misma, no el reloj: corregida, y no falla ninguna. Lint: 0 errores y 115
avisos, como en la 40.39. APK 40.40 (versión 221), 9 127 165 bytes (55 340 más que la 40.39), md5
`9467063df0e053b6e4d7482bc556f178`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).

Y en un Android 11 emulado, con el APK que se entrega: mirando el planetario no hay ninguna pista de audio
abierta; al coger a Mercurio y llevarlo un mes, el sistema da una y el coro canta; al soltarlo, se van los
dos. Ningún error. Ahí un segundo de sonido cuesta cuatro de procesador, contra seis milésimas en esta
máquina, así que no sirve para juzgar si suena sin cortes: eso está medido fuera, y falta oírlo en el M31.

Lo que queda, y lo que conviene saber:

- **No la he oído.** Aquí no hay altavoz: está medido (el tono de cada voz, el volumen contra el de las
  campanas, que no haya cortes ni golpes), pero cómo suena en el altavoz de un M31 lo tiene que decir él. Si
  hay que elegir una cosa para mirar, es el retraso entre el dedo y la nota: el sonido lleva 50 ms por
  delante, y los que ponga el teléfono.
- **El volumen es el multimedia**, como el del tic-tac: con el teléfono en silencio también se oye.

## Los rótulos de la alarma, repasados (26 de diciembre)

El propietario:

> Muéstrame los rótulos de la alarma, que era por lo visto un asunto pendiente.

- **El pendiente de la 40.25 ya no lo era.** Dónde van el letrero y la lectura al fijar una hora con el
  teléfono tumbado lo resolvió su idea de la pulsación larga, en la 40.38, y se quedó sin tachar. Dibujadas la
  app de antes y la de ahora en las tres posiciones: antes el letrero pisaba la esfera, o se metía debajo de
  las tarjetas, y el «07:30» caía encima del 6; ahora van al lado y nada pisa nada. Mirados también el digital
  de pie y tumbado, la ventana del globo, y «¿Cuánto dura?» y el recordatorio tumbando el teléfono a medias.
- **Por elegir, visto al mirarlos.** En el digital, al poner cuánto dura una alarma o un recordatorio, el
  rótulo pregunta «¿Cuánto dura?» y los dígitos dicen a qué hora acaba: 08:35, en una de las 08:20 que dura
  quince minutos. El analógico dice las dos cosas (las agujas, cuándo acaba; los números, 00:15) y el globo pone
  «Termina a las». **A:** «Termina a las» también en el digital. **B:** los dígitos dicen lo que dura, 00:15.
  Se le propone la B: contesta a lo que pregunta, y no hay que echar cuentas para poner tres cuartos de hora.
- **Un detalle para la misma tanda:** tumbado, en la tarjeta de una alarma sin nombre, el «dentro de 6 h»
  empieza seis puntos más a la derecha que los días de debajo.

Eligió la B («lo suyo sería B»), y va en la 40.41 con el detalle de los seis puntos.

## Lo que ha ido mirando con la 40.40 en la mano: la 40.41 (26 de diciembre)

Con las palabras de Eduardo, según las iba escribiendo:

> Sigue habiendo fallo entrando por widget si el reloj está seleccionado en otro modo, ya se solucionó, pero ha
> vuelto a aparecer.

- **El widget del tiempo.** Los de los relojes, el planetario y el globo estaban bien; el que quedaba era el del
  tiempo: pedía su tarjeta y ningún reloj que la tuviera, y solo la tiene el analógico. Con otro guardado abría la
  app por donde se hubiera quedado. Ahora presta el analógico para esa visita, como el del planetario presta el
  globo.
- **Y al volver de una visita, el reloj.** Visto en las pantallas del Android emulado, no contado por él: después
  de mirar los planetas por su widget, el icono de la app abría el digital y el solar en el calendario, la tarjeta
  que comparten con el planetario.

> Sí, lo suyo sería B, pero ¿no estaba esta opción de cuánto dura una alarma en los menús? Creo recordar que por
> defecto son 3 min, ¿o me estoy confundiendo de función?

- **En el digital, cuánto dura una cosa se dice como lo que dura**: 00:15, y no la hora a la que acaba. Y una
  duración no da la vuelta como la hora: tirando hacia abajo se para en cero, y no en las 23:53.
- **«La actividad dura».** No se confundía: la de los 3 minutos es «Cuánto suena una alarma», cuánto insiste si nadie
  la atiende. Lo de la ficha es cuánto dura lo que empieza a esa hora, la porción de color de la esfera. Las dos
  decían casi lo mismo, así que la segunda lo dice ahora de otra manera.
- **Los textos que no cabían**: «dentro de…» en las tarjetas sin nombre baja a su propia línea, y el botón
  «Añadir» de la ficha se lee entero, con la letra grande y en los dos idiomas.

> El orrery, intenta darle algo de inercia a los planetas […] si el movimiento es rápido y suelta el planeta; si es
> lento y preciso, dejando el planeta en algún punto en concreto, no gana momento y se ancla.

- **Un planeta lanzado sigue y se para solo.** Por debajo de 120 puntos por segundo el dedo está dejando el planeta
  en un sitio, y ahí se queda, al día; por encima de 600 lo está lanzando; entre medias, un poco. Un dedo que frena
  al final está colocando, y el que rueda al levantarse no lanza. Tocarlo lo para, y no hace nada más.

> Moviéndolos solo un poquito el eco dura demasiado, varios movimientos de seguido solapan el sonido. La idea es
> darle cuerpo con el sonido, no ser extremadamente realistas.

- **Con el dedo, los planetas suenan cerca y mientras se mueven**: en una habitación y no en una iglesia, más
  fuerte cuanto más deprisa, y se callan una décima después de parar. Entre dos movimientos seguidos el sonido bajaba
  2 decibelios; ahora, 57. Con las flechas y en los viajes cantan como antes, que así le gustaba.
- **Más bajo de fábrica** (65 de 100 en vez de 85, 8 decibelios menos) y menos agudo. El que ya lo hubiera movido
  conserva el suyo.
- **El volumen, donde se encuentre**: en la primera página de los ajustes con el globo elegido, bajo «Sistema
  solar». Estaba en las opciones avanzadas y no lo encontró.

> Dichas flechas, ¿son dos líneas solapadas? Me da la sensación de que la punta es algo más luminosa, pero puede
> ser cosa mía.

- **Tenía razón**: dos líneas medio transparentes, una encima de otra en la punta, que brillaba un 83 % donde el
  resto un 59 %. Son un solo trazo.

> Al ajustar la posición de la Luna desde el orrery el globo pendula como un loco tratando de encontrar su
> posición.

- **El globo tiene peso.** Se preguntaba en cada fotograma si el cielo iba demasiado deprisa para seguirlo, y con el
  temblor de un dedo la respuesta cambiaba doce veces por segundo. Echando la Luna una semana atrás, el mundo cambiaba
  de sentido cinco veces y daba saltos de hasta 20 grados en un fotograma; ahora ninguna, y 3,7 como mucho.

> No se puede hacer zoom en el noctulabio; en calendario|noctulabio el radio del mismo es mayor. Y si el
> seguimiento a lo Sky Maps se activaba con «hold it in your hands», pues no me funciona.

- **El noctulabio sigue al teléfono en cuanto se mueve en la mano.** No estaba roto: solo despertaba con la
  espalda del teléfono por encima del horizonte, y nada lo decía. Tumbado en la mesa, o apoyado y quieto seis
  segundos, se queda dando la hora. Una flecha lleva hacia la Polar.
- **Dos dedos lo abren** hasta que el cielo llena la pantalla, y dos toques lo devuelven a su tamaño. El tamaño se
  recuerda. De día un reloj solar se lee en el borde, y se para ahí.
- **De noche, tan grande de pie como junto al calendario.** Se hacía más pequeño por la brújula que lo rodea de
  día, y de noche no hay.

> Tontería, pero cuando las agujas se caen desaparece el glow in the dark.

- **La pintura cae con las agujas** y brilla donde estén, giradas como estén.

Rotas a propósito 71 cosas de lo nuevo, ocho no las notaba ninguna prueba al principio. Seis tienen ya la suya:
que el icono, después de una visita por un widget, abra el reloj que se tenía puesto; que un dedo que rueda al
levantarse no lance un planeta… Las otras dos no las notaba nadie porque daban lo mismo, y se quitaron.

Suite entera, a día de hoy: 2880 pruebas. En la última pasada falló una, la de la pintura de las agujas
caídas, y era la prueba: la aguja de las horas había rodado hasta debajo de los números que dan la hora mientras no
hay agujas. Corregida, y no falla ninguna. Lint: 0 errores, y los mismos 115 avisos. APK 40.41 (versión 222),
9 141 885 bytes (14 720 más que la 40.40), md5 `1e5d695a3fbb15f5ae7ce51adeb09ee2`, firmado con la misma clave de
siempre (CN=Weird Clock, O=EM-87).

Lo que queda, y lo que conviene saber:

- **Aún no la ha visto ningún teléfono.** El noctulabio en la mano y el planeta que se lanza están medidos con
  dedos y giros fingidos, hechos con los números de un sensor de verdad, pero cómo se sienten lo dirá el M31.
- **El sonido con el dedo está medido, no oído.** Es bastante más corto y más bajo que antes; si ahora se queda
  corto, es una sola cifra.
- **El tamaño del noctulabio se recuerda.** Si algún día aparece muy grande, dos toques lo devuelven a su sitio.
- **Lo siguiente, encargado ya**: el reloj del electrón escondido tras la versión, la ayuda para los gestos, las
  nubes que cambian de mapa sin salto, el globo a la altura del salvapantallas del iPhone, y el planetario desde el
  nacimiento del universo hasta su final.

## Un electrón, un dedo que enseña y la luz de la Luna: la 40.42 (26 de diciembre)

> Mira a ver si puedes incluir el reloj de electrón que me regalaste en la opción que actualmente cubre el contador
> de BPM, haciendo click en la versión, a modo de reloj oculto […] Incluye también explicación de su lectura porque a
> cualquiera le pilla desprevenido. […] En el reloj «atómico» no incluyas el haiku de Papá Noel.

- **Siete toques en la versión abren un reloj con un solo electrón**, a tamaño natural: 47 milímetros, que es lo que
  tiene que medir el anillo para que la ecuación de Schrödinger lo devuelva entero cada minuto. El teléfono la
  resuelve mientras se mira. El contador de BPM ya no está; el haiku tampoco.
- **Debajo, cómo se lee**: qué está haciendo en cada segundo, las diez y veinte en cuatro momentos, por qué se junta,
  por qué sabe qué segundos son primos, y qué hay de verdad en ello y qué no. Se comprueba con una moneda de 2 euros.

> Procede también con la ayuda para los gestos, que me da que va a ser un trabajo considerable, son muchas opciones.

- **«Gestos», el dedo de arriba a la derecha en los ajustes**, desde cualquiera de sus páginas. Son 45, repartidos en
  diez partes, y empieza por el reloj que se lleva puesto. Los hace un dedo dibujado, sobre el reloj de verdad y no
  sobre un vídeo, con una frase debajo. Si se pone el dedo propio, el reloj responde al propio; al quitarlo, sigue
  enseñando. El orden de las filas de los ajustes no se ha tocado.
- **Haciéndola apareció un fallo de la app**: un número con una aguja cerca no respondía al toque. Con las tres
  agujas en marcha, en cualquier momento, le pasaba a cerca de un tercio de los doce. Corregido.
- **No están en ella**: el reloj de arena que flota sobre otras apps, la tarjeta del tiempo por dentro, y la barra de
  las horas de noche en los ajustes.

> ¿Aún queda algún problema con el velo lunar?

- **Quedaban dos, medidos en 32 noches del satélite de la NASA.** El velo era el mismo en todo el lado de la noche
  donde ella está fuera, y todavía un poco después de ponerse, con un borde que se veía; ahora adelgaza según baja: a
  40 grados de altura es el 72 % del que da en lo alto, a 12 grados el 31 %. Y entre media y llena daba hasta un
  tercio de más.

> ¿Te encuentras a gusto con el reloj de arena? Especialmente teniendo en cuenta el nivel matemático y de exigencia de
> esta app.

- **Como reloj, sí; como arena, no.** Medido en una cuenta de 3 minutos y en otra de una hora. La que queda arriba es
  la que toca, con un grano de diferencia como mucho entre 3.758. Lo demás:
  - Arriba hace un montículo sobre el cuello, donde en uno de verdad hay un embudo.
  - El montón de abajo se planta a 41 grados en la cuenta de 3 minutos y a 11 en la de una hora. La arena seca se
    planta siempre a lo mismo, a unos 34.
  - Un grano tarda 2,9 segundos del cuello al fondo, siempre a la misma velocidad. En un cristal de ese tamaño es una
    décima, y acelerando.
  - Baja como si el cristal fuera una lámina y no estuviera torneado: con un 10 % por caer está al 36 % de la altura,
    y en uno de verdad estaría al 49 % y se vaciaría de golpe al final.
- **Propuesto entonces, y hecho en la 40.44**: arena nueva, por volumen, con su embudo, su ángulo y su chorro en caída
  libre, y rayas de minutos en el cristal.

Rotas a propósito 52 cosas de lo nuevo, ocho no las notaba ninguna prueba al principio. Seis tienen ya la suya: que al
girar el teléfono de verdad la ayuda siga donde iba, y con las palabras al lado del reloj… Las otras dos no las notaba
nadie porque daban lo mismo: una sobraba y se quitó.

Suite entera: 2945 pruebas. La pasada larga dejó cuatro sin pasar, y las cuatro están corregidas: una nota suelta de lo
que describía, una prueba que cambiaba la zona horaria por su cuenta, **dos textos en español que no cabían en su fila de
los ajustes** («Reloj blando, como los de Dalí» ahora es «Reloj blando, a lo Dalí», y el de alinear el reloj de sol tiene
una línea menos), y una aguja de la ayuda que no volvía a la hora, que era de la prueba y no de la app: otra anterior
dejaba un muelle a medias, y desde entonces no se movía ninguno. Las de los textos en español no estaban en ninguna de las
listas con que se pasa la suite; ahora sí, y se ha comprobado que no falta ninguna más. Tras los últimos arreglos se han
vuelto a pasar las 61 que los tocan, no la suite entera.

Lint dio un error: los títulos de la página del electrón solo lo eran, para quien la recorre de oído, desde Android 9.
Ahora lo son en todos. Quedan 0 errores y 117 avisos, dos más que en la 40.41. APK 40.42 (versión 223), 9 323 646 bytes
(181 761 más que la 40.41), md5 `4644167bf8a4ee3bd13c1bf445758abe`, firmado con la misma clave de siempre (CN=Weird
Clock, O=EM-87).

Lo que queda, y lo que conviene saber:

- **Aún no la ha visto ningún teléfono.** Que el anillo del electrón mida 47 milímetros depende de que el M31 diga la
  verdad sobre su pantalla: la moneda de 2 euros lo comprueba.
- **Los números con una aguja cerca.** Si alguna vez parecía que la app no hacía caso al tocar uno, era esto.
- **Lo siguiente, encargado ya**: las nubes que cambian de mapa sin salto, el globo a la altura del salvapantallas del
  iPhone, y el planetario desde el nacimiento del universo hasta su final. Mirando lo primero ha aparecido otra cosa: el
  globo llevado hacia atrás se pone las nubes de un día antes del que enseña. Se arregla con ello.

## Nubes que viajan y un globo con bulto: la 40.43 (28 de diciembre)

> Intenta hacer transiciones en las nubes cuando cambie de mapa, en los 90 se puso de moda una técnica llamada
> morphing para «cambiar la cara de una persona a otra», podría venir muy bien para transformar un mapa de nubes a
> otro sin salto, especialmente útil en el modo horario ya que los mapas se parecen bastante y conseguirías un
> desarrollo bastante aproximado al real.

- **Entre una hora y la siguiente, las nubes van con su viento.** Se busca adónde ha ido cada banco de una foto a otra
  y se lleva hasta el minuto que enseña el reloj; pasada la última foto, siguen como iban. Comprobado quitando una hora
  y rehaciéndola con las de al lado: se equivoca en 7 de 255, y un fundido en 10. Dejar la hora anterior, en 16.
- **Entre un día y el siguiente también**, con las fotos diarias. Con «la propia foto de ayer», el día nuevo entra con
  la noche: cada sitio lleva la foto que se le hizo más cerca de ese instante.
- **El globo parado cambia de nubes en un segundo**, y no de golpe.
- **Un fallo que salió mirando esto**: llevado a un día pasado se ponía la foto del día anterior. Ya lleva la suya.
- **Lo que ya está hecho se conserva** al actualizar la app, y por wifi se bajan todas las horas de una vez.

> Si se te ocurre alguna mejora que pueda poner a la altura el globo con el salvapantallas del iPhone […] te he visto
> haciendo tantos trucos que te veo capaz de incluir algún detalle aún no considerado.

- **Gira con el dedo y no a saltos.** Se pintaba cada grado y medio, seis puntos de pantalla cada vez. Lo pintado se
  estira ahora sobre una red, que es lo que hacen los cascos de realidad virtual cuando la imagen siguiente llega
  tarde: 1,4 puntos como mucho, y nueve pinturas donde había veintisiete.
- **Montañas con el sol de verdad.** Alturas de la NOAA (ETOPO1) y luz según por dónde da el sol: al amanecer brilla una
  ladera de los Andes y al atardecer la otra. Están exageradas ocho veces, como en un globo en relieve; a escala no se
  vería ninguna.
- **El borde es aire.** De día, azul. De noche, en vez de la línea gris, la luz verde que da el aire por sí solo a cien
  kilómetros, la de las fotos de la estación espacial. Junto al lado de día es muchísimo más viva que en la realidad.
- **Detrás están las estrellas que hay**: las novecientas del noctulabio, cada una donde está ese día y de su color.
  El mundo gira por delante y ellas no. La Luna pasa por detrás una vez al mes, con su fase. Con su interruptor,
  «Estrellas detrás del mundo», encendido de fábrica. Ninguna cámara las sacaría con el mundo al sol: son miles de
  veces más débiles que él.

Y un fallo que ha salido haciendo la hoja de aspectos para el tráiler, y que llevaba ahí desde agosto: **con «Sombras en
las agujas» encendida, una esfera con lados tenía un disco gris por fuera**. La luz del vientre y del bisel se pintaba
siempre redonda y antes de recortar a la forma: en la triangular caían por fuera más del doble de puntos que por dentro, y
en el widget lo mismo. Ahora cada lado tiene su propio bisel, con la luz que le toca por hacia dónde mira.

Rotas a propósito 58 cosas de lo nuevo. Cinco no las notaba ninguna prueba al principio y ya tienen la suya; y una da
igual rota, porque el mundo se pinta encima.

Suite entera: 3018 pruebas. Cuatro no pasaron a la primera, y dos de ellas acertaban: **con el planetario al lado, en
horizontal, el globo llenaba de estrellas solo su mitad**, y eso vuelve a pintar por el medio la raya que se quitó en su
día. Con el planetario al lado ya no las tiene. Las otras dos describían el globo de antes, sin montañas y sin luz de
noche. Después de corregirlas se han repetido las 48 clases de pruebas que tocan el globo, y tras lo del bisel las 19 que
pintan esferas y widgets; no la suite entera.

Lint: 0 errores y 117 avisos, como en la 40.42. APK 40.43 (versión 224), 9 661 203 bytes (337 557 más que la 40.42, casi
todo el mapa de alturas), md5 `f448d7892dfca1cf3f581095a2972ab2`, firmado con la misma clave de siempre (CN=Weird Clock,
O=EM-87).

Lo que queda, y lo que conviene saber:

- **Aún no la ha visto ningún teléfono.** Aquí, cada paso del globo cuesta medio milisegundo más que antes, como mucho;
  en el M31 está por medir.
- **La primera vez, «En directo» por wifi baja todas las horas de una vez.** Con datos, de tres en tres, como hasta ahora.
- **De noche, sobre el océano del Sur**, más de la cuarta parte de las nubes bajas siguen sin verse en «En directo»:
  el satélite no las distingue del mar.
- **Los widgets** no llevan estrellas ni luz de noche: detrás tienen el fondo de pantalla, no el espacio.
- **Lo siguiente**: el informe para el tráiler (de dónde sale la hora y qué animaciones van por su cuenta), que es solo
  leer. Después, el planetario desde el nacimiento del universo hasta su final.

## Arena de verdad, y agujas que descansan: la 40.44 (29 de diciembre)

> Lo que tú prefieras. *(Sobre rehacer la arena antes de grabarla para el tráiler.)*

- **La arena va por volumen**, como en un cristal torneado: con un 10 % por caer está donde estaría en uno de verdad, y al
  final se vacía de golpe. La cuenta sigue saliendo, sin perder un grano.
- **Embudo arriba y montón abajo a 34 grados**, los mismos en una cuenta de un minuto que en una de una hora. Antes eran 41
  y 11.
- **Cae en lo que se tarda en caer**: 47 milímetros en una décima de segundo, y acelerando. Antes eran casi tres segundos.
- **Hay rayas de minutos en el cristal.**
- **Inclinada resbala hasta que se tiene; de lado se para y lo dice; dada la vuelta, lo que había caído es lo que queda.**
- **Los relojes de arena pequeños**, el del widget y el que flota, también van por volumen: tenían el nivel de una lámina.

> No vendrían mal tomas al menos de las manecillas rompiéndose tampoco.

- **Las agujas caídas se quedan quietas.** Mirando esa toma a cámara lenta se vio que no paraban nunca: temblaban tres
  puntos de pantalla por fotograma, y la esfera se pintaba sesenta veces por segundo para eso, mientras hubiera una en el
  suelo. Ahora cada pieza pesa, hace palanca y roza como la suya: todas abajo en 0,67 segundos y quietas en 1,3.
- **Al inclinar el teléfono más de tres grados despiertan** y van adonde toca. Quietas no gastan nada.
- Comprobado con siete mil caídas en cajas de cinco formas: todas descansan, la más lenta en 4,4 segundos, y ninguna se
  sale.

Y un fallo que solo se veía del 29 al 31 de cada mes: **la ayuda del calendario tocaba el día 28**, que esos días ya ha
pasado, y no se abría nada.

Rotas a propósito 17 cosas de lo nuevo. Tres no las notaba ninguna prueba al principio y ya tienen la suya.

Suite entera: 3046 pruebas, 0 fallos. Lint: 0 errores y 117 avisos, como en la 40.43. APK 40.44 (versión 225), 9 678 851 bytes, md5
`86a69560d7e6d9add78e106160c93406`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).

Lo que queda, y lo que conviene saber:

- **Aún no la ha visto ningún teléfono.** Aquí, un fotograma con diecisiete piezas en el suelo cuesta una décima de
  milisegundo.
- **Las 27 tomas del tráiler están grabadas**, con el modo demo en su rama (`trailer-demo`): nada de eso está en la app.
- **Lo siguiente**: el planetario desde el nacimiento del universo hasta su final.

## Todo el tiempo que hay: la 40.45 (29 de diciembre)

> Es una locura, pero estaría bien incluir tiempo prehistórico en orrery, es decir, llegar hasta el nacimiento del
> universo, lógicamente pasada la prehistoria necesitaríamos una progresión del tiempo logarítmica, ya que pasamos a mover
> millones de años […] pero también deberíamos hacer el final de la vida del universo, viendo cómo el Sol se apaga y se
> transforma en enana […] y sería un buen toque, que al llegar al final o al principio, se reiniciara como marca la teoría
> vigente, es decir, empieza en blanco, y acaba en negro.

- **Pasado el último siglo, la flecha sigue.** Dieciocho paradas hacia atrás, hasta el principio, y doce hacia delante,
  hasta que no queda nada. Entre una y la siguiente los años van por proporciones: de 300 000 a 66 millones es un paso.
- **Alrededor hay un anillo de puntos que es todo el tiempo**: hoy arriba, el pasado a la izquierda, el futuro a la
  derecha, y los dos extremos se tocan abajo. Se toca un punto y va; se lleva con el dedo y va detrás. El Sol trae a casa.
- **Con la flecha mantenida se da la vuelta entera en 29 segundos**, más despacio en cada parada para que se lea.
- **Empieza en blanco y acaba en negro, y del negro se pasa al blanco.** Pero eso no lo dice la teoría aceptada: es una
  conjetura de Penrose, y el texto de esa parada lo cuenta así.
- **Cada parada se ve y se cuenta.** El mundo al que le pasa algo se acerca como un globo con su propio mapa: el choque que
  hizo la Luna, la roca del Yucatán sobre la costa de entonces, el Sol gigante que se va comiendo planetas.
- **Los mapas** de hace 540 y 66 millones de años son de una reconstrucción publicada, y la app dice de quién. Los de Marte,
  Mercurio, la Luna y Júpiter, de la NASA. Los demás son inventados, porque no hay de dónde sacarlos.
- **Dónde está**: en el globo, tarjeta de los planetas: con las flechas, pasado el último siglo; en Ajustes › Sistema
  solar › «Todo el tiempo»; y en la ayuda, que lo enseña.

> Hay también meteoritos famosos impactando con otros planetas del sistema solar, debería hacerte un repaso histórico
> preciso.

- **El repaso está en [`docs/TIEMPO.md`](docs/TIEMPO.md)**: cada suceso con su fecha, su fuente y lo que se discute.
- **Los cinco choques que tienen día** están en el calendario: Tunguska (1908), el cometa Shoemaker-Levy 9 contra Júpiter
  (1994), el que encontró un aficionado en Júpiter (2009), Cheliábinsk (2013) y el que notó un robot en Marte (2021). Al
  llegar a ese día se ve caer. Las flechas se paran en 1908 y en 1994.
- **Los once trozos mayores del cometa caen a sus horas**, con la semana en cuatro segundos, y dejan las marcas a la escala
  de las fotos del Hubble. Lo que no es de verdad es el giro: Júpiter daría trece vueltas en esos cuatro segundos.

Y un fallo viejo que salió con esto: **al sacudir el planetario caían tres agujas de reloj invisibles**, y los planetas se
posaban en ellas.

Rotas a propósito 30 cosas de lo nuevo. Tres no las notaba ninguna prueba al principio y ya tienen la suya.

Suite entera: 3 109 pruebas, 0 fallos. Lint: 0 errores y 117 avisos. APK 40.45 (versión 226), 9 902 560 bytes, md5
`c92adb3740537f77c1eedc07beaeb5ff`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).

Lo que queda, y lo que conviene saber:

- **Aún no la ha visto ningún teléfono.** Aquí, pintar un globo de esos cuesta menos de un milisegundo; en el M31 está por
  medir.
- **En horizontal, y al lado del globo**, no hay sitio debajo para el texto: sale sobre el cielo y se va a los trece
  segundos. Si se toca el mundo, vuelve.
- **La vida del Sol y la de las estrellas** salen de un cálculo cada una; hay otros, y dan fechas algo distintas.

## Qué sabe el reloj de dónde vives: la 40.46 (29 de diciembre)

> Si te quedas sin diversión igual es hora de ir empezando con el módulo ETA para dejarlo listo para la auditoría de
> seguridad.

Para saber si el teléfono duerme en casa, el reloj aprende dónde vive. Esta versión no enseña nada nuevo: guarda menos,
durante menos tiempo, y no deja que salga del teléfono.

- **Ya no guarda posiciones.** Antes apuntaba las de cuatro meses, con todos sus decimales. Ahora mira cada una, apunta en
  qué sitio cae y la suelta. De cada sitio quedan su manzana, cuántas noches y el último día: una semana son 91 bytes.
- **Donde solo estás de día no se guarda.** Ni el trabajo ni el médico: un sitio empieza con una noche.
- **A los treinta días sin volver a un sitio, se olvida**, aunque nadie abra el reloj y aunque el teléfono estuviera apagado
  ese día. Lo mismo con el tiempo que hacía, que también dice dónde estabas.
- **Nada de eso va en ninguna copia.** La última posición, al metro, y el tiempo iban en la que Android manda a la cuenta de
  Google; la posición, además, en la del propio reloj. Ahora están en un archivo que no se copia, y la posición, redondeada
  a un kilómetro. Eso mueve una puesta de sol dos o tres segundos.
- **Al apagar el tiempo se borra el que había.** El código decía que lo hacía, y no lo hacía.
- **La nota de un fallo** decía que nada de ella salía del teléfono, y también iba en la copia de Google. Ya no.
- **Dónde está**: en las opciones demasiado avanzadas, «Dónde vives» dice cuántos sitios recuerda. Al tocarla, ofrece
  olvidarlo todo.
- **Adelantar la hora a mano para probar no borra nada**: los días los cuenta el reloj interno del teléfono, que no se puede
  cambiar. Si a la semana la hora sigue donde la pusiste, se la cree.

Rotas a propósito 45 cosas de lo nuevo. Cinco no las notaba ninguna prueba al principio y ya tienen la suya.

Probada en un teléfono emulado con Android 11, puesta encima de una 40.45 que ya sabía dónde vivía. La posición, el tiempo y
la clave de IFTTT ya no están en la copia que se lleva Android, y la casa sigue siendo la misma. Ahí salieron dos fallos que
ninguna prueba había visto, y están arreglados: la nota de un fallo seguía en la copia hasta que alguien la leyera, y para
avisar de lo que caduca Android se tomaba hasta veintidós días más. Ahora, una hora.

Suite entera: 3 132 pruebas, 0 fallos. Lint: 0 errores y 117 avisos. APK 40.46 (versión 227), 9 910 736 bytes, md5
`e257936a658cdb1a8003a59ea24e8a16`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).

Lo que queda, y lo que conviene saber:

- **Aún no la ha visto ningún teléfono de verdad.** Al instalarla encima, lo aprendido se conserva: se pasa a la forma nueva
  y lo viejo se borra.
- **Más de treinta días fuera de casa** y la olvida. La vuelve a aprender en tres noches, o en más si se ha dormido semanas
  en otro sitio.
- **En una mudanza**, la casa vieja lo sigue siendo 17 noches, y la nueva lo es a partir de la 29.
- **La posición con la que trabaja no caduca** a los treinta días, solo cambia: sin ella, los widgets de quien no abre el
  reloj se quedarían sin tiempo y sin atardecer. **Por decidir** si aun así debe caducar.
- **Si se fuerza la detención de la app**, Android no la deja hacer nada hasta que se abra. Borrar lo caducado espera a eso.
- **En las copias siguen yendo** las alarmas, los recordatorios, el cumpleaños y el ciclo. **Por decidir** si el ciclo debe
  quedarse en el teléfono.

## Una muralla: la 40.47 (30 de diciembre)

> El castillo es un módulo aislado. El resto de la app solo conoce tres operaciones: guardar, abrir y borrar todo.

Desde la 40.46, lo que el reloj sabe de dónde vives no sale del teléfono. Ahora, además, va cifrado. Es la segunda capa de tu
castillo, y esta versión no trae nada más.

- **La llave no sale del chip de seguridad.** El archivo, copiado a otro teléfono o en manos de cualquiera, no dice nada: ni
  siquiera cuántos sitios hay, porque ocupa lo mismo uno que siete.
- **Con un solo byte cambiado no se abre nada.** Se borra y se vuelve a aprender en tres noches. El reloj, mientras, funciona
  igual.
- **Al olvidar se destruye también la llave**, así que una copia vieja del archivo tampoco se abriría.
- **Sin nada aprendido no hay ni archivo ni llave.**
- **Un teléfono sin zona segura no guarda nada.** Lo aprendido dura lo que el reloj esté en marcha. «Dónde vives», en las
  opciones demasiado avanzadas, dice cuál es tu caso.
- **El segundero no espera al chip**, que tarda lo suyo: se le pregunta aparte.
- **El cifrado es AES-256-GCM, el que trae Android**, y no una biblioteca nueva. Tu documento ponía Tink como ejemplo; el de
  amenazas pide las menos dependencias posibles.

Rotas a propósito 31 cosas de lo nuevo. Todas se notaron; una, solo después de corregir la prueba que debía notarla, que no tenía nada que borrar.

En un teléfono emulado (Android 11), con las noches que dejaba la 40.45 y la 40.46 puesta encima:

- **Al instalar esta**, lo aprendido queda cifrado: ni una palabra legible en el archivo, nada en claro en ningún otro, y su llave
  en el almacén de Android. Cerrado y vuelto a abrir, el reloj sigue sabiendo dónde vives. Al olvidar desaparecen el archivo y la
  llave. Ese teléfono no tiene chip, así que para esta parte llevaba un reloj hecho aparte, que se cree cualquier llave.
- **Con el reloj de verdad**, el mismo teléfono no guarda nada: sabe dónde vives mientras está en marcha, y al cerrarlo y abrirlo
  empieza de cero.
- **Así se vio el último fallo:** un teléfono que dejara de tener zona segura habría seguido guardando, mientras «Dónde vives»
  decía que no. Ahora lee lo que había por última vez y borra el archivo y la llave.

Suite entera: 3 153 pruebas, 0 fallos. Lint: 0 errores y 117 avisos. APK 40.47 (versión 228), 9 916 732 bytes, md5
`d0db11b83289a5380a825f70532df62e`, firmado con la misma clave de siempre (CN=Weird Clock, O=EM-87).

Lo que queda, y lo que conviene saber:

- **El castillo estaba previsto para enero**, después de los idiomas. Por eso va en una versión aparte: quien no quiera
  adelantarlo se queda en la 40.46 y no pierde nada.
- **Al pasar de la 40.46 a esta** la casa se conserva: se cifra en cuanto se instala.
- **Ningún chip de verdad la ha probado todavía.** Si el del teléfono falla, el reloj espera tres días, borra lo que no puede
  abrir y vuelve a aprender.
- **La posición con la que trabaja**, redondeada a un kilómetro, sigue sin cifrar en el archivo que no se copia: la leen los
  widgets a cada rato. **Por decidir**, junto con si debe caducar.
- **Anotado para después del segundo vídeo: una aguja caída puede quedarse de pie sobre la punta.** Se vio al grabar el
  tráiler. Lo que no se mueve en un cuarto de segundo se da por dormido, y una aguja casi en equilibrio no se mueve
  (`DialDebris.kt`). Primero, la prueba: de pie y con un grado de inclinación tiene que acabar tumbada, sin que vuelvan a
  temblar las que ya descansan.
- **Anotado para la app, sin tocar nada todavía (30 de diciembre).** Salió al preparar el segundo vídeo:
  1. **La aurora viene apagada de fábrica.** «Luces nocturnas» empieza en «Ninguna», y además solo se ve con el tiempo
     activado.
  2. **Sin ubicación, el reloj de sol usa la longitud de Greenwich.** Conviene avisar en pantalla.
- **El tráiler se grabó con el estado `544c661`** de `trailer-demo` (app 40.44). Si hay que repetir una toma, se parte de ahí. La
  etiqueta `trailer-v3` está por poner, porque desde la sesión solo se pueden subir ramas:
  `git tag trailer-v3 544c661 && git push origin trailer-v3`.
- **El segundo vídeo está grabado en la misma rama**, ya con la 40.47 (`AnswersTest.kt`): las quince tomas de la versión 2
  del encargo, medidas en los propios vídeos. Estado `dc14f77`. La caída de las manecillas (toma 10) no sale dos veces
  igual: si se repite, hay que volver a mirarla.

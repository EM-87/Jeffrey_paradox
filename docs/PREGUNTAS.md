# Weird Clock — Preguntas abiertas (diciembre 2026)

## Cómo se usa este archivo

* Va en el repo como `docs/PREGUNTAS.md`.
* Parte A: ya la ha respondido Eduardo (21 dic). Donde contestó «no caigo» o «revisa el código», la pregunta pasa a Code (marcado con →).
* Parte B: la responde Code. Va en dos bloques:
  * B-Navidad: esta semana. Es lo único urgente.
  * B-Enero: auditoría para Play. No empieces este bloque hasta cerrar el APK navideño.
* Aviso para Code: varias preguntas de este documento se redactaron con una idea equivocada de la app (cards, modos, modo exposición). Empieza por B0 y corrige esas suposiciones antes de responder nada más. Si una pregunta no tiene sentido para la app real, dilo y pasa a la siguiente.
* No implementar nada a partir de este archivo hasta que Eduardo revise las respuestas. No hay funciones nuevas fuera de las que Eduardo pide en A2.1 y A2.7. La lista v41 sigue cerrada.
* Nunca escribir aquí contraseñas, claves API ni la ruta del keystore.

## PARTE A — Eduardo (respondida el 21 de diciembre)

### A1. APK navideño

A1.1 — Fecha de envío. Respuesta: Hay hasta el día 1. (El APK tiene que estar instalado antes de las campanadas del 31.)

A1.2 — Lo imprescindible. Respuesta: Lo que se ve y el flujo de programa principal.

A1.3 — ¿Se ocultan con un interruptor las funciones que fallan? Respuesta: No. Se arregla todo lo que se sepa que está mal.

A1.4 — Móviles de la familia. Respuesta: Pendiente (en otro momento).

A1.5 — Actualizaciones. Respuesta: Aviso yo. La app no hace nada.

A1.6 — Canal de fallos. Respuesta: La familia no va a reportar nada. (Consecuencia: los bugs que no encontremos antes del día 31 no los va a ver nadie.)

### A2. Bugs que ve Eduardo

A2.1 — Fallos y cambios pedidos. Respuesta:

1. Marks on the dial: añadir 8 como opción.
2. «Test the bells» no suena.
3. El analógico en horizontal pierde el glow in the dark.
4. Hace falta un modo nocturno para las alarmas y el calendario en modo exposición: dan mucha luz por tanto gris, al menos en el analógico. → Code: B-N1.

A2.2 — Reloj mundial del hemisférico. Respuesta: sin detallar. → Code: B-N2.

A2.3 — Otros cruces que fallan. Respuesta: sin detallar. → Code: B-N3.

A2.4 — Ticks durante el gesto de alarma y cian del modo «ambas». Respuesta: No caigo. → Code: B-N4.

A2.5 — La Luna salta unos 7° al soltarla. Respuesta: No caigo. → Code: B-N4.

A2.6 — Exponente del velo lunar. Respuesta: El velo lunar está un poco fuerte. Eduardo enviará capturas cuando se le pidan. → Code: B-N4.

A2.7 — Mapa base estacional. Respuesta: Se ve bien, pero debería predescargar los mapas del año pasado. → Code: B-N4.

### A3. Producto

A3.1 — Cards actuales. Respuesta (Eduardo): calendario, reloj y alarma en 3 facewatch; calendario, reloj de sol y reloj de arena en la que queda; además la tarjeta del clima y los modos horizontales, que según cuál son una card o tres. → Code: B0.

A3.2 — Modo exposición. Respuesta (Eduardo): nace de la necesidad del reloj digital de poner el móvil en horizontal en la mesilla de noche. Se entra girando el móvil a horizontal. Tiene muchas propiedades especiales. → Code: B0.

A3.3 — ¿Tarjeta del clima terminada? Respuesta: Ya lo está. → Code lo confirma en B0.

A3.4 — Planetario al hemisférico. Respuesta: No caigo. (Por defecto: no se mueve. Se aplaza a después de Play.)

A3.5 — Manual o ayuda para quien no conoce los gestos. Respuesta: Sí, es necesario, pero no para la versión navideña. → Hecha en la 40.42: «Gestos», arriba a la derecha en los ajustes.

A3.6 — Aprendizaje de hábitos de despertar. Respuesta: Creo que todavía no existe. → Code: B0.

A3.7 — Aviso diario de auroras. Respuesta: Ya se puede quitar; las auroras funcionan. (Hecho: tarea borrada el 21 de diciembre.)

A3.8 — Fotos del cuaderno. Respuesta: Más adelante.

### A4. Firma

A4.1 — Keystore. Respuesta: Todavía no existe.

A4.2 — ¿APK antiguos instalados en la familia? Respuesta: No.

A4.3 — Firmar el APK navideño con la clave definitiva. Respuesta: De momento da igual. → Code: B-N5 (solo informar del coste).

A4.4 — applicationId. Respuesta: No caigo. → Code: B-E1.

### A5. Publicación (enero)

A5.1 — Plan para los 12 testers. Respuesta: Promoción publicitaria para conseguir 100 usuarios inerciales. Nota: antes de producción solo existe la prueba cerrada, así que la publicidad tendría que llevar al enlace de opt-in de la prueba. Google rechaza las pruebas en las que los testers no usan la app; a «usuarios inerciales» que instalan y no abren la app podría pasarles eso. A revisar en enero.

A5.2 — Tipo de cuenta. Respuesta: Personal.

A5.3 — Monetización. Respuesta: Sin decidir. (Por defecto: gratis, sin anuncios.)

A5.4 — Nombre en la tienda. Respuesta: Posiblemente «Weird Clock».

A5.5 — Idiomas y países. Respuesta: De momento solo español; añadir más idiomas entorpece el desarrollo.

A5.6 — Política de privacidad y email. Respuesta: De momento, nada.

### A6. Arquitectura

Retirada: las preguntas partían de una idea errónea de la app. Code opina sobre la estructura en B-E6, después de B0.

## PARTE B — Code

### B-NAVIDAD (esta semana)

**B0 — Describe la app tal como es (lo primero).** Pantallas, cards y su posición, modos (vertical, horizontal, exposición) y las propiedades especiales del modo exposición, el estado de la tarjeta del clima y si existe algún aprendizaje de hábitos de despertar. Señala cualquier suposición errónea de este documento.

Respuesta (leída del código el 22 de diciembre, versión 40.27 en curso):

* **Esferas.** Cuatro, una a la vez, elegida en Ajustes: analógica, digital, reloj de sol y hemisférica (el globo). Lo que el documento llama «facewatch» son estas esferas.
* **Tarjetas.** Una rejilla de siete, las mismas posiciones para todas las esferas:
  * fila central: **calendario** (izquierda), **reloj** (centro, donde abre la app), **alarmas** (derecha). En el reloj de sol, que no tiene alarmas, la derecha es el **reloj de arena**. En el hemisférico, el sitio del calendario lo ocupa el **planetario**, que es también su calendario;
  * fila de abajo: **cronómetro** (bajo el reloj) y **cuenta atrás** (a su derecha). Solo en vertical;
  * **tiempo (clima)**: encima del calendario, pero «tras una puerta». No se llega deslizando: se abre tocando la ficha del cielo de la esfera y se sale con esa misma ficha, el botón del reloj o «atrás».
* **Vertical.** La rejilla: se desliza a izquierda y derecha entre calendario, reloj y alarmas (o arena), y hacia abajo a los cronógrafos.
* **Horizontal.** No es un solo «modo exposición», sino un comportamiento distinto por esfera:
  * analógica: exposición en tres posiciones que se pasan deslizando (calendario|reloj, reloj centrado, reloj|alarmas), con física «pegajosa». Al tumbar desde el reloj va a la última posición usada (la primera vez, reloj centrado); desde el calendario, a calendario|reloj; desde las alarmas, a reloj|alarmas;
  * digital: el reloj a pantalla completa con zoom por pellizco; deslizando a cualquier lado aparece calendario|alarmas, y deslizando otra vez se vuelve;
  * hemisférica: «modo escritorio», con el globo y el planetario a media pantalla cada uno y el mismo radio. Las alarmas solo en vertical;
  * reloj de sol: hoy, el reloj tumbado. La exposición calendario|reloj de pared es X7, en curso;
  * cronógrafos: solo en vertical.
* **Propiedades especiales de la exposición** (analógica y digital): un toque no saca barras, engranaje ni cronógrafos; la lista de alarmas solo activa o desactiva (sin cabecera, sin «+», sin editar); el mes va centrado; las burbujas del reloj mundial solo aparecen junto a la esfera sola y suben al deslizar; si se rompen las agujas no aparece el reloj digital; la gravedad sigue la rotación de pantalla; la pintura luminiscente conserva su luz al bajar el brillo, y por debajo de ~10 % se atenúa la esfera; de noche, el mes y las alarmas se oscurecen como la esfera (A2.1.4).
* **Reloj de mesilla** (aparte de la exposición, con su propio interruptor): de noche, en casa y con el cargador, el reloj se enciende solo sobre la pantalla de bloqueo, en horizontal; termina al desenchufar.
* **Tarjeta del clima**: existe y funciona; no hay nada pendiente marcado en su código. Confirmo A3.3.
* **Aprendizaje de hábitos de despertar**: no existe (confirmo A3.6). Lo que sí aprende la app, y solo en el teléfono, es el **lugar de residencia** (por repetición), para el amanecer y el anochecer, el globo y el reloj de mesilla. El «amanecer gradual» de la pantalla al sonar una alarma no aprende nada.
* **Suposiciones a corregir en este documento:**
  * no son «3 facewatch + 1»: son 4 esferas sobre la misma rejilla de 7 tarjetas;
  * el «modo exposición» no es uno: depende de la esfera, y el reloj de mesilla es otra cosa;
  * A4.1 no es cierto: **sí existe un keystore** (ver B-N5);
  * A2.1.1 (8 marcas) lo anuló Eduardo el 21 («Aborta… error humano»);
  * A2.7: el mapa base estacional ya va dentro del APK (ver B-N4).

**B-N1 — Fallos y cambios de A2.1.** Para cada uno de los cuatro: causa, plan de arreglo y riesgo de romper otra cosa. En el 4 (modo nocturno en exposición), propón cómo encaja con los temas y modos que ya existen sin crear un modo nuevo, si es posible.

Respuesta (los tres que quedan ya están hechos en la 40.27, con pruebas y sabotaje):

1. **8 marcas.** Anulado por Eduardo el 21. No se ha tocado nada.
2. **«Test the bells» no suena.**
   * Causa: la fila se mudó a la segunda pantalla de Ajustes con el resto de las campanas, pero quien atendía la pulsación se quedó en la primera; pulsada donde está, no la atendía nadie.
   * Arreglo (a738f1c): la atiende la base común de todas las pantallas. Probado en analógica, solar (cuerno) y digital.
   * Riesgo: bajo, solo afecta a Ajustes.
3. **El analógico en horizontal pierde el glow.**
   * Causas: tres. La pintura solo salía con el modo nocturno automático encendido; fuera de las horas de noche no salía nada (por eso «ambos encendidos y nada»: eran las 20:43); y en exposición se pintaba negra.
   * Arreglo (eff6a78, 62c9a46): la pintura trae su propia noche, con una vista previa de 8 s al encenderla de día, y se dibuja como luz que se suma. Medido a través de la app, en horizontal.
   * Riesgo: medio-bajo, toca el dibujo nocturno del analógico; cubierto por pruebas.
4. **Modo nocturno en exposición.** Hecho (120924e) sin crear ningún modo nuevo:
   * se activa con lo que ya oscurece la esfera (la noche aplicada: el modo nocturno automático, o la pintura en sus horas), y solo en exposición;
   * el mes pasa al tema de medianoche ya existente cuando el tema es claro;
   * las alarmas pasan por un filtro de color que invierte la luminancia conservando el tono (en tema oscuro solo atenúa);
   * el fondo va a negro.
   * Medido: luminancia del mes de 0,97 a 0,003, alarmas 0,001.
   * Riesgo: bajo-medio (la lista de alarmas se dibuja en una capa aparte mientras dura).

**B-N2 — Reloj mundial del hemisférico.** Pruébalo y enumera lo que falla.

Respuesta (globo con Tokio, Lima y Sídney, en vertical y en el escritorio horizontal, con todas las opciones cambiadas de una en una):

* **No se rompe nada:** cero excepciones.
* **Lo que se ve raro, aunque funciona como se diseñó:**
  * cada ciudad lleva su punto de color y una ristra de cuentas que sale del centro hacia el anillo de horas. La ristra va por el meridiano que guarda el **huso horario** de la ciudad (su desfase × 15°), no por el de la ciudad, para señalar la hora de sus relojes. Por eso puede **no pasar por su punto**: Sídney en verano (UTC+11, meridiano 165° E) queda a 14° de su ciudad (151° E). A la vista parece que la raya es de otra ciudad. Es lo que más probablemente vio Eduardo;
  * en la vista lateral (la bola) no hay anillo de horas: solo los puntos, sin hora;
  * no se escribe en ninguna parte el nombre ni la hora de cada ciudad;
  * una ciudad que queda detrás del globo se dibuja tenue.
* **Propuesta barata** (a decidir por Eduardo, no hecha): que la ristra salga del punto de la ciudad y vaya en línea recta hasta su hora en el anillo. Así queda pegada a su ciudad y señala la misma hora. Unas pocas líneas y su prueba.

**B-N3 — Cruces de opciones.** Enumera los ajustes y qué pantallas o cards lee cada uno. Marca qué combinaciones tienen test y cuáles no, y prueba las que no lo tengan, empezando por lo imprescindible de A1.2.

Respuesta:

* **Inventario:** `docs/AJUSTES.md`, generado del código. Recoge las 169 claves, si salen en Ajustes, qué archivos de la app las leen y en cuántos archivos de prueba aparecen.
  * Ajustes tiene 63 interruptores, 31 listas y 10 deslizadores.
  * Solo 14 claves no las nombra ninguna prueba, y casi todas son estado interno (posición de la burbuja, estado de la cuenta atrás, claves antiguas de alarma) o avisos que se muestran una vez.
* **Barrido de cruces** (22 de diciembre, en Robolectric, pantalla de teléfono): cada interruptor y cada valor de lista cambiado de uno en uno, sobre las 4 esferas, aplicado como al volver de Ajustes, con el reloj en marcha y la pantalla dibujada entera.
  * Tarjeta del reloj, con dos bases (la de serie, y una «rica» con reloj mundial de 3 ciudades, fecha y segundos), en vertical y en horizontal: 2 × 1240 combinaciones.
  * Las siete tarjetas de cada esfera con la base rica, en vertical y en horizontal: 2 × 4340.
  * Resultado: **11 160 combinaciones, cero excepciones.**
  * Revisé a ojo las 56 pantallas (4 esferas × 7 tarjetas × 2 orientaciones). No vi nada roto, salvo lo del reloj de sol en horizontal que corrige X7.
* **Lo que este barrido no cubre:**
  * pares de opciones cambiadas a la vez;
  * gestos (arrastres, pellizcos, giros del teléfono a mitad de animación);
  * sonidos y alarmas sonando;
  * móviles reales, con otro tamaño de pantalla u otra versión de Android.

  Si los «mil cruces» de Eduardo son visuales o de comportamiento y no cierres de la app, hacen falta sus capturas o la secuencia exacta.

**B-N4 — Pendientes de noviembre.**

* **Ticks durante el gesto de alarma y cian del modo «ambas».** No encuentro en la app actual ningún modo «ambas»: los colores de las marcas de alarma son «reloj» o «sol». El cian es la tinta de los dígitos en el tema de medianoche. Los tics al arrastrar (cruzar las marcas de minuto girando agujas, corona o bisel) existen y tienen pruebas. Si Eduardo recuerda dónde lo vio (qué esfera y qué pantalla), lo pruebo. Pregunta abierta.
* **La Luna salta ~7° al soltarla.** Sigue pasando. Medido con el propio código, sin dispositivo: al arrastrar la Luna un cuarto de órbita, se separa del dedo una mediana de 7,5°, y hasta 11,7° según la fecha (60 fechas desde el 22 de diciembre).
  * Causa: al convertir el giro del dedo en tiempo, la Luna se trata como si su órbita fuera circular, así que el ángulo del dedo cuenta como longitud media. Pero se dibuja en su longitud verdadera, que se aparta de la media por la ecuación del centro (±6,3°), la evección (±1,3°) y la variación (±0,7°).
  * Arreglo: invertir la longitud verdadera (unas pocas iteraciones de Newton) en lugar de la media, con una prueba que mida dedo y Luna a menos de 0,1° durante todo el arrastre.
  * Coste: bajo, unas 20 líneas y su prueba. Riesgo: bajo, solo afecta al arrastre de la Luna.
* **Velo lunar.** Hoy la opacidad es 0,15 × (fracción iluminada)³ (exponente 3), multiplicada por una rampa según la altura de la Luna (de −0,10 a +0,03 en coseno cenital), con tinte azulado; las nubes la reflejan ×4. Queda así:
  * luna llena: 38/255;
  * 75 %: 16/255;
  * media luna: 5/255;
  * 25 %: menos de 1/255.

  Capturas necesarias:
  * una con luna llena: la próxima es el **24 de diciembre a las 02:00 UTC** (madrugada del 24, y también vale la noche del 24 al 25), con el globo de noche y la Luna alta;
  * otra hacia el cuarto menguante (≈ 31 de diciembre), para ver si se apaga demasiado pronto;
  * si puede ser, con y sin nubes, anotando la hora exacta y la vista (norte, sur o lateral).
* **Mapa base estacional.** Ya está: los doce meses de Blue Marble (1024×512) van dentro del APK, unos 0,5 MB con el mapa de noche, y no se descarga nada. Si «los mapas del año pasado» se refiere a las fotos diarias del satélite (VIIRS, 1024×512, se guardan 7 días), un año serían ~365 descargas de 0,15–0,3 MB: entre 55 y 110 MB en la caché. No lo recomiendo para Navidad; a decidir por Eduardo.

**B-N5 — Firma.** No existe keystore de release. Explica qué implica firmar el APK navideño con la clave de debug (en enero, la versión de Play no se instalaría encima de la de WhatsApp) y cuánto cuesta crear ahora una clave de release fuera del repo. Solo informa; no la crees sin el visto bueno de Eduardo.

Respuesta (solo informo; no he creado ni movido nada):

* **Corrección:** sí existe un keystore, y con él se firman tanto las compilaciones de depuración como las de release. Todos los APK entregados hasta ahora llevan esa firma (CN=Weird Clock, O=EM-87).
* **Riesgo:** está **versionado dentro de este repositorio, que es público en GitHub**, y su contraseña está en claro en el script de compilación. Cualquiera puede descargarlo y firmar un APK que Android aceptaría como actualización de Weird Clock. Hay que darlo por comprometido: borrarlo ahora no lo despublica, porque sigue en el historial.
* **Si el APK navideño sale con esa clave** y en enero Play usa otra (la clave de subida nueva con la firma de apps de Play), la versión de Play no se instalará encima de la de WhatsApp. Habría que desinstalar, y se pierden los datos salvo que se exporte antes la copia de seguridad que la app ya tiene.
* **Crear una clave de release fuera del repo** cuesta ~15 minutos: se genera con `keytool`, el archivo y las contraseñas se guardan fuera del repo (por ejemplo en un gestor de contraseñas), y Gradle los lee de variables de entorno o del `gradle.properties` del usuario. Si se crea antes del 31 y el APK navideño ya sale firmado con ella, en enero no habría reinstalación.
* La clave expuesta no debería usarse para Play.

**B-N6 — Tests.** Tests inestables o con aserciones relajadas (ColonBreathTest, FurnitureFadeTest y la prueba del calendario) y cuántos sitios leen la hora del sistema directamente.

Respuesta:

* **Inestabilidad observada en esta tanda:** `BubblesOnTheStageTest` falló una vez y pasó al repetirla dos veces. ColonBreathTest, FurnitureFadeTest y las pruebas de calendario no llevan comentarios ni márgenes marcados como relajados; para afirmar si son inestables hay que repetirlas en bucle (pendiente, lo haré en el cierre con la suite completa).
* **Hora del sistema leída directamente en el código de la app:**

  | Lectura | Veces |
  | --- | --- |
  | `System.currentTimeMillis()` | 52, en 23 archivos |
  | `Calendar.getInstance()` sin argumentos | 62 (muchas fijan la hora después; no todas son lecturas de «ahora») |
  | `Date()` / `now()` | 11 |
  | Por el reloj propio (`TimeKeeper.nowMs()`) | 78 |

  Las directas son las que una prueba no puede controlar.

**B-N7 — Pendientes de siempre.**

* **Módulo wear muerto.** Tres archivos Kotlin (348 líneas: actividad, vista del reloj y tema), versión 8.2 (código 26), tocado por última vez el 16 de agosto (la app va por la 40.x; el «19.4» del documento está desfasado). Se compila en cada build, pero el APK del teléfono no lo incluye ni depende de él. Usa el mismo applicationId que la app. Borrarlo: quitar la línea que lo incluye en el proyecto y su carpeta; unos minutos, sin riesgo para el teléfono.
* **`isMinifyEnabled = false`.** No se activa antes de Navidad. Si se activara, lo que podría romperse:
  * lo que se guarda por nombre de enum (la confianza del tiempo se lee con `valueOf` de un nombre guardado);
  * cualquier clase que se cree por reflexión (no he encontrado ninguna en la app);
  * las vistas y preferencias propias declaradas en los XML, que R8 suele conservar solo.

  Habría que probar el APK minificado entero antes de publicarlo.
* **Keystore fuera del repo:** ver B-N5.

**Resumen B-Navidad:** qué se arregla antes del día 31, qué no y por qué.

Respuesta (22 de diciembre, al cerrar la 40.27; el detalle de cada pieza, con sus pruebas y su sabotaje, en la sección de la 40.27 de `ROADMAP.md`):

* **Va en el APK navideño (40.27, versión 208):**
  * De A2.1: «Test the bells» suena (2); el analógico tumbado conserva la luminiscencia (3); de noche, el mes y las alarmas de la exposición dan tanta luz como la esfera, no más (4, B-N1). El 1 (ocho marcas) lo canceló Eduardo.
  * La luminiscencia nocturna, que no salía.
  * Digital: las tarjetas suenan al pasar, con su interruptor y su volumen; el reloj mundial de las tarjetas centrado; el 4, el 6 y el 9 del Rome Comet; el deslizador amplio de lo que dura un parpadeo.
  * Solar: en la mano, la sombra estable y con peso y la flecha rápida (X8); tumbado, el mes junto a un reloj de pared, sin deslizar ni pellizcar, y el reloj de arena siempre de pie; en la brújula, la figura que dice dónde llevar la flecha (X7).
  * La búsqueda de fallos de lo que se ve y del flujo principal (B-N2, B-N3): ninguna excepción en 11 160 combinaciones; lo visual que estaba mal era el solar tumbado, ya arreglado.
* **No va, y por qué:**
  * **La clave de firma (B-N5)**: el APK va firmado con la clave que está en el repositorio, como los anteriores, para que se instale encima. Crear una clave nueva fuera del repo pide el visto bueno de Eduardo y obliga a desinstalar.
  * **La Luna que salta al soltarla (B-N4)**: diagnosticada, arreglo de unas veinte líneas; no entraba en el plan navideño.
  * **El velo lunar (A2.6) y la predescarga de los mapas del año pasado (A2.7)**: esperan las capturas y la decisión sobre el tamaño (entre 55 y 110 MB al año).
  * **Las cuentas del reloj mundial del globo** (B-N2): propuesta escrita, sin hacer.
  * **El futuro imaginado (X10, FUTURO.md)**: revisado, sin implementar; entre 1 600 y 2 300 líneas en cinco pasos y cinco decisiones de Eduardo pendientes. Propuesto para enero.
  * **El módulo wear y la minificación (B-N7)**, y la auditoría para Play: enero (B-Enero).
  * **El arranque con el eje cambiado** en el solar: atribuido a la brújula sin calibrar del teléfono; sin cambio de código.

**Después del APK navideño (40.28, 22 de diciembre).** A petición de Eduardo, hecho lo que el resumen dejaba fuera salvo la clave, el módulo wear, la minificación y la auditoría (el detalle, con sus pruebas y su sabotaje, en la sección de la 40.28 de `ROADMAP.md`):

* **La Luna ya no salta al soltarla** (A2.5, B-N4): se queda bajo el dedo a menos de dos millonésimas de grado; antes, hasta 11,95°.
* **Las cuentas del reloj mundial del globo** (B-N2) salen del punto de cada ciudad y llegan a su hora en el borde.
* **El velo lunar, un tercio más suave** (A2.6): con luna llena, 26/255 en vez de 38/255. Sin las capturas; si sigue fuerte, se baja más.
* **Los mapas del año pasado** (A2.7): con wifi, el año anterior de fotos del satélite se baja por adelantado, 60 días en cada actualización; unos 30 MB al año con el velo o las nubes en directo, unos 55 MB con la foto. Con datos móviles, solo la semana, como antes.
* **El futuro imaginado** (X10, FUTURO.md): hecho entero salvo el catálogo, con las cinco decisiones tomadas como recomendaba el documento (activo por defecto; la Tierra no se oscurece con el Sol aligerado; sin sombra del espejo; una fase cada veinte horas; sin catálogo, solo la burbuja). Cualquiera se cambia si Eduardo decide otra cosa.

**Después de probarla en el teléfono (40.29, 22 de diciembre).** Lo que Eduardo vio fallar en la 40.28 y lo que cambia respecto a lo escrito arriba (el detalle, en la sección de la 40.29 de `ROADMAP.md`):

* **El futuro imaginado ya no va «una fase cada veinte horas».** Va por los siglos que se giran: una obra por siglo desde el año 3000, con una flecha a cada lado de la fecha (tocar, un siglo; mantener, siglos seguidos). De las cinco decisiones, esa es la que cambia; las otras cuatro siguen como estaban.
* **El reloj mundial del globo** (A2.2, B-N2) dice ahora el nombre de cada ciudad, su hora y el día si es otro. En B-N2 lo dejé escrito como «no se escribe en ninguna parte»; era el fallo, no un detalle.
* **La pantalla en blanco** se ha reproducido en un Android emulado con un año de fotos del satélite (A2.7): era convertirlas todas en nubes al abrir. Ya no se hace en el hilo que dibuja. Si vuelve a cerrarse, Ajustes → muy avanzados → «Por qué se cerró» dice por qué y se puede enviar.
* **Animaciones.** El teléfono de Eduardo tiene apagadas las del sistema. Los «teletransportes» eran cinco animaciones hechas con el animador de Android, que en ese caso terminan en su primer fotograma. Las hechas a mano no se ven afectadas, y ahora lo son todas; una prueba impide que vuelva a usarse el del sistema.
* **B-N6, sobre las pruebas:** todo lo anterior pasó 2253 pruebas sin que ninguna fallara. Las pruebas miraban piezas y ninguna abría la app con el teléfono lleno de fotos. Esta versión se ha abierto, además, en un Android emulado con la caché llena, y ahí se ha medido cuánto se para la app en cada puerta del globo: así salió que tocar el cronómetro la congelaba, desde la 40.22, sin que ninguna prueba lo viera. Conviene hacerlo en cada entrega.

**Después de la navideña (40.30, 23 de diciembre).** La navideña es la 40.29 y no se toca. Lo que cambia respecto a lo escrito arriba (el detalle, en la sección de la 40.30 de `ROADMAP.md`):

* **Las cuatro cosas pequeñas** que Eduardo vio en la 40.29, arregladas: el tamaño del digital con dos dedos, la tarjeta calendario|alarmas demasiado apagada, las burbujas que salían para irse y el planetario oscuro.
* **Las auroras** (A3.7) son ahora de su propia noche: la foto cuando se puede leer y, cuando no, la que corresponde a la actividad magnética de esa hora, con tres días de previsión. Dos servicios nuevos, los dos sin clave y sin decirles dónde está el teléfono: la NOAA y el GFZ de Potsdam. Están en la política de privacidad.
* **El año por wifi** (A2.7) sube de unos 30 a unos 60 MB con el velo o las nubes en directo: los otros 30 son las nubes de cada polo en sus meses sin sol. Con la foto, 55 como antes.
* **Queda una decisión de Eduardo: nubes en el widget del globo.** Dibujarlas es barato; el widget tendría que descargarlas aunque la app no se abra: 1 MB al día en directo, o de 80 a 200 kB con la foto diaria. Respuesta:

**Después de la navideña (40.31, 23 de diciembre).** Primera de cinco entregas con la lista de Eduardo (el detalle, en `ROADMAP.md`). Lo que cambia respecto a lo escrito arriba:

* **B0, «el modo exposición no es uno»**: ya lo es. Una sola regla para los cuatro relojes, y cada uno pone en ella lo suyo.
* **A2.5 y B-N4, la Luna**: además de no saltar al soltarla, el punto de la Tierra que la tiene encima está donde debe (0,02° de media; antes, 3,3°).
* **A2.7, el año por wifi**: con la foto diaria, de unos 55 a unos 85 MB, por las nubes de cada polo en sus meses sin sol.
* **Las nubes en el widget**: decidido por Eduardo que sí, con la foto diaria y un interruptor. Van en la 40.33.
* **Recibidas de Eduardo el 24 de diciembre (ver 40.37)**, para afinar la luminiscencia (40.32): cuatro lecturas de Ajustes → Opciones avanzadas → «Sensor de luz», con el reloj analógico: a oscuras con la pantalla al máximo, el salón de noche, junto a la ventana de día y con la linterna de otro móvil encima.

**Después de la navideña (40.32, 23 de diciembre).** Segunda de las cinco:

* **La luminiscencia**: la pintura se carga con la luz que lee el sensor, con una sola fórmula para la noche y para el fogonazo de una linterna. Y hay cuatro: verde, azul, tubos de tritio y radio (Ajustes, «Con qué brilla»).
* **Las cuatro lecturas de arriba siguen pendientes**: sin ellas, la linterna se ha calculado para un sensor que llegue a 20 000 lux.

**Después de la navideña (40.33, 23 de diciembre).** Tercera de las cinco:

* **La luz del globo**: el atardecer tiene su color, el sol se refleja en el mar (solo sobre el mapa; la foto del día trae el suyo) y las nubes tienen volumen y una sombra que se alarga.
* **Las nubes en el widget** (la decisión que quedó abierta en la 40.30, y Eduardo cerró en que sí): lleva las del día, de la clase elegida en la app, con su interruptor en los ajustes del widget. Descarga unos 150 kB al día, y solo si la app no tiene ya esa imagen. Está en la política de privacidad.

**Después de la navideña (40.34, 23 de diciembre).** Cuarta de las cinco, la fidelidad histórica del planetario:

* **La fecha romana**, en dos líneas: el día contado hacia las calendas, nonas o idus, y debajo los cónsules del año (del 1 al 541) o `ANNO DOMINI` (desde el 542).
* **Las cuñas de −3500 a −3001 ya no son cuñas**: son las marcas redondas de caña que se hacían entonces, y desde −3350 con los signos de día, mes y año.
* **Las trece obras del futuro, en una página**, con su dibujo, quién la imaginó y dónde lo publicó. Las que no se han encontrado salen como «???».

**Después de la navideña (40.35, 23 de diciembre).** Quinta y última de las cinco:

* **El globo, nítido en cuanto se para**: mapas de 2048×1024, los de los meses y uno propio para las luces de las ciudades, pintados aparte a la resolución del cristal. Mientras se gira, el rápido de siempre. +1,46 MB de APK y unos 45 MB de memoria con el globo en pantalla, solo en teléfonos que dan 192 MB o más a cada app.
* **Egipto, repasado** contra fechas grabadas en piedra: la lista de reyes entera, el año del rey que cambia el día que cambiaba, y la vuelta de Sirio en su día. Los nombres, en español.
* ~~**Siguen pendientes**, para cuando Eduardo pueda, las cuatro lecturas del sensor de luz apuntadas en la 40.31~~: recibidas el 24 de diciembre, ver 40.37.
* **Lo siguiente, ya apuntado en `ROADMAP.md`**: el reloj analógico que se derrite (23 de enero, y con más de 30 °C en la calle).

**Después de la navideña (40.36, 23 de diciembre).** La corona de meses y la fecha en arcilla:

* **La corona del planetario lleva los meses de su época** también antes del año 1: en arcilla, el sol con el número dentro, uno por luna (doce o trece); en Egipto, mes y estación. Antes no escribía nada y sus rayas marcaban nuestros meses.
* **La fecha en arcilla es mes y día por la Luna**, sin año, como la habría puesto un escriba de Uruk según lo que se sabe; en `ROADMAP.md` está qué es de las tablillas y qué se supone.
* **Debajo de cada fecha antigua, lo que dice y la nuestra con su año**, en el idioma del teléfono. También antes de la escritura, donde no había manera de saber el año.

**Después de la navideña (40.37, 24 de diciembre).** El reloj blando y una lista de arreglos:

* **El reloj analógico se derrite como los de Dalí** el 23 de enero y con más de 30 °C en la calle, sin perder la hora. Con interruptor.
* **El noctulabio se usa como uno de verdad**: de noche, con «Sostenerlo en la mano», se levanta el móvil al cielo y se busca la Polar.
* **De lado, el planetario y el globo van juntos**: Luna, estación y hora.
* **Decidido por Eduardo:** un widget abre su esfera y no cambia el reloj elegido, ni sus campanadas.
* **Lecturas del sensor de luz (de la 40.31): recibidas las cuatro**: 0,0 a oscuras; 7-8 lux el salón de noche; de 200 a 10 000 la linterna; de día, 100 de espaldas a la ventana y de 500 a 1500 hacia ella, que da al norte. Confirman los valores que había: no se toca nada.

**Después de la navideña (40.38, 24 de diciembre).** El curro de Navidad:

* **Decidido por Eduardo:** en horizontal las alarmas no se crean ni se abren, solo se encienden y se apagan; y con una pulsación larga en el minireloj de una tarjeta, su hora se pone en la esfera grande.
* **La N del reloj solar** ya no se corta en el borde de la pantalla.
* **Las nubes de noche «En directo»** se miden según la latitud: la cantidad se equivoca bastante menos y ya no hacen escalón con las de día. Siguen sin verse las nubes bajas del océano Austral.
* **El día empieza cuando empezaba allí**: al ponerse el sol en Uruk y con la primera luz en Egipto.

**Después de la navideña (40.39, 24 de diciembre).** El regalo de Navidad, con libertad entera:

* **Nochevieja en los cuatro relojes**: doce uvas, la bola, los cuartos y las doce de la Puerta del Sol, nieve todo el 31 y papelillos después. Con interruptor («Nochevieja», encendido) y con «Ensayar las campanadas» para verlo cualquier día.
* **Con el reloj abierto suena aunque las campanadas horarias estén apagadas**, y aunque sea hora de noche. Con la app cerrada, solo si están puestas las campanadas en segundo plano.
* **Probado por Eduardo en su M31 (40.38):** el cambio de hora de las alarmas en horizontal, «excelente, sin bugs»; neblina, ninguna de momento.

**El planetario canta (40.40, 25 de diciembre).** Pedido por Eduardo después de oír la página de Kepler: «si no podríamos integrar este motor en el orrery para darle sonido mientras rotas los planetas».

* **Encendido de fábrica**, con interruptor («Planetas que cantan») y volumen en los ajustes avanzados del globo. Solo suena mientras se mueven: mirarlos no hace ruido.
* **Va por el volumen multimedia**, como el tic-tac: con el teléfono en silencio también se oye.
* **Calla** en una llamada, con las campanadas, con una alarma y si hay música puesta.
* **Idea de Eduardo para otra app:** los planetas del día de tu cumpleaños, y cómo sonaban. Está en el ROADMAP con lo que se puede llevar de aquí.

**Los rótulos de la alarma (26 de diciembre).** Repasados a petición de Eduardo:

* **Cerrado el pendiente de la 40.25** (dónde van el letrero y la lectura con el teléfono tumbado): lo resolvió su pulsación larga, en la 40.38.
* **Elegido, la B:** en el digital, «¿Cuánto dura?» iba encima de la hora a la que acaba. A: que el rótulo dijera «Termina a las». B: que los dígitos digan lo que dura.

**Con la 40.40 en la mano (40.41, 26 de diciembre).** Lo que fue diciendo, y lo que ha quedado decidido:

* **Los rótulos: la B.** En el digital los dígitos dicen lo que dura.
* **«Cuánto suena una alarma» y «La actividad dura» son dos cosas**: la primera, cuánto insiste si nadie la atiende (3 minutos de fábrica, en las opciones avanzadas); la segunda, cuánto dura lo que empieza a esa hora. Las palabras de la segunda las ha puesto Code para que no se confundan; si prefiere otras, se cambian.
* **El canto de los planetas, discreto:** «la idea es darle cuerpo con el sonido, no ser extremadamente realistas o persuasivo». Con las flechas, como estaba.
* **Encargado para después:** el reloj del electrón como reloj oculto en lugar del contador de BPM (sin el haiku de Papá Noel), ayuda para los gestos, nubes que pasan de un mapa a otro sin salto, detalles del globo a la altura del salvapantallas del iPhone, y el planetario desde el nacimiento del universo hasta su final.
* **Por aclarar:** el «módulo ETA». Code entiende que es el castillo con el módulo de presencia, y no lo empieza hasta que Eduardo lo diga.

**El electrón, los gestos y la Luna (40.42, 26 de diciembre).** Encargado con la 40.40 en la mano:

* **El reloj escondido** es el del electrón: siete toques en la versión. Sin el haiku. El contador de BPM se ha quitado.
* **La ayuda para los gestos** (A3.5 y B-E7) está hecha: «Gestos», arriba a la derecha en los ajustes.
* **El velo de la Luna**, comparado con el satélite y corregido. No quedan problemas conocidos.
* **El reloj de arena:** Code no está a gusto con la arena, y lo que ha medido está en el ROADMAP. **Por elegir:** rehacerla o dejarla como está.
* **Sigue por aclarar:** el «módulo ETA».

### B-ENERO (auditoría para Play; no empezar antes de entregar el APK navideño)

B-E1 — Build. compileSdk, targetSdk, minSdk, AGP, Kotlin, applicationId, versionCode y versionName. ¿Hay keystores o contraseñas en el historial de git? ¿Se genera un AAB? Respuesta:

B-E2 — Permisos y servicios. Todos los permisos con su motivo. Tipo de alarma exacta, ubicación (precisa o aproximada, ¿en segundo plano?), servicios en primer plano, receivers, WorkManager, notificaciones en Android 13+ y si se pide ignorar la optimización de batería. Respuesta:

B-E3 — Red y terceros. Hosts, datos enviados, proveedor de la API del tiempo con su plan y condiciones, claves dentro del binario, consumo de datos al día, comportamiento sin red y créditos que faltan (NASA y librerías). Respuesta:

B-E4 — Datos en el dispositivo. Qué se guarda, cuánto ocupa, cuándo caduca, y allowBackup y las reglas de extracción. Respuesta:

B-E5 — Requisitos de Play. Cambios de comportamiento al subir a targetSdk 36 (edge-to-edge, back predictivo, orientación en pantallas grandes, alarmas y servicios), pantallas y tamaños de fuente, accesibilidad básica, borrador del formulario de seguridad de datos, y cómo se enterará Eduardo de un fallo en otro móvil. Respuesta:

B-E6 — Estructura. Cuando se añade una card o un modo, ¿qué partes del código hay que tocar? Si cada novedad obliga a reestructurar, explica por qué y dónde. Solo opinión, sin propuesta de código. Respuesta:

B-E7 — Ayuda en la app (A3.5): opciones para enseñar los gestos a quien no los conoce, con su coste. Sin implementar. Respuesta: Eduardo la encargó entera el 26 de diciembre, y está en la 40.42: 45 gestos, hechos por un dedo dibujado sobre el reloj de verdad.

**Las nubes que viajan y el globo (40.43, 28 de diciembre).** Encargado con la 40.40 en la mano:

* **Las nubes ya no saltan** de un mapa al siguiente, ni entre horas ni entre días.
* **El globo** tiene montañas, borde de aire y las estrellas que hay detrás. Lo exagerado, dicho: las montañas ocho veces, y la luz verde de la noche.
* **Encargado para después, por este orden** (28 de diciembre): el informe para grabar el tráiler, sin tocar código hasta su visto bueno y en una rama aparte (`trailer-demo`); el planetario desde el nacimiento del universo; y lo que decida del «módulo ETA» y del reloj de arena.

**La arena y las agujas caídas (40.44, 29 de diciembre).** La arena, con su visto bueno del 28 («lo que tú prefieras»):

* **El reloj de arena** va por volumen, con su embudo, su montón a 34 grados, su caída libre y sus rayas de minutos; también los pequeños, el del widget y el que flota.
* **Las agujas caídas** se quedan quietas en 1,3 segundos. Antes temblaban para siempre, y gastaban batería mientras hubiera una en el suelo.
* **El tráiler**: las 27 tomas están grabadas, en la rama `trailer-demo`. Nada del modo demo está en la app.

**Todo el tiempo que hay (40.45, 29 de diciembre).** El planetario, desde el principio hasta que no queda nada, encargado el 28:

* **Treinta paradas**, contadas y dibujadas, y los cinco choques que tienen día (1908, 1994, 2009, 2013 y 2021). El repaso, con sus fuentes y lo que se discute, en [`TIEMPO.md`](TIEMPO.md).
* **Lo de volver a empezar** no lo dice la teoría aceptada: es una conjetura de Penrose. Está puesto como lo pidió, en blanco y en negro, y el texto de esa parada lo aclara.
* **Los mapas** de antes de hace 540 millones de años y los del futuro son inventados. Los de hace 540 y 66 millones son de Merdith y otros (CC BY 4.0), y la app los nombra: esa licencia lo exige.

**Qué sabe el reloj de dónde vives (40.46, 29 de diciembre).** Primer paso de lo que Code entiende por «módulo ETA»:

* **Guarda sitios, no posiciones**, y solo donde ha dormido el teléfono. Los olvida a los treinta días sin volver.
* **Ni la última posición ni el tiempo** van ya en la copia de Google ni en la del reloj. La nota de un fallo, tampoco.
* **Al pedir el tiempo** sale la posición con 1,1 kilómetros de margen, como hasta ahora. **Por decidir:** pedirla con 11, que cambia la temperatura 0,7 grados de media.
* **Por decidir:** si la posición con la que trabaja debe caducar también a los treinta días, y si el ciclo debe quedarse fuera de las copias.
* **Sigue por aclarar** qué es exactamente el «módulo ETA».

**La muralla (40.47, 30 de diciembre).** Lo que el reloj sabe de dónde vives va cifrado, con una llave del chip de seguridad:

* **Va en una versión aparte** porque el castillo estaba previsto para enero. La 40.46 vale por sí sola.
* **Usa el cifrado de Android** en lugar de Tink. **Por confirmar.**
* **Por decidir:** si la posición con la que trabaja, redondeada a un kilómetro, debe ir también cifrada.

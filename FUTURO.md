# Weird Clock — el futuro imaginado en el orrery

Documento de diseño para la sesión de programación. Escrito el 17-12-2026
sobre `claude/analog-clock-android-fhmquw` en `4287ac5` (la 40.26).
**Este documento no toca código.** Todo lo que describe está por hacer.
Al terminar cada paso, se apunta en `ROADMAP.md` como de costumbre.

## 0. Qué se pide

Hoy, si se gira el orrery hacia atrás, el cielo se vacía al ritmo del
conocimiento (`SkyAge`): Neptuno desaparece en 1846, Urano en 1781 y los
cinco planetas visibles en el −3000. Se pide **el espejo de eso hacia
delante**: pasado el año 3000, el cielo se llena de lo que se ha
**imaginado** construir. Sale un enjambre alrededor del Sol, Mercurio
desmontado, hábitats en los puntos de Lagrange, un espejo que empuja el
Sol…

Reglas que fija el propietario:

- **Sigue al dial.** A ese futuro se llega girando el orrery, no con un
  modo aparte.
- **Es una función de juego con premio informativo.** Las fases no van
  ligadas a años reales: se desbloquean visitando el futuro. El premio es
  saber qué es cada cosa nueva y quién la imaginó.
- **Se acredita sin fechas de futuro.** Nada dice "esto pasará en el año
  X". Lo que se dice es "esto lo imaginó Fulano".
- **Rigor.** Cada pieza sale de una propuesta publicada y es verosímil en
  sus números. Donde el dibujo no puede ser fiel (los anillos están
  equiespaciados, no a escala), se dice aquí qué se simplifica y por qué.

## 1. Lo que ya existe (no rehacer)

| Pieza | Fichero | Qué hace hoy y qué importa aquí |
|---|---|---|
| Cuerpos y órbitas | `Orrery.kt` | `Body` (8 planetas + Luna). Elementos de Standish **válidos de −3000 a 3000**. `ringFraction`: anillos **equiespaciados** de 0,20 a 0,88 del radio (salto 0,0971). `MAX_ZOOM` se calcula con el anillo de la Tierra. |
| Qué hay en el cielo según el año | `SkyAge.kt` | `unknownAt(atMs)` y `yearOf(atMs)`. Es el modelo de lo que hay que construir: una función pura del año que `draw` y `bodyAt` consultan por su cuenta, "so that what can be grabbed and what is drawn can never disagree". |
| Dibujo | `OrreryDial.draw` | Orden: año de días → recorte a la esfera → `drawRings` → cometas → alineación → `drawSun` → planetas (Saturno con anillo, Tierra con Luna). Se salta los cuerpos de `fallen` y de `unknown`. |
| Toque en un cuerpo | `OrreryDial.bodyAt` + `ClockView.onSingleTapConfirmed` → `showMarkBubble(bodyName(body))` | Burbuja de 2,2 s (`drawMarkBubble`, `life = 2200L`). Nombre según la época (`nameKeyOf(body, year)`). |
| Toque en el Sol | `ClockView.sunAt` | **Es la salida**: el primero lleva a hoy y el segundo cierra el cielo. Tiene que seguir funcionando con el Sol tapado. |
| Toque en la fecha | `leapToNextSkyEvent` | Viaja (`glideOrreryTo`) al siguiente evento del cielo. |
| Escritura de la fecha | `OrreryYear.scriptFor` | `year < 3000 -> SCREEN`, `else -> YAUTJA` (glifos ilegibles). **El 3000 es ya la frontera** entre lo calculado y lo inventado: coinciden el fin de la tabla de Standish y el cambio de escritura. |
| Viaje sin saltos | `glideOrreryTo`, `winding` | Todo movimiento que no es un dedo en un planeta se hace viajando. |
| Planetas caídos | `DialDebris`, `fallenPlanets` | Un planeta puede caerse a la caja. |
| Ajustes | `Prefs.kt` (`ORRERY` y subajustes), `res/xml/advanced_preferences.xml` | — |
| Textos | `res/values/strings.xml`, `res/values-es/strings.xml` | Hay una prueba que mide que el español quepa. |
| Pruebas | `OrreryTest`, `OrreryDialTest`, `SkyAgeTest`, `OrreryYearTest`, `ScreenshotTest`… | Se amplían; no se sustituyen. |

## 2. Lo que el borrador de Gemini decía y no se sostiene

El punto de partida fue una conversación con Gemini. Lo que **no** pasa al
diseño, y por qué:

1. **"La Tierra y Marte, con órbitas más alejadas"**. No ocurre por sí
   solo. Hay dos mecanismos y tiran en sentidos opuestos:
   - Mover la Tierra hacia fuera a propósito, para compensar que el Sol
     brilla más (≈7–10 % por cada mil millones de años). Es una propuesta
     real: Korycansky, Laughlin y Adams (2001). Aquí es la fase 9.
   - Quitarle masa al Sol (star lifting). Las órbitas se abren solas
     (a ∝ 1/M), pero la luz que llega cae como ≈ M⁶ (L ∝ M⁴ y la
     distancia al cuadrado). Con un 10 % menos de masa, la Tierra recibe
     un 53 % de la luz de hoy. **Habría que acercarla, no alejarla**, y
     al sitio adonde habría que llevarla (0,81 UA) llega Venus por la
     misma expansión (0,80 UA). Ver apéndice A.5.
   Gemini junta los dos efectos como si sumaran.
2. **"Júpiter como escudo gravitatorio"**. Está en duda. Horner y Jones
   (2008), con simulaciones de N cuerpos, concluyen que un planeta gigante
   puede **aumentar** los impactos de asteroides en la Tierra. Y "quitar
   Júpiter de golpe" no lo propone nadie.
3. **"Los gigantes gaseosos menguarían"**. Nada visible. Extraer 10²⁰ kg
   de Júpiter, una cantidad absurda para cualquier minería, es 5 × 10⁻⁸
   de su masa. Además, los estudios de minería atmosférica de NASA
   (Palaszewski) apuntan a **Urano y Neptuno**, no a Júpiter: su pozo
   gravitatorio es menor. En el dial, los gigantes no cambian de tamaño.
4. **"Almacenar en los gigantes la materia sacada del Sol"**. Quitarle un
   10 % de masa al Sol son unos 105 Júpiter. Echados sobre Júpiter, lo
   convertirían en una enana roja (la fusión del hidrógeno empieza hacia
   75–80 masas de Júpiter). Con un 1 % (10 Júpiter) quedaría cerca del
   límite de enana marrón. Se descarta.
5. **"Mundo Anillo a la distancia de la Tierra"**. El de Niven (1970)
   tiene ≈1,03 UA de radio: **es la órbita de la Tierra**, y en un dial
   de anillos se pisarían. Su masa es ≈1 Júpiter y es dinámicamente
   inestable. Los estudiantes del MIT lo corearon en la Worldcon de 1971
   ("The Ringworld is unstable!") y Niven tuvo que añadirle motores de
   actitud en *The Ringworld Engineers* (1979). Va a "Descartado".
6. **"Venus: o parasol, o desmontarlo"**. Hay que elegir uno. Se elige el
   parasol en L1 (Birch, 1991), que es una propuesta publicada y se puede
   dibujar. Desmontar Venus no tiene una fuente equivalente.
7. **"El Sol se ve negro en luz visible"**. Solo si el enjambre es casi
   completo. En el dial se oscurece de forma gradual con la cobertura del
   enjambre, y nunca del todo (ver 3.5).
8. **"Motor de Shkadov: el sistema solar como nave"**. Cierto, pero muy
   lento: 20 m/s y 0,03 años luz al cabo de un millón de años. En un dial
   heliocéntrico **no se ve moverse nada**. Solo se dibuja el espejo.

## 3. Diseño

### 3.1 La frontera: el año 3000

- Constante nueva `OrreryYear.STARS_FROM = 3000`. Se usa en
  `scriptFor` en lugar del `3000` literal y en todo lo de este documento,
  para que la escritura y el futuro cambien a la vez. Es la misma regla que
  `SkyAge.MODERN_FROM = OrreryYear.ARABIC_FROM`: una sola línea que cruza
  toda la pantalla.
- Por debajo de 3000, el cielo real, exactamente como hoy.
- Por encima, el cielo real **más** lo construido. Las posiciones de los
  planetas se siguen calculando con Standish: fuera de su rango es una
  extrapolación, pero nada en pantalla dice ya una fecha legible.

### 3.2 Tramos: cómo "sigue al dial" sin poner fechas

Lo construido se despliega a lo largo del giro, un tramo por fase:

    x = (años transcurridos desde el 1-1-3000, con decimales) / TRAMO_AÑOS
    mostrado = clamp(x, 0, construidas)
    progreso de la fase k (1..N) = clamp(mostrado − (k − 1), 0, 1)

- `TRAMO_AÑOS = 200`, ajustable. Doscientos años son 1,2 vueltas de
  Neptuno y 17 de Júpiter: se ve pasar el tiempo sin que haga falta girar
  demasiado.
- Al girar hacia delante, se ve **construirse** todo lo desbloqueado, en
  orden. Al girar hacia atrás se deshace: Mercurio se vuelve a juntar. Es
  la misma idea de "mecanismo" que el resto del orrery.
- Los años del tramo no significan nada y nada los enseña: la fecha va en
  `YAUTJA`, ilegible por diseño ("which is the point of having wound
  yourself a thousand years into the future").
- `construidas` es el progreso guardado (3.3). Más allá del último tramo
  desbloqueado, el cielo se queda como está, por mucho que se gire.
- El cálculo de x se hace con milisegundos, no con `yearOf`, para que el
  progreso sea continuo dentro de un año.

### 3.3 El juego: desbloquear de día en día

Estado persistente, con tres claves en `Prefs`:

| Clave | Tipo | Qué guarda |
|---|---|---|
| `pref_future_built` | Int 0..N | Fases construidas. |
| `pref_future_built_at` | Long | Hora de pared de la última construcción. |
| `pref_future_seen` | Int (máscara de bits) | Fases cuyo nombre ya se ha consultado. |

**Regla de construcción.** Se construye la fase siguiente cuando se dan
las tres condiciones:

1. el orrery está **quieto** (sin viaje ni dedo) en el **frente**, es
   decir, `x ≥ construidas` con al menos una fase pendiente;
2. es la primera construcción, **o** han pasado ≥ 20 h desde
   `pref_future_built_at`. Veinte y no veinticuatro, para que abrirlo cada
   noche a la misma hora no se salte un día por minutos;
3. el ajuste está activo (3.9).

**Al construir:** se suma 1 a `built`, se guarda la hora y se llama a
`glideOrreryTo` hasta el **final** del nuevo tramo. El usuario ve cómo se
construye la pieza nueva mientras los planetas giran. Es el momento de la
recompensa.

**Pieza nueva sin consultar.** Hasta que se toca, lleva un pulso: el mismo
lenguaje que `drawHeld`, más suave y cíclico, con un periodo de 1,6 s.
Al tocarla sale la burbuja (3.6) y su bit pasa a `seen`.

**Toque en la fecha con el cielo en el futuro** (`x > 0`):

- si hay tramos construidos por delante, viaja al final del siguiente;
- si está en el frente y puede construir, construye (como arriba);
- si está en el frente y no puede, sale una burbuja junto a la fecha:
  `future_tomorrow` (ver 3.6). No se mueve nada.

Por debajo del 3000, el toque en la fecha sigue yendo a
`SkyEvents.nextDay` como hoy. Para llegar al 3000 se gira como siempre:
son unos seis Neptunos desde hoy.

**Ritmo.** Con 13 fases, unas dos semanas de visitas. Es un ritmo de
coleccionable, no de partida: el reloj se abre a diario de todos modos.

### 3.4 Las fases (orden fijo, cada una depende de las anteriores)

La masa se conserva a la vista: lo que pierde un cuerpo aparece en otro.
La fase 8 es el ejemplo más claro.

| # | Fase (`Future.Stage`) | Qué se ve en el dial | Depende de | Quién la imaginó |
|---|---|---|---|---|
| 1 | `ORBITAL_RING` | Un aro fino alrededor de la Tierra, a 1,6 veces el radio de su punto | — | Tsiolkovsky (torre, 1895), Artsutanov (ascensor, 1960), Birch (anillos orbitales, 1982) |
| 2 | `LAGRANGE_HABITATS` | Dos puntos diminutos **en el anillo de la Luna**, a ±60° de ella (L4 delante, L5 detrás) | 1 | O'Neill (1974); Hazelrigg le propuso L4/L5 en 1973 |
| 3 | `VENUS_CLOUDS` | Una banda clara fina sobre el punto de Venus | 1 | Landis (2003), ciudades flotantes a ~50 km |
| 4 | `MARS_WARMING` | Marte pasa, a lo largo del tramo, de óxido a óxido con casquetes azulados que encogen | 1 | Sagan (1973); límite de Jakosky y Edwards (2018); nanovarillas de Ansari et al. (2024) |
| 5 | `OUTER_MINING` | Un halo de 5 a 7 motas girando alrededor de Urano y de Neptuno | 1 | Palaszewski (NASA Glenn, 2013–2020) |
| 6 | `BELT_HABITATS` | Un anillo nuevo entre Marte y Júpiter. Empieza como motas dispersas y acaba como cuentas regulares | 2, 5 | O'Neill (hábitats con material de asteroides) |
| 7 | `VENUS_SUNSHADE` | Un arco corto entre Venus y el Sol que gira con Venus. Venus se enfría de amarillo a gris azulado a lo largo del tramo | 3 | Birch (1991) |
| 8 | `MERCURY_TO_SWARM` | **Mercurio encoge hasta desaparecer mientras crece el enjambre** (3.5). El Sol se oscurece | 6 | Armstrong y Sandberg (2013); la idea de base, Dyson (1960) |
| 9 | `EARTH_MOVED` | El anillo de la Tierra se abre de 1,00 a 1,05 UA (3.7) | 8 | Korycansky, Laughlin y Adams (2001) |
| 10 | `STAR_LIFTING` | El disco del Sol encoge un 10 % y se vuelve algo más anaranjado | 8 | Criswell (1985) |
| 11 | `SHKADOV_MIRROR` | Un arco fijo en el espacio, que no gira con nada, del lado hacia el que viaja el Sol (3.8) | 8 | Shkadov (1987) |
| 12 | `CAPLAN_ENGINE` | El espejo se pliega y en su lugar queda un motor (una marca pequeña) con dos chorros: uno largo hacia fuera y uno corto hacia el Sol | 10, 11 | Caplan (2019) |
| 13 | `MATRIOSHKA` | El enjambre se convierte en tres capas concéntricas, la exterior pasado el anillo de la Tierra. El Sol queda casi invisible | 8 | Bradbury (1997–1999) |

Notas por fase:

- **1.** El anillo de Birch está a unos 100–300 km de altura. A la escala
  del dial no es más que un aro pegado al punto: es un símbolo, no una
  medida. Se dibuja con el trazo de los anillos y no tapa la Luna.
- **2.** Los puntos de O'Neill eran los **L4/L5 del sistema Tierra–Luna**,
  no los del Sol y la Tierra, por eso van en el anillo de la Luna. Se
  calcula `moonLongitude ± 60°` con la longitud que ya recibe `draw`. Así,
  si la Luna está suelta (`detachedMoon`), los hábitats van con ella. Esto
  corrige lo que se dijo en la conversación previa: no van a 60° de la
  Tierra en su órbita alrededor del Sol.
- **4.** Hay que ser honesto en la tarjeta. Calentar Marte con CO₂ propio
  no basta: Jakosky y Edwards (2018) concluyen que no hay CO₂ accesible
  suficiente. Ansari et al. (2024) proponen nanovarillas fabricadas allí,
  que darían unos +30 K en una década, aunque calentar no basta para que
  Marte sea habitable. Por eso el dibujo **no lo pone verde**: solo
  encoge los casquetes y tiñe un poco.
- **5.** Urano y Neptuno, no Júpiter ni Saturno (vientos y pozo
  gravitatorio). El tamaño de los planetas no cambia (punto 3 de la
  sección 2).
- **6.** El dial hoy no dibuja el cinturón. Esta fase lo introduce. Radio
  del anillo: a medio camino entre Marte y Júpiter, (0,491 + 0,589) / 2 =
  **0,540** del radio. Masa del cinturón ≈ 2,4 × 10²¹ kg (≈3 % de la
  Luna), que da para entre 10⁸ y 10⁹ hábitats del tamaño de *Island Three*
  (apéndice A.2). "Millones" es prudente.
- **7.** El L1 de Venus está a ≈1,0 millones de km del planeta, un 0,93 %
  del radio de su órbita. A escala sería invisible. Se dibuja **simbólico**:
  un arco de ~25° centrado en la línea Sol–Venus, en el lado del Sol, a
  2,5 radios del punto de Venus.
- **8.** Es la pieza central (3.5). El anillo de Mercurio se desvanece con
  el planeta y, al terminar el tramo, Mercurio **deja de existir para el
  dial** (3.10).
- **10.** En el dial no se mueve ningún anillo. La expansión es uniforme
  (a ∝ 1/M, +11 % con M = 0,9) y en anillos equiespaciados no se nota.
  Tamaño y color del Sol en el apéndice A.5. El problema de la luz que
  llega a la Tierra (punto 1 de la sección 2) se cuenta en la tarjeta y se
  deja como decisión pendiente (sección 6).
- **12.** Caplan necesita el enjambre (para calentar y levantar materia de
  la superficie) y la materia levantada (combustible de los chorros). Es
  mucho más rápido que Shkadov: las fuentes divulgativas hablan de decenas
  de años luz por millón de años, frente a 0,03. La tarjeta lo dice sin dar
  una cifra exacta.
- **13.** Es el final. En las capas externas, el anillo de la Tierra
  queda **dentro** de una capa. Se dibujan semitransparentes y la Tierra
  sigue viéndose y tocándose.

### 3.5 El enjambre y el Sol (fase 8, y después 13)

Sea `p` el progreso de la fase 8 (0..1).

- **Mercurio**: radio del punto × (1 − p)^(1/3). Encoge como un volumen,
  no como un disco, así que al principio adelgaza despacio y al final se
  va deprisa. Su anillo baja de alfa con (1 − p).
- **Enjambre**: N anillos concéntricos finos entre 0,09 y 0,17 del radio
  del dial, por dentro de donde estaba Mercurio (0,20). Aparecen de dentro
  afuera, uno cada 1/N de p, con `N = 7`. Cada anillo es una
  circunferencia **discontinua**: muchos colectores, no una cáscara.
  Patrón de raya y hueco 3:2, y cada anillo gira despacio a su propia
  velocidad kepleriana relativa (los interiores, más deprisa). Así se lee
  como enjambre y no como diana.
- **Cobertura** = p, la masa de Mercurio ya convertida.
- **Sol**: alfa del disco × (1 − 0,85·cobertura). Nunca baja del 15 %:
  sigue siendo el botón de salida y tiene que verse. El halo
  (`sr * 1.75`) sigue los colores del tema y pasa a un tono rojizo con la
  cobertura: es el "brillo infrarrojo" de Dyson, dicho en el único idioma
  que tiene una pantalla.
- `sunAt` **no cambia**: el Sol se puede tocar aunque esté tapado.
- **Fase 13**: el enjambre se reagrupa en tres bandas (0,10–0,14,
  0,25–0,30 y 0,43–0,47). La tercera pasa la Tierra, como dice Bradbury:
  cada capa vive del calor de la anterior. El Sol baja al mínimo (15 %).

Por qué basta con Mercurio, en orden de magnitud (apéndice A.1): repartido
en una esfera de 1 UA, da 1,2 kg/m². Una lámina colectora con estructura
cabe holgada en eso. Una esfera a la distancia de Mercurio necesitaría
7,8 kg/m², que también es verosímil.

### 3.6 Nombres y créditos (la recompensa)

**Burbuja** (toque en la pieza), en una línea con el formato
`«Nombre» · la imaginó «quién»`. Vida de 4 s, no de 2,2. Solo para estas
piezas: `showMarkBubble` recibe la duración. **Sin años.** Al tocar, se
marca el bit de `seen`.

**Catálogo** (opcional, paso 4 de la sección 7): una página en ajustes,
"Futuro imaginado", con las fases construidas. Cada una con un párrafo y
su referencia completa (autor, título, año de **publicación**). Las que
faltan aparecen como "???". Es el coleccionable. Los años que aparecen
aquí son del pasado: cuándo se publicó la idea, no cuándo se hará.

Textos de la burbuja (claves nuevas en `values/strings.xml` y
`values-es/strings.xml`):

| Clave | ES | EN |
|---|---|---|
| `future_orbital_ring` | Anillo orbital · lo imaginaron Tsiolkovsky y Birch | Orbital ring · imagined by Tsiolkovsky and Birch |
| `future_lagrange` | Cilindros de O'Neill · los imaginó O'Neill | O'Neill cylinders · imagined by O'Neill |
| `future_venus_clouds` | Ciudades en las nubes · las imaginó Landis | Cloud cities · imagined by Landis |
| `future_mars` | Marte templado · lo imaginó Sagan | A warmer Mars · imagined by Sagan |
| `future_outer_mining` | Minas de helio-3 · las imaginó Palaszewski | Helium-3 mines · imagined by Palaszewski |
| `future_belt` | Hábitats del cinturón · los imaginó O'Neill | Belt habitats · imagined by O'Neill |
| `future_venus_shade` | Parasol de Venus · lo imaginó Birch | Venus sunshade · imagined by Birch |
| `future_swarm` | Enjambre de Dyson · lo imaginaron Dyson, Armstrong y Sandberg | Dyson swarm · imagined by Dyson, Armstrong and Sandberg |
| `future_earth_moved` | La Tierra, más lejos · la alejaron Korycansky, Laughlin y Adams | Earth, further out · moved by Korycansky, Laughlin and Adams |
| `future_star_lifting` | Sol aligerado · lo imaginó Criswell | A lightened Sun · imagined by Criswell |
| `future_shkadov` | Espejo de Shkadov · lo imaginó Shkadov | Shkadov mirror · imagined by Shkadov |
| `future_caplan` | Motor de Caplan · lo imaginó Caplan | Caplan engine · imagined by Caplan |
| `future_matrioshka` | Cerebro Matrioshka · lo imaginó Bradbury | Matrioshka brain · imagined by Bradbury |
| `future_tomorrow` | El futuro se construye de día en día | The future is built one day at a time |

Si alguna no cabe en la prueba que mide el español, se acorta el "quién"
(por ejemplo, "Dyson y otros"), nunca el nombre.

Mercurio, una vez desmontado, no se puede tocar. Tocar su antiguo anillo
no dice nada, y tocar el enjambre dice `future_swarm`. Los planetas
conservan su nombre moderno: `SkyAge.eraFor` sigue en `MODERN` pasado el
3000.

### 3.7 La Tierra desplazada (fase 9)

Los anillos están equiespaciados, así que una distancia real se traduce
interpolando **en logaritmo** entre los semiejes reales de la Tierra y de
Marte:

    f = ln(a / 1,000) / ln(1,524 / 1,000)
    anillo = ringFraction(EARTH) + f · (ringFraction(MARS) − ringFraction(EARTH))

- Con a = 1,05 UA (lo que pide un Sol un 10 % más brillante), f = 0,116 y
  el anillo pasa de 0,394 a **0,406**: unos 6 px en un dial de 500 px. Se
  nota al girar, y más con zoom.
- Korycansky et al. hablan de hasta 1,5 UA a lo largo de toda la vida del
  Sol. Eso es la órbita de Marte, así que no se usa: el dial se queda en
  el primer paso. La tarjeta lo cuenta.
- **El zoom.** `MAX_ZOOM` se calcula con el anillo de la Tierra **sin
  desplazar** y no se toca. El desplazamiento se multiplica por
  `(1 − dayMarkFade(zoom))`. Con el año de días a la vista (Tierra en el
  borde), la Tierra vuelve a su sitio y el calendario sigue siendo exacto.
- La Luna, sus hábitats y el aro de la fase 1 van con la Tierra.
- Centralizar en `OrreryDial.ringRadius(body, r, zoom, …)`, que ya usan
  `positionOf`, `bodyAt` y `drawRings`, para que lo dibujado y lo tocable
  no se separen.

### 3.8 El espejo de Shkadov y su dirección (fases 11 y 12)

- Un espejo de Shkadov es un *statite*: flota quieto porque la presión de
  la luz equilibra la gravedad. **No orbita**, así que en el dial es lo
  único que no gira con nada.
- El empuje lleva el Sol **hacia el espejo**: la luz que va hacia el
  espejo vuelve rebotada y sale por el lado contrario. Por eso el espejo
  va delante, del lado hacia el que viaja el Sol.
- Dirección elegida: el **ápex solar**, hacia donde el Sol ya se mueve
  (AR 18 h 28 min, Dec +30°). En eclípticas: **λ ≈ 280°**, β ≈ +53°. Se
  dibuja en la longitud 280° con `pointOn`, como cualquier otra longitud
  del dial (comprobar el sentido con una prueba: escenario 10). Así el sistema acelera en el sentido
  en que ya va, y la tarjeta puede decirlo.
- Forma: arco parabólico de ~70° de abertura, cóncavo hacia el Sol, a
  0,15 del radio del dial (dentro del enjambre, donde estaba Mercurio).
- Sombra, opcional: una cuña tenue que sale del espejo hacia fuera. Los
  planetas que la cruzan bajan un 30 % de alfa. Shkadov no fija el plano
  del espejo y no se ha encontrado una fuente sobre si sombrea los
  planetas, así que va como **opcional** y se deja fuera si confunde.
- Fase 12: el espejo se pliega (alfa y abertura bajan a 0) y en su sitio
  queda el motor de Caplan, una marca pequeña en λ = 280°. Le salen dos
  chorros finos con degradado: uno largo hacia fuera (λ = 280°, se aleja
  del Sol) y otro corto hacia el Sol. En el modelo de Caplan, el chorro
  exterior empuja el motor, el motor arrastra al Sol con su gravedad, y el
  chorro interior impide que el motor caiga en el Sol. El Sol viaja, como
  con el espejo, hacia el lado del motor.

### 3.9 Ajustes

- Subajuste de `ORRERY`: **"Futuro imaginado"** (`pref_orrery_future`),
  con la explicación "Pasado el año 3000, el cielo se llena de lo que se
  ha imaginado construir". Por defecto, decisión pendiente (sección 6).
- En `advanced_preferences.xml`: **"Volver a empezar el futuro"**. Pone
  `built`, `built_at` y `seen` a 0 con una confirmación.
- Comprobar en `Backup.kt` si las preferencias entran en la copia. Estas
  tres no son sensibles y deben entrar: perder dos semanas de colección al
  cambiar de móvil sería un castigo.

### 3.10 Dónde toca el código (guía, no prescripción)

- **`Future.kt`** (nuevo, hermano de `SkyAge.kt`): `enum class Stage`,
  `TRAMO_AÑOS` (en el código `STRETCH_YEARS`), `fun shownAt(atMs, built):
  Float`, `fun progress(stage, atMs, built): Float` y
  `fun goneAt(atMs, built): Set<Orrery.Body>` (hoy solo `MERCURY` cuando
  `progress(MERCURY_TO_SWARM) == 1`). Puro y sin Android, para probarlo en
  JVM como `SkyAge`.
- **`OrreryDial.draw` y `bodyAt`**: igual que con `unknown`, calculan por
  su cuenta `gone = Future.goneAt(...)` y se saltan esos cuerpos. Nada se
  pasa desde fuera, por la misma razón que da `bodyAt` ("so that what can
  be grabbed and what is drawn can never disagree").
- **`Orrery.aligned`**: un planeta desmontado no puede estar alineado.
  Hay que filtrar o el pie de la fecha diría "Mercurio, Venus… en línea".
- **`DialDebris` / caer planetas**: un planeta desmontado no se puede
  caer. Las piezas nuevas no caen (no son `Body`).
- **Orden de dibujo**: el enjambre y el espejo van **antes** de
  `drawSun`, para que el Sol los tape en el centro; el cinturón, con los
  anillos; los aros y halos de los planetas, justo antes de cada planeta.
- **`ClockView`**: la regla de construcción se mira cuando el orrery
  queda quieto (fin de `glide` o al soltar el dedo), no en cada frame. El
  toque en la fecha (`dateRowAt`) se reparte entre el comportamiento de
  hoy y el de 3.3. El pulso de "sin ver" pide frames solo mientras hay una
  pieza sin consultar a la vista.
- **Widget**: el widget del orrery enseña el presente. No cambia.

### 3.11 Escenarios (criterio de aceptación, como pruebas unitarias)

1. Año 2999, `built = 13`: no se dibuja nada del futuro, Mercurio está y
   se puede tocar. `scriptFor(2999) == SCREEN`.
2. Primera visita: `built = 0`, el dial queda quieto en el 3000,5 →
   `built = 1`, empieza un viaje hasta el final del tramo 1, y el aro de
   la Tierra aparece con pulso.
3. Segunda llegada al frente el mismo día (menos de 20 h): no se
   construye. El toque en la fecha enseña `future_tomorrow`.
4. 20 h y 1 min después, en el frente: `built = 2`.
5. `built = 8` y el dial en el final del tramo 8: `Future.goneAt`
   contiene `MERCURY`; `bodyAt` en el sitio exacto donde estaría Mercurio
   devuelve `null`; `aligned` no lo incluye.
6. Mismo `built = 8`, dial a mitad del tramo 8: el radio del punto de
   Mercurio es (0,5)^(1/3) ≈ 0,794 del normal, y Mercurio se puede tocar.
7. Volver por debajo del 3000 con `built = 8`: Mercurio de vuelta entero
   y `built` sigue siendo 8.
8. Fase 9 completa, zoom 1: anillo de la Tierra en 0,406 ± 0,001 del
   radio. A `MAX_ZOOM`, la Tierra en el mismo sitio que sin la fase 9.
9. Fase 2: los dos hábitats están a ±60° exactos de la longitud de la
   Luna que recibe `draw`, también con la Luna suelta.
10. Fase 11: el espejo está en λ = 280° en cualquier instante. Es lo único
    cuya posición no depende de `atMs`.
11. `sunAt` sigue devolviendo `true` en el centro con la fase 13 completa.
12. Ninguna cadena `future_*` contiene un número de cuatro cifras (regla
    "sin fechas"). Todas caben en la prueba que mide el español.
13. "Volver a empezar": `built = 0` y no queda nada pasado el 3000.
14. Ajuste apagado: pasado el 3000 se ve el cielo real y no se construye
    nada, pero el progreso se conserva.

## 4. Lo que no se toca

- Nada por debajo del 3000.
- Las posiciones de los planetas no se alteran en ningún caso; solo cambia
  el **radio del anillo** de la Tierra (fase 9), y solo en el dibujo.
- Las efemérides, `SkyEvents` y los cometas siguen igual.

## 5. Descartado, y por qué

| Idea | Por qué no |
|---|---|
| Mundo Anillo (Niven, 1970) | Su radio es la órbita de la Tierra y se pisarían; necesita la masa de un Júpiter y es inestable (punto 5 de la sección 2). |
| Topópolis (Gunkel; Niven en *Bigger Than Worlds*, 1974) | Un tubo enroscado alrededor del Sol no se lee en un dial visto desde arriba: sería otro anillo más. |
| Desmontar Venus | Excluye el parasol y no tiene una propuesta publicada equivalente que citar. |
| Encoger Júpiter o Saturno | La minería no cambia su masa de forma apreciable (punto 3 de la sección 2). |
| Guardar en Júpiter la masa del Sol | Lo encendería como estrella (punto 4 de la sección 2). |
| Mover visiblemente el Sol (Shkadov o Caplan) | Un dial heliocéntrico no puede enseñarlo. Se descarta mover las constelaciones del zodiaco: tendría que ser en millones de años y el tramo no tiene años. |
| Años de construcción ("en el 3400…") | Regla del propietario: el futuro no se predice. |
| Planetas verdes (Marte, Venus) | La literatura actual no lo sostiene a corto plazo (Jakosky y Edwards, 2018). Solo se tiñe un poco. |

## 6. Decisiones pendientes (del propietario, no de la sesión)

1. **¿"Futuro imaginado" activo por defecto?** Recomendado: sí. El juego
   solo arranca si alguien cruza el 3000, y quien lo cruza busca algo.
2. **Star lifting y la luz de la Tierra.** Con un 10 % menos de masa, la
   Tierra recibe un 53 % de la luz (apéndice A.5). Opciones:
   - (a) la tarjeta lo cuenta y el dibujo no hace nada más (recomendado);
   - (b) reducir el lifting a un 1 % (94 % de la luz), con un efecto
     visual casi nulo;
   - (c) añadir más adelante una fase de "espejos que devuelven la luz a
     la Tierra". Esta es invención nuestra, no una fuente.
3. **Sombra del espejo de Shkadov** (3.8): ¿se incluye?
4. **Ritmo**: ¿una fase por día (20 h), o algo más rápido al principio
   (por ejemplo, las tres primeras seguidas) para enganchar?
5. **Catálogo** (3.6): ¿se hace, o basta con la burbuja?

## 7. Orden sugerido

1. **`Future.kt` y la frontera** (3.1, 3.2, 3.3 sin animación, 3.9), con
   las fases 1 y 2 y los escenarios 1, 2, 3, 4, 7, 9, 13 y 14. Es el
   esqueleto del juego.
2. **Mercurio y el enjambre** (fase 8, 3.5, 3.10), con los escenarios 5,
   6, 11 y 12. Es lo más vistoso y lo que más toca: `bodyAt`, `aligned` y
   la caída.
3. **El resto de fases en orden** (3, 4, 5, 6, 7, 9 con 3.7, 10, 11 con
   3.8, 12 y 13), con los escenarios 8 y 10.
4. **Pulso, burbuja larga y catálogo** (3.3, 3.6).
5. Capturas en `ScreenshotTest` con `built = 13` en tres puntos (final de
   los tramos 2, 8 y 13) y un apunte en `ROADMAP.md`.

## Apéndice A. Cálculos

Constantes: M☉ = 1,989 × 10³⁰ kg; M(Mercurio) = 3,301 × 10²³ kg;
M(Júpiter) = 1,898 × 10²⁷ kg; M(Luna) = 7,342 × 10²² kg;
1 UA = 1,496 × 10¹¹ m.

**A.1 Enjambre con Mercurio.** Área de una esfera de radio r = 4πr².

| r | Área | Mercurio entero | 70 % (metal) |
|---|---|---|---|
| 1 UA | 2,81 × 10²³ m² | 1,17 kg/m² | 0,82 kg/m² |
| 0,39 UA | 4,21 × 10²² m² | 7,84 kg/m² | 5,49 kg/m² |
| 0,2 UA | 1,12 × 10²² m² | 29,3 kg/m² | 20,5 kg/m² |

Cobertura completa a 1 UA con menos de 1 kg/m²: verosímil para láminas
colectoras. Armstrong y Sandberg siembran con 1 km² de paneles en Mercurio
y dejan crecer la fábrica exponencialmente.

**A.2 Cinturón.** Masa ≈ 2,4 × 10²¹ kg (3,3 % de la Luna). *Island
Three* (r = 4 km, L = 32 km) tiene 9,0 × 10⁸ m² de superficie. Con
1–10 t/m² de casco y blindaje (estimación propia, solo orden de magnitud),
cada uno pesa entre 9 × 10¹¹ y 9 × 10¹² kg. El cinturón da para entre
2,7 × 10⁸ y 2,7 × 10⁹ hábitats.

**A.3 Júpiter minado.** 10²⁰ kg / 1,898 × 10²⁷ kg = 5,3 × 10⁻⁸.

**A.4 Sol más brillante.** A ≈7–10 % por cada mil millones de años, la
Tierra necesita a = √(L/L₀) = 1,034–1,049 UA para recibir la misma luz.
En el dial se usa 1,05.

**A.5 Star lifting.** Aproximaciones de secuencia principal: L ∝ M⁴,
vida ∝ M^−2,5, T_ef ∝ M^0,6 (con R ∝ M^0,8). Pérdida de masa lenta:
a ∝ 1/M.

| M/M☉ | L | Órbita de la Tierra (sola) | Luz en la Tierra | Órbita para luz = 1 | Vida | T_ef | Masa quitada |
|---|---|---|---|---|---|---|---|
| 0,99 | 0,961 | 1,010 UA | 0,94 | 0,980 UA | ×1,03 | 5 740 K | 10 M♃ |
| 0,95 | 0,815 | 1,053 UA | 0,74 | 0,902 UA | ×1,14 | 5 600 K | 52 M♃ |
| 0,90 | 0,656 | 1,111 UA | 0,53 | 0,810 UA | ×1,30 | 5 420 K | 105 M♃ |
| 0,80 | 0,410 | 1,250 UA | 0,26 | 0,640 UA | ×1,75 | 5 050 K | 210 M♃ |

Con M = 0,9, Venus se abre sola hasta 0,80 UA: justo donde habría que
llevar la Tierra. En el dial: disco del Sol × 0,92 (R ∝ M^0,8) y el color
del Sol del tema mezclado un 30 % hacia un naranja de 5 400 K. Ojo: una
estrella aligerada no es idéntica a una estrella de esa masa desde el
nacimiento; la tabla es una aproximación.

**A.6 L1 de Venus.** r ≈ a·(m/3M☉)^(1/3) = 0,723 × 0,00934 = 0,00676 UA
≈ 1,01 millones de km (0,93 % del radio de su órbita).

**A.7 Shkadov.** Empuje de 1,28 × 10¹⁸ N; a = F/M☉ = 6,4 × 10⁻¹³ m/s².
En un millón de años: v = 20 m/s y d = 0,034 años luz. En mil millones:
20 km/s y ~34 000 años luz.

**A.8 Ápex solar.** AR 277°, Dec +30° → λ = 280,1°, β = +53,2°
(oblicuidad 23,439°).

**A.9 Anillos del dial.** 0,200, 0,297, 0,394, 0,491, 0,589, 0,686,
0,783, 0,880 (salto 0,0971). Tierra a 1,05 UA → 0,4055; a 1,10 UA →
0,4163.

## Apéndice B. Fuentes

Comprobadas en búsquedas el 17-12-2026, salvo las marcadas como "de
memoria", que la sesión debería confirmar antes de escribir el catálogo.

- Dyson, F. J. (1960). "Search for Artificial Stellar Sources of Infrared
  Radiation". *Science* 131, 1667–1668.
- Armstrong, S. y Sandberg, A. (2013). "Eternity in six hours:
  intergalactic spreading of intelligent life and sharpening the Fermi
  paradox". *Acta Astronautica*. https://www.fhi.ox.ac.uk/wp-content/uploads/intergalactic-spreading.pdf
- Wright, J. T. (2020). "Dyson Spheres". *Serbian Astronomical Journal*
  200, 1–18. https://arxiv.org/abs/2006.16734
- Korycansky, D. G., Laughlin, G. y Adams, F. C. (2001). "Astronomical
  Engineering: A Strategy for Modifying Planetary Orbits". *Astrophysics
  and Space Science* 275, 349–366. https://arxiv.org/abs/astro-ph/0102126
- Criswell, D. R. (1985). "Solar System Industrialization: Implications
  for Interstellar Migrations", en *Interstellar Migration and the Human
  Experience* (actas de Los Álamos, 1983). https://en.wikipedia.org/wiki/Star_lifting
- Shkadov, L. M. (1987). "Possibility of controlling solar system motion
  in the galaxy". 38.º Congreso de la IAF, Brighton, IAA-87-613.
  https://en.wikipedia.org/wiki/Stellar_engine
- Badescu, V. y Cathcart, R. B. (2000). "Stellar engines for Kardashev's
  Type II civilisations". *JBIS*.
- Caplan, M. E. (2019). "Stellar engines: Design considerations for
  maximizing acceleration". *Acta Astronautica* 165, 96–104.
  https://www.centauri-dreams.org/2026/04/30/moving-a-civilization-the-caplan-thruster/
- Horner, J. y Jones, B. W. (2008). "Jupiter – friend or foe? I: the
  asteroids". *International Journal of Astrobiology* 7, 251–261.
  https://arxiv.org/abs/0806.2795
- Jakosky, B. M. y Edwards, C. S. (2018). "Inventory of CO₂ available for
  terraforming Mars". *Nature Astronomy* 2, 634–639.
  https://www.nasa.gov/news-release/mars-terraforming-not-possible-using-present-day-technology
- Ansari, S., Kite, E. S., Ramirez, R., Steele, L. J. y Mohseni, H.
  (2024). "Feasibility of keeping Mars warm with nanoparticles". *Science
  Advances* 10, eadn4650. https://arxiv.org/abs/2409.03925
- Sagan, C. (1973). "Planetary engineering on Mars". *Icarus* 20.
  *De memoria.*
- Birch, P. (1991). "Terraforming Venus quickly". *JBIS* 44.
  https://en.wikipedia.org/wiki/Terraforming_of_Venus
- Birch, P. (1982). "Orbital ring systems and Jacob's ladders – I". *JBIS*
  35, 475–497. https://nss.org/wp-content/uploads/Orbital-Rings.pdf
- Landis, G. A. (2003). "Colonization of Venus". *AIP Conference
  Proceedings* 654. https://ntrs.nasa.gov/citations/20030022668
- O'Neill, G. K. (1974). "The colonization of space". *Physics Today*
  27(9), 32–40. https://nss.org/the-colonization-of-space-gerard-k-o-neill-physics-today-1974/
- O'Neill, G. K. (1976). *The High Frontier*. William Morrow. Sobre L4/L5
  y Hazelrigg: https://en.wikipedia.org/wiki/L5_Society
- Palaszewski, B. (2015). Minería atmosférica en el sistema solar
  exterior. NASA TM. https://ntrs.nasa.gov/citations/20150009496
- Bradbury, R. J. (1999). "Matrioshka Brains" (manuscrito).
  https://en.wikipedia.org/wiki/Matrioshka_brain
- Niven, L. (1970). *Ringworld*; (1979). *The Ringworld Engineers*.
  https://en.wikipedia.org/wiki/The_Ringworld_Engineers
- Tsiolkovsky (1895) y Artsutanov (1960), ascensor espacial. *De
  memoria.*
- Kardashev, N. S. (1964). "Transmission of information by
  extraterrestrial civilizations". *Soviet Astronomy* 8, 217. *De memoria*
  (no se cita en el dial; es contexto).
- Brillo del Sol, 7–10 % por cada mil millones de años:
  https://theconversation.com/the-sun-wont-die-for-5-billion-years-so-why-do-humans-have-only-1-billion-years-left-on-earth-37379
  y https://www.sciencedaily.com/releases/2013/12/131216142310.htm
- Estabilidad de los troyanos de la Tierra (contexto de L4/L5):
  https://arxiv.org/abs/1202.1086

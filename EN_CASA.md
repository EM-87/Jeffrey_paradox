# Weird Clock — ¿en casa? Probabilidad, cargadores y ventana aprendida

Documento de diseño para la sesión de programación. Escrito el 17-12-2026
sobre `claude/analog-clock-android-fhmquw` en `89443fd` (la 40.25 más los
commits del reloj de mesilla de ese día). **Este documento no toca código.**
Todo lo que describe está por hacer, salvo lo que la sección 1 da por hecho.
Al terminar cada paso, se apunta en `ROADMAP.md` como de costumbre.

## 0. Qué se pide

Hoy la app contesta "¿está en casa?" con sí, no o no sé. Se pide cambiarlo
por **una probabilidad de estar en casa ahora** (por ejemplo, 86 %), y que
cada función decida con su propio umbral:

- **Reloj de mesilla** (`Nightstand`): sale si P ≥ 0,85.
- **Clima** (`Whereabouts` → `WeatherStore`): con P ≥ 0,5 pide el tiempo de
  la localidad donde se duerme, aunque haya una posición reciente del
  trabajo.
- **Interior o exterior** (`Surroundings`): P sustituye a las constantes
  fijas de red como punto de partida.

Las pruebas que alimentan P son la costumbre de cada franja de la semana,
la red, la posición, el cargador y si está cargando. Todo se calcula en el
teléfono y se guarda cifrado. Lo único que sale del teléfono es lo que ya
salía (el clima), y sale más grueso que hoy.

## 1. Lo que ya existe (no rehacer)

| Pieza | Fichero | Qué hace hoy |
|---|---|---|
| Aprendizaje del domicilio | `Residence.kt` | Guarda hasta 1500 posiciones (120 días) con hora, carga, quietud y red. Las agrupa en sitios de 150 m. Casa es el sitio donde más se duerme: al menos 3 noches y 1,5 veces la puntuación del segundo, con vida media de 30 días. Cada posición ya tiene su probabilidad en log-odds (`atHome(s)`: curva `byHour` × carga × quietud). |
| Red de casa | `Residence.networkNow`, `linkNow`, `noteLink` | Con ubicación precisa, el BSSID. Sin ella, o con la app cerrada, la huella del router: puerta de enlace, DNS, servidor DHCP y dominio. Todo con hash SHA-256 y una sal guardada al lado (`residence.salt`). |
| ¿En casa ahora? | `Residence.atHomeNow` | `true` con la red o la huella de casa. Si no, mira una posición de menos de 20 min dentro del radio. Si no hay, `null`, que el reloj de mesilla trata como "no". |
| Dónde situar el clima y el sol | `Residence.where`, vía `Whereabouts.choose` | Gana una posición de menos de 6 h; si no hay, la red de casa da casa; si tampoco, la última posición. El resultado se escribe en `Prefs.LAST_LATITUDE`/`LAST_LONGITUDE`. |
| Reloj de mesilla | `Nightstand.kt`, `NightstandReceiver.kt`, `NightWindow.kt` | Veredictos OFF, BARRED, DAY, LOOSE, SPENT, BUSY, AWAY y SHOW. Mira con dos alarmas. Sale una vez por cada vez que se enchufa, y solo si se enchufó con la ventana nocturna ya abierta. |
| Interior o exterior | `Surroundings.kt`, `Ambience.kt` | Bayes con la luz, la altura del sol y la red (`ON_HOME_NETWORK` 0,98, `ON_WIFI` 0,92, `OFF_WIFI` 0,6). |
| Pruebas | `ResidenceTest`, `NightstandTest`, `NightstandWatchTest`, `NightstandModeTest`, `NightstandSettingsTest`, `WeatherStoreTest` | Se amplían; no se sustituyen. |

## 2. Fallos de hoy

Salen de leer el código; no se han reproducido en un móvil.

1. **Mismo router en otra casa.** La huella del router (puerta de enlace,
   DNS, DHCP y dominio) es la misma en dos casas de la misma compañía con
   el mismo modelo de router si la red es solo IPv4 (192.168.1.1 y los DNS
   del operador). `atHomeNow` acepta esa huella sin comprobar nada más, así
   que en casa de un amigo, de noche y cargando, el reloj de mesilla sale.
   Con IPv6 la puerta de enlace suele ser distinta en cada router; está sin
   comprobar.
2. **Vuelta del trabajo.** `where` mira primero la posición de menos de
   6 h. Si se llega a casa y la última posición es la del trabajo de hace
   2 h, el clima sigue siendo el del trabajo aunque el móvil ya esté en la
   wifi de casa.
3. **Casa sin wifi**, o con la wifi apagada de noche. Con la app cerrada
   no hay posición nueva, así que `atHomeNow` da `null` y el reloj de
   mesilla nunca sale.
4. **Enchufar antes de la ventana.** Con la ventana de 22 a 07, enchufar a
   las 21:30 da DAY, que desarma. Al abrirse la ventana, el móvil está
   enchufado pero desarmado (SPENT), así que esa noche no sale.
5. **Aprende despacio.** Solo toma posiciones con la app delante, y
   necesita 3 noches. Quien abre poco la app de noche tarda mucho más.

## 3. Diseño

### 3.1 La probabilidad

    logit P = logit(costumbre de la franja) + Σ log(LRᵢ) · 2^(−edadᵢ / hᵢ)

- Cada prueba aporta un **cociente de verosimilitud** (LR): cuánto más
  probable es verla estando en casa que fuera. Un LR mayor que 1 sube P,
  uno menor que 1 la baja.
- Cada prueba pierde peso con su **edad**, con una vida media hᵢ propia.
  Una posición del trabajo de hace 3 h ya casi no pesa (arregla el fallo 2)
  sin necesidad de la regla fija de 6 h.
- Ninguna prueba decide sola: P se recorta a [0,01; 0,99], y los valores
  de partida están elegidos para que una coincidencia aislada (el mismo
  router) no cruce el umbral de la mesilla si hay otra prueba en contra.
- Nueva API: `Residence.chance(context, nowMs): Chance?`, con P y el
  desglose por prueba (sirve para depurar y para la fila de ajustes). Es
  `null` mientras no haya casa aprendida, como hoy.
- `atHomeNow` desaparece o pasa a ser `chance() >= umbral`.

**Valores de partida** (se ajustan con los escenarios de 3.9, no a ojo):

| Prueba | LR de partida | Vida media h |
|---|---|---|
| BSSID de casa, conectado ahora | 50 | mientras siga conectado |
| BSSID conocido que no es de casa | 0,1 | mientras siga conectado |
| BSSID desconocido (con ubicación precisa) | 0,3 | mientras siga conectado |
| Huella del router de casa | aprendida: (vistas en casa + 1) / (vistas fuera + 1), empieza en 5, máximo 20 | mientras siga conectado |
| Huella de router desconocida | 0,5 | mientras siga conectado |
| Solo datos móviles | 0,7; o 1 si casa nunca ha tenido red | ahora |
| Posición dentro del alcance de casa | 20 | 30 min |
| Posición a más de 3 veces el alcance | 0,02 | 30 min |
| Cargador de casa | 8 | mientras siga enchufado |
| Cargador del trabajo | 0,1 | mientras siga enchufado |
| Cargador de otro sitio conocido | 0,2 | mientras siga enchufado |
| Cargador desconocido, habiendo uno de casa | 0,1 | mientras siga enchufado |
| Cargando, sin cargador de casa conocido todavía | `CHARGING_NIGHT` / `CHARGING_DAY` de hoy | ahora |
| Quieto o en movimiento (solo con la app delante) | `STILL` / `MOVING` de hoy | 20 min |

Entre "dentro del alcance" y "a más de 3 veces el alcance", el LR se
interpola en logaritmo. Si el cargador está identificado se usa su LR **en
lugar** del de "cargando", no además, para no contarlo dos veces.

**Ejemplo con estos valores** (escenario 3 de 3.9): sábado a la 01:00, con
una costumbre del 85 % (logit 1,73). La huella del router coincide (+1,61)
y el cargador es desconocido habiendo uno de casa (−2,30). Total 1,04,
P = 0,74: por debajo de 0,85, así que la mesilla no sale. En casa, con la
misma huella y el cargador de casa (+2,08), saldría 5,42, P = 0,99. Con un
LR de 0,5 para el cargador desconocido, el primer caso daría 0,93 y
saldría: por eso es 0,1.

### 3.2 Costumbre semanal (la franja)

- Una tabla de 7 días × 24 horas (168 franjas) con la probabilidad de
  estar en casa en esa franja: el "martes a las 22:00".
- Cada franja es una Beta sembrada con la curva `byHour` de hoy como 4
  observaciones ficticias, de modo que el primer día ya da lo mismo que hoy.
- Se actualiza con cada observación segura: P ≥ 0,8 cuenta como casa y
  P ≤ 0,2 como fuera. Las observaciones intermedias no se cuentan, para que
  la tabla no se alimente de sus propias dudas.
- Vida media de 30 días, la misma que el resto de `Residence`.
- Sustituye a `byHour` como punto de partida, tanto en P como en
  `atHome(s)` al puntuar noches.

### 3.3 Red

- La huella del router deja de bastar sola. Cada huella guarda cuántas
  veces se ha visto con P alta y cuántas con una posición lejos de casa.
  Si alguna vez se ve lejos, su LR baja; así se aprende la coincidencia del
  fallo 1.
- Los links que hoy guarda `noteLink` pasan a ser estas huellas con
  contadores.
- Se mantiene la regla actual de aprender una red como de casa
  (`NETWORK_NIGHTS`, `NETWORK_SHARE`).

### 3.4 Posición

- Solo la que ya llega: `lastKnown` y el proveedor pasivo con la app
  delante. No se pide ubicación en segundo plano (ver 5).
- La edad entra por el decaimiento de 3.1. Desaparecen `FRESH_MS` y
  `NOW_MS` como cortes duros.

### 3.5 Cargadores: huella, lista y modo aprendizaje

**Huella.** Tipo de enchufe (`EXTRA_PLUGGED`: AC, USB, inalámbrico o base),
más la corriente y el voltaje máximos que anuncia el cargador. Estos dos
vienen en los extras `max_charging_current` y `max_charging_voltage` de
`ACTION_BATTERY_CHANGED`. Son extras ocultos de AOSP y **no todos los
fabricantes los rellenan**: hay que comprobarlo en 2 o 3 móviles reales
antes de construir encima. Si vienen a 0, la huella es solo el tipo, con
LR débil. Los valores se redondean a escalones (0,5 A y 1 V) porque
oscilan. Medir la corriente real de los primeros minutos
(`BATTERY_PROPERTY_CURRENT_NOW`) es más ruidoso y solo se intenta si lo
anterior no distingue.

**Se puede leer con la app cerrada y sin permisos.** Es lo mismo que ya
hace `Residence.charging`.

**Lista con etiquetas automáticas**, según dónde se ve cada huella:

- *Casa*: el 70 % o más de sus enchufadas, con P ≥ 0,8 por otras pruebas.
- *Trabajo*: visto en el sitio "de día". `Residence` necesita aprender este
  sitio, que hoy no puntúa: el de más horas en días laborables entre las 8
  y las 19.
- *Otro sitio conocido* (casa de un amigo, de la familia): un sitio que se
  repite y no es ni casa ni trabajo.
- *Desconocido*: menos de 3 enchufadas.

Como máximo 16 cargadores. Cada uno guarda su huella (con HMAC, ver 4),
sus contadores por etiqueta con decaimiento y la última vez que se vio.

**Modo aprendizaje.** Si el cargador de casa no aparece en 7 noches y uno
nuevo se enchufa 3 noches con P ≥ 0,8 por otras pruebas (red o posición),
el nuevo pasa a ser de casa. El viejo baja con la vida media, sin borrarse
de golpe, por si vuelve. Lo mismo vale para una mudanza.

**Límite.** Medio país tiene el mismo modelo de cargador, así que su LR es
moderada y nunca decide sola.

### 3.6 Ventana nocturna aprendida

- Por cada día de la semana se guardan las horas a las que se enchufa en
  casa de noche (P ≥ 0,8, entre las 18:00 y las 06:00). El inicio de la
  ventana es el percentil 10 menos 30 min. Hacen falta 3 muestras de ese
  día; con menos se agrupan laborables y fin de semana, y si tampoco hay,
  se usa la ventana fija de los ajustes.
- La ventana pasa a tener dos modos en ajustes: *automática*
  (aprendida) o *manual* (la de hoy).
- **Arreglo del fallo 4.** Un móvil que ya está enchufado cuando se abre
  la ventana sale si se enchufó en los 90 min anteriores y nadie lo ha
  tocado desde entonces. Se mantiene la intención del diseño actual: un
  móvil enchufado desde la tarde no salta al llegar la noche.

### 3.7 Consumidores

- `Nightstand.decide`: `f.homeOnly && f.atHome() != true` pasa a ser
  `f.homeOnly && (f.chance() ?: 0.0) < UMBRAL_MESILLA`, con 0,85 de
  partida. AWAY vuelve a mirar como hoy.
- `Residence.where`: casa si P ≥ 0,5, aunque haya una posición reciente
  fuera. Una posición lejos de casa solo gana si P < 0,5 (arregla el
  fallo 2).
- `Surroundings`: P(en casa) sustituye a `ON_HOME_NETWORK` como punto de
  partida de "bajo techo". Fuera de casa siguen `ON_WIFI` y `OFF_WIFI`.
- Ajustes (opcional): la fila "Dónde vives" muestra "Ahora: 86 % en casa"
  y, al tocarla, el desglose por prueba. Sirve para evaluar el sistema.

### 3.8 Comprobar que el 86 % es un 86 % (opcional)

Cada vez que la app está delante con una posición buena (precisión de
100 m o mejor), se calcula P **sin** esa posición y se anota en una tabla
de 10 tramos si de verdad estaba en casa. Si en el tramo del 80–90 % solo
acierta el 60 %, los LR están inflados. La tabla se guarda cifrada (ver 4)
y no sale del teléfono.

### 3.9 Escenarios (criterio de aceptación, como pruebas unitarias)

| # | Situación | Se espera |
|---|---|---|
| 1 | Martes 23:30, BSSID de casa, cargador de casa | P en el máximo (0,99), la mesilla sale |
| 2 | Martes 23:30, casa sin wifi, cargador de casa, sin posición reciente | P ≥ 0,85, sale |
| 3 | Sábado 01:00, casa de un amigo con el mismo router (la huella coincide), cargador desconocido, sin abrir la app allí | P < 0,85, no sale |
| 4 | El 3, pero la app se abrió allí hace 10 min (posición a 5 km) | P < 0,2 |
| 5 | Miércoles 19:00, vuelta del trabajo (otra localidad), wifi de casa, última posición del trabajo de hace 2 h | P ≥ 0,5, clima de casa |
| 6 | 23:00, USB del coche, en movimiento, sin wifi | P < 0,85 |
| 7 | 23:00, bar, cargador desconocido, wifi del bar (huella desconocida) | P < 0,5 |
| 8 | Mudanza: 10 noches en la casa nueva; el cargador viejo sin verse 7 noches, el nuevo 3 noches en casa | Casa y cargador de casa pasan a los nuevos |
| 9 | Recién instalada, nada aprendido | P = `null`: la mesilla no sale y el clima usa la posición (como hoy) |
| 10 | Lunes 21:30, enchufado en casa con ventana manual de 22 a 07 | Sale a las 22:00 (fallo 4) |
| 11 | Turno de noche: cuatro semanas durmiendo de 9 a 16 entre semana | La franja laborable de día pasa a ser de casa; la ventana automática se desplaza |

## 4. Ofuscación

Objetivo, tal como lo pide el propietario: que lo guardado no tenga
sentido para nadie más y que no se pueda ni buscar.

1. **Cifrado en reposo.** Todo lo de este documento (posiciones, huellas
   de red, cargadores, tabla semanal, ventana aprendida y calibración) se
   guarda con AES-256-GCM y una clave del Android Keystore: no exportable,
   y en hardware donde lo haya. Se usa el Keystore directamente, porque
   `androidx.security:security-crypto` está obsoleta.
2. **HMAC en lugar de sal.** Hoy la sal (`residence.salt`) está en la
   misma carpeta que los hashes: quien copie la carpeta puede probar BSSIDs
   hasta dar con el de casa. Con HMAC-SHA256 y la clave en el Keystore, los
   hashes no se pueden recalcular fuera del teléfono.
3. **Nombres neutros.** Nada de `residence.csv` ni `residence.links`: un
   solo fichero cifrado, con un nombre que no diga nada.
4. **Sin coordenadas de casa en claro.** Hoy `Whereabouts.remember`
   escribe el centro de casa, al metro, en `LAST_LATITUDE` y
   `LAST_LONGITUDE`. Esas preferencias van en la copia de Android (cuenta
   de Google) y en la copia de la app. Pasan a guardarse redondeadas a
   0,1° (unos 11 km), que al sol le basta: según `Whereabouts.kt`, un error
   de 100 km mueve el ocaso unos minutos. La posición fina vive solo en el
   fichero cifrado, y el clima la pide a `Residence`, no a las
   preferencias.
5. **Lo que sale, más grueso.** Cuando el clima se pide para casa
   (P ≥ 0,5), la posición se lleva al centro de una celda de 0,05°
   (unos 5 km) en lugar de redondear a 0,01°, para que la petición no
   señale la casa. Los modelos de 1–2 km pierden algo de detalle; se decide
   con `WeatherSourcesTest` y `WeatherForecastTest`. Fuera de casa sigue
   como hoy.
6. **Guardar menos.** Las posiciones en bruto se guardan 30 días (hoy 120).
   Las anteriores se resumen por sitio (centro, precisión, noches,
   puntuación). Con la vida media de 30 días, lo de más de 90 días ya pesa
   menos de 1/8.
7. **Nada en el log**: ni coordenadas ni huellas.
8. **Si se pierde la clave** (restauración en otro móvil, reseteo del
   Keystore): se borra todo y se vuelve a aprender. Mientras tanto P es
   `null`. Nunca debe causar un fallo de la app.
9. **Migración.** Las posiciones de `residence.csv` se pasan al fichero
   cifrado. Los hashes de red actuales no se pueden convertir a HMAC, porque
   son de un solo sentido: se descartan y las redes se vuelven a aprender
   (2 noches).
10. El interruptor **"Aprender dónde vives"** sigue borrándolo todo, clave
    incluida.

## 5. Descartado, y por qué

| Señal | Por qué no |
|---|---|
| Micrófono, ruido ambiente, detectar la TV | Android no deja grabar a una app en segundo plano, y no dice nada de la mesilla que no diga ya el cargador. |
| Redes wifi vecinas, ubicación en segundo plano | Exigen el permiso "Permitir siempre" y leen identificadores de terceros. Lo que arreglarían (casa sin wifi) lo cubre en gran parte el cargador. Solo se reabre si 3.5 falla en móviles reales. |
| Sensores con la app cerrada | Android no los entrega a apps en segundo plano desde la 9. |
| Buscar dispositivos en la red local | `Surroundings.kt` ya lo descarta por principio: lo que hay enchufado en casa no es asunto de un reloj. |
| Teclado, ratón, domótica | No dicen nada de si el móvil está en la mesilla. IFTTT solo envía. |
| Data brokers, agentes publicitarios | Romperían "nunca envía nada a su autor" (`PRIVACY.md`) y la exclusión escrita en `Residence.kt`. Además, su "domicilio" sería peor que el que ya hay en local a 150 m. |

## 6. Decisión pendiente (del propietario, no de la sesión)

`PRIVACY.md` no menciona el aprendizaje del domicilio, y con esto dejarían
de ser ciertas dos frases que ya afirma:

- "Readings are used in the moment, never stored": la quietud, sacada del
  acelerómetro, ya se guarda en cada posición.
- "Keeps the latitude and longitude": la app guarda un historial.

Ofuscar protege los datos, pero no cambia lo que la política afirma. Si se
decide incluirlo, una frase que no asusta:

> **ES:** Para saber si estás en casa (reloj de mesilla, clima), la app
> guarda en el teléfono, cifrado, un historial reciente de posiciones,
> redes y cargadores. No sale del teléfono, no entra en ninguna copia y se
> borra al apagar «Aprender dónde vives».
>
> **EN:** To tell whether you are at home (bedside clock, weather), the app
> keeps a recent, encrypted history of positions, networks and chargers on
> your phone. It never leaves the phone, is in no backup, and is erased
> when you turn off *Learn where you live*.

## 7. Orden sugerido

1. **P y sus consumidores** (3.1, 3.3, 3.4, 3.7), con los escenarios 1, 3,
   4, 5, 7 y 9 como pruebas. Arregla los fallos 1 y 2.
2. **Cifrado y HMAC** (4), antes de guardar nada nuevo, para no migrar dos
   veces.
3. **Cargadores** (3.5), después de comprobar en móviles reales qué dan los
   extras. Arregla el fallo 3. Escenarios 2, 6 y 8.
4. **Costumbre semanal y ventana aprendida** (3.2, 3.6). Arregla el fallo 4
   y parte del 5. Escenarios 10 y 11.
5. **Calibración** (3.8), opcional.

/* deepwords.c — what happened, or is to, at each stop of the road through all
 * the time there is (deeptime.h): the app's own words. */
#include "deeptime.h"
#include "words.h"

static const struct { const char *name[LANGUAGES], *story[LANGUAGES]; } SAID[DEEP_ROUND] = {
    {{"El principio", "The beginning"},
     {"El espacio, el tiempo y todo lo que hay, en todas partes a la vez y demasiado caliente para ser nada todavía. "
      "Qué hubo antes, si hubo un antes, no lo sabe nadie.",
      "Space, time and all there is, everywhere at once and too hot to be anything yet. What there was before, if "
      "there was a before, nobody knows."}},
    {{"La primera luz", "The first light"},
     {"Se despeja la niebla del principio y la luz queda libre. Sigue llegando de todas partes: algo de la nieve de "
      "los televisores antiguos era ella.",
      "The fog of the beginning clears and light goes free. It is still arriving from every side: some of the snow "
      "on an old television was it."}},
    {{"Las primeras galaxias", "The first galaxies"},
     {"Ya brilla la galaxia más lejana que se ha visto, MoM-z14. Las primeras estrellas tuvieron que ser anteriores, "
      "y nadie ha visto ninguna todavía.",
      "The farthest galaxy seen so far, MoM-z14, already shines. The first stars of all had to come before it, and "
      "nobody has seen one yet."}},
    {{"Una galaxia tragada", "A galaxy swallowed"},
     {"La joven Vía Láctea se traga otra galaxia, Gaia-Encélado. Algunas de sus estrellas siguen entre las que "
      "tenemos encima.",
      "The young Milky Way swallows another galaxy, Gaia-Enceladus. Some of its stars are still among those overhead."}},
    {{"El Sol empieza a brillar", "The Sun begins to shine"},
     {"Una nube de gas y polvo cae sobre sí misma, y en el centro hay una estrella. Antes de un millón de años ya "
      "está el núcleo de Júpiter, el primero de los planetas.",
      "A cloud of gas and dust falls in on itself, and in the middle there is a star. Within a million years there "
      "is the core of Jupiter, the first of the planets."}},
    {{"La Luna", "The Moon"},
     {"Un mundo del tamaño de Marte, Theia, choca con la Tierra recién hecha. Lo que salta se junta en órbita y es "
      "la Luna: mucho más cerca que hoy, enorme en el cielo.",
      "A world the size of Mars, Theia, hits the Earth, just made. What is thrown up comes together in orbit and is "
      "the Moon: far nearer than today, and huge in the sky."}},
    {{"Urano, tumbado", "Uranus knocked over"},
     {"Algo con el doble de masa que la Tierra tumba al joven Urano. Desde entonces rueda de lado por su órbita.",
      "Something with twice the mass of the Earth knocks the young Uranus over. It has rolled along its orbit on its "
      "side ever since."}},
    {{"Golpe a Marte", "Mars struck"},
     {"Un golpe abre Hellas: 2.300 kilómetros de ancho y siete de hondo, uno de los mayores cráteres del Sistema "
      "Solar.",
      "A blow opens Hellas: 2,300 kilometres wide and seven deep, one of the largest craters in the Solar System."}},
    {{"Golpe a Mercurio", "Mercury struck"},
     {"Un golpe abre la cuenca Caloris, de 1.550 kilómetros. Justo al otro lado el suelo está tan roto que lo llaman "
      "\"weird terrain\", el terreno extraño.",
      "A blow opens the Caloris basin, 1,550 kilometres wide. Right on the other side the ground is so broken up "
      "that it is called the weird terrain."}},
    {{"Los primeros rastros de vida", "The first traces of life"},
     {"Montículos en capas que dejaron unos microbios en las rocas del oeste de Australia. Hay quien dice haberlos "
      "visto más antiguos; estos son de los más seguros.",
      "Layered mounds left by microbes in the rock of Western Australia. Older ones have been claimed; these are "
      "among the surest."}},
    {{"Aire que respirar", "Air to breathe"},
     {"Microbios que viven de la luz llenan el aire con lo que les sobra: oxígeno. De eso vive todavía todo lo que "
      "respira.",
      "Microbes that live on sunlight fill the air with what they have left over: oxygen. Everything that breathes "
      "lives on it still."}},
    {{"El mayor cráter de la Tierra", "The greatest crater on Earth"},
     {"Una roca de 20 a 25 kilómetros abre un cráter de quizá 250 en lo que hoy es Sudáfrica. No queda rastro de "
      "ninguno mayor.",
      "A rock of 20 to 25 kilometres opens a crater perhaps 250 wide in what is now South Africa. No larger one can "
      "still be traced."}},
    {{"Animales por todas partes", "Animals everywhere"},
     {"En unos millones de años el mar se llena de animales: conchas, patas y los antepasados de casi todos los de "
      "hoy. La tierra firme sigue pelada.",
      "Within a few million years the seas fill with animals: shells, legs, and the ancestors of nearly all there "
      "are today. The land is still bare."}},
    {{"Los anillos de Saturno, quizá", "Saturn's rings, perhaps"},
     {"Demasiado limpios para ser viejos, dicen unos: menos de 400 millones de años. Otros dicen que se limpian "
      "solos y son tan viejos como Saturno. No está resuelto.",
      "Too clean to be old, say some: under 400 million years. Others say that they keep themselves clean and are as "
      "old as Saturn. It is not settled."}},
    {{"El último día de los dinosaurios", "The dinosaurs' last day"},
     {"Una roca de unos diez kilómetros, venida de más allá de Júpiter, cae en el Yucatán. Se extinguen tres de cada "
      "cuatro especies; de los dinosaurios solo quedan las aves.",
      "A rock some ten kilometres across, from beyond Jupiter, falls on the Yucatán. Three species in four die out; "
      "of the dinosaurs only the birds are left."}},
    {{"Alguien como nosotros", "Somebody like us"},
     {"Los huesos más antiguos que se atribuyen a nuestra especie, en Jebel Irhoud, Marruecos. Tenían fuego, y los "
      "mismos planetas encima.",
      "The oldest bones taken to be of our own species, at Jebel Irhoud in Morocco. They had fire, and the same "
      "planets overhead."}},
    {{"Un hierro en Arizona", "An iron stone in Arizona"},
     {"Un trozo de hierro de entre treinta y cincuenta metros abre el cráter Meteor: 1,2 kilómetros de ancho, y aún "
      "se puede pasear por su borde.",
      "A lump of iron thirty to fifty metres across digs Meteor Crater: 1.2 kilometres wide, and still there to walk "
      "round."}},
    {{"El hielo se retira", "The ice draws back"},
     {"Acaba de terminar la última glaciación. En un cerro de Anatolia, gente que ni siembra ni tiene rebaños "
      "levanta los círculos de piedra de Göbekli Tepe, de los primeros monumentos.",
      "The last ice age has just ended. On a hill in Anatolia, people who neither farm nor keep herds raise the "
      "stone rings of Göbekli Tepe, among the first monuments there are."}},
    {{0, 0}, {0, 0}},                                             /* the calendar */
    {{"Otra estrella polar", "Another pole star"},
     {"El eje de la Tierra, que tarda unos 26.000 años en dar una vuelta, apunta cerca de Vega. La Polar espera a "
      "que le vuelva a tocar.",
      "The Earth's axis, which takes some 26,000 years to go round once, points near Vega. Polaris waits for its "
      "turn to come again."}},
    {{"Pasa una estrella", "A star goes by"},
     {"Gliese 710 pasa a 10.600 veces la distancia de aquí al Sol, por la nube de la que vienen los cometas. Algunos "
      "empezarán a caer hacia aquí.",
      "Gliese 710 goes by at 10,600 times the distance from here to the Sun, through the cloud the comets come from. "
      "Some of them will start to fall this way."}},
    {{"A Marte le sale un anillo", "Mars gets a ring"},
     {"Fobos se acerca dos metros cada siglo. En 20 a 40 millones de años Marte lo deshará, y lo que era dará "
      "vueltas en un anillo.",
      "Phobos comes two metres nearer every century. In 20 to 40 million years Mars pulls it apart, and what it was "
      "goes round as a ring."}},
    {{"El último eclipse total", "The last total eclipse"},
     {"La Luna se aleja casi cuatro centímetros al año. Más o menos desde ahora ya no tapa el Sol entero.",
      "The Moon moves away nearly four centimetres a year. From about now on it no longer covers the whole of the "
      "Sun."}},
    {{"Se van los mares", "The seas go"},
     {"El Sol, que lleva toda la vida ganando brillo, da una décima parte más de luz que hoy. Los mares suben en "
      "vapor y ya no vuelven a caer.",
      "The Sun, which has been getting brighter all its life, gives a tenth more light than today. The seas go up as "
      "steam and do not come back down."}},
    {{"El Sol, gigante", "The Sun, a giant"},
     {"Sin hidrógeno en el corazón, el Sol se ha hinchado hasta 256 veces su tamaño. Se ha tragado Mercurio y Venus, "
      "y ahora va la Tierra.",
      "With no hydrogen left in its heart, the Sun has swollen to 256 times its size. Mercury and Venus have gone "
      "into it, and the Earth goes next."}},
    {{"El Sol se apaga", "The Sun goes out"},
     {"Suelta sus capas de fuera en un velo tenue y deja una enana blanca: medio Sol del tamaño de la Tierra, "
      "enfriándose para siempre.",
      "It lets its outer layers go in a thin veil and leaves a white dwarf: half the Sun in the size of the Earth, "
      "cooling for ever."}},
    {{"Andrómeda: a cara o cruz", "Andromeda: heads or tails"},
     {"Para entonces la Vía Láctea y Andrómeda se habrán juntado en una, o habrán pasado de largo. Con lo que se "
      "sabe hoy es una moneda en el aire.",
      "By now the Milky Way and Andromeda have run together into one, or have gone by each other. With what is known "
      "today it is a coin in the air."}},
    {{"La última estrella", "The last star"},
     {"Ya no queda gas para hacer otra. Se apaga la más pequeña y ahorradora de las rojas, y el cielo queda a "
      "oscuras.",
      "There is no gas left to make another. The smallest and thriftiest of the red ones goes out, and the sky is "
      "dark."}},
    {{"La materia se deshace, quizá", "Matter comes undone, perhaps"},
     {"Si los protones no duran para siempre, para entonces no queda ninguno: ni un planeta, ni una piedra. Nadie ha "
      "visto nunca deshacerse uno.",
      "If protons do not last for ever, by now there are none: not a planet, not a stone. Nobody has ever seen one "
      "come apart."}},
    {{"El último agujero negro", "The last black hole"},
     {"También ellos devuelven lo que pesan, poco a poco, como calculó Hawking. El mayor se va en un destello: la "
      "última luz que hay.",
      "They too give back what they weigh, a little at a time, as Hawking worked out. The largest goes in a flash: "
      "the last light there is."}},
    {{"Y después", "And after that"},
     {"Sin nada que tenga masa no se puede construir un reloj, y el tiempo no tiene con qué contarse. Penrose "
      "imagina que desde ahí todo vuelve a empezar: es una conjetura, no la teoría aceptada. Sigue.",
      "With nothing left that has mass no clock can be built, and time has nothing to be told by. Penrose imagines "
      "that it all begins again from there: a conjecture, not the accepted theory. Go on."}},
};

const char *deep_name(int stop) { return SAID[stop - DEEP_BEGINNING].name[lang]; }
const char *deep_story(int stop) { return SAID[stop - DEEP_BEGINNING].story[lang]; }

const char *deep_credit(int stop)
{
    /* Those of the dinosaurs' day too: there is no room for it there. */
    return stop == DEEP_ANIMALS ? T("Costas según Merdith y otros, 2021, CC BY 4.0",
                                    "Coasts after Merdith and others, 2021, CC BY 4.0") : 0;
}

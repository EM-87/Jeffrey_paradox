# Weird Clock for Game Boy Advance

[Español](README.md)

<img src="capturas/en/caras.png" alt="The six faces: hands with four cities, digits, nocturnal, the Earth, the Moon and the planets">

A bedside clock on a Game Boy Advance: six faces, twelve alarms, a calendar with notes, a
stopwatch, a countdown and an hourglass. It speaks English and Spanish. It is the port of
Weird Clock, the Android app in [`weird-clock/`](../weird-clock/), made from its version
40.40 and with a few things of 40.45.

The pictures come from the ROM, at twice its size. This is how to use it; how to build it,
test it and how it is made is in the [Spanish manual](README.md#compilar).

[What you need](#what-you-need) · [The first time](#the-first-time) ·
[Cards and buttons](#cards-and-buttons) · [The six faces](#the-six-faces) ·
[Alarms](#alarms) · [Calendar and notes](#calendar-and-notes) ·
[Stopwatches](#stopwatches) · [Settings](#settings) ·
[Sleep and battery](#sleep-and-battery) · [The time](#the-time) · [Status](#status) ·
[Credits](#credits)

## What you need

- **A console:** a Game Boy Advance or a GBA SP, and a cartridge with a clock (RTC) and
  32 KB of SRAM. The ROM takes a little over 4 MB.
- **Or an emulator.** In mGBA the cartridge's clock has to be turned on first, in its
  `config.ini`:

```ini
[override.CWCE]
hardware=1
```

With a cartridge that has no clock it also works, but asks for the time whenever it is
switched on.

## The first time

<img src="capturas/en/bienvenida.png" width="400" alt="The name, the clock, and a language on either side"> <img src="capturas/en/donde_estas.png" width="400" alt="Where are you?: the map and the list of places">

The clock asks two things: which language, and where you are. Summer time, the sun, the
stars, the Moon, and whether the hours are out of 12 or 24, all come from the place. It
asks for the time only if the cartridge does not know it.

All of it can be changed later, in the [settings](#settings).

## Cards and buttons

| | | |
|:-:|:-:|:-:|
| Calendar | **The clock's face** | Alarms |
| | Stopwatch | Countdown |

| Button | On the clock |
|---|---|
| L R | The previous or the next face |
| ← → | The calendar or the alarms |
| SELECT | The stopwatch, and back to the clock |
| START | The settings |
| ↑ ↓ A B | Each face has its own use for them |

What each button does is written beside the clock the first three times a card is opened,
and whenever you press one that does nothing there. Lists and editors have it written on
them.

### The face stands aside

<img src="capturas/en/a_un_lado.png" alt="The hands and the Moon, to one side, with what there is to know of the day; the sundial and the Earth, with the time, the next alarm and other cities">

With the hands, the sundial, the Earth and the Moon, the first press of ← or → does not
change the card: the face moves over, and what there was no room for comes up beside it.

- **←** The day: the date, the sun, the moon and the next thing to see in the sky. With the
  Moon and the Earth, what there is to know of that Moon or of that place.
- **→** The time in large figures, what rings next, and the time in the other cities.

A second press goes on to the card, and the other button takes the face back to the middle.
Leave it to one side, and there it stays. The digits and the planets fill the screen: with
them, one press is enough.

### Each face has its own calendar and stopwatch

| Face | Calendar | Stopwatch |
|---|---|---|
| Hands | With each day's moon and what is in the sky | With hands |
| Digits | The numbers and nothing else, as large as they fit | With charts |
| Sundial | In Latin and in Roman numerals | An hourglass |
| The Earth and the planets | The same as the hands' | With charts |
| The Moon | By moons instead of months | With charts |

## The six faces

### Hands

<img src="capturas/en/agujas.png" width="480" alt="The face with hands, with New York, Tokyo, Madrid and Sydney in the corners">

| Button | What it does |
|---|---|
| ↑ ↓ | Winds the second hand |
| A + ↑ ↓ | The minute hand |
| B + ↑ ↓ | The hour hand |

Let go, and a spring takes the hands back to the time, with a bounce. Press again half way,
and they stay where you caught them.

- **The dots round the rim** are what rings in the next twelve hours: filled for alarms,
  hollow for notes. Green before noon, blue after it.
- **On the dial,** the date and, depending on the hour, the sun or the moon in its phase.
- **In the corners,** up to four cities. Their dials are lighter where it is day.

There are six themes and five shapes, with twelve or twenty-four hours and three kinds of
numerals:

<img src="capturas/en/temas.png" alt="The six themes: midnight, ivory, neon, terminal, sunset and daylight">

### Digits

<img src="capturas/en/digitos.png" alt="Cyan segments, white flip cards, green rollers, red type, orange segments and, with the light look, blue flip cards on white">

| Button | What it does |
|---|---|
| ↑ ↓ | The mechanism |
| A | The colour: cyan, white, green, red or orange |
| B | The type: medium, light or black. The segments have none |

| Mechanism | How a figure changes |
|---|---|
| Lit segments | Bars that light up, with the unlit ones behind |
| Plain type | Printed figures: they just change |
| Flip cards | The upper leaf falls on its hinge and bounces |
| Rollers | The drum turns and goes slightly too far |

Below are the date, the next alarm if it is within twenty-four hours and, at the foot, the
other cities. With hours out of twelve, a moon goes with the morning's and a sun with the
afternoon's, as in the app.

### Sundial and nocturnal

<img src="capturas/en/sol.png" width="270" alt="London's sundial in June, with the blue shadow of the official time"> <img src="capturas/en/crepusculo.png" width="270" alt="The nocturnal, half open on the plate"> <img src="capturas/en/nocturnal.png" width="270" alt="The nocturnal, with the stars round the north pole">

| Button | What it does |
|---|---|
| ↑ ↓ | Runs the day, and the shadow with it. Let go, and it comes back to the time |
| A | The blue shadow of the official time |
| A + ↑ ↓ | Another city's dial; B goes back to yours |

The lines are those of the latitude, and the shadow falls where the sun puts it. How far it
is from the blue one is how far the sun's time is from the clock's. Round it, the motto of
the day.

When the sun sets, a nocturnal opens on the plate and tells the time by the stars. It is
the real sky round the pole, with 426 of them. Its arm goes through the two in the Plough
that point to Polaris (in the south, through Acrux) and shows the time on the ring.

### The Earth

<img src="capturas/en/tierra.png" width="270" alt="From over London, by night, with four more cities"> <img src="capturas/en/globo.png" width="270" alt="The globe from the side, in the morning"> <img src="capturas/en/polo.png" width="270" alt="From over the north pole, with the ring of the hours">

| Button | What it does |
|---|---|
| A | Another view: from over you, the globe from the side, the north pole or the south pole |
| A + the pad | Turns the globe by hand. Let go, and it comes back by itself |
| ↑ ↓ | Another city, and the globe rolls to it; B goes back to yours |
| B | From the poles, puts the ring of the hours on or takes it off |

- **From over you,** you stay still, and day and night go by.
- **From the side,** it is the sun that stays still, and the world turns under it.
- **From the poles,** your red dot goes round once a day. The red beads lead to your solar
  time and the blue ones to the official one. Without the ring, the Earth is larger.

From the side and from the poles, turning the globe is running the day, and the hours go
with it. The map is the month's, with its snow, and at night the cities light up.

### The Moon

<img src="capturas/en/luna.png" width="480" alt="The Moon, waxing gibbous, over London">

| Button | What it does |
|---|---|
| ↑ ↓ | Travels through the days |
| B | Travels to the next eclipse |
| A | Back to today |

Tonight's Moon, tilted as it hangs over your city, with the light falling on its relief. In
the corners: its phase, how much of it is lit, how high and in which direction to look for
it, and when it rises and sets.

<img src="capturas/en/eclipse.png" width="400" alt="The Earth's shadow, coming over the Moon on 20 December 2029"> <img src="capturas/en/eclipse_total.png" width="400" alt="The total eclipse of 31 December 2028, all red">

In an eclipse, the Earth's shadow goes over it at the right time, minute by minute. It
tells you from a day before.

### The planets

<img src="capturas/en/planetas.png" width="400" alt="The solar system, with Venus, Mars and Jupiter in line"> <img src="capturas/en/acorde.png" width="400" alt="Kepler's six planets in a chord of E minor: their rings and the Sun, lit">

| Button | What it does |
|---|---|
| ↑ ↓ | Travels through the days, faster and faster. Let go, and it slows down little by little |
| B | Travels to the next chord of the six |
| A | Back to today |

The eight planets and the Moon where they are, seen from the north, between the years 3995
BC and 2999.

- **They sing as they travel.** In 1619 Kepler gave each planet its notes, higher the faster
  it goes. The six he knew of are heard. Those in tune with one another light their rings;
  when all six are, the Sun lights up. It happens twenty times in seven thousand years.
- **They line up.** When three or more are in line with the Sun, it says so, and glasses
  ring.

#### All the time there is

<img src="capturas/en/tiempo.png" alt="Six of the stops: the beginning, the Sun begins to shine, the dinosaurs' last day, the last total eclipse, the giant Sun and Andromeda">

The planets' calendar ends, but the journey goes on. Past its two ends there are thirty
stops: eighteen back, to the beginning of the universe, and twelve on, to when there is
nothing left to tell the time by. At each of them something happens, and it tells you what.
After the end comes the beginning again.

To get there, hold ↓ for some seventeen seconds, or ↑ for some nine.

| Button | What it does |
|---|---|
| ↑ ↓ | The next stop. Held, it goes past |
| B | Tells it again |
| A | Back to today |

## Alarms

<img src="capturas/en/alarmas.png" width="400" alt="The list of alarms"> <img src="capturas/en/alarma.png" width="400" alt="An alarm's editor">

Up to twelve, with up to four times each. It comes with five already made, all of them off:
wake up, weekend, gym, one time and trash.

| Button | In the list |
|---|---|
| ↑ ↓ | Choose |
| A | On or off |
| SELECT | Edit it |
| START | A new one |

When you turn off one that repeats, for four seconds you can skip only the next time, with
→, and the rest still stand.

The signs on each alarm tell you at a glance whether it is a morning one (a sun) or an
afternoon one (a moon), whether it can be snoozed, whether the day breaks before it and
whether it has a mission.

| Field | What it can be |
|---|---|
| Time | The hour; A goes on to the minutes |
| + | More times for the same alarm: A adds them and takes them off |
| Days | ← → and A, one by one. SELECT: every day, weekdays, weekend or once |
| Name | Up to twelve letters |
| Sound | Bells, beep, ring bell, cockerel, rattlesnake, wolves, dog or baby. A plays it |
| Dawn | Off, or 1, 3, 5 or 10 minutes. A shows it |
| Snooze | Off, or 5, 10 or 15 minutes |
| At most | How many times it can be snoozed |
| Mission | Off, or a sum of level 1 to 5. A tries it |
| Delete | A |

In all the editors, ↑ ↓ go from field to field and ← → change the value; START saves and B
leaves without saving. On the keyboard, A types, B rubs out, SELECT is the space and L gives
the capitals and the signs.

<img src="capturas/en/amanecer.png" width="270" alt="The dawn, three minutes before the alarm"> <img src="capturas/en/suena.png" width="270" alt="The alarm ringing"> <img src="capturas/en/mision.png" width="270" alt="The sum to be solved">

- **Dawn:** before it rings, the screen goes from deep night to full day.
- **When it rings,** A, B, L or R snooze it and **L+R** stop it: L and R are the two buttons
  within reach with the SP closed. It gets louder for a minute and rings for up to three.
- **With a mission,** it does not stop until the sum is solved. Left unsolved, it comes back
  in five minutes.

**What an alarm clock cannot get wrong:**

- Two things at once do not hide each other: what is due while another rings waits, and
  rings afterwards. Each alarm keeps its own snooze.
- On the night in March when the clocks go forward, an alarm in the hour that is skipped
  rings an hour later. In October, when an hour comes twice, it rings only the first time.
- Everything is saved twice, by turns: if the console is switched off while saving, the copy
  before is still there.
- The only thing lost by switching off is what was snoozed.

## Calendar and notes

<img src="capturas/en/calendarios.png" alt="December 2026 in four calendars: the hands', the digits', the sundial's and the Moon's">

| Button | Over the months | Over the days |
|---|---|---|
| ↑ ↓ | Another month | A week |
| ← → | → goes back to the clock | A day |
| L R | Another month | Another month |
| A | Down to the days | Opens the day |
| B | Back to the clock | Up to the months |
| START | A note for today | A note for that day |
| SELECT | Today | Today |

It goes from the year 2000 to 2099. A green or a blue dot is a note with a time, before or
after noon; an orange one, a note without. The days gone by are dim: their notes can only be
read and deleted.

- **The hands' own** also marks eclipses, meteor showers and planets in opposition.
- **The Moon's** goes from new moon to new moon: new at the top, full at the foot, and in the
  middle the one of the day you choose. Each has its name and its number.

### The notes

<img src="capturas/en/nota.png" width="270" alt="A note on its paper, over the clock"> <img src="capturas/en/dia.png" width="270" alt="A day's notes"> <img src="capturas/en/editor_nota.png" width="270" alt="A note's editor">

A note is a text for a day. On that day the clock shows it on a piece of paper the first
time there is somebody there: when it is switched on, when it wakes, or when a button is
pressed after a while. **A** is for read, and **B** leaves it for an hour later.

| Field | What it can be |
|---|---|
| The text | Up to 72 letters |
| Day | When it is shown |
| Repeats | Never, or every week, month or year |
| Time | None, or one |
| Rings | No, on the dot, or before: 5, 10, 15 or 30 minutes, one or two hours, a day or a week |
| Delete | A |

There is room for forty. Those that do not repeat are deleted by themselves after a year.

## Stopwatches

<img src="capturas/en/cronometro.png" width="270" alt="The stopwatch with hands, with three laps and their ghosts"> <img src="capturas/en/carta.png" width="270" alt="The stopwatch with charts"> <img src="capturas/en/arena.png" width="270" alt="The hourglass">

SELECT, from the clock. ← → go between the stopwatch and the countdown.

| Button | Stopwatch | Countdown | Hourglass |
|---|---|---|---|
| A, or R | Start or stop | Start or stop | Start or stop |
| B, or L | Lap; stopped, reset | The whole of it again | The sand at the top again |
| ↑ ↓ | Wind it | Stopped, change it | Stopped, how long it lasts; running, turn it over |
| START | | Stopped, whether minutes, hours or seconds are changed | |

- **They go on with the console off,** if the cartridge has a clock.
- **Every lap leaves its ghost** on the dial, where the hands were.
- **With the stopwatch at zero,** B brings back the last run.
- **When the countdown ends** it sounds for a minute, whatever card is on. Any button stops
  it.

<img src="capturas/en/cuenta_atras.png" width="270" alt="The countdown"> <img src="capturas/en/arena_vuelta.png" width="270" alt="The hourglass, being turned over"> <img src="capturas/en/tramposo.png" width="270" alt="The CHEATER! stamp">

The hourglass lasts 3, 5, 10 or 15 minutes. Turned over while it runs, what had fallen is
what is left. And the stopwatch is not fooled: wind it a whole turn while it runs, or fake a
lap, and it stamps CHEATER! on the dial for ten minutes. B, with the stopwatch at zero, takes
it off.

## Settings

START, from the clock. L and R change the page, ↑ ↓ choose and ← → change; on the right you
see how it looks. A opens what opens and plays what sounds. B goes back to the clock.

<img src="capturas/en/ajustes_reloj.png" width="400" alt="Settings: Clock"> <img src="capturas/en/ajustes_esfera.png" width="400" alt="Settings: Dial">

| Clock | |
|---|---|
| Time | A: set it; ← →: 12 or 24 hours |
| Place | Your city, out of 677 |
| City 1 to 4 | Those shown beside the clock |
| Language | English or Spanish |

| Dial | |
|---|---|
| Theme | Midnight, ivory, neon, terminal, sunset or daylight |
| Shape | Round, square, hexagon, octagon or dodecagon |
| Hours | 12 or 24 round the dial |
| Numerals | Arabic, Roman or none |
| Second hand | Quartz (it ticks), mechanical (it beats) or smooth |
| Date, Sun and moon | Whether they are on the dial |

<img src="capturas/en/ajustes_sonido.png" width="400" alt="Settings: Sound"> <img src="capturas/en/ajustes_noche.png" width="400" alt="Settings: Night">

| Sound | |
|---|---|
| Hourly bells | Off, on the hour, and the half, and the quarters |
| Bell style | Grandfather clock, ship's bell (four-hour watches), gong, beeps or horn |
| Tick | With the hands |
| Beep | One or two every second, with the digits |
| Flip cards | The clack of the cards |
| Planets | What they sing |
| Alarms | Rising, or at once |

| Night | |
|---|---|
| Look | By the sun, dark or light |
| Dim | A little or a lot, by night |
| Sounds | The clock's own, by night: as by day, low or none. Alarms always ring |
| From, Until | Which hours are the night |

**The look** changes the background, the cards, the digits and the sundial; and the hands, if
their theme is midnight. "By the sun" is light from sunrise to sunset in your city. The
Earth, the Moon and the planets are always dark.

<img src="capturas/en/aspectos.png" alt="The same clock, with the dark look and with the light one">

**Places** are chosen on a map with its day and its night: ↑ ↓ one by one, ← → by pages, L
and R by letters.

<img src="capturas/en/lugares.png" width="400" alt="The list of places, with its map"> <img src="capturas/en/en_hora.png" width="400" alt="Setting the time">

## Sleep and battery

<img src="capturas/en/ajustes_bateria.png" width="400" alt="Settings: Battery"> <img src="capturas/en/dormir.png" width="400" alt="The sleep card: asleep or only dark">

| Battery | |
|---|---|
| Sleep now | The sleep card. START and then SELECT, from the clock, also open it |
| Auto sleep | After 1, 5, 15 minutes or an hour untouched |
| Battery saver | No second hand and no sounds but the alarms: the screen changes once a minute |

Asleep, the console uses next to nothing, and any button wakes it.

For an alarm to wake it too, the cartridge has to know how to call it, and hardly any does.
The program finds out by itself and says so.

- **If it does,** the console wakes a minute before an alarm or the hourly bells, rings, and
  goes back to sleep.
- **If it does not,** and there is something to ring, you choose: **asleep**, which uses as
  little as it can and does not ring, or **only dark**, which uses more and rings. If it goes
  to sleep by itself, it stays in the dark.

## The time

- **Who keeps it:** the cartridge's clock, with the console off too. If the cartridge does
  not let its time be written, the program keeps the difference.
- **Setting it:** START → Clock → Time → A. When you save, the seconds start from zero.
- **Summer time** changes by itself, by your city's rules.
- **If you move to a place** with another time, it asks whether the clock changes with it or
  already had the time there.

## Status

Everything in this manual is done.

- **On a GBA SP** (AGS-101) with an EZ-Flash IV, it has been tried up to ROM 13b.
- **Only in the emulator,** what came with ROM 14: the new buttons of the lists and the
  editors, the notes, each face's calendar and stopwatch, the light look, the faces that
  stand aside, the globe that turns, the planets that sing and all their time, and the
  battery saver.

## Credits

- **Maps of the Earth:** NASA, Blue Marble and night lights. Public domain.
- **The Moon:** NASA's Scientific Visualization Studio,
  [CGI Moon Kit](https://svs.gsfc.nasa.gov/4720). Public domain.
- **The planets:** the orbital elements of E. M. Standish, of JPL. What they sing, from
  Johannes Kepler's *Harmonices Mundi* (1619).
- **The coasts of 66 and 540 million years ago:** Merdith and others (2021), *Extending
  full-plate tectonic models into deep time*, by the GPlates Web Service, simplified.
  [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
- **Mars, Mercury and the first light of the universe:** NASA, from Viking, MESSENGER and
  WMAP. Public domain. The other worlds of that time are made up: nobody knows how they
  were.
- **The eclipses:** worked out with Jean Meeus's *Astronomical Algorithms*, and checked one
  by one against NASA's catalogues, by Fred Espenak and Jean Meeus.
- **The stars:** Hoffleit and Warren, *The Bright Star Catalogue*.
- **Time zones and summer time:** the IANA time zone database. Public domain.
- **The wolves:** National Park Service and MSU Acoustic Atlas / Jennifer Jerrett, recorded
  in Yellowstone. Public domain.
- **The baby:** a recording by "the_yura", on Wikimedia Commons. CC0.
- **Typefaces:** Roboto (Apache 2.0) and Noto Serif (SIL OFL 1.1), by Google.
- **`gbafix`:** devkitPro. LGPL.

The other sounds are computed, as in the app.

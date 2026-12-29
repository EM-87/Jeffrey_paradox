# Weird Clock for Game Boy Advance

[Español](README.md)

<img src="capturas/en/caras.png" alt="The six faces: hands with four cities, digits, nocturnal, the Earth, the Moon and the planets">

A bedside clock on a Game Boy Advance: six faces, twelve alarms, a calendar with
reminders, a stopwatch, a countdown and an hourglass. It speaks English and Spanish. It
is the port of Weird Clock, the Android app in [`weird-clock/`](../weird-clock/), from its
version 40.40.

The pictures come from the ROM, at twice its size. This is how to use it; how to build
it, test it and how it is made is in the [Spanish manual](README.md#compilar).

[What you need](#what-you-need) · [The first time](#the-first-time) ·
[Cards and buttons](#cards-and-buttons) · [The six faces](#the-six-faces) ·
[Alarms](#alarms) · [Calendar and reminders](#calendar-and-reminders) ·
[Stopwatch, countdown and hourglass](#stopwatch-countdown-and-hourglass) ·
[Settings](#settings) · [Sleep](#sleep) · [New Year's Eve](#new-years-eve) ·
[The time](#the-time) · [Status](#status) · [Credits](#credits)

## What you need

- **A console:** a Game Boy Advance or a GBA SP, and a cartridge with a clock (RTC) and
  32 KB of SRAM. The ROM takes 4 MB.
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

There are six cards, in two rows:

| | | |
|:-:|:-:|:-:|
| Calendar | **Clock** | Alarms |
| Hourglass | Stopwatch | Countdown |

| Button | What it does |
|---|---|
| ← → | The card beside it |
| SELECT | The other row |
| L R | On the clock, the previous or the next face |
| START | On the clock, the settings |

What each button does is written beside the clock the first three times a card is opened,
and whenever you press one that does nothing there. Lists and editors have it at the foot.
In the editors, START saves and B leaves without saving.

## The six faces

### Hands

<img src="capturas/en/agujas.png" width="480" alt="The face with hands, with New York, Tokyo, Madrid and Sydney in the corners">

| Button | What it does |
|---|---|
| ↑ ↓ | Winds the second hand |
| A + ↑ ↓ | The minute hand |
| B + ↑ ↓ | The hour hand |

Let go, and a spring takes the hands back to the time, with a bounce. Press again half
way, and they stay where you caught them.

- **The dots round the rim** are what rings in the next twelve hours: filled for alarms,
  hollow for reminders. Green before noon, blue after it.
- **On the dial,** the date and, depending on the hour, the sun or the moon in its phase.
- **In the corners,** up to four cities. Their dials are lighter where it is day.

There are six themes and five shapes, with twelve or twenty-four hours and three kinds of
numerals:

<img src="capturas/en/temas.png" alt="The six themes: midnight, ivory, neon, terminal, sunset and daylight">

### Digits

<img src="capturas/en/digital_segmentos.png" width="270" alt="Segments"> <img src="capturas/en/digital_imprenta.png" width="270" alt="Type"> <img src="capturas/en/digital_paletas.png" width="270" alt="Flip cards"> <img src="capturas/en/digital_rodillos.png" width="270" alt="Rollers"> <img src="capturas/en/digital_lumitime.png" width="270" alt="Lumitime">

**↑ ↓** change the mechanism:

| Mechanism | How a figure changes |
|---|---|
| Lit segments | Bars that light up, with the unlit ones behind |
| Plain type | Printed figures: they just change |
| Flip cards | The upper leaf falls on its hinge and bounces |
| Rollers | The drum turns and goes slightly too far |
| Lumitime | Neon behind a shutter; the seconds are a star |

Below are the date, the next alarm if it is within twenty-four hours and, at the foot, the
other cities. With hours out of twelve, a moon goes with the morning's and a sun with the
afternoon's, as in the app.

### Sundial and nocturnal

<img src="capturas/en/sol.png" width="400" alt="London's sundial in June, with the blue shadow of the official time"> <img src="capturas/en/nocturnal.png" width="400" alt="The nocturnal, with the stars round the north pole">

| Button | What it does |
|---|---|
| ↑ ↓ | Another city's dial; B goes back to yours |
| A | The blue shadow of the official time |

The lines are those of the latitude, and the shadow falls where the sun puts it. How far
it is from the blue one is how far the sun's time is from the clock's. Round it, the motto
of the day.

When the sun sets, a nocturnal takes its place and tells the time by the stars. It is the
real sky round the pole, with 426 of them. Its arm goes through the two in the Plough that
point to Polaris (in the south, through Acrux) and shows the time on the ring.

### The Earth

<img src="capturas/en/tierra.png" width="400" alt="The northern hemisphere by night, with five cities"> <img src="capturas/en/globo.png" width="400" alt="The globe, at noon in London">

| Button | What it does |
|---|---|
| ↑ ↓ | Another city; B goes back to yours |
| A | The view: from the north pole, from the south pole, or the globe |

The sun stays on the right and the world turns under it: the red dot, where you are, goes
round once a day. The red beads lead to your solar time and the blue ones to the official
one. The map is the month's, with its snow, and at night the cities light up.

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

<img src="capturas/en/planetas.png" width="480" alt="The solar system, with Venus, Mars and Jupiter in line">

| Button | What it does |
|---|---|
| ↑ ↓ | Travels through the days, faster and faster |
| A | Back to today |

The eight planets and the Moon where they are, seen from the north, between the years 1
and 2999. When three or more are in line with the sun, it says so.

## Alarms

<img src="capturas/en/alarmas.png" width="400" alt="The list of alarms"> <img src="capturas/en/alarma.png" width="400" alt="An alarm's editor">

Up to twelve, with up to four times each.

| Button | In the list |
|---|---|
| ↑ ↓ | Choose |
| A | Edit |
| R | A new one |
| L | On or off |

When you turn off one that repeats, for four seconds you can skip only the next time: L
again, and the rest still stand.

| Field | What it can be |
|---|---|
| Time | ↑ ↓ the minute, A + ↑ ↓ the hour; ← → its other times, which A adds or removes |
| Days | ← → and A, day by day; ↑ ↓ every day, weekdays, weekend or once |
| Name | Up to twelve letters |
| Sound | Bells, beep, ring bell, cockerel, rattlesnake, wolves, dog or baby; A plays it |
| Dawn | Off, or 1 to 10 minutes; A shows it |
| Snooze | Off, 5 or 10 minutes |
| At most | How many times it can be snoozed |
| Mission | Off, or a sum of level 1 to 5; A tries it |
| Delete | A |

<img src="capturas/en/amanecer.png" width="270" alt="The dawn, three minutes before the alarm"> <img src="capturas/en/suena.png" width="270" alt="The alarm ringing"> <img src="capturas/en/mision.png" width="270" alt="The sum to be solved">

- **Dawn:** before it rings, the screen goes from deep night to full day.
- **When it rings,** L or R snooze it and **L+R** stop it: the two buttons within reach
  with the SP closed. It gets louder for a minute and rings for up to three.
- **With a mission,** it does not stop until the sum is solved. Left unsolved, it comes
  back in five minutes.

**What an alarm clock cannot get wrong:**

- Two things at once do not hide each other: what is due while another rings waits, and
  rings afterwards. Each alarm keeps its own snooze.
- On the night in March when the clocks go forward, an alarm in the hour that is skipped
  rings an hour later. In October, when an hour comes twice, it rings only the first time.
- Everything is saved twice, by turns: if the console is switched off while saving, the
  copy before is still there.
- The only thing lost by switching off is what was snoozed.

## Calendar and reminders

<img src="capturas/en/calendario.png" width="270" alt="December 2026, with each day's moon"> <img src="capturas/en/dia.png" width="270" alt="A day's reminders"> <img src="capturas/en/recordatorio.png" width="270" alt="A reminder's editor">

| Button | Over the months | Over the days |
|---|---|---|
| ↑ ↓ | Another month | A week |
| ← → | → goes back to the clock | A day |
| L R | Another month | Another month |
| A | Down to the days | Opens the day |
| B | Back to the clock | Up to the months |
| START | Today | Today |

Each day has its moon; a green or a blue dot if there are reminders before or after noon;
and marks for eclipses, meteor showers and planets in opposition. It goes from the year
2000 to 2099.

Inside a day, R makes a reminder. There is room for forty. Each has a time, a day, a name,
and whether it rings or is only written down, and it can:

- warn you on the dot, 5, 10, 15 or 30 minutes before, one or two hours, a day or a week
  early;
- repeat every week, month or year. Those that do not repeat are deleted by themselves
  after a year.

## Stopwatch, countdown and hourglass

<img src="capturas/en/cronometro.png" width="400" alt="The stopwatch, with three laps and their ghosts"> <img src="capturas/en/cuenta_atras.png" width="400" alt="The countdown">

| Button | Stopwatch | Countdown | Hourglass |
|---|---|---|---|
| R | Start or stop | Start or stop | Start or stop |
| L | Lap; stopped, reset | Reset | Reset |
| ↑ ↓ | Wind it | Seconds | Turn it over |
| A | With ↑ ↓, the minute hand | With ↑ ↓, minutes | Stopped, how long it lasts |
| B | With ↑ ↓, the hours; alone, the crown | With ↑ ↓, hours; alone, the crown | The crown |

- **They go on with the console off,** if the cartridge has a clock.
- **Every lap leaves its ghost** on the dial, where the hands were.
- **The crown,** with the stopwatch at zero, brings back the last run; on the countdown,
  the last length.
- **When the countdown ends** it sounds for a minute, whatever card is on. Any button
  stops it.

<img src="capturas/en/arena.png" width="270" alt="The hourglass"> <img src="capturas/en/arena_vuelta.png" width="270" alt="The hourglass, being turned over"> <img src="capturas/en/tramposo.png" width="270" alt="The CHEATER! stamp">

The hourglass lasts 3, 5, 10 or 15 minutes. Turned over while it runs, what had fallen is
what is left. And the stopwatch is not fooled: wind it while it runs, or fake a lap, and it
stamps CHEATER! on the dial for ten minutes. The crown takes it off.

## Settings

START, from the clock. L and R change the page, ↑ ↓ choose and ← → change; on the right you
see how it looks. On the sounds, A plays them.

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
| Hourly bells | On the hour, and the half, and the quarters |
| Bell style | Grandfather clock, ship's bell (four-hour watches), gong, beeps or horn |
| Tick | With the hands |
| Beep | One or two every second, with the digits |
| Flip cards | The clack of the cards |
| Alarms | Rising, or loud from the start |
| New Year's Eve | Whether it is celebrated; A rehearses it |

| Night | |
|---|---|
| Sleep now | The [sleep](#sleep) card |
| Auto sleep | After 1, 5, 15 minutes or an hour untouched |
| Dim | A little or a lot |
| Sounds | The clock's own: as by day, low or none. Alarms always ring |
| From, Until | Which hours are the night |

**Places** are chosen on a map with its day and its night: ↑ ↓ one by one, ← → by pages, L
and R by letters.

<img src="capturas/en/lugares.png" width="400" alt="The list of places, with its map"> <img src="capturas/en/en_hora.png" width="400" alt="Setting the time">

## Sleep

<img src="capturas/en/dormir.png" width="480" alt="The sleep card: in the dark or asleep">

START and then SELECT, or **Night → Sleep now**. Asleep, the console uses next to nothing,
and any button wakes it.

For an alarm to wake it too, the cartridge has to know how to call it, and hardly any does.
The program finds out by itself and says so. If it cannot, you choose:

- **In the dark:** the screen goes off but the console stays awake. It uses more, and the
  alarm rings.
- **Asleep:** it uses as little as it can, and the alarm does not ring.

## New Year's Eve

<img src="capturas/en/campanadas.png" width="400" alt="The twelve strokes: eleven grapes left"> <img src="capturas/en/feliz.png" width="400" alt="Happy 2027, with confetti">

In Spain the new year comes in with twelve grapes, one with each stroke of the clock at
Madrid's Puerta del Sol. On 31 December it snows on the dial all day. In the last twelve
minutes the hours turn into grapes, and at midnight there come the ball, the quarters and
the twelve strokes.

You can see it any day: **START → Sound → New Year's Eve → A**. B ends it.

## The time

- **Who keeps it:** the cartridge's clock, with the console off too. If the cartridge does
  not let its time be written, the program keeps the difference.
- **Setting it:** START → Clock → Time. L and R choose the field, ↑ ↓ move the minute hand
  and A + ↑ ↓ the hour hand. When you save, the seconds start from zero.
- **Summer time** changes by itself, by your city's rules.
- **If you move to a place** with another time, it asks whether the clock changes with it or
  already had the time there.

## Status

Everything in this manual is done.

- **On a GBA SP** (AGS-101) with an EZ-Flash IV, the cards, the faces except the Moon, the
  alarms, the calendar and the first settings have been tried, as they were before the
  present look.
- **Only in the emulator,** the present look, the sounds, sleeping and waking, the other
  cities, the Sound and Night settings, the dawn, the mission, New Year's Eve, the Moon,
  English and the first start.

## Credits

- **Maps of the Earth:** NASA, Blue Marble and night lights. Public domain.
- **The Moon:** NASA's Scientific Visualization Studio,
  [CGI Moon Kit](https://svs.gsfc.nasa.gov/4720). Public domain.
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

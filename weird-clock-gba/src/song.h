/* song.h — what the planets sing while the sky is turned: Android's
 * KeplerVoices and SkySong.
 *
 * It is Kepler's, of 1619: the note of a planet is how fast it goes round
 * as seen from the Sun, high where it is near and hurries and low where it
 * is far (Harmonices Mundi, book five, chapter four). Six of them, which is
 * what there was. Their orbits here are not the picture's (orrery.h): those
 * are good for where a planet is and not for its note, and a chord is six
 * notes within eight hundredths of a semitone; these are within a tenth of
 * one of those of JPL's. From Kepler's day of Creation to the year 3000
 * there are twenty times when the six are in one chord as well in tune as a
 * piano's, for half a day, and CHORDS is when.
 *
 * The sky goes faster than anybody could sing. So as a planet comes to go
 * round too fast to be followed it sings less and less of its song and
 * nearer and nearer the middle of it, until it hums; and as the sky slows
 * they come to life one after another, the slow ones first.
 *
 * A note is in octaves, Q20, from that of a radian a day; a day is of the
 * time the orbits keep, Q16, from noon of the 1st of January, 2000. */
#ifndef SONG_H
#define SONG_H

#include "types.h"
#include "turns.h"
#include "songtab.h"

/* The voices, lowest first; those of the picture are the other way about. */
enum { SING_SATURN, SING_JUPITER, SING_MARS, SING_EARTH, SING_VENUS, SING_MERCURY };
#define SING_ALL ((1u << PIPES) - 1)
#define CENTS(c) ((int)((c) * 1048576.0 / 1200.0))

/* What is to be sung until something else is. */
typedef struct {
    int note[PIPES];
    short open[PIPES];               /* how far open each pipe is, Q14 */
    short bright;                    /* of all of them, from -1 to 1, Q14 */
    short loud;                      /* Q14 */
} Part;

typedef struct {
    int off;                         /* how far the worst of the six is from the chord they are nearest; a great deal, if not all sing */
    int chord;                       /* which of the twenty it is, while they are in one, or -1 */
    u8 share[PIPES];                 /* how well each is in tune with two others or more, of 255 */
} Song;

int song_note(int voice, s64 day);
/* The one it comes to when it is no longer followed: the mean of all its
 * notes, once round. */
int song_middle(int voice, s64 day);
/* With the sky on that day, going so many days a second and drawn every so
 * many milliseconds, and only those that are there, a bit each: */
void song_at(Song *s, s64 day, float pace, int ms, unsigned there, Part *p);

#define CHORDS 20
#define CHORD_LASTS (39322)          /* some six tenths of a day, Q16 */
s64 song_chord(int which);           /* the day of it */
int song_chord_after(s64 day);       /* the next, or the first of them past the last */
int song_chord_on(s64 day);          /* the one of that moment, or -1 */
/* What it is called: which of the twelve notes it stands on, from do, and
 * whether it is a minor one. */
int song_chord_name(int which, int *minor);

#endif

/* latin.h — the calendar as Rome wrote it (the app's Latin and Roman): what
 * the sundial's is in. The months as a mason cuts them, with a V where we
 * would write a U; the days by the planets that gave them their names; and
 * each day by how long it was to the next of the three that every month was
 * counted from, the Kalends, the Nones and the Ides. */
#ifndef LATIN_H
#define LATIN_H

extern const char *const LATIN_MONTHS[12];
extern const char *const LATIN_DAYS[7];          /* Sunday first */

char *w_roman(char *p, int v);                   /* 1 to 3999 */
/* What the day is, if it is one of the three: "KAL", "NON", "ID"; or 0. */
const char *latin_mark(int month, int day);
/* A day as it was said, that one and the other both counted: "XVIII KAL
 * IAN", "PRID ID MAR"; and the day more of a leap year, "BIS VI KAL MAR". */
char *w_latin(char *p, int year, int month, int day);

#endif

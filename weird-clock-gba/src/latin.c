/* latin.c — see latin.h. */
#include "latin.h"
#include "civil.h"
#include "words.h"

const char *const LATIN_MONTHS[12] = {
    "IANVARIVS", "FEBRVARIVS", "MARTIVS", "APRILIS", "MAIVS", "IVNIVS",
    "IVLIVS", "AVGVSTVS", "SEPTEMBER", "OCTOBER", "NOVEMBER", "DECEMBER"};
const char *const LATIN_DAYS[7] = {"SOL", "LVN", "MAR", "MER", "IOV", "VEN", "SAT"};
static const char SHORT[12][4] = {"IAN", "FEB", "MAR", "APR", "MAI", "IVN", "IVL", "AVG", "SEP", "OCT", "NOV", "DEC"};

char *w_roman(char *p, int v)
{
    static const struct { short v; char s[3]; } NUMERAL[] = {
        {1000, "M"}, {900, "CM"}, {500, "D"}, {400, "CD"}, {100, "C"}, {90, "XC"}, {50, "L"}, {40, "XL"},
        {10, "X"}, {9, "IX"}, {5, "V"}, {4, "IV"}, {1, "I"}};
    for (int i = 0; v > 0; i++)
        for (; v >= NUMERAL[i].v; v -= NUMERAL[i].v) p = w_str(p, NUMERAL[i].s);
    *p = 0;
    return p;
}

/* The seventh in March, May, July and October; the fifth in the others. And
 * the Ides, eight days after. */
static int nones(int month) { return month == 3 || month == 5 || month == 7 || month == 10 ? 7 : 5; }

const char *latin_mark(int month, int day)
{
    return day == 1 ? "KAL" : day == nones(month) ? "NON" : day == nones(month) + 8 ? "ID" : 0;
}

char *w_latin(char *p, int year, int month, int day)
{
    int non = nones(month), ides = non + 8, days = civil_days_in_month(year, month);
    /* What is left of a month after its Ides is before the next one's Kalends:
     * and in February of a leap year the sixth of those is said twice. */
    int after = day > ides, leap = month == 2 && days == 29;
    int left = day == 1 ? 1 : after ? days - day + 2 - (leap && day <= 24) : (day <= non ? non : ides) - day + 1;
    if (left == 2) p = w_str(p, "PRID ");
    else if (left > 2) {
        if (leap && day == 24) p = w_str(p, "BIS ");
        p = w_str(w_roman(p, left), " ");
    }
    p = w_str(p, day == 1 || after ? "KAL " : day <= non ? "NON " : "ID ");
    p = w_str(p, SHORT[after ? month % 12 : month - 1]);
    *p = 0;
    return p;
}

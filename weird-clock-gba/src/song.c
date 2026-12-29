/* song.c — see song.h. */
#define SONG_DATA
#include "song.h"
#include <math.h>

extern const u8 SONG_BYTES[];        /* fonts.S: the waves, and then the pulls */

/* An orbit (KeplerVoices.ORBITS): where its planet was in it, how fast that
 * goes, and what bends it; how lopsided it is; and the note of its mean
 * speed. What moves is by the thousand years, but for the first, in 2^-40 of
 * a turn a day. */
typedef struct { u32 at; s64 rate; float bend[4], lopsided[5]; int note; float drift[2]; } Orbit;

#define RAD_TURN(r) ((u32)(s64)((r) / 6.283185307179586 * 4294967296.0))
#define RAD_RATE(r) ((s64)((r) / 6.283185307179586 / 365250.0 * 1099511627776.0))
#define TO_OCTAVES 873.81333f        /* of a cent */

static const Orbit ORBIT[PIPES] = {
    {RAD_TURN(5.535163718695), RAD_RATE(213.1939718819),
     {-0.01033086838127f, -0.003629454161808f, -0.0003716514286053f, 0},
     {0.0555688178f, -0.00379837167f, -0.000454414284f, -0.000121356641f, -1.20405881e-05f},
     CENTS(-12890.1287), {0.0519595876f, 0.00991679363f}},
    {RAD_TURN(0.3494004848408), RAD_RATE(529.6530253765),
     {-0.001241269579698f, 0.000238803357865f, 1.872618547556e-05f, 0},
     {0.0484830985f, 0.00169091349f, 4.25519243e-05f, 3.11560691e-05f, 3.62531429e-06f},
     CENTS(-11315.4272), {-0.0102147466f, -0.00209929948f}},
    {RAD_TURN(0.3381730722043), RAD_RATE(3340.53494187),
     {0.0001399762602459f, -0.0001204319930643f, -2.542257078257e-05f, -1.96312862162e-06f},
     {0.0934019044f, 0.000905687144f, -8.09088667e-06f, -4.73516713e-07f, -1.23646211e-08f},
     CENTS(-8127.15529), {-0.000171400646f, -6.4235004e-06f}},
    {RAD_TURN(6.240047819684), RAD_RATE(6283.019681326),
     {-0.0002942623024093f, -0.0001125417704444f, -3.794141776663e-05f, -3.377623900625e-06f},
     {0.0167073086f, -0.000415701173f, -9.58298894e-06f, 8.60706291e-07f, 5.36401062e-08f},
     CENTS(-7033.524), {-0.00468843885f, -0.000946717622f}},
    {RAD_TURN(0.880003782071), RAD_RATE(10213.28463395),
     {0.002334557972323f, 7.211253594279e-05f, 3.221394971301e-07f, -3.77662843019e-08f},
     {0.00677189178f, -0.000477828123f, 9.76716712e-06f, 4.97752129e-07f, 1.95469347e-08f},
     CENTS(-6192.43816), {0.000410084494f, 0.00010507282f}},
    {RAD_TURN(3.050747209225), RAD_RATE(26087.87541658),
     {9.969973752327e-06f, -4.68447206726e-06f, -1.146874493716e-06f, -6.702166331218e-08f},
     {0.205632042f, 0.000204130328f, -2.84848803e-06f, -1.76194393e-07f, 4.55657666e-09f},
     CENTS(-4568.9174), {-7.14958812e-05f, -1.99125881e-05f}},
};

/* What pulls at Mars and at the Earth: how much, from where, how fast. */
static const struct { u8 voice; int much; u32 at; s64 rate; } PULL[] = {
#define P_(v, c, from, rate) {v, CENTS(c), RAD_TURN(from), RAD_RATE(rate)}
    P_(SING_MARS, 0.215, 0.205, 5621.843), P_(SING_MARS, 0.179, -2.291, 2810.921),
    P_(SING_MARS, 0.104, -0.424, 2281.23), P_(SING_MARS, 0.065, -2.918, 2942.463),
    P_(SING_EARTH, 0.672, 0.433, 77713.765), P_(SING_EARTH, 0.058, 1.271, 7860.419),
};

/* As far as they go: from Kepler's Creation to the end of the year 3000. */
#define FIRST_DAY ((s64)PULLS_FROM * 65536)
#define LAST_DAY (365355LL * 65536)

static s64 within(s64 day) { return day < FIRST_DAY ? FIRST_DAY : day > LAST_DAY ? LAST_DAY : day; }
static float thousands(s64 day) { return (float)within(day) * (1.0f / (65536.0f * 365250.0f)); }

static int lopsided(const Orbit *o, float x)        /* Q30 */
{
    const float *l = o->lopsided;
    return (int)((l[0] + x * (l[1] + x * (l[2] + x * (l[3] + x * l[4])))) * Q30);
}

/* log2(v / 2^30), Q20. */
static int log2q(u32 v)
{
    int octave = 1;
    while (!(v >> 31)) { v <<= 1; octave--; }
    const int *t = LOG2 + (v >> 23 & 255);
    u32 up = (u32)(t[1] - t[0]) * (v >> 8 & 0x7FFF) >> 15;
    return octave * (1 << 20) + ((t[0] + (int)up + 8) >> 4);
}

/* What the two giants do to each other's: a cubic through the four nearest. */
static int pulled(int voice, s64 day)
{
    const short *t = (const short *)(const void *)(SONG_BYTES + ((PIPES << WAVE_BITS) + voice * 2 * PULLS));
    s64 from = within(day) - FIRST_DAY;
    int days = (int)(from >> 16), j = days / PULLS_STEP;
    j = j < 1 ? 1 : j > PULLS - 3 ? PULLS - 3 : j;
    int f = ((days - j * PULLS_STEP) * 1024 + (int)((from & 0xFFFF) >> 6)) / PULLS_STEP;      /* Q10 */
    t += j - 1;
    int d1 = t[1] - t[0], d2 = t[2] - 2 * t[1] + t[0], d3 = t[3] - 3 * t[2] + 3 * t[1] - t[0];
    int c = d2 * 1024 + d3 * (f - 1024) / 3;
    c = d1 * 1024 + (c * f >> 11);
    c = t[0] * 1024 + (c * (f + 1024) >> 10);
    return (int)((s64)c * 1118 >> 16);               /* fiftieths of a cent */
}

int song_note(int voice, s64 day)
{
    const Orbit *o = &ORBIT[voice];
    float x = thousands(day);
    const float *b = o->bend;
    float bent = x * x * (b[0] + x * (b[1] + x * (b[2] + x * b[3])));
    u32 m = mean_at(o->at, o->rate, day) + (u32)(int)(bent * (4294967296.0f / 6.2831853f));
    int e = lopsided(o, x);
    /* Kepler's equation, as in orrery.c. */
    int ek = (int)((float)e * (4.0f / 6.2831853f));
    u32 ecc = m;
    for (int i = voice == SING_MERCURY ? 13 : 8; i > 0; i--) ecc = m + (u32)mulq30(ek, sinq(ecc));
    const int one = 1 << 30;
    int n = (log2q((u32)(one - mulq30(e, e))) >> 1) - 2 * log2q((u32)(one - mulq30(e, cosq(ecc))));
    n += o->note + (int)(x * (o->drift[0] + x * o->drift[1]) * TO_OCTAVES);
    if (voice <= SING_JUPITER) n += pulled(voice, day);
    for (unsigned i = 0; i < sizeof PULL / sizeof PULL[0]; i++)
        if (PULL[i].voice == voice) n += mulq30(PULL[i].much, sinq(mean_at(PULL[i].at, PULL[i].rate, day)));
    return n;
}

int song_middle(int voice, s64 day)
{
    const Orbit *o = &ORBIT[voice];
    float x = thousands(day), e = lopsided(o, x) / Q30, ee = e * e;
    return o->note + (int)(x * (o->drift[0] + x * o->drift[1]) * TO_OCTAVES) -
           (int)(ee * (1 + 0.3125f * ee) * (1048576.0f / 0.69314718f));
}

/* ---- who is in tune with whom ------------------------------------------------------ */

/* Where in its octave a note is, as a turn: they wrap by themselves. */
#define PITCH(c) ((u32)(s64)((c) / 1200.0 * 4294967296.0))
static const u32 TONES[2][3] = {{0, PITCH(386.3137139), PITCH(701.9550009)}, {0, PITCH(315.641287), PITCH(701.9550009)}};
#define PIANO PITCH(7.8205)          /* how far a piano's worst voice is from a true chord */
#define LOOSE PITCH(12.0)            /* and how far one may be here to have to do with it */
#define NEAR 25.0f                   /* from how far off the lamp begins to come up */
#define DO_AT PITCH(628.0)           /* Venus, which hardly moves from her note, is a mi */
#define FAR CENTS(1200.0)

/* Of those with a tone each from `from` on, the furthest: or all there is. */
static u32 nearest(const u32 *root, u32 from)
{
    u32 a = root[0] - from, b = root[1] - from, c = root[2] - from;
    if (b < a) a = b;
    return c < a ? c : a;
}

static void roots_of(const int *note, int minor, u32 *root)
{
    for (int i = 0; i < PIPES; i++)
        for (int t = 0; t < 3; t++) *root++ = ((u32)note[i] << 12) - TONES[minor][t];
}

/* The true chord nearest to all six: how far the worst of them is from it. */
static u32 tuning(const int *note, u32 *stands, int *is_minor)
{
    u32 best = 0xFFFFFFFFu, root[3 * PIPES];
    for (int minor = 0; minor < 2; minor++) {
        roots_of(note, minor, root);
        for (int k = 0; k < 3 * PIPES; k++) {
            u32 far = 0;
            for (int i = 0; i < PIPES && far < best; i++) {
                u32 n = nearest(root + 3 * i, root[k]);
                if (n > far) far = n;
            }
            if (far < best) { best = far; *stands = root[k] + far / 2; *is_minor = minor; }
        }
    }
    return best / 2;
}

/* As many as are together, whichever they are, of those heard; and how well
 * each is: none, unless they are three. */
static void company(const int *note, unsigned heard, u8 *share)
{
    int many = 0, minor_one = 0;
    u32 narrow = 0, stands = 0, root[3 * PIPES];
    for (int i = 0; i < PIPES; i++) share[i] = 0;
    for (int minor = 0; minor < 2; minor++) {
        roots_of(note, minor, root);
        for (int k = 0; k < 3 * PIPES; k++) {
            if (!(heard >> k / 3 & 1)) continue;
            int with = 0;
            u32 far = 0;
            for (int i = 0; i < PIPES; i++) {
                if (!(heard >> i & 1)) continue;
                u32 n = nearest(root + 3 * i, root[k]);
                if (n > 2 * LOOSE) continue;
                with++;
                if (n > far) far = n;
            }
            if (with > many || (with == many && far < narrow)) {
                many = with;
                narrow = far;
                stands = root[k] + far / 2;
                minor_one = minor;
            }
        }
    }
    if (many < 3) return;
    for (int i = 0; i < PIPES; i++) {
        if (!(heard >> i & 1)) continue;
        u32 off = 0xFFFFFFFFu;
        for (int t = 0; t < 3; t++) {
            int d = (int)(((u32)note[i] << 12) - stands - TONES[minor_one][t]);
            u32 a = (u32)(d < 0 ? -d : d);
            if (a < off) off = a;
        }
        if (off >= LOOSE) continue;
        int x = off <= PIANO ? 256 : (int)((LOOSE - off) / ((LOOSE - PIANO) >> 8));
        x = x > 256 ? 256 : x;
        x = x * x * (768 - 2 * x) >> 16;             /* gently */
        share[i] = (u8)(x > 255 ? 255 : x);
    }
}

/* ---- the twenty ---------------------------------------------------------------------- */

#define C_(jd) ((s64)(((jd) - 2451545.0) * 65536.0))
static const s64 CHORD[CHORDS] = {
    C_(543259.604), C_(820793.9967), C_(898678.8152), C_(988943.8727), C_(988950.9834), C_(1054096.2323),
    C_(1283553.1853), C_(1361725.233), C_(1387531.4788), C_(1444192.8258), C_(1465730.4288), C_(1591325.1791),
    C_(1613167.22), C_(1634726.9483), C_(1677887.001), C_(1929328.823), C_(1946633.3096), C_(2479192.5428),
    C_(2631020.055), C_(2811990.7882),
};

s64 song_chord(int which) { return CHORD[which]; }

int song_chord_after(s64 day)
{
    /* The one the sky stands in is not the next. */
    for (int i = 0; i < CHORDS; i++) if (CHORD[i] > day + 65536) return i;
    return 0;
}

int song_chord_on(s64 day)
{
    for (int i = 0; i < CHORDS; i++) {
        s64 d = CHORD[i] - day;
        if (d < CHORD_LASTS / 2 && d > -CHORD_LASTS / 2) return i;
    }
    return -1;
}

int song_chord_name(int which, int *minor)
{
    int note[PIPES];
    u32 stands = 0;
    for (int i = 0; i < PIPES; i++) note[i] = song_note(i, CHORD[which]);
    tuning(note, &stands, minor);
    return (int)((u32)((stands - DO_AT + PITCH(50.0)) >> 16) * 12 >> 16);
}

/* ---- who sings what -------------------------------------------------------------------- */

static float eased(float x)
{
    if (x <= 0) return 0;
    return x >= 1 ? 1 : x * x * (3 - 2 * x);
}

/* How much of its song a planet sings at that pace: all of it, while the
 * most it slides is no more than a singer's vibrato does, and then as much
 * as keeps it to that; and none by the time it goes round once in six
 * pictures, when what is seen of it is no longer where it goes. */
static float followed(int voice, s64 day, float pace, int ms)
{
    float turns = pace * (float)ORBIT[voice].rate * (1 / 1099511627776.0f);
    if (turns < 0.001f) return 1;
    int e = lopsided(&ORBIT[voice], thousands(day));
    float swing = (float)(log2q((1u << 30) + (u32)e) - log2q((1u << 30) - (u32)e));
    float slides = turns * swing * (6.2831853f / (2600.0f * TO_OCTAVES));
    slides *= slides;
    return (1 - eased((turns * (float)ms * 0.001f - 0.08f) * (1 / 0.0866667f))) / sqrtf(sqrtf(1 + slides * slides));
}

void song_at(Song *s, s64 day, float pace, int ms, unsigned there, Part *p)
{
    float sung = 0;
    int own[PIPES];
    unsigned themselves = 0;
    if (pace < 0) pace = -pace;
    for (int i = 0; i < PIPES; i++) {
        float much = pace > 0 ? followed(i, day, pace, ms) : 1;
        own[i] = song_note(i, day);
        p->note[i] = own[i];
        if (much < 1) {
            int middle = song_middle(i, day);
            p->note[i] = middle + (int)((float)(own[i] - middle) * much);
        }
        sung += much;
        if (much > 0.99f) themselves |= 1u << i;
        /* One that hums stands a little back from those that sing. */
        p->open[i] = there >> i & 1 ? (short)((0.55f + 0.45f * much) * 16384) : 0;
    }
    themselves &= there;
    u32 stands;
    int minor;
    s->off = themselves == SING_ALL ? (int)(tuning(own, &stands, &minor) >> 12) : FAR;
    s->chord = s->off < CENTS(8.02) ? song_chord_on(day) : -1;
    company(own, themselves, s->share);
    /* The lamp comes up as they come into tune, and goes down as they go too
     * far off to be told apart. */
    float lit = eased((NEAR - (float)s->off / TO_OCTAVES) * (1 / (NEAR - 7.82f)));
    p->bright = (short)((lit - (1 - sung / PIPES) * 0.8f) * 16384);
    p->loud = 16384;
}

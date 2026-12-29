/* dawn.c — see dawn.h. */
#include "dawn.h"
#include "shape.h"

int dawn_minutes(int choice)
{
    static const u8 MINUTES[DAWNS] = {0, 1, 3, 5, 10};
    return MINUTES[choice >= 0 && choice < DAWNS ? choice : 0];
}

int dawn_light(ms_t gone, ms_t of)
{
    if (gone <= 0) return 0;
    if (gone >= of) return DAYLIGHT;
    int x = (int)(gone * DAYLIGHT / of);
    return (x * x * 5 / DAYLIGHT + x * 3) / 8;
}

/* The sky at its top, half way down and at the foot, as the light comes. No
 * channel past 248, which is all of it once it is one of 32. */
#define SKIES 7
static const struct { short light; u8 at[3][3]; } SKY[SKIES] = {
    {0, {{0, 0, 4}, {1, 2, 8}, {4, 4, 14}}},
    {150, {{3, 6, 26}, {11, 13, 48}, {42, 23, 64}}},
    {340, {{12, 22, 68}, {51, 38, 95}, {147, 57, 79}}},
    {520, {{30, 60, 124}, {123, 78, 130}, {240, 116, 62}}},
    {700, {{74, 127, 192}, {197, 143, 150}, {248, 174, 82}}},
    {860, {{125, 180, 230}, {232, 205, 184}, {248, 216, 144}}},
    {DAYLIGHT, {{169, 211, 245}, {246, 235, 214}, {248, 240, 196}}}};

static int between(int a, int b, int at, int of) { return a + (b - a) * at / of; }

/* The sun: it comes up from under the screen and goes up the middle. */
#define SUN_X 120
#define DISC 27
#define RISES 260                    /* it is under the screen until then */
static int sun_y(int light)
{
    return 196 - (light < RISES ? 0 : (light - RISES) * (196 - DAWN_SUN_Y) / (DAYLIGHT - RISES));
}

/* It lights the sky round it as far as this; how much, of 256, by the square
 * of the distance. */
#define REACH 150
#define FAR_SHIFT 6
#define FARS ((REACH * REACH >> FAR_SHIFT) + 2)

/* A colour in two words with room to be multiplied: red and blue in one, a
 * half each, and green in the other. */
typedef struct { u32 rb, g; } Wide;

typedef struct {
    const u8 *near;
    Wide sky, sun;
    int far;                         /* of the pixel by the middle, squared */
    u8 less[2];                      /* what of an eighth is added to every other pixel: a chequer of what 32 cannot tell */
} Row;

/* A row from the middle to both sides at the same time, for they are alike. */
HOT_IN(PART_DAWN) static void sky_row(u16 *right, const Row *w)
{
    const u8 *near = w->near;
    u32 srb = w->sky.rb, sg = w->sky.g, nrb = w->sun.rb, ng = w->sun.g;
    u32 one = w->less[0] * 0x10001u, other = w->less[1] * 0x10001u;
    u16 *left = right - 1;
    int far = w->far;
    for (int x = 0; x < SCR_W - SUN_X; x++) {
        int k = far >> FAR_SHIFT;
        u32 rb = srb, g = sg;
        far += 2 * x + 2;
        if (k < FARS) {
            u32 share = near[k];
            rb = (srb * (256 - share) + nrb * share) >> 8 & 0xFF00FF;
            g = (sg * (256 - share) + ng * share) >> 8;
        }
        u32 a = rb + one, ag = g + (one & 7), b = rb + other, bg = g + (other & 7);
        *right++ = (u16)((a >> 3 & 31) | (ag << 2 & 0x3E0) | (a >> 9 & 0x7C00));
        *left-- = (u16)((b >> 3 & 31) | (bg << 2 & 0x3E0) | (b >> 9 & 0x7C00));
        u32 t = one; one = other; other = t;
    }
}

void dawn_sky(u16 *fb, int light)
{
    static const u8 LOW[3] = {248, 122, 46}, HIGH[3] = {248, 246, 220};        /* the light of it */
    static const u8 FACE[3] = {248, 196, 90}, NOON[3] = {248, 248, 242};       /* and itself */
    int k = 0;
    if (light > DAYLIGHT) light = DAYLIGHT;
    while (k < SKIES - 2 && light >= SKY[k + 1].light) k++;
    int at = light - SKY[k].light, of = SKY[k + 1].light - SKY[k].light, sky[3][3], sun[3], disc[3];
    int up = light < 400 ? 0 : (light - 400) * 256 / (DAYLIGHT - 400), cy = sun_y(light);
    for (int c = 0; c < 3; c++) {
        for (int i = 0; i < 3; i++) sky[i][c] = between(SKY[k].at[i][c], SKY[k + 1].at[i][c], at, of);
        sun[c] = between(LOW[c], HIGH[c], up, 256);
        disc[c] = between(FACE[c], NOON[c], up, 256);
    }
    u8 near[FARS];
    int most = light < 200 ? 0 : light > 760 ? 235 : (light - 200) * 235 / 560;
    for (int i = 0; i < FARS; i++) {
        int left = REACH - (int)isqrt((u32)i << FAR_SHIFT);
        near[i] = (u8)(left <= 0 ? 0 : most * (left * left / REACH) / REACH);
    }
    Row w = {near, {0, 0}, {(u32)(sun[0] | sun[2] << 16), (u32)sun[1]}, 0, {0, 0}};
    NEEDS(PART_DAWN);
    for (int y = 0; y < SCR_H; y++) {
        int half = y >= SCR_H / 2, c[3];
        for (int i = 0; i < 3; i++) c[i] = between(sky[half][i], sky[half + 1][i], y - half * SCR_H / 2, SCR_H / 2);
        w.sky.rb = (u32)(c[0] | c[2] << 16);
        w.sky.g = (u32)c[1];
        w.far = (y - cy) * (y - cy);
        w.less[0] = y & 1 ? 6 : 0;
        w.less[1] = y & 1 ? 2 : 4;
        sky_row(fb + y * SCR_W + SUN_X, &w);
    }
    if (cy - DISC < SCR_H)
        disc_put(fb, (Rect){0, 0, SCR_W, SCR_H}, SUN_X * 256, cy * 256, DISC * 256,
                 (u16)(disc[0] >> 3 | disc[1] >> 3 << 5 | disc[2] >> 3 << 10), 256);
}

/* From here on it is dark on light: the sun is about to come up behind it. */
#define DAY_INK 540
#define NIGHT HEX(0x0C2238)
#define PALE HEX(0xE8E8E8)

u16 dawn_ink(int light)
{
    if (light >= DAY_INK) return NIGHT;
    return mix(HEX(0x34343E), PALE, light >= 220 ? 256 : light * 256 / 220);
}

/* Fainter, but not half way, where neither would be read as it is: small as
 * it is, there it is as strong as the other. */
u16 dawn_less(int light)
{
    if (light >= DAY_INK) return mix(NIGHT, HEX(0x43536F), (light - DAY_INK) * 256 / (DAYLIGHT - DAY_INK));
    if (light >= 340) return mix(HEX(0xC4C8D6), PALE, (light - 340) * 256 / (DAY_INK - 340));
    return mix(HEX(0x202028), HEX(0xC4C8D6), light * 256 / 340);
}

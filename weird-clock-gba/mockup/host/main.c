/* host/main.c — renders every scene of the mockup to a PPM, through the
 * same code the ROM runs, so the pictures are what the GBA would draw,
 * pixel for pixel (before the GBA's own screen gets its say).
 *
 *   ./mockup_host OUTDIR
 */
#include <stdio.h>
#include <stdlib.h>
#include "../src/scenes.h"

static u16 fb[SCR_W * SCR_H];

static int write_ppm(const char *path)
{
    FILE *f = fopen(path, "wb");
    if (!f) { perror(path); return 1; }
    fprintf(f, "P6\n%d %d\n255\n", SCR_W, SCR_H);
    for (int i = 0; i < SCR_W * SCR_H; i++) {
        u16 c = fb[i];
        /* 5 bits to 8 the way the GBA's DAC spreads them. */
        unsigned char rgb[3] = {
            (unsigned char)((c & 31) << 3 | (c & 31) >> 2),
            (unsigned char)(((c >> 5) & 31) << 3 | ((c >> 5) & 31) >> 2),
            (unsigned char)(((c >> 10) & 31) << 3 | ((c >> 10) & 31) >> 2) };
        fwrite(rgb, 1, 3, f);
    }
    return fclose(f);
}

int main(int argc, char **argv)
{
    const char *out = argc > 1 ? argv[1] : ".";
    Clock c;
    clock_init(&c);
    for (int i = 0; i < SCENE_COUNT; i++) {
        Scene *s = &SCENES[i];
        scene_prerender(fb, s, &c);
        for (int k = 0; k < s->ndials; k++) {
            Dial *d = &s->dials[k];
            dial_angles(d, c.sec, 0, 0, d->ang);
            Rect all = {0, 0, SCR_W, SCR_H};
            dial_draw_hands(fb, all, d, d->ang);
        }
        scene_draw_panel(fb, s, &c, 0);
        char path[512];
        snprintf(path, sizeof path, "%s/escena_%d.ppm", out, i + 1);
        if (write_ppm(path)) return 1;
        printf("%s  %s\n", path, s->name);
    }
    return 0;
}

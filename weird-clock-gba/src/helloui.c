/* helloui.c — see helloui.h. */
#include "helloui.h"
#include "form.h"
#include "keys.h"
#include "place.h"
#include "shape.h"
#include "words.h"

static const Rect SCREEN = {0, 0, SCR_W, SCR_H};

int hello_step(unsigned hit)
{
    if (hit & (K_A | K_START)) return HE_CHOSEN;
    int to = hit & (K_LEFT | K_L) ? SPANISH : hit & (K_RIGHT | K_R) ? ENGLISH : hit & (K_UP | K_DOWN) ? !lang : lang;
    return to == lang ? HE_NONE : HE_OTHER;
}

int hello_place(void) { return lang == ENGLISH ? place_named("Londres") : PLACE_HOME; }

static void language(u16 *fb, Rect r, const char *name, int on)
{
    if (!form_part(fb, r, (u32)on + 1)) return;
    if (on) box_lit(fb, SCREEN, r, 8, 320, PRIMARY, CARD_UP);
    else box_lined(fb, SCREEN, r, 8, 256, CARD_LINE, CARD);
    text_mid(fb, SCREEN, (r.x0 + r.x1) / 2, (r.y0 + r.y1) / 2 + 5, name, &F_BOLD, on ? INK : INK_2);
}

void hello_draw(u16 *fb)
{
    /* All round the dial. */
    static const Rect MINE[] = {{0, 0, SCR_W, 34}, {0, 34, 68, 138}, {172, 34, SCR_W, 138}, {0, 138, SCR_W, SCR_H}};
    if (form_page(fb, MINE, sizeof MINE / sizeof *MINE, 1))
        icon_put(fb, SCREEN, 120, 18, ENGRAVED_NAME, &F_ENGRAVED, INK, 256);
    language(fb, (Rect){4, 71, 64, 103}, "Español", lang == SPANISH);
    language(fb, (Rect){176, 71, 236, 103}, "English", lang == ENGLISH);
    form_legend(fb, T(GLR " elegir   " GA " aceptar", GLR " choose   " GA " accept"), 0);
}

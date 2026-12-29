/* mix.c — see mix.h. */
#define SOUND_DATA
#include "mix.h"
#include "organ.h"
#include "render.h"

extern const s8 SOUND_BYTES[];       /* fonts.S */

int mix_ms(int what)
{
    if (what >= SOUNDS) return what == SND_PIP ? 55 : 90;
    return SOUND[what].blocks * SOUND_BLOCK * (SOUND[what].half ? 2 : 1) * 1000 / MIX_RATE;
}

void mix_cue(Mixer *m, int what, int vol, u32 at, int times, int every)
{
    if (what >= SOUNDS) every = (every + MIX_N / 2) / MIX_N * MIX_N;
    for (int i = 0; i < CUES; i++) {
        Cue *c = &m->cue[i];
        if (c->times) continue;
        c->at = (int)(at - m->now) < 0 ? m->now : at;
        c->every = (u16)(every & ~1);                /* as a voice begins */
        c->vol = (short)vol;
        c->what = (u8)what;
        c->times = (u8)times;
        return;
    }
}

void mix_hush(Mixer *m)
{
    for (int i = 0; i < CUES; i++) m->cue[i].times = 0;
    for (int i = 0; i < VOICES; i++) {
        /* One that has not begun does not. */
        if (m->voice[i].wait) m->voice[i].at = 0;
        m->voice[i].going = 1;
    }
}

static void begin(Mixer *m, const Cue *c, int in)
{
    if (c->what >= SOUNDS) {
        m->pip = (u8)(c->what - SOUNDS + 1);
        m->pip_vol = c->vol;
        return;
    }
    /* A free one, or the one with the least left. */
    Voice *v = m->voice;
    for (int i = 0; i < VOICES; i++) {
        if (!m->voice[i].at) { v = &m->voice[i]; break; }
        if (m->voice[i].blocks < v->blocks) v = &m->voice[i];
    }
    const Sound *s = &SOUND[c->what];
    v->at = SOUND_BYTES + s->at;
    v->blocks = s->blocks;
    v->half = (u8)s->half;
    v->vol = (short)(s->loud * c->vol >> 8);
    v->wait = in & ~1;
    v->left = 0;
    v->last = 0;
    v->going = 0;
}

/* A voice's next n samples, or what is left of it. */
HOT_NEAR static void add(Voice *v, int *acc, int n)
{
    if (v->wait) {
        int w = v->wait < n ? v->wait : n;
        v->wait -= w;
        acc += w;
        n -= w;
    }
    while (n) {
        if (!v->left) {
            if (v->going) v->vol = (short)(v->vol * (v->half ? 3 : 5) >> 3);
            if (!v->blocks || v->vol < 1) { v->at = 0; return; }
            v->blocks--;
            v->gain = *(const u8 *)v->at++ * v->vol >> 8;
            v->left = SOUND_BLOCK;
        }
        const s8 *p = v->at;
        int g = v->gain, k = v->half ? n >> 1 : n;
        if (k > v->left) k = v->left;
        v->left = (u8)(v->left - k);
        v->at += k;
        if (v->half) {
            int was = v->last;
            n -= 2 * k;
            do {
                int is = *p++ * g;
                *acc++ += (was + is) >> 1;
                *acc++ += is;
                was = is;
            } while (--k);
            v->last = was;
        } else {
            n -= k;
#pragma GCC unroll 4
            do *acc++ += *p++ * g; while (--k);
        }
    }
}

/* Twice as many, in eight bits: 256 of what is added is one of these. */
HOT_NEAR static void give(Mixer *m, s8 *out)
{
    int *a = m->acc, carry = m->carry, p0 = a[0], p1 = a[1], p2 = a[2];
    const int *end = a + MIX_N;
#define PUT(x) do { \
        int v = (x) + carry, o = v >> 8; \
        carry = v & 255; \
        if ((u32)(o + 128) > 255) { o = o < 0 ? -128 : 127; carry = 0; } \
        *out++ = (s8)o; \
    } while (0)
    for (; a < end; a++) {
        int p3 = a[3];
        a[3] = 0;
        PUT(p1);
        PUT((9 * (p1 + p2) - p0 - p3) >> 4);
        p0 = p1;
        p1 = p2;
        p2 = p3;
    }
    m->acc[0] = p0;
    m->acc[1] = p1;
    m->acc[2] = p2;
    m->carry = carry;
}

HOT int mix_run(Mixer *m, s8 *out)
{
    int busy = 0;
    /* The organ first, while there is nothing there: what it does to all of
     * itself it does in place. */
    if (m->organ && !(busy = organ_run(m->organ, m->acc + 3))) m->organ = 0;
    m->pip = 0;
    for (int i = 0; i < CUES; i++) {
        Cue *c = &m->cue[i];
        while (c->times && c->at - m->now < MIX_N) {
            begin(m, c, (int)(c->at - m->now));
            busy = 1;
            if (--c->times) c->at += c->every;
        }
        busy |= c->times;
    }
    for (int i = 0; i < VOICES; i++)
        if (m->voice[i].at) { add(&m->voice[i], m->acc + 3, MIX_N); busy = 1; }
    give(m, out);
    m->now += MIX_N;
    m->quiet = busy ? 0 : (u8)(m->quiet < 9 ? m->quiet + 1 : 9);
    return m->quiet < 3;
}

@ ballspin.s: the two loops a world turns by (src/ball.c, where they are in C
@ too, and to the bit the same). By hand, for there are nine thousand places
@ on it a picture: what the compiler makes of them takes half as long again.
@
@ In the fast memory while a world turns, as the rest of its loops; and once
@ more for the worlds that come near (orbspin.s), as orb_where and orb_colours,
@ which are there when the globe's are not.

    .syntax unified
    .arm
.ifdef ORB
    .section .part.PART_ORB, "ax", %progbits
.else
    .section .part.PART_SPIN, "ax", %progbits
.endif
    .align 2

@ void ball_where(SpinRow *row)
@
@ Where each two pixels of a row, one to the right of the middle and one to
@ the left, are on the map, and how high the sun is over the middle of the
@ two: from the middle out. Some seventy cycles for both.
@
@   r0  the tables: how near, by how far out squared; and the squeeze
@   r1  how far out, squared, of 2^32; r2 and by how much more the next is,
@       with how many there are to do, less 64, in its last six bits
@   r3  how far the pixels are along the map's two ways: a half each, Q8
@   r4  where all of it goes; r5 the row's other numbers
.ifdef ORB
    .global orb_where
    .type orb_where, %function
orb_where:
.else
    .global ball_where
    .type ball_where, %function
ball_where:
.endif
    push  {r4-r11, lr}
    ldmia r0!, {r1-r4}
    mov   r5, r0
    ldr   r0, [r5, #40]
1:  ldrb  r6, [r0, r1, lsr #22]
    add   r1, r1, r2
    ldmia r5!, {r7-r12}
    mla   r7, r8, r6, r7
    mla   r9, r10, r6, r9
    mla   r11, r12, r6, r11
    ldmia r5, {r8, r10, r12, lr}
    sub   r5, r5, #24
    mla   r8, r10, r6, r8
    add   r2, r2, r12
    adds  r12, r11, r11            @ the south is in the carry, to the end
    rsbcs r11, r11, #0
    add   r11, r11, #1024 << 14
    ldrb  r12, [r0, r11, lsr #14]
    add   r10, r9, r3, asr #9
    sub   r9, r9, r3, asr #9
    mov   r11, r3, lsl #16
    add   r3, r3, lr
    sub   lr, r7, r11, asr #9
    add   r7, r7, r11, asr #9
    mul   r11, r10, r12
    mul   r10, lr, r12
    mov   r11, r11, asr #23
    adc   r11, r11, r11
    mov   r10, r10, asr #23
    add   r10, r10, r11, lsl #8
    mul   lr, r9, r12
    mul   r11, r7, r12
    mov   lr, lr, asr #23
    adc   lr, lr, lr
    mov   r11, r11, asr #23
    add   r11, r11, lr, lsl #8
    stmia r4!, {r6, r8, r10, r11}
    tst   r2, #63
    bne   1b
    pop   {r4-r11, lr}
    bx    lr

@ void ball_colours(SpinSides *s)
@
@ And what colour each is: by the sun, and by the air over it, from one phase
@ of the dither and the next by turns. Sixty-four cycles for both.
@
@   r0  the places; r1 and r2 where the colours go, to the right and to the
@       left; r3 what the sun is higher to the right than in the middle, with
@       how many there are, less 64, in its last six bits; r4 and by how much
@       more the next is; r5 the phase; r6 it and the other, added
.ifdef ORB
    .global orb_colours
    .type orb_colours, %function
orb_colours:
.else
    .global ball_colours
    .type ball_colours, %function
ball_colours:
.endif
    push  {r4-r11, lr}
    ldmia r0, {r0-r6}
1:  ldmia r0!, {r7-r10}
    bic   r7, r7, #1
    ldrh  r7, [r5, -r7]
    add   r11, r8, r3
    sub   r12, r8, r3
    add   r3, r3, r4
    bic   r11, r11, r11, asr #31
    mov   r11, r11, lsr #16
    add   r11, r5, r11, lsl #3
    ldmia r11, {r8, r11}
    ldrb  r9, [r8, r9]
    add   r11, r11, r7
    add   r9, r11, r9, lsl #1
    ldrh  r9, [r9]
    strh  r9, [r1], #2
    bic   r12, r12, r12, asr #31
    mov   r12, r12, lsr #16
    add   r12, r5, r12, lsl #3
    ldmia r12, {r8, r11}
    ldrb  r10, [r8, r10]
    add   r11, r11, r7
    add   r10, r11, r10, lsl #1
    ldrh  r10, [r10]
    strh  r10, [r2, #-2]!
    rsb   r5, r5, r6
    tst   r3, #63
    bne   1b
    pop   {r4-r11, lr}
    bx    lr

/* fonts.S — the faces' coverage (tools/gen_fonts.py) and the digital
 * face's numbers (tools/gen_digits.py), all that sounds
 * (tools/gen_sounds.py) and the planets' pipes (tools/gen_song.py), into
 * the program as they are: the same files for the host and for the
 * cartridge. */
    .section .rodata
    .balign 4
    .global FONT_COVER
FONT_COVER:
    .incbin "assets/fonts.bin"
    .balign 4
    .global DIGIT_PIX
DIGIT_PIX:
    .incbin "assets/digits.bin"
    .balign 4
    .global SOUND_BYTES
SOUND_BYTES:
    .incbin "assets/sounds.bin"
    .balign 4
    .global SONG_BYTES
SONG_BYTES:
    .incbin "assets/song.bin"
    .balign 4
#if defined(__linux__) && !defined(__arm__)
    .section .note.GNU-stack,"",%progbits
#endif

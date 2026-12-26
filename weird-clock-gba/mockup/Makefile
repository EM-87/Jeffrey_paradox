# Weird Clock for GBA — the graphics mockup.
#
#   make          the host renderer and the five scenes as PNG (build/png/)
#   make gba      build/weirdclock_mockup.gba, header fixed, boots on hardware
#   make shots    the ROM run in mGBA under Xvfb and photographed (build/shots/)
#
# The drawing core in src/ is the same for both: it does not know which
# machine it is on. Needs gcc, ImageMagick (convert) for the PNGs, and
# arm-none-eabi-gcc for the ROM (Ubuntu: gcc-arm-none-eabi). The shots need
# mgba-sdl, xvfb and xdotool.

CC      ?= gcc
CFLAGS  ?= -std=c99 -Wall -Wextra -Wno-missing-field-initializers -O1 -g
BUILD   := build
CORE    := src/render.c src/font.c src/scenes.c
HDRS    := src/render.h src/scenes.h src/sintab.h

.PHONY: all gba shots clean
all: $(BUILD)/png/escena_1.png

$(BUILD):
	mkdir -p $(BUILD)/png

src/sintab.h: tools/gen_sintab.py
	python3 tools/gen_sintab.py $@

$(BUILD)/mockup_host: $(CORE) $(HDRS) host/main.c | $(BUILD)
	$(CC) $(CFLAGS) -fsanitize=address,undefined $(CORE) host/main.c -o $@

$(BUILD)/png/escena_1.png: $(BUILD)/mockup_host
	./$(BUILD)/mockup_host $(BUILD)
	for f in $(BUILD)/escena_*.ppm; do \
	    convert $$f -filter point -resize 300% $(BUILD)/png/$$(basename $$f .ppm).png; done

# ---- the ROM -------------------------------------------------------------

ARMCC    := arm-none-eabi-gcc
ARMCOPY  := arm-none-eabi-objcopy
# Thumb, run from the cartridge, as most of an app's code would be: the
# numbers on screen are for that, before any hot loop is moved to IWRAM.
ARMFLAGS := -mcpu=arm7tdmi -mthumb -mthumb-interwork -O2 -std=c99 -Wall \
            -Wno-missing-field-initializers -ffunction-sections -fdata-sections
ARMLD    := -T gba/gba.ld -nostartfiles -Wl,--gc-sections -specs=nosys.specs
ROM      := $(BUILD)/weirdclock_mockup.gba
GBAFIX   := $(BUILD)/gbafix

gba: $(ROM)

$(GBAFIX): tools/gbafix/gbafix.c | $(BUILD)
	$(CC) -O2 -w $< -o $@

$(BUILD)/weirdclock_mockup.elf: $(CORE) $(HDRS) gba/main.c gba/crt0.s gba/gba.ld | $(BUILD)
	$(ARMCC) $(ARMFLAGS) $(ARMLD) gba/crt0.s $(CORE) gba/main.c -o $@

$(ROM): $(BUILD)/weirdclock_mockup.elf $(GBAFIX)
	$(ARMCOPY) -O binary $< $@
	./$(GBAFIX) $@ -tWEIRDCLOCKMK -cCWCE -m00 >/dev/null
	@echo "Built $@ ($$(wc -c < $@) bytes)"

shots: $(ROM)
	./tools/shots.sh $(ROM) $(BUILD)/shots

clean:
	rm -r -f build

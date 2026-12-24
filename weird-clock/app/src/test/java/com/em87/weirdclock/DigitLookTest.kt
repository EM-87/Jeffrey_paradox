package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/**
 * The colour the digits are lit in, and the face they are printed in.
 *
 * Asked for from a phone: to be able to change the colour of the digits
 * on the digital clock, and their typeface on the plain mechanism, the
 * flip cards and the rollers.
 *
 * A colour is a thing on a screen and so is a typeface, so both are
 * looked at there: what colour the pixels of a number are, and whether a
 * number printed in one face is the picture it is printed in another.
 * And a colour that cannot be read is not a choice, so each of them is
 * held against every face it can be worn on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DigitLookTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val themes = mapOf(
        "midnight" to ClockThemes.MIDNIGHT, "daylight" to ClockThemes.DAYLIGHT,
        "ivory" to ClockThemes.IVORY, "neon" to ClockThemes.NEON,
        "terminal" to ClockThemes.TERMINAL, "sunset" to ClockThemes.SUNSET
    )

    private val w = 1080
    private val h = 700

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
    }

    @After
    fun cleanAgain() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    /** Eight minutes to midnight on the twenty-seventh of August 2026: every cell a different digit. */
    private fun then(): Long =
        java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.AUGUST, 27, 23, 58, 46)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun face(style: DigitStyle, dress: DigitalClockView.() -> Unit = {}): DigitalClockView =
        DigitalClockView(context).apply {
            theme = ClockThemes.MIDNIGHT
            this.style = style
            hour24 = true
            showSeconds = true
            showDate = false
            showWeekday = false
            atMs = then()
            dress()
            measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, w, h)
        }

    private fun shoot(view: View, name: String? = null): Bitmap {
        val map = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(map))
        if (name != null) {
            val dir = File("build/screenshots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name ${view.width}x${view.height}")
        }
        return map
    }

    /**
     * Pixels that are [colour] in a light between [least] and full: each
     * channel the colour's times one number, to within the rounding. What
     * a roller's band shows of its colour where the lamp lights it,
     * whatever the colour is — an exact count favoured one colour over
     * another, by how its channels happened to round. And clear of the
     * light's reflection off the band, which adds the same grey to all
     * three: k and that grey, g, fitted by least squares, and g held to
     * the rounding — a colour with a channel near nought noticed the
     * reflection's faint edge as soon as it began and one without did not,
     * and counted a different band of rows under it.
     */
    private fun shaded(map: Bitmap, colour: Int, least: Float = 0.95f): Int {
        val pixels = IntArray(map.width * map.height)
        map.getPixels(pixels, 0, map.width, 0, 0, map.width, map.height)
        val c = doubleArrayOf(((colour shr 16) and 0xFF).toDouble(), ((colour shr 8) and 0xFF).toDouble(), (colour and 0xFF).toDouble())
        val cc = c[0] * c[0] + c[1] * c[1] + c[2] * c[2]
        val cs = c[0] + c[1] + c[2]
        val det = cc * 3.0 - cs * cs
        return pixels.count { p ->
            val q = doubleArrayOf(((p shr 16) and 0xFF).toDouble(), ((p shr 8) and 0xFF).toDouble(), (p and 0xFF).toDouble())
            val qc = q[0] * c[0] + q[1] * c[1] + q[2] * c[2]
            val qs = q[0] + q[1] + q[2]
            // With no grey, where the colour is a grey itself and the two cannot be told apart.
            val (k, g) = if (kotlin.math.abs(det) < 1e-6) qc / cc to 0.0 else (qc * 3.0 - qs * cs) / det to (cc * qs - cs * qc) / det
            k in least.toDouble()..1.001 && kotlin.math.abs(g) <= 1.25 &&
                (0..2).all { kotlin.math.abs(q[it] - (c[it] * k + g)) <= 2.5 }
        }
    }

    private fun count(map: Bitmap, colour: Int): Int {
        val pixels = IntArray(map.width * map.height)
        map.getPixels(pixels, 0, map.width, 0, 0, map.width, map.height)
        return pixels.count { it == colour }
    }

    // ---------------------------------------------------------- the colours

    /** How far apart two colours are in lightness, the way a reader's eye takes it: 1 to 21. */
    /** How much [a] stands out from [b] in a room that puts [roomLight] of the screen's white on the glass: a twentieth, by the rule for reading. */
    private fun contrast(a: Int, b: Int, roomLight: Double = 0.05): Double {
        fun light(c: Int): Double {
            fun channel(v: Int): Double {
                val s = v / 255.0
                return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * channel((c shr 16) and 0xFF) + 0.7152 * channel((c shr 8) and 0xFF) + 0.0722 * channel(c and 0xFF)
        }
        val la = light(a)
        val lb = light(b)
        return (maxOf(la, lb) + roomLight) / (minOf(la, lb) + roomLight)
    }

    @Test
    fun `every colour can be read on every face it can be worn on`() {
        var worst = Double.MAX_VALUE
        var where = ""
        for ((name, theme) in themes) {
            for (colour in DigitLook.Colour.entries) {
                val worn = DigitLook.colour(colour.key, theme)!!
                assertEquals(
                    "${colour.key} on $name is the tone for the other kind of face",
                    if (ClockThemes.isPaleFace(theme)) colour.ink else colour.lit, worn
                )
                val ratio = contrast(worn, theme.face)
                if (ratio < worst) {
                    worst = ratio
                    where = "${colour.key} on $name"
                }
                // Three to one is what large type needs to be read, and a
                // clock's digits are nothing if not large.
                assertTrue("${colour.key} on $name stands out by only %.2f to 1".format(ratio), ratio >= 3.0)
            }
        }
        println("MEASURE the hardest colour to read: $where, at %.2f to 1".format(worst))
        // Both kinds of face were there to be worn.
        assertTrue(themes.values.any { ClockThemes.isPaleFace(it) } && themes.values.any { !ClockThemes.isPaleFace(it) })
    }

    /**
     * "El digital ha perdido el modo nocturno, pero en horizontal salen
     * fadeados alarma y calendario." At night a theme's colours go down to
     * three tenths, and a colour somebody had chosen was given as it is by
     * day: as bright in the dark as at noon, beside a month and alarms that
     * had gone down.
     */
    @Test
    fun `at night a chosen colour goes down as the theme does`() {
        for ((name, theme) in themes) {
            val night = ClockThemes.dim(theme)
            for (colour in DigitLook.Colour.entries) {
                val dark = DigitLook.colour(colour.key, night)!!
                assertEquals("${colour.key} on $name at night", ClockThemes.dimColour(DigitLook.colour(colour.key, theme)!!), dark)
                // Still to be read, by eyes and in a room as much darker.
                val ratio = contrast(dark, night.face, roomLight = 0.05 * Math.pow(ClockThemes.NIGHT_SHARE, 2.4))
                assertTrue("${colour.key} on $name at night stands out by only %.2f to 1".format(ratio), ratio >= 2.5)
                // On the black the night's digits stand on there is no ink, whatever the theme is by day.
                assertEquals("${colour.key} on $name in the pitch dark", ClockThemes.dimColour(colour.lit), DigitLook.colour(colour.key, ClockThemes.pitch(night)))
            }
        }
        // And on the glass of the app, half an hour before midnight.
        for (theme in listOf("midnight", "ivory")) {
            settled(Prefs.DIGIT_COLOUR to "green", Prefs.THEME to theme)
            prefs.edit().putBoolean(Prefs.NIGHT_DIM, true).putInt(Prefs.NIGHT_FROM, 22).putInt(Prefs.NIGHT_TO, 7).commit()
            TimeKeeper.standingAtForTest = java.util.GregorianCalendar(2026, 11, 13, 23, 30).timeInMillis
            try {
                Robolectric.buildActivity(MainActivity::class.java).use { c ->
                    c.setup()
                    val digits = c.get().digitalForTest()!!
                    assertTrue("the test's night is not one", digits.theme.dimmed)
                    val lit = maxOf((digits.tint!! shr 8) and 0xFF, (digits.tint!! shr 16) and 0xFF)
                    assertTrue("the digits of $theme at night are $lit of 255", lit <= 255 * ClockThemes.NIGHT_SHARE)
                }
            } finally {
                TimeKeeper.standingAtForTest = null
            }
        }
    }

    @Test
    fun `no two colours are the same colour, and the theme's own is nobody's`() {
        for (tone in listOf<(DigitLook.Colour) -> Int>({ it.lit }, { it.ink })) {
            val all = DigitLook.Colour.entries
            for (i in all.indices) for (j in i + 1 until all.size) {
                val a = tone(all[i])
                val b = tone(all[j])
                val apart = intArrayOf(16, 8, 0).sumOf { kotlin.math.abs(((a shr it) and 0xFF) - ((b shr it) and 0xFF)) }
                assertTrue("${all[i].key} and ${all[j].key} are $apart apart", apart >= 60)
            }
        }
        assertEquals(null, DigitLook.colour(DigitLook.THEME, ClockThemes.MIDNIGHT))
        assertEquals(null, DigitLook.colour(null, ClockThemes.MIDNIGHT))
        assertEquals(null, DigitLook.colour("mauve", ClockThemes.MIDNIGHT))
        // And the lists a person chooses from say the same things, in the same order.
        val values = context.resources.getStringArray(R.array.digit_colour_values)
        assertEquals(listOf(DigitLook.THEME) + DigitLook.Colour.entries.map { it.key }, values.toList())
        assertEquals(values.size, context.resources.getStringArray(R.array.digit_colour_entries).size)
        val faces = context.resources.getStringArray(R.array.digit_font_values)
        assertEquals(DigitLook.Print.entries.map { it.key }, faces.toList())
        assertEquals(faces.size, context.resources.getStringArray(R.array.digit_font_entries).size)
    }

    @Test
    fun `the digits are the colour that was chosen, on every mechanism`() {
        for (style in DigitStyle.entries) {
            // Its own colour: the theme's, except on the neon, whose lamps
            // are the colour neon is until another is chosen.
            val own = if (style == DigitStyle.LUMITIME) DigitalClockView.NEON else ClockThemes.MIDNIGHT.decimal
            // On a roller, counted as the band is lit, from half to full:
            // see [shaded].
            val count: (Bitmap, Int) -> Int =
                if (style == DigitStyle.ROLLER) { map, colour -> shaded(map, colour, ROLLER_LEAST) } else { map, colour -> count(map, colour) }
            val plain = shoot(face(style))
            // A band lit from above shows its colour, at the brightness it
            // is lit to, wherever the lamp reaches it and its reflection
            // does not; a thousand pixels is still thirty times the two
            // per cent the counts are held to below.
            assertTrue("$style has none of the theme's own colour in it to begin with", count(plain, own) > 1_000)
            for (colour in listOf(DigitLook.Colour.AMBER, DigitLook.Colour.RED, DigitLook.Colour.WHITE)) {
                val worn = shoot(face(style) { tint = colour.lit }, "digits-${style.key}-${colour.key}".takeIf { colour == DigitLook.Colour.AMBER })
                val lit = count(worn, colour.lit)
                val left = count(worn, own)
                assertTrue("$style in ${colour.key}: only $lit pixels of it", lit > 1_000)
                assertEquals("$style in ${colour.key}: pixels still in the theme's own colour", 0, left)
                // As much of the new colour as there was of the old: it
                // is the same number, lit differently.
                val before = count(plain, own)
                if (style == DigitStyle.LUMITIME && colour == DigitLook.Colour.WHITE) {
                    // But for the neon in white: a lit bar's hot middle is
                    // its colour taken towards white, which in white is
                    // white, so the middles count as well as the bodies —
                    // a third as many again, the width of the middle.
                    println("MEASURE the neon in white: $lit pixels of it, against $before of its own orange")
                    assertTrue("$style in ${colour.key}: $lit pixels lit against $before", lit >= before && lit < before * 1.7f)
                } else if (style == DigitStyle.ROLLER && colour == DigitLook.Colour.WHITE) {
                    // And for the band in white: the light's reflection off
                    // it is white, and a white number under white light is
                    // still white where a coloured one is not that colour
                    // any more — the part of every number under the
                    // reflection counts as well.
                    println("MEASURE the roller in white: $lit pixels of it, against $before of its own colour")
                    assertTrue("$style in ${colour.key}: $lit pixels lit against $before", lit >= before && lit < before * 2.2f)
                } else {
                    assertEquals("$style in ${colour.key}: pixels lit", before.toFloat(), lit.toFloat(), before * 0.02f)
                }
            }
        }
    }

    @Test
    fun `the colon is lit in it too, and what is not lit is no colour's`() {
        val amber = DigitLook.Colour.AMBER.lit
        // No seconds, so the only thing between the hours and the
        // minutes is the colon; and no ghosts, so nothing is unlit.
        fun minutes(tint: Int?, ghosts: Boolean) = shoot(
            face(DigitStyle.SEGMENT) {
                showSeconds = false
                this.ghosts = ghosts
                this.tint = tint
            }
        )
        val worn = minutes(amber, ghosts = false)
        // The middle of the picture, where the colon is.
        var colon = 0
        for (y in 0 until h) for (x in w / 2 - 30 until w / 2 + 30) {
            if (worn.getPixel(x, y) == amber) colon++
        }
        assertTrue("the colon is not lit in the colour chosen: $colon pixels", colon > 150)
        // The unlit bars are the same grey whatever the lit ones are.
        val ghostly = minutes(amber, ghosts = true)
        val ghostlyOwn = minutes(null, ghosts = true)
        val bare = minutes(null, ghosts = false)
        var same = 0
        var ghost = 0
        for (y in 0 until h step 2) for (x in 0 until w step 2) {
            val p = ghostlyOwn.getPixel(x, y)
            // A pixel that ghosts put there and lit bars did not.
            if (p != bare.getPixel(x, y) && bare.getPixel(x, y) == bare.getPixel(2, 2)) {
                ghost++
                if (ghostly.getPixel(x, y) == p) same++
            }
        }
        assertTrue("there are no unlit bars to look at: $ghost", ghost > 500)
        assertEquals("unlit bars that changed colour with the lit ones", ghost, same)
    }

    // ------------------------------------------------------------ the faces

    @Test
    fun `a number printed in one face is not the picture it is in another`() {
        for (style in listOf(DigitStyle.PLAIN, DigitStyle.CARD, DigitStyle.ROLLER)) {
            val pictures = DigitLook.Print.entries.associateWith { print ->
                shoot(face(style) { printFace = print }, "digits-${style.key}-in-${print.key}".takeIf { style == DigitStyle.PLAIN })
            }
            val usual = shoot(face(style))
            assertTrue("$style is not printed in its usual face until asked", usual.sameAs(pictures[DigitLook.Print.BOLD]))
            var different = 0
            val all = DigitLook.Print.entries
            for (i in all.indices) for (j in i + 1 until all.size) {
                if (!pictures[all[i]]!!.sameAs(pictures[all[j]])) different++ else println("LOOK $style: ${all[i].key} and ${all[j].key} are the same picture here")
            }
            val pairs = all.size * (all.size - 1) / 2
            println("MEASURE $style: $different of $pairs pairs of faces are different pictures")
            // What stands behind a name is the phone's business, and the
            // machine this runs on has fewer families than a phone. But
            // most of them are their own, and the usual one is not what
            // the serif or the thin one is.
            assertTrue("$style: only $different of $pairs pairs of faces differ", different >= pairs * 2 / 3)
            for (other in listOf(DigitLook.Print.SERIF, DigitLook.Print.THIN, DigitLook.Print.MONO)) {
                assertFalse("$style in ${other.key} is the usual picture", usual.sameAs(pictures[other]))
            }
        }
    }

    @Test
    fun `a face is nothing to the mechanisms made of bars`() {
        for (style in listOf(DigitStyle.SEGMENT, DigitStyle.COMET)) {
            assertFalse(DigitLook.printed(style))
            val usual = shoot(face(style))
            for (print in DigitLook.Print.entries) {
                assertTrue("$style changed with the face ${print.key}", usual.sameAs(shoot(face(style) { printFace = print })))
            }
        }
        for (style in listOf(DigitStyle.PLAIN, DigitStyle.CARD, DigitStyle.ROLLER)) assertTrue(DigitLook.printed(style))
    }

    @Test
    fun `whatever the face, the number stays inside the glass and is one size`() {
        val ground = shoot(face(DigitStyle.PLAIN) { tint = 0 }).getPixel(3, 3)
        for (print in DigitLook.Print.entries) {
            val map = shoot(face(DigitStyle.PLAIN) { printFace = print; tint = DigitLook.Colour.WHITE.lit })
            var left = w
            var right = -1
            var top = h
            var bottom = -1
            for (y in 0 until h) for (x in 0 until w) {
                if (map.getPixel(x, y) != ground) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
            println("MEASURE 23:58:46 in ${print.key}: ink from $left,$top to $right,$bottom of ${w}x$h")
            assertTrue("in ${print.key} nothing was printed", right > left)
            assertTrue("in ${print.key} the number runs off the glass: $left..$right of $w", left >= 8 && right <= w - 8)
            assertTrue("in ${print.key} the number runs off the glass: $top..$bottom of $h", top >= 8 && bottom <= h - 8)
            // And it is a number of a size to be read: most of the width.
            assertTrue("in ${print.key} the number is only ${right - left} px wide", right - left > w * 0.55f)
        }
    }

    // -------------------------------------------------------------- the app

    private fun settled(vararg more: Pair<String, String>) {
        val edit = prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.DIGITAL.key)
        for ((key, value) in more) edit.putString(key, value)
        edit.commit()
        AlarmStore.forget()
    }

    @Test
    fun `the app's digits wear what was chosen, and the theme's own until something is`() {
        settled()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val digits = c.get().digitalForTest()!!
            assertEquals("the colour, never having been asked", null, digits.tint)
            assertEquals("the face, never having been asked", DigitLook.Print.BOLD, digits.printFace)
        }
        settled(Prefs.DIGIT_COLOUR to "green", Prefs.DIGIT_FONT to "serif", Prefs.DIGIT_STYLE to DigitStyle.CARD.key)
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val digits = c.get().digitalForTest()!!
            assertEquals("the colour", DigitLook.colour("green", digits.theme), digits.tint)
            assertEquals("the face", DigitLook.Print.SERIF, digits.printFace)
        }
        // On a pale theme the same name is the ink and not the lamp.
        settled(Prefs.DIGIT_COLOUR to "green", Prefs.THEME to "ivory")
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val digits = c.get().digitalForTest()!!
            assertTrue("the test's pale theme is not pale", ClockThemes.isPaleFace(digits.theme))
            assertEquals("green on a pale face", DigitLook.Colour.GREEN.ink, digits.tint)
        }
    }

    @Test
    fun `the little readouts on the alarms and the one on the home screen are the same display`() {
        settled(Prefs.DIGIT_COLOUR to "pink", Prefs.DIGIT_FONT to "mono", Prefs.DIGIT_STYLE to DigitStyle.PLAIN.key, Prefs.THEME to "midnight")
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val small = c.get().alarmCardsForTest().miniFace(7, 30) as DigitalClockView
            // Whichever of its two tones the face it is on calls for.
            assertEquals("the colour of an alarm's readout", DigitLook.colour("pink", small.theme), small.tint)
            assertEquals("and the big one's", c.get().digitalForTest()!!.tint, small.tint)
            assertEquals("the face of an alarm's readout", DigitLook.Print.MONO, small.printFace)
        }
        val widget = WidgetRenderer.digitalBitmap(context, 600, 300)
        val pink = count(widget, DigitLook.Colour.PINK.lit) + count(widget, DigitLook.Colour.PINK.ink)
        assertTrue("the home screen's digits are not the colour chosen: $pink pixels", pink > 500)
    }

    @Test
    fun `both rows are the digits' own, and the face waits for a mechanism that prints`() {
        for (face in Face.entries) {
            for (key in listOf(Prefs.DIGIT_COLOUR, Prefs.DIGIT_FONT)) {
                assertEquals("$key on $face", face == Face.DIGITAL, FaceOptions.shows(face, key))
            }
        }
        for (style in DigitStyle.entries) {
            settled(Prefs.DIGIT_STYLE to style.key)
            Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
                c.setup()
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                val screen = c.get().supportFragmentManager.fragments.filterIsInstance<SettingsActivity.Screen>().first()
                val colour = screen.findPreference<androidx.preference.ListPreference>(Prefs.DIGIT_COLOUR)
                val font = screen.findPreference<androidx.preference.ListPreference>(Prefs.DIGIT_FONT)
                assertTrue("no row for the colour of the digits", colour != null && colour.isVisible)
                assertTrue("no row for the face of the digits", font != null && font.isVisible)
                assertEquals("theme", colour!!.value)
                assertEquals("bold", font!!.value)
                assertEquals("the face's row is waiting, on $style", !DigitLook.printed(style), screen.waitingForTest(Prefs.DIGIT_FONT))
                assertFalse("the colour's row is waiting, on $style", screen.waitingForTest(Prefs.DIGIT_COLOUR))
            }
        }
    }

    companion object {
        /** The least light a roller's band is counted in: half, the lamp's and the room's together down past its middle. */
        const val ROLLER_LEAST = 0.5f
    }
}

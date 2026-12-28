package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.preference.PreferenceManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders widget dial/hand bitmaps that mirror the in-app clock's current
 * settings (theme, hours on the dial, numeral style, date). Used on API 31+
 * where AnalogClock accepts icons via RemoteViews; older devices keep the
 * static Midnight drawables from the layout.
 */
object WidgetRenderer {

    /** Sides and top-symmetric vertex offset per dial-shape preference. */
    private fun shapeSpec(prefs: android.content.SharedPreferences): Pair<Int, Float> =
        when (prefs.getString(Prefs.DIAL_SHAPE, Prefs.SHAPE_CIRCLE)) {
            Prefs.SHAPE_TRIANGLE -> 3 to 0f
            Prefs.SHAPE_SQUARE -> 4 to 45f
            Prefs.SHAPE_HEXAGON -> 6 to 0f
            Prefs.SHAPE_OCTAGON -> 8 to 22.5f
            else -> 0 to 0f
        }

    /**
     * How much of the dial radius the hands may safely use: on a polygonal
     * widget face the hands must fit the inscribed circle, since the system
     * rotates a fixed hand bitmap.
     */
    fun handFitFraction(context: Context): Float {
        val (sides, _) = shapeSpec(PreferenceManager.getDefaultSharedPreferences(context))
        val polygon = if (sides < 3) 1f else cos(Math.PI / sides).toFloat()
        // Hand bitmaps are laid out against the full bitmap; scale them to
        // the dial's own inset radius so they end where the ticks do.
        return polygon * (DIAL_FRACTION / 0.94f)
    }

    /**
     * How much of the bitmap the dial itself occupies.
     *
     * Shared by every widget this app draws, and that is the point of it
     * being here. The clock kept 0.90 and the solar system 0.94, which
     * nobody would ever notice apart — and which made the two impossible
     * to place side by side on a home screen, because the same widget size
     * gave two different circles.
     */
    const val DIAL_FRACTION = 0.90f

    /** The size a widget is drawn at, in density-independent pixels. */
    const val DEFAULT_DIAL_DP = 160
    const val MIN_DIAL_DP = 64
    const val MAX_DIAL_DP = 320

    /**
     * How many pixels square to draw at, for the widget with this id.
     *
     * One copy for all three widgets, for the same reason as the fraction
     * above: a dial is round, so the square it needs is the smaller side,
     * and every push crosses a process boundary whole, so both ends are
     * capped.
     */
    fun dialPixels(
        context: Context,
        manager: android.appwidget.AppWidgetManager,
        id: Int
    ): Int {
        val options = manager.getAppWidgetOptions(id)
        val wDp = options.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        val hDp = options.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val sideDp = minOf(
            wDp.takeIf { it > 0 } ?: DEFAULT_DIAL_DP,
            hDp.takeIf { it > 0 } ?: DEFAULT_DIAL_DP
        )
        val density = context.resources.displayMetrics.density
        return (sideDp.coerceIn(MIN_DIAL_DP, MAX_DIAL_DP) * density).toInt()
    }

    /**
     * Which stored opacity a widget goes by.
     *
     * One key each, so the solar system on the home screen can be a ghost
     * while the clock beside it is solid. They shared a key when only the
     * clock had a slider, and sharing it would have made the new sliders a
     * lie: three controls moving one number.
     */
    fun alphaKeyOf(provider: String): String = WidgetKind.of(provider).alphaKey

    /**
     * Whether this kind is drawn on a card.
     *
     * Some of them arrived with one and some without — the globe carries
     * its own black sky and the dial is a face on the wallpaper — which is
     * a difference nobody chose and everybody noticed. It is a switch now,
     * defaulting to whatever each of them already looked like, so nobody's
     * home screen changes under them.
     */
    fun grounded(context: Context, kind: WidgetKind): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context)
            .getBoolean(kind.pref("ground"), kind.groundByDefault)

    /**
     * The card, drawn behind whatever the widget is.
     *
     * The same shape the face with no hands has always drawn behind
     * itself — a rounded square with a rim — so a home screen holding two
     * of these holds two of the same object. Its colour is the theme's,
     * except on the globe: what is behind the world is space, and space is
     * black whatever the clock is wearing.
     */
    fun onCard(source: Bitmap, kind: WidgetKind, theme: ClockTheme): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        card(canvas, source.width, source.height, kind, theme, 255)
        canvas.drawBitmap(source, 0f, 0f, null)
        return out
    }

    /** And the card itself, at whatever opacity it has been given. */
    fun card(
        canvas: Canvas,
        width: Int,
        height: Int,
        kind: WidgetKind,
        theme: ClockTheme,
        alpha: Int
    ) {
        val side = minOf(width, height).toFloat()
        val inset = side * 0.02f
        val corner = side * 0.18f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = if (kind == WidgetKind.GLOBE) SPACE else theme.face
        paint.alpha = (0xE8 * alpha / 255).coerceIn(0, 255)
        canvas.drawRoundRect(inset, inset, width - inset, height - inset, corner, corner, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = side * 0.018f
        paint.color = theme.rim
        paint.alpha = (0xB0 * alpha / 255).coerceIn(0, 255)
        canvas.drawRoundRect(inset, inset, width - inset, height - inset, corner, corner, paint)
    }

    /** What is behind the world, which is not a colour anybody chose. */
    private const val SPACE = 0xFF05070D.toInt()

    /**
     * The finished widget: its card, its marks, and the two opacities.
     *
     * One place, so every widget fades the same way — and so that the
     * ground and the marks cannot drift apart, which is what happens when
     * two callers each remember to do half of it.
     */
    fun dress(context: Context, kind: WidgetKind, marks: Bitmap, id: Int? = null): Bitmap {
        val ground = groundAlphaOf(context, kind)
        val ink = markAlphaOf(context, kind)
        if (!grounded(context, kind)) return faded(marks, ink)
        val out = Bitmap.createBitmap(marks.width, marks.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        card(canvas, marks.width, marks.height, kind, widgetTheme(context, id, kind), ground)
        canvas.drawBitmap(
            marks, 0f, 0f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = ink }
        )
        return out
    }

    /** The opacity a widget is drawn at, from its own stored percentage. */
    fun alphaOf(context: Context, key: String): Int = opacity(
        PreferenceManager.getDefaultSharedPreferences(context).getInt(key, 100)
    )

    /**
     * How solid this kind has been asked to be, as a percentage.
     *
     * Its own answer, inheriting the shared one the first time — see
     * [WidgetKind.alphaWas]. Five of these used to read the same key, so
     * fading the globe faded the dial beside it.
     */
    fun percentOf(context: Context, kind: WidgetKind): Int {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.contains(kind.alphaKey)) return prefs.getInt(kind.alphaKey, 100)
        val was = kind.alphaWas ?: return 100
        return prefs.getInt(was, 100)
    }

    /**
     * And the two opacities that come out of it.
     *
     * One number in the settings and two on the glass, because a
     * transparency slider is for *settling the widget into the wallpaper*
     * and not for making it unreadable. The flat ground — the card, the
     * face of the dial — takes the whole of it; the marks on top of it,
     * which are the numbers and the hands and the planets, take a
     * fraction. At a quarter solid the ground is nearly gone and the time
     * is still there to read, which is the thing somebody actually wants
     * when they reach for that slider.
     */
    fun groundAlphaOf(context: Context, kind: WidgetKind): Int =
        opacity(percentOf(context, kind))

    fun markAlphaOf(context: Context, kind: WidgetKind): Int =
        marked(groundAlphaOf(context, kind))

    /**
     * What to bake a flat colour at so that, faded again with the marks
     * over it, it lands on the opacity that was asked for.
     *
     * The dial is one bitmap: its face and its numerals are painted
     * together and go to the launcher together, so the face's own
     * transparency has to be put in before the whole thing is faded and
     * taken back out again here. Anything already fainter than the marks
     * stays where it is.
     */
    fun beforeMarking(ground: Int, marks: Int): Int =
        if (marks <= 0) 0 else (ground * 255 / marks).coerceIn(0, 255)

    /** The mark's own opacity, from the ground's. */
    fun marked(ground: Int): Int =
        maxOf((255 * MARK_FLOOR).toInt(), 255 - ((255 - ground) * FLAT_SHARE).toInt())
            .coerceIn(0, 255)

    /**
     * How much of the fading the marks take, and how faint they may get.
     *
     * Under a third, with a floor at nearly three quarters solid. Those
     * two numbers are the whole of the rule and they were set by looking:
     * at the bottom of the slider the ground is a ghost and the time is
     * still plainly there, which is what somebody reaching for a
     * transparency slider wants. A hand that has disappeared with the
     * background is not a transparent clock, it is a broken one.
     */
    const val FLAT_SHARE = 0.30f
    const val MARK_FLOOR = 0.72f

    /**
     * The same clock on the face with no hands: a readout, on a panel, at
     * the size the launcher is actually showing.
     *
     * Every question the in-app face answers is answered here from the
     * same stored answers — which idiom, which alphabet, twelve hours or
     * twenty-four, the leading zero, the bar thickness, the unlit bars,
     * the date, the theme and the night dim. A widget that is the app's
     * clock in every respect but four is a widget somebody has to learn
     * separately.
     *
     * Three things it deliberately does not do, and each is a decision
     * rather than an omission:
     *
     *  - No seconds. A widget that repaints every second is a widget that
     *    empties a battery, and there is no cheap way to tick one: the
     *    system draws its own AnalogClock for nothing, and this is a
     *    bitmap that has to be pushed across to the launcher whole.
     *  - No other cities. The ladder is a list, and a list needs a screen
     *    to be worth reading; at two cells square it would shrink the time
     *    to nothing to make room for something illegible.
     *  - No poking, no rolling, no falling. A widget is a picture.
     */
    fun digitalBitmap(
        context: Context, widthPx: Int, heightPx: Int,
        id: Int? = null, colon: Boolean? = null, atMs: Long? = null
    ): Bitmap {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val view = DigitalClockView(context).apply {
            theme = widgetTheme(context, id)
            // The two dots lit, or out, whatever the second is: for a
            // widget whose dots move, which is given a picture of each —
            // see [colonBitmap] — and the same minute for both.
            colonHeld = colon
            this.atMs = atMs
            chip = true
            ground = false
            // Its own mechanism, if it has been given one. A home screen
            // is not a settings page: somebody can want flip cards on the
            // wall and lit bars in the app, and until this row existed the
            // widget was whatever the app had been left on.
            style = DigitStyle.of(
                prefs.getString(WidgetKind.DIGITS.pref("mechanism"), null)
            ).takeIf { prefs.contains(WidgetKind.DIGITS.pref("mechanism")) }
                ?: DigitStyle.of(prefs)
            // The colour and the face are the clock's: on the ground the
            // widget itself is drawn on, which need not be the app's.
            tint = DigitLook.colour(prefs.getString(Prefs.DIGIT_COLOUR, null), theme)
            printFace = DigitLook.print(prefs.getString(Prefs.DIGIT_FONT, null))
            hour24 = prefs.getBoolean(Prefs.HOUR_24, true)
            leadingZero = prefs.getBoolean(Prefs.LEADING_ZERO, true)
            showSeconds = false
            // Its own switch and not the card's. A widget is two cells of
            // somebody's home screen and the date takes a third of them —
            // whether that is worth it is a question about the home
            // screen, not about the clock inside the app.
            showDate = prefs.getBoolean(Prefs.WIDGET_DATE, false)
            dateDayFirst = DateShape.dayFirst(
                DateShape.order(prefs.getString(Prefs.DATE_ORDER, DateShape.AUTO)),
                // Asked of the system rather than guessed from the
                // language, exactly as the in-app face asks it.
                android.text.format.DateFormat.getDateFormatOrder(context)
                    .firstOrNull() != 'M'
            )
            weight = when (prefs.getString(Prefs.SEGMENT_WEIGHT, Prefs.WEIGHT_NORMAL)) {
                Prefs.WEIGHT_HAIRLINE -> 0.70f
                Prefs.WEIGHT_HEAVY -> 1.45f
                else -> 1f
            }
            ghosts = prefs.getBoolean(Prefs.SEGMENT_GHOSTS, true)
        }
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(widthPx, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(heightPx, android.view.View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, widthPx, heightPx)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * The theme a widget wears, night dim included.
     *
     * The dim is not a decoration on the in-app clock — it is the answer
     * to "it is dark in here" — and a widget that stays at full strength
     * on a home screen the owner is looking at in bed is the one place
     * that answer is most wanted.
     */
    fun widgetTheme(context: Context, id: Int? = null, kind: WidgetKind? = null): ClockTheme {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val theme = themeOf(context, id, kind)
        if (!prefs.getBoolean(Prefs.NIGHT_DIM, false)) return theme
        val now = Calendar.getInstance()
        val night = NightWindow.isNight(
            now.get(Calendar.HOUR_OF_DAY),
            prefs.getInt(Prefs.NIGHT_FROM, NightWindow.DEFAULT_FROM),
            prefs.getInt(Prefs.NIGHT_TO, NightWindow.DEFAULT_TO)
        )
        return if (night) ClockThemes.dim(theme) else theme
    }

    /**
     * The clock's theme as one widget wears it, before any dimming.
     *
     * The clock's own, which follows the phone into its dark mode and
     * out of it unless a theme has been chosen by name — and then, for
     * a widget that has been told which it is to be, the night one or
     * the day one whatever the phone and the app are doing. Asked for
     * from a phone: a home screen has a wallpaper, and a wallpaper does
     * not turn white at seven in the morning.
     *
     * Night is the clock's own theme where that is a dark one, and
     * Midnight where it is not; day is its own where it is pale, and
     * Midnight's white twin where it is not. So a theme chosen by name
     * is kept wherever it is already what was asked for.
     *
     * And the globe is night always: what is behind the world is space.
     * The face in the app has been since that was asked for, and its
     * widget was still being handed the phone's light mode.
     */
    fun themeOf(context: Context, id: Int? = null, kind: WidgetKind? = null): ClockTheme {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val theme = ClockThemes.resolve(context, prefs.getString(Prefs.THEME, "midnight"))
        val look =
            if (kind == WidgetKind.GLOBE) WidgetOwn.LOOK_NIGHT
            else WidgetOwn.get(prefs, id, WidgetOwn.LOOK)
        return when (look) {
            WidgetOwn.LOOK_NIGHT -> if (ClockThemes.isPaleFace(theme)) ClockThemes.MIDNIGHT else theme
            WidgetOwn.LOOK_DAY -> if (ClockThemes.isPaleFace(theme)) theme else ClockThemes.DAYLIGHT
            else -> theme
        }
    }

    /**
     * The two dots of a row of digits, lit, and nothing else: what is
     * laid over a picture of the row with them out — [unlit], which
     * must be of the same instant — to make the picture with them lit.
     *
     * For the widget whose dots move. A picture pushed to a launcher
     * cannot blink; two pictures and something of the launcher's own
     * that shows one and then the other can, at no cost to this app at
     * all — see the widget's layout. Found by drawing the row both ways
     * and keeping what is different, which is the dots whatever
     * mechanism the digits are, and wherever it puts them.
     */
    fun colonBitmap(
        context: Context, widthPx: Int, heightPx: Int, id: Int?, unlit: Bitmap, atMs: Long
    ): Bitmap {
        val lit = digitalBitmap(context, widthPx, heightPx, id, colon = true, atMs = atMs)
        val a = IntArray(widthPx * heightPx)
        val b = IntArray(widthPx * heightPx)
        lit.getPixels(a, 0, widthPx, 0, 0, widthPx, heightPx)
        unlit.getPixels(b, 0, widthPx, 0, 0, widthPx, heightPx)
        for (i in a.indices) if (a[i] == b[i]) a[i] = 0
        lit.recycle()
        return Bitmap.createBitmap(a, widthPx, heightPx, Bitmap.Config.ARGB_8888)
    }

    /**
     * The oldest clock, on somebody's home screen.
     *
     * Fixed projection and nothing else: no arrow, no compass, no
     * pointing the phone anywhere. A widget is a picture of an instrument
     * standing where it was put, which is what a real sundial is — the
     * one you turn towards the sun is the one in your hand.
     *
     * The plate is its own panel, so unlike the digits this needs nothing
     * drawn behind it. What it does need is the latitude, which is the
     * one number the thing cannot work without.
     */
    fun sundialBitmap(context: Context, widthPx: Int, heightPx: Int, id: Int? = null): Bitmap {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        DayNight.configure(context)
        val byHand = prefs.getBoolean(Prefs.SUNDIAL_LATITUDE_FIXED, false)
        val view = SundialView(context).apply {
            theme = widgetTheme(context, id)
            ground = false
            kind =
                if (prefs.getBoolean(Prefs.WIDGET_SUNDIAL_WALL, false)) Sundial.Kind.VERTICAL
                else Sundial.Kind.HORIZONTAL
            plate = Sundial.Plate.entries
                .firstOrNull { it.key == prefs.getString(Prefs.SUNDIAL_PLATE, null) }
                ?: Sundial.Plate.ROUND
            latitude =
                if (!byHand && DayNight.hasFix()) DayNight.latitudeNow()
                else prefs.getInt(Prefs.SUNDIAL_LATITUDE, 40).toDouble()
            longitude = if (DayNight.hasFix()) DayNight.longitudeNow() else 0.0
            roman = prefs.getBoolean(Prefs.SUNDIAL_ROMAN, true)
            motto = prefs.getBoolean(Prefs.SUNDIAL_MOTTO, true)
            halfHours = prefs.getBoolean(Prefs.SUNDIAL_HALVES, true)
        }
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(widthPx, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(heightPx, android.view.View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, widthPx, heightPx)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * The planet, on somebody's home screen.
     *
     * The same instrument as the face, at whatever size the launcher is
     * showing it — which is small, so the ring of hours comes off: at two
     * cells square the numbers would be three pixels tall and the world
     * would be half the widget. What is left is the picture, which is the
     * part that is worth looking at anyway.
     */
    fun hemisphereBitmap(context: Context, widthPx: Int, heightPx: Int, id: Int? = null): Bitmap {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        DayNight.configure(context)
        val view = HemisphereView(context).apply {
            theme = widgetTheme(context, id, WidgetKind.GLOBE)
            // Its own way of looking at the world, if it has been given
            // one — see [WidgetOwn] — and the app's until then, which is
            // what every globe on a home screen did.
            val own = WidgetOwn.get(prefs, id, WidgetOwn.VIEW)
            this.view = (
                Hemisphere.View.entries.firstOrNull { it.key == own }
                    ?: Hemisphere.View.entries
                        .firstOrNull { it.key == prefs.getString(Prefs.HEMISPHERE_VIEW, null) }
                )
                // Over you, as in the app, only once the phone knows where.
                ?.takeIf { it != Hemisphere.View.HERE || DayNight.hasFix() }
                ?: Hemisphere.defaultView(
                    if (DayNight.hasFix()) DayNight.latitudeNow() else 0.0
                )
            sunAt = prefs.getInt(Prefs.HEMISPHERE_SUN_AT, 0).toDouble()
            // Small: the ring of hours goes. A numeral at this size is a
            // smudge, and the two marks that are worth the room are the
            // sun and the moon.
            hourRing = false
            ground = false
            // Its own sun, because it is also its own zoom: with nothing
            // standing outside the world the world fills the widget, and a
            // widget is small enough for that to be the whole point.
            showSun = prefs.getBoolean(
                WidgetKind.GLOBE.pref("sun"), prefs.getBoolean(Prefs.HEMISPHERE_SUN, true)
            )
            showMoon = prefs.getBoolean(Prefs.HEMISPHERE_MOON, true)
            zoom = if (showSun) Hemisphere.ZOOM_MIN else Hemisphere.ZOOM_MAX
            located = DayNight.hasFix()
            if (DayNight.hasFix()) {
                latitude = DayNight.latitudeNow()
                longitude = DayNight.longitudeNow()
            }
            // The day's clouds, as the app's globe has them: one of the
            // two, for each store hands over nothing but the kind chosen.
            if (WidgetClouds.worn(context)) {
                clouds = CloudStore.cached(context)
                photo = PhotoStore.cached(context)
            }
        }
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(widthPx, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(heightPx, android.view.View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, widthPx, heightPx)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    /**
     * The weather on its own, with no clock on it at all.
     *
     * The only widget here that is not an instrument for telling the time,
     * and it is here because somebody asked for it in the plainest terms:
     * a widget that gives the weather and the temperature. Everything on
     * it is already drawn somewhere in this app — the sun or the moon and
     * whatever is in front of it are [SkyGlyph]'s, the reading is
     * [WeatherStore]'s — so what this adds is a size and a place for two
     * of them.
     *
     * Nothing is fetched here. The reading is whatever the app last
     * agreed on with the three services it asks; on a phone that has
     * never had the weather switched on there is nothing to draw and it
     * says so, rather than showing a number it has not got.
     */
    fun weatherBitmap(context: Context, widthPx: Int, heightPx: Int, id: Int? = null): Bitmap {
        val theme = widgetTheme(context, id)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        DayNight.configure(context)
        val sky = WeatherStore.cached(context)
        val look = Weather.look(sky)
        val side = minOf(widthPx, heightPx).toFloat()

        val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = theme.numeral
        }
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = theme.face
        }
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = theme.rim
            strokeWidth = side * 0.012f
        }
        // Up and a little left of the middle, with the reading under it:
        // the token is the picture and the number is the caption, which is
        // the way round every weather widget ever made has had it.
        val now = Calendar.getInstance()
        val ofDay = now.get(Calendar.HOUR_OF_DAY) * 3_600_000L +
            now.get(Calendar.MINUTE) * 60_000L
        SkyGlyph.draw(
            canvas, widthPx / 2f, heightPx * 0.36f, side * 0.16f,
            lit, dark, rim, ofDay,
            weather = look,
            weatherSure = sky.answered > 1
        )

        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.numeral
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        val degrees = sky.temperatureC.value
        ink.textSize = side * 0.30f
        canvas.drawText(
            if (degrees == null) "--°" else "${Math.round(degrees)}°",
            widthPx / 2f, heightPx * 0.80f, ink
        )
        // And why, when there is no number.
        //
        // Two dashes and nothing else is a widget that looks broken, and
        // for the two reasons this can happen it is not broken at all: the
        // weather switch is off, or nothing has ever told this phone where
        // it is. Both are one tap away — the switch inside the app, the
        // fix from the button on this very widget — and neither is
        // guessable from a dash.
        if (degrees == null) {
            ink.textSize = side * 0.095f
            ink.alpha = 190
            canvas.drawText(
                context.getString(
                    when {
                        !WeatherStore.wanted(context) -> R.string.widget_weather_off
                        !DayNight.hasFix() -> R.string.widget_weather_nowhere
                        // On, located, and nothing agreed yet: it is on its
                        // way, or the three services were all down when it
                        // last looked.
                        else -> R.string.widget_weather_waiting
                    }
                ),
                widthPx / 2f, heightPx * 0.93f, ink
            )
            ink.alpha = 255
        }
        return bitmap
    }

    /** How big the launcher is actually showing this widget, in pixels. */
    fun widgetPixels(
        context: Context,
        manager: android.appwidget.AppWidgetManager,
        id: Int
    ): Pair<Int, Int> {
        val options = manager.getAppWidgetOptions(id)
        val density = context.resources.displayMetrics.density
        val wDp = options.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
            .takeIf { it > 0 } ?: DEFAULT_DIAL_DP
        val hDp = options.getInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            .takeIf { it > 0 } ?: DEFAULT_DIAL_DP
        // Capped, because every push crosses to the launcher whole.
        return (wDp.coerceIn(40, 400) * density).toInt() to
            (hDp.coerceIn(40, 400) * density).toInt()
    }

    /**
     * The dial's face, with everything printed on it.
     *
     * [faceAlpha] is how solid the flat colour of the face is, on its own.
     * Everything printed over it stays solid here and is faded once at the
     * end with the hands, so the numerals and the ticks keep the solidity
     * a transparency slider is not meant to take from them — see
     * [WidgetRenderer.marked].
     */
    fun dialBitmap(context: Context, sizePx: Int, faceAlpha: Int = 255, id: Int? = null): Bitmap {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val theme = themeOf(context, id)
        val preset = prefs.getString(Prefs.HOURS_PRESET, "12") ?: "12"
        val hoursOnDial = (
            if (preset == Prefs.HOURS_CUSTOM_VALUE) prefs.getInt(Prefs.HOURS_CUSTOM, 12)
            else preset.toIntOrNull() ?: 12
            ).coerceIn(2, 24)
        val numeralStyle = prefs.getString(Prefs.NUMERALS, Prefs.NUMERALS_ARABIC)
        val showDate = prefs.getBoolean(Prefs.SHOW_DATE, false)
        val dateFormat = prefs.getString(Prefs.DATE_FORMAT, Prefs.DATE_FORMAT_NUMBER)
        val (sides, vertexOffsetDeg) = shapeSpec(prefs)

        // The widget draws from its own entry point, so it configures the
        // day/night rule for itself rather than inheriting one. Up here
        // rather than inside the markers block: the sky glyph needs it too,
        // and it is drawn whether or not the marks are switched on.
        DayNight.configure(context)

        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = sizePx / 2f
        // Inset a little, to leave the ring of bitmap the alarm dots need.
        val r = sizePx / 2f * DIAL_FRACTION

        // Same boundary math as the in-app dial: the polygon's edge distance
        // varies with angle, and everything on the rim follows it.
        fun boundary(angleDeg: Float): Float {
            if (sides < 3) return r
            val half = 180f / sides
            var psi = (angleDeg - vertexOffsetDeg) % (2f * half)
            if (psi < 0f) psi += 2f * half
            val apothem = cos(Math.toRadians(half.toDouble())).toFloat()
            return r * apothem / cos(Math.toRadians((psi - half).toDouble())).toFloat()
        }
        val apothemR = if (sides < 3) r else r * cos(Math.PI / sides).toFloat()

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            // Solid. The face used to be baked at two-thirds alpha so the
            // wallpaper showed through, which was fine until there was a
            // slider called opacity: turned to a hundred per cent the
            // widget was still a third transparent, because the two were
            // multiplied and only one of them was the user's. The whole
            // picture is faded once, at the end, by the amount asked for —
            // see [faded]. What is fadeable *here* is the flat colour of
            // the face and nothing else: a widget settling into a
            // wallpaper should lose its background, not its numerals.
            color = theme.face or (0xFF shl 24)
            alpha = faceAlpha.coerceIn(0, 255)
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        stroke.color = theme.rim
        stroke.strokeWidth = r * 0.02f
        if (sides < 3) {
            canvas.drawCircle(c, c, r, fill)
            canvas.drawCircle(c, c, r, stroke)
        } else {
            val path = android.graphics.Path()
            for (k in 0 until sides) {
                val a = Math.toRadians((vertexOffsetDeg + k * 360.0 / sides))
                val px = c + sin(a).toFloat() * r
                val py = c - cos(a).toFloat() * r
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            canvas.drawPath(path, fill)
            canvas.drawPath(path, stroke)
        }

        // The same two rings the dial draws, and the same rule about which
        // hours are on them — see [ChapterRing]. The geometry is written
        // out again here because a widget is a bitmap rather than a view;
        // the decision is not, because that is what stopped following the
        // setting.
        val marks = ChapterRing.marksFrom(prefs)
        val minuteMarks = ChapterRing.minuteMarksFrom(prefs)
        val marked = ChapterRing.markedHours(hoursOnDial, marks)
        if (minuteMarks) {
            for (i in 0 until 60) {
                val deg = i / 60f * 360f
                val b = boundary(deg)
                val angle = Math.toRadians(deg.toDouble())
                val isMajor = hoursOnDial == 12 && i % 5 == 0 && (i / 5) in marked
                stroke.color = if (isMajor) theme.tick else theme.minorTick
                stroke.strokeWidth = if (isMajor) r * 0.018f else r * 0.008f
                val outerLen = if (isMajor) r * 0.08f else r * 0.045f
                val sx = sin(angle).toFloat()
                val cyy = cos(angle).toFloat()
                canvas.drawLine(
                    c + sx * (b * 0.97f - outerLen), c - cyy * (b * 0.97f - outerLen),
                    c + sx * b * 0.97f, c - cyy * b * 0.97f,
                    stroke
                )
            }
        }
        if (!(minuteMarks && hoursOnDial == 12)) {
            stroke.color = theme.tick
            stroke.strokeWidth = r * 0.018f
            for (i in marked) {
                val deg = i.toFloat() / hoursOnDial * 360f
                val b = boundary(deg)
                val angle = Math.toRadians(deg.toDouble())
                val sx = sin(angle).toFloat()
                val cyy = cos(angle).toFloat()
                // On the chapter ring when it is empty, and inside it when
                // the minute ticks have it — where the numerals are not.
                val outer = if (minuteMarks) b * 0.87f else b * 0.97f
                val len = if (minuteMarks) b * 0.07f else r * 0.08f
                canvas.drawLine(
                    c + sx * (outer - len), c - cyy * (outer - len),
                    c + sx * outer, c - cyy * outer,
                    stroke
                )
            }
        }

        if (numeralStyle != Prefs.NUMERALS_NONE) {
            val selected = prefs.getStringSet(Prefs.SELECTED_HOURS, emptySet()).orEmpty()
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.numeral
                textAlign = Paint.Align.CENTER
                textSize = if (hoursOnDial > 12) r * 0.11f else r * 0.16f
            }
            val radiusFactor = if (hoursOnDial == 12) 0.76f else 0.68f
            for (hour in ChapterRing.numeralHours(hoursOnDial, marks)) {
                val deg = hour.toFloat() / hoursOnDial * 360f
                val radius = boundary(deg) * radiusFactor
                val angle = Math.toRadians(deg.toDouble())
                val x = c + sin(angle).toFloat() * radius
                val y = c - cos(angle).toFloat() * radius
                val label = if (numeralStyle == Prefs.NUMERALS_ROMAN) Roman.of(hour) else hour.toString()
                // Hours the user highlighted in the app glow here too.
                text.color = if (selected.contains(hour.toString())) {
                    theme.secondHand
                } else {
                    theme.numeral
                }
                canvas.drawText(label, x, y - (text.ascent() + text.descent()) / 2f, text)
            }
        }

        // Enabled alarms as dots just outside the rim, and calendar events
        // as Sectograph wedges — the same language as the in-app dial.
        if (prefs.getBoolean(Prefs.ALARM_MARKERS, true)) {
            val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = theme.decimal
                alpha = 230
            }
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
            }
            // Repeats included, and asked of occursOn rather than compared
            // by hand — the widget's dial and the app's have to agree, and
            // for repeating reminders they did not.
            val today = Calendar.getInstance()
            val ty = today.get(Calendar.YEAR)
            val tm = today.get(Calendar.MONTH) + 1
            val td = today.get(Calendar.DAY_OF_MONTH)
            val reminders = ReminderStore.all(context).filter { it.occursOn(ty, tm, td) }
            // An alarm with a duration is an event too, and reads as a
            // wedge — on this dial as on the app's. The widget was drawing
            // the calendar's wedges and silently dropping the alarms', so a
            // three-hour block set as an alarm was on one face and not the
            // other.
            val alarmWedges = AlarmStore.all(context)
                .filter { it.durationMinutes > 0 }
                .flatMap { alarm ->
                    AlarmScheduler.hoursOn(alarm, today.timeInMillis).map { (h, m) ->
                        DialArc(
                            (h + m / 60f) % hoursOnDial / hoursOnDial * 360f,
                            alarm.durationMinutes / 60f / hoursOnDial * 360f,
                            DayNight.isDarkAt(h, m)
                        )
                    }
                }
            val reminderWedges = reminders
                .filter { it.durationMinutes > 0 }
                .map {
                    DialArc(
                        (it.hour + it.minute / 60f) % hoursOnDial / hoursOnDial * 360f,
                        it.durationMinutes / 60f / hoursOnDial * 360f,
                        DayNight.isDarkAt(it.hour, it.minute),
                        fromCalendar = true
                    )
                }
            for ((startDeg, sweepDeg, wedgePm, wedgeDated) in alarmWedges + reminderWedges) {
                markerPaint.color = DayNight.markColor(theme, wedgePm)
                markerPaint.alpha = 230
                val path = android.graphics.Path()
                val steps = kotlin.math.max(2, (sweepDeg / 3f).toInt())
                for (i in 0..steps) {
                    val a = Math.toRadians((startDeg + sweepDeg * i / steps).toDouble())
                    val b = boundary((startDeg + sweepDeg * i / steps)) * 0.885f
                    val px = c + sin(a).toFloat() * b
                    val py = c - cos(a).toFloat() * b
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                for (i in steps downTo 0) {
                    val a = Math.toRadians((startDeg + sweepDeg * i / steps).toDouble())
                    val b = boundary((startDeg + sweepDeg * i / steps)) * 0.965f
                    path.lineTo(c + sin(a).toFloat() * b, c - cos(a).toFloat() * b)
                }
                path.close()
                canvas.drawPath(path, markerPaint)
                // The ring that says "today only" belongs to the calendar's
                // wedges and not to the alarms' — the widget's dial and the
                // app's have to say the same thing.
                if (wedgeDated) {
                    ringPaint.color = ClockThemes.contrastInk(theme)
                    ringPaint.strokeWidth = r * 0.008f
                    canvas.drawPath(path, ringPaint)
                }
            }
            // Every time an alarm rings at, not just the first, and none for
            // the ones drawn as wedges — which is what the app's own dial
            // does. The widget was showing one dot for a concept that happens
            // four times a day, and a dot as well as a wedge for the rest.
            val dots = AlarmStore.all(context)
                .filter { it.durationMinutes <= 0 }
                .flatMap { alarm -> AlarmScheduler.hoursOn(alarm, today.timeInMillis) }
                .map { (h, m) ->
                    DialMark(
                        (h + m / 60f) % hoursOnDial / hoursOnDial * 360f,
                        DayNight.isDarkAt(h, m)
                    )
                } + reminders.filter { it.durationMinutes <= 0 }.map {
                DialMark(
                    (it.hour + it.minute / 60f) % hoursOnDial / hoursOnDial * 360f,
                    DayNight.isDarkAt(it.hour, it.minute),
                    fromCalendar = true
                )
            }
            for ((deg, dotPm, dotFromCalendar) in dots) {
                markerPaint.color = DayNight.markColor(theme, dotPm)
                markerPaint.alpha = 230
                val a = Math.toRadians(deg.toDouble())
                val b = boundary(deg) * 1.02f
                val dx = c + sin(a).toFloat() * b
                val dy = c - cos(a).toFloat() * b
                canvas.drawCircle(dx, dy, r * 0.022f, markerPaint)
                if (dotFromCalendar) {
                    ringPaint.color = ClockThemes.contrastInk(theme)
                    ringPaint.strokeWidth = r * 0.009f
                    canvas.drawCircle(dx, dy, r * 0.028f, ringPaint)
                }
            }
        }

        // The sky, in the same place and to the same rules as the app's own
        // dial: the widget is the face most people look at, and the whole
        // point of the complication is knowing whether it is light out
        // without going to a window.
        // The dial's own curve, lit from wherever the sun or the moon
        // actually is. The hands cannot have their shadows here — the
        // system rotates a fixed bitmap for each one, so a shadow drawn
        // into it would swing round with the hand instead of staying where
        // the light put it — but the dome does not depend on the time at
        // all, only on where the light is, and the widget already wakes
        // itself when the sky changes. See [DialDome].
        if (prefs.getBoolean(Prefs.HAND_SHADOWS, false)) {
            val lat = if (DayNight.hasFix()) DayNight.latitudeNow() else HandShadow.NO_FIX_LATITUDE
            val lon = if (DayNight.hasFix()) {
                DayNight.longitudeNow()
            } else {
                HandShadow.longitudeFromZone(
                    java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis())
                )
            }
            HandShadow.lightAt(lat, lon, System.currentTimeMillis())?.let { light ->
                DialDome.draw(
                    canvas, c, c, r,
                    HandShadow.domeStrength(light) * light.brightness,
                    light.azimuthDeg.toFloat(),
                    tint = if (light.moon) HandShadow.MOON_SHEEN else 0xFFFFFF,
                    sides = sides,
                    cornerDeg = vertexOffsetDeg
                )
            }
        }

        // On the same terms as the dial in the app: for the moon
        // complication, and for the weather, which is drawn round it.
        if (DialSettings.skyTokenWanted(prefs)) {
            val now = Calendar.getInstance()
            val timeOfDay = now.get(Calendar.HOUR_OF_DAY) * 3_600_000L +
                now.get(Calendar.MINUTE) * 60_000L
            // The same sky token as the app's, weather and all. Read out of
            // the cache and never fetched: a widget renders in whatever
            // process the launcher feels like waking, and a clock face that
            // opens a socket to draw itself is a clock face that sometimes
            // does not draw. The app refreshes it; this shows whatever the
            // app last agreed on — see [WeatherStore].
            val outside = WeatherStore.cached(context)
            SkyGlyph.draw(
                canvas, c, c + apothemR * 0.45f, r * 0.07f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.numeral },
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.minorTick },
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = theme.minorTick
                    style = Paint.Style.STROKE
                    strokeWidth = r * 0.008f
                },
                timeOfDay,
                withPhase = DialSettings.moonPhaseWanted(prefs),
                weather = Weather.look(outside),
                weatherSure = outside.cloudPercent.trust != Weather.Trust.LONE
            )
        }

        if (showDate) {
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.numeral
                alpha = 210
                textAlign = Paint.Align.CENTER
                textSize = r * 0.085f
            }
            val now = Calendar.getInstance()
            val label = when (dateFormat) {
                Prefs.DATE_FORMAT_TEXT ->
                    SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(Date())
                Prefs.DATE_FORMAT_ROMAN ->
                    Roman.of(now.get(Calendar.DAY_OF_MONTH)) + "·" +
                        Roman.of(now.get(Calendar.MONTH) + 1) + "·" +
                        Roman.of(now.get(Calendar.YEAR))
                else -> SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
            }
            canvas.drawText(
                label, c,
                c - apothemR * 0.42f - (text.ascent() + text.descent()) / 2f,
                text
            )
        }

        return bitmap
    }

    fun handBitmap(sizePx: Int, color: Int, lengthFrac: Float, tailFrac: Float, widthFrac: Float): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = sizePx / 2f
        val r = sizePx / 2f * 0.94f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            this.color = color
            strokeWidth = widthFrac * r * 2f
        }
        canvas.drawLine(c, c + tailFrac * r, c, c - lengthFrac * r, paint)
        return bitmap
    }

    /** Fully transparent bitmap, used to blank out the widget second hand. */
    fun emptyBitmap(): Bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.TRANSPARENT)
    }

    /**
     * How opaque the widget is drawn, out of 255, from a percentage.
     *
     * There is a floor, and it is not nought. A widget you can set to
     * invisible is a widget you then cannot find to set back — it is still
     * on the home screen, still taking a square of it, and the only way
     * out is to guess where it was and long-press the wallpaper. So the
     * bottom of the slider is faint rather than absent.
     */
    fun opacity(percent: Int): Int =
        (percent.coerceIn(MIN_OPACITY_PERCENT, 100) * 255 / 100)

    /** The faintest a widget may be made, as a percentage. */
    const val MIN_OPACITY_PERCENT = 15

    /**
     * The same picture, drawn through at [alpha] out of 255.
     *
     * One place rather than a parameter threaded through every bitmap this
     * file makes: the dial, three hands and whatever comes next all fade
     * together or the widget comes apart — a solid hand over a ghost of a
     * face is not a transparent clock, it is a broken one.
     */
    fun faded(source: Bitmap, alpha: Int): Bitmap {
        if (alpha >= 255) return source
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(
            source, 0f, 0f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.alpha = alpha.coerceIn(0, 255) }
        )
        return out
    }
}

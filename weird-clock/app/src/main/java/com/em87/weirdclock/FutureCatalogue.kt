package com.em87.weirdclock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import androidx.preference.Preference

/**
 * The works of the imagined future, all of them together — see [Future].
 *
 * "Obras del futuro: falta un catálogo que las reúna." The sky says of each
 * what it is and who imagined it, in a bubble that is gone in four seconds;
 * and that was all there was of thirteen things people have worked out in
 * earnest and published. Here is a page to each that has been told of, with
 * a picture of it out of the sky itself, what it would be, and where to read
 * it. The ones not come to yet are a dark disc and no name, since finding
 * them is what they are for — see [FutureLog].
 *
 * The years on it are the past's, of when each was published. Nothing here
 * says either when anything will be built.
 */
object FutureCatalogue {

    /** What a work would be, in a few lines. */
    fun aboutOf(stage: Future.Stage): Int = when (stage) {
        Future.Stage.ORBITAL_RING -> R.string.future_orbital_ring_about
        Future.Stage.LAGRANGE_HABITATS -> R.string.future_lagrange_about
        Future.Stage.VENUS_CLOUDS -> R.string.future_venus_clouds_about
        Future.Stage.MARS_WARMING -> R.string.future_mars_about
        Future.Stage.OUTER_MINING -> R.string.future_outer_mining_about
        Future.Stage.BELT_HABITATS -> R.string.future_belt_about
        Future.Stage.VENUS_SUNSHADE -> R.string.future_venus_shade_about
        Future.Stage.MERCURY_TO_SWARM -> R.string.future_swarm_about
        Future.Stage.EARTH_MOVED -> R.string.future_earth_moved_about
        Future.Stage.STAR_LIFTING -> R.string.future_star_lifting_about
        Future.Stage.SHKADOV_MIRROR -> R.string.future_shkadov_about
        Future.Stage.CAPLAN_ENGINE -> R.string.future_caplan_about
        Future.Stage.MATRIOSHKA -> R.string.future_matrioshka_about
    }

    /** And where it was published: the same in every language. */
    fun sourceOf(stage: Future.Stage): Int = when (stage) {
        Future.Stage.ORBITAL_RING -> R.string.future_orbital_ring_source
        Future.Stage.LAGRANGE_HABITATS -> R.string.future_lagrange_source
        Future.Stage.VENUS_CLOUDS -> R.string.future_venus_clouds_source
        Future.Stage.MARS_WARMING -> R.string.future_mars_source
        Future.Stage.OUTER_MINING -> R.string.future_outer_mining_source
        Future.Stage.BELT_HABITATS -> R.string.future_belt_source
        Future.Stage.VENUS_SUNSHADE -> R.string.future_venus_shade_source
        Future.Stage.MERCURY_TO_SWARM -> R.string.future_swarm_source
        Future.Stage.EARTH_MOVED -> R.string.future_earth_moved_source
        Future.Stage.STAR_LIFTING -> R.string.future_star_lifting_source
        Future.Stage.SHKADOV_MIRROR -> R.string.future_shkadov_source
        Future.Stage.CAPLAN_ENGINE -> R.string.future_caplan_source
        Future.Stage.MATRIOSHKA -> R.string.future_matrioshka_source
    }

    /** How much of the sky a work's picture is of, from its middle to its edge, as a share of the dial. */
    private fun reachOf(stage: Future.Stage): Float = when (stage) {
        Future.Stage.VENUS_CLOUDS, Future.Stage.MARS_WARMING -> 0.045f
        Future.Stage.VENUS_SUNSHADE -> 0.075f
        Future.Stage.ORBITAL_RING, Future.Stage.LAGRANGE_HABITATS, Future.Stage.EARTH_MOVED -> 0.085f
        // From Mars's ring to Jupiter's, with some of the belt between them.
        Future.Stage.BELT_HABITATS -> 0.14f
        Future.Stage.OUTER_MINING -> 0.10f
        Future.Stage.STAR_LIFTING -> 0.13f
        Future.Stage.MERCURY_TO_SWARM, Future.Stage.SHKADOV_MIRROR -> 0.22f
        Future.Stage.CAPLAN_ENGINE -> 0.27f
        Future.Stage.MATRIOSHKA -> 0.50f
    }

    /** What a picture of a work is of: the sky at an instant, and where in the picture its middle is and how far its edge. */
    internal class Frame(val atMs: Long, val cx: Float, val cy: Float, val r: Float)

    /** That of [stage], [size] pixels across: with it built and nothing after it begun, and it in the middle. */
    internal fun frameOf(stage: Future.Stage, size: Int): Frame {
        val at = Future.endOfStretchMs(stage.ordinal + 1)
        val half = size / 2f
        val r = half / reachOf(stage)
        val spots = OrreryDial.futureSpots(0f, 0f, r, at, Orrery.longitude(Orrery.Body.MOON, at), 1f)
        fun on(what: Future.Stage) = spots.first { it.stage == what }.let { it.x to it.y }
        val (x, y) = when (stage) {
            // These are round the Sun, all of the way or facing it.
            Future.Stage.MERCURY_TO_SWARM, Future.Stage.STAR_LIFTING, Future.Stage.SHKADOV_MIRROR, Future.Stage.MATRIOSHKA -> 0f to 0f
            // Some of the way along its jet, for the whole of it to be in, and the Sun it pulls.
            Future.Stage.CAPLAN_ENGINE -> on(stage).let { it.first * 1.45f to it.second * 1.45f }
            // Either side of the Moon, and so of the Earth.
            Future.Stage.LAGRANGE_HABITATS -> on(Future.Stage.ORBITAL_RING)
            else -> on(stage)
        }
        return Frame(at, half - x, half - y, r)
    }

    /**
     * A work as it stands in the sky once it is built, in a disc [size]
     * pixels across; or the disc with nothing told in it, for one not [seen].
     */
    fun picture(stage: Future.Stage, size: Int, seen: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val half = size / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ClockThemes.SKY.face }
        val disc = android.graphics.Path().apply { addCircle(half, half, half, android.graphics.Path.Direction.CW) }
        canvas.drawPath(disc, paint)
        paint.color = ClockThemes.SKY.numeral
        if (!seen) {
            paint.alpha = 110
            paint.textSize = size * 0.42f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("?", half, half - (paint.ascent() + paint.descent()) / 2f, paint)
            return bitmap
        }
        val frame = frameOf(stage, size)
        canvas.clipPath(disc)
        if (stage == Future.Stage.EARTH_MOVED) {
            // Where it was, or there would be nothing to see: the Earth, going round the Sun.
            paint.alpha = 150
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = size * 0.012f
            paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(size * 0.04f, size * 0.04f), 0f)
            canvas.drawCircle(frame.cx, frame.cy, frame.r * Orrery.ringFraction(Orrery.Body.EARTH), paint)
        }
        OrreryDial.draw(
            canvas, frame.cx, frame.cy, frame.r, ClockThemes.SKY, frame.atMs, 1f,
            Orrery.longitude(Orrery.Body.MOON, frame.atMs), comets = false, future = true
        )
        return bitmap
    }

    /** How many of the thirteen have been told of, as the row that opens the page says it and its first line does. */
    fun told(context: Context): String {
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
        return context.getString(R.string.future_works_told, Future.COUNT - Integer.bitCount(FutureLog.unseen(prefs)), Future.COUNT)
    }
}

/** The page itself: a row to a work, in the order the sky fills with them. */
class FutureCatalogueFragment : SettingsActivity.Screen() {

    override fun titleRes(): Int = R.string.future_works_title

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)
        val unseen = FutureLog.unseen(androidx.preference.PreferenceManager.getDefaultSharedPreferences(context))
        fun row(fill: Preference.() -> Unit) = screen.addPreference(
            Preference(context).apply {
                isSelectable = false
                isPersistent = false
                fill()
            }
        )
        row {
            isIconSpaceReserved = false
            summary = getString(R.string.future_works_page, FutureCatalogue.told(context))
        }
        val size = (PICTURE_DP * resources.displayMetrics.density).toInt()
        for (stage in Future.Stage.entries) row {
            val seen = unseen and (1 shl stage.ordinal) == 0
            layoutResource = R.layout.preference_work
            key = stage.name
            icon = BitmapDrawable(resources, FutureCatalogue.picture(stage, size, seen))
            if (seen) {
                val (name, whose) = getString(FutureDial.creditOf(stage)).split('\n')
                title = name
                // Whose it is under its name, as the sky has it; what it would be; and in a smaller hand where that is written.
                val source = getString(FutureCatalogue.sourceOf(stage))
                summary = SpannableStringBuilder()
                    .append(whose.replaceFirstChar { it.uppercase() }).append(".\n")
                    .append(getString(FutureCatalogue.aboutOf(stage))).append('\n')
                    .append(source).apply {
                        setSpan(RelativeSizeSpan(0.86f), length - source.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(StyleSpan(Typeface.ITALIC), length - source.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
            } else {
                title = getString(R.string.future_works_unseen)
            }
        }
        preferenceScreen = screen
    }

    private companion object {
        /** How wide a work's picture is. */
        const val PICTURE_DP = 88
    }
}

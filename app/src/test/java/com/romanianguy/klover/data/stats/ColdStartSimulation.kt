package com.romanianguy.klover.data.stats

import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

// not a pass/fail test: plays made-up readers through the pace code from their very first page and prints how far off
// "time left" is after 1, 2, 3, 5, 8 and 12 pages, and again once the app knows the reader well. The people are made up
// (their speeds, how much they vary), so read the table for which way a change moves things, not for exact numbers
class ColdStartSimulation {
    // what the app knows about the reader before the page is opened
    enum class History { None, SameKind, OtherKind }

    private class Setup(
        val history: History,
        // how much people differ from the app's default, as a spread of the log of their speed
        val peopleSpread: Float = 0.4f,
        // how closely one person's speed in one kind follows their speed in another (0 = not at all, 1 = exactly)
        val kindCorrelation: Float = 0.5f,
        // how much one sitting differs from the same person's usual
        val sittingSpread: Float = 0.2f,
        val pageSpread: Float = 0.45f,
        val pauseChance: Float = 0.03f,
        val pages: Int = 30,
    )

    private fun gauss(rnd: Random): Float {
        val u1 = rnd.nextFloat().coerceAtLeast(1e-6f)
        val u2 = rnd.nextFloat()
        return (sqrt(-2.0 * ln(u1.toDouble())) * kotlin.math.cos(2 * Math.PI * u2)).toFloat()
    }

    private fun pageTimes(mean: Float, setup: Setup, rnd: Random): List<Float> = List(setup.pages) {
        var t = mean * exp((gauss(rnd) * setup.pageSpread).toDouble()).toFloat()
        if (rnd.nextFloat() < setup.pauseChance) t += 40f + rnd.nextFloat() * 140f
        t.coerceIn(2.5f, 175f)
    }

    // the app's estimate, with the smoother in the loop the way the reader runs it: once when the page count changes and
    // again when the learned pace has changed
    private class Outcome(val raw: List<Float>, val shown: List<Float>, val jitter: Float)

    private interface Smooth {
        fun next(unitsLeft: Float, target: Float): Float
    }

    private fun current(): Smooth = LeftSmoother().let { s -> object : Smooth { override fun next(unitsLeft: Float, target: Float) = s.next(unitsLeft, target) } }

    // the same smoother, free to follow the estimate faster for its first few updates
    private fun early(first: Float, fade: Float): Smooth = object : Smooth {
        private var shown = 0f
        private var units = 0f
        private var updates = 0
        override fun next(unitsLeft: Float, target: Float): Float {
            if (updates == 0 || shown <= 0f || units <= 0f || unitsLeft <= 0f) {
                updates = 1
                shown = target
                units = unitsLeft
                return shown
            }
            val step = maxOf(0.05f, first * Math.pow(fade.toDouble(), (updates - 1).toDouble()).toFloat())
            updates++
            val expected = shown * (unitsLeft / units)
            val ratio = if (expected > 0f) target / expected else 1f
            val change = abs(ratio - 1f)
            val applied = when {
                change < 0.06f -> 1f
                change >= 0.35f -> ratio
                else -> ratio.coerceIn(1f - step, 1f + step)
            }
            shown = expected * applied
            units = unitsLeft
            return shown
        }
    }

    private fun play(
        kind: PaceKind,
        setup: Setup,
        rnd: Random,
        estimate: (Map<String, PaceSample>, PaceSample?, PaceKind) -> Float,
        smoothing: () -> Smooth = ::current,
    ): Outcome {
        val person = gauss(rnd) * setup.peopleSpread
        val otherPerson = setup.kindCorrelation * person + sqrt(1f - setup.kindCorrelation * setup.kindCorrelation) * gauss(rnd) * setup.peopleSpread
        val usual = kind.defaultSecondsPerUnit * exp(person.toDouble()).toFloat()
        val sitting = usual * exp((gauss(rnd) * setup.sittingSpread).toDouble()).toFloat()

        var all: Map<String, PaceSample> = emptyMap()
        when (setup.history) {
            History.None -> Unit
            History.SameKind -> repeat(30) {
                val sample = addPace(kind, all[kind.key], usual * exp((gauss(rnd) * 0.3f).toDouble()).toFloat() * 4f, 4f)
                if (sample != null) all = all + (kind.key to sample)
            }
            History.OtherKind -> {
                val other = if (kind == PaceKind.Text) PaceKind.Pages else PaceKind.Text
                val otherUsual = other.defaultSecondsPerUnit * exp(otherPerson.toDouble()).toFloat()
                repeat(30) {
                    val units = if (other == PaceKind.Text) 400f else 4f
                    val sample = addPace(other, all[other.key], otherUsual * exp((gauss(rnd) * 0.3f).toDouble()).toFloat() * units, units)
                    if (sample != null) all = all + (other.key to sample)
                }
            }
        }

        val times = pageTimes(sitting, setup, rnd)
        var session: PaceSample? = null
        val smoother = smoothing()
        val raw = ArrayList<Float>()
        val shown = ArrayList<Float>()
        var wobble = 0f
        var wobbles = 0
        var lastShown = 0f
        var lastLeft = 0f
        // before the first page is read
        for (page in 0 until setup.pages) {
            val left = setup.pages - page - 0.5f
            val before = estimate(all, session, kind) * left
            smoother.next(left, before)
            if (page > 0) {
                // the page just finished taught the app something
                session = addPace(kind, session, times[page - 1], 1f)
                val sample = addPace(kind, all[kind.key], times[page - 1], 1f)
                if (sample != null) all = all + (kind.key to sample)
            }
            val after = estimate(all, session, kind) * left
            val smooth = smoother.next(left, after)
            val actual = times.drop(page).sum() - times[page] * 0.5f
            raw += abs(after - actual) / actual
            shown += abs(smooth - actual) / actual
            if (page in 1..6 && lastShown > 0f) {
                wobble += abs(smooth - lastShown * (left / lastLeft)) / smooth
                wobbles++
            }
            lastShown = smooth
            lastLeft = left
        }
        return Outcome(raw, shown, if (wobbles > 0) wobble / wobbles else 0f)
    }

    private val baseline: (Map<String, PaceSample>, PaceSample?, PaceKind) -> Float = { all, session, kind ->
        estimatePace(kind, all[kind.key], null, session)
    }

    // --- candidates ---

    private fun priorUnits(kind: PaceKind) = if (kind == PaceKind.Text || kind == PaceKind.Novel) 4_500f else 3f

    // the default counts as a few pages of evidence that fade as the reader's own readings pile up
    private fun fading(kind: PaceKind, sample: PaceSample?, prior: Float, strength: Float): Float {
        if (sample == null || sample.units <= 0f || sample.count <= 0) return prior
        val k = priorUnits(kind) * strength * Math.pow(0.5, sample.count / 6.0).toFloat()
        val w = sample.units / (sample.units + k)
        return prior * (1 - w) + effectivePace(sample) * w
    }

    // the speed the reader showed in other kinds, as a nudge to the default (shrunk, since speeds only partly carry over)
    private fun crossKindPrior(all: Map<String, PaceSample>, kind: PaceKind, exponent: Float): Float {
        var logSum = 0f
        var weight = 0f
        for (other in PaceKind.entries) {
            if (other == kind) continue
            val s = all[other.key] ?: continue
            if (s.count < 3 || s.units <= 0f) continue
            val w = minOf(s.count, 10).toFloat()
            logSum += ln(effectivePace(s) / other.defaultSecondsPerUnit) * w
            weight += w
        }
        if (weight == 0f) return kind.defaultSecondsPerUnit
        val factor = exp((logSum / weight * exponent).toDouble()).toFloat().coerceIn(0.6f, 1.6f)
        return kind.defaultSecondsPerUnit * factor
    }

    private fun sessionBlend(usual: Float, session: PaceSample?): Float {
        if (session == null || session.units <= 0f || session.count <= 0) return usual
        val weight = minOf(0.85f, 0.85f * session.count / 3f)
        return usual * (1 - weight) + effectivePace(session) * weight
    }

    private fun fadingEstimate(strength: Float, crossExponent: Float = 0f): (Map<String, PaceSample>, PaceSample?, PaceKind) -> Float = { all, session, kind ->
        val prior = if (crossExponent > 0f) crossKindPrior(all, kind, crossExponent) else kind.defaultSecondsPerUnit
        sessionBlend(fading(kind, all[kind.key], prior, strength), session)
    }

    private fun median(values: List<Float>): Float = values.sorted()[values.size / 2]

    private fun table(
        kind: PaceKind,
        setup: Setup,
        estimate: (Map<String, PaceSample>, PaceSample?, PaceKind) -> Float,
        runs: Int = 600,
        smoothing: () -> Smooth = ::current,
    ): String {
        val rnd = Random(11)
        val outcomes = List(runs) { play(kind, setup, rnd, estimate, smoothing) }
        val at = listOf(0, 1, 2, 4, 7, 11, 20)
        fun row(label: String, pick: (Outcome) -> List<Float>) = "%-9s".format(label) + at.joinToString("") { "%7.0f%%".format(median(outcomes.map { o -> pick(o)[it] }) * 100) }
        return row("raw", Outcome::raw) + "\n" + row("shown", Outcome::shown) + "   wobble %.1f%%".format(median(outcomes.map { it.jitter }) * 100)
    }

    @Test
    fun printColdStart() {
        val out = StringBuilder("\nCOLD START (median error of the time left; columns are the page the reader is on: 1 2 3 5 8 12 21 of 30)\n")
        out.append("%-34s%-9s".format("", "") + listOf(1, 2, 3, 5, 8, 12, 21).joinToString("") { "%8d".format(it) } + "\n")
        for ((name, setup) in listOf(
            "new reader, no history" to Setup(History.None),
            "knows the kind well" to Setup(History.SameKind),
            "knows only another kind" to Setup(History.OtherKind),
            "new reader, people differ a lot" to Setup(History.None, peopleSpread = 0.6f),
            "other kind, speeds unrelated" to Setup(History.OtherKind, kindCorrelation = 0f),
            "other kind, speeds very alike" to Setup(History.OtherKind, kindCorrelation = 0.85f),
        )) {
            out.append("$name\n")
            out.append("  smoother as it is\n").append(table(PaceKind.Pages, setup, baseline)).append("\n")
            for ((label, smoothing) in listOf<Pair<String, () -> Smooth>>(
                "early step 0.20, fading 0.7" to { early(0.20f, 0.7f) },
                "early step 0.25, fading 0.6" to { early(0.25f, 0.6f) },
                "early step 0.35, fading 0.5" to { early(0.35f, 0.5f) },
            )) out.append("  $label\n").append(table(PaceKind.Pages, setup, baseline, smoothing = smoothing)).append("\n")
        }
        println(out)
    }
}

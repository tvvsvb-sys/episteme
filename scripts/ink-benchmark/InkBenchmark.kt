package com.aryan.reader.inkbenchmark

import com.aryan.reader.shared.pdf.PdfInkTool
import com.aryan.reader.shared.pdf.PdfPagePoint
import com.aryan.reader.shared.pdf.SharedPdfInkContours
import com.aryan.reader.shared.pdf.SharedPdfInkSmoother
import com.aryan.reader.shared.pdf.SharedPdfLegacyInkAnnotation
import com.aryan.reader.shared.pdf.SharedPdfLegacyInkCodec
import com.aryan.reader.shared.pdf.SharedPdfPenStroke
import com.aryan.reader.shared.pdf.SharedPdfPressureSensitivity
import com.aryan.reader.shared.pdf.sharedPdfPressureResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import java.lang.management.ManagementFactory
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.tan

private class Family(val name: String, val grid: List<DoubleArray>, val make: (DoubleArray) -> Candidate)

private fun grid(vararg axes: List<Double>): List<DoubleArray> =
    axes.fold(listOf(doubleArrayOf())) { acc, axis -> acc.flatMap { a -> axis.map { a + it } } }

private val families = listOf(
    Family("One Euro", grid(listOf(.5, 2.0, 8.0, 24.0), listOf(.003, .03, .1, .3), listOf(1.0, 8.0, 30.0))) { InkFilters.oneEuro(it[0], it[1], it[2]) },
    Family("spring", grid(listOf(100.0, 250.0, 600.0, 1200.0), listOf(.4, .7, 1.0, 1.5))) { InkFilters.spring(it[0], it[1]) },
    Family("Kalman", grid((-7..1).map { 10.0.pow(it) })) { InkFilters.kalman(it[0]) },
)

/** Shrinking-step search from the best coarse point; steps are ratios, so no range edge can stop it. */
private fun refine(start: DoubleArray, score: (DoubleArray) -> Double): Pair<DoubleArray, Double> {
    var best = start
    var value = score(start)
    var step = 1.6
    while (step > 1.03) {
        var moved = false
        for (i in best.indices) for (factor in listOf(step, 1 / step)) {
            val next = best.copyOf().also { it[i] *= factor }
            val s = score(next)
            if (s > value + 1e-4) { best = next; value = s; moved = true }
        }
        if (!moved) step = 1 + (step - 1) / 2
    }
    return best to value
}

/** The code the app ships, run through the same scoring. */
private fun shipped() = Candidate("shipped", "shipped smoother") { t, x, y ->
    val page = 2000.0 // wide enough that the longest stroke is not cut off at the page edge
    val (fx, fy, _) = runShipped(t, x, y, null, page)
    Filtered(fx, fy)
}

private fun runShipped(t: DoubleArray, x: DoubleArray, y: DoubleArray, p: DoubleArray?, page: Double): Triple<DoubleArray, DoubleArray, DoubleArray> {
    val smoother = SharedPdfInkSmoother()
    val fx = DoubleArray(x.size); val fy = DoubleArray(x.size); val fp = DoubleArray(x.size)
    for (i in x.indices) {
        smoother.add((x[i] / page).toFloat(), (y[i] / page).toFloat(), t[i].toLong(), (p?.get(i) ?: 0.5).toFloat())
        for (age in 0 until smoother.revisedCount) {
            fx[i - age] = smoother.x(age) * page; fy[i - age] = smoother.y(age) * page; fp[i - age] = smoother.pressure(age).toDouble()
        }
    }
    return Triple(fx, fy, fp)
}

private fun onPressure(c: Candidate): (DoubleArray, DoubleArray) -> DoubleArray = { t, p ->
    val f = c.run(t, DoubleArray(p.size) { p[it] * 1000 }, DoubleArray(p.size))
    DoubleArray(p.size) { f.x[it] / 1000 }
}

/**
 * Pressure curves have no right answer in synthetic data. This proxy asks that typical writing
 * pressure lands mid-scale, uses a good part of the range, keeps room above it, and does not amplify noise.
 */
private fun responseScore(writing: List<Double>, f: (Double) -> Double): Double {
    val lo = writing[writing.size / 20]; val mid = writing[writing.size / 2]; val hi = writing[writing.size * 19 / 20]
    val slope = (0..20).maxOf { val u = lo + (hi - lo) * it / 20; (f(u + .005) - f(u - .005)) / .01 }
    return 100 / (1 + abs(f(mid) - .5) / .25 + max(0.0, .4 - (f(hi) - f(lo))) / .3 + max(0.0, .3 - (1 - f(hi))) / .3 + max(0.0, slope - 1) / 4)
}

private fun logistic(center: Double, steep: Double): (Double) -> Double {
    fun g(u: Double) = 1 / (1 + exp(-steep * (u - center)))
    return { u -> (g(u) - g(0.0)) / (g(1.0) - g(0.0)) }
}

/** `[{"pageWidthPx":..,"pageHeightPx":..,"points":[{"x":..,"y":..,"pressure":..,"tiltX":..,"tiltY":..,"t":..}]}]`; positions in px, tilt in degrees, t in ms. */
private fun loadRecorded(file: File): List<SampledStroke> =
    Json.parseToJsonElement(file.readText()).jsonArray.mapIndexed { n, element ->
        val stroke = element.jsonObject
        val points = stroke.getValue("points").jsonArray.map { it.jsonObject }
        fun JsonObject.num(key: String) = this[key]?.jsonPrimitive?.double ?: 0.0
        fun column(key: String) = DoubleArray(points.size) { points[it].num(key) }
        val t = column("t").let { raw -> DoubleArray(raw.size) { raw[it] - raw[0] } }
        val tilt = points.maxOf { atan(hypot(tan(Math.toRadians(it.num("tiltX"))), tan(Math.toRadians(it.num("tiltY"))))) }
        // Nobody knows the true path of a real stroke, so a much heavier offline fit stands in for it.
        val stand = InkFilters.centred(9, 45.0, 2).run(t, column("x"), column("y"))
        val pressure = onPressure(InkFilters.centred(9, 45.0, 2))(t, column("pressure"))
        println("recorded #$n: ${points.size} points, max tilt %.0f deg".format(Math.toDegrees(tilt)))
        SampledStroke(
            "recorded #$n", t, column("x"), column("y"), column("pressure"), stroke.num("pageWidthPx"),
            CleanStroke(t, stand.x, stand.y, pressure, emptyList()),
        )
    }

private fun Candidate.line(m: PositionMetrics) = "%-40s %6.2f  path %.3f  p95 %.3f  corner %.3f  wobble %.2f  settle %.3f  body lag %.1f ms"
    .format(label, m.score, m.pathMean, m.pathP95, m.corner, m.wobble, m.settle, m.bodyLagMs)

fun main(args: Array<String>) {
    val chart = args.firstOrNull { it.endsWith(".png") }?.let(::File)
    args.firstOrNull { it.endsWith(".json") }?.let { path ->
        val recorded = loadRecorded(File(path))
        println("Recorded strokes against a heavy offline fit (favours centred filters; use for tuning, not for proof)")
        val k = listOf(2, 3, 4, 5, 6).map { InkFilters.centred(it, 27.0, 2) }
        (listOf(InkFilters.none(), InkFilters.oneEuro(8.0, .3, 8.0), InkFilters.spring(700.0, .85), InkFilters.kalman(.01)) + k + shipped())
            .forEach { println(it.line(InkScore.position(recorded, it))) }
        return
    }
    println("SYNTHETIC strokes and JVM timings. Not S Pen data and not tablet timings.\n")
    val tune = InkBenchmarkData.build(holdout = false)
    fun score(c: Candidate) = InkScore.position(tune, c).score

    println("== Position filters, best of each family on the tuning set (${tune.size} strokes)")
    val best = mutableListOf(InkFilters.none(), (2..8).map(InkFilters::movingAverage).maxBy(::score))
    for (family in families) {
        val start = family.grid.maxBy { score(family.make(it)) }
        best += family.make(refine(start) { score(family.make(it)) }.first)
    }
    best += (2..12).flatMap { k -> listOf(.2, .3, .4, .5, .65, .9).map { InkFilters.adaptive(k, it) } }.maxBy(::score)
    best += (1..9).flatMap { k -> listOf(8.0, 14.0, 27.0, 60.0).map { InkFilters.centred(k, it, 1) } }.maxBy(::score)
    val centredFit = (2..9).flatMap { k -> listOf(9.0, 14.0, 18.0, 22.0, 27.0, 34.0, 45.0, 60.0, 120.0).map { InkFilters.centred(k, it, 2) } }.maxBy(::score)
    best += centredFit
    best.forEach { println(it.line(InkScore.position(tune, it))) }

    println("\n== Is the centred quadratic fit a real peak? rows k, columns window width in ms")
    val widths = listOf(9.0, 14.0, 20.0, 27.0, 36.0, 60.0, 120.0)
    println("k     " + widths.joinToString("") { "%8.0f".format(it) })
    val map = (2..9).associateWith { k -> widths.map { score(InkFilters.centred(k, it, 2)) } }
    map.forEach { (k, row) -> println("$k     " + row.joinToString("") { "%8.2f".format(it) }) }

    println("\n== Curves through the chosen samples")
    for (curve in Curve.entries) println("%-22s %.2f".format(curve, InkScore.position(tune, shipped(), curve).score) + if (curve == Curve.CUBIC_LEAST_SQUARES) "  (needs the whole stroke: redraws ink behind the pen, breaks the constant-work limit)" else "")

    println("\n== Pressure filters")
    val pressure = listOf(InkFilters.none(), InkFilters.movingAverage(2)) +
        families.map { f -> f.make(refine(f.grid.maxBy { InkScore.pressure(tune, onPressure(f.make(it))).score }) { InkScore.pressure(tune, onPressure(f.make(it))).score }.first) } +
        (3..8).map { InkFilters.centred(it, 27.0, 2) }
    for (c in pressure) InkScore.pressure(tune, onPressure(c)).let { println("%-40s %6.2f  tracking %.4f  roughness %.5f  lag %.1f ms".format(c.label, it.score, it.tracking, it.roughness, it.lagMs)) }

    println("\n== Pressure response (design proxy, see responseScore)")
    val writing = tune.filterNot { it.name.startsWith("ramp") || it.name.startsWith("dot") }.flatMap { it.p.drop(8).dropLast(10) }.sorted()
    println("linear %.2f".format(responseScore(writing) { it }))
    val gammas = (6..30).map { it * .05 }
    println("gamma  " + gammas.filter { it in .45..1.1 }.joinToString("  ") { g -> "%.2f:%.1f".format(g, responseScore(writing) { u -> u.pow(g) }) })
    val s = grid(listOf(.2, .3, .4, .5), listOf(2.0, 4.0, 6.0, 9.0)).maxBy { responseScore(writing, logistic(it[0], it[1])) }
        .let { start -> refine(start) { responseScore(writing, logistic(it[0], it[1])) } }
    println("S-curve center=%.2f steepness=%.1f %.2f".format(s.first[0], s.first[1], s.second))

    println("\n== Hold-out set (other shapes and seeds, used only here)")
    val hold = InkBenchmarkData.build(holdout = true)
    (best + shipped()).forEach { println(it.line(InkScore.position(hold, it))) }
    println("pressure: raw %.2f, shipped %.2f".format(
        InkScore.pressure(hold) { _, p -> p }.score,
        InkScore.pressure(hold) { t, p -> runShipped(t, DoubleArray(p.size), DoubleArray(p.size), p, 1.0).third }.score,
    ))
    performance()
    chart?.let { drawChart(it, tune, hold, best, map, widths, writing, gammas) }
}

private fun performance() {
    println("\n== Cost on this JVM (tablet will be slower)")
    val n = 5_000
    val x = FloatArray(n) { .1f + (it % 1500) * .0005f + .01f * kotlin.math.cos(it * .15f) }
    val y = FloatArray(n) { .2f + it / 1500 * .05f + .01f * kotlin.math.sin(it * .15f) }
    val smoother = SharedPdfInkSmoother()
    fun smooth() { smoother.reset(); for (i in 0 until n) smoother.add(x[i], y[i], i * 4L, .5f) }
    repeat(60) { smooth() }
    val bean = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    val before = bean.currentThreadAllocatedBytes
    val t0 = System.nanoTime()
    repeat(40) { smooth() }
    println("smoothing: %.0f ns per point, %.2f bytes allocated per point".format((System.nanoTime() - t0) / 40.0 / n, (bean.currentThreadAllocatedBytes - before) / 40.0 / n))

    println("outline, 4 new samples per frame: average microseconds and bytes per frame, by position in the stroke")
    for (tool in listOf(PdfInkTool.PEN, PdfInkTool.FOUNTAIN_PEN, PdfInkTool.CALLIGRAPHY_PEN, PdfInkTool.BRUSH, PdfInkTool.PENCIL, PdfInkTool.MARKER)) {
        val time = LongArray(5); val bytes = LongArray(5)
        val rounds = 60
        repeat(rounds * 2) { round ->
            val stroke = SharedPdfPenStroke(tool, .006f, true)
            val scratch = SharedPdfInkContours(); val tail = SharedPdfInkContours()
            for (frame in 1..n / 4) {
                val a = bean.currentThreadAllocatedBytes
                val s = System.nanoTime()
                for (i in stroke.rewindToSettled() until frame * 4) stroke.addPoint(x[i] * 2048, y[i] * 2048, i * 4L, .3f + .3f * (i % 100) / 100f, .4f)
                stroke.update(scratch, tail) {}
                if (round >= rounds) { val b = (frame - 1) * 4 * 5 / n; time[b] += System.nanoTime() - s; bytes[b] += bean.currentThreadAllocatedBytes - a }
            }
        }
        val frames = n / 4 / 5 * rounds
        println("%-16s ".format(tool) + time.indices.joinToString("  ") { "%6.1f us %5d B".format(time[it] / 1000.0 / frames, bytes[it] / frames) })
    }
    val points = List(1000) { PdfPagePoint(x[it], y[it], 1_760_000_000_000L + it * 4) }
    fun size(p: List<PdfPagePoint>) = SharedPdfLegacyInkCodec.encode(listOf(SharedPdfLegacyInkAnnotation("a", 0, colorArgb = -1, strokeWidth = .008f, points = p))).length / 1000.0
    val pressed = points.mapIndexed { i, p -> p.copy(pressure = (300 + i % 500) / 1000f) }
    println("stored bytes per point: before %.1f, with pressure %.1f, with pressure and tilt %.1f".format(size(points), size(pressed), size(pressed.map { it.copy(tilt = .52f) })))
}

// ---- Chart -----------------------------------------------------------------

private val INK = Color(0x22, 0x22, 0x22)
private val MUTED = Color(0x77, 0x77, 0x77)
private val BLUE = Color(0x1F, 0x5F, 0xBF)
private val GREY = Color(0xB8, 0xB8, 0xB4)

private fun drawChart(
    file: File, tune: List<SampledStroke>, hold: List<SampledStroke>, best: List<Candidate>, map: Map<Int, List<Double>>, widths: List<Double>,
    writing: List<Double>, gammas: List<Double>,
) {
    val image = BufferedImage(1600, 1290, BufferedImage.TYPE_INT_RGB)
    val g = image.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    g.color = Color(0xFD, 0xFC, 0xF8); g.fillRect(0, 0, image.width, image.height)
    fun text(s: String, x: Int, y: Int, size: Int = 14, color: Color = MUTED, bold: Boolean = false) {
        g.color = color; g.font = Font("SansSerif", if (bold) Font.BOLD else Font.PLAIN, size); g.drawString(s, x, y)
    }
    text("Choosing the pen smoothing (synthetic strokes, not S Pen recordings)", 40, 44, 24, INK, true)
    text("Score combines path error, corners, wobble and how much shown ink moves. Higher is better.", 40, 70, 15)

    fun plot(px: Int, title: String, note: String, lines: List<Triple<String, List<Pair<Double, Double>>, Color>>, mark: Pair<Double, Double>?, log: Boolean = false) {
        val left = px + 40; val top = 140; val w = 420; val h = 220
        fun sx(v: Double) = if (log) kotlin.math.ln(v) else v
        val xs = lines.flatMap { l -> l.second.map { sx(it.first) } }; val ys = lines.flatMap { l -> l.second.map { it.second } }
        val y0 = kotlin.math.floor(ys.min()); val y1 = kotlin.math.ceil(ys.max())
        fun mx(v: Double) = left + (sx(v) - xs.min()) / (xs.max() - xs.min()) * w
        fun my(v: Double) = top + h - (v - y0) / (y1 - y0) * h
        text(title, px, 108, 17, INK, true); text(note, px, 128, 13)
        for (k in 0..4) {
            val v = y0 + (y1 - y0) * k / 4
            g.color = Color(0xE6, 0xE4, 0xDE); g.stroke = BasicStroke(1f); g.drawLine(left, my(v).toInt(), left + w, my(v).toInt())
            text("%.0f".format(v), px, my(v).toInt() + 5, 12)
        }
        val ticks = lines.maxBy { it.second.size }.second.map { it.first }
        ticks.filterIndexed { i, _ -> ticks.size < 10 || i % 4 == 0 }.forEach { text(if (it < 3 && it % 1 != 0.0) "%.2f".format(it) else "%.0f".format(it), mx(it).toInt() - 6, top + h + 18, 12) }
        for ((name, points, color) in lines) {
            val path = Path2D.Double()
            points.forEachIndexed { i, (a, b) -> if (i == 0) path.moveTo(mx(a), my(b)) else path.lineTo(mx(a), my(b)) }
            g.color = color; g.stroke = BasicStroke(if (color == BLUE) 3f else 2f); g.draw(path)
            text(name, mx(points.last().first).toInt() + 6, my(points.last().second).toInt() + 4, 12, if (color == GREY) MUTED else color)
        }
        mark?.let { (a, b) -> g.color = BLUE; g.fillOval(mx(a).toInt() - 6, my(b).toInt() - 6, 12, 12) }
    }
    val chosen = widths.indexOf(27.0)
    plot(40, "Position: samples used on each side", "Dot: shipped, 4 samples and a 27 ms window", listOf(
        Triple("14 ms", map.map { it.key.toDouble() to it.value[widths.indexOf(14.0)] }, GREY),
        Triple("60 ms", map.map { it.key.toDouble() to it.value[widths.indexOf(60.0)] }, GREY),
        Triple("27 ms", map.map { it.key.toDouble() to it.value[chosen] }, BLUE),
    ), 4.0 to map.getValue(4)[chosen])
    val pk = (2..9).map { it.toDouble() to InkScore.pressure(tune, onPressure(InkFilters.centred(it, 27.0, 2))).score }
    plot(560, "Pressure: samples used on each side", "One window serves both; flat from 5 to 7", listOf(Triple("", pk, BLUE)), pk.first { it.first == 4.0 })
    val shippedExponent = kotlin.math.ln(sharedPdfPressureResponse(.5f, SharedPdfPressureSensitivity.NORMAL).toDouble()) / kotlin.math.ln(.5)
    val curve = gammas.filter { it in .3..1.3 }.map { it to responseScore(writing) { u -> u.pow(it) } }
    plot(1080, "Pressure response: exponent", "Dot: shipped. Design proxy, to be settled by hand", listOf(Triple("", curve, BLUE)), curve.minBy { abs(it.first - shippedExponent) })

    text("The same samples through each method, enlarged. Green is the true path. Number: score on held-out strokes.", 40, 440, 17, INK, true)
    val rows = listOf("small a" to 6.0, "corners" to 5.2, "slow line" to 9.0)
    val shown = listOf(best[0], best[1], best.first { it.family == "One Euro" }, best.first { it.family == "spring" }, best.first { it.family == "Kalman" }, shipped())
    shown.forEachIndexed { column, c ->
        val x = 40 + column * 258
        text((if (column == 5) "Shipped: centred fit" else if (column == 0) "No smoothing" else c.family.replaceFirstChar { it.uppercase() } + " (best)") + "  %.1f".format(InkScore.position(hold, c).score), x, 472, 15, if (column == 5) BLUE else INK, true)
        rows.forEachIndexed { r, (name, zoom) ->
            val s = tune.filter { it.name.startsWith(name) }.maxBy { it.x.size }
            val clean = requireNotNull(s.clean)
            val cell = g.create(x, 484 + r * 262, 246, 250) as Graphics2D
            cell.color = Color.WHITE; cell.fillRect(0, 0, 246, 250)
            // Centre on a corner when there is one, else on the middle of the stroke.
            val (cx, cy) = clean.corners.firstOrNull() ?: (clean.xAt(clean.t.last() / 2) to clean.yAt(clean.t.last() / 2))
            fun draw(xs: DoubleArray, ys: DoubleArray, color: Color, width: Float) {
                val path = Path2D.Double()
                xs.indices.forEach { i -> val a = 123 + (xs[i] - cx) * zoom; val b = 125 + (ys[i] - cy) * zoom; if (i == 0) path.moveTo(a, b) else path.lineTo(a, b) }
                cell.color = color; cell.stroke = BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND); cell.draw(path)
            }
            draw(clean.x, clean.y, Color(0x8F, 0xD1, 0xA8), 7f)
            val f = c.run(s.t, s.x, s.y)
            val (ix, iy) = InkCurves.flatten(Curve.CUBIC_LIMITED, f.x, f.y)
            draw(ix, iy, INK, 2f)
            cell.dispose()
        }
    }
    ImageIO.write(image, "png", file)
    println("\nchart: $file")
}

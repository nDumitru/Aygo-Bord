package ro.aygo.analize

import android.content.Context
import android.graphics.*
import android.view.View
import ro.aygo.date.Serie
import ro.aygo.obd.Pid
import java.util.Locale
import kotlin.math.sqrt

/** Grafic cu una sau mai multe serii; fiecare e scalata separat, cu minimul si maximul scrise in culoarea ei. */
class Grafic(c: Context) : View(c) {
    class Linie(val nume: String, val unitate: String, val t: LongArray, val v: DoubleArray)
    var gol = ""
    private var linii: List<Linie> = emptyList()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cale = Path()
    companion object { val CULORI = intArrayOf(0xFF38BDF8.toInt(), 0xFFF5A524.toInt(), 0xFF34D399.toInt(), 0xFFF472B6.toInt()) }

    fun arata(l: List<Linie>) { linii = l; invalidate() }

    override fun onDraw(c: Canvas) {
        val u = resources.displayMetrics.heightPixels.coerceAtMost(resources.displayMetrics.widthPixels) / 600f
        val sus = 8 * u + 22 * u * ((linii.size + 1) / 2); val jos = height - 24 * u; val st = 8 * u; val dr = width - 8 * u
        p.style = Paint.Style.STROKE; p.strokeWidth = u; p.color = 0xFF232C3A.toInt()
        for (i in 0..4) { val y = sus + (jos - sus) * i / 4; c.drawLine(st, y, dr, y, p) }
        p.textSize = 15 * u
        val t0 = linii.filter { it.t.isNotEmpty() }.minOfOrNull { it.t.first() }; val t1 = linii.filter { it.t.isNotEmpty() }.maxOfOrNull { it.t.last() }
        if (t0 == null || t1 == null || linii.all { l -> l.v.all { it.isNaN() } }) { p.style = Paint.Style.FILL; p.color = 0xFF8792A3.toInt(); p.textAlign = Paint.Align.CENTER; c.drawText(gol, width / 2f, height / 2f, p); return }
        val dt = maxOf(1L, t1 - t0)
        for ((i, l) in linii.withIndex()) {
            val bune = l.v.filter { !it.isNaN() }; val cul = CULORI[i % CULORI.size]
            var a = bune.minOrNull(); var b = bune.maxOrNull()
            p.style = Paint.Style.FILL; p.color = cul; p.textAlign = Paint.Align.LEFT
            val tx = st + (i % 2) * width / 2f; val ty = 18 * u + (i / 2) * 22 * u
            if (a == null || b == null) { c.drawText(l.nume + "  N/A", tx, ty, p); continue }
            c.drawText("${l.nume}  ${nr(a)} … ${nr(b)} ${l.unitate}", tx, ty, p)
            if (b - a < 1e-6) { a -= 1; b += 1 }
            cale.rewind(); var sus2 = true; var ultim = 0L
            for (k in l.t.indices) {
                val v = l.v[k]
                if (v.isNaN()) { sus2 = true; continue }
                if (l.t[k] - ultim > maxOf(15000L, dt / 60)) sus2 = true // o pauza in masuratori nu se uneste cu o linie
                val x = st + (dr - st) * (l.t[k] - t0) / dt; val y = jos - (jos - sus) * ((v - a) / (b - a)).toFloat()
                if (sus2) cale.moveTo(x, y) else cale.lineTo(x, y); sus2 = false; ultim = l.t[k]
            }
            p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * u; p.strokeJoin = Paint.Join.ROUND; c.drawPath(cale, p)
        }
        p.style = Paint.Style.FILL; p.color = 0xFF8792A3.toInt()
        for (i in 0..4) {
            p.textAlign = if (i == 0) Paint.Align.LEFT else if (i == 4) Paint.Align.RIGHT else Paint.Align.CENTER
            val s = dt * i / 4000; c.drawText("%d:%02d".format(s / 60, s % 60), st + (dr - st) * i / 4, height - 6 * u, p)
        }
    }
    private fun nr(v: Double) = String.format(Locale.ROOT, if (Math.abs(v) >= 100) "%.0f" else "%.1f", v)
}

/** Concluzii simple dintr-un drum. Fiecare apare numai daca exista destule masuratori. */
object Analiza {
    val COLOANE = listOf(Pid.RPM.name, Pid.SPEED.name, Pid.COOLANT.name, Pid.STFT.name, Pid.LTFT.name, "volt")
    class Rezultat(val ralanti: Pair<Double, Double>?, val incalzire: Long?, val corectie: Double?, val volt: Pair<Double, Double>?, val tmax: Double?) {
        val ralantiInstabil get() = ralanti != null && ralanti.second > 60
        val corectieRea get() = corectie != null && Math.abs(corectie) > 10
        val voltRau get() = volt != null && (volt.first < 12.8 || volt.second > 15.2)
        val preaCald get() = tmax != null && tmax >= 105
    }
    /** [s] are coloanele din [COLOANE], cate o valoare pe secunda. */
    fun drum(s: Serie): Rezultat {
        val (rpm, vit, apa, st, lt) = s.v; val volt = s.v[5]
        val cald = { i: Int -> apa[i] >= 75 }
        val r = s.t.indices.filter { rpm[it] in 400.0..1300.0 && vit[it] == 0.0 && cald(it) }.map { rpm[it] }
        val ral = if (r.size < 20) null else { val m = r.average(); m to sqrt(r.sumOf { (it - m) * (it - m) } / r.size) }
        val i0 = apa.indexOfFirst { !it.isNaN() }; val i1 = apa.indexOfFirst { it >= 80 }
        val inc = if (i0 >= 0 && i1 > i0 && apa[i0] < 50) (s.t[i1] - s.t[i0]) / 1000 else null
        val k = s.t.indices.filter { cald(it) && !st[it].isNaN() && !lt[it].isNaN() }.map { st[it] + lt[it] }
        val merge = s.t.indices.filter { rpm[it] > 1200 && !volt[it].isNaN() }.map { volt[it] }
        return Rezultat(ral, inc, if (k.size < 60) null else k.average(), if (merge.size < 30) null else merge.minOrNull()!! to merge.maxOrNull()!!, apa.filter { !it.isNaN() }.maxOrNull())
    }
}

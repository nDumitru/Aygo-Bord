package ro.aygo.dashboard

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import ro.aygo.obd.Consum
import ro.aygo.obd.Pid
import ro.radiovintage.Radio
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Cul {
    const val FOND = 0xFF0B0E14.toInt(); const val CARD = 0xFF141923.toInt(); const val MARG = 0xFF2A3342.toInt(); const val TEXT = 0xFFF1F5F9.toInt(); const val STINS = 0xFF8E9AAD.toInt()
    const val ALB = 0xFF38BDF8.toInt(); const val TURC = 0xFF5EEAD4.toInt(); const val VERDE = 0xFF34D399.toInt(); const val GALBEN = 0xFFF5A524.toInt(); const val ROSU = 0xFFF05252.toInt()
}
/** Toate marimile sunt pentru ecranul de 1024 x 600 si se scaleaza cu el. */
fun Context.u(x: Number): Float = x.toFloat() * resources.displayMetrics.let { minOf(it.heightPixels, it.widthPixels) } / 600f
fun Context.ui(x: Number): Int = u(x).toInt()
fun Context.numePid(n: String): String { val i = resources.getIdentifier("p_$n", "string", packageName); return if (i == 0) n else getString(i) }
fun unitate(n: String) = if (n == "volt") "V" else Pid.valueOf(n).unitate

fun fundal(c: Context, plin: Int, marg: Int = Cul.MARG, raza: Number = 10): GradientDrawable = GradientDrawable().apply { setColor(plin); cornerRadius = c.u(raza); setStroke(c.ui(1).coerceAtLeast(1), marg) }
fun Context.text(s: CharSequence, marime: Number = 18, cul: Int = Cul.TEXT, gros: Boolean = false) = TextView(this).apply {
    text = s; setTextSize(0, u(marime)); setTextColor(cul); if (gros) typeface = Typeface.DEFAULT_BOLD
}
fun Context.buton(s: CharSequence, plin: Int = 0xFF1C2432.toInt(), marg: Int = Cul.MARG, cul: Int = Cul.TEXT, f: (View) -> Unit) = text(s, 18, cul, true).apply {
    gravity = Gravity.CENTER; setPadding(ui(8), ui(6), ui(8), ui(6)); minHeight = ui(52); maxLines = 1; setAutoSizeTextTypeUniformWithConfiguration(ui(12), ui(18), 1, 0)
    background = StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_pressed), fundal(context, 0xFF2C5F7C.toInt(), Cul.ALB)); addState(intArrayOf(), fundal(context, plin, marg)) }
    setOnClickListener(f)
}
fun Context.rand(vararg v: View, spatiu: Number = 8) = LinearLayout(this).apply { isBaselineAligned = false; gravity = Gravity.CENTER_VERTICAL; for ((i, x) in v.withIndex()) addView(x, LinearLayout.LayoutParams(0, ui(52), 1f).apply { if (i > 0) leftMargin = ui(spatiu) }) }

abstract class Panza(c: Context) : View(c) {
    protected val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    protected val r = RectF()
    protected val k: Float get() = width / 1024f
    protected val gros: Typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    protected fun Canvas.card(x: Float, y: Float, x2: Float, y2: Float, plin: Int = Cul.CARD, marg: Int = Cul.MARG, raza: Float = 10f) {
        r.set(x, y, x2, y2); p.shader = null; p.style = Paint.Style.FILL; p.color = plin; drawRoundRect(r, raza, raza, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 1.4f; p.color = marg; drawRoundRect(r, raza, raza, p); p.style = Paint.Style.FILL
    }
    /** Scrie un text care se micsoreaza pana incape in [lat]; intoarce latimea lui. */
    protected fun Canvas.scrie(s: String, x: Float, y: Float, marime: Float, cul: Int, lat: Float = 9999f, al: Paint.Align = Paint.Align.LEFT, bold: Boolean = false): Float {
        p.shader = null; p.style = Paint.Style.FILL; p.color = cul; p.textAlign = al; p.typeface = if (bold) gros else Typeface.DEFAULT; p.textSize = marime
        var t = s; val w = p.measureText(t)
        if (w > lat) { p.textSize = maxOf(marime * lat / w, marime * 0.62f); while (t.length > 2 && p.measureText(t) > lat) t = t.dropLast(2).trimEnd() + "…" }
        drawText(t, x, y, p); return p.measureText(t)
    }
    protected fun Canvas.icon(id: Int, cx: Float, cy: Float, m: Float, cul: Int) {
        val d = context.getDrawable(id)!!.mutate(); d.setTint(cul); d.setBounds((cx - m / 2).toInt(), (cy - m / 2).toInt(), (cx + m / 2).toInt(), (cy + m / 2).toInt()); d.draw(this)
    }
}

/** Bara de sus: starea legaturii, tensiune, martor motor, erori, limba, drum, ceas. */
class Bara(c: Context, private val limba: () -> Unit, private val stareAtinsa: () -> Unit, private val tab: Tableta) : Panza(c) {
    private val ceas = SimpleDateFormat("HH:mm", Locale.ROOT)
    private var xLimba = 0f; private var xStare = 0f
    override fun onDraw(c: Canvas) {
        c.save(); c.scale(k, k)
        c.drawColor(Cul.FOND)
        val al = Live.alerta
        if (al != null) { c.card(8f, 5f, 1016f, 43f, 0xFF4A1D1D.toInt(), Cul.ROSU); c.icon(R.drawable.ic_atentie, 32f, 24f, 24f, Cul.GALBEN); c.scrie(al, 54f, 31f, 20f, Cul.TEXT, 950f, bold = true); c.restore(); return }
        var x = 14f
        fun eticheta(s: String, cul: Int, punct: Boolean = false) {
            p.textSize = 16f; p.typeface = Typeface.DEFAULT; val w = p.measureText(s) + (if (punct) 34 else 20)
            c.card(x, 8f, x + w, 40f, (cul and 0xFFFFFF) or 0x22000000, (cul and 0xFFFFFF) or 0x88000000.toInt(), 7f)
            if (punct) { p.color = cul; c.drawCircle(x + 14, 24f, 5f, p) }
            c.scrie(s, x + (if (punct) 25 else 10), 30f, 16f, Cul.TEXT); x += w + 8
        }
        val (s, cul) = when (Live.faza) {
            Faza.ACTIV -> "OBD: OK" to Cul.VERDE
            Faza.CONECTARE -> "OBD: …" to Cul.GALBEN
            Faza.FARA_CONTACT -> (if (Live.incarca) "OBD: …" else context.getString(R.string.b_contact)) to Cul.GALBEN
            Faza.REPAUS -> context.getString(R.string.b_repaus) to Cul.STINS
            Faza.FARA_ADAPTOR -> context.getString(R.string.b_adaptor) to Cul.GALBEN
            Faza.ESEC -> context.getString(R.string.b_esec) to Cul.ROSU
            Faza.OPRIT -> context.getString(R.string.b_oprit) to Cul.STINS
        }
        eticheta(s, cul, true); xStare = x
        Live.volt?.let { eticheta("ECU: ${Format.nr(it, 1)} V", if (it < 11.8 || it > 15.2) Cul.GALBEN else Cul.ALB) }
        Live.stare?.let { eticheta(context.getString(if (it.mil) R.string.mil_da else R.string.mil_nu), if (it.mil) Cul.GALBEN else Cul.VERDE); if (it.erori > 0) eticheta(context.getString(R.string.b_erori, it.erori), Cul.GALBEN) }
        c.scrie(ceas.format(Date()), 1008f, 31f, 21f, Cul.TEXT, al = Paint.Align.RIGHT, bold = true)
        if (Live.inceput > 0) { val t = "${context.getString(R.string.drum)} ${Format.nr(Live.km, 1)} km | ${Format.durata((System.currentTimeMillis() - Live.inceput) / 1000)}"; c.card(738f, 8f, 938f, 40f, raza = 7f); c.scrie(t, 838f, 30f, 16f, Cul.TEXT, 190f, Paint.Align.CENTER) }
        tab.citeste()
        if (x < 440) c.scrie("AYGO 1.0 · AOD-01", (x + 536) / 2, 30f, 14f, Cul.STINS, 536 - x, Paint.Align.CENTER)
        // semnal SIM
        c.scrie(tab.retea, 566f, 30f, 14f, if (tab.semnal < 0) Cul.STINS else Cul.TEXT, 30f, Paint.Align.RIGHT)
        for (i in 0..3) { p.color = if (i < tab.semnal) (if (tab.semnal == 1) Cul.GALBEN else Cul.TEXT) else Cul.MARG; c.drawRect(570f + i * 6, 29f - 4 * i, 574f + i * 6, 33f, p) }
        if (tab.semnal < 0) c.scrie("×", 576f, 24f, 16f, Cul.ROSU, bold = true)
        // bateria tabletei
        val b = tab.baterie
        if (b >= 0) {
            val cb = if (tab.curent) Cul.VERDE else if (b <= 20) Cul.ROSU else Cul.TEXT
            p.style = Paint.Style.STROKE; p.strokeWidth = 1.6f; p.color = cb; c.drawRect(604f, 17f, 622f, 32f, p); p.style = Paint.Style.FILL
            c.drawRect(622.8f, 21f, 625f, 28f, p); c.drawRect(606f, 19f, 606f + 14f * b / 100, 30f, p)
            c.scrie("$b%", 629f, 30f, 14f, cb, 32f)
        }
        xLimba = 664f
        c.card(664f, 8f, 728f, 40f, 0xFF1C2432.toInt(), raza = 7f)
        val ro = resources.configuration.locales[0].language == "ro"
        c.scrie("RO", 674f, 30f, 16f, if (ro) Cul.ALB else Cul.STINS, bold = ro); c.scrie("EN", 700f, 30f, 16f, if (ro) Cul.STINS else Cul.ALB, bold = !ro)
        p.color = Cul.MARG; c.drawRect(0f, 47f, 1024f, 48f, p)
        c.restore()
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) { val x = e.x / k; if (Live.alerta != null) Live.alerta = null else if (x in xLimba - 8..xLimba + 72) limba() else if (x < xStare) stareAtinsa(); invalidate() }
        return true
    }
}

class Meniu(c: Context, private val alege: (Int) -> Unit) : Panza(c) {
    var ales = 0; set(v) { field = v; invalidate() }
    private val nume = intArrayOf(R.string.m_bord, R.string.m_motor, R.string.m_diag, R.string.m_istoric, R.string.m_radio, R.string.m_setari)
    private val icon = intArrayOf(R.drawable.ic_bord, R.drawable.ic_motor, R.drawable.ic_puls, R.drawable.ic_istoric, R.drawable.ic_n, R.drawable.ic_setari)
    override fun onDraw(c: Canvas) {
        c.save(); c.scale(k, k); c.drawColor(0xFF0E121A.toInt())
        for (i in 0..5) {
            val x = 12f + i * 167.5f; val a = i == ales
            c.card(x, 7f, x + 160, 55f, if (a) 0xFF123248.toInt() else Cul.CARD, if (a) Cul.ALB else Cul.MARG)
            val cul = if (a) Cul.ALB else Cul.TEXT
            c.icon(icon[i], x + 24, 31f, 24f, cul); c.scrie(context.getString(nume[i]), x + 43, 37f, 17f, cul, 112f, bold = true)
        }
        c.restore()
    }
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.action == MotionEvent.ACTION_DOWN) alege(((e.x / k - 8) / 167.5f).toInt().coerceIn(0, 5)); return true }
}

/** Ecranul principal. Cadranele si ramele se deseneaza o singura data, intr-o imagine; la fiecare improspatare se schimba doar valorile. */
class Bord(c: Context, private val st: Setari, private val laRadio: () -> Unit, private val laErori: () -> Unit, private val alegeCasuta: (Int) -> Unit) : Panza(c) {
    private var fix: Bitmap? = null
    private val reg = Registru(c)
    private val H = 490f
    private val xc = floatArrayOf(352f, 514f); private val lc = 150f; private val hc = 89f; private val pas = 96.7f
    private var volum = -1f
    /** Centrul cadranelor; in stanga lor sta bara de combustibil. */
    private val GX = 214f
    /** Bara de volum: de la 694, lata 206; in dreapta ei butonul EQ. */
    private val VL = 206f
    override fun onSizeChanged(w: Int, h: Int, a: Int, b: Int) { fix = null }

    private fun cadran(c: Canvas, cy: Float, max: Int, din: Int, rosu: Float, titlu: String) {
        c.card(88f, cy - 118, 340f, cy + 118)
        c.scrie(titlu, 100f, cy - 90, 17f, Cul.TEXT, bold = true)
        val R = 100f; val y = cy + 18; r.set(GX - R, y - R, GX + R, y + R)
        p.style = Paint.Style.STROKE; p.strokeWidth = 9f; p.color = 0xFF2B3545.toInt(); c.drawArc(r, 150f, 240f, false, p)
        if (rosu < 1) { p.color = Cul.ROSU; c.drawArc(r, 150 + 240 * rosu, 240 * (1 - rosu), false, p) }
        p.style = Paint.Style.FILL
        for (i in 0..max step din) {
            val g = Math.toRadians(150 + 240.0 * i / max); val co = Math.cos(g).toFloat(); val si = Math.sin(g).toFloat()
            p.color = Cul.STINS; p.strokeWidth = 2.5f; c.drawLine(GX + co * 91, y + si * 91, GX + co * 82, y + si * 82, p)
            c.scrie("$i", GX + co * 67, y + si * 69 + 5, 14f, Cul.STINS, al = Paint.Align.CENTER)
        }
    }
    private fun arc(c: Canvas, cy: Float, v: Double?, max: Double, text: String, sub: String, cul: Int) {
        val R = 100f; val y = cy + 18
        if (v != null) {
            val g = (240 * (v / max).coerceIn(0.0, 1.0)).toFloat(); r.set(GX - R, y - R, GX + R, y + R)
            p.shader = null; p.style = Paint.Style.STROKE; p.strokeWidth = 9f; p.color = cul; c.drawArc(r, 150f, g, false, p)
            val a = Math.toRadians(150.0 + g); p.strokeWidth = 4f; p.color = Cul.TEXT
            c.drawLine(GX + (Math.cos(a) * 106).toFloat(), y + (Math.sin(a) * 106).toFloat(), GX + (Math.cos(a) * 86).toFloat(), y + (Math.sin(a) * 86).toFloat(), p); p.style = Paint.Style.FILL
        }
        c.scrie(text, GX, y + 14, 46f, if (v == null) Cul.STINS else Cul.TEXT, 112f, Paint.Align.CENTER, true)
        c.scrie(sub, GX, y + 38, 16f, Cul.STINS, al = Paint.Align.CENTER)
    }
    override fun onDraw(c: Canvas) {
        if (width == 0) return
        val f = fix ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { b ->
            fix = b; val x = Canvas(b); x.scale(k, height / H); x.drawColor(Cul.FOND)
            cadran(x, 126f, 8, 1, 0.83f, context.getString(R.string.turatie)); cadran(x, 366f, 180, 20, 2f, context.getString(R.string.viteza))
            x.card(89f, 455f, 339f, 483f, 0xFF1A2433.toInt(), 0xFF1A2433.toInt(), 8f)
            x.card(12f, 8f, 80f, 484f)
            x.card(678f, 8f, 1012f, 484f)
        }
        c.drawBitmap(f, 0f, 0f, null)
        c.save(); c.scale(k, height / H)
        val activ = Live.faza == Faza.ACTIV
        fun txt(q: Pid) = if (Live.neacceptat(q)) "N/A" else Live.v(q, 5000)?.let { Format.nr(it, q.zecimale) } ?: "—"
        val rpm = Live.v(Pid.RPM, 5000)
        arc(c, 126f, rpm, 8000.0, txt(Pid.RPM), "RPM", if ((rpm ?: 0.0) > 6600) Cul.ROSU else 0xFF5B8DEF.toInt())
        val mm = Live.motor
        if (mm != null) c.scrie(context.getString(if (mm) R.string.motor_pornit else R.string.motor_oprit) + (if (mm) "  " + Format.minute((android.os.SystemClock.elapsedRealtime() - Live.motorDin) / 1000) else ""), GX, 231f, 16f, if (mm) Cul.VERDE else Cul.GALBEN, 236f, Paint.Align.CENTER, true)
        arc(c, 366f, Live.v(Pid.SPEED, 5000), 180.0, txt(Pid.SPEED), "km/h", Cul.TURC)
        // butonul A/C (il apasa soferul; se noteaza in inregistrari) si consumul estimat de acum
        val ac = st.ac
        c.card(270f, 16f, 332f, 44f, if (ac) 0xFF12313A.toInt() else 0xFF1C2432.toInt(), if (ac) Cul.TURC else Cul.MARG, 8f)
        c.scrie("A/C", 301f, 36f, 15f, if (ac) Cul.TURC else Cul.STINS, 56f, Paint.Align.CENTER, true)
        Live.lph?.let { l ->
            val v = Live.v(Pid.SPEED, 5000) ?: 0.0; val s100 = Consum.la100(l, v)
            c.scrie(if (s100 != null) "≈ ${Format.nr(minOf(s100, 99.9), 1)} L/100" else "≈ ${Format.nr(l, 1)} L/h", 330f, 276f, 15f, if (l == 0.0) Cul.VERDE else Cul.TEXT, 150f, Paint.Align.RIGHT, true)
        }
        val av = Live.v(Pid.TIMING, 20000)
        val kb = reg.km
        c.scrie(context.getString(R.string.avans) + ": " + (if (av == null) "—" else Format.nr(av, 1) + "° BTDC") + (kb?.let { "  ·  ≈${it.toLong()} km" } ?: ""), GX, 474f, 14f, if (av == null) Cul.STINS else Cul.TEXT, 240f, Paint.Align.CENTER)
        combustibil(c, reg.litri, reg.kmRamasi())
        val cas = st.casute
        for (i in 0..9) {
            val x = xc[i % 2]; val y = 8 + (i / 2) * pas + 0f; val n = cas[i]
            if (n == "dtc") { erori(c, x, y, activ); continue }
            val q = if (n == "volt") null else Pid.values().firstOrNull { it.name == n }
            val v = if (n == "volt") Live.volt else q?.let { Live.v(it, 20000) }
            val na = q != null && Live.neacceptat(q)
            val rau = v != null && (q == Pid.COOLANT && v >= 105 || (q == Pid.STFT || q == Pid.LTFT) && Math.abs(v) > 15)
            val marg = if (rau) Cul.ROSU else if (q == Pid.COOLANT && v != null) (if (v < 60) Cul.ALB else Cul.VERDE) else Cul.MARG
            c.card(x, y, x + lc, y + hc, if (rau) 0xFF3A1B1E.toInt() else Cul.CARD, marg)
            c.scrie(context.numePid(n), x + 12, y + 23, 13.5f, Cul.STINS, lc - 20)
            val s = if (na) "N/A" else if (v == null) "—" else (if (v > 0 && (q == Pid.STFT || q == Pid.LTFT)) "+" else "") + Format.nr(v, q?.zecimale ?: 1)
            val w = c.scrie(s, x + 12, y + 59, 34f, if (v == null || na) Cul.STINS else Cul.TEXT, 100f, bold = true)
            if (v != null && !na) c.scrie(unitate(n), x + 17 + w, y + 59, 16f, Cul.STINS)
            if (q != null && q.unitate == "%" && q.min == 0.0 && v != null) {
                p.color = 0xFF2B3545.toInt(); r.set(x + 12, y + 71, x + lc - 12, y + 77); c.drawRoundRect(r, 3f, 3f, p)
                p.color = Cul.ALB; r.right = x + 12 + (lc - 24) * (v / 100).toFloat().coerceIn(0f, 1f); c.drawRoundRect(r, 3f, 3f, p)
            }
        }
        // radio
        val s = Radio.stare(context)
        val wt = c.scrie("RADIO ONLINE", 694f, 38f, 16f, Cul.STINS, bold = true)
        if (s.canta) c.scrie("•  LIVE", 694f + wt + 8, 38f, 16f, Cul.ROSU, bold = true)
        c.icon(if (s.favorit) R.drawable.ic_stea else R.drawable.ic_stea_gol, 984f, 34f, 30f, if (s.favorit) Cul.GALBEN else Cul.STINS)
        c.card(807f, 58f, 883f, 130f, if (s.canta) 0xFF12313A.toInt() else 0xFF1A212D.toInt(), if (s.canta) Cul.TURC else Cul.MARG, 14f)
        val sig = ro.radiovintage.Embleme.pentru(context, s.url, s.canta)
        if (sig == null) c.icon(R.drawable.ic_n, 845f, 94f, 46f, if (s.canta) Cul.TURC else Cul.STINS)
        else {
            val lat = (sig.width.toFloat() / sig.height).coerceIn(0.5f, 2.6f); val la = minOf(84f * lat, 190f); val hh = la / lat
            c.card(845 - la / 2 - 6, 94 - hh / 2 - 6, 845 + la / 2 + 6, 94 + hh / 2 + 6, 0xFFF8FAFC.toInt(), if (s.canta) Cul.TURC else Cul.MARG, 12f)
            r.set(845 - la / 2, 94 - hh / 2, 845 + la / 2, 94 + hh / 2); p.alpha = 255; c.drawBitmap(sig, null, r, p)
        }
        c.scrie(s.nume, 845f, 176f, 32f, Cul.TEXT, 306f, Paint.Align.CENTER, true)
        c.scrie(s.detalii, 845f, 204f, 16f, Cul.STINS, 306f, Paint.Align.CENTER)
        c.scrie(s.mesaj, 845f, 230f, 16f, if (s.canta) Cul.TURC else Cul.GALBEN, 306f, Paint.Align.CENTER)
        for (i in 0..2) { val x = 692f + i * 103; c.card(x, 248f, x + 98, 322f, if (i == 1 && s.pornit) 0xFF123248.toInt() else 0xFF1C2432.toInt(), if (i == 1 && s.pornit) Cul.ALB else Cul.MARG); c.icon(if (i == 0) R.drawable.ic_inapoi else if (i == 2) R.drawable.ic_inainte else if (s.pornit) R.drawable.ic_pauza else R.drawable.ic_canta, x + 49, 277f, 38f, Cul.TEXT); c.scrie(context.getString(if (i == 0) R.string.t_inapoi else if (i == 2) R.string.t_inainte else if (s.pornit) R.string.t_pauza else R.string.t_canta), x + 49, 314f, 13f, Cul.STINS, al = Paint.Align.CENTER) }
        val v = if (volum >= 0) volum else Radio.volum(context)
        c.scrie("VOL  ${Math.round(v * 100)}%", 694f, 364f, 17f, Cul.TEXT, bold = true)
        // egalizatorul, in dreapta volumului: arata presetarea aleasa; aprins cand nu e Normal
        ro.radiovintage.Egalizator.pregateste(context); val eq = ro.radiovintage.Egalizator.ales()
        c.card(916f, 338f, 996f, 414f, if (eq != 0) 0xFF12313A.toInt() else 0xFF1C2432.toInt(), if (eq != 0) Cul.TURC else Cul.MARG, 10f)
        c.scrie("EQ", 956f, 372f, 22f, if (eq != 0) Cul.TURC else Cul.TEXT, 76f, Paint.Align.CENTER, true)
        c.scrie(context.getString(EQ_NUME[eq.coerceIn(0, 4)]), 956f, 398f, 13f, if (eq != 0) Cul.TURC else Cul.STINS, 74f, Paint.Align.CENTER)
        p.color = 0xFF2B3545.toInt(); r.set(694f, 386f, 694 + VL, 396f); c.drawRoundRect(r, 5f, 5f, p); p.color = Cul.ALB; r.right = 694 + VL * v; c.drawRoundRect(r, 5f, 5f, p)
        p.color = Cul.TEXT; c.drawCircle(694 + VL * v, 391f, 13f, p)
        p.color = Cul.MARG; c.drawRect(694f, 426f, 996f, 427f, p)
        c.scrie(if (Radio.preaGreu(context)) context.getString(R.string.prea_greu, s.rezerva) else if (s.pornit) context.getString(R.string.rezerva, s.rezerva, Radio.luna(context) / 1000000) else context.getString(R.string.radio_oprit), 845f, 460f, 16f, Cul.STINS, 300f, Paint.Align.CENTER)
        if (!activ) { c.card(96f, 449f, 332f, 481f, 0xFF1C2432.toInt(), Cul.GALBEN); c.scrie(mesajFaza(context), GX, 471f, 16f, Cul.TEXT, 222f, Paint.Align.CENTER) }
        c.restore()
    }
    /**
     * Benzina, ca in bordul Aygo: 6 linii (35 L, o linie ≈ 5,8 L). Nu vine prin OBD la Aygo 2006: e estimata din registru si consum,
     * de aceea "≈". Sus: cati km mai ajunge, la consumul tau mediu. Ultima linie clipeste galben, ca rezerva din bord.
     */
    private fun combustibil(c: Canvas, litri: Double?, km: Double?) {
        val n = litri?.let { ro.aygo.obd.Consum.linii(it) }
        c.scrie(context.getString(R.string.comb), 46f, 32f, 13f, Cul.STINS, 64f, Paint.Align.CENTER, true)
        c.scrie("⛽", 46f, 60f, 20f, Cul.TEXT, al = Paint.Align.CENTER)
        val jos = n != null && n <= 1
        c.scrie(km?.let { "≈" + Math.round(it) } ?: "—", 46f, 88f, 18f, if (km == null) Cul.STINS else if (jos) Cul.GALBEN else Cul.TEXT, 64f, Paint.Align.CENTER, true)
        c.scrie(if (litri == null) context.getString(R.string.comb_seteaza) else "km · ${Format.nr(litri, 0)} L", 46f, 106f, 12f, Cul.STINS, 64f, Paint.Align.CENTER)
        val sus = 124f; val pasS = (470f - sus) / ro.aygo.obd.Consum.LINII; val clipeste = jos && (System.currentTimeMillis() / 500) % 2 == 0L
        for (i in 0 until ro.aygo.obd.Consum.LINII) {
            val y2 = 470f - i * pasS; val y1 = y2 - pasS + 8
            val plin = n != null && i < n
            val cul = if (!plin || clipeste) 0xFF1F2A3A.toInt() else if (jos) Cul.GALBEN else 0xFF3B9EF0.toInt()
            p.color = cul; r.set(42f, y1, 70f, y2); c.drawRoundRect(r, 4f, 4f, p)
        }
        if (jos) postInvalidateDelayed(500)
        c.scrie("F", 28f, sus + 12f, 12f, Cul.STINS, al = Paint.Align.CENTER); c.scrie("E", 28f, 466f, 12f, Cul.STINS, al = Paint.Align.CENTER)
    }
    private fun erori(c: Canvas, x: Float, y: Float, activ: Boolean) {
        val n = if (!activ || Live.scanat == 0L || Live.memorate == null) null else (Live.memorate.orEmpty() + Live.asteptare.orEmpty() + Live.permanente.orEmpty()).distinct().size
        val cul = if (n == null) Cul.STINS else if (n == 0) Cul.VERDE else Cul.ROSU
        c.card(x, y, x + lc, y + hc, if (n != null && n > 0) 0xFF3A1B1E.toInt() else Cul.CARD, if (n != null && n > 0) Cul.ROSU else Cul.MARG)
        c.scrie(context.numePid("dtc"), x + 12, y + 23, 13.5f, Cul.STINS, lc - 20)
        val w = c.scrie(n?.toString() ?: "—", x + 12, y + 59, 34f, cul, 60f, bold = true)
        if (n != null) c.scrie(if (n == 0) "✓ OK" else Live.memorate?.firstOrNull() ?: Live.asteptare?.firstOrNull() ?: "", x + 19 + w, y + 59, 16f, cul, lc - w - 28)
    }
    private var jos = 0L; private var xj = 0f; private var yj = 0f
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x / k; val y = e.y * H / height
        when (e.action) {
            MotionEvent.ACTION_DOWN -> { jos = e.eventTime; xj = x; yj = y; if (x in 680f..908f && y in 366f..416f) volum = ((x - 694) / VL).coerceIn(0f, 1f) }
            MotionEvent.ACTION_MOVE -> if (volum >= 0) { volum = ((x - 694) / VL).coerceIn(0f, 1f); Radio.volum(context, volum) }
            MotionEvent.ACTION_CANCEL -> volum = -1f
            MotionEvent.ACTION_UP -> if (volum >= 0) { Radio.volum(context, volum); volum = -1f } else if (Math.abs(x - xj) < 20 && Math.abs(y - yj) < 20) when {
                x > 678 && y in 244f..326f -> when (((x - 690) / 103).toInt()) { 0 -> Radio.sari(context, -1); 1 -> Radio.comuta(context); else -> Radio.sari(context, 1) }
                x < 340 && y > 440 -> dialogRegistru(context) { invalidate() }
                x > 950 && y < 62 -> Radio.comutaFavorit(context)
                x in 262f..340f && y < 52 -> { st.ac = !st.ac; android.widget.Toast.makeText(context, if (st.ac) R.string.ac_pornit else R.string.ac_oprit, android.widget.Toast.LENGTH_SHORT).show() }
                x > 910 && y in 330f..420f -> dialogEgalizator(context)
                x < 84 -> dialogRegistru(context) { invalidate() }
                x > 678 && y < 240 -> laRadio()
                x in 350f..668f && e.eventTime - jos > 500 -> alegeCasuta((((y - 8) / pas).toInt() * 2 + if (x > 508) 1 else 0).coerceIn(0, 9))
                x in 350f..668f && st.casute[(((y - 8) / pas).toInt() * 2 + if (x > 508) 1 else 0).coerceIn(0, 9)] == "dtc" -> laErori()
            }
        }
        invalidate(); return true
    }
}

fun mesajFaza(c: Context): String = c.getString(when (Live.faza) {
    Faza.FARA_ADAPTOR -> R.string.f_fara; Faza.CONECTARE -> R.string.f_conectare; Faza.ESEC -> R.string.f_esec; Faza.FARA_CONTACT -> if (Live.incarca) R.string.f_leg else R.string.f_contact; Faza.REPAUS -> R.string.f_repaus; Faza.OPRIT -> R.string.f_oprit; else -> R.string.f_activ
})

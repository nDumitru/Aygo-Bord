package ro.aygo.dashboard

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.*
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import ro.radiovintage.Radio

/** Dupa pornirea tabletei deschide bordul, cu sigla animata intai. */
class Pornire : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action != Intent.ACTION_BOOT_COMPLETED || !Setari(c).laPornire) return
        JurnalObd.scrie(c, "tableta pornita")
        c.startActivity(Intent(c, Sigla::class.java).putExtra("auto", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Sigla animata, cam doua secunde. Se roteste cu tableta in orice pozitie; o atingere o sare. Cat se vede, se incarca posturile. */
class Sigla : Activity() {
    private var gata = false
    private var stinge = false
    private val stins = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = Ecran.laLoc(c) }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Ecran.laLoc(this)
        ultima?.get()?.let { if (it.stinge) { it.gata = true; it.finish() } }; ultima = java.lang.ref.WeakReference(this)
        stinge = intent.getBooleanExtra("stinge", false)
        if (stinge) { oprire(); return }
        if (aratata && !intent.getBooleanExtra("auto", false)) { mergi(); return }
        pornire()
    }
    private fun pornire() {
        aratata = true; cand = SystemClock.elapsedRealtime()
        @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        ascundeBare()
        Thread { Radio.incarca(applicationContext) }.start()
        // cat ruleaza sigla (2,5 s), adaptorul OBD incepe deja legatura; bordul apare dupa sigla, gata sau nu
        if (Setari(this).adaptor != null) ObdService.porneste(this)
        setContentView(Desen(this) { mergi() }.apply { setOnClickListener { mergi() } })
    }
    /** Contactul luat: sigla pe negru, apoi ecranul se stinge. O atingere duce inapoi la bord. */
    private fun oprire() {
        @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        ascundeBare()
        registerReceiver(stins, IntentFilter(Intent.ACTION_SCREEN_OFF))
        setContentView(Desen(this, true) { window.attributes = window.attributes.apply { screenBrightness = 0.01f }; if ((getSystemService(POWER_SERVICE) as android.os.PowerManager).isInteractive) Ecran.stinge(this) }.apply { setOnClickListener { mergi() } })
    }
    private fun ascundeBare() { window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION }
    /** Ecranul s-a aprins din nou, cu cheia sau de mana: intai sigla, apoi bordul. */
    override fun onRestart() {
        super.onRestart(); if (!stinge || gata) return
        stinge = false; try { unregisterReceiver(stins) } catch (e: IllegalArgumentException) { }; Ecran.laLoc(this)
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        intent.putExtra("auto", true); pornire()
    }
    override fun onDestroy() { super.onDestroy(); if (stinge) { try { unregisterReceiver(stins) } catch (e: IllegalArgumentException) { }; Ecran.laLoc(this) } }
    private fun mergi() {
        if (gata) return
        gata = true
        startActivity(Intent(this, MainActivity::class.java).putExtra("auto", intent.getBooleanExtra("auto", false)))
        finish(); overridePendingTransition(0, 0)
    }
    override fun onStop() { super.onStop(); if (!stinge) { gata = true; finish() } }

    private class Desen(c: Context, private val oprire: Boolean = false, private val sfarsit: () -> Unit) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var t0 = 0L
        private val m = PathMeasure(); private val bucata = Path()
        // trei elipse: conturul, cea orizontala si cea verticala
        private val elipse = listOf(RectF(-150f, -100f, 150f, 100f), RectF(-88f, -92f, 88f, -12f), RectF(-40f, -92f, 40f, 94f)).map { r -> Path().apply { addOval(r, Path.Direction.CW) } }
        private val argint = LinearGradient(0f, -100f, 0f, 100f, intArrayOf(0xFFF8FAFC.toInt(), 0xFF94A3B8.toInt(), 0xFFE2E8F0.toInt(), 0xFF64748B.toInt()), floatArrayOf(0f, 0.45f, 0.6f, 1f), Shader.TileMode.CLAMP)
        private fun lin(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        override fun onDraw(c: Canvas) {
            // ceas propriu: animatiile sistemului pot fi scurtate sau oprite din setari
            if (t0 == 0L) t0 = SystemClock.uptimeMillis()
            val t = (SystemClock.uptimeMillis() - t0) / 1000f
            c.drawColor(if (oprire) Color.BLACK else Cul.FOND)
            val s = minOf(width, height) / 420f; val stins = if (oprire) 1 - lin(t, 4f, 5f) else 1 - lin(t, 2.2f, 2.45f)
            c.save(); c.translate(width / 2f, height / 2f - 35 * s); c.scale(s, s)
            p.style = Paint.Style.STROKE; p.strokeWidth = 17f; p.strokeCap = Paint.Cap.BUTT
            for ((i, e) in elipse.withIndex()) {
                val f = lin(t, i * 0.28f, i * 0.28f + 0.75f); if (f <= 0) continue
                m.setPath(e, false); bucata.reset(); if (f >= 1) bucata.addPath(e) else m.getSegment(0f, m.length * f, bucata, true)
                p.shader = argint; p.alpha = (255 * stins).toInt(); c.drawPath(bucata, p)
            }
            // o raza de lumina trece peste sigla
            val r = lin(t, 1.3f, 1.95f)
            if (r > 0 && r < 1) {
                val x = -230 + 460 * r
                p.shader = LinearGradient(x - 45, -20f, x + 45, 20f, intArrayOf(0x00FFFFFF, 0xE0FFFFFF.toInt(), 0x00FFFFFF), null, Shader.TileMode.CLAMP)
                for (e in elipse) c.drawPath(e, p)
            }
            p.shader = null; p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER
            val a = lin(t, 0.9f, 1.4f) * stins
            p.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD); p.textSize = 40f; p.letterSpacing = 0.22f; p.color = 0xFFF1F5F9.toInt(); p.alpha = (255 * a).toInt(); c.drawText("TOYOTA", 4f, 160f, p)
            p.typeface = Typeface.DEFAULT; p.textSize = 18f; p.letterSpacing = 0.35f; p.color = Cul.ALB; p.alpha = (255 * a).toInt(); c.drawText("AYGO", 3f, 190f, p)
            c.restore()
            if (t < if (oprire) 5.1f else 2.5f) postInvalidateOnAnimation() else post(sfarsit)
        }
    }
    companion object {
        private var cand = -60000L
        /** La demaraj curentul cade si revine: sigla nu se mai arata o data. */
        fun deCurand() = SystemClock.elapsedRealtime() - cand < 12000
        private var aratata = false; private var ultima: java.lang.ref.WeakReference<Sigla>? = null }
}

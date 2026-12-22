package ro.aygo.dashboard

import android.app.AlertDialog
import android.content.Context
import android.view.Gravity
import android.widget.*
import android.widget.LinearLayout.LayoutParams
import android.widget.LinearLayout.VERTICAL
import ro.radiovintage.Egalizator as E

val EQ_NUME = listOf(R.string.eq_normal, R.string.eq_voce, R.string.eq_bas, R.string.eq_inalte, R.string.eq_personal)

/** Presetari si benzi; se aud imediat si se tin minte pentru postul care canta. */
fun dialogEgalizator(a: Context) {
    E.pregateste(a)
    if (!E.disponibil()) { Toast.makeText(a, R.string.eq_lipsa, Toast.LENGTH_LONG).show(); return }
    val f = E.frecvente(); val pl = E.plaja(); val lo = pl[0] / 100; val hi = pl[1] / 100
    val corp = LinearLayout(a).apply { orientation = VERTICAL; setPadding(a.ui(20), a.ui(8), a.ui(20), 0) }
    val nume = EQ_NUME.map { a.getString(it) }
    val bare = ArrayList<SeekBar>(); val val_ = ArrayList<TextView>()
    lateinit var butoane: List<TextView>
    fun db(x: Int) = (if (x > 0) "+" else "") + x + " dB"
    fun improspateaza() {
        val p = E.ales(); butoane.forEachIndexed { i, b -> b.setTextColor(if (i == p) Cul.TURC else Cul.TEXT) }
        val v = E.personal(f.size); val per = p == E.PERSONAL
        bare.forEachIndexed { i, b -> val x = (if (per) v[i] else E.nivel(p, f[i])) / 100; b.alpha = if (per) 1f else 0.5f; b.progress = x - lo; val_[i].text = db(x) }
    }
    butoane = nume.mapIndexed { i, n -> a.buton(n) { E.alege(i); improspateaza() } }
    corp.addView(a.rand(*butoane.toTypedArray(), spatiu = 4))
    for ((i, hz) in f.withIndex()) {
        val et = a.text(if (hz >= 1000) "${Format.nr(hz / 1000.0, if (hz % 1000 == 0) 0 else 1)} kHz" else "$hz Hz", 16)
        val vt = a.text("", 16, Cul.STINS)
        val sb = SeekBar(a).apply { max = hi - lo; setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(b: SeekBar, x: Int, deLaUtilizator: Boolean) { if (deLaUtilizator) { E.personal(i, (x + lo) * 100); improspateaza() } }
            override fun onStartTrackingTouch(b: SeekBar) {}
            override fun onStopTrackingTouch(b: SeekBar) {}
        }) }
        bare.add(sb); val_.add(vt)
        corp.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(et, LayoutParams(a.ui(90), -2)); addView(sb, LayoutParams(0, a.ui(48), 1f)); addView(vt, LayoutParams(a.ui(80), -2)) })
    }
    corp.addView(a.text(a.getString(R.string.eq_info), 14, Cul.STINS).apply { setPadding(0, a.ui(8), 0, 0) })
    improspateaza()
    AlertDialog.Builder(a).setTitle(R.string.eq_titlu).setView(ScrollView(a).apply { addView(corp) }).setPositiveButton(R.string.da, null).show()
}

package ro.aygo.dashboard

import android.content.Context
import android.text.InputType
import android.app.AlertDialog
import android.widget.EditText
import android.widget.LinearLayout

/**
 * Kilometrajul si benzina, tinute de aplicatie: Aygo 2006 nu le trimite prin OBD.
 * Pornesc de la ce scrie utilizatorul; se aduna numai drumurile facute cu aplicatia conectata, de aceea apar cu "≈".
 */
class Registru(c: Context) {
    companion object { const val REZERVOR = 35.0 }
    private val p = Setari(c).p
    private fun d(k: String): Double? = p.getString(k, null)?.toDoubleOrNull()
    private fun pune(vararg v: Pair<String, Double?>) { p.edit().apply { for ((k, x) in v) if (x == null) remove(k) else putString(k, x.toString()) }.apply() }
    val km: Double? get() = d("kmBord")
    /** Trip-ul: ca cel din bord, pus pe zero la alimentare. */
    val trip: Double? get() = d("trip")
    val litri: Double? get() = d("litri")
    /** Cat de mult difera consumul real de cel calculat, aflat la plinuri. */
    val factor: Double get() = d("factor") ?: 1.0
    fun adauga(dkm: Double, dl: Double) { km?.let { pune("kmBord" to it + dkm) }; trip?.let { pune("trip" to it + dkm) }; litri?.let { pune("litri" to (it - dl * factor).coerceAtLeast(0.0)) }; pune("dePlin" to (d("dePlin") ?: 0.0) + dl) }
    fun scrieKm(v: Double) = pune("kmBord" to v)
    fun scrieTrip(v: Double) = pune("trip" to v)
    /** Plin facut: [pusi] litri au intrat. De la al doilea plin, diferenta fata de calcul corecteaza estimarea. */
    fun plin(pusi: Double?) {
        val calc = d("dePlin") ?: 0.0
        if (pusi != null && p.getBoolean("aFostPlin", false) && calc > 5 && pusi / calc in 0.5..2.0) pune("factor" to pusi / calc)
        pune("litri" to REZERVOR, "dePlin" to 0.0, "trip" to 0.0); p.edit().putBoolean("aFostPlin", true).apply()
    }
    fun scrieLitri(v: Double) { pune("litri" to v.coerceIn(0.0, REZERVOR)); p.edit().putBoolean("aFostPlin", false).apply() }
}

fun dialogRegistru(c: Context, gata: () -> Unit) {
    val r = Registru(c)
    fun camp(h: Int, v: String) = EditText(c).apply { hint = c.getString(h); setText(v); inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setSingleLine(); imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN }
    fun cere(titlu: Int, text: Int, h: Int, v: String, f: (Double?) -> Unit) {
        val e = camp(h, v); val l = LinearLayout(c).apply { setPadding(c.ui(20), 0, c.ui(20), 0); addView(e, LinearLayout.LayoutParams(-1, -2)) }
        AlertDialog.Builder(c).setTitle(titlu).setMessage(text).setView(l).setNegativeButton(R.string.nu, null).setPositiveButton(R.string.da) { _, _ -> f(e.text.toString().replace(',', '.').toDoubleOrNull()); gata() }.show()
    }
    AlertDialog.Builder(c).setTitle(R.string.registru).setItems(arrayOf(c.getString(R.string.reg_km), c.getString(R.string.reg_trip), c.getString(R.string.reg_plin), c.getString(R.string.reg_litri))) { _, i ->
        when (i) {
            0 -> cere(R.string.reg_km, R.string.reg_km2, R.string.reg_km3, r.km?.toLong()?.toString() ?: "") { v -> if (v != null && v in 0.0..999999.0) r.scrieKm(v) }
            1 -> cere(R.string.reg_trip, R.string.reg_trip2, R.string.reg_km3, r.trip?.let { Format.nr(it, 1) } ?: "0") { v -> if (v != null && v in 0.0..9999.0) r.scrieTrip(v) }
            2 -> cere(R.string.reg_plin, R.string.reg_plin2, R.string.reg_plin3, "") { v -> r.plin(v?.takeIf { it in 1.0..45.0 }) }
            else -> cere(R.string.reg_litri, R.string.reg_litri2, R.string.reg_litri3, r.litri?.toInt()?.toString() ?: "") { v -> if (v != null) r.scrieLitri(v) }
        }
    }.setNegativeButton(R.string.nu, null).show()
}

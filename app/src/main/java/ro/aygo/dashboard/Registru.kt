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
class Registru(private val c: Context) {
    companion object {
        const val REZERVOR = ro.aygo.obd.Consum.REZERVOR
        /** Pana se strang destui km masurati: un Aygo 1.0 obisnuit, amestecat oras si drum. */
        const val CONSUM_TIPIC = 5.5
        @Volatile private var mediu: Double? = null
        @Volatile private var cand = 0L
    }
    /** Consumul cu care se socotesc km ramasi: media drumurilor tale (corectata la plinuri), reluata o data pe minut, in fundal. */
    fun l100(): Double {
        val t = System.currentTimeMillis()
        if (t - cand > 60000) { cand = t; Thread { mediu = runCatching { ro.aygo.obd.Consum.consumMediu(ro.aygo.date.Baza.ia(c).drumuri().map { it.km to it.litri }) }.getOrNull() }.start() }
        return mediu?.let { it * factor } ?: CONSUM_TIPIC
    }
    /** Km pana la gol, cu benzina estimata si consumul de mai sus. */
    fun kmRamasi(): Double? = litri?.let { ro.aygo.obd.Consum.autonomie(it, l100()) }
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
        if (pusi != null) ro.aygo.obd.Consum.factorPlin(pusi, d("pusIntre") ?: 0.0, calc, p.getBoolean("aFostPlin", false))?.let { pune("factor" to it) }
        pune("litri" to REZERVOR, "dePlin" to 0.0, "pusIntre" to 0.0, "trip" to 0.0); p.edit().putBoolean("aFostPlin", true).apply()
    }
    /** Am pus [pusi] litri, nu pana la plin. Intoarce false daca nu se stia cat era in rezervor (atunci trebuie aflat din liniile bordului). */
    fun pus(pusi: Double): Boolean {
        pune("pusIntre" to (d("pusIntre") ?: 0.0) + pusi)
        val nou = ro.aygo.obd.Consum.dupaAlimentare(litri, pusi) ?: return false
        pune("litri" to nou); return true
    }
    // ---- schimbul de ulei: dupa km (daca bordul e setat) si dupa timp, ce vine intai ----
    val uleiKm: Double? get() = d("uleiKm")
    val uleiData: Long get() = p.getLong("uleiData", 0L)
    var uleiInterval: Int get() = p.getInt("uleiInterval", 10000); set(v) { p.edit().putInt("uleiInterval", v).apply() }
    fun uleiSchimbat() { pune("uleiKm" to km); p.edit().putLong("uleiData", System.currentTimeMillis()).apply() }
    /** Km ramasi pana la schimb (null daca nu se stie) */
    fun uleiKmRamasi(): Double? { val a = km ?: return null; val b = uleiKm ?: return null; return b + uleiInterval - a }
    /** Zile ramase pana la schimb, la 12 luni dupa ultimul; null daca nu a fost inregistrat. */
    fun uleiZileRamase(acum: Long = System.currentTimeMillis()): Int? = if (uleiData == 0L) null else ((uleiData + 365L * 86400000L - acum) / 86400000L).toInt()
    /** Aproape de schimb: sub 500 km sau sub 14 zile. */
    fun uleiAproape() = (uleiKmRamasi()?.let { it <= 500 } ?: false) || (uleiZileRamase()?.let { it <= 14 } ?: false)
    fun scrieLitri(v: Double) { pune("litri" to v.coerceIn(0.0, REZERVOR)); p.edit().putBoolean("aFostPlin", false).apply() }
}

fun textUlei(c: Context, r: Registru): String {
    if (r.uleiData == 0L) return c.getString(R.string.ulei_gol)
    val km = r.uleiKmRamasi(); val z = r.uleiZileRamase() ?: 0
    val data = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.ROOT).format(java.util.Date(r.uleiData + 365L * 86400000L))
    return if (km != null) c.getString(R.string.ulei_km, km.toLong(), data) else c.getString(R.string.ulei_data, data, z)
}
fun dialogUlei(c: Context, gata: () -> Unit) {
    val r = Registru(c); val iv = listOf(5000, 7500, 10000, 15000)
    AlertDialog.Builder(c).setTitle(R.string.ulei).setMessage(textUlei(c, r) + "\n\n" + c.getString(R.string.ulei_info, r.uleiInterval))
        .setPositiveButton(R.string.ulei_acum) { _, _ -> r.uleiSchimbat(); gata() }
        .setNeutralButton(R.string.ulei_interval) { _, _ -> AlertDialog.Builder(c).setTitle(R.string.ulei_interval).setSingleChoiceItems(iv.map { "$it km" }.toTypedArray(), iv.indexOf(r.uleiInterval)) { d, i -> r.uleiInterval = iv[i]; d.dismiss(); gata() }.show() }
        .setNegativeButton(R.string.nu, null).show()
}

fun dialogRegistru(c: Context, gata: () -> Unit) {
    val r = Registru(c)
    fun camp(h: Int, v: String) = EditText(c).apply { hint = c.getString(h); setText(v); inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL; setSingleLine(); imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN }
    fun cere(titlu: Int, text: Int, h: Int, v: String, f: (Double?) -> Unit) {
        val e = camp(h, v); val l = LinearLayout(c).apply { setPadding(c.ui(20), 0, c.ui(20), 0); addView(e, LinearLayout.LayoutParams(-1, -2)) }
        AlertDialog.Builder(c).setTitle(titlu).setMessage(text).setView(l).setNegativeButton(R.string.nu, null).setPositiveButton(R.string.da) { _, _ -> f(e.text.toString().replace(',', '.').toDoubleOrNull()); gata() }.show()
    }
    // ca in bord: cate linii se vad; sau litrii, daca ii stii
    fun linii(titlu: Int) {
        val opt = (6 downTo 1).map { n -> c.getString(if (n == 1) R.string.reg_linie else R.string.reg_linii, n, Format.nr(ro.aygo.obd.Consum.litriDinLinii(n), 0)) } + c.getString(R.string.reg_clipeste) + c.getString(R.string.reg_exact)
        AlertDialog.Builder(c).setTitle(titlu).setItems(opt.toTypedArray()) { _, k ->
            when (k) {
                in 0..5 -> { r.scrieLitri(ro.aygo.obd.Consum.litriDinLinii(6 - k)); gata() }
                6 -> { r.scrieLitri(2.0); gata() }
                else -> cere(R.string.reg_litri, R.string.reg_litri2, R.string.reg_litri3, r.litri?.toInt()?.toString() ?: "") { v -> if (v != null) r.scrieLitri(v) }
            }
        }.setNegativeButton(R.string.nu, null).show()
    }
    AlertDialog.Builder(c).setTitle(R.string.registru).setItems(arrayOf(c.getString(R.string.reg_km), c.getString(R.string.reg_trip), c.getString(R.string.reg_plin), c.getString(R.string.reg_pus), c.getString(R.string.reg_litri))) { _, i ->
        when (i) {
            0 -> cere(R.string.reg_km, R.string.reg_km2, R.string.reg_km3, r.km?.toLong()?.toString() ?: "") { v -> if (v != null && v in 0.0..999999.0) r.scrieKm(v) }
            1 -> cere(R.string.reg_trip, R.string.reg_trip2, R.string.reg_km3, r.trip?.let { Format.nr(it, 1) } ?: "0") { v -> if (v != null && v in 0.0..9999.0) r.scrieTrip(v) }
            2 -> cere(R.string.reg_plin, R.string.reg_plin2, R.string.reg_plin3, "") { v -> r.plin(v?.takeIf { it in 1.0..45.0 }) }
            3 -> cere(R.string.reg_pus, R.string.reg_pus2, R.string.reg_plin3, "") { v -> if (v != null && v in 0.5..40.0 && !r.pus(v)) linii(R.string.reg_pus_linii) }
            else -> linii(R.string.reg_litri)
        }
    }.setNegativeButton(R.string.nu, null).show()
}

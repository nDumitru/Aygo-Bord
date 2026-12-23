package ro.aygo.obd

/**
 * Cat s-a facut dintr-o operatie lunga (scanare, raport, scanarea modulelor, testul de viteza):
 * procentul pentru inel, ce se citeste acum, cat a trecut si cat mai e.
 * Procentul nu scade niciodata si ajunge la 100 numai cand operatia s-a terminat cu bine.
 */
class Progres(val titlu: String, total: Int, val inceput: Long, private val estimat: Long? = null) {
    @Volatile var total = maxOf(total, 1); private set
    @Volatile var facut = 0; private set
    @Volatile var pas = ""; private set
    @Volatile var sfarsit = 0L; private set
    @Volatile var fisier: String? = null; private set
    @Volatile var esuat: String? = null; private set
    @Volatile private var ultim = inceput
    @Volatile private var maxim = 0
    val gata get() = sfarsit > 0
    val procent: Int get() = if (gata && esuat == null) 100 else maxim

    fun pas(facut: Int, total: Int, ce: String, t: Long) {
        this.total = maxOf(total, 1); this.facut = facut.coerceIn(0, this.total); pas = ce; ultim = t
        maxim = maxOf(maxim, minOf(99, this.facut * 100 / this.total))
    }
    fun gata(t: Long, fisier: String? = null, esuat: String? = null) { this.fisier = fisier; this.esuat = esuat; sfarsit = t }
    fun trecut(t: Long) = (if (gata) sfarsit else t) - inceput
    /** Cat mai e, ms; din ritmul de pana acum sau, la inceput, din cat a durat data trecuta; null = nu se stie inca. */
    fun ramas(t: Long): Long? {
        if (gata) return 0
        val f = facut.toDouble() / total
        if (f >= 0.03 && ultim - inceput >= 1500) return maxOf(0L, ((ultim - inceput) / f * (1 - f)).toLong() - (t - ultim))
        return estimat?.let { maxOf(it - trecut(t), 0L) }
    }
}

package ro.aygo.obd

/**
 * Ce s-a aflat din drumurile Aygo-ului (28-29.12.2026, ~250 de citiri fiecare, cu valorile standard citite chiar langa):
 * - 21E8 octet 0 bit 0x40 = clapeta inchisa (aprins 88% cu piciorul de pe acceleratie, 11% altfel) - sigur;
 * - 21E8 octet 1 bit 0x02 = injectia taiata la frana de motor (88% cand se taie, 12% altfel; sonda cade la 0 V) - sigur;
 * - 21E4 octet 0 = sarcina sau aerul din admisie: in mers presiunea ≈ 1,02·x + 14,9 kPa (r 0,87) - probabil.
 */
object ToyotaSemnale {
    class Semnal(val nume: String, val id: Int, val poz: Int, val masca: Int, val sigur: Boolean)

    val TOATE = listOf(
        Semnal("T_CLAPETA", 0xE8, 0, 0x40, true),
        Semnal("T_TAIERE", 0xE8, 1, 0x02, true),
        Semnal("T_E4", 0xE4, 0, 0, false))

    /** Semnalele din raspunsul citirii 21[id] (fara 61 id); bit = 1.0 / 0.0, octet = valoarea lui. */
    fun citeste(id: Int, b: IntArray): Map<String, Double> {
        val m = LinkedHashMap<String, Double>()
        for (s in TOATE) if (s.id == id && s.poz < b.size) m[s.nume] = if (s.masca == 0) b[s.poz].toDouble() else if (b[s.poz] and s.masca != 0) 1.0 else 0.0
        return m
    }

    /** Presiunea din admisie la care corespunde E4 in mers (aproximativ). */
    fun kpa(e4: Double) = 1.02 * e4 + 14.9

    /** Citirile de facut in mers, din cele pe care masina le are (din profil): E8 intai (se schimba des), apoi E4. */
    fun deCitit(toyota: Set<Int>): List<Int> = listOf(0xE8, 0xE4).filter { it in toyota }
}

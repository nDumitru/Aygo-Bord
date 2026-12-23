package ro.aygo.obd

/** Linia pe care vorbeste masina, dupa cifra data de adaptor (ATDPN). */
class Linie(val cod: String, val nume: String, val pini: String, val kbit: Double, val can: Boolean, val pornire: String) {
    companion object {
        private val TOATE = listOf(
            Linie("1", "SAE J1850 PWM", "2 + 10", 41.6, false, "-"),
            Linie("2", "SAE J1850 VPW", "2", 10.4, false, "-"),
            Linie("3", "ISO 9141-2", "7 (K)", 10.4, false, "5 baud"),
            Linie("4", "ISO 14230-4 KWP2000", "7 (K)", 10.4, false, "5 baud"),
            Linie("5", "ISO 14230-4 KWP2000", "7 (K)", 10.4, false, "fast"),
            Linie("6", "ISO 15765-4 CAN 11 bit", "6 + 14", 500.0, true, "-"),
            Linie("7", "ISO 15765-4 CAN 29 bit", "6 + 14", 500.0, true, "-"),
            Linie("8", "ISO 15765-4 CAN 11 bit", "6 + 14", 250.0, true, "-"),
            Linie("9", "ISO 15765-4 CAN 29 bit", "6 + 14", 250.0, true, "-"),
            Linie("A", "SAE J1939 CAN", "6 + 14", 250.0, true, "-"))
        /** "3" sau "A3" (A = gasit automat). */
        fun din(n: String): Linie? { val c = n.trim().uppercase().let { if (it.length == 2 && it[0] == 'A') it.substring(1) else it }; return TOATE.firstOrNull { it.cod == c } }
    }
}

/** Cum a raspuns o comanda: de cate ori, cu date sau fara, si in cat timp (dus-intors prin adaptor). */
class Masura(val ori: Int, val raspuns: Int, val nimic: Int, val medMs: Long, val minMs: Long, val maxMs: Long)

/** Tine socoteala fiecarei comenzi trimise, de la pornirea aplicatiei. */
class Statistica {
    private class M { var ori = 0; var bune = 0; var nimic = 0; var total = 0L; var min = Long.MAX_VALUE; var max = 0L }
    private val m = LinkedHashMap<String, M>()
    @Synchronized fun noteaza(c: String, bun: Boolean, ms: Long) {
        val x = m.getOrPut(cheie(c)) { M() }
        x.ori++; if (bun) x.bune++ else x.nimic++; x.total += ms; x.min = minOf(x.min, ms); x.max = maxOf(x.max, ms)
    }
    @Synchronized fun toate(): List<Pair<String, Masura>> = m.map { (k, x) -> k to Masura(x.ori, x.bune, x.nimic, x.total / maxOf(x.ori, 1), if (x.ori == 0) 0 else x.min, x.max) }
    @Synchronized fun goleste() = m.clear()
    companion object {
        /** "010C1" (cerere cu un singur raspuns asteptat) se numara impreuna cu "010C". */
        fun cheie(c: String) = if (Regex("01[0-9A-F]{2}1").matches(c)) c.dropLast(1) else c
    }
}

/** Un reglaj al adaptorului incercat la testul de viteza: timpul mediu pe cerere si cate cereri au ramas fara raspuns. */
class Ritm(val comenzi: List<String>, val ms: Long, val esecuri: Int)

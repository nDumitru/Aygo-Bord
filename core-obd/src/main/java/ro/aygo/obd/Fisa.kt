package ro.aygo.obd

/** Tot ce spune masina despre ea, dincolo de datele live. Fiecare camp e null daca masina nu a raspuns. */
class Fisa(
    val sasiu: String?, val calibrare: String?, val suma: String?, val standard: Int?,
    /** Distanta parcursa cu martorul motor aprins. */
    val kmMartor: Int?,
    val monitoare: List<Monitor>, val sonde: List<Sonda>
) {
    /** Un test intern din modul 06, cu limita lui. */
    class Monitor(val test: Int, val componenta: Int, val valoare: Int, val limita: Int, val maxim: Boolean) {
        val trecut get() = if (maxim) valoare <= limita else valoare >= limita
    }
    /** Un rezultat din modul 05. [test]: 1/2 praguri, 7/8 tensiune minima/maxima, 5/6 timpi de comutare, 9 timp intre treceri. */
    class Sonda(val sonda: Int, val test: Int, val valoare: Double, val unitate: String)

    companion object {
        /** Numerele anuntate ca acceptate la modurile 05, 06 si 09 (masca e dupa al treilea octet). */
        fun masca(r: String, mod: Int): List<Int> = Raspuns.mesaje(r).firstOrNull { it.size >= 7 && it[0] == mod + 0x40 && it[1] == 0 }
            ?.let { m -> (0 until 31).filter { m[3 + it / 8] shr (7 - it % 8) and 1 == 1 }.map { it + 1 } } ?: emptyList()

        /** Text trimis pe bucati de 4 litere: 49 02 01 .. .. .. .. */
        fun text(r: String, tip: Int): String? {
            val m = Raspuns.mesaje(r).filter { it.size > 3 && it[0] == 0x49 && it[1] == tip }
            if (m.isEmpty()) return null
            val o = if (m.size == 1) m[0].drop(3) else m.sortedBy { it[2] }.flatMap { it.drop(3) }
            return o.filter { it in 0x20..0x7E }.map { it.toChar() }.joinToString("").trim().ifEmpty { null }
        }
        fun suma(r: String): String? = Raspuns.mesaje(r).firstOrNull { it.size >= 7 && it[0] == 0x49 && it[1] == 6 }?.drop(3)?.take(4)?.joinToString("") { "%02X".format(it) }
        fun monitor(r: String): List<Monitor> = Raspuns.mesaje(r).filter { it.size >= 7 && it[0] == 0x46 && it[1] != 0 }
            .map { Monitor(it[1], it[2] and 127, it[3] * 256 + it[4], it[5] * 256 + it[6], it[2] and 128 == 0) }
        fun sonda(r: String): Sonda? = Raspuns.mesaje(r).firstOrNull { it.size >= 4 && it[0] == 0x45 && it[1] in 1..10 }?.let {
            when (it[1]) {
                1, 2, 3, 4, 7, 8 -> Sonda(it[2], it[1], it[3] * 0.005, "V")
                5, 6 -> Sonda(it[2], it[1], it[3] * 0.004, "s")
                else -> Sonda(it[2], it[1], it[3] * 0.04, "s")
            }
        }
    }
}

package ro.aygo.obd

/** Versiunile din etichetele GitHub, pentru butonul Update. */
object Versiuni {
    /** Doar versiunea de la inceputul etichetei: "v0.7.0_v1.3.0" (tableta + Windows in acelasi release) = 0.7.0. */
    fun numere(v: String): List<Int> =
        Regex("^[vV]?([0-9]+(?:\\.[0-9]+)*)").find(v.trim())?.groupValues?.get(1)?.split('.')?.map { it.toIntOrNull() ?: 0 } ?: listOf(0)

    /** "0.10" > "0.9": comparare pe numere, nu pe text. */
    fun maiNoua(a: String, b: String): Boolean {
        val x = numere(a); val y = numere(b)
        for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }; if (d != 0) return d > 0 }
        return false
    }

    /** Ce se arata: "0.7.0" din "v0.7.0_v1.3.0". */
    fun nume(v: String): String = numere(v).joinToString(".")
}

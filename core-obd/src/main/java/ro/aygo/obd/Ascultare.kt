package ro.aygo.obd

/**
 * Cadrele prinse in modul „doar ascultare” (ATMA, antete pornite, fara spatii): 3 octeti de antet, datele, suma de control.
 * Cererea vine de la tester (sursa F1 pe pozitia 3: 68 6A F1 la ISO 9141, 8x/Cx 33 sau 10 F1 la KWP);
 * raspunsul vine catre tester (48 6B la ISO 9141, 8x F1 10 la KWP).
 */
object Ascultare {
    private fun octeti(l: String): IntArray? {
        val s = l.trim().uppercase()
        if (s.length < 10 || s.length % 2 != 0 || !Regex("[0-9A-F]+").matches(s)) return null
        return s.chunked(2).map { it.toInt(16) }.toIntArray()
    }
    /** „21E1”, „0101”, „03”: serviciul si primul octet cerut; null daca nu e o cerere. */
    fun cerere(l: String): String? {
        val b = octeti(l) ?: return null
        if (b[2] != 0xF1) return null
        return b.copyOfRange(3, b.size - 1).take(2).joinToString("") { "%02X".format(it) }.ifEmpty { null }
    }
    /** „61E1” si octetii de date de dupa el (fara suma de control); null daca nu e un raspuns. */
    fun raspuns(l: String): Pair<String, List<Int>>? {
        val b = octeti(l) ?: return null
        if (!(b[0] == 0x48 || b[1] == 0xF1) || b[2] == 0xF1) return null
        val p = b.copyOfRange(3, b.size - 1)
        if (p.size < 2) return null
        return "%02X%02X".format(p[0], p[1]) to p.drop(2)
    }
}

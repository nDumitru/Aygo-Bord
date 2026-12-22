package ro.aygo.obd

/** Desface raspunsurile unui ELM327 cu ATE0 ATL0 ATS0 ATH0. Fara Android, ca sa poata fi testat pe calculator. */
object Raspuns {
    private val HEX = Regex("[0-9A-F]+")
    private val ERORI = listOf("NO DATA", "UNABLE TO CONNECT", "CAN ERROR", "BUS ERROR", "BUS BUSY", "BUFFER FULL", "DATA ERROR", "STOPPED", "FB ERROR", "RX ERROR", "LV RESET", "ACT ALERT", "ERR")

    /** null daca adaptorul a raspuns cu date, altfel eroarea lui. */
    fun eroare(r: String): String? {
        val s = r.uppercase()
        if (s.trim() == "?") return "?"
        if (Regex("BUS INIT[^\\r\\n]*ERROR").containsMatchIn(s)) return "BUS INIT ERROR"
        ERORI.firstOrNull { s.contains(it) }?.let { return it }
        return null
    }

    /** Mesajele din raspuns, ca octeti; bucatile CAN "0:", "1:" sunt lipite si taiate la lungimea anuntata. */
    fun mesaje(r: String): List<IntArray> {
        val gata = ArrayList<IntArray>()
        var lungime = -1
        var lipit: StringBuilder? = null
        fun inchide() {
            val l = lipit ?: return
            var o = octeti(l.toString())
            if (lungime in 1 until o.size) o = o.copyOf(lungime)
            if (o.isNotEmpty() && (lungime < 0 || o.size >= lungime)) gata.add(o) // un mesaj incomplet nu se ghiceste
            lipit = null; lungime = -1
        }
        for (brut in r.uppercase().split('\r', '\n')) {
            var s = brut.replace(" ", "").replace(">", "")
            s = s.replace(Regex("^SEARCHING\\.*"), "").replace(Regex("^BUSINIT:?\\.*(OK)?"), "")
            if (s.isEmpty()) continue
            if (s.length > 2 && s[1] == ':') {
                if (!HEX.matches(s.substring(2)) || !HEX.matches(s.substring(0, 1))) continue
                if (s[0] == '0') { val n = lungime; if (lipit != null) inchide(); lungime = n; lipit = StringBuilder() }
                lipit?.append(s, 2, s.length)
            } else if (s.length == 3 && HEX.matches(s)) { inchide(); lungime = s.toInt(16) }
            else if (HEX.matches(s) && s.length % 2 == 0) { inchide(); gata.add(octeti(s)) }
        }
        inchide()
        return gata
    }
    private fun octeti(s: String) = IntArray(s.length / 2) { s.substring(2 * it, 2 * it + 2).toInt(16) }

    /** Valorile pentru una sau mai multe PID-uri cerute odata in modul 01. */
    fun valori(r: String, cerute: List<Pid>): Map<Pid, Double> {
        val v = HashMap<Pid, Double>()
        for (m in mesaje(r)) {
            if (m.isEmpty() || m[0] != 0x41) continue
            var i = 1
            while (i < m.size) {
                val p = cerute.firstOrNull { it.cod == m[i] } ?: break
                if (i + 1 + p.octeti > m.size) break
                p.decodeaza(m.copyOfRange(i + 1, i + 1 + p.octeti))?.let { if (p !in v) v[p] = it }
                i += 1 + p.octeti
            }
        }
        return v
    }

    /** PID-urile anuntate ca acceptate la 0100, 0120, 0140; raspunsurile mai multor calculatoare se aduna. */
    fun acceptate(r: String, baza: Int): Set<Int> {
        val s = sortedSetOf<Int>()
        for (m in mesaje(r)) if (m.size >= 6 && m[0] == 0x41 && m[1] == baza)
            for (i in 0 until 32) if (m[2 + i / 8] shr (7 - i % 8) and 1 == 1) s.add(baza + 1 + i)
        return s
    }

    /** Coduri de eroare din modurile 03, 07, 0A. Pe CAN primul octet dupa 43 este numarul lor; pe linia K nu exista. */
    fun dtc(r: String, mod: Int, can: Boolean): List<String> {
        val l = LinkedHashSet<String>()
        for (m in mesaje(r)) {
            if (m.isEmpty() || m[0] != mod + 0x40) continue
            var i = if (can) 2 else 1
            val sfarsit = if (can && m.size > 1) minOf(m.size, 2 + 2 * m[1]) else m.size
            while (i + 1 < sfarsit) { cod(m[i], m[i + 1])?.let { l.add(it) }; i += 2 }
        }
        return l.toList()
    }
    fun cod(a: Int, b: Int): String? = if (a == 0 && b == 0) null else "PCBU"[a shr 6].toString() + (a shr 4 and 3) + "%X%02X".format(a and 15, b)

    /** Modul 02: raspunsul are PID-ul, numarul cadrului si apoi datele. */
    fun inghetat(r: String, p: Pid): Double? = mesaje(r).firstOrNull { it.size >= 3 + p.octeti && it[0] == 0x42 && it[1] == p.cod }?.let { p.decodeaza(it.copyOfRange(3, 3 + p.octeti)) }
    fun inghetatCod(r: String): String? = mesaje(r).firstOrNull { it.size >= 5 && it[0] == 0x42 && it[1] == 2 }?.let { cod(it[3], it[4]) }

    /** "14.1V", "14.1" sau "ATRV 14.1V" */
    fun tensiune(r: String): Double? = Regex("(\\d{1,2}\\.\\d{1,2})\\s*V?").find(r.uppercase())?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it in 5.0..20.0 }
}

/** Raspunsul la 0101: martorul de motor, numarul de erori si testele interne. */
class Stare0101(val mil: Boolean, val erori: Int, val teste: List<Test>) {
    class Test(val nume: String, val complet: Boolean)
    companion object {
        private val CONTINUE = listOf("MISFIRE", "FUEL", "COMP")
        private val ALTELE = listOf("CAT", "HCAT", "EVAP", "AIR", "AC", "O2", "O2H", "EGR")
        fun din(r: String): Stare0101? {
            val m = Raspuns.mesaje(r).filter { it.size >= 6 && it[0] == 0x41 && it[1] == 1 }.ifEmpty { return null }
            val x = m.maxByOrNull { (it[2] and 127) * 2 + (it[2] shr 7) }!!
            val t = ArrayList<Test>()
            for (i in 0..2) if (x[3] shr i and 1 == 1) t.add(Test(CONTINUE[i], x[3] shr (4 + i) and 1 == 0))
            if (x[3] and 8 == 0) for (i in 0..7) if (x[4] shr i and 1 == 1) t.add(Test(ALTELE[i], x[5] shr i and 1 == 0))
            return Stare0101(m.any { it[2] and 128 != 0 }, m.sumOf { it[2] and 127 }, t)
        }
    }
}

package ro.aygo.obd

/**
 * Ce a aflat aplicatia despre masina la invatarea completa:
 * [linii] = cifra liniei (ATSP) -> ms pana la primul raspuns, null = tace;
 * [std] = valorile standard acceptate; [tacute] = comenzi la care masina nu raspunde niciodata (nu se mai intreaba);
 * [toyota] = citirile proprii Toyota (21xx) care raspund, cu numarul de octeti, fara cele care oglindesc modul 01;
 * [oglinda] = 21xx repeta modul 01 (2100 = 0100); [calibrare] = codul calculatorului (0904), ca sa stim cand s-a schimbat.
 */
class Profil(val linii: Map<String, Long?>, val std: Set<Int>, val tacute: Set<String>, val toyota: Map<Int, Int>, val oglinda: Boolean, val calibrare: String?, val t: Long) {
    /** Cea mai rapida linie care raspunde. */
    val linieBuna: String? get() = linii.filterValues { it != null }.minByOrNull { it.value!! }?.key

    fun text() = listOf(
        "v=1", "t=$t",
        "linii=" + linii.entries.joinToString(",") { it.key + ":" + (it.value?.toString() ?: "-") },
        "std=" + std.sorted().joinToString(",") { "%02X".format(it) },
        "tacute=" + tacute.joinToString(","),
        "toyota=" + toyota.entries.joinToString(",") { "%02X:%d".format(it.key, it.value) },
        "oglinda=" + (if (oglinda) 1 else 0),
        "calibrare=" + (calibrare ?: "")).joinToString("\n")

    companion object {
        fun din(s: String): Profil? = try {
            val m = s.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
            if (m["v"] != "1") null else {
                fun lista(k: String) = m[k].orEmpty().split(',').filter { it.isNotBlank() }
                Profil(
                    lista("linii").associateTo(LinkedHashMap()) { it.substringBefore(':') to it.substringAfter(':').toLongOrNull() },
                    lista("std").map { it.toInt(16) }.toSet(),
                    lista("tacute").toSet(),
                    lista("toyota").associateTo(LinkedHashMap()) { it.substringBefore(':').toInt(16) to it.substringAfter(':').toInt() },
                    m["oglinda"] == "1", m["calibrare"]?.ifBlank { null }, m["t"]!!.toLong())
            }
        } catch (e: RuntimeException) { null }
    }
}

/**
 * O potrivire gasita intr-o citire Toyota: octetul [poz] (sau perechea, [lat] = 2) urmeaza valoarea standard [ce]
 * dupa formula ce = a * octet + b, cu corelatia [r] pe [n] probe. [bit] >= 0: un singur bit urmeaza un semnal pornit/oprit (A/C).
 */
class Gasit(val id: Int, val poz: Int, val lat: Int, val ce: String, val a: Double, val b: Double, val r: Double, val n: Int, val bit: Int = -1) {
    val sigur get() = kotlin.math.abs(r) >= 0.99 && n >= 100
    fun text() = "21%02X ".format(id) + (if (bit >= 0) "octet $poz bit $bit = $ce" else "octet $poz" + (if (lat == 2) "-${poz + 1}" else "") + " = $ce ≈ %.4f·x %+.2f".format(java.util.Locale.ROOT, a, b)) + " (r %.3f, %d probe)".format(java.util.Locale.ROOT, r, n)
}

/** Cauta singura ce inseamna octetii unei citiri Toyota, comparandu-i cu valorile standard citite in acelasi timp. */
object Corelare {
    const val PRAG = 0.97

    fun cauta(id: Int, probe: List<Pair<IntArray, Map<String, Double>>>, min: Int = 30): List<Gasit> {
        if (probe.size < min) return emptyList()
        val lung = probe.minOf { it.first.size }
        val chei = probe.flatMap { it.second.keys }.toSortedSet()
        val l = ArrayList<Gasit>()
        for (poz in 0 until lung) for (lat in 1..2) {
            if (poz + lat > lung) continue
            for (k in chei) {
                if (k == "AC") continue
                val xy = probe.mapNotNull { (b, m) -> m[k]?.let { (if (lat == 1) b[poz] else b[poz] * 256 + b[poz + 1]).toDouble() to it } }
                if (xy.size < min) continue
                potrivire(xy)?.let { (a, bb, r) -> if (kotlin.math.abs(r) >= PRAG) l.add(Gasit(id, poz, lat, k, a, bb, r, xy.size)) }
            }
            // un bit care urmeaza butonul A/C (cand soferul l-a folosit in ambele stari)
            if (lat == 1) for (bit in 0..7) {
                val p = probe.mapNotNull { (b, m) -> m["AC"]?.let { ((b[poz] shr bit) and 1) to (if (it >= 0.5) 1 else 0) } }
                if (p.size < min || p.count { it.second == 1 } < 5 || p.count { it.second == 0 } < 5) continue
                if (p.map { it.first }.distinct().size < 2) continue
                val bun = p.count { it.first == it.second }.toDouble() / p.size
                if (bun >= 0.95) l.add(Gasit(id, poz, 1, "AC", 1.0, 0.0, bun, p.size, bit))
            }
        }
        // pe aceiasi octeti ramane doar potrivirea cea mai buna: valorile care doar merg impreuna cu ea (viteza cu turatia,
        // presiunea cu clapeta) cad; perechea bate octetul singur numai daca e vizibil mai buna (altfel al doilea octet sta pe loc)
        val bune = l.filter { it.bit < 0 }.sortedWith(compareByDescending<Gasit> { kotlin.math.abs(it.r) + (if (it.lat == 1) 1e-9 else 0.0) }.thenBy { it.lat })
        val ales = ArrayList<Gasit>()
        for (g in bune) if (ales.none { a -> g.poz < a.poz + a.lat && a.poz < g.poz + g.lat }) ales.add(g)
        val biti = l.filter { it.bit >= 0 }.groupBy { it.poz to it.bit }.values.map { g -> g.maxBy { it.r } }
        return (ales + biti).sortedByDescending { kotlin.math.abs(it.r) }
    }

    /** Dreapta y = a*x + b si corelatia r; null cand x sau y stau pe loc. */
    private fun potrivire(xy: List<Pair<Double, Double>>): Triple<Double, Double, Double>? {
        val n = xy.size; val mx = xy.sumOf { it.first } / n; val my = xy.sumOf { it.second } / n
        var sxx = 0.0; var syy = 0.0; var sxy = 0.0
        for ((x, y) in xy) { sxx += (x - mx) * (x - mx); syy += (y - my) * (y - my); sxy += (x - mx) * (y - my) }
        if (sxx < 1e-9 || syy < 1e-9) return null
        val a = sxy / sxx
        return Triple(a, my - a * mx, sxy / Math.sqrt(sxx * syy))
    }
}

/**
 * Valorile standard citite chiar langa o citire Toyota (in aceeasi sutime de secunda, nu din proba cea mai apropiata),
 * pastrate cu ea: presiunea sau clapeta se schimba mult intr-o secunda si altfel potrivirea iese slaba.
 */
object Pereche {
    /** Mereu presiunea si clapeta; pe rand sarcina sau avansul, ca citirea sa nu tina linia prea mult. */
    fun insotitori(rand: Int, acc: Set<Int>): List<Pid> =
        (listOf(Pid.MAP, Pid.THROTTLE) + (if (rand % 2 == 0) Pid.LOAD else Pid.TIMING)).filter { it.cod in acc }
    fun text(m: Map<String, Double>): String = m.entries.joinToString(";") { (k, v) -> k + "=" + String.format(java.util.Locale.ROOT, "%.3f", v).trimEnd('0').trimEnd('.') }
    fun din(s: String?): Map<String, Double> {
        if (s.isNullOrBlank()) return emptyMap()
        val nume = Pid.values().map { it.name }.toSet() + "AC"
        return s.split(';').mapNotNull { p -> val k = p.substringBefore('=', ""); p.substringAfter('=', "").toDoubleOrNull()?.takeIf { k in nume }?.let { k to it } }.toMap()
    }
}

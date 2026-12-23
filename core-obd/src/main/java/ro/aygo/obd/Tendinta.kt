package ro.aygo.obd

/** O valoare a unui drum: cand a inceput drumul (ms) si cat a iesit. */
class Punct(val t: Long, val v: Double)

/**
 * Cum a evoluat o valoare de la un drum la altul: cate drumuri au masuratoarea, ultima valoare, media drumurilor din ultimele
 * 30 de zile si cat se schimba pe luna (din dreapta potrivita prin toate punctele; null cand sunt prea putine sau prea apropiate in timp).
 */
class Evolutie(val n: Int, val ultim: Double, val medie30: Double, val peLuna: Double?, val a: Double?, val b: Double?) {
    /** Valoarea dreptei de tendinta la momentul [t] (ms); null cand nu exista dreapta. */
    fun dreapta(t: Long): Double? = if (a == null || b == null) null else a * t + b
}

/** O urma de pastrat: consumul, incarcarea, corectia de benzina, ralantiul si incalzirea, drum cu drum. */
enum class Urma(val unitate: String, val zecimale: Int, val scara: Double) {
    CONSUM("l/100", 1, 4.0), INCARCARE("V", 2, 1.5), CORECTIE("%", 1, 20.0), RALANTI("rpm", 0, 300.0), STABILITATE("rpm", 0, 80.0), INCALZIRE("min", 1, 15.0)
}

/** 0 = bine, 1 = de urmarit, 2 = problema. */
object Tendinta {
    const val LUNA = 30L * 24 * 3600 * 1000
    /** O tendinta pe luna se spune doar din cel putin atatea drumuri, intinse pe cel putin o saptamana. */
    const val MIN_PUNCTE = 5
    const val MIN_ZILE = 7L

    fun evolutie(p: List<Punct>, acum: Long): Evolutie? {
        if (p.isEmpty()) return null
        val s = p.sortedBy { it.t }
        val recente = s.filter { acum - it.t <= LUNA }.ifEmpty { listOf(s.last()) }
        var a: Double? = null; var b: Double? = null
        if (s.size >= MIN_PUNCTE && s.last().t - s.first().t >= MIN_ZILE * 24 * 3600 * 1000) {
            val n = s.size; val mx = s.sumOf { it.t.toDouble() } / n; val my = s.sumOf { it.v } / n
            var sxx = 0.0; var sxy = 0.0
            for (x in s) { sxx += (x.t - mx) * (x.t - mx); sxy += (x.t - mx) * (x.v - my) }
            if (sxx > 0) { a = sxy / sxx; b = my - a * mx }
        }
        return Evolutie(s.size, s.last().v, recente.map { it.v }.average(), a?.let { it * LUNA }, a, b)
    }

    /**
     * Verdictul, dupa praguri orientative pentru un motor pe benzina ca 1KR-FE:
     * incarcarea in mers sub 13,2 V e de urmarit, sub 12,8 V sau peste 15,2 V problema; corectia totala peste ±10% de urmarit, peste ±15% problema
     * (sau daca se muta cu peste 3% pe luna); ralantiul cald in afara 650-1000 rpm sau imprastiat cu peste 60 rpm; incalzirea peste 15 min
     * (termostat ramas deschis); consumul care urca cu peste 10% pe luna.
     */
    fun verdict(u: Urma, e: Evolutie): Int {
        val m = e.medie30; val l = e.peLuna
        return when (u) {
            Urma.INCARCARE -> if (m < 12.8 || m > 15.2) 2 else if (m < 13.2 || (l != null && l < -0.2)) 1 else 0
            Urma.CORECTIE -> if (Math.abs(m) > 15) 2 else if (Math.abs(m) > 10 || (l != null && Math.abs(l) > 3)) 1 else 0
            Urma.RALANTI -> if (m < 600 || m > 1100) 2 else if (m < 650 || m > 1000) 1 else 0
            Urma.STABILITATE -> if (m > 100) 2 else if (m > 60) 1 else 0
            Urma.INCALZIRE -> if (m > 25) 2 else if (m > 15 || (l != null && l > 2)) 1 else 0
            Urma.CONSUM -> if (l != null && m > 0 && l / m > 0.10) 1 else 0
        }
    }
}

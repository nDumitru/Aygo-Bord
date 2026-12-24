package ro.aygo.obd

/**
 * Consumul de benzina, calculat din aerul care intra in motor (Aygo 1.0 nu are debitmetru, deci din presiunea din admisie).
 * Benzina = aer / 14,7, corectata cu STFT si LTFT (cat adauga sau scade calculatorul motorului).
 * Clima nu se adauga separat: cu compresorul pornit intra deja mai mult aer, deci e inclusa.
 * Estimare: pe moment ±10-15%; corectia invatata la plinuri (in aplicatie) o aduce aproape de pompa.
 */
object Consum {
    /** Litri, motorul 1KR-FE. */
    const val CILINDREE = 0.998
    /** Cat din cilindree se umple efectiv (randament volumetric), presupus. */
    const val UMPLERE = 0.80
    const val AER_BENZINA = 14.7
    /** Densitatea benzinei, g/L. */
    const val DENSITATE = 745.0

    /** Aerul intrat, g/s, din presiune (kPa) si temperatura aerului (°C). */
    fun aer(rpm: Double, map: Double, iat: Double): Double = rpm / 120 * CILINDREE * UMPLERE * map * 28.97 / (8.314 * (iat + 273.15))

    /** Litri pe ora; null cand lipsesc datele. [taiata] = injectia oprita la frana de motor: 0. */
    fun litriPeOra(rpm: Double, maf: Double?, map: Double?, iat: Double?, stft: Double?, ltft: Double?, taiata: Boolean): Double? {
        if (rpm < 300 || taiata) return 0.0
        val a = maf ?: if (map == null || iat == null) return null else aer(rpm, map, iat)
        return a / AER_BENZINA * (1 + ((stft ?: 0.0) + (ltft ?: 0.0)) / 100) / DENSITATE * 3600
    }

    /**
     * Frana de motor: in mers, turatie peste 1 200, accelerația ridicata (clapeta la pozitia de repaus) si sonda lambda saraca (sub 0,1 V).
     * Pe Aygo, in jurnal, sonda cade la 0 V in aceste momente: injectia e oprita.
     */
    fun taiereInjectie(viteza: Double?, rpm: Double?, clapeta: Double?, clapetaRepaus: Double?, o2: Double?): Boolean =
        viteza != null && rpm != null && clapeta != null && clapetaRepaus != null && o2 != null &&
            viteza > 10 && rpm > 1200 && clapeta <= clapetaRepaus + 0.8 && o2 < 0.1

    /** L/100 km; null sub 5 km/h (pe loc se arata L/h). */
    fun la100(litriPeOra: Double, viteza: Double): Double? = if (viteza < 5) null else litriPeOra / viteza * 100

    /** Rezervorul Aygo 1.0 (2006), dupa cartea tehnica; rezerva e inclusa in ei. */
    const val REZERVOR = 35.0
    /** Bordul arata benzina in 6 linii, nu cu ac. */
    const val LINII = 6
    private const val PE_LINIE = REZERVOR / LINII
    /** Cate linii aprinse arata bordul pentru [litri]: o linie se stinge abia cand portiunea ei s-a golit toata. */
    fun linii(litri: Double): Int = Math.ceil(litri / PE_LINIE - 1e-6).toInt().coerceIn(0, LINII)
    /** Ce inseamna [n] linii vazute in bord: mijlocul portiunii celei de sus, rotunjit la 0,1 L. */
    fun litriDinLinii(n: Int): Double = Math.round((n.coerceIn(0, LINII) - 0.5).coerceAtLeast(0.25) * PE_LINIE * 10) / 10.0
    /** Benzina dupa ce s-au pus [pusi] litri peste [inainte] (null daca nu se stia cat era), fara sa treaca de rezervor. */
    fun dupaAlimentare(inainte: Double?, pusi: Double): Double? = inainte?.let { Math.round((it + pusi).coerceIn(0.0, REZERVOR) * 10) / 10.0 }
    /** La plin: cat de mult difera consumul real de cel calculat. [pusi] la plin plus [pusIntre] litri pusi de la plinul trecut, fata de [calc] litri socotiti. */
    fun factorPlin(pusi: Double, pusIntre: Double, calc: Double, aFostPlin: Boolean): Double? {
        if (!aFostPlin || calc <= 5) return null
        val f = (pusi + pusIntre) / calc
        return if (f in 0.5..2.0) Math.round(f * 1000) / 1000.0 else null
    }
    /** Km pana se goleste rezervorul, la consumul [l100] (l/100 km). */
    fun autonomie(litri: Double, l100: Double): Double? = if (l100 <= 0) null else litri / l100 * 100
    /**
     * Consumul mediu (l/100 km) din drumuri, cele mai noi primele: (km, litri masurati sau null).
     * Se iau doar drumurile de peste 2 km cu benzina masurata, pana se strang ~300 km; sub 20 km nu se stie.
     */
    fun consumMediu(drumuri: List<Pair<Double, Double?>>): Double? {
        var km = 0.0; var l = 0.0
        for ((k, x) in drumuri) { if (x == null || k <= 2) continue; if (km >= 300) break; km += k; l += x }
        return if (km < 20) null else l / km * 100
    }
}

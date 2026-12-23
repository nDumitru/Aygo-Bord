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
}

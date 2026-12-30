package ro.aygo.obd

/**
 * Pe linia K fiecare intrebare ia ~0,25 s, deci o tura e: turatia, viteza si O SINGURA cerere in plus (~0,75 s).
 * Cererea in plus e cea mai intarziata fata de cat de des o vrem; cele necitite inca vin primele, in ordinea data.
 */
class Planificator<K : Any>(private val dorit: (K) -> Long) {
    private val ultima = HashMap<K, Long>()

    fun alege(t: Long, candidate: List<K>): K? = candidate.maxByOrNull { k ->
        val u = ultima[k] ?: return@maxByOrNull Double.MAX_VALUE
        (t - u).toDouble() / dorit(k)
    }

    fun facut(k: K, t: Long) { ultima[k] = t }

    companion object {
        /** Cat de des vrem fiecare valoare (ms): presiunea si clapeta pentru consum, corectia scurta, restul mai rar. */
        fun dorit(p: Pid): Long = when (p) {
            Pid.MAP, Pid.MAF -> 3000
            Pid.THROTTLE -> 6000
            Pid.STFT -> 10000
            else -> if (p.ritm == 2) 20000 else 60000
        }
        /** Semnalele Toyota: E8 (clapeta inchisa, injectie taiata) des; E4 si observarea pentru invatare rar. */
        const val E8 = 3000L
        const val E4 = 20000L
        const val OBSERVARE = 30000L
    }
}

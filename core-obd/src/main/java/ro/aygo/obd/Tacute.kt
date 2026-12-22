package ro.aygo.obd

/**
 * PID-uri pe care calculatorul motorului le anunta ca acceptate, dar la care nu raspunde.
 * Dupa [PRAG] lipsuri la rand un PID se sare [PAUZA] ms, ca ciclul de citire sa ramana rapid; apoi se incearca iar.
 * Daca tace din nou, se sare imediat inca o pauza. Un singur raspuns il readuce la normal.
 */
class Tacute {
    companion object { const val PRAG = 5; const val PAUZA = 300000L }
    private val lipsuri = HashMap<Pid, Int>()
    private val panaLa = HashMap<Pid, Long>()

    fun sare(p: Pid, t: Long): Boolean = (panaLa[p] ?: 0L) > t
    fun filtru(l: List<Pid>, t: Long): List<Pid> = l.filter { !sare(it, t) }

    /** [cerute] au fost intrebate la momentul [t]; [primite] au raspuns. */
    fun noteaza(cerute: Collection<Pid>, primite: Set<Pid>, t: Long) {
        for (p in cerute) {
            if (p in primite) { lipsuri.remove(p); panaLa.remove(p); continue }
            val n = (lipsuri[p] ?: 0) + 1; lipsuri[p] = n
            if (n >= PRAG) panaLa[p] = t + PAUZA
        }
    }
    /** Ce se sare acum, pentru jurnal. */
    fun sarite(t: Long): List<Pid> = panaLa.filterValues { it > t }.keys.toList()
}

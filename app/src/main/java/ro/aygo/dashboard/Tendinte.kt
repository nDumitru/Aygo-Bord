package ro.aygo.dashboard

import android.content.Context
import ro.aygo.analize.Analiza
import ro.aygo.date.Baza
import ro.aygo.obd.Punct
import ro.aygo.obd.Urma
import java.io.File

/**
 * Valorile fiecarui drum pentru tendinte. Un drum terminat nu se mai schimba, asa ca se socoteste o singura data
 * si se pastreaza in tendinte.txt (o linie: id;inceput;cele 6 valori, gol = lipsa). Drumurile sterse ies si de aici.
 */
object UrmeDrum {
    private const val FISIER = "tendinte.txt"
    private const val ANTET = "aygo-tendinte 1"

    fun toate(c: Context): Map<Urma, List<Punct>> {
        val f = File(c.filesDir, FISIER)
        val vechi = HashMap<Long, List<String>>()
        if (f.exists()) f.readLines().takeIf { it.firstOrNull() == ANTET }?.drop(1)?.forEach { l -> val p = l.split(';'); if (p.size == 2 + Urma.values().size) p[0].toLongOrNull()?.let { vechi[it] = p } }
        val baza = Baza.ia(c); val acum = System.currentTimeMillis()
        val linii = ArrayList<List<String>>(); val deAcum = ArrayList<List<String>>()
        for (d in baza.drumuri()) {
            val gata = acum - d.sfarsit > 10 * 60000L // drumul de acum se mai schimba: se socoteste, dar nu se pastreaza
            val p = vechi[d.id] ?: run {
                val a = runCatching { Analiza.drum(baza.serie(d.id, Analiza.COLOANE, 20000)) }.getOrNull()
                val v = arrayOfNulls<Double>(Urma.values().size)
                if (d.km >= 2 && d.litri != null && d.litri > 0) v[Urma.CONSUM.ordinal] = d.litri / d.km * 100
                v[Urma.INCARCARE.ordinal] = a?.voltMediu; v[Urma.CORECTIE.ordinal] = a?.corectie
                v[Urma.RALANTI.ordinal] = a?.ralanti?.first; v[Urma.STABILITATE.ordinal] = a?.ralanti?.second
                v[Urma.INCALZIRE.ordinal] = a?.incalzire?.let { it / 60.0 }
                listOf(d.id.toString(), d.inceput.toString()) + v.map { it?.toString() ?: "" }
            }
            if (gata) linii.add(p) else deAcum.add(p)
        }
        if (linii.size != vechi.size || linii.any { !vechi.containsKey(it[0].toLong()) })
            runCatching { val t = File(c.filesDir, "$FISIER.nou"); t.writeText((listOf(ANTET) + linii.map { it.joinToString(";") }).joinToString("\n")); t.renameTo(f) }
        val toate = linii + deAcum
        val factor = Registru(c).factor
        return Urma.values().associateWith { u ->
            toate.mapNotNull { p -> p[2 + u.ordinal].toDoubleOrNull()?.let { Punct(p[1].toLong(), if (u == Urma.CONSUM) it * factor else it) } }.sortedBy { it.t }
        }
    }
}

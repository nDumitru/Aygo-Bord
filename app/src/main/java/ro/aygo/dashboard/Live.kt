package ro.aygo.dashboard

import android.content.Context
import android.os.SystemClock
import android.util.Log
import ro.aygo.date.Baza
import ro.aygo.obd.Pid
import ro.aygo.obd.Stare0101
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class Faza { OPRIT, FARA_ADAPTOR, CONECTARE, ESEC, FARA_CONTACT, ACTIV, REPAUS }

/** Ce se stie acum despre masina. Scris de firul OBD, citit de ecran. Nimic nu e inventat: ce lipseste ramane lipsa. */
object Live {
    @Volatile var faza = Faza.OPRIT
    @Volatile var detaliu = ""
    @Volatile var acceptate: Set<Int>? = null
    @Volatile var volt: Double? = null
    @Volatile var stare: Stare0101? = null
    @Volatile var elm = ""
    @Volatile var protocol = ""
    @Volatile var ritm = 0.0 // citiri pe secunda
    /** null = nescanat sau modul nu e acceptat de masina */
    @Volatile var memorate: List<String>? = null
    @Volatile var asteptare: List<String>? = null
    @Volatile var permanente: List<String>? = null
    @Volatile var cadru: Pair<String, Map<Pid, Double>>? = null
    @Volatile var scanat = 0L
    @Volatile var scaneaza = false
    @Volatile var alerta: String? = null
    /** true = merge, false = contact pus si motor oprit, null = nu se stie. Se schimba numai dupa turatia citita. */
    @Volatile var motor: Boolean? = null
    @Volatile var motorDin = 0L
    /** Cea mai mica tensiune vazuta in timpul ultimei porniri. */
    @Volatile var pornireVolt: Double? = null
    @Volatile var km = 0.0
    /** Operatia lunga in curs sau terminata de curand (inelul din diagnoza); null = nimic de aratat. */
    @Volatile var progres: ro.aygo.obd.Progres? = null
    /** Toate comenzile trimise de la pornirea aplicatiei, peste reconectari. */
    val statistica = ro.aygo.obd.Statistica()
    /** Cum e legat adaptorul (Bluetooth clasic, LE, Wi-Fi) si cifra liniei cu masina (ATDPN). */
    @Volatile var legatura = ""
    /** Modul „doar ascultare”: cate cadre au trecut pe linie si ce cereri s-au vazut (de ex. de la Techstream). */
    @Volatile var ascultate = 0
    val cereriVazute = java.util.concurrent.ConcurrentHashMap<String, Int>()
    @Volatile var linie = ""
    /** Consumul de acum, L/h, estimat si netezit; null cand nu se poate calcula. */
    @Volatile var lph: Double? = null
    @Volatile var inceput = 0L
    class V(val v: Double, val t: Long)
    val valori = ConcurrentHashMap<Pid, V>()
    /** Semnalele Toyota citite in mers (ToyotaSemnale: T_CLAPETA, T_TAIERE, T_E4). */
    val toyota = ConcurrentHashMap<String, V>()
    /** Pentru ecran: turatia si viteza proaspete; celelalte se citesc pe rand, cele lente (apa, aer, corectia lunga) rar. */
    fun afis(p: Pid): Double? = v(p, when (p.ritm) { 1 -> 5000L; 2 -> 30000L; else -> 90000L })
    fun toyota(n: String, vechime: Long = 20000): Double? = toyota[n]?.takeIf { SystemClock.elapsedRealtime() - it.t < vechime }?.v
    val extreme = ConcurrentHashMap<Pid, Pair<Double, Double>>()
    /** Ultimele 3 minute, pentru graficul live. */
    val coada = ArrayDeque<Baza.Proba>()

    fun v(p: Pid, vechime: Long = 12000): Double? = valori[p]?.takeIf { SystemClock.elapsedRealtime() - it.t < vechime }?.v
    /** true = calculatorul masinii a spus ca nu are acest parametru */
    fun neacceptat(p: Pid): Boolean = acceptate?.let { p.cod !in it } ?: false
    /** Calculatorul inca nu raspunde, dar alternatorul incarca: motorul merge sigur. */
    val incarca: Boolean get() = (volt ?: 0.0) >= 13.4
    val erori: Int get() = stare?.erori ?: memorate?.size ?: 0
    fun goleste() { valori.clear(); acceptate = null; volt = null; stare = null; ritm = 0.0; lph = null; motor = null; alerta = null }
}

/** Jurnalul legaturii cu adaptorul: files/obd-jurnal.txt */
object JurnalObd {
    private var f: File? = null
    private val z = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private val ultimele = ArrayDeque<String>()
    @Volatile var amanuntit = true
    @Synchronized fun scrie(c: Context, s: String) {
        Log.i("AOD", s)
        val l = z.format(Date()) + "  " + s
        ultimele.addLast(l); if (ultimele.size > 150) ultimele.removeFirst()
        try {
            val x = f ?: File(c.getExternalFilesDir(null), "obd-jurnal.txt").also { f = it }
            if (x.length() > 600000) { val v = File(x.parentFile, "obd-jurnal-vechi.txt"); v.delete(); x.renameTo(v) }
            x.appendText(l + "\n")
        } catch (e: IOException) { }
    }
    @Synchronized fun text() = ultimele.joinToString("\n")
    private val MAC = Regex("(?i)\\b([0-9A-F]{2}:){5}[0-9A-F]{2}\\b")
    private val VIN = Regex("(?i)(VIN\\W{0,3})([A-HJ-NPR-Z0-9]{17})")
    /** In fisierul salvat (care poate fi trimis cuiva) adresele Bluetooth pastreaza doar ultimii doi octeti, iar seria de sasiu doar ultimele 4 caractere. */
    fun curata(s: String): String = VIN.replace(MAC.replace(s) { "xx:xx:xx:xx:" + it.value.takeLast(5) }) { it.groupValues[1] + "*************" + it.groupValues[2].takeLast(4) }
    /** Copiaza jurnalele (OBD si radio, cu cele vechi) intr-un singur fisier in rapoarte; il intoarce. */
    @Synchronized fun salveaza(c: Context): File {
        val d = c.getExternalFilesDir(null); val r = File(d, "rapoarte").apply { mkdirs() }
        val o = File(r, "jurnal_" + SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date()) + ".txt")
        o.bufferedWriter().use { w ->
            for (n in listOf("obd-jurnal-vechi.txt", "obd-jurnal.txt", "jurnal-vechi.txt", "jurnal.txt")) {
                val x = File(d, n); if (!x.exists()) continue
                w.write("===== $n (${x.length() / 1024} kB) =====\n"); x.forEachLine { w.write(curata(it)); w.write("\n") }
            }
        }
        return o
    }
}

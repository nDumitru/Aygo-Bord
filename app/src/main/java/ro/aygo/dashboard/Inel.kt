package ro.aygo.dashboard

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.widget.ScrollView
import android.widget.TextView
import ro.aygo.date.Baza
import ro.aygo.obd.Corelare
import ro.aygo.obd.Elm
import ro.aygo.obd.Linie
import ro.aygo.obd.Pid
import ro.aygo.obd.Ritm
import java.util.Locale

/** Timp scurt: „42 s”, „3:05”, „1:02:10”. */
fun durataScurta(ms: Long): String {
    val s = (ms + 500) / 1000
    return when { s < 60 -> "$s s"; s < 3600 -> "%d:%02d".format(s / 60, s % 60); else -> "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) }
}

/** Ce inseamna o comanda trimisa masinii sau adaptorului, pe intelesul soferului. */
fun ceEste(c: Context, cmd: String, ro: Boolean): String {
    val k = cmd.substringAfterLast(' ')
    fun t(a: String, b: String) = if (ro) a else b
    return when {
        k.isEmpty() -> ""
        k in setOf("0100", "0120", "0140") -> t("lista valorilor acceptate", "supported values list")
        k == "0101" -> t("martor motor și teste", "MIL and readiness")
        Regex("01[0-9A-F]{2}1?").matches(k) -> Pid.values().firstOrNull { "01" + it.hex == k.take(4) }?.let { c.numePid(it.name) } ?: t("valoare", "value")
        k == "03" -> t("erori memorate", "stored codes")
        k == "07" -> t("erori în așteptare", "pending codes")
        k == "0A" -> t("erori permanente", "permanent codes")
        k.startsWith("02") -> t("cadru înghețat", "freeze frame")
        k == "0900" -> t("ce informații are", "info available")
        k == "0902" -> t("seria de șasiu (VIN)", "VIN")
        k == "0904" -> t("calibrarea calculatorului", "calibration ID")
        k == "0906" -> t("suma de control", "CVN")
        k.startsWith("06") -> t("test intern", "on-board test")
        k.startsWith("05") -> t("test sonda lambda", "O2 sensor test")
        k.startsWith("21") -> t("citire Toyota", "Toyota read")
        k.startsWith("1A") -> t("identificare modul", "module ID")
        k == "3E" -> t("ești acolo?", "are you there?")
        k == "ATRV" -> t("tensiunea la priză (adaptor)", "socket voltage (adapter)")
        k == "ATDPN" || k == "ATDP" -> t("ce linie folosește", "which protocol")
        k == "ATPC" -> t("închide sesiunea", "close session")
        k.startsWith("ATSPA") || k.startsWith("ATSP") -> t("alege linia", "select protocol")
        k.startsWith("ATAT") || k.startsWith("ATST") -> t("cât așteaptă adaptorul", "adapter wait time")
        k.startsWith("ATSH") || k.startsWith("ATIIA") -> t("adresa modulului", "module address")
        k == "gata" -> ""
        k.startsWith("AT") -> t("reglaj adaptor", "adapter setting")
        else -> ""
    }
}

/**
 * Inelul de progres din diagnoza, ca la programele de curatare: procentul in mijloc, ce se citeste acum,
 * cat a trecut si cat mai e; la sfarsit „Gata” si unde s-a salvat. Atins dupa sfarsit, dispare.
 */
class Inel(c: Context) : Panza(c) {
    private var aratat = 0f
    private val st = Setari(c)
    init { setOnClickListener { if (Live.progres?.gata == true) { Live.progres = null; visibility = GONE } } }
    private fun s(id: Int, vararg a: Any) = Setari.inLimba(context).getString(id, *a)

    override fun onDraw(cv: Canvas) {
        val pr = Live.progres ?: return
        val t = System.currentTimeMillis(); val u = context.u(1)
        val h = height.toFloat(); val w = width.toFloat()
        cv.card(1f, 1f, w - 1f, h - 1f)
        val tinta = pr.procent.toFloat()
        aratat += (tinta - aratat) * 0.18f; if (kotlin.math.abs(tinta - aratat) < 0.3f) aratat = tinta
        val cul = when { pr.esuat != null -> Cul.ROSU; pr.gata -> Cul.VERDE; else -> Cul.ALB }
        // inelul
        val raza = h / 2 - 16 * u; val cx = 18 * u + raza; val cy = h / 2; val gros = 12 * u
        r.set(cx - raza, cy - raza, cx + raza, cy + raza)
        p.style = Paint.Style.STROKE; p.strokeWidth = gros; p.strokeCap = Paint.Cap.ROUND; p.shader = null; p.color = Cul.MARG
        cv.drawArc(r, 0f, 360f, false, p)
        if (pr.gata) p.color = cul else p.shader = SweepGradient(cx, cy, intArrayOf(Cul.TURC, Cul.ALB, Cul.TURC), null).also { g -> val m = android.graphics.Matrix(); m.setRotate(-90f, cx, cy); g.setLocalMatrix(m) }
        if (aratat > 0.5f) cv.drawArc(r, -90f, aratat * 3.6f, false, p)
        else if (!pr.gata) cv.drawArc(r, (t / 4 % 360).toFloat(), 50f, false, p) // abia a pornit: un arc care se roteste
        p.shader = null; p.style = Paint.Style.FILL
        cv.scrie(if (pr.gata && pr.esuat == null) "✓" else "${aratat.toInt()}%", cx, cy + 13 * u, 36 * u, if (pr.gata) cul else Cul.TEXT, raza * 1.6f, Paint.Align.CENTER, true)
        // textele din dreapta
        val x = cx + raza + 26 * u; val lat = w - x - 14 * u; val ro = st.limba == "ro"
        cv.scrie(pr.titlu, x, 34 * u, 22 * u, Cul.TEXT, lat, bold = true)
        val timp = s(R.string.pr_trecut, durataScurta(pr.trecut(t))) + "    " + when { pr.gata -> ""; else -> pr.ramas(t)?.let { s(R.string.pr_ramas, durataScurta(it)) } ?: s(R.string.pr_calculez) }
        if (!pr.gata) {
            val ce = pr.pas.takeIf { it.isNotBlank() && it != "gata" }?.let { it + ceEste(context, it, ro).let { d -> if (d.isEmpty()) "" else "  ·  $d" } }
            cv.scrie(s(R.string.pr_citesc, ce ?: "…"), x, 64 * u, 17 * u, Cul.STINS, lat)
            cv.scrie(timp, x, 96 * u, 19 * u, Cul.TEXT, lat, bold = true)
            cv.scrie(s(R.string.pr_contact), x, 126 * u, 16 * u, Cul.GALBEN, lat)
            postInvalidateDelayed(50)
        } else {
            if (pr.esuat != null) cv.scrie(s(R.string.pr_oprit, pr.esuat!!), x, 66 * u, 19 * u, Cul.ROSU, lat, bold = true)
            else cv.scrie(s(R.string.pr_gata, durataScurta(pr.trecut(t))), x, 66 * u, 20 * u, Cul.VERDE, lat, bold = true)
            pr.fisier?.let { cv.scrie(s(R.string.pr_salvat, it), x, 96 * u, 16 * u, Cul.TEXT, lat) }
            cv.scrie(s(R.string.pr_inchide), x, 126 * u, 15 * u, Cul.STINS, lat)
            if (aratat != tinta) postInvalidateDelayed(50)
        }
    }
}

/** Fereastra „Comunicare”: profilul invatat se analizeaza intai pe un fir separat (corelarea poate dura o secunda). */
fun dialogComunicare(a: Context, spune: (String) -> Unit) {
    val h = android.os.Handler(android.os.Looper.getMainLooper())
    Thread { val t = try { textInvatat(a) } catch (x: Exception) { "" }; h.post { dialogComunicare(a, spune, t) } }.start()
}

/** Profilul masinii si ce s-a aflat din citirile Toyota observate in mers. */
private fun textInvatat(a: Context): String {
    val st = Setari(a); val ro = st.limba == "ro"
    fun t(x: String, y: String) = if (ro) x else y
    val p = st.profil ?: return t("PROFILUL MAȘINII\n  încă neînvățat: apasă „Învățare completă” (~3 min, mașina pe loc, contactul pus)\n\n", "CAR PROFILE\n  not learned yet: press “Full learning” (~3 min, car stopped, ignition on)\n\n")
    val sb = StringBuilder(t("PROFILUL MAȘINII (învățat ", "CAR PROFILE (learned ") + java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.ROOT).format(java.util.Date(p.t)) + ")\n")
    sb.append(t("  Linii: ", "  Lines: ")).append(p.linii.entries.joinToString("  ·  ") { (k, v) -> (Linie.din(k)?.let { l -> if (l.can) "CAN " + l.nume.substringAfter("CAN ") + " " + l.kbit.toInt() + "k" else l.nume.removePrefix("ISO ").substringBefore(" KWP") + (if (k == "4") " 5b" else if (k == "5") " fast" else "") } ?: k) + ": " + (v?.let { "✓ " + durataScurta(it) } ?: "—") }).append("\n")
    if (p.tacute.isNotEmpty()) sb.append(t("  Nu răspund niciodată (nu le mai întreb): ", "  Never answer (no longer asked): ")).append(p.tacute.joinToString(", ")).append("\n")
    sb.append(t("  Citiri Toyota: ", "  Toyota reads: ")).append(if (p.toyota.isEmpty()) "—" else p.toyota.entries.joinToString("  ") { "21%02X(%d)".format(it.key, it.value) })
    if (p.oglinda) sb.append(t("\n  (2100–217F repetă valorile standard)", "\n  (2100–217F mirror the standard values)"))
    p.calibrare?.let { sb.append(t("\n  Calibrare: ", "\n  Calibration: ")).append(it) }
    sb.append("\n\n").append(t("CE AM ÎNVĂȚAT DIN CITIRILE TOYOTA", "WHAT THE TOYOTA READS MEAN")).append("\n")
    if (p.toyota.isEmpty()) return sb.append("  —\n\n").toString()
    val b = Baza.ia(a); val n = b.numarToyota(); val fel = b.feluriToyota(); var ceva = false
    for (id in p.toyota.keys) {
        if ((n[id] ?: 0) >= ObdService.PE_LOC && (fel[id] ?: 0) <= 1) { sb.append("  21%02X: ".format(id)).append(t("stă pe loc (listă sau constantă), nu se mai cere", "never changes (list or constant), no longer asked")).append("\n"); continue }
        val g = Corelare.cauta(id, b.probeToyota(id))
        sb.append("  21%02X: %d/%d ".format(id, n[id] ?: 0, ObdService.OBSERVARI)).append(t("probe", "samples")).append("\n")
        for (x in g.take(4)) { ceva = true; sb.append(if (x.sigur) "    ✓ " else "    ? ").append(x.text().substringAfter(' ').replace(x.ce, if (x.ce == "AC") "A/C" else a.numePid(x.ce))).append("\n") }
    }
    if (!ceva) sb.append(t("  nimic sigur încă: se strâng probe în mers (~10–15 min cu motorul pornit)\n", "  nothing certain yet: samples are collected while driving (~10–15 min with the engine running)\n"))
    sb.append(t("  ✓ = sigur (r ≥ 0,99, 100+ probe) · ? = probabil\n\n", "  ✓ = certain (r ≥ 0.99, 100+ samples) · ? = likely\n\n"))
    return sb.toString()
}

private fun dialogComunicare(a: Context, spune: (String) -> Unit, invatat: String) {
    val ro = Setari(a).limba == "ro"; val c = Setari.inLimba(a)
    fun t(x: String, y: String) = if (ro) x else y
    val l = Live.statistica.toate().sortedByDescending { it.second.ori }
    val sb = StringBuilder()
    sb.append(t("ADAPTOR", "ADAPTER")).append("\n  ").append(Live.elm.ifEmpty { "—" }).append("  ·  ").append(Live.legatura.ifEmpty { "—" }).append("\n\n")
    sb.append(t("LINIA CU MAȘINA", "LINE TO THE CAR")).append("\n")
    val li = Linie.din(Live.linie)
    if (li == null) sb.append("  —\n") else {
        sb.append("  ").append(li.nume).append("  ·  ").append(t("pinul ", "pin ")).append(li.pini).append("  ·  ").append(String.format(Locale.ROOT, "%.1f", li.kbit).replace('.', if (ro) ',' else '.')).append(" kbit/s\n")
        sb.append("  ").append(when (li.pornire) { "5 baud" -> t("Pornire lentă (5 baud), ~2–3 s la fiecare conectare", "Slow init (5 baud), ~2–3 s on each connect"); "fast" -> t("Pornire rapidă, ~0,3 s", "Fast init, ~0.3 s"); else -> t("Fără pornire specială", "No special init") }).append("\n")
        if (!li.can) sb.append("  ").append(t("Pe linia K se întreabă o singură valoare o dată; răspunsul vine în zeci de ms.", "The K-line takes one value per request; answers take tens of ms.")).append("\n")
    }
    val reg = Setari(a).reglaj
    sb.append("  ").append(t("Reglaj adaptor: ", "Adapter timing: ")).append(if (reg.isEmpty()) t("obișnuit", "default") + " (ATAT1 ATST32)" else reg.joinToString(" ") + t(" (ales la testul de viteză)", " (chosen by the speed test)")).append("\n\n")
    // viteza reala: media cererilor de valori (mod 01) si a adaptorului singur
    val v01 = l.filter { Regex("01[0-9A-F]{2}").matches(it.first) && it.first !in setOf("0100", "0120", "0140") && it.second.raspuns > 0 }
    val n01 = v01.sumOf { it.second.ori }
    sb.append(t("VITEZA REALĂ", "REAL SPEED")).append("\n")
    if (n01 > 0) {
        val ms = v01.sumOf { it.second.medMs * it.second.ori } / n01
        sb.append("  ").append(t("O valoare de la motor: ~$ms ms  →  ~${"%.1f".format(Locale.ROOT, 1000.0 / ms).replace('.', if (ro) ',' else '.')} valori pe secundă", "One value from the engine: ~$ms ms  →  ~${"%.1f".format(Locale.ROOT, 1000.0 / ms)} values per second")).append("\n")
        l.firstOrNull { it.first == "ATRV" }?.let { sb.append("  ").append(t("Adaptorul singur (ATRV): ~${it.second.medMs} ms; restul e linia și calculatorul motorului.", "Adapter alone (ATRV): ~${it.second.medMs} ms; the rest is the line and the engine computer.")).append("\n") }
    } else sb.append("  ").append(t("încă nimic: conectează-te la mașină", "nothing yet: connect to the car")).append("\n")
    sb.append("\n").append(invatat)
    sb.append(t("COMENZI (de la pornirea aplicației)", "COMMANDS (since the app started)")).append("\n")
    sb.append(String.format(Locale.ROOT, "  %-7s %-24s %5s %5s %5s %6s\n", t("cmd", "cmd"), t("ce este", "what"), t("ori", "times"), "✓", "✗", "ms"))
    for ((k, m) in l) {
        val d = ceEste(a, k, ro).take(24)
        sb.append(String.format(Locale.ROOT, "  %-7s %-24s %5d %5d %5d %6d", k.take(7), d, m.ori, m.raspuns, m.nimic, m.medMs))
        if (m.raspuns == 0 && m.ori >= 2) sb.append(t("  ← nu răspunde", "  ← no answer"))
        sb.append("\n")
    }
    if (l.isEmpty()) sb.append("  —\n")
    sb.append("\n").append(t("✓ = a răspuns cu date · ✗ = NO DATA, eroare sau tăcere · ms = timpul mediu dus-întors.", "✓ = answered with data · ✗ = NO DATA, error or silence · ms = average round trip."))
    val tv = TextView(a).apply { text = sb; typeface = Typeface.MONOSPACE; setTextSize(0, a.u(14)); setTextColor(Cul.TEXT); setPadding(a.ui(20), a.ui(10), a.ui(20), a.ui(10)); setTextIsSelectable(true) }
    AlertDialog.Builder(a).setTitle(c.getString(R.string.com_titlu)).setView(ScrollView(a).apply { addView(tv) })
        .setPositiveButton(c.getString(R.string.com_invata)) { _, _ -> porniInvatare(a, spune) }
        .apply {
            if (reg.isEmpty()) setNeutralButton(c.getString(R.string.com_test)) { _, _ -> if (ObdService.testViteza { r, ales -> rezultatViteza(a, r, ales) }) spune(c.getString(R.string.com_porneste)) else spune(mesajFaza(a)) }
            else setNeutralButton(c.getString(R.string.com_normal)) { _, _ -> ObdService.reglajObisnuit(); spune(c.getString(R.string.com_normal_ok)) }
        }
        .setNegativeButton(c.getString(R.string.inchide), null).show().lat(a)
}

/** Porneste invatarea completa; la sfarsit arata din nou fereastra Comunicare, cu profilul nou. */
fun porniInvatare(a: Context, spune: (String) -> Unit) {
    val c = Setari.inLimba(a)
    if (ObdService.invatare { dialogComunicare(a, spune) }) spune(c.getString(R.string.inv_porneste))
    else spune(if (Live.faza == Faza.ACTIV) c.getString(R.string.inv_pe_loc) else mesajFaza(a))
}

private fun rezultatViteza(a: Context, l: List<Ritm>, ales: List<String>) {
    val ro = Setari(a).limba == "ro"; val c = Setari.inLimba(a)
    fun t(x: String, y: String) = if (ro) x else y
    val sb = StringBuilder(t("Aceeași întrebare (turația), de 15 ori cu fiecare reglaj al adaptorului:\n\n", "The same request (RPM), 15 times with each adapter timing:\n\n"))
    for ((i, r) in l.withIndex()) {
        val nume = if (i == 0) t("obișnuit", "default") else r.comenzi.joinToString(" ")
        sb.append(String.format(Locale.ROOT, "  %-16s %5d ms   %2d %s", nume, r.ms, r.esecuri, t("fără răspuns", "missed")))
        if (r.comenzi == (ales.ifEmpty { Elm.RITMURI[0] })) sb.append(t("   ← ales", "   ← chosen"))
        sb.append("\n")
    }
    val o = l.firstOrNull()?.ms ?: 0; val b = l.firstOrNull { it.comenzi == ales }?.ms
    sb.append("\n").append(if (ales.isEmpty()) t("Rămâne reglajul obișnuit: celelalte nu au fost destul de rapide sau au pierdut răspunsuri.", "Keeping the default timing: the others were not faster enough or missed answers.")
        else t("Bordul va citi de ~${"%.1f".format(Locale.ROOT, o.toDouble() / (b ?: o)).replace('.', ',')} ori mai repede. Reglajul se ține minte; „Reglaj obișnuit” îl scoate.", "The dashboard will read ~${"%.1f".format(Locale.ROOT, o.toDouble() / (b ?: o))}× faster. The timing is remembered; “Default timing” removes it."))
    val tv = TextView(a).apply { text = sb; typeface = Typeface.MONOSPACE; setTextSize(0, a.u(15)); setTextColor(Cul.TEXT); setPadding(a.ui(20), a.ui(10), a.ui(20), a.ui(10)) }
    AlertDialog.Builder(a).setTitle(c.getString(R.string.pr_viteza)).setView(tv).setPositiveButton(R.string.da, null).show().lat(a)
}
/** Fereastra cat 90% din ecran, ca tabelele sa incapa pe un rand. */
internal fun AlertDialog.lat(a: Context) { window?.setLayout((a.resources.displayMetrics.widthPixels * 0.9).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT) }

package ro.aygo.obd

import java.io.IOException

/** Un canal de octeti catre adaptor: Bluetooth clasic, Bluetooth LE sau Wi-Fi. */
interface Legatura {
    val descriere: String
    @Throws(IOException::class) fun deschide()
    @Throws(IOException::class) fun scrie(b: ByteArray)
    /** Octetii sositi in cel mult [ms]; gol daca n-a venit nimic. */
    @Throws(IOException::class) fun citeste(ms: Long): ByteArray
    fun inchide()
}

class AdaptorNecunoscut(val raspuns: String) : IOException("adaptorul nu raspunde ca un ELM327: \"$raspuns\"")

/** Vorbeste cu un ELM327. Trimite numai comenzi de citire; stergerea erorilor are o functie separata. */
class Elm(private val leg: Legatura, private val jurnal: (String) -> Unit = {}) {
    var versiune = ""; private set
    var protocol = ""; private set
    var can = false; private set
    private var intarziat = false
    /** Fiecare comanda trimisa: de cate ori, cu raspuns sau fara, in cat timp. */
    @Volatile var statistica = Statistica()
    /** Reglajul adaptorului ales la testul de viteza; se pune dupa ce masina raspunde. */
    @Volatile var reglaj: List<String> = emptyList()
    private var reglat = false
    /** Comenzi despre care profilul invatat stie ca nu raspund niciodata; nu se mai trimit. */
    @Volatile var tacuteStiute: Set<String> = emptySet()
    /** Cat timp e adevarat, comanda in curs se abandoneaza. */
    @Volatile var oprit = false

    @Synchronized fun comanda(c: String, ms: Long = 5000): String {
        require(permisa(c)) { "comanda nepermisa: $c" }
        return trimite(c, ms)
    }
    private fun trimite(c: String, ms: Long): String {
        if (intarziat) { asteapta(1500); intarziat = false } // raspunsul vechi nu trebuie luat drept cel nou
        while (leg.citeste(0).isNotEmpty()) { }
        val t0 = System.nanoTime()
        leg.scrie((c + "\r").toByteArray(Charsets.US_ASCII))
        val r = asteapta(ms)
        val dur = (System.nanoTime() - t0) / 1000000
        if (r == null) { statistica.noteaza(c, false, dur); intarziat = true; jurnal("> $c   < (niciun raspuns in $ms ms)"); throw IOException("fara raspuns la $c") }
        var t = r.replace("\u0000", "").replace(">", "").trim()
        if (t.startsWith(c, true)) t = t.substring(c.length).trim() // ecou
        statistica.noteaza(c, t.isNotEmpty() && !t.endsWith("?") && Raspuns.eroare(t) == null && !t.contains("NO DATA"), dur)
        jurnal("> $c   < " + t.replace(Regex("[\\r\\n]+"), " | "))
        return t
    }
    private fun asteapta(ms: Long): String? {
        val sf = System.nanoTime() + ms * 1000000; val b = StringBuilder()
        while (true) {
            if (oprit) throw IOException("oprit")
            val rest = (sf - System.nanoTime()) / 1000000
            if (rest <= 0) { if (b.isNotEmpty()) jurnal("  incomplet: " + b.toString().replace(Regex("[\\r\\n]+"), " | ")); ultimul = b.toString(); return null }
            val x = leg.citeste(minOf(rest, 500L))
            for (o in x) b.append((o.toInt() and 255).toChar())
            if (b.indexOf(">") >= 0) return b.toString()
            if (b.length > 8192) throw IOException("raspuns prea lung")
        }
    }
    private var ultimul = ""

    /** Aduce adaptorul intr-o stare cunoscuta. Daca nu se prezinta ca ELM327, arunca [AdaptorNecunoscut]. */
    fun porneste() {
        ultimul = ""
        var r = ""
        for (c in listOf("ATZ", "ATI", "ATZ")) {
            r = try { trimite(c, 4000) } catch (e: IOException) { if (oprit) throw e; ultimul }
            if (r.contains("ELM", true) || Regex("V\\d\\.\\d", RegexOption.IGNORE_CASE).containsMatchIn(r)) break
        }
        if (!r.contains("ELM", true) && !Regex("V\\d\\.\\d", RegexOption.IGNORE_CASE).containsMatchIn(r)) {
            // unele clone raspund doar OK
            val ok = try { trimite("ATE0", 3000) } catch (e: IOException) { if (oprit) throw e; ultimul }
            if (!ok.contains("OK", true)) throw AdaptorNecunoscut((r + " " + ok).trim().take(80))
        }
        versiune = Regex("ELM327[^\\r\\n]*", RegexOption.IGNORE_CASE).find(r)?.value?.trim() ?: r.lines().lastOrNull { it.isNotBlank() }?.trim() ?: ""
        for (c in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) comanda(c, 3000)
        if (versiune.isEmpty()) versiune = comanda("ATI", 3000).trim()
    }

    /** Cauta protocolul masinii; intoarce PID-urile acceptate sau null cand calculatorul motorului tace (contact luat). */
    fun ecu(): Set<Int>? {
        // o sesiune moarta pe linia K se inchide, altfel adaptorul raspunde la nesfarsit NO DATA
        if (incercat) try { comanda("ATPC", 3000) } catch (e: IOException) { if (oprit) throw e }
        incercat = true
        // reglajul mai rapid se scoate inainte de pornirea liniei, care are nevoie de timpii obisnuiti
        if (reglat) { reglat = false; try { for (x in RITMURI[0]) comanda(x, 2000) } catch (e: IOException) { if (oprit) throw e } }
        if (!preferat && protocolStiut in "123456789ABC" && protocolStiut.length == 1) { preferat = true; comanda("ATSPA$protocolStiut", 3000) }
        val r = comanda("0100", 15000)
        if (Raspuns.eroare(r) != null) return null
        val s = Raspuns.acceptate(r, 0).toMutableSet()
        if (s.isEmpty()) return null
        for (b in listOf(0x20, 0x40)) { if (b !in s) break; s += Raspuns.acceptate(comanda("01%02X".format(b)), b) }
        val n = comanda("ATDPN").trim().removePrefix("A").take(1)
        protocolStiut = n
        can = n.isNotEmpty() && n[0] in "6789ABC"
        protocol = comanda("ATDP").trim().removePrefix("AUTO,").trim()
        if (reglaj.isNotEmpty()) try { for (x in reglaj) comanda(x, 2000); reglat = true } catch (e: IOException) { if (oprit) throw e }
        return s
    }

    /** Citeste cate o grupa; pe CAN pana la 6 PID-uri deodata. */
    fun citeste(p: List<Pid>): Map<Pid, Double> {
        val v = HashMap<Pid, Double>()
        for (g in if (can && !fara6) p.chunked(6) else p.chunked(1)) {
            val cer = "01" + g.joinToString("") { it.hex }
            // "1" la sfarsit = un singur raspuns asteptat; adaptorul nu mai pierde timp dupa el
            var r = comanda(if (can || faraNumar) cer else cer + "1")
            if (!can && !faraNumar && r.contains("?")) { faraNumar = true; r = comanda(cer) }
            val e = Raspuns.eroare(r)
            if (e == "UNABLE TO CONNECT" || e == "BUS INIT ERROR") throw EcuTace(e)
            val x = Raspuns.valori(r, g)
            if (g.size > 1 && x.isEmpty()) { fara6 = true; return v + citeste(p) } // ECU-ul nu accepta cereri grupate
            v += x
        }
        return v
    }
    private var fara6 = false
    private var incercat = false
    private var preferat = false
    /** Cifra protocolului gasit data trecuta; se incearca prima, apoi celelalte. */
    var protocolStiut = ""
    /** Incheie sesiunea cu masina, ca reconectarea sa nu gaseasca calculatorul ocupat. */
    fun incheie() { try { oprit = false; comanda("ATPC", 800) } catch (e: IOException) { } }
    private var faraNumar = false

    /** Fisa masinii si testele interne (modurile 05, 06, 09). Numai citire; pe linia K dureaza 10-20 de secunde. */
    fun fisa(acc: Set<Int>, progres: (Int, Int, String) -> Unit = { _, _, _ -> }): Fisa {
        // totalul se afla pe parcurs (cate teste are masina); pana atunci se presupune cat la un motor obisnuit
        var k = 0; var total = 40
        fun ia(c: String): String { val r = try { comanda(c, 6000) } catch (e: IOException) { if (oprit) throw e; "" }; k++; progres(k, maxOf(total, k + 1), c); return r }
        val info = Fisa.masca(ia("0900"), 9)
        // unele masini anunta seria de sasiu, dar raspund doar la a doua incercare sau deloc
        val vin = if (2 in info && "0902" !in tacuteStiute) (1..2).firstNotNullOfOrNull { Fisa.text(ia("0902"), 2)?.takeIf { v -> v.length == 17 } } else null
        val m6 = if (can) emptyList() else Fisa.masca(ia("0600"), 6).take(12)
        total = k + m6.size + (if (can) 0 else 2 + 16) + 4
        val monitoare = m6.flatMap { Fisa.monitor(ia("06%02X".format(it))) }
        val sonde = if (can) emptyList() else (1..2).flatMap { o -> Fisa.masca(ia("0500%02X".format(o)), 5).filter { it <= 10 }.also { total += it.size - 8 }.mapNotNull { t -> Fisa.sonda(ia("05%02X%02X".format(t, o))) } }
        val std = if (0x1C in acc) Raspuns.mesaje(ia("011C")).firstOrNull { it.size >= 3 && it[0] == 0x41 && it[1] == 0x1C }?.get(2) else null
        val km = if (0x21 in acc) Raspuns.valori(ia("0121"), listOf(Pid.DIST_MIL))[Pid.DIST_MIL]?.toInt() else null
        return Fisa(vin, if (4 in info) Fisa.text(ia("0904"), 4) else null, if (6 in info) Fisa.suma(ia("0906")) else null, std, km, monitoare, sonde)
    }

    /**
     * Incearca citirile proprii Toyota (serviciile 21 si 1A, numai citire), la calculatorul motorului si la bord (adresa 60).
     * Dupa ea adaptorul trebuie repornit, pentru ca protocolul si antetul raman schimbate.
     */
    fun toyota(progres: (Int, Int, String) -> Unit = { _, _, _ -> }): List<Pair<String, String>> {
        val l = ArrayList<Pair<String, String>>(); val total = TOYOTA_MOTOR.size + 12
        fun ia(c: String, cum: String): String { val r = try { comanda(c, 7000) } catch (e: IOException) { if (oprit) throw e; "-" }; l.add("$cum $c" to r.replace(Regex("[\\r\\n]+"), " ")); progres(l.size, maxOf(total, l.size + 1), "$cum $c"); return r }
        // oglinda datelor standard, mastile urmatoare, apoi benzina (2F), consum (5E) si kilometraj (A6) in ambele servicii
        for (c in TOYOTA_MOTOR) ia(c, "motor")
        // bordul, daca asculta pe aceeasi linie: numai cereri de citire
        for (p in listOf("ATSP5", "ATSP4")) {
            ia("ATPC", "bord"); Thread.sleep(5500)
            ia(p, "bord"); ia("ATSH8160F1", "bord")
            val r = ia("2129", "bord")
            if (Raspuns.eroare(r) == null && Raspuns.mesaje(r).isNotEmpty()) { for (c in listOf("2112", "1A80")) ia(c, "bord"); break }
        }
        return l
    }

    /**
     * Scanarea modulelor (numai citire): toate citirile Toyota 2100-21FF la calculatorul motorului, apoi adresele
     * din [ADRESE] pe linia K, intai cu pornire rapida (KWP), apoi cu pornire lenta (5 baud).
     * Unui modul i se cere doar "esti acolo" (3E); daca raspunde, si identificarea (1A80) si o citire (2101).
     * Dupa ea adaptorul trebuie repornit.
     */
    /** Asteptarea dintre module; in teste se scurteaza. */
    var pauza: (Long) -> Unit = { Thread.sleep(it) }
    fun scanare(progres: (Int, Int, String) -> Unit): List<Pair<String, String>> {
        val l = ArrayList<Pair<String, String>>()
        fun ia(c: String, cum: String, ms: Long = 4000): String { val r = try { comanda(c, ms) } catch (e: IOException) { if (oprit) throw e; "-" }; l.add("$cum $c" to r.replace(Regex("[\\r\\n]+"), " ")); return r }
        fun bun(r: String) = Raspuns.eroare(r) == null && Raspuns.mesaje(r).any { it.isNotEmpty() && it[0] != 0x7F }
        ia("ATH1", "motor")
        // un modul cere ~7 s (5,5 s de liniste pe linie), o citire Toyota ~0,3 s: modulele cantaresc cat 25 de citiri
        val total = 256 + 2 * ADRESE.size * 25
        for (i in 0..0xFF) { progres(i, total, "motor 21%02X".format(i)); ia("21%02X".format(i), "motor", 3000) }
        for ((k, p) in listOf("ATSP5", "ATSP4").withIndex()) for ((j, a) in ADRESE.withIndex()) {
            val cum = "modul %02X %s".format(a, if (k == 0) "rapid" else "lent"); progres(256 + (k * ADRESE.size + j) * 25, total, cum)
            ia("ATPC", cum); pauza(5500) // linia K uita pornirea dupa 5 s de liniste
            ia(p, cum); ia("ATH1", cum); if (k == 1) ia("ATIIA%02X".format(a), cum); ia("ATSH81%02XF1".format(a), cum)
            if (bun(ia("3E", cum, 7000))) { ia("1A80", cum, 5000); ia("2101", cum, 5000) }
        }
        progres(total, total, "gata")
        return l
    }

    /**
     * Testul de viteza: aceeasi cerere (turatia) de [ori] ori cu fiecare reglaj din [RITMURI].
     * Reglajele schimba doar cat asteapta adaptorul dupa raspuns; masinii i se cere numai turatia.
     */
    fun testRitm(ori: Int, progres: (Int, Int, String) -> Unit): List<Ritm> {
        val l = ArrayList<Ritm>(); val total = RITMURI.size * ori; var k = 0
        val cer = if (can || faraNumar) "010C" else "010C1"
        try {
            for (v in RITMURI) {
                for (x in v) comanda(x, 2000)
                var ms = 0L; var gres = 0
                repeat(ori) {
                    val t0 = System.nanoTime()
                    val r = try { comanda(cer, 3000) } catch (e: IOException) { if (oprit) throw e; "" }
                    ms += (System.nanoTime() - t0) / 1000000
                    if (Raspuns.valori(r, listOf(Pid.RPM)).isEmpty()) gres++
                    k++; progres(k, total, v.joinToString(" ") + " · " + cer)
                }
                l.add(Ritm(v, ms / ori, gres))
            }
        } finally { reglat = true }
        return l
    }
    /** Pune reglajul ales (gol = cel obisnuit) si il tine minte pentru reconectari. */
    fun aplicaRitm(c: List<String>) { reglaj = c; for (x in RITMURI[0] + c) comanda(x, 2000); reglat = true }

    /** O citire proprie Toyota: octetii de date de dupa „61 xx”; null cand nu raspunde. */
    fun blocToyota(id: Int): IntArray? {
        val r = try { comanda("21%02X".format(id), 3000) } catch (e: IOException) { if (oprit) throw e; return null }
        return Raspuns.mesaje(r).firstOrNull { it.size >= 2 && it[0] == 0x61 && it[1] == id }?.let { it.copyOfRange(2, it.size) }
    }

    /**
     * Invatarea completa (numai citire, masina pe loc): ce linii raspund si cat de repede, ce comenzi standard tac mereu,
     * ce citiri Toyota (2100-21FF) raspund si daca ele oglindesc modul 01. La sfarsit adaptorul e inapoi pe linia masinii.
     */
    fun invata(acc: Set<Int>, progres: (Int, Int, String) -> Unit): Profil {
        val total = 7 * 20 + 10 + 256; var k = 0
        fun pas(n: Int, ce: String) { k += n; progres(minOf(k, total), total, ce) }
        fun ia(c: String, ms: Long) = try { comanda(c, ms) } catch (e: IOException) { if (oprit) throw e; "" }
        if (reglat) { reglat = false; for (x in RITMURI[0]) ia(x, 2000) }
        // 1. liniile: fiecare pornita de la zero; pe linia K trebuie 5 s de liniste intre incercari
        val linii = LinkedHashMap<String, Long?>()
        for (p in listOf("3", "4", "5", "6", "7", "8", "9")) {
            ia("ATPC", 3000); if (p in "345") pauza(5500)
            ia("ATSP$p", 3000)
            val t0 = System.nanoTime(); val x = ia("0100", 12000); val ms = (System.nanoTime() - t0) / 1000000
            linii[p] = if (Raspuns.acceptate(x, 0).isNotEmpty()) ms else null
            pas(20, "ATSP$p")
        }
        val buna = protocolStiut.takeIf { it.length == 1 && it[0] in "123456789ABC" } ?: linii.filterValues { it != null }.minByOrNull { it.value!! }?.key
        ia("ATPC", 3000); pauza(5500); ia(if (buna == null) "ATSP0" else "ATSPA$buna", 3000)
        val r0 = ia("0100", 15000)
        // 2. comenzi standard care tac
        fun raspunde(c: String) = ia(c, 6000).let { r -> Raspuns.eroare(r) == null && Raspuns.mesaje(r).any { it.isNotEmpty() && it[0] != 0x7F } }
        val tacute = HashSet<String>()
        if (!raspunde("0A")) tacute += "0A"; pas(3, "0A")
        if ((1..2).none { raspunde("0902") }) tacute += "0902"; pas(4, "0902")
        val calibrare = Fisa.text(ia("0904", 6000), 4); pas(3, "0904")
        // 3. citirile Toyota, toate 256
        val sto = LinkedHashMap<Int, IntArray>()
        for (i in 0..0xFF) { blocToyota(i)?.let { sto[i] = it }; pas(1, "21%02X".format(i)) }
        val m0 = Raspuns.mesaje(r0).firstOrNull { it.size >= 2 && it[0] == 0x41 && it[1] == 0 }?.let { it.copyOfRange(2, it.size) }
        val oglinda = m0 != null && sto[0]?.contentEquals(m0) == true
        val toyota = sto.filterKeys { !(oglinda && (it in acc || (it % 0x20 == 0 && it < 0x80))) }.mapValuesTo(LinkedHashMap()) { it.value.size }
        if (reglaj.isNotEmpty()) { for (x in reglaj) ia(x, 2000); reglat = true }
        tacuteStiute = tacute
        return Profil(linii, acc, tacute, toyota, oglinda, calibrare, System.currentTimeMillis())
    }

    /**
     * Doar ascultare: adaptorul trece pe linia data (fara sa porneasca sesiunea) si raporteaza tot ce trece pe ea,
     * de exemplu ce intreaba Techstream si ce raspunde masina. Adaptorul nu trimite nimic masinii.
     * ATMA nu e o comanda permisa pe drumul obisnuit; se trimite numai de aici. Se opreste cand [continua] devine fals.
     */
    fun asculta(linie: String, continua: () -> Boolean, cadru: (String) -> Unit) {
        for (c in listOf("ATPC", "ATSP" + linie.takeIf { Regex("[3-9]").matches(it) }.orEmpty().ifEmpty { "3" }, "ATH1")) comanda(c, 3000)
        while (leg.citeste(0).isNotEmpty()) { }
        leg.scrie("ATMA\r".toByteArray(Charsets.US_ASCII))
        val b = StringBuilder()
        try {
            while (continua()) {
                if (oprit) throw IOException("oprit")
                val x = leg.citeste(300)
                for (o in x) {
                    val ch = (o.toInt() and 255).toChar()
                    if (ch == '\r' || ch == '\n' || ch == '>') {
                        val s = b.toString().replace("\u0000", "").trim(); b.setLength(0)
                        if (s.isNotEmpty() && s != "ATMA") cadru(s)
                        // „>” = adaptorul s-a oprit singur (de ex. BUFFER FULL): reia ascultarea
                        if (ch == '>' && continua()) leg.scrie("ATMA\r".toByteArray(Charsets.US_ASCII))
                        if (!continua()) break
                    } else b.append(ch)
                }
                if (b.length > 4096) b.setLength(0)
            }
        } finally {
            // orice caracter opreste ascultarea; apoi adaptorul raspunde cu „>”
            try { leg.scrie("\r".toByteArray(Charsets.US_ASCII)); asteapta(1000) } catch (e: IOException) { }
            intarziat = true
        }
    }

    fun tensiune(): Double? = Raspuns.tensiune(comanda("ATRV", 2000))
    fun stare(): Stare0101? = Stare0101.din(comanda("0101"))
    /** null = modul nu e acceptat de masina (diferit de "nicio eroare"). */
    fun erori(mod: Int): List<String>? {
        if ("%02X".format(mod) in tacuteStiute) return null
        val r = comanda("%02X".format(mod), 8000)
        if (Raspuns.mesaje(r).none { it.isNotEmpty() && it[0] == mod + 0x40 }) return null
        return Raspuns.dtc(r, mod, can)
    }
    fun inghetat(): Pair<String, Map<Pid, Double>>? {
        val c = Raspuns.inghetatCod(comanda("020200")) ?: return null
        val m = LinkedHashMap<Pid, Double>()
        for (p in listOf(Pid.RPM, Pid.SPEED, Pid.COOLANT, Pid.LOAD, Pid.STFT, Pid.LTFT)) Raspuns.inghetat(comanda("02" + p.hex + "00"), p)?.let { m[p] = it }
        return c to m
    }

    /** Singura comanda care schimba ceva in masina. Se cheama numai dupa dubla confirmare a utilizatorului. */
    @Synchronized fun stergeErorile(): Boolean = Raspuns.mesaje(trimite("04", 10000)).any { it.isNotEmpty() && it[0] == 0x44 }

    companion object {
        private val AT = setOf("ATZ", "ATI", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0", "ATDP", "ATDPN", "ATRV", "ATPC", "ATSP4", "ATSP5", "ATSH8160F1")
        private val TOYOTA_MOTOR = listOf("21C0", "21E0", "21D1", "21D3", "21E1", "21E4", "21E5", "21E8", "21E9", "21EB", "21EF", "2128", "2129", "012F")
        private val TOYOTA = setOf("2100", "2101", "2112", "2129", "1A80") + TOYOTA_MOTOR
        /** Doar citire: serviciile 21 si 1A (citire Toyota), 3E (prezenta), modurile 01, 02, 03, 05, 06, 07, 09, 0A si comenzi pentru adaptor. */
        /** Adresele incercate la scanare: motor, cutie, ABS, caroserie, airbag, bord, imobilizator, climatizare. */
        /** Reglajele incercate la testul de viteza; primul e cel obisnuit al adaptorului. ATST = asteptare in pasi de 4 ms. */
        val RITMURI = listOf(listOf("ATAT1", "ATST32"), listOf("ATAT2", "ATST32"), listOf("ATAT0", "ATST19"), listOf("ATAT0", "ATST0F"))
        /** Cel mai rapid reglaj la care masina a raspuns de fiecare data; null daca niciunul. */
        fun alegeRitm(l: List<Ritm>): Ritm? = l.filter { it.esecuri == 0 }.minByOrNull { it.ms }
        val ADRESE = listOf(0x10, 0x11, 0x18, 0x28, 0x29, 0x40, 0x58, 0x60, 0x61, 0x62, 0x70, 0x74, 0x7C, 0x90, 0xE0)
        private val SCANARE = ADRESE.flatMap { listOf("ATSH81%02XF1".format(it), "ATIIA%02X".format(it)) }.toSet() + setOf("ATH1", "3E")
        fun permisa(c: String) = c in SCANARE || Regex("21[0-9A-F]{2}|1A[89][0-9A-F]").matches(c) || c in AT || Regex("ATSPA[1-9A-C]").matches(c) || c in setOf("03", "07", "0A") || c in TOYOTA || Regex("(01|02|05|06|09)([0-9A-F]{2}){1,6}").matches(c) || Regex("01[0-9A-F]{2}1").matches(c) || Regex("ATAT[012]|ATST[0-9A-F]{2}|ATSP[3-9]").matches(c)
    }
}
class EcuTace(m: String) : IOException(m)

package ro.aygo.obd

import java.io.IOException

private var n = 0
private fun verifica(ce: String, a: Any?, b: Any?) { n++; if (a != b) throw AssertionError("$ce: am primit $a, asteptam $b") }

/** Adaptor de proba: raspunde din tabel, bucatit, ca in realitate. */
class Fals(private val t: Map<String, String>) : Legatura {
    override val descriere = "fals"; val trimise = ArrayList<String>(); private var de = ArrayDeque<ByteArray>()
    override fun deschide() {}
    override fun inchide() {}
    override fun scrie(b: ByteArray) { val c = String(b).trim(); trimise.add(c); val r = t[c] ?: return; (r + "\r\r>").chunked(7).forEach { de.add(it.toByteArray()) } }
    override fun citeste(ms: Long): ByteArray = if (de.isEmpty()) { Thread.sleep(minOf(ms, 5)); ByteArray(0) } else de.removeFirst()
}

private object Format2 { fun r2(x: Double?) = x?.let { Math.round(it * 100) / 100.0 } }

fun main() {
    val bine = mapOf("ATZ" to "ATZ\r\r\rELM327 v1.5", "ATE0" to "ATE0\rOK", "ATL0" to "OK", "ATS0" to "OK", "ATH0" to "OK", "ATSP0" to "OK", "ATRV" to "14.1V", "ATDP" to "AUTO, ISO 14230-4 (KWP FAST)")
    // semnalele Toyota aflate din drumuri (0.7.2): E8 = clapeta inchisa si injectie taiata, E4 = sarcina (probabil)
    verifica("e8 frana motor", ToyotaSemnale.citeste(0xE8, intArrayOf(0x48, 0x02, 0x01)), mapOf("T_CLAPETA" to 1.0, "T_TAIERE" to 1.0))
    verifica("e8 accelerat", ToyotaSemnale.citeste(0xE8, intArrayOf(0x08, 0x00, 0x01)), mapOf("T_CLAPETA" to 0.0, "T_TAIERE" to 0.0))
    verifica("e8 scurt", ToyotaSemnale.citeste(0xE8, intArrayOf(0x48)), mapOf("T_CLAPETA" to 1.0))
    verifica("e4", ToyotaSemnale.citeste(0xE4, intArrayOf(23)), mapOf("T_E4" to 23.0))
    verifica("e4 kPa", Math.round(ToyotaSemnale.kpa(23.0)), 38L)
    run {
        // Aygo pe linia K: 3 minute de ture de 0,75 s (turatia, viteza + una), cu PID-urile anuntate de masina
        val pids = listOf(Pid.LOAD, Pid.COOLANT, Pid.STFT, Pid.LTFT, Pid.MAP, Pid.TIMING, Pid.INTAKE, Pid.THROTTLE, Pid.O2S1, Pid.O2S2, Pid.DIST_MIL)
        val toate: List<Any> = pids + listOf("E8", "E4", "OBS")
        val pl = Planificator<Any> { k -> when (k) { "E8" -> Planificator.E8; "E4" -> Planificator.E4; "OBS" -> Planificator.OBSERVARE; else -> Planificator.dorit(k as Pid) } }
        val ultim = HashMap<Any, Long>(); val gol = HashMap<Any, Long>()
        var t = 0L
        while (t < 180000) { val k = pl.alege(t, toate)!!; pl.facut(k, t); ultim[k]?.let { if (t > 15000) gol[k] = maxOf(gol[k] ?: 0, t - it) }; ultim[k] = t; t += 750 }
        println("plan, cel mai lung gol (s): " + gol.entries.joinToString { "${it.key}=${it.value / 1000.0}" })
        verifica("plan: toate citite", ultim.keys.size, toate.size)
        verifica("plan: presiune <= 4 s (consum)", gol.getValue(Pid.MAP) <= 4000, true)
        verifica("plan: clapeta <= 8 s", gol.getValue(Pid.THROTTLE) <= 8000, true)
        verifica("plan: E8 <= 4 s (injectie taiata)", gol.getValue("E8") <= 4000, true)
        verifica("plan: corectie scurta < 12 s", gol.getValue(Pid.STFT) < 12000, true)
        verifica("plan: temperatura < 90 s", gol.getValue(Pid.COOLANT) < 90000, true)
        verifica("plan: avans < 30 s", gol.getValue(Pid.TIMING) < 30000, true)
        verifica("plan: necitita intai", Planificator<String> { 1000 }.apply { facut("a", 0) }.alege(100, listOf("a", "b")), "b")
    }
    verifica("alt id", ToyotaSemnale.citeste(0xE5, intArrayOf(23)), emptyMap<String, Double>())
    verifica("de citit", ToyotaSemnale.deCitit(setOf(0xE4, 0xE5, 0xE8)), listOf(0xE8, 0xE4))
    verifica("de citit fara", ToyotaSemnale.deCitit(setOf(0xE5)), emptyList<Int>())
    // versiunile din etichetele GitHub (0.7.1): tableta si Windows pot fi in acelasi release
    verifica("ver simpla", Versiuni.numere("v0.7.0"), listOf(0, 7, 0))
    verifica("ver dubla", Versiuni.numere("v0.7.0_v1.3.0"), listOf(0, 7, 0))
    verifica("ver text", Versiuni.numere("Aygo"), listOf(0))
    verifica("ver aceeasi", Versiuni.maiNoua("v0.7.0_v1.3.0", "0.7.0"), false)
    verifica("ver noua", Versiuni.maiNoua("v0.7.1_v1.3.0", "0.7.0"), true)
    verifica("ver 10>9", Versiuni.maiNoua("0.10", "0.9"), true)
    verifica("ver veche", Versiuni.maiNoua("v0.6.9", "0.7.0"), false)
    // valori simple
    verifica("rpm", Raspuns.valori("410C2648", listOf(Pid.RPM)), mapOf(Pid.RPM to 2450.0))
    verifica("apa", Raspuns.valori("SEARCHING...\r4105 80", listOf(Pid.COOLANT))[Pid.COOLANT], 88.0)
    verifica("stft", Raspuns.valori("410682", listOf(Pid.STFT))[Pid.STFT], 1.5625)
    verifica("avans", Raspuns.valori("410E9C", listOf(Pid.TIMING))[Pid.TIMING], 14.0)
    verifica("trunchiat", Raspuns.valori("410C26", listOf(Pid.RPM)), emptyMap<Pid, Double>())
    verifica("alt pid", Raspuns.valori("410D3E", listOf(Pid.RPM)), emptyMap<Pid, Double>())
    verifica("fara date", Raspuns.eroare("NO DATA"), "NO DATA")
    verifica("bus init", Raspuns.eroare("BUS INIT: ...ERROR"), "BUS INIT ERROR")
    verifica("bus init ok", Raspuns.eroare("BUS INIT: OK\r4100BE3EA813"), null)
    verifica("bus init date", Raspuns.acceptate("BUS INIT: OK\r4100BE3EA813", 0).contains(0x0C), true)
    // mai multe PID-uri intr-un mesaj CAN lung
    val g = listOf(Pid.RPM, Pid.SPEED, Pid.COOLANT, Pid.LOAD)
    verifica("grup", Raspuns.valori("00A\r0:410C26480D3E\r1:05800469AAAAAA", g).mapValues { it.value.toInt() }, mapOf(Pid.RPM to 2450, Pid.SPEED to 62, Pid.COOLANT to 88, Pid.LOAD to 41))
    verifica("grup incomplet", Raspuns.valori("00A\r0:410C2648", g), emptyMap<Pid, Double>())
    // acceptate: J1979 exemplu BE3EA813
    verifica("acceptate", Raspuns.acceptate("4100BE3EA813", 0).joinToString(",") { "%02X".format(it) }, "01,03,04,05,06,07,0B,0C,0D,0E,0F,11,13,15,1C,1F,20")
    // erori
    verifica("dtc K", Raspuns.dtc("43017103000000", 3, false), listOf("P0171", "P0300"))
    verifica("dtc K doua linii", Raspuns.dtc("43017103000420\r43C10000000000", 3, false), listOf("P0171", "P0300", "P0420", "U0100"))
    verifica("dtc CAN", Raspuns.dtc("430201710300", 3, true), listOf("P0171", "P0300"))
    verifica("dtc CAN zero", Raspuns.dtc("4300", 3, true), emptyList<String>())
    verifica("dtc CAN lung", Raspuns.dtc("008\r0:430301710300\r1:04205555555555", 3, true), listOf("P0171", "P0300", "P0420"))
    verifica("dtc litere", listOf(Raspuns.cod(0x41, 0x23), Raspuns.cod(0x92, 0x34), Raspuns.cod(0xC1, 0), Raspuns.cod(0x1A, 0xBC)), listOf("C0123", "B1234", "U0100", "P1ABC"))
    // readiness: MIL aprins, 2 erori; CAT incomplet, O2 complet
    val s = Stare0101.din("41018207E101")!!
    verifica("mil", s.mil to s.erori, true to 2)
    verifica("teste", s.teste.map { it.nume + it.complet }, listOf("MISFIREtrue", "FUELtrue", "COMPtrue", "CATfalse", "O2true", "O2Htrue", "EGRtrue"))
    verifica("doua ECU", Stare0101.din("410100070000\r410181070000")!!.let { it.mil to it.erori }, true to 1)
    verifica("inghetat", Raspuns.inghetat("420C000E60", Pid.RPM), 920.0)
    verifica("inghetat cod", Raspuns.inghetatCod("4202000171"), "P0171")
    verifica("inghetat nimic", Raspuns.inghetatCod("4202000000"), null)
    verifica("volti", listOf(Raspuns.tensiune("14.1V"), Raspuns.tensiune("12.4"), Raspuns.tensiune("?"), Raspuns.tensiune("0.0V")), listOf(14.1, 12.4, null, null))
    // numai citire
    for (c in listOf("04", "08", "2F01", "3101", "ATPP0CSV01", "ATMA", "AT@3", "0401", "ATSH7E0", "01")) verifica("interzis $c", Elm.permisa(c), false)
    for (c in listOf("0100", "010C0D05040E11", "03", "07", "0A", "020C00", "0902", "ATRV")) verifica("permis $c", Elm.permisa(c), true)
    // initializare, linia K
    val f = Fals(bine + mapOf("0100" to "BUS INIT: OK\r4100BE3EA812", "ATDPN" to "A5", "010C1" to "410C0E60", "010D1" to "NO DATA", "03" to "43000000000000", "07" to "NO DATA"))
    val e = Elm(f); e.porneste()
    verifica("versiune", e.versiune, "ELM327 v1.5")
    verifica("ecu", e.ecu()!!.contains(0x0C), true)
    verifica("K", e.can, false); verifica("protocol", e.protocol, "ISO 14230-4 (KWP FAST)")
    verifica("citire K pe rand", e.citeste(listOf(Pid.RPM, Pid.SPEED)), mapOf(Pid.RPM to 920.0))
    verifica("fara erori", e.erori(3), emptyList<String>()); verifica("mod neacceptat", e.erori(7), null)
    verifica("nu s-a trimis 04", f.trimise.contains("04"), false)
    // adaptor care nu stie numarul de raspunsuri: revine la forma simpla
    val w = Elm(Fals(bine + mapOf("0100" to "4100BE3EB811", "0120" to "412080000000", "ATDPN" to "A3", "010C1" to "?", "010C" to "410C112C", "010D" to "410D00"))); w.porneste(); w.ecu()
    verifica("fara numar", w.citeste(listOf(Pid.RPM, Pid.SPEED)), mapOf(Pid.RPM to 1099.0, Pid.SPEED to 0.0))
    for (c in listOf("010C1", "0902", "050101", "0600", "ATSPA3", "2100")) verifica("permis $c", Elm.permisa(c), true)
    for (c in listOf("041", "0801", "1101", "3B01", "14FF00", "ATSP99", "ATSPAZ", "2F00", "2700", "3000")) verifica("interzis $c", Elm.permisa(c), false)
    // scanarea modulelor (0.3): numai adresele din lista si numai cereri de citire
    for (c in listOf("ATSH8158F1", "ATSH8128F1", "ATIIA60", "ATH1", "3E", "21FF", "2100", "1A80", "1A9F")) verifica("permis scanare $c", Elm.permisa(c), true)
    for (c in listOf("ATSH8133F1", "ATSH8158F2", "ATSHC158F1", "ATIIA33", "ATIIA5", "3E01", "1A00", "21", "21FFF", "1001", "1081", "2701", "3101", "3B9A", "2E0101", "30", "ATMA", "ATSH8158F1\r04")) verifica("interzis scanare $c", Elm.permisa(c), false)
    // scanarea: motorul raspunde la 2101, un modul raspunde la 3E; nimic din afara listei nu pleaca spre masina
    val ts = HashMap(bine); for (i in 0..0xFF) ts["21%02X".format(i)] = "NO DATA"
    ts["2101"] = "610100076100"; ts["3E"] = "7E"; ts["1A80"] = "5A8001"; for (c in listOf("ATPC", "ATSP4", "ATSP5", "ATH1")) ts[c] = "OK"
    for (a in Elm.ADRESE) { ts["ATSH81%02XF1".format(a)] = "OK"; ts["ATIIA%02X".format(a)] = "OK" }
    val fs = Fals(ts); val es = Elm(fs); es.pauza = {}; val pas = ArrayList<String>()
    val sc = es.scanare { _, _, c -> pas.add(c) }
    verifica("scanare motor 2101", sc.first { it.first == "motor 2101" }.second, "610100076100")
    verifica("scanare pornire per modul", fs.trimise.count { it == "ATPC" }, 2 * Elm.ADRESE.size)
    verifica("scanare identificare", fs.trimise.count { it == "1A80" }, 2 * Elm.ADRESE.size)
    verifica("scanare doar permise", fs.trimise.all { Elm.permisa(it) }, true)
    verifica("scanare progres", pas.first(), "motor 2100")
    // PID-uri care tac: dupa 5 lipsuri la rand se sar 5 minute, apoi se incearca iar; un raspuns sterge tot
    val tc = Tacute()
    repeat(4) { tc.noteaza(listOf(Pid.LOAD, Pid.TIMING), setOf(Pid.LOAD), 1000L * it) }
    verifica("tacut 4 lipsuri", tc.sare(Pid.TIMING, 5000), false)
    tc.noteaza(listOf(Pid.TIMING), emptySet(), 5000)
    verifica("tacut 5 lipsuri", tc.sare(Pid.TIMING, 6000), true)
    verifica("vorbitor nesarit", tc.sare(Pid.LOAD, 6000), false)
    verifica("tacut dupa 5 min", tc.sare(Pid.TIMING, 5000 + 300001), false)
    tc.noteaza(listOf(Pid.TIMING), emptySet(), 305002)
    verifica("tacut iar dupa o lipsa", tc.sare(Pid.TIMING, 305003), true)
    tc.noteaza(listOf(Pid.TIMING), setOf(Pid.TIMING), 700000)
    verifica("raspuns sterge", tc.sare(Pid.TIMING, 700001), false)
    verifica("filtreaza", tc.filtru(listOf(Pid.LOAD, Pid.TIMING), 700001), listOf(Pid.LOAD, Pid.TIMING))
    // consumul: din presiunea din admisie (Aygo nu are MAF); ralanti cald masurat pe 20.12: 837 rpm, 27 kPa, aer 20 °C ≈ 0,59 L/h
    verifica("consum ralanti", Format2.r2(Consum.litriPeOra(837.0, null, 27.0, 20.0, 0.0, 0.0, false)), 0.59)
    verifica("consum cu MAF", Format2.r2(Consum.litriPeOra(2000.0, 5.0, 60.0, 20.0, 0.0, 0.0, false)), Format2.r2(5.0 / 14.7 / 745 * 3600))
    verifica("consum trims", Consum.litriPeOra(837.0, null, 27.0, 20.0, 5.0, 5.0, false)!! > Consum.litriPeOra(837.0, null, 27.0, 20.0, 0.0, 0.0, false)!!, true)
    verifica("consum fara MAP", Consum.litriPeOra(1500.0, null, null, 20.0, 0.0, 0.0, false), null)
    verifica("consum injectie taiata", Consum.litriPeOra(2500.0, null, 22.0, 20.0, 0.0, 0.0, true), 0.0)
    verifica("consum motor oprit", Consum.litriPeOra(0.0, null, 100.0, 20.0, 0.0, 0.0, false), 0.0)
    verifica("taiere: frana de motor", Consum.taiereInjectie(60.0, 2200.0, 10.6, 10.6, 0.02), true)
    verifica("taiere: accelerat", Consum.taiereInjectie(60.0, 2200.0, 25.0, 10.6, 0.02), false)
    verifica("taiere: sonda bogata", Consum.taiereInjectie(60.0, 2200.0, 10.6, 10.6, 0.7), false)
    verifica("taiere: ralanti", Consum.taiereInjectie(0.0, 850.0, 10.6, 10.6, 0.02), false)
    verifica("l/100 la 50", Consum.la100(3.0, 50.0), 6.0)
    verifica("l/100 pe loc", Consum.la100(0.6, 2.0), null)
    // rezervorul: 35 L, in bord 6 linii (o linie ≈ 5,8 L); o linie se stinge abia cand s-a golit toata
    verifica("6 linii plin", Consum.linii(35.0), 6)
    verifica("6 linii la 30 L", Consum.linii(30.0), 6)
    verifica("5 linii la 29 L", Consum.linii(29.0), 5)
    verifica("1 linie la 3 L", Consum.linii(3.0), 1)
    verifica("0 linii gol", Consum.linii(0.0), 0)
    verifica("peste rezervor tot 6", Consum.linii(40.0), 6)
    verifica("3 linii -> mijlocul liniei a treia", Consum.litriDinLinii(3), 14.6)
    verifica("6 linii -> 32.1", Consum.litriDinLinii(6), 32.1)
    verifica("am pus 11.2 L peste 10 L", Consum.dupaAlimentare(10.0, 11.2), 21.2)
    verifica("am pus prea mult -> rezervor plin", Consum.dupaAlimentare(30.0, 11.2), 35.0)
    verifica("nu stiam cat era -> nu se stie", Consum.dupaAlimentare(null, 11.2), null)
    verifica("plin corectat cu ce s-a pus intre timp", Consum.factorPlin(20.0, 10.0, 25.0, true), 1.2)
    verifica("primul plin nu corecteaza", Consum.factorPlin(30.0, 0.0, 25.0, false), null)
    verifica("plin prea departe de calcul nu corecteaza", Consum.factorPlin(10.0, 0.0, 30.0, true), null)
    verifica("autonomie 10 L la 5 l/100", Consum.autonomie(10.0, 5.0), 200.0)
    verifica("autonomie fara consum", Consum.autonomie(10.0, 0.0), null)
    // consumul mediu: din drumurile recente cu benzina masurata, pana la ~300 km; prea putini km -> nu se stie
    verifica("mediu 2 drumuri", Consum.consumMediu(listOf(100.0 to 5.0, 100.0 to 7.0)), 6.0)
    verifica("mediu sare drumuri fara litri si scurte", Consum.consumMediu(listOf(50.0 to null, 1.0 to 0.5, 100.0 to 6.0)), 6.0)
    verifica("mediu doar ultimii ~300 km", Consum.consumMediu(listOf(150.0 to 9.0, 150.0 to 9.0, 300.0 to 30.0)), 6.0)
    verifica("mediu prea putini km", Consum.consumMediu(listOf(10.0 to 1.0)), null)
    // inelul de progres: procent care nu scade, cat a trecut si cat mai e
    val pr = Progres("Raport", 10, 0L)
    verifica("progres 0", pr.procent, 0)
    verifica("progres fara estimare", pr.ramas(500), null)
    pr.pas(5, 10, "0601", 10000)
    verifica("progres 50", pr.procent, 50)
    verifica("progres ramas", pr.ramas(10000), 10000L)
    verifica("progres ramas scade", pr.ramas(14000), 6000L)
    pr.pas(6, 20, "050101", 12000)
    verifica("progres nu scade", pr.procent, 50)
    pr.pas(20, 20, "0906", 20000)
    verifica("progres maxim 99 pana la sfarsit", pr.procent, 99)
    pr.gata(21000, "rapoarte/raport.txt")
    verifica("progres 100", pr.procent, 100)
    verifica("progres durata", pr.trecut(99999), 21000L)
    verifica("progres fisier", pr.fisier, "rapoarte/raport.txt")
    verifica("progres din durata trecuta", Progres("x", 10, 0L, 60000).ramas(20000), 40000L)
    val pe = Progres("x", 10, 0L); pe.pas(3, 10, "a", 1000); pe.gata(2000, esuat = "deconectat")
    verifica("progres esuat nu arata 100", pe.procent, 30)
    // linia de comunicare
    verifica("linie 3", Linie.din("3")?.nume, "ISO 9141-2")
    verifica("linie 3 viteza", Linie.din("A3")?.kbit, 10.4)
    verifica("linie 3 fir", Linie.din("3")?.can, false)
    verifica("linie 6", Linie.din("6")?.kbit, 500.0)
    verifica("linie 6 can", Linie.din("6")?.can, true)
    verifica("linie necunoscuta", Linie.din("?"), null)
    // statistica pe comenzi: raspuns, nimic, timp
    verifica("cheie cu numar", Statistica.cheie("010C1"), "010C")
    verifica("cheie toyota", Statistica.cheie("21A3"), "21A3")
    val fst = Fals(bine + mapOf("0105" to "NO DATA", "010C1" to "410C1AF8")); val est = Elm(fst)
    est.comanda("ATRV"); est.comanda("0105"); est.comanda("0105"); est.comanda("010C1")
    val mst = est.statistica.toate().toMap()
    verifica("stat ATRV", mst["ATRV"]?.raspuns, 1)
    verifica("stat nimic", mst["0105"]?.nimic, 2)
    verifica("stat ori", mst["0105"]?.ori, 2)
    verifica("stat cheie", mst["010C"]?.raspuns, 1)
    try { est.comanda("0111", 50) } catch (x: IOException) { }
    verifica("stat fara raspuns", est.statistica.toate().toMap()["0111"]?.nimic, 1)
    // testul de viteza: incearca reglajele adaptorului si il alege pe cel mai rapid fara greseli
    verifica("permis ATAT2", Elm.permisa("ATAT2"), true)
    verifica("permis ATST19", Elm.permisa("ATST19"), true)
    verifica("interzis ATAT3", Elm.permisa("ATAT3"), false)
    verifica("interzis ATST1", Elm.permisa("ATST1"), false)
    val rv = HashMap(bine); rv["010C1"] = "410C1AF8"; for (c in Elm.RITMURI.flatten()) rv[c] = "OK"
    val fv = Fals(rv); val ev = Elm(fv); val pv = ArrayList<Int>()
    val ritm = ev.testRitm(5) { f, t, _ -> pv.add(f * 100 / t) }
    verifica("ritm toate reglajele", ritm.size, Elm.RITMURI.size)
    verifica("ritm fara greseli", ritm.all { it.esecuri == 0 }, true)
    verifica("ritm progres pana la capat", pv.last(), 100)
    verifica("ritm doar permise", fv.trimise.all { Elm.permisa(it) }, true)
    verifica("alege cel mai rapid", Elm.alegeRitm(listOf(Ritm(listOf("ATAT1"), 250, 0), Ritm(listOf("ATAT2"), 140, 0), Ritm(listOf("ATST0F"), 90, 2)))?.comenzi, listOf("ATAT2"))
    verifica("alege nimic fara raspuns", Elm.alegeRitm(listOf(Ritm(listOf("ATAT2"), 140, 3))), null)
    // reglajul ales se pune dupa ce masina raspunde si se scoate la reconectare
    val fr = Fals(bine + mapOf("0100" to "4100BE3EB811", "0120" to "412080000000", "ATDPN" to "A3", "ATAT2" to "OK", "ATAT1" to "OK", "ATST32" to "OK", "ATPC" to "OK", "ATSPA3" to "OK")); val er = Elm(fr); er.reglaj = listOf("ATAT2")
    er.ecu(); verifica("reglaj pus dupa 0100", fr.trimise.indexOf("ATAT2") > fr.trimise.indexOf("0100"), true)
    er.ecu(); verifica("reglaj scos inainte de reconectare", fr.trimise.indexOf("ATST32") in 0 until fr.trimise.lastIndexOf("0100"), true)
    // profilul invatat: se salveaza ca text si se citeste inapoi la fel
    val prof = Profil(linkedMapOf("3" to 2850L, "4" to null, "6" to null), setOf(0x01, 0x0C), setOf("0A", "0902"), linkedMapOf(0xC0 to 4, 0xE4 to 1), true, "0H022", 1234L)
    val prof2 = Profil.din(prof.text())!!
    verifica("profil linii", prof2.linii, prof.linii)
    verifica("profil std", prof2.std, prof.std)
    verifica("profil tacute", prof2.tacute, prof.tacute)
    verifica("profil toyota", prof2.toyota, prof.toyota)
    verifica("profil oglinda", prof2.oglinda, true)
    verifica("profil calibrare", prof2.calibrare, "0H022")
    verifica("profil timp", prof2.t, 1234L)
    verifica("profil stricat", Profil.din("ceva"), null)
    verifica("profil linia buna", prof.linieBuna, "3")
    // corelarea: gaseste singura octetul care e temperatura si perechea care e turatia
    val rnd = java.util.Random(7); val probe = ArrayList<Pair<IntArray, Map<String, Double>>>()
    repeat(200) { i ->
        val apa = 20.0 + i * 0.35; val rpm = 800.0 + rnd.nextInt(2200); val r4 = (rpm * 4).toInt()
        probe.add(intArrayOf((apa + 40).toInt(), rnd.nextInt(256), r4 shr 8, r4 and 255) to mapOf("COOLANT" to (apa + 40).toInt() - 40.0, "RPM" to r4 / 4.0, "SPEED" to rnd.nextInt(100).toDouble(), "AC" to (if (i % 50 < 25) 1.0 else 0.0)))
    }
    val gas = Corelare.cauta(0xE1, probe)
    val apaG = gas.firstOrNull { it.ce == "COOLANT" }
    verifica("corelare apa pozitie", apaG?.poz, 0)
    verifica("corelare apa formula", apaG?.let { Math.round(it.a * 100) / 100.0 to Math.round(it.b) }, 1.0 to -40L)
    val rpmG = gas.firstOrNull { it.ce == "RPM" }
    verifica("corelare rpm 16 biti", rpmG?.let { it.poz to it.lat }, 2 to 2)
    verifica("corelare rpm formula", rpmG?.let { Math.round(it.a * 1000) / 1000.0 }, 0.25)
    verifica("corelare fara zgomot", gas.none { it.poz == 1 }, true)
    verifica("corelare fara viteza", gas.none { it.ce == "SPEED" }, true)
    verifica("corelare putine probe", Corelare.cauta(0xE1, probe.take(10)).isEmpty(), true)
    // valori care merg impreuna (in treapta viteza urmeaza turatia): pe aceiasi octeti ramane doar potrivirea cea mai buna
    val leg2 = ArrayList<Pair<IntArray, Map<String, Double>>>()
    repeat(150) { i -> val rpm = 900.0 + i * 15; val r4 = (rpm * 4).toInt(); val cl = 10.0 + (i % 40) * 2
        leg2.add(intArrayOf(r4 shr 8, r4 and 255, (cl * 2.55).toInt(), 0) to mapOf("RPM" to r4 / 4.0, "SPEED" to rpm / 40 + (i % 3), "THROTTLE" to (cl * 2.55).toInt() / 2.55, "MAP" to 25 + (cl * 2.55).toInt() / 2.55 * 1.1 + (i % 5))) }
    val g2 = Corelare.cauta(0xE1, leg2)
    verifica("suprapuse: doar turatia pe 0-1", g2.filter { it.poz <= 1 }.map { it.ce }, listOf("RPM"))
    verifica("suprapuse: clapeta octet singur", g2.filter { it.poz >= 2 }.map { it.ce to it.lat }, listOf("THROTTLE" to 1))
    // perechea: valorile proaspete citite langa o citire Toyota se pastreaza cu ea si se citesc inapoi la fel
    val per = mapOf("RPM" to 1234.25, "MAP" to 41.0, "THROTTLE" to 12.156862745098039, "AC" to 1.0)
    verifica("pereche dus-intors", Pereche.din(Pereche.text(per)), mapOf("RPM" to 1234.25, "MAP" to 41.0, "THROTTLE" to 12.157, "AC" to 1.0))
    verifica("pereche goala", Pereche.din(null), emptyMap<String, Double>())
    verifica("pereche stricata", Pereche.din("RPM=x;;MAP=40;NUME_NOU=3"), mapOf("MAP" to 40.0))
    verifica("pereche: insotitorii pe rand", (0..3).map { Pereche.insotitori(it, setOf(0x0B, 0x11, 0x04, 0x0E)).map { p -> p.name } }, listOf(listOf("MAP", "THROTTLE", "LOAD"), listOf("MAP", "THROTTLE", "TIMING"), listOf("MAP", "THROTTLE", "LOAD"), listOf("MAP", "THROTTLE", "TIMING")))
    verifica("pereche: doar ce are masina", Pereche.insotitori(0, setOf(0x0B)).map { it.name }, listOf("MAP"))
    // A/C: un bit care urmeaza butonul
    val pac = probe.mapIndexed { i, (b, m) -> intArrayOf(b[0], (if (i % 50 < 25) 0x08 else 0) or 0x01) to m }
    verifica("corelare bit A/C", Corelare.cauta(0xE1, pac).firstOrNull { it.ce == "AC" }?.let { it.poz to it.bit }, 1 to 3)
    // invatarea completa, cu adaptorul fals: linii, tacute, comenzi Toyota, oglinda
    val ti = HashMap(bine); for (i in 0..0xFF) ti["21%02X".format(i)] = "NO DATA"
    ti["0100"] = "4100BE3EB811"; ti["2100"] = "6100BE3EB811"; ti["210C"] = "610C1AF8"; ti["21E0"] = "61E099A20000"; ti["21E4"] = "61E410"
    ti["0A"] = "NO DATA"; ti["0902"] = "NO DATA"; ti["0904"] = "490401303030"; ti["ATPC"] = "OK"; ti["ATSPA3"] = "OK"
    for (p in "3456789") ti["ATSP$p"] = "OK"
    val fi = Fals(ti); val ei = Elm(fi); ei.pauza = {}; ei.protocolStiut = "3"; val pi = ArrayList<Int>()
    val pf = ei.invata(setOf(0x01, 0x0C)) { f, t, _ -> pi.add(f * 100 / t) }
    verifica("invata linii", pf.linii.keys.joinToString(""), "3456789")
    verifica("invata tacute", pf.tacute, setOf("0A", "0902"))
    verifica("invata oglinda", pf.oglinda, true)
    verifica("invata toyota", pf.toyota, mapOf(0xE0 to 4, 0xE4 to 1))
    verifica("invata progres", pi.last(), 100)
    verifica("invata doar permise", fi.trimise.all { Elm.permisa(it) }, true)
    verifica("invata inapoi pe linia masinii", fi.trimise.lastIndexOf("ATSPA3") > fi.trimise.lastIndexOf("ATSP9"), true)
    // ce stie ca tace nu se mai intreaba
    ei.tacuteStiute = setOf("0A"); val n0A = fi.trimise.count { it == "0A" }
    verifica("tacut stiut", ei.erori(0x0A), null); verifica("tacut neintrebat", fi.trimise.count { it == "0A" }, n0A)
    verifica("bloc toyota", ei.blocToyota(0xE4)?.toList(), listOf(0x10))
    // doar ascultare (ATMA): adaptorul nu cere nimic masinii, doar noteaza ce vorbesc altii (Techstream)
    verifica("ATMA nu trece pe drumul obisnuit", Elm.permisa("ATMA"), false)
    val ta = HashMap(bine); for (c in listOf("ATPC", "ATSP3", "ATH1")) ta[c] = "OK"
    ta["ATMA"] = "686AF121E1C1\r486B1061E10000A4\r686AF12101C5"
    val fa = Fals(ta); val ea = Elm(fa); val cadre = ArrayList<String>()
    ea.asculta("3", { cadre.size < 6 }) { cadre.add(it) }
    verifica("ascultare cadre", cadre.take(3), listOf("686AF121E1C1", "486B1061E10000A4", "686AF12101C5"))
    verifica("ascultare nu intreaba masina", fa.trimise.none { it.startsWith("01") || it.startsWith("21") || it.startsWith("09") }, true)
    verifica("ascultare doar ATMA in plus", fa.trimise.filter { it != "ATMA" && it.isNotEmpty() }.all { Elm.permisa(it) }, true)
    verifica("ascultare se opreste", fa.trimise.last(), "")
    verifica("cerere vazuta", Ascultare.cerere("686AF121E1C1"), "21E1")
    verifica("cerere kwp", Ascultare.cerere("C233F12101EE"), "2101")
    verifica("raspuns nu e cerere", Ascultare.cerere("486B1061E10000A4"), null)
    verifica("raspuns vazut", Ascultare.raspuns("486B1061E10000A4"), "61E1" to listOf(0x00, 0x00))
    verifica("text nu e cadru", Ascultare.cerere("BUFFER FULL"), null)
    verifica("adrese scanare", Elm.ADRESE.all { Elm.permisa("ATSH81%02XF1".format(it)) && Elm.permisa("ATIIA%02X".format(it)) }, true)
    // raspunsuri reale de la Toyota Aygo 2006, 20.12.2026
    verifica("info 09", Fisa.masca("490001FC000000", 9), listOf(1, 2, 3, 4, 5, 6))
    verifica("teste 05", Fisa.masca("450001C3800001", 5), listOf(1, 2, 7, 8, 9))
    verifica("teste 06", Fisa.masca("4600FF80000000", 6), listOf(1))
    verifica("calibrare", Fisa.text("49040131304830\r49040232323031\r49040300000000\r49040400000000", 4), "10H02201")
    verifica("suma", Fisa.suma("49060144647E92"), "44647E92")
    Fisa.monitor("460105001F0040")[0].let { verifica("monitor", listOf(it.test, it.componenta, it.valoare, it.limita, it.trecut), listOf(1, 5, 31, 64, true)) }
    Fisa.monitor("460185001F0040")[0].let { verifica("monitor minim", it.trecut, false) }
    verifica("sonda", Fisa.sonda("45010159")!!.let { it.sonda to Math.round(it.valoare * 1000) }, 1 to 445L)
    verifica("fara sonda", Fisa.sonda("NO DATA"), null)
    verifica("sasiu", Fisa.text("49020100000041\r49020242434445\r49020346474849\r4902044A4B4C4D\r4902054E4F5051", 2), "ABCDEFGHIJKLMNOPQ")
    // fiecare cod cu descriere are si explicatie, in ambele limbi
    DtcDetalii.verificaTexte()
    verifica("coduri fara explicatie", Dtc.coduri.filter { !DtcDetalii.cunoscut(it) }, emptyList<String>())
    verifica("necunoscut", DtcDetalii.pentru("P1ABC", true).cauze, emptyList<String>())
    // codurile necunoscute primesc grupa din standard si ce se verifica de obicei la ea
    verifica("grupa aprindere", Dtc.grupa("P0399", true), "aprindere sau rateuri")
    verifica("grupa benzina P2", Dtc.grupa("P2199", true), "benzină și aer")
    verifica("grupa Toyota orientativa", Dtc.grupa("P1349", true), "aprindere sau rateuri (cod Toyota, grupa e orientativă)")
    verifica("grupa retea", Dtc.grupa("U0199", false), "network between computers")
    verifica("descriere necunoscut cu grupa", Dtc.descriere("P0399", true).contains("aprindere"), true)
    val nec = DtcDetalii.pentru("P0399", true)
    verifica("necunoscut: nu ghiceste piesa", nec.cauze, emptyList<String>())
    verifica("necunoscut: verificari pe grupa", nec.verifici.any { it.contains("bujii") }, true)
    verifica("necunoscut: grupa in text", nec.inseamna.contains("aprindere sau rateuri"), true)
    verifica("coduri noi injectoare", listOf("P0261", "P0265", "P0268", "P0444", "P0445", "P0700").all { it in Dtc.coduri && DtcDetalii.cunoscut(it) }, true)
    verifica("cautare cod", Dtc.cautare("P0420"), "https://www.google.com/search?q=Toyota+Aygo+2006+1KR-FE+P0420")
    verifica("cautare cod ciudat", Dtc.cautare("P0420&x=1"), "https://www.google.com/search?q=Toyota+Aygo+2006+1KR-FE+P0420X1")
    val cat = DtcDetalii.pentru("P0420", true); val catEn = DtcDetalii.pentru("P0420", false)
    verifica("P0420: catalizatorul e in galerie", cat.inseamna.contains("galeria de evacuare"), true)
    verifica("P0420: sonda a doua", cat.inseamna.contains("sonda a doua"), true)
    verifica("P0420: stergerea abia dupa reparatie", cat.verifici.any { it.contains("Șterge erorile") }, true)
    verifica("P0420 en", catEn.inseamna.contains("exhaust manifold") && catEn.verifici.any { it.contains("Clear") }, true)
    verifica("P0420 la fel de multe cauze in ambele limbi", cat.cauze.size == catEn.cauze.size && cat.verifici.size == catEn.verifici.size, true)
    // CAN fara cereri grupate: trece singur pe cate una
    val k = Elm(Fals(bine + mapOf("0100" to "4100BE3EA812", "ATDPN" to "A6", "010C0D" to "NO DATA", "010C" to "410C0E60", "010D" to "410D00"))); k.porneste(); k.ecu()
    verifica("CAN", k.can, true); verifica("cereri separate", k.citeste(listOf(Pid.RPM, Pid.SPEED)), mapOf(Pid.RPM to 920.0, Pid.SPEED to 0.0))
    verifica("contact luat", Elm(Fals(bine + ("0100" to "SEARCHING...\rUNABLE TO CONNECT"))).let { it.porneste(); it.ecu() }, null)
    // tendintele, drum cu drum
    val zi = 24L * 3600 * 1000; val azi = 100 * zi
    verifica("tendinta gol", Tendinta.evolutie(emptyList(), azi), null)
    val inc = (0 until 10).map { Punct(azi - (9 - it) * 3 * zi, 14.0 - it * 0.01) } // 27 de zile, scade 0,1 V pe luna
    val evi = Tendinta.evolutie(inc, azi)!!
    verifica("tendinta n", evi.n, 10)
    verifica("tendinta ultim", evi.ultim, 13.91)
    verifica("tendinta pe luna", Math.round(evi.peLuna!! * 1000), -100L)
    verifica("tendinta dreapta la ultim", Math.round(evi.dreapta(azi)!! * 100), 1391L)
    verifica("incarcare buna", Tendinta.verdict(Urma.INCARCARE, evi), 0)
    verifica("prea putine pentru pe luna", Tendinta.evolutie(inc.take(4), azi)!!.peLuna, null)
    verifica("prea apropiate pentru pe luna", Tendinta.evolutie((0 until 6).map { Punct(azi - it * 3600000L, 14.0) }, azi)!!.peLuna, null)
    verifica("media doar ultimele 30 zile", Tendinta.evolutie(listOf(Punct(azi - 60 * zi, 20.0), Punct(azi - zi, 5.0), Punct(azi, 7.0)), azi)!!.medie30, 6.0)
    verifica("media cand nu e nimic recent", Tendinta.evolutie(listOf(Punct(azi - 90 * zi, 5.0), Punct(azi - 60 * zi, 9.0)), azi)!!.medie30, 9.0)
    fun ev(v: Double, luna: Double? = null) = Evolutie(10, v, v, luna, null, null)
    verifica("incarcare slaba", Tendinta.verdict(Urma.INCARCARE, ev(13.0)), 1)
    verifica("incarcare rea", Tendinta.verdict(Urma.INCARCARE, ev(12.6)), 2)
    verifica("supraincarcare", Tendinta.verdict(Urma.INCARCARE, ev(15.4)), 2)
    verifica("incarcare care scade", Tendinta.verdict(Urma.INCARCARE, ev(13.8, -0.3)), 1)
    verifica("corectie buna", Tendinta.verdict(Urma.CORECTIE, ev(2.0, 0.5)), 0)
    verifica("corectie care fuge", Tendinta.verdict(Urma.CORECTIE, ev(6.0, 4.0)), 1)
    verifica("corectie mare", Tendinta.verdict(Urma.CORECTIE, ev(-16.0)), 2)
    verifica("ralanti bun", Tendinta.verdict(Urma.RALANTI, ev(870.0)), 0)
    verifica("ralanti mare", Tendinta.verdict(Urma.RALANTI, ev(1050.0)), 1)
    verifica("ralanti instabil", Tendinta.verdict(Urma.STABILITATE, ev(76.0)), 1)
    verifica("incalzire lunga", Tendinta.verdict(Urma.INCALZIRE, ev(18.0)), 1)
    verifica("consum care urca", Tendinta.verdict(Urma.CONSUM, ev(6.0, 0.9)), 1)
    verifica("consum stabil", Tendinta.verdict(Urma.CONSUM, ev(6.0, 0.2)), 0)
    // protocol strain: nu se pretinde ELM327
    val strain = try { Elm(Fals(mapOf("ATZ" to "\u0001\u0002", "ATI" to "\u0001", "ATE0" to "\u0003"))).porneste(); "acceptat" } catch (x: AdaptorNecunoscut) { "refuzat" }
    verifica("adaptor strain", strain, "refuzat")
    println("$n verificari trecute")
}

package ro.aygo.dashboard

import android.app.*
import android.bluetooth.BluetoothAdapter
import android.content.*
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.*
import ro.aygo.date.Baza
import ro.aygo.obd.*
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue

/** Tine legatura cu adaptorul, citeste motorul, scrie istoricul. Independent de radio. */
class ObdService : Service() {
    private lateinit var st: Setari
    private lateinit var baza: Baza
    private val text: Context get() = Setari.inLimba(this) // limba se poate schimba din mers
    private var fir: Thread? = null
    @Volatile private var viu = true
    @Volatile private var leg: Legatura? = null
    @Volatile private var elm: Elm? = null
    private var wl: PowerManager.WakeLock? = null
    private val bt = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_POWER_CONNECTED || i.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_ON) trezeste() }
    }

    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() {
        st = Setari(this); baza = Baza.ia(this); acum = this
        sincron()
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("obd", "OBD", NotificationManager.IMPORTANCE_LOW))
        startForeground(2, Notification.Builder(this, "obd").setSmallIcon(R.drawable.ic_motor).setContentTitle("Aygo OBD").setOngoing(true).setShowWhen(false)
            .setContentIntent(PendingIntent.getActivity(this, 5, Intent(this, MainActivity::class.java), 0)).build())
        wl = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aod:obd").apply { setReferenceCounted(false); acquire() }
        registerReceiver(bt, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED).apply { addAction(Intent.ACTION_POWER_CONNECTED) })
        fir = Thread({ ruleaza() }, "obd").apply { start() }
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int { trezeste(); return START_STICKY }
    override fun onDestroy() {
        viu = false; acum = null; elm?.oprit = true
        val l = leg; val f = fir
        Thread { f?.join(1500); f?.interrupt(); l?.inchide() }.start()
        unregisterReceiver(bt)
        Live.goleste(); Live.faza = Faza.OPRIT
        wl?.let { if (it.isHeld) it.release() }
    }

    private val somn = Object()
    private var treaz = false
    private fun trezeste() { synchronized(somn) { treaz = true; somn.notifyAll() } }
    private fun asteapta(ms: Long) { synchronized(somn) { if (!treaz) somn.wait(ms); treaz = false } }
    private fun jurnal(s: String) = JurnalObd.scrie(this, s)
    /** Incarcator de priza sau de masina (AC); laptopul (USB) si bateria nu se socotesc. */
    private fun pePrizaMasinii() = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == BatteryManager.BATTERY_PLUGGED_AC
    private fun faza(f: Faza) { if (viu) Live.faza = f }

    private fun ruleaza() {
        var esecuri = 0
        // un serviciu repornit repede (contact luat si pus) nu are voie sa vorbeasca cu adaptorul in acelasi timp cu cel vechi
        firVechi?.takeIf { it !== Thread.currentThread() }?.let { v -> if (v.isAlive) { jurnal("astept bucla OBD veche"); v.join(5000); if (v.isAlive) jurnal("bucla OBD veche inca ruleaza") } }
        firVechi = Thread.currentThread()
        try {
            baza.curata()
            while (viu) {
                val a = st.adaptor
                if (a == null) { faza(Faza.FARA_ADAPTOR); asteapta(60000); continue }
                faza(Faza.CONECTARE); Live.detaliu = a.nume; JurnalObd.amanuntit = esecuri < 3
                try {
                    val (e, l, cale) = Conectare.conecteaza(this, a, st.cale, { if (JurnalObd.amanuntit) jurnal(it) }) { x, y -> elm = x; leg = y; if (!viu) throw IOException("oprit") }
                    st.cale = cale
                    Live.elm = e.versiune; Live.legatura = l.descriere; jurnal("ADAPTOR OK: ${e.versiune} prin ${l.descriere}")
                    e.statistica = Live.statistica; e.reglaj = st.reglaj; e.tacuteStiute = st.profil?.tacute ?: emptySet()
                    esecuri = 0
                    e.protocolStiut = st.p.getString("protocol", "")!!
                    if (st.ascultarePana > System.currentTimeMillis()) { asculta(e); e.porneste() } // dupa ascultare, adaptorul de la zero
                    try { masina(e) } finally { e.incheie() }
                } catch (e: InterruptedException) { throw e }
                catch (e: AdaptorNecunoscut) { Live.detaliu = "ELM327?"; faza(Faza.ESEC); jurnal(e.message!!); esecuri += 2 }
                catch (e: Exception) { if (viu) { if (Live.faza != Faza.REPAUS) { faza(Faza.ESEC); Live.detaliu = e.message ?: "" }; jurnal("legatura: $e"); esecuri++ } }
                leg?.inchide(); leg = null; elm = null
                Live.goleste()
                if (viu && Live.faza == Faza.REPAUS) {
                    // in repaus tableta are voie sa doarma; o trezesc priza, Bluetooth-ul sau deschiderea aplicatiei
                    wl?.release(); try { asteapta(3600000L) } finally { if (viu) wl?.acquire() }
                } else if (viu) asteapta(if (esecuri >= 15 && !pePrizaMasinii()) 300000L else longArrayOf(3000, 5000, 10000, 20000, 30000, 60000)[minOf(esecuri, 5)])
            }
        } catch (e: InterruptedException) { } finally { drum.inchide(); leg?.inchide() }
    }

    /** Legatura cu adaptorul e buna; asteapta contactul si citeste cat timp raspunde motorul. */
    private fun masina(e: Elm) {
        var tacut = SystemClock.elapsedRealtime()
        while (viu) {
            Live.volt = e.tensiune()
            val s = e.ecu()
            if (s == null) jurnal("motorul tace, ${Live.volt} V")
            if (s != null) {
                Live.acceptate = s; Live.protocol = e.protocol; Live.linie = e.protocolStiut; st.p.edit().putString("protocol", e.protocolStiut).apply(); faza(Faza.ACTIV)
                jurnal("MASINA OK: ${e.protocol}; PID-uri: " + s.joinToString(" ") { "%02X".format(it) })
                try { citeste(e, s) } catch (x: EcuTace) { jurnal("motorul nu mai raspunde: ${x.message}") }
                tacut = SystemClock.elapsedRealtime()
                Live.valori.clear(); Live.toyota.clear(); Live.stare = null; Live.motor = null
            }
            faza(Faza.FARA_CONTACT)
            // protectia bateriei: cu contactul luat nu tinem adaptorul treaz degeaba
            if (Live.incarca) tacut = SystemClock.elapsedRealtime()
            val v = Live.volt; val min = (SystemClock.elapsedRealtime() - tacut) / 60000
            if (min >= 10 || min >= 1 && v != null && v < st.prag) { faza(Faza.REPAUS); jurnal("repaus, bateria la $v V"); throw IOException("repaus") }
            drum.verifica()
            JurnalObd.amanuntit = false
            asteapta(6000) // linia K cere peste 5 secunde de liniste inainte de o noua incercare
        }
    }

    private fun citeste(e: Elm, acc: Set<Int>) {
        JurnalObd.amanuntit = true
        scaneaza(e)
        val rapide = Pid.values().filter { it.ritm == 1 && it.cod in acc }
        var im = 0; var il = 0; var ciclu = 0; var goale = 0
        var tVolt = 0L; var tStare = SystemClock.elapsedRealtime(); var tRitm = tStare; var citiri = 0
        // PID-urile anuntate dar mute se sar cate 5 minute; turatia si viteza se cer mereu
        val tacute = Tacute(); var sariteInainte = emptyList<Pid>()
        // observarea citirilor Toyota din profil: una la cateva cicluri, cu motorul pornit, pana are destule probe fiecare
        val obsToyota = st.profil?.toyota?.keys?.toList().orEmpty(); val numar = HashMap(if (obsToyota.isEmpty()) emptyMap() else baza.numarToyota()); var io = 0
        // cele care stau pe loc (liste, constante) nu mai merita timpul de pe linie: dupa PE_LOC probe identice se lasa
        val feluri = HashMap(if (obsToyota.isEmpty()) emptyMap() else baza.feluriToyota()); val prima = HashMap<Int, String>()
        // semnalele Toyota aratate pe pagina Motor: E8 la fiecare al doilea ciclu, E4 o data din patru citiri ale lor
        val afis = ToyotaSemnale.deCitit(obsToyota.toSet())
        // pe linia K (~0,25 s pe intrebare) fiecare tura e turatia, viteza si o singura cerere in plus: ~0,75 s, "in timp real"
        val plan = Planificator<Any> { k -> when (k) { is Pid -> Planificator.dorit(k); 0xE4 -> Planificator.E4; OBS -> Planificator.OBSERVARE; else -> Planificator.E8 } }
        fun deObservat() = obsToyota.filter { (numar[it] ?: 0) < OBSERVARI && !((numar[it] ?: 0) >= PE_LOC && (feluri[it] ?: 0) <= 1) }
        while (viu) {
            cereri.poll()?.let { it(e) }
            val stinse = st.stinse
            val t0 = SystemClock.elapsedRealtime()
            val medii = tacute.filtru(Pid.values().filter { it.ritm == 2 && it.cod in acc && it.name !in stinse }, t0)
            val lente = tacute.filtru(Pid.values().filter { it.ritm == 3 && it.cod in acc && it.name !in stinse }, t0)
            val l = ArrayList(rapide)
            var extra: Any? = null
            if (e.can) {
                repeat(minOf(3, medii.size)) { l.add(medii[im++ % medii.size]) }
                if (lente.isNotEmpty()) l.add(lente[il++ % lente.size])
            } else {
                val cand = ArrayList<Any>(medii + lente)
                if ((Live.v(Pid.RPM, 5000) ?: 0.0) > 0) { cand.addAll(afis); if (deObservat().isNotEmpty()) cand.add(OBS) }
                extra = plan.alege(t0, cand)
                if (extra is Pid) l.add(extra)
            }
            val r = e.citeste(l.distinct())
            val t = SystemClock.elapsedRealtime()
            extra?.let { plan.facut(it, t) }
            tacute.noteaza(l.filter { it.ritm != 1 }, r.keys, t)
            tacute.sarite(t).let { if (it != sariteInainte) { if (it.isNotEmpty()) jurnal("nu raspund, le sar 5 min: ${it.joinToString { p -> p.name }}"); sariteInainte = it } }
            if (r.isEmpty()) { if (++goale >= 4) throw EcuTace("fara date") } else goale = 0
            for ((p, v) in r) {
                Live.valori[p] = Live.V(v, t)
                val x = Live.extreme[p]; Live.extreme[p] = minOf(x?.first ?: v, v) to maxOf(x?.second ?: v, v)
            }
            citiri += r.size
            if (t - tRitm >= 3000) { Live.ritm = citiri * 1000.0 / (t - tRitm); citiri = 0; tRitm = t }
            motor(e, r[Pid.RPM])
            if (t - tVolt > 5000) { Live.volt = e.tensiune(); tVolt = t }
            if (t - tStare > 30000) {
                tStare = t
                val x = e.stare(); val y = Live.stare
                if (x != null) { Live.stare = x; if (y != null && (x.erori != y.erori || x.mil != y.mil)) scaneaza(e) }
            }
            drum.proba()
            val toyotaAcum = if (e.can) afis.isNotEmpty() && ciclu % 2 == 1 && (r[Pid.RPM] ?: 0.0) > 0 else extra is Int
            if (toyotaAcum) {
                val id = if (extra is Int) extra else if (afis.size > 1 && ciclu % 8 == 3) afis[1] else afis[0]
                e.blocToyota(id)?.let { b -> val tt = SystemClock.elapsedRealtime(); for ((k, v) in ToyotaSemnale.citeste(id, b)) Live.toyota[k] = Live.V(v, tt) }
            }
            val observAcum = if (e.can) obsToyota.isNotEmpty() && ciclu % 2 == 1 && (r[Pid.RPM] ?: 0.0) > 0 else extra == OBS
            if (observAcum) {
                val de = deObservat()
                // o data din cele care se schimba (acolo e ce merita decodat), o data pe rand din toate cele dorite
                val vari = de.filter { (feluri[it] ?: 0) >= 2 }; val k = io++
                if (de.isNotEmpty()) { val id = if (k % 2 == 0 && vari.isNotEmpty()) vari[k / 2 % vari.size] else de[k / 2 % de.size]; e.blocToyota(id)?.let { b ->
                    // langa ea: turatia si viteza de chiar dinainte, presiunea, clapeta si sarcina sau avansul de chiar dupa;
                    // apa, aerul si corectia lunga se schimba incet, merg si din ultimele 10 s
                    val tb = SystemClock.elapsedRealtime()
                    // pe linia K insotitorii nu se mai cer separat (ar opri turatia): se iau cele proaspete deja citite
                    val dupa = if (e.can) e.citeste(Pereche.insotitori(k, acc).filter { it.name !in stinse }) else emptyMap()
                    val t2 = SystemClock.elapsedRealtime()
                    for ((p, v) in dupa) Live.valori[p] = Live.V(v, t2)
                    val std = HashMap<String, Double>()
                    for ((p, v) in Live.valori) if (tb - v.t <= (if (p.ritm == 3) (if (e.can) 10000 else 90000) else if (e.can) 0 else 4000)) std[p.name] = v.v
                    for ((p, v) in r) std[p.name] = v
                    for ((p, v) in dupa) std[p.name] = v
                    std["AC"] = if (st.ac) 1.0 else 0.0
                    baza.scrieToyota(System.currentTimeMillis(), id, b, Pereche.text(std)); numar[id] = (numar[id] ?: 0) + 1
                    val h = b.joinToString("") { "%02X".format(it) }
                    if (feluri[id] == null) feluri[id] = 1
                    if (prima.getOrPut(id) { h } != h && (feluri[id] ?: 0) < 2) feluri[id] = 2
                } }
            }
            alerte()
            if (++ciclu == 12) JurnalObd.amanuntit = false // de aici in colo doar evenimentele, nu fiecare citire
            if (st.pauza > 0) Thread.sleep(st.pauza.toLong())
        }
    }

    private var rece = 0L
    /** Motor pornit / oprit, dupa turatie. Cat e oprit urmareste tensiunea, ca sa prinda scaderea de la demaraj. */
    private var vMin: Double? = null
    private fun motor(e: Elm, rpm: Double?) {
        if (rpm == null) return
        val acum = rpm >= 400 || Live.motor == true && rpm > 0 // sub 400 rpm invarte doar demarorul
        if (Live.motor != acum) {
            val inainte = Live.motor
            Live.motor = acum; Live.motorDin = SystemClock.elapsedRealtime()
            if (acum && inainte == false) vMin?.let { Live.pornireVolt = it; if (it < 9.6) alerta("demaraj", text.getString(R.string.al_demaraj, Format.nr(it, 1))) }
            jurnal("motor " + (if (acum) "PORNIT" else "OPRIT") + ", ${rpm.toInt()} rpm, ${Live.volt} V" + if (acum && vMin != null) ", minim la demaraj $vMin V" else "")
            vMin = null
        }
        if (!acum) e.tensiune()?.let { Live.volt = it; vMin = minOf(vMin ?: it, it) }
    }

    /**
     * Doar ascultare: tableta nu cere nimic masinii, doar scrie tot ce trece pe linie (de exemplu ce intreaba Techstream
     * printr-un cablu Y) in rapoarte/ascultare_....txt. Se opreste la ora aleasa sau cand e oprita din Setari.
     */
    private fun asculta(e: Elm) {
        faza(Faza.CONECTARE); Live.detaliu = text.getString(R.string.asc_detaliu); jurnal("--- doar ascultare")
        val t0 = System.currentTimeMillis(); val total = maxOf(1, ((st.ascultarePana - t0) / 1000).toInt())
        val p = incepe(this, "ascultare", R.string.pr_ascultare, total, total * 1000L)
        Live.ascultate = 0; Live.cereriVazute.clear()
        val d = java.io.File(getExternalFilesDir(null), "rapoarte").apply { mkdirs() }
        val f = java.io.File(d, "ascultare_" + java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT).format(java.util.Date(t0)) + ".txt")
        val z = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.ROOT)
        val linie = st.profil?.linieBuna ?: st.p.getString("protocol", "")!!.ifEmpty { "3" }
        f.bufferedWriter().use { w ->
            w.write("# Aygo Bord - doar ascultare pe linia ATSP$linie; tableta nu a trimis nimic masinii\n# ora  cadru (antet + date + suma)  ce este\n")
            var ultim = ""
            fun continua(): Boolean {
                val t = System.currentTimeMillis()
                p.pas(((t - t0) / 1000).toInt(), total, ultim, t)
                return viu && st.ascultarePana > t
            }
            try {
                e.asculta(linie, ::continua) { c ->
                    val t = System.currentTimeMillis(); ultim = c
                    val cer = Ascultare.cerere(c); val rsp = if (cer == null) Ascultare.raspuns(c) else null
                    w.write(z.format(java.util.Date(t)) + "  " + c + (cer?.let { "   cerere $it" } ?: rsp?.let { "   raspuns " + it.first + " " + it.second.joinToString(" ") { x -> "%02X".format(x) } } ?: "") + "\n")
                    Live.ascultate++; cer?.let { Live.cereriVazute.merge(it, 1, Int::plus) }
                }
            } catch (x: IOException) { termina(p, "ascultare", "rapoarte/" + f.name, x.message ?: "?"); throw x }
        }
        st.ascultarePana = 0
        termina(p, "ascultare", "rapoarte/" + f.name)
        jurnal("--- gata ascultarea: ${Live.ascultate} cadre; cereri: " + Live.cereriVazute.entries.sortedByDescending { it.value }.take(30).joinToString(" ") { it.key + "x" + it.value })
    }

    /** [pr] = inelul de progres, cand scanarea e ceruta de sofer; [total] = pasii operatiei din care face parte. */
    private fun scaneaza(e: Elm, pr: Progres? = null, total: Int = 5) {
        Live.scaneaza = true
        fun pas(k: Int, ce: String) { pr?.pas(k, total, ce, System.currentTimeMillis()) }
        try {
            pas(0, "0101"); Live.stare = e.stare()
            pas(1, "03"); Live.memorate = e.erori(3); pas(2, "07"); Live.asteptare = e.erori(7); pas(3, "0A"); Live.permanente = e.erori(0x0A)
            pas(4, "02"); Live.cadru = if (Live.memorate.isNullOrEmpty()) null else e.inghetat(); pas(5, "")
            val t = System.currentTimeMillis()
            val c = Live.cadru?.let { it.first to it.second.entries.joinToString(" · ") { (p, v) -> p.name + " " + Format.nr(v, p.zecimale) + " " + p.unitate } }
            val noi = baza.scrieErori("stored", Live.memorate ?: emptyList(), c, t) + baza.scrieErori("pending", Live.asteptare ?: emptyList(), null, t) + baza.scrieErori("permanent", Live.permanente ?: emptyList(), null, t)
            Live.scanat = t
            jurnal("scanare: memorate ${Live.memorate}, in asteptare ${Live.asteptare}, permanente ${Live.permanente}, MIL ${Live.stare?.mil}")
            noi.distinct().firstOrNull()?.let { alerta("dtc$it", it + " · " + Dtc.descriere(it, st.limba == "ro")) }
        } finally { Live.scaneaza = false }
    }

    // ---- alerte ----
    private val spuse = HashMap<String, Long>()
    private val registru by lazy { Registru(this) }
    private var voltRau = 0L
    private var ultimaAlerta = 0L
    private fun alerte() {
        val t = SystemClock.elapsedRealtime()
        Live.v(Pid.COOLANT, 90000)?.let { if (it >= 108) alerta("cald", text.getString(R.string.al_cald, it.toInt())) }
        val v = Live.volt; val rpm = Live.v(Pid.RPM)
        if (v != null && rpm != null && rpm > 1200 && (v < 13.0 || v > 15.2)) { if (voltRau == 0L) voltRau = t; if (t - voltRau > 15000) alerta("volt", text.getString(R.string.al_volt, Format.nr(v, 1))) } else voltRau = 0
        val apa = Live.v(Pid.COOLANT, 90000)
        if (rpm != null && apa != null && rpm > 3500 && apa < 50) { if (rece == 0L) rece = t; if (t - rece > 3000) alerta("rece", text.getString(R.string.al_rece, apa.toInt())) } else rece = 0
        // rezerva si uleiul: estimate, deci se spun rar
        registru.litri?.let { if (ro.aygo.obd.Consum.linii(it) <= 1) alerta("benzina", text.getString(R.string.al_benzina, Format.nr(it, 0), registru.kmRamasi()?.let { k -> Math.round(k).toString() } ?: "?"), 1200000) }
        if (registru.uleiAproape()) alerta("ulei", text.getString(R.string.ulei) + ": " + textUlei(text, registru), 4 * 3600000L)
        if (Live.alerta != null && t - ultimaAlerta > 12000) Live.alerta = null
    }
    private fun alerta(ce: String, mesaj: String, pauza: Long = 300000) {
        val t = SystemClock.elapsedRealtime()
        spuse[ce]?.let { if (t - it < pauza) return }
        spuse[ce] = t; ultimaAlerta = t; Live.alerta = mesaj; jurnal("ALERTA $mesaj")
        if (st.sunet) try {
            val g = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
            g.startTone(ToneGenerator.TONE_PROP_BEEP2, 600)
            Handler(Looper.getMainLooper()).postDelayed({ g.release() }, 1000)
        } catch (e: RuntimeException) { jurnal("sunetul de alerta nu a pornit: $e") }
    }

    // ---- drumul curent ----
    private inner class Calator {
        var id = 0L; var tUltim = 0L; var tMotor = 0L; var tScris = 0L
        var vUltim = 0.0; var vmax: Double? = null; var srpm = 0.0; var nrpm = 0; var tmax: Double? = null
        var litri = 0.0; var cuLitri = 0; var fara = 0
        val lot = ArrayList<Baza.Proba>()
        private var dkm = 0.0; private var dl = 0.0
        private val reg by lazy { Registru(this@ObdService) }
        fun proba() {
            val t = SystemClock.elapsedRealtime()
            if (t - tUltim < 1000) return
            val rpm = Live.v(Pid.RPM, 3000)
            if (rpm != null && rpm >= 200) tMotor = t else { verifica(); if (id == 0L || rpm == null) return }
            val ceas = System.currentTimeMillis()
            if (id == 0L) {
                id = baza.drumNou(ceas); Live.inceput = ceas; Live.km = 0.0
                vmax = null; srpm = 0.0; nrpm = 0; tmax = null; litri = 0.0; cuLitri = 0; fara = 0; vUltim = 0.0; tUltim = t
                Live.extreme.clear(); jurnal("drum nou $id")
            }
            val dt = minOf(t - tUltim, 5000L) / 1000.0; tUltim = t
            val v = Live.v(Pid.SPEED, 4000)
            if (v != null) { val x = (v + vUltim) / 2 * dt / 3600; Live.km += x; dkm += x; vUltim = v; vmax = maxOf(vmax ?: 0.0, v) } else vUltim = 0.0
            srpm += rpm; nrpm++
            Live.v(Pid.COOLANT, 90000)?.let { tmax = maxOf(tmax ?: -99.0, it) }
            val d = debit(rpm); if (d != null) { litri += d * dt; dl += d * dt; cuLitri++ } else fara++
            // consumul pe ecran: corectat cu ce s-a invatat la plinuri, netezit pe cateva secunde
            Live.lph = d?.let { val n = it * 3600 * reg.factor; Live.lph?.let { o -> o * 0.6 + n * 0.4 } ?: n }
            val m = HashMap<Pid, Double>()
            for (p in Pid.values()) Live.v(p, if (p.ritm == 3) 90000 else 5000)?.let { m[p] = it }
            val x = Baza.Proba(ceas, Live.volt, m, st.ac, d?.let { it * 3600 }); lot.add(x)
            synchronized(Live.coada) { Live.coada.addLast(x); while (Live.coada.size > 180) Live.coada.removeFirst() }
            if (t - tScris > 10000) { tScris = t; scrie(ceas) }
        }
        /** Pozitia clapetei cu piciorul ridicat: cea mai mica vazuta. */
        private var clapetaRepaus: Double? = null
        /** Litri pe secunda, estimati din aerul consumat (Consum); 0 la frana de motor; null cand masina nu da destule date. */
        private fun debit(rpm: Double): Double? {
            val cl = Live.v(Pid.THROTTLE, 8000); if (cl != null) clapetaRepaus = minOf(clapetaRepaus ?: cl, cl)
            // injectia taiata o spune direct semnalul Toyota E8 (sigur); fara el, dupa clapeta si sonda
            val taiata = Live.toyota("T_TAIERE", 4000)?.let { it > 0.5 } ?: Consum.taiereInjectie(Live.v(Pid.SPEED, 5000), rpm, cl, clapetaRepaus, Live.v(Pid.O2S1, 5000))
            return Consum.litriPeOra(rpm, Live.v(Pid.MAF, 5000), Live.v(Pid.MAP, 5000), Live.v(Pid.INTAKE, 90000), Live.v(Pid.STFT), Live.v(Pid.LTFT, 90000), taiata)?.let { it / 3600 }
        }
        private fun scrie(ceas: Long) {
            if (id == 0L || lot.isEmpty()) return
            baza.scrieProbe(id, lot); lot.clear()
            reg.adauga(dkm, dl); dkm = 0.0; dl = 0.0
            baza.scrieDrum(id, ceas, Live.km, vmax, if (nrpm == 0) null else srpm / nrpm, tmax, if (cuLitri > 60 && cuLitri > 9 * fara) litri else null)
        }
        /** Motorul oprit de 2 minute: drumul s-a incheiat. O oprire scurta ramane acelasi drum. */
        fun verifica() { if (id != 0L && SystemClock.elapsedRealtime() - tMotor > 120000) inchide() }
        fun inchide() {
            if (id == 0L) return
            try { scrie(System.currentTimeMillis()) } catch (e: Exception) { jurnal("drum: $e") }
            jurnal("drum incheiat: ${Format.nr(Live.km, 1)} km"); id = 0; Live.inceput = 0
            sincron()
        }
    }
    private val drum = Calator()
    /** Copia pentru laptop (Aygo OBD pentru Windows o ia singura prin cablu), in fundal: nu tine citirea pe loc. */
    private fun sincron() = Thread { try { baza.sincron() } catch (e: Exception) { jurnal("sincron: $e") } }.apply { priority = Thread.MIN_PRIORITY }.start()
    private val cereri = LinkedBlockingQueue<(Elm) -> Unit>()

    companion object {
        @Volatile private var acum: ObdService? = null
        val pornit get() = acum != null
        fun porneste(c: Context) { c.startForegroundService(Intent(c, ObdService::class.java)) }
        fun opreste(c: Context) { c.stopService(Intent(c, ObdService::class.java)) }
        /** false = nu suntem conectati la motor */
        fun scaneazaAcum(): Boolean {
            val s = acum ?: return false; if (Live.faza != Faza.ACTIV) return false
            Live.scaneaza = true
            s.cereri.add { e -> val p = incepe(s, "scanare", R.string.pr_scanare, 5); prinde(p, "scanare") { s.scaneaza(e, p) }; termina(p, "scanare") }
            return true
        }
        /** Porneste inelul de progres din diagnoza. */
        private fun incepe(s: ObdService, cheie: String, titlu: Int, total: Int, estimat: Long? = s.st.durata(cheie)) =
            Progres(s.text.getString(titlu), total, System.currentTimeMillis(), estimat).also { Live.progres = it }
        /** Opreste inelul: gata (cu fisierul salvat) sau oprit cu motiv. Durata buna se tine minte pentru data viitoare. */
        fun termina(p: Progres, cheie: String, fisier: String? = null, esuat: String? = null) {
            if (p.gata) return
            p.gata(System.currentTimeMillis(), fisier, esuat)
            if (esuat == null) acum?.st?.durata(cheie, p.trecut(0))
        }
        private inline fun <T> prinde(p: Progres, cheie: String, f: () -> T): T =
            try { f() } catch (x: IOException) { termina(p, cheie, esuat = x.message ?: "?"); throw x } catch (x: RuntimeException) { termina(p, cheie, esuat = x.message ?: "?"); throw x }
        /** Testul de viteza: cel mai rapid reglaj al adaptorului la care motorul raspunde mereu; il tine minte. */
        fun testViteza(gata: (List<Ritm>, List<String>) -> Unit): Boolean {
            val s = acum ?: return false; if (Live.faza != Faza.ACTIV || Live.scaneaza || scanareActiva.isNotEmpty()) return false
            Live.scaneaza = true
            s.cereri.add { e ->
                val p = incepe(s, "viteza", R.string.pr_viteza, Elm.RITMURI.size * 15)
                val l = prinde(p, "viteza") { try { e.testRitm(15) { k, t, c -> p.pas(k, t, c, System.currentTimeMillis()) } } finally { Live.scaneaza = false } }
                val bun = Elm.alegeRitm(l); val obisnuit = l[0]
                // alt reglaj doar daca e cu cel putin 15% mai rapid (sau daca cel obisnuit a avut goluri)
                val ales = if (bun != null && bun.comenzi != Elm.RITMURI[0] && (obisnuit.esecuri > 0 || bun.ms <= obisnuit.ms * 0.85)) bun.comenzi else emptyList()
                prinde(p, "viteza") { e.aplicaRitm(ales) }; s.st.reglaj = ales
                s.jurnal("test viteza: " + l.joinToString("; ") { it.comenzi.joinToString(" ") + " " + it.ms + " ms, " + it.esecuri + " fara raspuns" } + " -> " + ales.ifEmpty { listOf("obisnuit") }.joinToString(" "))
                termina(p, "viteza")
                Handler(Looper.getMainLooper()).post { gata(l, ales) }
            }
            return true
        }
        /** Cate probe se strang pentru fiecare citire Toyota (~10-15 min de mers fiecare). */
        const val OBSERVARI = 2000
        private const val OBS = "observare"
        /** Dupa atatea probe identice, o citire Toyota se socoteste fixa si nu se mai cere. */
        const val PE_LOC = 40
        /** Invatarea completa: liniile, comenzile care tac, citirile Toyota si reglajul adaptorului. Numai cu masina pe loc. */
        fun invatare(gata: (Profil) -> Unit): Boolean {
            val s = acum ?: return false; if (Live.faza != Faza.ACTIV || (Live.v(Pid.SPEED) ?: 0.0) > 0 || Live.scaneaza || scanareActiva.isNotEmpty()) return false
            Live.scaneaza = true
            s.cereri.add { e ->
                JurnalObd.amanuntit = true; s.jurnal("--- invatare completa")
                val p = incepe(s, "invatare", R.string.pr_invatare, 406 + 40)
                val pr = prinde(p, "invatare") {
                    try {
                        val x = e.invata(Live.acceptate ?: emptySet()) { k, t, c -> p.pas(k, t + 40, c, System.currentTimeMillis()) }
                        val l = e.testRitm(10) { k, t, c -> p.pas(406 + k * 40 / t, 446, c, System.currentTimeMillis()) }
                        val bun = Elm.alegeRitm(l); val o = l[0]
                        val ales = if (bun != null && bun.comenzi != Elm.RITMURI[0] && (o.esecuri > 0 || bun.ms <= o.ms * 0.85)) bun.comenzi else emptyList()
                        e.aplicaRitm(ales); s.st.reglaj = ales
                        x
                    } finally { Live.scaneaza = false; JurnalObd.amanuntit = false }
                }
                s.st.profil = pr
                val f = try { java.io.File(s.getExternalFilesDir(null), "rapoarte").let { d -> d.mkdirs(); java.io.File(d, "profil_" + java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT).format(java.util.Date()) + ".txt").apply { writeText(pr.text() + "\nreglaj=" + s.st.reglaj.joinToString(" ") + "\n") } } } catch (x: Exception) { null }
                s.jurnal("--- gata invatare: " + pr.text().replace("\n", "; "))
                termina(p, "invatare", f?.let { "rapoarte/" + it.name })
                Handler(Looper.getMainLooper()).post { gata(pr) }
                throw IOException("repornesc legatura dupa invatare") // bucla citeste din nou, cu profilul nou
            }
            return true
        }
        fun reglajObisnuit() { val s = acum ?: return; s.st.reglaj = emptyList(); s.cereri.add { e -> e.aplicaRitm(emptyList()) } }
        fun raport(gata: (Fisa) -> Unit): Boolean {
            val s = acum ?: return false; if (Live.faza != Faza.ACTIV) return false
            Live.scaneaza = true
            s.cereri.add { e ->
                val p = incepe(s, "raport", R.string.pr_raport, 45)
                val f = prinde(p, "raport") {
                    s.scaneaza(e, p, 45); JurnalObd.amanuntit = true
                    try { Live.scaneaza = true; e.fisa(Live.acceptate ?: emptySet()) { k, t, c -> p.pas(5 + k, 5 + t, c, System.currentTimeMillis()) } } finally { JurnalObd.amanuntit = false; Live.scaneaza = false }
                }
                Handler(Looper.getMainLooper()).post { gata(f) }
            }
            return true
        }
        fun toyota(gata: (String) -> Unit): Boolean {
            val s = acum ?: return false; if (Live.faza != Faza.ACTIV || (Live.v(Pid.SPEED) ?: 0.0) > 0) return false
            s.cereri.add { e ->
                JurnalObd.amanuntit = true; s.jurnal("--- test Toyota")
                val p = incepe(s, "toyota", R.string.pr_toyota, 26)
                val l = prinde(p, "toyota") { e.toyota { k, t, c -> p.pas(k, t, c, System.currentTimeMillis()) } }; s.jurnal("--- gata test Toyota"); termina(p, "toyota")
                Handler(Looper.getMainLooper()).post { gata(l.filter { !it.first.contains("AT") }.joinToString("\n") { it.first + "  →  " + it.second }) }
                throw IOException("repornesc adaptorul dupa testul Toyota")
            }
            return true
        }
        /** Scanarea modulelor, numai citire, cu masina pe loc. Rezultatul complet se salveaza in rapoarte. */
        @Volatile var scanareActiva = ""
        /** Firul buclei OBD care ruleaza sau a rulat ultima data. */
        @Volatile private var firVechi: Thread? = null
        fun scanareModule(gata: (String, java.io.File?) -> Unit): Boolean {
            val s = acum ?: return false; if (Live.faza != Faza.ACTIV || (Live.v(Pid.SPEED) ?: 0.0) > 0 || scanareActiva.isNotEmpty()) return false
            scanareActiva = "…"
            s.cereri.add { e ->
                JurnalObd.amanuntit = true; s.jurnal("--- scanare module")
                val p = incepe(s, "module", R.string.pr_module, 1006)
                val l = prinde(p, "module") { try { e.scanare { k, t, c -> scanareActiva = c; p.pas(k, t, c, System.currentTimeMillis()) } } finally { scanareActiva = ""; s.jurnal("--- gata scanare module") } }
                val text = l.joinToString("\n") { it.first + "  →  " + it.second }
                val f = try { java.io.File(s.getExternalFilesDir(null), "rapoarte").let { d -> d.mkdirs(); java.io.File(d, "scanare_" + java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT).format(java.util.Date()) + ".txt").apply { writeText(text) } } } catch (x: Exception) { null }
                termina(p, "module", f?.let { "rapoarte/" + it.name }, if (f == null) "fisierul nu s-a putut scrie" else null)
                // pe ecran doar ce a raspuns cu date (fara NO DATA, erori sau comenzi pentru adaptor)
                val bune = l.filter { (c, r) -> !c.contains(" AT") && r.isNotBlank() && r != "-" && Raspuns.eroare(r) == null && !r.contains("NO DATA") && !r.contains("ERROR") && !r.contains("UNABLE") && !r.trim().endsWith("?") }
                Handler(Looper.getMainLooper()).post { gata(bune.joinToString("\n") { it.first + "  →  " + it.second }, f) }
                throw IOException("repornesc adaptorul dupa scanarea modulelor")
            }
            return true
        }
        fun motorPornit() = (Live.v(Pid.RPM) ?: 0.0) > 0
        /** Numai dupa dubla confirmare din ecranul de diagnoza, si numai cu contactul pus si motorul oprit. */
        fun sterge(gata: (Boolean) -> Unit): Boolean {
            val s = acum ?: return false; if (Live.faza != Faza.ACTIV || motorPornit()) return false
            s.cereri.add { e ->
                val bun = try { e.stergeErorile() } catch (x: IOException) { false }
                s.jurnal("stergere erori ceruta de utilizator: " + if (bun) "acceptata" else "refuzata")
                if (bun) s.baza.eroriSterse(System.currentTimeMillis())
                Thread.sleep(1000); s.scaneaza(e)
                Handler(Looper.getMainLooper()).post { gata(bun) }
            }
            return true
        }
        fun reconecteaza(c: Context) { opreste(c); Handler(Looper.getMainLooper()).postDelayed({ porneste(c) }, 1200) }
    }
}

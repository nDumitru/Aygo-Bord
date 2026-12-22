package ro.aygo.obd

import android.bluetooth.*
import android.content.Context
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.*
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Canal cu fir de citire propriu; caderea legaturii ajunge la cititor ca exceptie. */
abstract class CuCoada : Legatura {
    protected val coada = LinkedBlockingQueue<ByteArray>()
    @Volatile protected var cazut: String? = null
    override fun citeste(ms: Long): ByteArray {
        val x = if (ms <= 0) coada.poll() else coada.poll(ms, TimeUnit.MILLISECONDS)
        if (x == null && cazut != null) throw IOException("legatura cazuta: $cazut")
        return x ?: ByteArray(0)
    }
    protected fun pompeaza(i: java.io.InputStream) = Thread({
        val b = ByteArray(1024)
        try { while (true) { val n = i.read(b); if (n < 0) break; if (n > 0) coada.add(b.copyOf(n)) }; cazut = "inchisa" } catch (e: IOException) { cazut = e.message ?: "eroare" }
    }, "obd-citire").apply { isDaemon = true; start() }
}

val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

/** Bluetooth clasic, profil serial (SPP). */
class LegaturaSpp(private val d: BluetoothDevice, private val nesigur: Boolean, private val jurnal: (String) -> Unit) : CuCoada() {
    private var s: BluetoothSocket? = null
    override val descriere = "Bluetooth SPP" + if (nesigur) " (fara imperechere)" else ""
    override fun deschide() {
        val x = if (nesigur) d.createInsecureRfcommSocketToServiceRecord(SPP) else d.createRfcommSocketToServiceRecord(SPP)
        s = x
        x.connect()
        pompeaza(x.inputStream)
        jurnal("$descriere: conectat")
    }
    override fun scrie(b: ByteArray) { (s ?: throw IOException("inchis")).outputStream.write(b) }
    override fun inchide() { try { s?.close() } catch (e: IOException) { } }
}

/** Adaptoare ELM327 pe Wi-Fi (de obicei 192.168.0.10:35000). */
class LegaturaTcp(private val gazda: String, private val port: Int) : CuCoada() {
    private val s = Socket()
    override val descriere = "Wi-Fi $gazda:$port"
    override fun deschide() { s.connect(InetSocketAddress(gazda, port), 6000); s.tcpNoDelay = true; pompeaza(s.getInputStream()) }
    override fun scrie(b: ByteArray) { s.getOutputStream().write(b) }
    override fun inchide() { try { s.close() } catch (e: IOException) { } }
}

/** Bluetooth LE. Scrie in jurnal toate serviciile gasite, apoi incearca pe rand perechile scriere/notificare. */
class LegaturaBle(private val c: Context, private val d: BluetoothDevice, private val perecheStiuta: String?, private val jurnal: (String) -> Unit) : CuCoada() {
    private var g: BluetoothGatt? = null
    private var tx: BluetoothGattCharacteristic? = null
    @Volatile private var pas = CountDownLatch(1)
    @Volatile private var stare = -1
    private var bucata = 20
    class Pereche(val scrie: BluetoothGattCharacteristic, val asculta: BluetoothGattCharacteristic) {
        override fun toString() = "${scrie.service.uuid}/${scrie.uuid}/${asculta.uuid}"
    }
    var perechi: List<Pereche> = emptyList(); private set
    var pereche: Pereche? = null; private set
    override val descriere get() = "Bluetooth LE " + (pereche?.scrie?.service?.uuid?.toString()?.take(8) ?: "")

    private val cb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(x: BluetoothGatt, status: Int, nou: Int) {
            if (nou == BluetoothProfile.STATE_CONNECTED && status == 0) gata(0)
            else if (nou == BluetoothProfile.STATE_DISCONNECTED) { cazut = "BLE deconectat, cod $status"; gata(if (status == 0) 1 else status) }
        }
        override fun onServicesDiscovered(x: BluetoothGatt, s: Int) = gata(s)
        override fun onMtuChanged(x: BluetoothGatt, m: Int, s: Int) { if (s == 0) bucata = (m - 3).coerceIn(20, 180); gata(0) }
        override fun onDescriptorWrite(x: BluetoothGatt, e: BluetoothGattDescriptor, s: Int) = gata(s)
        override fun onCharacteristicWrite(x: BluetoothGatt, e: BluetoothGattCharacteristic, s: Int) = gata(s)
        override fun onCharacteristicRead(x: BluetoothGatt, e: BluetoothGattCharacteristic, s: Int) = gata(s)
        override fun onCharacteristicChanged(x: BluetoothGatt, e: BluetoothGattCharacteristic) { if (e.uuid == pereche?.asculta?.uuid) e.value?.let { coada.add(it.copyOf()) } }
    }
    private fun gata(s: Int) { stare = s; pas.countDown() }
    private fun fa(ce: String, ms: Long, f: () -> Boolean): Int {
        pas = CountDownLatch(1); stare = -1
        if (!f()) throw IOException("BLE: $ce refuzat")
        if (!pas.await(ms, TimeUnit.MILLISECONDS)) throw IOException("BLE: $ce, timp depasit")
        cazut?.let { throw IOException(it) }
        return stare
    }

    override fun deschide() {
        fa("conectare", 15000) { g = d.connectGatt(c, false, cb, BluetoothDevice.TRANSPORT_LE); g != null }
        val x = g!!
        Thread.sleep(400) // unele cipuri refuza cautarea imediata
        if (fa("servicii", 15000) { x.discoverServices() } != 0) throw IOException("BLE: servicii necitite")
        for (s in x.services) {
            jurnal("serviciu ${s.uuid}")
            for (k in s.characteristics) jurnal("   ${k.uuid} " + proprietati(k.properties))
        }
        for ((s, k) in listOf("180a" to "2a29", "180a" to "2a24", "180a" to "2a26", "180a" to "2a27", "180a" to "2a28")) {
            val e = x.getService(scurt(s))?.getCharacteristic(scurt(k)) ?: continue
            try { if (fa("citire", 3000) { x.readCharacteristic(e) } == 0) jurnal("   info $k: " + String(e.value ?: ByteArray(0)).filter { it >= ' ' }) } catch (e: IOException) { if (cazut != null) throw e }
        }
        try { fa("mtu", 3000) { x.requestMtu(185) } } catch (e: IOException) { if (cazut != null) throw e }
        x.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
        perechi = gaseste(x)
        if (perechi.isEmpty()) throw IOException("BLE: niciun canal serial")
        perechi = perechi.sortedBy { if (it.toString() == perecheStiuta) 0 else 1 }
    }
    private fun gaseste(x: BluetoothGatt): List<Pereche> {
        val l = ArrayList<Pereche>()
        val SCR = BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
        val ASC = BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE
        for (s in x.services) {
            if (s.uuid in SISTEM) continue
            for (a in s.characteristics) if (a.properties and ASC != 0) for (w in s.characteristics) if (w.properties and SCR != 0 && !ACTUALIZARE.any { w.uuid.toString().startsWith(it) }) l.add(Pereche(w, a))
        }
        return l.sortedBy { p -> val i = CUNOSCUTE.indexOfFirst { p.scrie.service.uuid.toString().startsWith(it) }; if (i < 0) 99 else i }.take(8)
    }
    /** Trece pe o pereche; intoarce dupa ce notificarile sunt pornite. */
    fun alege(p: Pereche) {
        val x = g ?: throw IOException("inchis")
        pereche = p; tx = p.scrie; coada.clear()
        x.setCharacteristicNotification(p.asculta, true)
        val e = p.asculta.getDescriptor(scurt("2902"))
        if (e != null) {
            e.value = if (p.asculta.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            val s = fa("notificari", 8000) { x.writeDescriptor(e) }
            if (s != 0) jurnal("notificari refuzate, cod $s")
        }
        p.scrie.writeType = if (p.scrie.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
    }
    override fun scrie(b: ByteArray) {
        val x = g ?: throw IOException("inchis"); val k = tx ?: throw IOException("niciun canal")
        var i = 0
        while (i < b.size) {
            val m = b.copyOfRange(i, minOf(b.size, i + bucata)); i += m.size
            val s = fa("scriere", 4000) { k.value = m; x.writeCharacteristic(k) }
            if (s != 0) throw IOException("BLE: scriere refuzata, cod $s")
        }
    }
    override fun inchide() { g?.let { it.disconnect(); it.close() }; g = null }

    companion object {
        fun scurt(s: String): UUID = UUID.fromString("0000$s-0000-1000-8000-00805f9b34fb")
        private val SISTEM = setOf(scurt("1800"), scurt("1801"), scurt("180a"), scurt("180f"))
        /** Servicii seriale folosite de adaptoare OBD cunoscute; restul se incearca dupa ele. */
        private val CUNOSCUTE = listOf("0000fff0", "0000ffe0", "000018f0", "e7810a71", "49535343", "6e400001", "00001c00")
        private val ACTUALIZARE = listOf("f7bf3564", "00010203", "1d14d6ee", "8ec9000", "00001531", "00001532") // canale de rescriere a softului: nu se ating
        private fun proprietati(p: Int) = listOf(2 to "citire", 4 to "scriere-fara-raspuns", 8 to "scriere", 16 to "notificare", 32 to "indicatie").filter { p and it.first != 0 }.joinToString(",") { it.second }
    }
}

/** Un adaptor ales de utilizator, cum se tine minte: "bt|adresa|nume|tip" sau "ip|gazda|port". */
class Adaptor(val fel: String, val adresa: String, val nume: String, val tip: Int) {
    override fun toString() = "$fel|$adresa|${nume.replace('|', ' ')}|$tip"
    companion object { fun din(s: String?): Adaptor? { val a = s?.split("|") ?: return null; return if (a.size < 4) null else Adaptor(a[0], a[1], a[2], a[3].toIntOrNull() ?: 0) } }
}

/** Incearca toate caile de legatura cu adaptorul si o retine pe cea care merge. */
object Conectare {
    /** [cale] = ce a mers data trecuta ("spp", "spp-", "ble:<pereche>"). Intoarce ELM-ul pornit, legatura si calea. */
    fun conecteaza(c: Context, a: Adaptor, cale: String?, jurnal: (String) -> Unit, curent: (Elm?, Legatura?) -> Unit): Triple<Elm, Legatura, String> {
        if (a.fel == "ip") { val l = LegaturaTcp(a.adresa, a.tip); curent(null, l); try { l.deschide(); return Triple(Elm(l, jurnal).also { curent(it, l); it.porneste() }, l, "ip") } catch (e: Exception) { l.inchide(); throw e } }
        val bt = BluetoothAdapter.getDefaultAdapter() ?: throw IOException("tableta nu are Bluetooth")
        if (!bt.isEnabled) throw IOException("Bluetooth oprit")
        val d = bt.getRemoteDevice(a.adresa)
        bt.cancelDiscovery()
        val ble = "ble"; val feluri = when (d.type.takeIf { it != 0 } ?: a.tip) {
            BluetoothDevice.DEVICE_TYPE_CLASSIC -> listOf("spp", "spp-")
            BluetoothDevice.DEVICE_TYPE_LE -> listOf(ble)
            else -> listOf("spp", "spp-", ble)
        }.sortedBy { if (cale != null && cale.startsWith(ble) == (it == ble) && (it == ble || it == cale)) 0 else 1 }
        var esec: Exception? = null
        for (f in feluri) {
            jurnal("incerc $f cu ${a.nume}")
            if (f == ble) {
                val l = LegaturaBle(c, d, cale?.removePrefix("ble:"), jurnal); curent(null, l)
                try {
                    l.deschide()
                    for (p in l.perechi) {
                        jurnal("canal $p")
                        try { l.alege(p); return Triple(Elm(l, jurnal).also { curent(it, l); it.porneste() }, l, "ble:$p") } catch (e: AdaptorNecunoscut) { jurnal(e.message!!); esec = e }
                    }
                } catch (e: InterruptedException) { l.inchide(); throw e } catch (e: Exception) { jurnal("$f: ${e.message}"); if (esec !is AdaptorNecunoscut) esec = e }
                l.inchide()
            } else {
                val l = LegaturaSpp(d, f == "spp-", jurnal); curent(null, l)
                try { l.deschide(); return Triple(Elm(l, jurnal).also { curent(it, l); it.porneste() }, l, f) }
                catch (e: InterruptedException) { l.inchide(); throw e } catch (e: Exception) { jurnal("$f: ${e.message}"); if (esec !is AdaptorNecunoscut) esec = e }
                l.inchide()
            }
        }
        throw esec ?: IOException("nicio cale de legatura")
    }
}

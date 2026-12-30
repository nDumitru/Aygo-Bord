package ro.aygo.dashboard

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyManager
import ro.aygo.obd.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Bateria tabletei si semnalul SIM, pentru bara de sus. Nu cere nicio permisiune. */
class Tableta(private val c: Context) {
    var baterie = -1; private set
    var curent = false; private set
    val semnal get() = if (serviciu) nivel else -1 // 0..4; -1 = fara retea
    private var nivel = 0
    var retea = ""; private set
    private val tm = c.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private var serviciu = false
    private val asc = object : PhoneStateListener() {
        override fun onSignalStrengthsChanged(s: SignalStrength) { nivel = s.level }
        override fun onServiceStateChanged(s: ServiceState) { serviciu = s.state == ServiceState.STATE_IN_SERVICE }
    }
    fun asculta(da: Boolean) = tm.listen(asc, if (da) PhoneStateListener.LISTEN_SERVICE_STATE or PhoneStateListener.LISTEN_SIGNAL_STRENGTHS else PhoneStateListener.LISTEN_NONE)
    @Suppress("DEPRECATION") fun citeste() {
        c.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let {
            baterie = it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            curent = it.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        }
        retea = if (tm.simState != TelephonyManager.SIM_STATE_READY) "SIM" else when (tm.networkType) {
            TelephonyManager.NETWORK_TYPE_GPRS -> "G"; TelephonyManager.NETWORK_TYPE_EDGE -> "E"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G"
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G"
            TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_HSPAP -> "H"
            else -> ""
        }
    }
}

/** Explicatia unui cod, pentru butonul (i). */
fun explica(c: Context, cod: String, ro: Boolean): String {
    val d = DtcDetalii.pentru(cod, ro)
    val b = StringBuilder(c.getString(when (d.grav) { 1 -> R.string.grav1; 2 -> R.string.grav2; else -> R.string.grav3 }))
    b.append("\n\n").append(d.inseamna)
    if (d.cauze.isNotEmpty()) b.append("\n\n").append(c.getString(R.string.cauze)).append(d.cauze.joinToString("") { "\n  •  $it" })
    if (d.verifici.isNotEmpty()) b.append("\n\n").append(c.getString(R.string.de_verificat)).append(d.verifici.withIndex().joinToString("") { (i, x) -> "\n  ${i + 1}.  $x" })
    return b.append("\n\n").append(c.getString(R.string.orientativ)).toString()
}

/** Raportul complet, ca text de citit sau de dus la service. */
object Raport {
    fun text(c: Context, f: Fisa, ro: Boolean): String {
        fun s(i: Int, vararg a: Any) = c.getString(i, *a)
        val na = "N/A"; val b = StringBuilder()
        fun l(n: String, v: String?) { b.append(n).append(": ").append(v ?: na).append('\n') }
        // aceeasi vechime ca lista "Valori citite": temperatura se citeste rar si altfel lipsea din verificari
        fun v(p: Pid, t: Long = 90000) = Live.v(p, t)
        fun ver(bun: Boolean?, t: String) { b.append(when (bun) { true -> "✓ "; false -> "⚠ "; null -> "—  " }).append(t).append('\n') }
        b.append("AYGO BORD · ").append(SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.ROOT).format(Date())).append("\n\n")

        b.append(s(R.string.r_verificari)).append('\n')
        val merge = Live.motor == true; val apa = v(Pid.COOLANT); val rpm = v(Pid.RPM); val cald = apa != null && apa >= 75
        Live.memorate?.let { ver(it.isEmpty(), s(R.string.r_erori, it.size)) } ?: ver(null, s(R.string.r_erori_na))
        Live.volt?.let { val t = Format.nr(it, 1); if (merge) ver(it in 13.2..15.0, s(R.string.r_incarcare, t)) else ver(it >= 12.2, s(R.string.r_baterie, t)) }
        Live.pornireVolt?.let { ver(it >= 9.6, s(R.string.r_pornire, Format.nr(it, 1))) }
        if (apa != null) ver(if (cald) apa < 105 else null, s(if (cald) R.string.r_cald else R.string.r_rece, apa.toInt()))
        val st = v(Pid.STFT); val lt = v(Pid.LTFT)
        if (st != null && lt != null && merge) ver(if (cald) Math.abs(st + lt) <= 10 else null, s(R.string.r_corectie, Format.nr(st + lt, 1)))
        if (merge && rpm != null && v(Pid.SPEED) == 0.0) ver(if (cald) rpm in 600.0..1000.0 else null, s(R.string.r_ralanti, rpm.toInt()))
        Live.stare?.let { x -> val n = x.teste.filter { !it.complet }; ver(n.isEmpty(), if (n.isEmpty()) s(R.string.r_teste_ok) else s(R.string.r_teste_nu, n.joinToString(", ") { numeTest(it.nume, ro) })) }
        if (!cald) b.append(s(R.string.r_incalzeste)).append('\n')

        b.append('\n').append(s(R.string.erori_acum).uppercase()).append('\n')
        val cod = (Live.memorate.orEmpty() + Live.asteptare.orEmpty() + Live.permanente.orEmpty()).distinct()
        if (cod.isEmpty()) b.append(s(R.string.fara_erori)).append('\n')
        for (x in cod) b.append(x).append(" – ").append(Dtc.descriere(x, ro)).append('\n')

        b.append('\n').append(s(R.string.r_masina)).append('\n')
        l(s(R.string.r_protocol), Live.protocol); l(s(R.string.r_standard), f.standard?.let { when (it) { 6 -> "EOBD"; 1 -> "OBD-II CARB"; 7 -> "EOBD + OBD-II"; else -> "#$it" } })
        l(s(R.string.r_sasiu), f.sasiu); l(s(R.string.r_calib), f.calibrare); l("CVN", f.suma); l(s(R.string.r_kmmartor), f.kmMartor?.let { "$it km" })

        if (f.monitoare.isNotEmpty()) {
            b.append('\n').append(s(R.string.r_monitoare)).append('\n')
            for (m in f.monitoare) ver(m.trecut, s(R.string.r_monitor, m.test, m.componenta, m.valoare, s(if (m.maxim) R.string.r_max else R.string.r_min), m.limita))
        }
        if (f.sonde.isNotEmpty()) {
            b.append('\n').append(s(R.string.r_sonde)).append('\n')
            for (x in f.sonde) b.append("O2 ").append(x.sonda).append(" · ").append(s(when (x.test) { 1 -> R.string.r_prag_bs; 2 -> R.string.r_prag_sb; 3, 4 -> R.string.r_prag; 5 -> R.string.r_comutare_bs; 6 -> R.string.r_comutare_sb; 7 -> R.string.r_umin; 8 -> R.string.r_umax; else -> R.string.r_perioada })).append(": ").append(Format.nr(x.valoare, 2)).append(' ').append(x.unitate).append('\n')
        }
        b.append('\n').append(s(R.string.r_live)).append('\n')
        for (p in Pid.values()) if (Live.acceptate?.contains(p.cod) == true) l(c.numePid(p.name), v(p, 60000)?.let { Format.nr(it, p.zecimale) + " " + p.unitate })
        return b.toString()
    }
    fun salveaza(c: Context, t: String): File {
        val d = File(c.getExternalFilesDir(null), "rapoarte"); d.mkdirs()
        return File(d, "raport_" + SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date()) + ".txt").apply { writeText(t) }
    }
    fun numeScurt(n: String, ro: Boolean) = if (!ro) (if (n == "O2H") "O2 HEATER" else n) else when (n) { "MISFIRE" -> "RATEURI"; "FUEL" -> "BENZINĂ"; "COMP" -> "COMPONENTE"; "CAT" -> "CATALIZATOR"; "O2H" -> "ÎNCĂLZIRE O2"; "EVAP" -> "VAPORI"; else -> n }
    fun numeTest(n: String, ro: Boolean) = when (n) {
        "MISFIRE" -> if (ro) "rateuri aprindere" else "misfire"
        "FUEL" -> if (ro) "sistem de benzină" else "fuel system"
        "COMP" -> if (ro) "componente electrice" else "electrical components"
        "CAT" -> if (ro) "catalizator" else "catalyst"
        "HCAT" -> if (ro) "catalizator încălzit" else "heated catalyst"
        "EVAP" -> if (ro) "vapori de benzină" else "fuel vapour"
        "AIR" -> if (ro) "aer secundar" else "secondary air"
        "AC" -> if (ro) "aer condiționat" else "A/C refrigerant"
        "O2" -> if (ro) "sonde lambda" else "oxygen sensors"
        "O2H" -> if (ro) "încălzirea sondelor lambda" else "oxygen sensor heaters"
        else -> if (ro) "recirculare gaze (EGR)" else "exhaust gas recirculation"
    }
}

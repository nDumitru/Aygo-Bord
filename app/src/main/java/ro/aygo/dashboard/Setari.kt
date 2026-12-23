package ro.aygo.dashboard

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import ro.aygo.obd.Adaptor
import ro.aygo.obd.Pid
import java.util.Locale

class Setari(c: Context) {
    val p: SharedPreferences = c.applicationContext.getSharedPreferences("aod", 0)
    private fun scrie(f: SharedPreferences.Editor.() -> Unit) = p.edit().apply(f).apply()
    var adaptor: Adaptor? get() = Adaptor.din(p.getString("adaptor", null)); set(v) = scrie {
        // cel de dinainte (si felul in care s-a legat) ramane tinut minte, ca sa se poata reveni la el fara sa fie de fata
        val vechi = p.getString("adaptor", null)
        if (vechi != null && vechi != v?.toString()) { putString("adaptor_vechi", vechi); putString("cale_vechi", p.getString("cale", null)) }
        putString("adaptor", v?.toString()); remove("cale")
    }
    val adaptorVechi: Adaptor? get() = Adaptor.din(p.getString("adaptor_vechi", null))
    /** Schimba intre adaptorul de acum si cel de dinainte, cu tot cu felul de legare stiut. */
    fun revinoLaAdaptorulVechi() {
        val a = p.getString("adaptor", null); val c = p.getString("cale", null)
        val v = p.getString("adaptor_vechi", null) ?: return; val cv = p.getString("cale_vechi", null)
        scrie { putString("adaptor", v); if (cv != null) putString("cale", cv) else remove("cale"); putString("adaptor_vechi", a); putString("cale_vechi", c) }
    }
    /** Felul de legatura care a mers ultima data. */
    var cale: String? get() = p.getString("cale", null); set(v) = scrie { putString("cale", v) }
    var limba: String get() = p.getString("limba", "ro")!!; set(v) = scrie { putString("limba", v) }
    var auto: Boolean get() = p.getBoolean("auto", true); set(v) = scrie { putBoolean("auto", v) }
    /** Bordul se deschide singur dupa pornirea tabletei. */
    var laPornire: Boolean get() = p.getBoolean("laPornire", true); set(v) = scrie { putBoolean("laPornire", v) }
    var radioAuto: Boolean get() = p.getBoolean("radioAuto", true); set(v) = scrie { putBoolean("radioAuto", v) }
    /** Ce a aflat invatarea completa despre masina (ro.aygo.obd.Profil, ca text); null = inca nu s-a facut. */
    var profil: ro.aygo.obd.Profil? get() = p.getString("profil", null)?.let { ro.aygo.obd.Profil.din(it) }; set(v) = scrie { putString("profil", v?.text()) }
    /** Pana cand ramane pornit modul „doar ascultare” (ms); 0 = oprit. Se opreste singur, ca sa nu uite bordul nefolosit. */
    var ascultarePana: Long get() = p.getLong("ascultare", 0); set(v) = scrie { putLong("ascultare", v) }
    /** Reglajul adaptorului ales la testul de viteza (gol = cel obisnuit). */
    var reglaj: List<String> get() = p.getString("reglaj", "")!!.split(' ').filter { it.isNotBlank() }; set(v) = scrie { putString("reglaj", v.joinToString(" ")) }
    /** Cat a durat data trecuta o operatie lunga (pentru „cat mai e” la inceput). */
    fun durata(k: String): Long? = p.getLong("durata_$k", 0).takeIf { it > 0 }
    fun durata(k: String, ms: Long) = scrie { putLong("durata_$k", ms) }
    /** Clima (A/C) pornita, spus de sofer cu butonul de pe bord; se noteaza la fiecare citire. */
    var ac: Boolean get() = p.getBoolean("ac", false); set(v) = scrie { putBoolean("ac", v) }
    var sunet: Boolean get() = p.getBoolean("sunet", true); set(v) = scrie { putBoolean("sunet", v) }
    /** Pauza dintre doua cicluri de citire, in ms. */
    var pauza: Int get() = p.getInt("pauza", 0); set(v) = scrie { putInt("pauza", v) }
    var lumZi: Int get() = p.getInt("lumZi", 100); set(v) = scrie { putInt("lumZi", v) }
    var lumNoapte: Int get() = p.getInt("lumNoapte", 15); set(v) = scrie { putInt("lumNoapte", v) }
    /** 0 = singur dupa apus, 1 = noapte, 2 = zi */
    var mod: Int get() = p.getInt("mod", 0); set(v) = scrie { putInt("mod", v) }
    /** Sub aceasta tensiune, cu contactul luat, adaptorul e lasat in pace. */
    var prag: Float get() = p.getFloat("prag", 12.0f); set(v) = scrie { putFloat("prag", v) }
    var stinse: Set<String> get() = p.getStringSet("stinse", emptySet())!!; set(v) = scrie { putStringSet("stinse", HashSet(v)) }
    /** Cele 10 casute de pe ecranul principal. */
    var casute: List<String> get() = p.getString("casute", null)?.split(",")?.takeIf { it.size == 10 } ?: STANDARD; set(v) = scrie { putString("casute", v.joinToString(",")) }

    companion object {
        val STANDARD = listOf(Pid.COOLANT, Pid.INTAKE, Pid.LOAD, Pid.THROTTLE, Pid.STFT, Pid.LTFT, Pid.O2S1, Pid.TIMING).map { it.name } + listOf("volt", "dtc")
        fun inLimba(c: Context): Context { val k = Configuration(c.resources.configuration); val l = Setari(c).limba; k.setLocale(Locale(l)); ro.radiovintage.Radio.engleza = l == "en"; return c.createConfigurationContext(k) }
    }
}

object Format {
    fun nr(v: Double, z: Int): String = String.format(Locale.ROOT, "%.${z}f", v).let { if (it.toDouble() == 0.0) it.removePrefix("-") else it }
    fun minute(s: Long): String = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
    fun durata(s: Long): String = if (s >= 36000) "${s / 3600} h" else "%02d:%02d".format(s / 3600, s / 60 % 60)
}

package ro.aygo.dashboard

import android.content.*
import android.os.BatteryManager
import android.os.PowerManager
import android.provider.Settings
import ro.radiovintage.Radio

/** Android nu lasa o aplicatie obisnuita sa stinga ecranul: se scurteaza timpul pana la stingere si se pune la loc imediat dupa. */
object Ecran {
    fun stinge(c: Context) {
        val p = Setari(c).p; if (!Settings.System.canWrite(c)) return
        if (!p.contains("ecranVechi")) p.edit().putInt("ecranVechi", Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 600000)).commit()
        Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 1000)
    }
    fun laLoc(c: Context) {
        val p = Setari(c).p; if (!p.contains("ecranVechi") || !Settings.System.canWrite(c)) return
        Settings.System.putInt(c.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, p.getInt("ecranVechi", 600000)); p.edit().remove("ecranVechi").apply()
    }
}

/** Priza masinii se aprinde cu cheia: porneste bordul si radioul; se stinge: opreste tot, ca sa nu consume bateria. */
class Alimentare : BroadcastReceiver() {
    private fun priza(c: Context) = c.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
    override fun onReceive(c: Context, i: Intent) {
        val st = Setari(c); if (!st.auto) return
        val pus = i.action == Intent.ACTION_POWER_CONNECTED
        // Ecranul se aprinde odata cu curentul: sigla pleaca imediat, ca sa nu se vada bordul inaintea ei. Radioul asteapta verificarea de mai jos.
        val u0 = c.applicationContext.registerReceiver(null, IntentFilter("android.hardware.usb.action.USB_STATE"))
        val laptop = priza(c) == BatteryManager.BATTERY_PLUGGED_USB && u0 != null && u0.getBooleanExtra("configured", false)
        if (pus && !laptop && !Sigla.deCurand()) c.startActivity(Intent(c, Sigla::class.java).putExtra("auto", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val r = goAsync()
        val wl = (c.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "aod:priza").apply { acquire(15000) }
        Thread {
            try {
                Thread.sleep(if (pus) 4000 else 6000) // la demaraj curentul cade cateva secunde
                val b = priza(c)
                val u = c.applicationContext.registerReceiver(null, IntentFilter("android.hardware.usb.action.USB_STATE"))
                val calculator = b == BatteryManager.BATTERY_PLUGGED_USB && u != null && u.getBooleanExtra("connected", false) && u.getBooleanExtra("configured", false)
                if (pus && b != 0 && !calculator) {
                    JurnalObd.scrie(c, "priza pornita")
                    ObdService.porneste(c)
                    if (st.radioAuto) Radio.porneste(c)
                } else if (!pus && b == 0) {
                    JurnalObd.scrie(c, "priza oprita")
                    ObdService.opreste(c); Radio.opreste(c)
                    c.startActivity(Intent(c, Sigla::class.java).putExtra("stinge", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            } finally { if (wl.isHeld) wl.release(); r.finish() }
        }.start()
    }
}

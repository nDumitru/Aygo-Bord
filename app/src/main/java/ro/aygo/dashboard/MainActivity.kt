package ro.aygo.dashboard

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import ro.aygo.date.Baza
import ro.radiovintage.Radio

class Aplicatie : Application() {
    override fun onCreate() { super.onCreate(); Radio.pregateste { Baza.ia(this).posturi() } }
}

class MainActivity : Activity() {
    private lateinit var st: Setari
    private lateinit var bara: Bara
    private lateinit var tab: Tableta
    private lateinit var meniu: Meniu
    private lateinit var cadru: FrameLayout
    private var pagina: View? = null
    private var indice = 0
    private val h = Handler()
    private val tic = object : Runnable { override fun run() { improspateaza(); h.postDelayed(this, 250) } }
    private var n = 0

    override fun attachBaseContext(c: Context) = super.attachBaseContext(Setari.inLimba(c))
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        st = Setari(this); tab = Tableta(this)
        setContentView(R.layout.principal)
        cadru = findViewById(R.id.cadru)
        bara = Bara(this, { schimbaLimba() }, { if (st.adaptor == null) cautaAdaptor { } else arata(5) }, tab); (findViewById<ViewGroup>(R.id.bara)).addView(bara)
        meniu = Meniu(this) { arata(it) }; (findViewById<ViewGroup>(R.id.meniu)).addView(meniu)
        window.decorView.setOnSystemUiVisibilityChangeListener { v -> if (v and View.SYSTEM_UI_FLAG_HIDE_NAVIGATION == 0) h.postDelayed({ ascundeBare() }, 2500) }
        trezeste(intent)
        // bordul apare imediat; lista mare de posturi se citeste in fundal, inainte de a fi nevoie de ea
        arata(b?.getInt("pagina") ?: 0)
        Thread { Radio.incarca(this); ro.radiovintage.Embleme.dinainte(this) }.start()
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); trezeste(i) }
    /** Cand porneste singura, cu cheia, aprinde ecranul si trece peste ecranul de blocare. */
    @Suppress("DEPRECATION") private fun trezeste(i: Intent) {
        if (i.getBooleanExtra("auto", false)) window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
    }
    override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); o.putInt("pagina", indice) }
    override fun onStart() {
        super.onStart(); Ecran.laLoc(this)
        if (st.adaptor != null) ObdService.porneste(this) // daca era in repaus, se trezeste
        tab.asculta(true); h.post(tic); lumina()
    }
    override fun onStop() { super.onStop(); tab.asculta(false); h.removeCallbacks(tic) }
    override fun onDestroy() { super.onDestroy(); (pagina as? Pagina)?.inchide() }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) ascundeBare() }
    /** Butoanele tabletei stau ascunse; apar cateva secunde daca tragi in sus de jos. */
    private fun ascundeBare() { window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION }
    override fun onBackPressed() { if (indice != 0) arata(0) else super.onBackPressed() }

    private fun arata(i: Int) {
        (pagina as? Pagina)?.inchide()
        indice = i; meniu.ales = i
        val p = when (i) { 1 -> PaginaMotor(this, st); 2 -> PaginaDiagnoza(this, st); 3 -> PaginaIstoric(this); 4 -> PaginaRadio(this); 5 -> PaginaSetari(this, st); else -> Bord(this, st, { arata(4) }, { arata(2) }) { alegeCasuta(this, st, it) } }
        pagina = p; cadru.removeAllViews(); cadru.addView(p, FrameLayout.LayoutParams(-1, -1))
    }
    private fun improspateaza() {
        when (val p = pagina) { is Bord -> p.invalidate(); is Pagina -> p.tic() }
        if (n++ % 4 == 0) {
            bara.invalidate()
            // ecranul ramane aprins cat merge masina sau cat tableta are curent
            val curent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            if (Live.faza == Faza.ACTIV || curent != 0) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (n % 240 == 0) lumina()
    }
    /** Lumina se schimba numai in aceasta aplicatie. */
    fun lumina() {
        val noapte = if (st.mod == 0) Radio.eNoapte() else st.mod == 1
        val v = if (noapte) st.lumNoapte / 100f else if (st.lumZi == 0) -1f else st.lumZi / 100f
        val p = window.attributes; if (p.screenBrightness != v) { p.screenBrightness = v; window.attributes = p }
    }
    fun schimbaLimba() { st.limba = if (st.limba == "ro") "en" else "ro"; recreate() }

    // ---- alegerea adaptorului ----
    private var dupa: (() -> Unit)? = null
    fun cautaAdaptor(gata: () -> Unit) {
        dupa = gata
        val bt = BluetoothAdapter.getDefaultAdapter() ?: return
        if (!bt.isEnabled) { startActivityForResult(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 1); return }
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) { requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 2); return }
        @Suppress("DEPRECATION")
        if (Settings.Secure.getInt(contentResolver, Settings.Secure.LOCATION_MODE, 0) == 0) {
            AlertDialog.Builder(this).setTitle(R.string.locatie).setMessage(R.string.locatie2).setPositiveButton(R.string.continua) { _, _ -> startActivityForResult(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), 3) }.setNegativeButton(R.string.fara_locatie) { _, _ -> cauta() }.show(); return
        }
        cauta()
    }
    private fun cauta() {
        ObdService.opreste(this) // cautarea si o legatura in curs se incurca una pe alta
        Cautare(this) { a -> st.adaptor = a; JurnalObd.scrie(this, "adaptor ales: $a"); ObdService.reconecteaza(this); dupa?.invoke() }.porneste()
    }
    override fun onActivityResult(q: Int, r: Int, d: Intent?) { if (q == 1 && r == RESULT_OK || q == 3) cautaAdaptor(dupa ?: {}) }
    override fun onRequestPermissionsResult(q: Int, p: Array<String>, g: IntArray) { if (q == 2) if (g.firstOrNull() == PackageManager.PERMISSION_GRANTED) cautaAdaptor(dupa ?: {}) else cauta() }
}

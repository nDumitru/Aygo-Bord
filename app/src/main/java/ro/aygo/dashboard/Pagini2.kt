package ro.aygo.dashboard

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import ro.aygo.date.Baza
import ro.aygo.obd.Adaptor
import ro.aygo.obd.Pid
import ro.radiovintage.Post
import ro.radiovintage.Radio
import java.io.File

class PaginaRadio(private val a: Activity) : Pagina(a) {
    private var tara = Radio.tara(a); private var regiuni = false; private var cat: String? = null; private var fav = false
    private var categorii = listOf<Pair<String, Int>>(); private var posturi = listOf<Post>()
    private val acum = a.text("", 17, gros = true)
    private val cauta = EditText(a).apply { hint = s(R.string.cauta); setTextSize(0, a.u(19)); setTextColor(Cul.TEXT); setHintTextColor(Cul.STINS); setSingleLine(); imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI }
    private val adC = adaptor({ categorii }) { x, t -> t.text = if (x.second < 0) x.first else "${Radio.tr(x.first)}   ${x.second}"; t.setTextColor(if (x.first == cat && !fav || fav && x.second < 0) Cul.ALB else Cul.TEXT) }
    private val adP = adaptor({ posturi }) { p, t ->
        t.text = (if (Radio.eFavorit(a, p)) "★ " else "") + p.nume + "   " + Radio.detalii(p) + if (Radio.mort(a, p)) "   ✕" else ""
        t.setTextColor(if (Radio.mort(a, p)) Cul.STINS else if (p.nume == Radio.stare(a).nume) Cul.TURC else Cul.TEXT)
    }
    private val tari = Radio.tari.mapIndexed { i, n -> a.buton(n) { tara = i; fav = false; cat = null; categoriile() } }
    private val bReg = a.buton("") { regiuni = !regiuni; cat = null; fav = false; categoriile() }
    private val bAct = a.buton(s(R.string.actualizeaza)) { actualizeaza() }
    init {
        val st = coloana(0.5f)
        st.addView(a.rand(*tari.toTypedArray(), spatiu = 4)); st.addView(bReg, LayoutParams(-1, a.ui(50)).apply { topMargin = a.ui(6) })
        st.addView(lista(adC).apply { setOnItemClickListener { _, _, i, _ -> if (categorii[i].second < 0) { fav = true } else { fav = false; cat = categorii[i].first }; golCautare(); arata() } }, LayoutParams(-1, 0, 1f))
        val dr = coloana(1f)
        dr.addView(acum)
        dr.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(cauta, LayoutParams(0, -2, 1f)); addView(a.buton("EQ") { dialogEgalizator(a) }, LayoutParams(a.ui(64), a.ui(50)).apply { rightMargin = a.ui(6) }); addView(a.buton(s(R.string.adauga_url)) { adauga() }, LayoutParams(a.ui(76), a.ui(50))); addView(bAct, LayoutParams(a.ui(128), a.ui(50)).apply { leftMargin = a.ui(6) }) })
        dr.addView(lista(adP).apply {
            setOnItemClickListener { _, _, i, _ -> val p = posturi[i]; Radio.retine(a, tara, if (cauta.text.isNotBlank()) null else cat, regiuni, fav && cauta.text.isBlank(), p); Radio.canta(a, p); ascunde() }
            setOnItemLongClickListener { _, _, i, _ ->
                val p = posturi[i]
                if (Radio.alMeu(p)) AlertDialog.Builder(a).setItems(arrayOf(s(R.string.favorit), s(R.string.sterge))) { _, k -> if (k == 0) Radio.comutaFavorit(a, p) else { Baza.ia(a).stergePost(p.url); Radio.reincarca() }; arata() }.show()
                else { spune(if (Radio.comutaFavorit(a, p)) s(R.string.adaugat_fav) else s(R.string.scos_fav)); arata() }
                true
            }
        }, LayoutParams(-1, 0, 1f))
        dr.addView(a.rand(a.buton("◄") { Radio.sari(a, -1) }, a.buton("▶ / ❚❚") { Radio.comuta(a) }, a.buton("►") { Radio.sari(a, 1) }))
        cauta.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
            override fun onTextChanged(s: CharSequence?, x: Int, y: Int, z: Int) {}
            override fun afterTextChanged(e: Editable?) { arata() }
        })
        categoriile()
    }
    private fun ascunde() { (a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(windowToken, 0); cauta.clearFocus() }
    private fun golCautare() { if (cauta.text.isNotEmpty()) cauta.setText(""); ascunde() }
    private fun categoriile() {
        categorii = listOf("★ " + s(R.string.favorite) to -1) + Radio.categorii(a, tara, regiuni).toList()
        if (cat == null) cat = categorii.getOrNull(1)?.first
        bReg.text = s(if (regiuni) R.string.arata_genuri else R.string.arata_regiuni)
        for ((i, t) in tari.withIndex()) t.setTextColor(if (i == tara) Cul.ALB else Cul.TEXT)
        adC.notifyDataSetChanged(); arata()
    }
    private fun arata() {
        val q = cauta.text.toString()
        posturi = if (q.isNotBlank()) Radio.cauta(a, q) else if (fav) Radio.favorite(a) else cat?.let { Radio.din(a, tara, it, regiuni) } ?: emptyList()
        adC.notifyDataSetChanged(); adP.notifyDataSetChanged()
    }
    private fun adauga() {
        val n = EditText(a).apply { hint = s(R.string.nume_post); setSingleLine(); imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN }; val u = EditText(a).apply { hint = "https://…"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI; imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN }
        val l = LinearLayout(a).apply { orientation = VERTICAL; setPadding(a.ui(20), 0, a.ui(20), 0); addView(n); addView(u) }
        AlertDialog.Builder(a).setTitle(R.string.adauga_url).setView(l).setNegativeButton(R.string.nu, null).setPositiveButton(R.string.da) { _, _ ->
            val x = u.text.toString().trim(); val y = Uri.parse(x)
            if (y.scheme !in listOf("http", "https") || y.host.isNullOrEmpty()) { spune(s(R.string.url_gresit)); return@setPositiveButton }
            Baza.ia(a).scriePost(n.text.toString().trim().replace('\t', ' ').ifEmpty { y.host!! }, x); Radio.reincarca()
            tara = 0; regiuni = false; fav = false; cat = Radio.ALE_MELE; categoriile()
        }.show()
    }
    private fun actualizeaza() {
        if (Radio.actualizeaza) { Radio.opresteActualizarea(); bAct.text = s(R.string.actualizeaza); return }
        if (!Radio.wifi(a)) { spune(s(R.string.doar_wifi)); return }
        Radio.taraAleasa(a, tara)
        Radio.actualizare(a, { f, n -> bAct.text = "✕ $f/$n" }) { bAct.text = s(R.string.actualizeaza); if (isAttachedToWindow) { AlertDialog.Builder(a).setMessage(it).setPositiveButton(R.string.da, null).show(); categoriile() } }
        bAct.text = "…"
    }
    override fun inchide() { if (Radio.actualizeaza) Radio.opresteActualizarea() }
    private var ultim = ""
    override fun tic() {
        val x = Radio.stare(a); acum.text = (if (x.pornit) "▶ " else "■ ") + x.nume + "   " + x.detalii + "   " + x.mesaj
        if (x.nume != ultim) { ultim = x.nume; adP.notifyDataSetChanged() }
    }
}

class PaginaSetari(private val a: MainActivity, private val st: Setari) : Pagina(a) {
    private val baza = Baza.ia(a)
    private val corp = LinearLayout(a).apply { orientation = VERTICAL }
    init { addView(ScrollView(a).apply { addView(corp) }, LayoutParams(-1, -1)); arata() }
    private fun sectiune(i: Int) = corp.addView(a.text(s(i), 16, Cul.ALB, true).apply { setPadding(a.ui(4), a.ui(14), 0, a.ui(6)) })
    private fun rand(titlu: String, sub: String, f: () -> Unit) = corp.addView(LinearLayout(a).apply {
        orientation = VERTICAL; background = fundal(a, Cul.CARD); setPadding(a.ui(16), a.ui(10), a.ui(16), a.ui(10)); minimumHeight = a.ui(60); gravity = Gravity.CENTER_VERTICAL
        addView(a.text(titlu, 19, gros = true)); if (sub.isNotEmpty()) addView(a.text(sub, 15, Cul.STINS)); setOnClickListener { f() }
    }, LayoutParams(-1, -2).apply { bottomMargin = a.ui(6) })
    private fun comuta(titlu: Int, sub: String, acum: Boolean, f: (Boolean) -> Unit) = rand((if (acum) "●  " else "○  ") + s(titlu), sub) { f(!acum); arata() }
    private fun alege(titlu: Int, nume: List<String>, i: Int, f: (Int) -> Unit) = AlertDialog.Builder(a).setTitle(titlu).setSingleChoiceItems(nume.toTypedArray(), i) { d, k -> f(k); d.dismiss(); arata() }.show()

    private fun arata() {
        val scroll = (corp.parent as? ScrollView)?.scrollY ?: 0
        corp.removeAllViews()
        sectiune(R.string.s_obd)
        val ad = st.adaptor
        rand(s(R.string.s_adaptor), if (ad == null) s(R.string.f_fara) else "${ad.nume} · ${ad.adresa}" + if (Live.elm.isEmpty()) "" else " · ${Live.elm}") { a.cautaAdaptor { arata() } }
        st.adaptorVechi?.let { v -> rand(s(R.string.s_revino, v.nume), v.adresa) { st.revinoLaAdaptorulVechi(); ObdService.reconecteaza(a); postDelayed({ arata() }, 1500) } }
        rand(s(R.string.s_reconecteaza), mesajFaza(a)) { ObdService.reconecteaza(a); postDelayed({ arata() }, 2500) }
        rand(s(R.string.s_jurnal), s(R.string.s_jurnal2)) { AlertDialog.Builder(a).setTitle(R.string.s_jurnal).setMessage(JurnalObd.text().ifEmpty { "—" }).setPositiveButton(R.string.da, null)
            .setNeutralButton(R.string.jurnal_salveaza) { _, _ -> fundal({ JurnalObd.salveaza(a) }) { info(s(R.string.jurnal_salveaza), s(R.string.jurnal_salvat, it.name)) } }.show() }
        val ritm = listOf(0, 250, 1000); val rn = listOf(s(R.string.ritm0), s(R.string.ritm1), s(R.string.ritm2))
        rand(s(R.string.s_ritm), rn[ritm.indexOf(st.pauza).coerceAtLeast(0)]) { alege(R.string.s_ritm, rn, ritm.indexOf(st.pauza)) { st.pauza = ritm[it] } }
        val pr = listOf(11.8f, 12.0f, 12.2f, 12.4f)
        rand(s(R.string.s_prag), s(R.string.s_prag2, Format.nr(st.prag.toDouble(), 1))) { alege(R.string.s_prag, pr.map { "$it V" }, pr.indexOf(st.prag)) { st.prag = pr[it] } }
        comuta(R.string.s_sunet, s(R.string.s_sunet2), st.sunet) { st.sunet = it }
        rand(s(R.string.s_poate), s(R.string.s_poate2)) { AlertDialog.Builder(a).setTitle(R.string.s_poate).setMessage(R.string.poate_text).setPositiveButton(R.string.da, null).show() }
        rand(s(R.string.s_toyota), s(R.string.s_toyota2)) { if (ObdService.toyota { t -> if (isAttachedToWindow) AlertDialog.Builder(a).setTitle(R.string.s_toyota).setMessage(t).setPositiveButton(R.string.da, null).show() }) spune(s(R.string.raport_lucreaza)) else spune(mesajFaza(a)) }
        rand(s(R.string.s_scan), s(R.string.s_scan2)) { scanare() }
        rand(s(R.string.s_uita), st.profil?.let { s(R.string.s_uita2, java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.ROOT).format(java.util.Date(it.t))) } ?: s(R.string.s_uita_gol)) {
            AlertDialog.Builder(a).setTitle(R.string.s_uita).setMessage(R.string.uita_text).setPositiveButton(R.string.da) { _, _ ->
                st.profil = null; st.reglaj = emptyList(); ro.aygo.date.Baza.ia(a).stergeToyota(); ObdService.reconecteaza(a); spune(s(R.string.uita_gata)); postDelayed({ arata() }, 1500)
            }.setNegativeButton(R.string.nu, null).show()
        }
        val pana = st.ascultarePana
        rand(s(R.string.s_asc), if (pana > System.currentTimeMillis()) s(R.string.s_asc_pornit, Live.ascultate, java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT).format(java.util.Date(pana))) else s(R.string.s_asc2)) {
            if (st.ascultarePana > System.currentTimeMillis()) { st.ascultarePana = 0; spune(s(R.string.asc_oprit)); postDelayed({ arata() }, 1500) }
            else AlertDialog.Builder(a).setTitle(R.string.s_asc).setMessage(R.string.asc_text)
                .setPositiveButton(R.string.asc_porneste) { _, _ -> st.ascultarePana = System.currentTimeMillis() + 30 * 60000L; ObdService.reconecteaza(a); spune(s(R.string.asc_pornit)); postDelayed({ arata() }, 1500) }
                .setNegativeButton(R.string.inchide, null).show()
        }
        sectiune(R.string.s_masina)
        val rg = Registru(a)
        rand(s(R.string.registru), listOfNotNull(rg.km?.let { "≈ ${it.toLong()} km" }, rg.trip?.let { "TRIP ${Format.nr(it, 1)} km" }, rg.litri?.let { "≈ ${Format.nr(it, 0)} L (${ro.aygo.obd.Consum.linii(it)}/6)" }, rg.kmRamasi()?.let { s(R.string.reg_ajunge, Math.round(it).toString(), Format.nr(rg.l100(), 1)) }).joinToString(" · ").ifEmpty { s(R.string.reg_gol) }) { dialogRegistru(a) { arata() } }
        rand(s(R.string.ulei), textUlei(a, rg)) { dialogUlei(a) { arata() } }
        comuta(R.string.s_boot, s(R.string.s_boot2), st.laPornire) { st.laPornire = it }
        comuta(R.string.s_auto, s(R.string.s_auto2), st.auto) { st.auto = it }
        comuta(R.string.s_radioauto, "", st.radioAuto) { st.radioAuto = it }
        sectiune(R.string.s_ecran)
        rand(s(R.string.s_limba), if (st.limba == "ro") "Română" else "English") { a.schimbaLimba() }
        val md = listOf(s(R.string.mod0), s(R.string.mod1), s(R.string.mod2))
        rand(s(R.string.s_mod), md[st.mod]) { alege(R.string.s_mod, md, st.mod) { st.mod = it; a.lumina() } }
        val lz = listOf(0, 60, 80, 100); val ln = listOf(5, 10, 15, 25, 40)
        rand(s(R.string.s_lumzi), if (st.lumZi == 0) s(R.string.ca_tableta) else "${st.lumZi}%") { alege(R.string.s_lumzi, lz.map { if (it == 0) s(R.string.ca_tableta) else "$it%" }, lz.indexOf(st.lumZi)) { st.lumZi = lz[it]; a.lumina() } }
        rand(s(R.string.s_lumnoapte), "${st.lumNoapte}%") { alege(R.string.s_lumnoapte, ln.map { "$it%" }, ln.indexOf(st.lumNoapte)) { st.lumNoapte = ln[it]; a.lumina() } }
        rand(s(R.string.s_casute), s(R.string.s_casute2)) { st.casute = Setari.STANDARD; spune("✓") }
        rand(s(R.string.s_buton), s(R.string.s_buton2)) { val m = android.appwidget.AppWidgetManager.getInstance(a); if (m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(android.content.ComponentName(a, Buton::class.java), null, null) }
        sectiune(R.string.s_radio)
        comuta(R.string.s_egal, s(R.string.s_egal2), Radio.egal(a)) { Radio.egal(a, it) }
        rand(s(R.string.s_date), "${Radio.luna(a) / 1000000} MB") {}
        sectiune(R.string.s_istoric)
        rand(s(R.string.s_backup), s(R.string.s_backup2, baza.marime() / 1024)) { fundal({ baza.salveaza().path }) { spune(s(R.string.salvat, it)) } }
        rand(s(R.string.s_restaurare), s(R.string.s_restaurare2, baza.copii().size)) { restaurare() }
        rand(s(R.string.s_curata), s(R.string.s_curata2)) { val z = listOf(30, 90, 365); AlertDialog.Builder(a).setTitle(R.string.s_curata).setItems(z.map { s(R.string.zile, it) }.toTypedArray()) { _, i -> intreaba(s(R.string.s_curata), s(R.string.zile, z[i]), R.string.sterge) { spune(s(R.string.sters_n, Baza.ia(a).stergeInainte(System.currentTimeMillis() - z[i] * 86400000L))) } }.show() }
        rand(s(R.string.s_sterge_dtc), s(R.string.s_sterge_dtc2)) { intreaba(s(R.string.s_sterge_dtc), s(R.string.s_sterge_dtc2), R.string.sterge) { Baza.ia(a).stergeIstoricErori() } }
        sectiune(R.string.s_despre)
        rand("AYGO BORD · AOD-01", s(R.string.despre, a.packageManager.getPackageInfo(a.packageName, 0).versionName)) {}
        rand(s(R.string.s_act), s(R.string.s_act2, ActualizareAplicatie.versiuneaMea(a))) { actualizare() }
        (corp.parent as? ScrollView)?.let { v -> v.post { v.scrollY = scroll } }
    }
    private fun info(titlu: String, text: String) = AlertDialog.Builder(a).setTitle(titlu).setMessage(text).setPositiveButton(R.string.da, null).show()
    /** Numai citire, cu masina pe loc; dureaza cateva minute. Rezultatul complet ramane in rapoarte. */
    private fun scanare() {
        intreaba(s(R.string.s_scan), s(R.string.scan_info), R.string.scan_porneste) {
            // acelasi cerc cu procente ca la diagnoza: cat a facut, ce citeste acum si cat mai e (din durata scanarii de data trecuta)
            val inel = Inel(a); val cadru = android.widget.FrameLayout(a).apply { setPadding(a.ui(12), a.ui(12), a.ui(12), a.ui(4)); addView(inel, android.widget.FrameLayout.LayoutParams(-1, a.ui(150))) }
            val d = AlertDialog.Builder(a).setView(cadru).setCancelable(false).create()
            val pornit = ObdService.scanareModule { t, f -> d.dismiss(); if (isAttachedToWindow) info(s(R.string.s_scan), s(R.string.scan_gata, f?.name ?: "—") + "\n\n" + t.ifEmpty { s(R.string.scan_nimic) }) }
            if (pornit) { d.show(); d.lat(a) } else spune(mesajFaza(a))
        }
    }
    private fun actualizare() {
        if (ActualizareAplicatie.PROIECT.isEmpty()) { info(s(R.string.s_act), s(R.string.act_fara_proiect)); return }
        // o singura cautare sau descarcare odata, chiar daca butonul e apasat de doua ori
        if (!ActualizareAplicatie.ocupat.compareAndSet(false, true)) { spune(s(R.string.act_ocupat)); return }
        spune(s(R.string.act_caut))
        Thread {
            val v = try { Result.success(ActualizareAplicatie.ultima()) } catch (e: Exception) { JurnalObd.scrie(a, "actualizare: $e"); Result.failure<ActualizareAplicatie.Versiune?>(e) }
            post {
                val eu = ActualizareAplicatie.versiuneaMea(a); val x = v.getOrNull()
                when {
                    v.isFailure -> { ActualizareAplicatie.ocupat.set(false); info(s(R.string.s_act), s(R.string.act_eroare, v.exceptionOrNull()?.message ?: "?")) }
                    x == null -> { ActualizareAplicatie.ocupat.set(false); info(s(R.string.s_act), s(R.string.act_nimic)) }
                    !ActualizareAplicatie.maiNoua(x.nume, eu) -> { ActualizareAplicatie.ocupat.set(false); info(s(R.string.s_act), s(R.string.act_la_zi, eu)) }
                    !ActualizareAplicatie.energieDestula(a) -> { ActualizareAplicatie.ocupat.set(false); info(s(R.string.s_act), s(R.string.act_baterie)) }
                    else -> AlertDialog.Builder(a).setTitle(s(R.string.act_noua, x.nume))
                        .setMessage(s(R.string.act_detalii, eu, x.nume, x.marime / 1048576.0) + (if (ActualizareAplicatie.peWifi(a)) "" else "\n\n" + s(R.string.act_sim)) + "\n\n" + x.note.take(1500))
                        .setOnDismissListener { if (!descarcInCurs) ActualizareAplicatie.ocupat.set(false) }
                        .setNegativeButton(R.string.nu, null).setPositiveButton(R.string.act_instaleaza) { _, _ -> descarcInCurs = true; descarca(x) }.show()
                }
            }
        }.start()
    }
    private var descarcInCurs = false
    private fun descarca(v: ActualizareAplicatie.Versiune) {
        val d = android.app.ProgressDialog(a).apply { setTitle(s(R.string.act_noua, v.nume)); setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL); max = 100; setCancelable(false); show() }
        Thread {
            try {
                val f = ActualizareAplicatie.descarca(a, v) { p -> post { d.progress = p } }
                post { d.dismiss(); ActualizareAplicatie.instaleaza(a, f) { m -> if (isAttachedToWindow) info(s(R.string.s_act), s(R.string.act_eroare, m)) } }
            } catch (e: Exception) { JurnalObd.scrie(a, "actualizare: $e"); post { d.dismiss(); if (isAttachedToWindow) info(s(R.string.s_act), s(R.string.act_eroare, e.message ?: "?")) } }
            finally { descarcInCurs = false; ActualizareAplicatie.ocupat.set(false) }
        }.start()
    }
    private fun <T> fundal(f: () -> T, g: (T) -> Unit) { Thread { try { val x = f(); post { g(x) } } catch (e: Exception) { JurnalObd.scrie(a, "fisiere: $e"); post { spune(e.message ?: "!") } } }.start() }
    private fun restaurare() {
        val l: List<File> = baza.copii(); if (l.isEmpty()) { spune(s(R.string.fara_copii)); return }
        AlertDialog.Builder(a).setTitle(R.string.s_restaurare).setItems(l.map { it.name }.toTypedArray()) { _, i ->
            intreaba(l[i].name, s(R.string.restaurare_sigur), R.string.continua) {
                val obd = ObdService.pornit; ObdService.opreste(a)
                postDelayed({ fundal({ Baza.restaureaza(a, l[i]) }) { bun -> spune(s(if (bun) R.string.restaurat else R.string.copie_rea)); if (obd) ObdService.porneste(a); a.recreate() } }, 1500)
            }
        }.show()
    }
}

/** Alegerea parametrului pentru o casuta de pe ecranul principal. */
fun alegeCasuta(c: Context, st: Setari, i: Int) {
    val l = listOf("volt", "dtc") + Pid.values().filter { it != Pid.RPM && it != Pid.SPEED }.map { it.name }
    AlertDialog.Builder(c).setTitle(R.string.ce_arat).setItems(l.map { n -> c.numePid(n) + if (n != "volt" && n != "dtc" && Live.neacceptat(Pid.valueOf(n))) "  (N/A)" else "" }.toTypedArray()) { _, k -> st.casute = st.casute.toMutableList().also { it[i] = l[k] } }.show()
}

/** Fereastra cu adaptoarele gasite. Arata intai ce pare adaptor OBD. */
class Cautare(private val a: Activity, private val ales: (Adaptor) -> Unit) : android.content.BroadcastReceiver() {
    private val bt = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
    private class G(val d: android.bluetooth.BluetoothDevice, var nume: String, var rssi: Int, val imperecheat: Boolean, var ble: Boolean)
    private val gasite = LinkedHashMap<String, G>()
    private var lista = listOf<G>()
    private val h = android.os.Handler()
    private val ad = object : ArrayAdapter<String>(a, android.R.layout.simple_list_item_1) {}
    private var dlg: AlertDialog? = null
    private val ble = object : android.bluetooth.le.ScanCallback() {
        override fun onScanResult(t: Int, r: android.bluetooth.le.ScanResult) = pune(r.device, r.scanRecord?.deviceName ?: r.device.name, r.rssi, true, r.scanRecord?.serviceUuids?.joinToString { it.toString().take(8) })
    }
    private var leScan = false
    fun porneste() {
        for (d in bt.bondedDevices) pune(d, d.name, 0, false, null)
        a.registerReceiver(this, android.content.IntentFilter(android.bluetooth.BluetoothDevice.ACTION_FOUND).apply { addAction(android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_FINISHED) })
        dlg = AlertDialog.Builder(a).setTitle(R.string.caut_adaptor).setAdapter(ad) { _, i -> val g = lista[i]; ales(Adaptor("bt", g.d.address, g.nume, if (g.d.type != 0) g.d.type else if (g.ble) 2 else 1)) }
            .setNeutralButton("Wi-Fi…") { _, _ -> wifi() }.setNegativeButton(R.string.nu, null).setOnDismissListener { opreste() }.show()
        // intai LE, apoi clasic: cele doua cautari simultane se incurca pe cipurile vechi
        bt.bluetoothLeScanner?.startScan(null, android.bluetooth.le.ScanSettings.Builder().setScanMode(android.bluetooth.le.ScanSettings.SCAN_MODE_LOW_LATENCY).build(), ble); leScan = true
        h.postDelayed({ opresteLe(); bt.startDiscovery() }, 9000)
    }
    private fun opresteLe() { if (leScan) { leScan = false; try { bt.bluetoothLeScanner?.stopScan(ble) } catch (e: IllegalStateException) { } } }
    private fun opreste() { h.removeCallbacksAndMessages(null); opresteLe(); bt.cancelDiscovery(); try { a.unregisterReceiver(this) } catch (e: IllegalArgumentException) { } }
    override fun onReceive(c: Context, i: android.content.Intent) {
        if (i.action == android.bluetooth.BluetoothAdapter.ACTION_DISCOVERY_FINISHED) { if (!leScan) dlg?.setTitle(R.string.cautare_gata); return }
        val d: android.bluetooth.BluetoothDevice = i.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE) ?: return
        pune(d, i.getStringExtra(android.bluetooth.BluetoothDevice.EXTRA_NAME) ?: d.name, i.getShortExtra(android.bluetooth.BluetoothDevice.EXTRA_RSSI, 0).toInt(), false, null)
    }
    private fun pune(d: android.bluetooth.BluetoothDevice, nume: String?, rssi: Int, le: Boolean, serv: String?) {
        val v = gasite[d.address]
        if (v == null) { gasite[d.address] = G(d, nume ?: "?", rssi, d.bondState == android.bluetooth.BluetoothDevice.BOND_BONDED, le); JurnalObd.scrie(a, "gasit ${if (le) "LE" else "clasic"}: ${nume ?: "?"} ${d.address} tip ${d.type} semnal $rssi servicii ${serv ?: "-"}") }
        else { if (nume != null && v.nume == "?") v.nume = nume; v.rssi = rssi; v.ble = v.ble || le; if (nume == null || v.nume == nume) if (v.ble == le) { return } }
        lista = gasite.values.sortedWith(compareBy({ if (pareObd(it.nume)) 0 else if (it.imperecheat) 1 else if (it.nume != "?") 2 else 3 }, { -it.rssi }))
        ad.clear(); ad.addAll(lista.map { (if (pareObd(it.nume)) "★ " else "") + it.nume + "   " + it.d.address + (if (it.imperecheat) "   ✓" else "") + (if (it.rssi != 0) "   ${it.rssi} dBm" else "") })
    }
    private fun pareObd(n: String) = Regex("obd|zus|nonda|elm|v-?link|vgate|icar|veepeak|scan", RegexOption.IGNORE_CASE).containsMatchIn(n)
    private fun wifi() {
        val e = EditText(a).apply { setText("192.168.0.10:35000"); setSingleLine(); imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI or android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN }
        AlertDialog.Builder(a).setTitle(R.string.adaptor_wifi).setView(e).setNegativeButton(R.string.nu, null).setPositiveButton(R.string.da) { _, _ ->
            val x = e.text.toString().trim().split(":"); val p = x.getOrNull(1)?.toIntOrNull()
            if (x[0].isNotEmpty() && p != null && p in 1..65535) ales(Adaptor("ip", x[0], "Wi-Fi ${x[0]}", p))
        }.show()
    }
}

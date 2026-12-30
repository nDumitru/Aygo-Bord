package ro.aygo.dashboard

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.view.*
import android.widget.*
import ro.aygo.analize.Analiza
import ro.aygo.analize.Grafic
import ro.aygo.date.Baza
import ro.aygo.date.Drum
import ro.aygo.obd.*
import java.text.SimpleDateFormat
import java.util.*

/** O pagina din meniu. [tic] se cheama de 4 ori pe secunda, numai cat pagina e pe ecran. */
abstract class Pagina(c: Context) : LinearLayout(c) {
    init { setPadding(c.ui(12), c.ui(8), c.ui(12), c.ui(6)); setBackgroundColor(Cul.FOND) }
    open fun tic() {}
    open fun inchide() {}
    protected fun s(i: Int, vararg a: Any): String = context.getString(i, *a)
    protected fun coloana(lat: Float, gol: Boolean = false) = LinearLayout(context).apply {
        orientation = VERTICAL; if (!gol) { background = fundal(context, Cul.CARD); setPadding(context.ui(12), context.ui(10), context.ui(12), context.ui(10)) }
        this@Pagina.addView(this, LayoutParams(0, -1, lat).apply { if (this@Pagina.childCount > 0) leftMargin = context.ui(10) })
    }
    protected fun lista(a: BaseAdapter) = ListView(context).apply { adapter = a; divider = android.graphics.drawable.ColorDrawable(0xFF232C3A.toInt()); dividerHeight = 1; selector = fundal(context, 0x33FFFFFF); isVerticalScrollBarEnabled = true }
    protected fun <T> adaptor(l: () -> List<T>, f: (T, TextView) -> Unit) = object : BaseAdapter() {
        override fun getCount() = l().size
        override fun getItem(i: Int): Any? = l()[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, v: View?, p: ViewGroup): View = ((v as? TextView) ?: context.text("", 19).apply { setPadding(context.ui(10), context.ui(8), context.ui(10), context.ui(8)); minHeight = context.ui(54); gravity = Gravity.CENTER_VERTICAL }).also { f(l()[i], it) }
    }
    protected fun spune(m: String) = Toast.makeText(context, m, Toast.LENGTH_LONG).show()
    protected fun intreaba(titlu: String, text: String, da: Int, f: () -> Unit) { AlertDialog.Builder(context).setTitle(titlu).setMessage(text).setNegativeButton(R.string.nu, null).setPositiveButton(da) { _, _ -> f() }.show() }
}

/** Toti parametrii, cu minim si maxim, si graficul live al celor alesi. */
class PaginaMotor(c: Context, private val st: Setari) : Pagina(c) {
    private val alese = LinkedHashSet(listOf("RPM", "COOLANT"))
    private var pids = listOf<String>()
    private val graf = Grafic(c).apply { gol = s(R.string.fara_date) }
    private val antet = c.text("", 16, Cul.STINS)
    private val ad = object : BaseAdapter() {
        override fun getCount() = pids.size
        override fun getItem(i: Int) = pids[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, v: View?, p: ViewGroup): View {
            val r = v as? LinearLayout ?: LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL; minimumHeight = context.ui(50); setPadding(context.ui(6), 0, context.ui(6), 0)
                addView(context.text("", 17), LayoutParams(0, -2, 1.5f)); addView(context.text("", 22, gros = true).apply { gravity = Gravity.END }, LayoutParams(0, -2, 1f)); addView(context.text("", 14, Cul.STINS).apply { gravity = Gravity.END }, LayoutParams(0, -2, 1f))
            }
            val n = pids[i]
            val (a, b, e) = (0..2).map { r.getChildAt(it) as TextView }
            if (n.startsWith("T_")) { toyota(n, a, b, e); return r }
            val q = if (n == "volt") null else Pid.valueOf(n)
            val na = q != null && Live.neacceptat(q); val stins = n in st.stinse
            a.text = context.numePid(n); a.setTextColor(if (n in alese) Grafic.CULORI[alese.indexOf(n) % 4] else if (na || stins) Cul.STINS else Cul.TEXT)
            val x = if (q == null) Live.volt else Live.v(q, 20000)
            b.text = if (na) "N/A" else if (stins) "OFF" else if (x == null) "—" else Format.nr(x, q?.zecimale ?: 1) + " " + unitate(n)
            b.setTextColor(if (x == null || na || stins) Cul.STINS else Cul.TEXT)
            e.text = q?.let { Live.extreme[it] }?.let { Format.nr(it.first, q.zecimale) + " … " + Format.nr(it.second, q.zecimale) } ?: ""
            return r
        }
    }
    /** Un semnal Toyota (ToyotaSemnale): da/nu pentru biti, valoarea si presiunea aproximativa pentru E4. */
    private fun toyota(n: String, a: TextView, b: TextView, e: TextView) {
        a.text = s(when (n) { "T_CLAPETA" -> R.string.t_clapeta; "T_TAIERE" -> R.string.t_taiere; else -> R.string.t_e4 }); a.setTextColor(Cul.TEXT)
        val x = Live.toyota(n)
        b.text = when { x == null -> "—"; n == "T_E4" -> Format.nr(x, 0); x >= 0.5 -> s(R.string.t_da); else -> s(R.string.t_nu) }
        b.setTextColor(if (x == null) Cul.STINS else if (n == "T_TAIERE" && x >= 0.5) Cul.VERDE else Cul.TEXT)
        e.text = if (n == "T_E4" && x != null) s(R.string.t_e4_kpa, Format.nr(ToyotaSemnale.kpa(x), 0)) else s(R.string.t_sigur)
    }
    init {
        val a = coloana(1.15f); a.addView(antet)
        a.addView(lista(ad).apply {
            setOnItemClickListener { _, _, i, _ -> val n = pids[i]; if (n.startsWith("T_")) return@setOnItemClickListener; if (!alese.remove(n)) { if (alese.size == 4) alese.remove(alese.first()); alese.add(n) }; tic() }
            setOnItemLongClickListener { _, _, i, _ ->
                val n = pids[i]
                if (n != "volt" && !n.startsWith("T_") && Pid.valueOf(n).ritm > 1) { st.stinse = if (n in st.stinse) st.stinse - n else st.stinse + n; tic() }; true
            }
        }, LayoutParams(-1, 0, 1f))
        val b = coloana(1f); b.addView(graf, LayoutParams(-1, 0, 1f))
        b.addView(c.text(s(R.string.motor_ajutor), 14, Cul.STINS).apply { setPadding(0, c.ui(6), 0, c.ui(6)) })
        b.addView(c.buton(s(R.string.reset_extreme)) { Live.extreme.clear() }, LayoutParams(-1, c.ui(52)))
        tic()
    }
    private var n = 0
    override fun tic() {
        if (n++ % 2 != 0) return
        pids = listOf("volt") + ToyotaSemnale.TOATE.map { it.nume }.filter { Live.toyota.containsKey(it) } + Pid.values().sortedBy { if (Live.neacceptat(it)) 1 else 0 }.map { it.name }
        antet.text = if (Live.faza == Faza.ACTIV) "${Live.elm} · ${Live.protocol} · ${s(R.string.citiri, Format.nr(Live.ritm, 1))}" else mesajFaza(context)
        ad.notifyDataSetChanged()
        val l = synchronized(Live.coada) { Live.coada.toList() }
        val t = LongArray(l.size) { l[it].t }
        graf.arata(alese.map { x -> Grafic.Linie(context.numePid(x), unitate(x), t, DoubleArray(l.size) { i -> (if (x == "volt") l[i].volt else l[i].v[Pid.valueOf(x)]) ?: Double.NaN }) })
    }
}

class PaginaDiagnoza(c: Context, private val st: Setari) : Pagina(c) {
    private val mici = listOf(Pid.RPM, Pid.SPEED, Pid.COOLANT, Pid.STFT).map { it to c.text("", 28, gros = true) }
    private val titlu = c.text("", 18, Cul.TEXT, true)
    private val teste = c.text("", 16)
    private val corp = LinearLayout(c).apply { orientation = VERTICAL }
    private var istoric = false
    private val bIst = c.buton(s(R.string.istoric_erori)) { istoric = !istoric; semn = ""; tic() }
    private val bScan = c.buton(s(R.string.scaneaza), 0xFF0E7FB4.toInt(), Cul.ALB) {
        if (!ObdService.scaneazaAcum()) spune(mesajFaza(context))
        else if (st.profil == null && !intrebat) {
            // prima scanare: propune si invatarea completa, o singura data pe pornire a aplicatiei
            intrebat = true
            android.app.AlertDialog.Builder(context).setTitle(R.string.inv_titlu).setMessage(R.string.inv_text)
                .setPositiveButton(R.string.com_invata) { _, _ -> porniInvatare(context) { spune(it) } }.setNegativeButton(R.string.mai_tarziu, null).show()
        }
        istoric = false
    }
    private var intrebat = false
    private var semn = ""
    private val inel = Inel(c).apply { visibility = GONE }
    private val bCom = c.buton(s(R.string.com_buton)) { dialogComunicare(context) { spune(it) } }
    init {
        val a = coloana(0.32f, true)
        for ((p, t) in mici) { val x = LinearLayout(c).apply { orientation = VERTICAL; background = fundal(c, Cul.CARD); setPadding(c.ui(12), c.ui(8), c.ui(12), c.ui(6)); gravity = Gravity.CENTER_VERTICAL; addView(c.text(c.numePid(p.name), 14, Cul.STINS)); addView(t) }; a.addView(x, LayoutParams(-1, 0, 1f).apply { bottomMargin = c.ui(8) }) }
        a.addView(c.text(s(R.string.doar_citire), 14, Cul.STINS, true).apply { gravity = Gravity.CENTER; background = fundal(c, 0xFF1A212D.toInt()); setPadding(0, c.ui(10), 0, c.ui(10)) })
        val b = coloana(1f)
        b.addView(LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL; addView(titlu, LayoutParams(0, -2, 1f)); addView(bCom, LayoutParams(c.ui(150), c.ui(50)).apply { rightMargin = c.ui(8) }); addView(bIst, LayoutParams(c.ui(170), c.ui(50))) })
        b.addView(teste.apply { setPadding(0, c.ui(6), 0, c.ui(8)) })
        b.addView(inel, LayoutParams(-1, c.ui(150)).apply { bottomMargin = c.ui(8) })
        b.addView(ScrollView(c).apply { addView(corp) }, LayoutParams(-1, 0, 1f))
        teste.setOnClickListener { val ro = st.limba == "ro"; Live.stare?.let { x -> arataText(s(R.string.teste_titlu), x.teste.joinToString("\n") { (if (it.complet) "✓  " else "…  ") + Raport.numeTest(it.nume, ro) } + "\n\n" + s(R.string.teste_info)) } }
        b.addView(c.rand(bScan, c.buton(s(R.string.raport)) { raport() }, c.buton(s(R.string.srv), 0xFF3A1B1E.toInt(), Cul.ROSU, 0xFFFF8A80.toInt()) { Comenzi.deschide(context) { spune(it) } }))
        tic()
    }
    private fun arataText(titlu: String, t: String) { android.app.AlertDialog.Builder(context).setTitle(titlu).setMessage(t).setPositiveButton(R.string.da, null).show() }
    private fun raport() {
        val c = context.applicationContext; val ro = st.limba == "ro"
        if (Live.scaneaza) return
        if (!ObdService.raport { f ->
            val t = Raport.text(context, f, ro); val x = Raport.salveaza(c, t)
            Live.progres?.let { ObdService.termina(it, "raport", "rapoarte/" + x.name) }
            if (isAttachedToWindow) arataText(s(R.string.raport), t + "\n" + s(R.string.salvat, x.path)) else spune(s(R.string.salvat, x.name))
        }) spune(mesajFaza(context)) else spune(s(R.string.raport_lucreaza))
    }
    private fun carte(t: String, d: String, fel: String, extra: String, cul: Int) {
        corp.addView(LinearLayout(context).apply {
            orientation = VERTICAL; background = fundal(context, (cul and 0xFFFFFF) or 0x28000000, cul); setPadding(context.ui(14), context.ui(8), context.ui(14), context.ui(10))
            addView(LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL; addView(context.text(t, 28, cul, true)); addView(context.text(fel, 15, cul).apply { gravity = Gravity.END }, LayoutParams(0, -2, 1f))
                addView(context.text("i", 19, Cul.ALB, true).apply { gravity = Gravity.CENTER; background = fundal(context, 0xFF1C2432.toInt(), Cul.ALB, 18) }, LayoutParams(context.ui(36), context.ui(36)).apply { leftMargin = context.ui(12) }) })
            setOnClickListener {
                android.app.AlertDialog.Builder(context).setTitle("$t · $d").setMessage(explica(context, t, st.limba == "ro") + (if (extra.isEmpty()) "" else "\n\n" + extra))
                    .setPositiveButton(R.string.da, null).setNeutralButton(R.string.cauta_net) { _, _ ->
                        try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Dtc.cautare(t))).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        catch (x: Exception) { spune(s(R.string.cauta_fara)) }
                    }.show()
            }
            addView(context.text(d, 19, gros = true)); if (extra.isNotEmpty()) addView(context.text(extra, 15, Cul.STINS))
        }, LayoutParams(-1, -2).apply { bottomMargin = context.ui(8) })
    }
    private val zi = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.ROOT)
    override fun tic() {
        for ((p, t) in mici) t.text = if (Live.neacceptat(p)) "N/A" else Live.v(p, 20000)?.let { Format.nr(it, p.zecimale) + " " + p.unitate } ?: "—"
        bScan.text = s(if (Live.scaneaza) R.string.scanez else R.string.scaneaza)
        val vede = Live.progres != null
        if ((inel.visibility == VISIBLE) != vede) inel.visibility = if (vede) VISIBLE else GONE
        if (vede) inel.invalidate()
        val x = Live.stare
        teste.text = if (x == null) s(R.string.teste) + " —" else s(R.string.teste) + " " + x.teste.joinToString("   ") { Raport.numeScurt(it.nume, st.limba == "ro") + if (it.complet) " ✓" else " …" } + "   ⓘ"
        val acum = "$istoric ${Live.scanat} ${Live.memorate} ${Live.faza}"
        if (acum == semn) return
        semn = acum; corp.removeAllViews()
        val ro = st.limba == "ro"
        bIst.text = s(if (istoric) R.string.erori_acum else R.string.istoric_erori)
        if (istoric) {
            val l = Baza.ia(context).erori()
            titlu.text = s(R.string.istoric_erori) + " (${l.size})"
            for (e in l) carte(e.cod, Dtc.descriere(e.cod, ro), fel(e.fel), s(R.string.vazuta, zi.format(Date(e.prima)), zi.format(Date(e.ultima)), e.ori) + (if (e.stearsa >= e.ultima) "\n" + s(R.string.stearsa, zi.format(Date(e.stearsa))) else "") + (if (e.cadru.isEmpty()) "" else "\n" + s(R.string.cadru) + " " + e.cadru.split(" · ").joinToString(" · ") { x -> context.numePid(x.substringBefore(' ')) + " " + x.substringAfter(' ', "") }), if (e.stearsa >= e.ultima) Cul.STINS else Cul.GALBEN)
            if (l.isEmpty()) corp.addView(context.text(s(R.string.fara_istoric), 18, Cul.STINS))
            return
        }
        if (Live.scanat == 0L) { titlu.text = s(R.string.diag_titlu); corp.addView(context.text(mesajFaza(context) + "\n" + s(R.string.nescanat), 18, Cul.STINS)); return }
        val m = Live.memorate; val a = Live.asteptare; val p = Live.permanente
        titlu.text = s(R.string.coduri, (m.orEmpty() + a.orEmpty() + p.orEmpty()).distinct().size)
        val f = Live.cadru
        for (c in m.orEmpty()) carte(c, Dtc.descriere(c, ro), fel("stored"), if (f?.first == c) s(R.string.cadru) + " " + f.second.entries.joinToString(" · ") { (q, v) -> context.numePid(q.name) + " " + Format.nr(v, q.zecimale) + " " + q.unitate } else "", Cul.ROSU)
        for (c in a.orEmpty()) carte(c, Dtc.descriere(c, ro), fel("pending"), "", Cul.GALBEN)
        for (c in p.orEmpty()) carte(c, Dtc.descriere(c, ro), fel("permanent"), "", Cul.ROSU)
        if (m != null && m.isEmpty() && a.isNullOrEmpty() && p.isNullOrEmpty()) corp.addView(context.text(s(R.string.fara_erori), 22, Cul.VERDE, true))
        val lipsa = listOfNotNull(if (m == null) fel("stored") else null, if (a == null) fel("pending") else null, if (p == null) fel("permanent") else null)
        if (lipsa.isNotEmpty()) corp.addView(context.text(s(R.string.mod_lipsa, lipsa.joinToString(", ")), 15, Cul.STINS))
    }
    private fun fel(f: String) = s(when (f) { "stored" -> R.string.memorata; "pending" -> R.string.in_asteptare; else -> R.string.permanenta })
}

class PaginaIstoric(c: Context) : Pagina(c) {
    private val baza = Baza.ia(c)
    private var drumuri = listOf<Drum>()
    private var ales: Drum? = null
    private var alDoilea: Drum? = null
    private var compar = false
    private val param = LinkedHashSet(listOf("SPEED", "COOLANT"))
    private val zi = SimpleDateFormat("EEE dd.MM  HH:mm", c.resources.configuration.locales[0])
    private val graf = Grafic(c).apply { gol = s(R.string.alege_drum) }
    private val stat = c.text("", 16)
    private val ad = adaptor({ drumuri }) { d, t ->
        t.text = zi.format(Date(d.inceput)) + "\n" + Format.nr(d.km, 1) + " km · " + Format.durata(d.durata)
        t.textSize = 0f; t.setTextSize(0, context.u(17)); t.setTextColor(if (d.id == ales?.id) Cul.ALB else if (d.id == alDoilea?.id) Cul.GALBEN else Cul.TEXT)
    }
    private val taste = LinearLayout(c).apply { isBaselineAligned = false }
    private val bComp = c.buton(s(R.string.compara)) { compar = !compar; if (!compar) alDoilea = null; arata() }
    // tendintele: in loc de deplasari, cele 6 urme, drum cu drum
    private var tend = false
    private var urme: Map<Urma, List<Punct>> = emptyMap()
    private var urma = Urma.INCARCARE
    private val ordine = listOf(Urma.INCARCARE, Urma.CORECTIE, Urma.CONSUM, Urma.RALANTI, Urma.STABILITATE, Urma.INCALZIRE)
    private val titluSt = c.text(s(R.string.deplasari), 18, gros = true)
    private val adT = adaptor({ ordine }) { u, t ->
        val e = Tendinta.evolutie(urme[u].orEmpty(), System.currentTimeMillis())
        val v = e?.let { Tendinta.verdict(u, it) }
        t.text = numeUrma(u) + "\n" + (if (e == null) s(R.string.t_fara) else valoare(u, e.medie30) + (e.peLuna?.let { "  ·  " + s(R.string.t_luna, (if (it > 0) "+" else "") + valoare(u, it)) } ?: "") + "  " + listOf("✓", "⚠", "⚠⚠")[v!!])
        t.textSize = 0f; t.setTextSize(0, context.u(17)); t.setTextColor(if (u == urma) Cul.ALB else when (v) { 1 -> Cul.GALBEN; 2 -> Cul.ROSU; else -> Cul.TEXT })
    }
    private val listaD = lista(ad)
    private val listaT = lista(adT).apply { visibility = GONE; setOnItemClickListener { _, _, i, _ -> urma = ordine[i]; arataTend() } }
    private val randJos = LinearLayout(c)
    private val bTend = c.buton(s(R.string.tendinte)) { tend = !tend; if (tend) greu({ UrmeDrum.toate(context) }) { urme = it; arataTend() }; arata() }
    init {
        val a = coloana(0.42f)
        a.addView(titluSt)
        a.addView(listaD.apply { setOnItemClickListener { _, _, i, _ -> if (compar && ales != null && drumuri[i].id != ales!!.id) alDoilea = drumuri[i] else { ales = drumuri[i]; alDoilea = null }; arata() } }, LayoutParams(-1, 0, 1f))
        a.addView(listaT, LayoutParams(-1, 0, 1f))
        a.addView(bTend, LayoutParams(-1, -2).apply { topMargin = c.ui(8) })
        val b = coloana(1f)
        b.addView(stat)
        b.addView(graf, LayoutParams(-1, 0, 1f))
        for (n in listOf("RPM", "SPEED", "COOLANT", "LOAD", "STFT", "LTFT", "O2S1", "volt")) taste.addView(c.text(c.numePid(n), 13).apply { tag = n; gravity = Gravity.CENTER; maxLines = 2; setOnClickListener { if (!param.remove(n)) { if (param.size == 4) param.remove(param.first()); param.add(n) }; arata() } }, LayoutParams(0, c.ui(44), 1f).apply { rightMargin = c.ui(4) })
        b.addView(taste, LayoutParams(-1, -2).apply { bottomMargin = c.ui(8) })
        b.addView(randJos)
        randJos.addView(c.rand(bComp, c.buton("CSV") { ales?.let { d -> greu({ baza.exporta(d).path }) { spune(s(R.string.salvat, it)) } } }, c.buton(s(R.string.sterge), cul = 0xFFFF8A80.toInt()) { ales?.let { d -> intreaba(s(R.string.sterge), zi.format(Date(d.inceput)), R.string.sterge) { baza.stergeDrum(d.id); ales = null; incarca() } } }), LayoutParams(-1, -2))
        incarca()
    }
    private var gata = false
    override fun inchide() { gata = true }
    /** Citirile mari se fac in fundal, ca ecranul sa nu se opreasca. */
    private fun <T> greu(f: () -> T, g: (T) -> Unit) { Thread { try { val x = f(); post { if (!gata) g(x) } } catch (e: Exception) { JurnalObd.scrie(context, "istoric: $e") } }.start() }
    private fun incarca() = greu({ baza.drumuri() }) { drumuri = it; if (ales == null) ales = it.firstOrNull(); arata() }
    private fun numeUrma(u: Urma) = s(when (u) { Urma.CONSUM -> R.string.t_consum; Urma.INCARCARE -> R.string.t_incarcare; Urma.CORECTIE -> R.string.t_corectie; Urma.RALANTI -> R.string.t_ralanti; Urma.STABILITATE -> R.string.t_stabil; Urma.INCALZIRE -> R.string.t_incalzire })
    private fun valoare(u: Urma, v: Double) = Format.nr(v, u.zecimale) + " " + u.unitate
    private fun arataTend() {
        adT.notifyDataSetChanged()
        val p = urme[urma].orEmpty(); val acum = System.currentTimeMillis(); val e = Tendinta.evolutie(p, acum)
        val info = s(when (urma) { Urma.CONSUM -> R.string.t_consum_i; Urma.INCARCARE -> R.string.t_incarcare_i; Urma.CORECTIE -> R.string.t_corectie_i; Urma.RALANTI -> R.string.t_ralanti_i; Urma.STABILITATE -> R.string.t_stabil_i; Urma.INCALZIRE -> R.string.t_incalzire_i })
        stat.text = if (e == null) numeUrma(urma) + "\n" + info else numeUrma(urma) + ": " + s(listOf(R.string.t_bine, R.string.t_urmareste, R.string.t_problema)[Tendinta.verdict(urma, e)]) +
            "  ·  " + s(R.string.t_drumuri, e.n) + "  ·  " + s(R.string.t_ultim, valoare(urma, e.ultim)) + (if (e.peLuna == null) "  ·  " + s(R.string.t_putine, Tendinta.MIN_PUNCTE) else "") + "\n" + info
        graf.zile = true; graf.minim = urma.scara
        graf.dreapta = if (p.size >= 2) e?.let { x -> x.dreapta(p.first().t)?.let { a -> x.dreapta(p.last().t)?.let { b -> a to b } } } else null
        graf.gol = s(R.string.t_fara)
        graf.arata(listOf(Grafic.Linie(numeUrma(urma), urma.unitate, p.map { it.t }.toLongArray(), p.map { it.v }.toDoubleArray())))
    }
    private fun arata() {
        listaD.visibility = if (tend) GONE else VISIBLE; listaT.visibility = if (tend) VISIBLE else GONE
        taste.visibility = listaD.visibility; randJos.visibility = listaD.visibility
        titluSt.text = s(if (tend) R.string.tendinte else R.string.deplasari); bTend.text = s(if (tend) R.string.deplasari else R.string.tendinte)
        if (tend) { arataTend(); return }
        graf.zile = false; graf.dreapta = null; graf.gol = s(R.string.alege_drum)
        ad.notifyDataSetChanged()
        bComp.text = s(if (compar) R.string.renunta else R.string.compara)
        for (i in 0 until taste.childCount) { val t = taste.getChildAt(i) as TextView; val x = param.indexOf(t.tag); t.background = fundal(context, if (x >= 0) 0xFF123248.toInt() else 0xFF1C2432.toInt(), if (x >= 0) Grafic.CULORI[x] else Cul.MARG, 6) }
        val d = ales ?: run { stat.text = s(R.string.fara_drumuri); graf.arata(emptyList()); return }
        val e = alDoilea; val pr = if (e != null) param.take(2) else param.toList()
        greu({ Triple(baza.serie(d.id, pr), e?.let { baza.serie(it.id, pr) }, Analiza.drum(baza.serie(d.id, Analiza.COLOANE, 20000))) }) { (x, y, an) ->
            if (tend || ales?.id != d.id || alDoilea?.id != e?.id) return@greu
            fun linii(q: ro.aygo.date.Serie, semn: String) = pr.mapIndexed { i, n -> Grafic.Linie(context.numePid(n) + semn, unitate(n), if (e == null) q.t else LongArray(q.t.size) { q.t[it] - q.t[0] }, q.v[i]) }
            graf.arata(linii(x, if (e == null) "" else " 1") + (y?.let { linii(it, " 2") } ?: emptyList()))
            stat.text = if (e != null) "1: ${zi.format(Date(d.inceput))}   ·   2: ${zi.format(Date(e.inceput))}" else rezumat(d) + analiza(an)
            if (compar && e == null) stat.text = s(R.string.alege_al_doilea)
        }
    }
    private fun rezumat(d: Drum): String {
        val l = ArrayList<String>()
        l.add("${Format.nr(d.km, 1)} km"); l.add(Format.durata(d.durata))
        d.vmed?.let { l.add(s(R.string.medie, Format.nr(it, 0))) }; d.vmax?.let { l.add("max ${Format.nr(it, 0)} km/h") }; d.rpm?.let { l.add("Ø ${Format.nr(it, 0)} rpm") }; d.tmax?.let { l.add("max ${Format.nr(it, 0)} °C") }
        l.add(if (d.litri == null) s(R.string.fara_consum) else "≈ ${Format.nr(d.litri, 2)} l" + if (d.km > 2) " (≈ ${Format.nr(d.litri / d.km * 100, 1)} l/100 km)" else "")
        return l.joinToString("  ·  ")
    }
    private fun analiza(a: Analiza.Rezultat): String {
        val l = ArrayList<String>()
        a.ralanti?.let { l.add(s(R.string.an_ralanti, Format.nr(it.first, 0), Format.nr(it.second, 0)) + if (a.ralantiInstabil) " ⚠" else " ✓") }
        a.incalzire?.let { l.add(s(R.string.an_incalzire, Format.nr(it / 60.0, 1))) }
        a.corectie?.let { l.add(s(R.string.an_corectie, Format.nr(it, 1)) + if (a.corectieRea) " ⚠" else " ✓") }
        a.volt?.let { l.add(s(R.string.an_volt, Format.nr(it.first, 1), Format.nr(it.second, 1)) + if (a.voltRau) " ⚠" else " ✓") }
        return if (l.isEmpty()) "" else "\n" + l.joinToString("  ·  ")
    }
}

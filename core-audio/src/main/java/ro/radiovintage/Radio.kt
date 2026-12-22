package ro.radiovintage

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import java.util.concurrent.Callable

/** Singura usa dintre aplicatie si motorul de radio (codul Radio Vintage). Radioul nu stie nimic despre OBD. */
object Radio {
    class Stare(val pornit: Boolean, val canta: Boolean, val nume: String, val detalii: String, val mesaj: String, val rezerva: Int, val vu: Float, val favorit: Boolean, val url: String)
    const val ALE_MELE = "Posturile mele"
    val tari: List<String> get() = Post.TARI.map { tr(it) }
    /** Motorul radio scrie mesajele in romana; aici se traduc cand aplicatia e pe engleza. */
    @JvmField var engleza = false
    private val EN = listOf(
        "Se conectează…" to "Connecting…", "Fără semnal, reîncerc…" to "No signal, retrying…", "Post indisponibil · apasă ►" to "Station unavailable · press ►",
        "Înapoi" to "Previous", "Oprește" to "Stop", "Înainte" to "Next", "România" to "Romania", "SUA" to "USA", ALE_MELE to "My stations", "Fără regiune" to "No region",
        "Hituri" to "Hits", "Populară" to "Romanian folk", "Romantic" to "Romantic", "Jazz și Blues" to "Jazz & Blues", "Clasică" to "Classical", "Știri și Talk" to "News & Talk", "Religios" to "Religious",
        "Copii" to "Kids", "Crăciun" to "Christmas", "Latino și Țări" to "Latin & World", "Maghiare" to "Hungarian", "Regionale" to "Regional", "Diverse" to "Other").toMap()
    private val FRAZE = listOf("Internetul e prea slab: au răspuns doar " to "The connection is too weak: only ", " posturi merg." to " stations work.", " nu răspund; ◄ ► le sar." to " do not answer; ◄ ► skip them.",
        " posturi noi." to " new stations.", "S-a pierdut legătura Wi-Fi." to "Wi-Fi was lost.", "Nu am schimbat nimic." to "Nothing was changed.", "Nu am putut salva lista" to "The list could not be saved", " din " to " of ", "România" to "Romania", "SUA" to "USA",
        "Posturile noi nu s-au putut căuta acum." to "New stations could not be searched now.", " reparate cu adresa nouă." to " repaired with a new address.")
    @JvmStatic fun tr(s: String): String = if (!engleza) s else EN[s] ?: s
    private fun trFraze(s: String): String = if (!engleza) s else FRAZE.fold(s) { x, (a, b) -> x.replace(a, b) }

    fun pregateste(proprii: () -> List<Pair<String, String>>) { Post.proprii = Callable { proprii().map { arrayOf(it.first, it.second) } } }
    /** Incarca lista in fundal, ca ecranul sa apara imediat. */
    fun incarca(c: Context) { Post.toate(c) }

    private fun ales(c: Context): Post = RadioService.post ?: Post.dupaUrl(c, Post.prefs(c).getString("ultim", "")) ?: Post.toate(c)[1]
    private var tinut: Post? = null
    fun stare(c: Context): Stare {
        // in prima secunda dupa pornire lista se citeste inca in fundal: bordul nu o asteapta
        if (RadioService.post == null && tinut == null && !Post.gata()) return Stare(false, false, "Radio", "", "", 0, 0f, false, "")
        val m = RadioService.motor
        val p = RadioService.post ?: tinut ?: ales(c).also { tinut = it }
        return Stare(m != null, m?.canta == true, p.nume, listOf(p.loc(), (m?.kbps?.takeIf { it > 0 } ?: p.kbps).toString() + " kbit/s").filter { it.isNotEmpty() }.joinToString(" · "),
            if (m == null) "" else if (m.canta) m.titlu else tr(m.stare), m?.rezervaSec() ?: 0, m?.vu ?: 0f, p.url in favUrl(c), p.url)
    }
    private var fav: Set<String>? = null
    private fun favUrl(c: Context): Set<String> = fav ?: Post.favorite(c).also { fav = it }
    fun canta(c: Context, p: Post) { if (RadioService.motor == null || RadioService.post !== p) RadioService.canta(c, p) }
    fun comuta(c: Context) { if (RadioService.pornit()) RadioService.opreste(c) else RadioService.canta(c, ales(c)) }
    fun porneste(c: Context) { if (!RadioService.pornit()) RadioService.canta(c, ales(c)) }
    fun opreste(c: Context) = RadioService.opreste(c)
    /** Lista prin care trec butoanele inainte / inapoi: ultima categorie din care s-a ales un post. */
    fun sari(c: Context, d: Int) {
        val l = Post.lista(c, Post.prefs(c).getInt("banda", 0)); if (l.isEmpty()) return
        RadioService.canta(c, l[Post.urmatorul(c, l, l.indexOf(ales(c)), d)])
    }
    /** Pe 2G un post greu fara varianta usoara se aude cu pauze: merita spus. */
    fun preaGreu(c: Context): Boolean { val m = RadioService.motor ?: return false; return m.kbps > 96 && RadioService.lent(c) }
    fun luna(c: Context): Long = RadioService.luna(c)

    fun tara(c: Context) = Post.tara(c)
    fun categorii(c: Context, tara: Int, regiuni: Boolean): Map<String, Int> = Post.categorii(c, tara, regiuni)
    fun din(c: Context, tara: Int, cat: String, regiune: Boolean): List<Post> = Post.din(c, tara, cat, regiune)
    fun favorite(c: Context): List<Post> = Post.lista(c, Post.FAVORITE)
    fun cauta(c: Context, q: String): List<Post> { val s = Post.simplu(q.trim()); return Post.toate(c).filter { it.cauta().contains(s) }.sortedBy { it.banda() } }
    /** Retine de unde s-a ales, pentru butoanele inainte / inapoi. */
    fun retine(c: Context, tara: Int, cat: String?, regiune: Boolean, fav: Boolean, p: Post) {
        val e = Post.prefs(c).edit()
        if (fav) e.putInt("banda", Post.FAVORITE)
        else if (cat != null) e.putInt("banda", Post.GEN).putString("gen", cat).putBoolean("eRegiune", regiune).putInt("tara", tara)
        else e.putInt("banda", p.banda()).putInt("tara", p.tara)
        e.apply()
    }
    fun taraAleasa(c: Context, t: Int) { Post.prefs(c).edit().putInt("tara", t).apply() }
    fun detalii(p: Post) = listOf(p.viteza() + "k", p.loc()).filter { it.isNotEmpty() }.joinToString(" · ")
    fun mort(c: Context, p: Post) = Post.mort(c, p)
    fun eFavorit(c: Context, p: Post) = p.url in favUrl(c)
    fun comutaFavorit(c: Context, p: Post? = null): Boolean = Post.comutaFavorit(c, p ?: ales(c)).also { fav = null }
    fun alMeu(p: Post) = p.gen.contains(ALE_MELE)
    fun reincarca() = Post.reincarca()

    fun egal(c: Context): Boolean = Post.prefs(c).getBoolean("egal", true)
    fun egal(c: Context, da: Boolean) { Post.prefs(c).edit().putBoolean("egal", da).apply() }

    private fun am(c: Context) = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    fun volum(c: Context): Float = am(c).let { it.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / it.getStreamMaxVolume(AudioManager.STREAM_MUSIC) }
    fun volum(c: Context, v: Float) { am(c).let { it.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v.coerceIn(0f, 1f) * it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0) } }

    fun eNoapte() = Noapte.soareleApus(System.currentTimeMillis())

    private var lucru: Actualizare? = null
    val actualizeaza get() = lucru != null
    fun wifi(c: Context) = Actualizare.wifi(c)
    fun actualizare(a: Activity, progres: (Int, Int) -> Unit, gata: (String) -> Unit) {
        lucru = Actualizare(a, object : Actualizare.Ecran {
            override fun progres(f: Int, n: Int) = progres(f, n)
            override fun gata(m: String) { lucru = null; gata(trFraze(m)) }
        }).also { it.porneste() }
    }
    fun opresteActualizarea() { lucru?.opreste(); lucru = null }
}

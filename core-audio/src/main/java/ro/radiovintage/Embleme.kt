package ro.radiovintage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection

/** Siglele posturilor. Una se descarca o singura data, numai pentru postul ales, si ramane in memoria tabletei. */
object Embleme {
    private const val MAXIM = 300_000 // octeti, pe Wi-Fi
    private const val MAXIM_SIM = 60_000
    /** Pe SIM muzica are intaietate: sigla asteapta pana e rezerva destula. */
    private const val REZERVA_SIM = 20
    private val fir = Executors.newSingleThreadExecutor { r -> Thread(r, "embleme").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    private var adrese: Map<String, String>? = null
    @Volatile private var url = ""
    @Volatile private var imagine: Bitmap? = null

    /** Sigla postului sau null cat timp nu exista; descarcarea porneste doar daca [descarca]. */
    fun pentru(c: Context, post: String, vrea: Boolean): Bitmap? {
        val descarca = vrea && (Actualizare.wifi(c) || (RadioService.motor?.rezervaSec() ?: 0) >= REZERVA_SIM || url == "$post true")
        val cheie = "$post $descarca"
        if (cheie != url) {
            if (!url.startsWith("$post ")) imagine = null
            url = cheie; val app = c.applicationContext
            fir.execute { try { val b = ia(app, post, descarca); if (url == cheie) imagine = b } catch (e: Exception) { android.util.Log.i("RadioVintage", "sigla: $e") } }
        }
        return imagine
    }
    /** Pe Wi-Fi aduce din timp siglele favoritelor, ca pe drum sa nu mai coste nimic. */
    fun dinainte(c: Context) {
        val app = c.applicationContext
        fir.execute { for (p in Radio.favorite(app).take(60)) { if (!Actualizare.wifi(app)) break; try { ia(app, p.url, true) } catch (e: Exception) { android.util.Log.i("RadioVintage", "sigla: $e") } } }
    }
    private fun ia(c: Context, post: String, descarca: Boolean): Bitmap? {
        val h = Integer.toHexString(post.hashCode())
        val f = File(File(c.cacheDir, "embleme").apply { mkdirs() }, h)
        if (f.length() > 0) return BitmapFactory.decodeFile(f.path)
        if (!descarca || f.exists() && System.currentTimeMillis() - f.lastModified() < 7 * 86400000L) return null // fisier gol = n-a mers, nu insist
        val a = adrese ?: c.assets.open("sigle.txt").bufferedReader().useLines { l -> l.map { it.split('\t') }.filter { it.size == 2 }.associate { it[0] to it[1] } }.also { adrese = it }
        val u = a[h] ?: return null
        val b = try { BitmapFactory.Options().let { o ->
            val d = aduce(c, u, 0); o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(d, 0, d.size, o)
            if (o.outWidth < 24 || o.outHeight < 24) null else { o.inJustDecodeBounds = false; o.inSampleSize = 1; while (minOf(o.outWidth, o.outHeight) / (o.inSampleSize * 2) >= 144) o.inSampleSize *= 2; BitmapFactory.decodeByteArray(d, 0, d.size, o) }
        } } catch (e: IOException) { android.util.Log.i("RadioVintage", "sigla $u: $e"); null }
        if (b == null && !Actualizare.wifi(c)) return null // pe SIM nu tin minte esecul: mai incearca pe Wi-Fi
        f.outputStream().use { o -> b?.compress(Bitmap.CompressFormat.PNG, 100, o) }
        f.setLastModified(System.currentTimeMillis())
        return b
    }
    private fun aduce(c: Context, u: String, salt: Int): ByteArray {
        if (salt > 4) throw IOException("prea multe redirectionari")
        val maxim = if (Actualizare.wifi(c)) MAXIM else MAXIM_SIM
        val h = URL(u).openConnection() as? HttpURLConnection ?: throw IOException("adresa")
        try {
            Certificate.pregateste(c); (h as? HttpsURLConnection)?.let { Certificate.aplica(it) }
            h.connectTimeout = 10000; h.readTimeout = 10000; h.instanceFollowRedirects = false; h.setRequestProperty("User-Agent", "RadioVintage/1.0")
            if (h.responseCode / 100 == 3) return aduce(c, URL(URL(u), h.getHeaderField("Location") ?: throw IOException("fara adresa")).toString(), salt + 1)
            if (h.responseCode != 200 || h.contentLength > maxim) throw IOException("HTTP ${h.responseCode}, ${h.contentLength} octeti")
            val o = ByteArrayOutputStream(); val b = ByteArray(8192)
            h.inputStream.use { i -> while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); if (o.size() > maxim) throw IOException("prea mare") } }
            return o.toByteArray()
        } finally { h.disconnect() }
    }
}

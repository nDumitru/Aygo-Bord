package ro.aygo.dashboard

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Actualizarea aplicatiei din GitHub Releases, numai la cerere. Fisierul descarcat se instaleaza doar daca:
 * e aceeasi aplicatie, are versiune mai noua si e semnat cu aceeasi cheie ca aplicatia instalata.
 * Android cere oricum confirmarea utilizatorului la instalare.
 */
object ActualizareAplicatie {
    /** Proiectul GitHub, "proprietar/nume" (public: tableta nu tine nicio parola). */
    const val PROIECT = "nDumitru/Aygo-Bord"
    private const val API = "https://api.github.com/repos/"

    /** sha256 = amprenta pe care GitHub o da fisierului (litere mici, hex); null daca lipseste. */
    class Versiune(val nume: String, val note: String, val apk: String, val marime: Long, val sha256: String? = null)

    /** Adevarat cat timp o cautare sau o descarcare e in curs. */
    val ocupat = java.util.concurrent.atomic.AtomicBoolean(false)

    /** Instalarea nu porneste pe baterie slaba: tableta la priza sau cel putin 25%. */
    fun energieDestula(c: Context): Boolean {
        val i = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return true
        val priza = i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0
        val n = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1); val m = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100)
        return priza || n < 0 || n * 100 / maxOf(m, 1) >= 25
    }

    fun versiuneaMea(c: Context): String = c.packageManager.getPackageInfo(c.packageName, 0).versionName

    /** "0.10" > "0.9": comparare pe numere, nu pe text. */
    fun maiNoua(a: String, b: String): Boolean {
        val x = a.trimStart('v', 'V').split('.').map { it.toIntOrNull() ?: 0 }; val y = b.trimStart('v', 'V').split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }; if (d != 0) return d > 0 }
        return false
    }

    fun peWifi(c: Context): Boolean = (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetworkInfo?.let { it.isConnected && it.type == ConnectivityManager.TYPE_WIFI } ?: false

    private fun deschide(u: String): HttpURLConnection {
        val url = URL(u)
        if (url.protocol != "https" && !(API.startsWith("http://127.0.0.1") && url.host == "127.0.0.1")) throw IOException("adresa nesigura: $u")
        return (url.openConnection() as HttpURLConnection).apply { connectTimeout = 15000; readTimeout = 30000; setRequestProperty("User-Agent", "aygo-dashboard"); setRequestProperty("Accept", "application/vnd.github+json") }
    }

    /** Ultima versiune publicata, sau null daca nu exista una cu fisier .apk. Ruleaza in fundal. */
    fun ultima(): Versiune? {
        val k = deschide(API + PROIECT + "/releases/latest")
        try {
            if (k.responseCode == 404) return null
            if (k.responseCode != 200) throw IOException("GitHub a raspuns ${k.responseCode}")
            val j = JSONObject(k.inputStream.bufferedReader().use { it.readText() })
            val a = j.getJSONArray("assets")
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i)
                if (x.getString("name").endsWith(".apk")) return Versiune(j.getString("tag_name").trimStart('v', 'V'), j.optString("body", ""), x.getString("browser_download_url"), x.optLong("size", 0),
                    x.optString("digest", "").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase())
            }
            return null
        } finally { k.disconnect() }
    }

    /** Descarca si verifica; intoarce fisierul bun sau arunca IOException cu motivul. */
    fun descarca(c: Context, v: Versiune, progres: (Int) -> Unit): File {
        val d = File(c.getExternalFilesDir(null), "actualizare"); d.mkdirs(); d.listFiles()?.forEach { it.delete() }
        val f = File(d, "aygo-${v.nume}.apk")
        try {
            return descarcaIn(f, v, progres).also {
                if (v.sha256 != null && sha256(it) != v.sha256) throw IOException("amprenta fisierului nu se potriveste cu cea de pe GitHub")
                verifica(c, it)
            }
        } catch (e: Exception) { f.delete(); throw e }
    }
    fun sha256(f: File): String {
        val d = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(65536); while (true) { val r = i.read(b); if (r < 0) break; d.update(b, 0, r) } }
        return d.digest().joinToString("") { "%02x".format(it) }
    }
    private fun descarcaIn(f: File, v: Versiune, progres: (Int) -> Unit): File {
        var k = deschide(v.apk); var salturi = 0
        while (k.responseCode in 301..308 && salturi++ < 5) { val u = k.getHeaderField("Location"); k.disconnect(); k = deschide(u) }
        try {
            if (k.responseCode != 200) throw IOException("descarcarea a raspuns ${k.responseCode}")
            val tot = k.contentLength.toLong().takeIf { it > 0 } ?: v.marime
            if (tot > 100L * 1024 * 1024) throw IOException("fisier prea mare")
            k.inputStream.use { i -> f.outputStream().use { o ->
                val b = ByteArray(65536); var n = 0L; var ultim = -1
                while (true) { val r = i.read(b); if (r < 0) break; o.write(b, 0, r); n += r; if (n > 100L * 1024 * 1024) throw IOException("fisier prea mare"); if (tot > 0) { val p = (n * 100 / tot).toInt(); if (p != ultim) { ultim = p; progres(p) } } }
            } }
            if (tot > 0 && f.length() != tot) throw IOException("descarcare incompleta (${f.length()} din $tot octeti)")
        } finally { k.disconnect() }
        return f
    }

    /** Acelasi pachet, versiune mai mare, aceeasi semnatura. Altfel fisierul se sterge. */
    @Suppress("DEPRECATION")
    fun verifica(c: Context, f: File) {
        val pm = c.packageManager
        val nou = pm.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNATURES)
        val eu = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNATURES)
        val motiv = when {
            nou == null -> "fisierul nu e o aplicatie Android"
            nou.packageName != c.packageName -> "e alta aplicatie (${nou.packageName})"
            nou.versionCode <= eu.versionCode -> "nu e mai noua decat cea instalata"
            nou.signatures == null || nou.signatures.map { it.toCharsString() }.toSet() != eu.signatures.map { it.toCharsString() }.toSet() -> "nu e semnata cu cheia aplicatiei"
            else -> null
        }
        if (motiv != null) { f.delete(); throw IOException(motiv) }
    }

    /** Porneste instalarea prin Android; tableta arata fereastra de confirmare. */
    fun instaleaza(c: Context, f: File, eroare: (String) -> Unit) {
        val app = c.applicationContext
        val pi = app.packageManager.packageInstaller
        val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(app.packageName) })
        val actiune = app.packageName + ".INSTALARE"
        val r = object : BroadcastReceiver() {
            override fun onReceive(x: Context, i: Intent) {
                when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> (i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))?.let { x.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    PackageInstaller.STATUS_SUCCESS -> { try { app.unregisterReceiver(this) } catch (e: IllegalArgumentException) { } }
                    else -> { try { app.unregisterReceiver(this) } catch (e: IllegalArgumentException) { }; eroare(i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "instalarea a fost oprita") }
                }
            }
        }
        app.registerReceiver(r, IntentFilter(actiune))
        Thread {
            try {
                pi.openSession(id).use { s ->
                    f.inputStream().use { i -> s.openWrite("aygo.apk", 0, f.length()).use { o -> i.copyTo(o); s.fsync(o) } }
                    s.commit(PendingIntent.getBroadcast(app, id, Intent(actiune).setPackage(app.packageName), PendingIntent.FLAG_UPDATE_CURRENT).intentSender)
                }
            } catch (e: Exception) { pi.abandonSession(id); Handler(Looper.getMainLooper()).post { eroare(e.message ?: "eroare") } }
        }.start()
    }
}

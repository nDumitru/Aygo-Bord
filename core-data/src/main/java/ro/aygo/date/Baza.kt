package ro.aygo.date

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ro.aygo.obd.Pid
import java.io.*
import java.text.SimpleDateFormat
import java.util.*

class Drum(val id: Long, val inceput: Long, val sfarsit: Long, val km: Double, val vmax: Double?, val rpm: Double?, val tmax: Double?, val litri: Double?) {
    val durata get() = (sfarsit - inceput) / 1000
    val vmed get() = if (durata < 30) null else km / durata * 3600
}
class Eroare(val cod: String, val fel: String, val prima: Long, val ultima: Long, val ori: Int, val stearsa: Long, val cadru: String)
class Serie(val t: LongArray, val v: Array<DoubleArray>) // NaN = lipsa

/** Istoricul: drumuri, masuratori, erori si posturi proprii. Totul ramane pe tableta. */
class Baza private constructor(private val c: Context) : SQLiteOpenHelper(c, NUME, null, VERSIUNE) {
    override fun onConfigure(d: SQLiteDatabase) { d.setForeignKeyConstraintsEnabled(true); d.enableWriteAheadLogging() }
    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE trips(id INTEGER PRIMARY KEY, start INTEGER NOT NULL, end INTEGER NOT NULL, km REAL NOT NULL DEFAULT 0, vmax REAL, rpm REAL, tmax REAL, litres REAL)")
        d.execSQL("CREATE TABLE samples(trip INTEGER NOT NULL REFERENCES trips(id) ON DELETE CASCADE, t INTEGER NOT NULL, volt REAL, ${Pid.values().joinToString { it.name + " REAL" }}, ac INTEGER, lph REAL)")
        d.execSQL("CREATE INDEX s1 ON samples(trip, t)")
        d.execSQL("CREATE TABLE dtc_history(code TEXT NOT NULL, kind TEXT NOT NULL, first INTEGER NOT NULL, last INTEGER NOT NULL, times INTEGER NOT NULL DEFAULT 1, cleared INTEGER NOT NULL DEFAULT 0, frame TEXT NOT NULL DEFAULT '', PRIMARY KEY(code, kind))")
        d.execSQL("CREATE TABLE radio_stations(url TEXT PRIMARY KEY, name TEXT NOT NULL, added INTEGER NOT NULL)")
        toyota(d)
    }
    /** Citirile Toyota (21xx) observate in mers, ca aplicatia sa afle singura ce inseamna octetii lor. */
    private fun toyota(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE IF NOT EXISTS toyota_obs(t INTEGER NOT NULL, id INTEGER NOT NULL, hex TEXT NOT NULL, std TEXT)")
        d.execSQL("CREATE INDEX IF NOT EXISTS t1 ON toyota_obs(id, t)")
    }
    /** 1 -> 2: clima (A/C) spusa de sofer si consumul estimat, la fiecare citire. Datele vechi raman, cu campurile goale. */
    override fun onUpgrade(d: SQLiteDatabase, a: Int, b: Int) {
        if (a < 2) { d.execSQL("ALTER TABLE samples ADD COLUMN ac INTEGER"); d.execSQL("ALTER TABLE samples ADD COLUMN lph REAL") }
        if (a < 3) toyota(d)
        if (a == 3) d.execSQL("ALTER TABLE toyota_obs ADD COLUMN std TEXT")
    }

    // drumuri
    fun drumNou(t: Long): Long = writableDatabase.insertOrThrow("trips", null, ContentValues().apply { put("start", t); put("end", t) })
    fun scrieDrum(id: Long, sf: Long, km: Double, vmax: Double?, rpm: Double?, tmax: Double?, litri: Double?) {
        writableDatabase.update("trips", ContentValues().apply { put("end", sf); put("km", km); put("vmax", vmax); put("rpm", rpm); put("tmax", tmax); put("litres", litri) }, "id=$id", null)
    }
    fun scrieProbe(drum: Long, l: List<Proba>) {
        val d = writableDatabase
        d.beginTransaction()
        try {
            for (p in l) d.insertOrThrow("samples", null, ContentValues().apply { put("trip", drum); put("t", p.t); p.volt?.let { put("volt", it) }; for ((k, v) in p.v) put(k.name, v); p.ac?.let { put("ac", if (it) 1 else 0) }; p.lph?.let { put("lph", it) } })
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
    }
    class Proba(val t: Long, val volt: Double?, val v: Map<Pid, Double>, val ac: Boolean? = null, val lph: Double? = null)
    fun drumuri(): List<Drum> = lista("SELECT id, start, end, km, vmax, rpm, tmax, litres FROM trips ORDER BY start DESC") { Drum(it.getLong(0), it.getLong(1), it.getLong(2), it.getDouble(3), it.d(4), it.d(5), it.d(6), it.d(7)) }
    /** Drumurile neterminate fara nicio masuratoare nu spun nimic. */
    fun curata() {
        writableDatabase.execSQL("DELETE FROM trips WHERE id NOT IN (SELECT DISTINCT trip FROM samples)")
        writableDatabase.execSQL("DELETE FROM toyota_obs WHERE rowid NOT IN (SELECT rowid FROM toyota_obs ORDER BY t DESC LIMIT 60000)")
    }
    fun stergeToyota() { writableDatabase.delete("toyota_obs", null, null) }
    /** [std]: valorile standard citite chiar langa ea (Pereche.text), daca sunt. */
    fun scrieToyota(t: Long, id: Int, date: IntArray, std: String? = null) { writableDatabase.insert("toyota_obs", null, ContentValues().apply { put("t", t); put("id", id); put("hex", date.joinToString("") { "%02X".format(it) }); std?.let { put("std", it) } }) }
    /** Cate valori diferite a dat fiecare citire Toyota (1 = sta pe loc: o lista sau o constanta). */
    fun feluriToyota(): Map<Int, Int> = readableDatabase.rawQuery("SELECT id, count(DISTINCT hex) FROM toyota_obs GROUP BY id", null).use { q -> val m = HashMap<Int, Int>(); while (q.moveToNext()) m[q.getInt(0)] = q.getInt(1); m }
    fun numarToyota(): Map<Int, Int> = readableDatabase.rawQuery("SELECT id, count(*) FROM toyota_obs GROUP BY id", null).use { q -> val m = HashMap<Int, Int>(); while (q.moveToNext()) m[q.getInt(0)] = q.getInt(1); m }
    /**
     * Probele pentru corelare: fiecare citire Toyota alaturi de valorile standard (si A/C) din citirea cea mai apropiata,
     * daca e la cel mult 1,5 s. Cele mai noi [max].
     */
    fun probeToyota(id: Int, max: Int = 3000): List<Pair<IntArray, Map<String, Double>>> {
        val tot = readableDatabase.rawQuery("SELECT t, hex, std FROM toyota_obs WHERE id=$id ORDER BY t DESC LIMIT $max", null).use { q -> val l = ArrayList<Triple<Long, IntArray, String?>>(); while (q.moveToNext()) l.add(Triple(q.getLong(0), q.getString(1).chunked(2).map { it.toInt(16) }.toIntArray(), if (q.isNull(2)) null else q.getString(2))); l }.reversed()
        // cele noi au valorile citite langa ele; cele vechi se potrivesc cu proba cea mai apropiata
        val cuStd = tot.filter { it.third != null }.map { it.second to ro.aygo.obd.Pereche.din(it.third) }.filter { it.second.isNotEmpty() }
        val obs = tot.filter { it.third == null }.map { it.first to it.second }
        if (obs.isEmpty()) return cuStd
        val pid = Pid.values()
        val s = readableDatabase.rawQuery("SELECT t, ac, ${pid.joinToString { it.name }} FROM samples WHERE t BETWEEN ${obs.first().first - 2000} AND ${obs.last().first + 2000} ORDER BY t", null).use { q ->
            val l = ArrayList<Pair<Long, Map<String, Double>>>()
            while (q.moveToNext()) { val m = HashMap<String, Double>(); if (!q.isNull(1)) m["AC"] = q.getInt(1).toDouble(); for ((i, p) in pid.withIndex()) q.d(i + 2)?.let { m[p.name] = it }; l.add(q.getLong(0) to m) }
            l
        }
        val r = ArrayList<Pair<IntArray, Map<String, Double>>>(); var j = 0
        for ((t, b) in obs) {
            while (j + 1 < s.size && kotlin.math.abs(s[j + 1].first - t) <= kotlin.math.abs(s[j].first - t)) j++
            if (s.isNotEmpty() && kotlin.math.abs(s[j].first - t) <= 1500) r.add(b to s[j].second)
        }
        return r + cuStd
    }
    fun stergeDrum(id: Long) { writableDatabase.delete("trips", "id=$id", null) }
    fun stergeInainte(t: Long): Int = writableDatabase.delete("trips", "start<$t", null)
    /** Cel mult [puncte] valori pe serie, mediate, ca graficul sa nu incarce memoria. */
    fun serie(drum: Long, ce: List<String>, puncte: Int = 600): Serie {
        val ok = ce.filter { it == "volt" || Pid.values().any { p -> p.name == it } }
        val (a, b) = readableDatabase.rawQuery("SELECT min(t), max(t) FROM samples WHERE trip=$drum", null).use { it.moveToFirst(); it.getLong(0) to it.getLong(1) }
        val pas = maxOf(1000L, (b - a) / puncte + 1)
        val t = ArrayList<Long>(); val v = List(ok.size) { ArrayList<Double>() }
        readableDatabase.rawQuery("SELECT min(t)${ok.joinToString("") { ", avg($it)" }} FROM samples WHERE trip=$drum GROUP BY (t-$a)/$pas ORDER BY 1", null).use {
            while (it.moveToNext()) { t.add(it.getLong(0)); for (i in ok.indices) v[i].add(it.d(i + 1) ?: Double.NaN) }
        }
        return Serie(t.toLongArray(), Array(ce.size) { i -> val k = ok.indexOf(ce[i]); if (k < 0) DoubleArray(t.size) { Double.NaN } else v[k].toDoubleArray() })
    }

    // erori
    /** Intoarce codurile aparute acum pentru prima data (sau revenite dupa stergere). */
    fun scrieErori(fel: String, coduri: List<String>, cadru: Pair<String, String>?, t: Long): List<String> {
        val noi = ArrayList<String>(); val d = writableDatabase
        for (x in coduri) {
            val v = d.rawQuery("SELECT cleared, last, first FROM dtc_history WHERE code=? AND kind=?", arrayOf(x, fel)).use { if (it.moveToFirst()) it.getLong(0) to it.getLong(1) else null }
            val f = if (cadru?.first == x) cadru.second else null
            if (v == null) { noi.add(x); d.insertOrThrow("dtc_history", null, ContentValues().apply { put("code", x); put("kind", fel); put("first", t); put("last", t); put("frame", f ?: "") }) }
            else {
                val revenit = v.first >= v.second
                if (revenit) noi.add(x)
                d.execSQL("UPDATE dtc_history SET last=?, times=times+?, frame=CASE WHEN ?='' THEN frame ELSE ? END WHERE code=? AND kind=?", arrayOf<Any>(t, if (revenit) 1 else 0, f ?: "", f ?: "", x, fel))
            }
        }
        return noi
    }
    fun eroriSterse(t: Long) { writableDatabase.execSQL("UPDATE dtc_history SET cleared=$t WHERE kind<>'permanent'") }
    fun erori(): List<Eroare> = lista("SELECT code, kind, first, last, times, cleared, frame FROM dtc_history ORDER BY last DESC") { Eroare(it.getString(0), it.getString(1), it.getLong(2), it.getLong(3), it.getInt(4), it.getLong(5), it.getString(6)) }
    fun stergeIstoricErori() { writableDatabase.delete("dtc_history", null, null) }

    // posturi proprii
    fun posturi(): List<Pair<String, String>> = lista("SELECT name, url FROM radio_stations ORDER BY name") { it.getString(0) to it.getString(1) }
    fun scriePost(nume: String, url: String) { writableDatabase.insertWithOnConflict("radio_stations", null, ContentValues().apply { put("url", url); put("name", nume); put("added", System.currentTimeMillis()) }, SQLiteDatabase.CONFLICT_REPLACE) }
    fun stergePost(url: String) { writableDatabase.delete("radio_stations", "url=?", arrayOf(url)) }

    // fisiere
    private fun dosar(n: String) = File(c.getExternalFilesDir(null), n).apply { mkdirs() }
    private fun stampila(t: Long) = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date(t))
    fun exporta(drum: Drum): File = File(dosar("export"), "drum_" + stampila(drum.inceput) + ".csv").also { scrieCsv(drum, it) }

    /**
     * Copia pentru aplicatia de pe laptop (Aygo OBD pentru Windows, care o ia prin cablu, doar citind): fiecare drum in
     * sincron/drum_<id>.csv, citirile Toyota in toyota.tsv, erorile vazute in erori.tsv. Fiecare fisier se scrie intai
     * .tmp si apoi se redenumeste, ca laptopul sa nu ia niciodata unul pe jumatate. Drumurile sterse dispar si de aici.
     */
    @Synchronized fun sincron() {
        val d = dosar("sincron")
        fun scrie(nume: String, f: (File) -> Unit) { val t = File(d, "$nume.tmp"); f(t); val x = File(d, nume); if (!t.renameTo(x)) { x.delete(); t.renameTo(x) } }
        val dr = drumuri().filter { it.sfarsit > it.inceput }
        val pastrate = dr.map { "drum_${it.id}.csv" }.toSet()
        d.listFiles()?.forEach { if (it.name.startsWith("drum_") && it.name !in pastrate || it.name.endsWith(".tmp")) it.delete() }
        for (x in dr) { val f = File(d, "drum_${x.id}.csv"); if (!f.exists() || f.lastModified() < x.sfarsit) scrie(f.name) { scrieCsv(x, it) } }
        scrie("toyota.tsv") { f -> f.bufferedWriter().use { w -> readableDatabase.rawQuery("SELECT t, id, hex, std FROM toyota_obs ORDER BY t", null).use { q -> while (q.moveToNext()) w.write("${q.getLong(0)}\t${q.getInt(1)}\t${q.getString(2)}\t${if (q.isNull(3)) "" else q.getString(3)}\n") } } }
        scrie("erori.tsv") { f -> f.bufferedWriter().use { w -> for (e in erori()) w.write("${e.cod}\t${e.fel}\t${e.prima}\t${e.ultima}\t${e.ori}\t${e.stearsa}\t${e.cadru.replace('\t', ' ').replace('\n', ' ')}\n") } }
    }

    private fun scrieCsv(drum: Drum, f: File) {
        val z = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
        readableDatabase.rawQuery("SELECT t, volt, ${Pid.values().joinToString { it.name }}, ac, lph FROM samples WHERE trip=${drum.id} ORDER BY t", null).use { q ->
            f.bufferedWriter().use { w ->
                w.write("time,VOLTAGE [V]," + Pid.values().joinToString(",") { "${it.name} [${it.unitate}]" } + ",AC [1=pornit],FUEL_EST [L/h]\n")
                while (q.moveToNext()) w.write(z.format(Date(q.getLong(0))) + "," + (1 until q.columnCount).joinToString(",") { i -> q.d(i)?.let { String.format(Locale.ROOT, "%.3f", it).trimEnd('0').trimEnd('.') } ?: "" } + "\n")
            }
        }
    }
    fun salveaza(): File {
        readableDatabase.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        return c.getDatabasePath(NUME).copyTo(File(dosar("backup"), "aygo_" + stampila(System.currentTimeMillis()) + ".db"), true)
    }
    fun copii(): List<File> = dosar("backup").listFiles { f -> f.name.endsWith(".db") }?.sortedByDescending { it.name } ?: emptyList()
    fun marime() = c.getDatabasePath(NUME).length()

    private fun <T> lista(q: String, f: (Cursor) -> T): List<T> = readableDatabase.rawQuery(q, null).use { val l = ArrayList<T>(); while (it.moveToNext()) l.add(f(it)); l }
    private fun Cursor.d(i: Int): Double? = if (isNull(i)) null else getDouble(i)

    companion object {
        private const val NUME = "aygo.db"
        /** 2: coloanele ac si lph in samples; 3: tabela toyota_obs; 4: coloana std in toyota_obs. O copie veche se restaureaza si se aduce la zi la deschidere. */
        const val VERSIUNE = 4
        @Volatile private var una: Baza? = null
        fun ia(c: Context): Baza = una ?: synchronized(this) { una ?: Baza(c.applicationContext).also { una = it } }
        /** Inlocuieste baza cu o copie, dupa ce verifica ea insasi ca e buna. Cea de acum e salvata intai. */
        fun restaureaza(c: Context, f: File): Boolean {
            val bun = try { SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
                d.version in 1..VERSIUNE && d.rawQuery("PRAGMA quick_check", null).use { it.moveToFirst() && it.getString(0) == "ok" } && d.rawQuery("SELECT count(*) FROM sqlite_master WHERE name IN ('trips','samples','dtc_history','radio_stations')", null).use { it.moveToFirst() && it.getInt(0) == 4 }
            } } catch (e: Exception) { false }
            if (!bun) return false
            synchronized(this) {
                ia(c).salveaza(); una!!.close(); una = null
                val p = c.getDatabasePath(NUME); File(p.path + "-wal").delete(); File(p.path + "-shm").delete()
                val t = File(p.path + ".nou"); f.copyTo(t, true)
                return t.renameTo(p)
            }
        }
    }
}

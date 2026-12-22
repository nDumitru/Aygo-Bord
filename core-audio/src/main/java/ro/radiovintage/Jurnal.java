package ro.radiovintage;

import android.content.Context;
import android.net.*;
import android.util.Log;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Jurnal de drum: cand, pe ce post si pe ce retea s-a intrerupt sunetul. Ramane pe tableta (nu se trimite nicaieri), fara locatie.
 * Se citeste prin cablu din Android/data/ro.radiovintage/files/jurnal.txt
 */
final class Jurnal {
    private static final long MAXIM = 400000;
    private static Context c;
    static volatile int semnal = -1; // 0..4, pus de serviciu

    static synchronized void pregateste(Context x) { c = x.getApplicationContext(); }

    static synchronized void scrie(String eveniment) {
        Log.i("RadioVintage", eveniment);
        File d = c == null ? null : c.getExternalFilesDir(null);
        if (d == null) return;
        File f = new File(d, "jurnal.txt");
        if (f.length() > MAXIM) { File v = new File(d, "jurnal-vechi.txt"); v.delete(); f.renameTo(v); }
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f, true), "UTF-8")) {
            w.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date()) + "\t" + retea() + "\t" + eveniment + "\n");
        } catch (IOException e) { Log.w("RadioVintage", "jurnal: " + e); }
    }
    private static String retea() {
        NetworkInfo n = ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetworkInfo();
        if (n == null || !n.isConnected()) return "fara retea";
        return n.getType() == ConnectivityManager.TYPE_WIFI ? "WIFI" : n.getSubtypeName() + " semnal " + semnal;
    }
}

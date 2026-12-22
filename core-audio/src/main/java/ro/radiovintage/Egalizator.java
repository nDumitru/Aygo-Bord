package ro.radiovintage;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.audiofx.Equalizer;

/**
 * Egalizatorul radioului: presetari si o curba personalizata. Alegerea se tine minte pentru fiecare post;
 * un post nou porneste cu ultima alegere. Daca tableta nu are egalizator, radioul merge mai departe fara el.
 */
public final class Egalizator {
    public static final int NORMAL = 0, VOCE = 1, BAS = 2, INALTE = 3, PERSONAL = 4;
    /** Curbele presetarilor, in milibeli, la 60, 230, 910, 3600 si 14000 Hz. */
    private static final int[] ANCORE = {60, 230, 910, 3600, 14000};
    private static final int[][] CURBE = {{0, 0, 0, 0, 0}, {-300, -100, 300, 400, 100}, {600, 400, 0, 0, 0}, {0, 0, 0, 300, 600}};

    static volatile Context app;
    private static Equalizer eq;
    private static int sesiune;
    private static String post = "";
    private static boolean lipsa;

    private Egalizator() { }
    public static void pregateste(Context c) { if (app == null) app = c.getApplicationContext(); }

    private static SharedPreferences prefs() { return app.getSharedPreferences("egalizator", 0); }

    static synchronized void ataseaza(int s, String url) {
        desprinde(sesiune);
        sesiune = s; post = url == null ? "" : url;
        if (app == null || lipsa) return;
        try { eq = new Equalizer(0, s); aplica(); eq.setEnabled(true); }
        catch (RuntimeException e) { eq = null; lipsa = true; android.util.Log.w("RadioVintage", "egalizator indisponibil: " + e); }
    }
    static synchronized void desprinde(int s) {
        if (eq != null && s == sesiune) { try { eq.release(); } catch (RuntimeException e) { } eq = null; }
    }

    /** Presetarea postului care canta acum (sau a ultimului ales). */
    public static synchronized int ales() {
        if (app == null) return NORMAL;
        SharedPreferences p = prefs();
        return p.getInt("post:" + post, p.getInt("ultim", NORMAL));
    }
    public static synchronized void alege(int preset) {
        if (app == null) return;
        prefs().edit().putInt("post:" + post, preset).putInt("ultim", preset).apply();
        aplica();
    }
    /** Frecventele benzilor (Hz); cu radioul oprit, cele 5 obisnuite. */
    public static synchronized int[] frecvente() {
        Equalizer e = eq; if (e == null) return ANCORE.clone(); // radioul oprit: benzile obisnuite, se aplica la pornire
        int[] f = new int[e.getNumberOfBands()];
        for (short i = 0; i < f.length; i++) f[i] = e.getCenterFreq(i) / 1000;
        return f;
    }
    public static synchronized int[] plaja() { Equalizer e = eq; if (e == null) return new int[]{-1200, 1200}; short[] r = e.getBandLevelRange(); return new int[]{r[0], r[1]}; }
    public static boolean disponibil() { return !lipsa; }
    /** Nivelurile curbei personale, in mB, cate unul pe banda. */
    public static synchronized int[] personal(int benzi) {
        int[] v = new int[benzi];
        if (app == null) return v;
        String[] a = prefs().getString("personal", "").split(",");
        for (int i = 0; i < benzi && i < a.length; i++) try { v[i] = Integer.parseInt(a[i].trim()); } catch (NumberFormatException e) { }
        return v;
    }
    public static synchronized void personal(int banda, int mB) {
        if (app == null) return;
        int n = eq != null ? eq.getNumberOfBands() : 5;
        int[] v = personal(n); if (banda < 0 || banda >= n) return; v[banda] = mB;
        StringBuilder b = new StringBuilder(); for (int i = 0; i < n; i++) { if (i > 0) b.append(','); b.append(v[i]); }
        prefs().edit().putString("personal", b.toString()).apply();
        if (ales() != PERSONAL) alege(PERSONAL); else aplica();
    }

    /** Nivelul presetarii la frecventa f: ancora cea mai apropiata pe scara logaritmica. */
    public static int nivel(int preset, int f) {
        int best = 0; double d = Double.MAX_VALUE;
        for (int i = 0; i < ANCORE.length; i++) { double x = Math.abs(Math.log((double) Math.max(f, 1) / ANCORE[i])); if (x < d) { d = x; best = i; } }
        return CURBE[preset][best];
    }
    private static void aplica() {
        Equalizer e = eq; if (e == null) return;
        try {
            int p = ales(); short n = e.getNumberOfBands(); short[] r = e.getBandLevelRange(); int[] pers = personal(n);
            for (short i = 0; i < n; i++) {
                int v = p == PERSONAL ? pers[i] : nivel(Math.min(p, CURBE.length - 1), e.getCenterFreq(i) / 1000);
                e.setBandLevel(i, (short) Math.max(r[0], Math.min(r[1], v)));
            }
        } catch (RuntimeException x) { android.util.Log.w("RadioVintage", "egalizator: " + x); }
    }
}

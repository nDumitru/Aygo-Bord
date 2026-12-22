package ro.radiovintage;
import android.content.*; import java.io.*; import java.text.Normalizer; import java.util.*;
/** Un post de radio si catalogul lor (din assets, fara internet). */
public final class Post {
    public String nume, url; String gen, usor, regiune = ""; int tara; int kbps, kbpsUsor; // usor = acelasi post, flux mai mic, pentru SIM
    int banda() { int k = usor == null ? kbps : kbpsUsor; return k <= 96 ? 0 : k <= 135 ? 1 : 2; }
    String viteza() { return usor == null ? "" + kbps : kbpsUsor + "–" + kbps; }

    // Posturi care n-au raspuns: sarite la ◄ ► timp de 12 ore sau pana canta din nou.
    private static Map<String, Long> morti;
    private static synchronized Map<String, Long> morti(Context c) {
        if (morti == null) {
            morti = new HashMap<>();
            for (String s : prefs(c).getStringSet("morti", Collections.<String>emptySet())) { int i = s.indexOf(' '); morti.put(s.substring(i + 1), Long.parseLong(s.substring(0, i))); }
        }
        return morti;
    }
    static synchronized boolean mort(Context c, Post p) { Long t = morti(c).get(p.url); return t != null && t > System.currentTimeMillis(); } // se tine minte pana cand
    static synchronized void marcheaza(Context c, Post p, boolean mort, int ore) {
        if (mort) morti(c).put(p.url, System.currentTimeMillis() + ore * 3600000L); else if (morti(c).remove(p.url) == null) return;
        Set<String> s = new HashSet<>();
        for (Map.Entry<String, Long> e : morti(c).entrySet()) s.add(e.getValue() + " " + e.getKey());
        prefs(c).edit().putStringSet("morti", s).apply();
    }
    /** Urmatorul post care raspunde, in sensul d. */
    static int urmatorul(Context c, List<Post> l, int i, int d) {
        int n = l.size();
        for (int k = 1; k <= n; k++) { int j = ((i + d * k) % n + n) % n; if (!mort(c, l.get(j))) return j; }
        return ((i + d) % n + n) % n;
    }
    /** Posturile adaugate de utilizator, ca perechi nume, adresa. */
    static java.util.concurrent.Callable<List<String[]>> proprii;
    static final String ALE_MELE = "Posturile mele";
    static synchronized void reincarca() { toate = null; }
    private static volatile List<Post> toate;
    /** Lista e deja in memorie (fara sa astepte dupa incarcare). */
    static boolean gata() { return toate != null; }
    private static final java.util.regex.Pattern SEMNE = java.util.regex.Pattern.compile("\\p{M}");
    static String simplu(String s) {
        s = s.toLowerCase(Locale.ROOT);
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 127) return SEMNE.matcher(Normalizer.normalize(s, Normalizer.Form.NFD)).replaceAll("");
        return s;
    }
    private String cauta;
    /** Numele fara diacritice; se calculeaza abia la prima cautare, ca pornirea sa fie rapida. */
    String cauta() { if (cauta == null) cauta = simplu(nume); return cauta; }
    Post() { }
    Post(String nume, int kbps, String url, String gen) { this.nume = nume; this.kbps = kbps; this.url = url; this.gen = "," + gen + ","; }

    /** Lista actualizata pe tableta; la o versiune noua a aplicatiei se porneste iar de la lista din ea. */
    private static File fisier(Context c) {
        int v = 0;
        try { v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (android.content.pm.PackageManager.NameNotFoundException e) { }
        return new File(c.getFilesDir(), "posturi-" + v + ".tsv");
    }
    static synchronized List<Post> toate(Context c) {
        if (toate == null) {
            File f = fisier(c);
            if (!f.getName().equals(prefs(c).getString("lista", ""))) { // versiune noua: lista si marcajele vechi nu mai conteaza
                prefs(c).edit().putString("lista", f.getName()).remove("morti").apply();
                File[] vechi = c.getFilesDir().listFiles();
                if (vechi != null) for (File x : vechi) if (x.getName().startsWith("posturi-") && !x.getName().equals(f.getName())) x.delete();
            }
            try { toate = citeste(f.exists() ? new FileInputStream(f) : c.getAssets().open("posturi.tsv")); } catch (IOException | RuntimeException e) { toate = null; }
            if (toate == null || toate.size() < 100) try { toate = citeste(c.getAssets().open("posturi.tsv")); } catch (IOException e) { throw new RuntimeException(e); }
            if (proprii != null) try {
                Set<String> u = new HashSet<>();
                for (Post p : toate) u.add(p.url);
                for (String[] x : proprii.call()) if (u.add(x[1])) toate.add(new Post(x[0], 96, x[1], ALE_MELE));
            } catch (Exception e) { android.util.Log.w("RadioVintage", "posturi proprii: " + e); }
        }
        return toate;
    }
    private static List<Post> citeste(InputStream in) throws IOException {
        List<Post> l = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            for (String s; (s = r.readLine()) != null; ) {
                String[] a = s.split("\t", -1);
                if (a.length < 4) continue;
                Post p = new Post(a[0], Integer.parseInt(a[1]), a[3], a.length > 4 ? a[4] : "Diverse");
                if (a.length > 6 && !a[6].isEmpty()) { p.kbpsUsor = Integer.parseInt(a[5]); p.usor = a[6]; }
                if (a.length > 8) { p.tara = Math.min(TARI.length - 1, Integer.parseInt(a[7])); p.regiune = a[8]; }
                l.add(p);
            }
        }
        return l;
    }
    static synchronized void salveaza(Context c, List<Post> l) throws IOException {
        File f = fisier(c), t = new File(f.getPath() + ".tmp");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(t), "UTF-8")) {
            for (Post p : l) if (!p.gen.contains(ALE_MELE)) w.write(p.nume.replace('\t', ' ') + "\t" + p.kbps + "\t-\t" + p.url + "\t" + p.gen.substring(1, p.gen.length() - 1) + "\t" + p.kbpsUsor + "\t" + (p.usor == null ? "" : p.usor) + "\t" + p.tara + "\t" + p.regiune + "\n");
        }
        if (!t.renameTo(f)) throw new IOException("redenumire");
        toate = l;
    }
    /** Postul primeste adresa noua; favoritele si tastele salvate raman valabile. */
    static synchronized void mutaAdresa(Context c, Post p, String url, int kbps) {
        SharedPreferences.Editor e = prefs(c).edit();
        Set<String> f = favorite(c);
        if (f.remove(p.url)) { f.add(url); e.putStringSet("fav", f); }
        for (String k : new String[]{"ultim", "preset0", "preset1", "preset2", "preset3", "preset4", "preset5"}) if (p.url.equals(prefs(c).getString(k, null))) e.putString(k, url);
        e.apply();
        marcheaza(c, p, false, 0);
        p.url = url; p.kbps = kbps; p.usor = null;
    }
    static final String[] TARI = {"România", "SUA", "UK"}, COD = {"RO", "US", "GB"};
    static int tara(Context c) { return prefs(c).getInt("tara", 0); }
    String loc() { return tara == 0 ? regiune : regiune.isEmpty() ? TARI[tara] : regiune + ", " + TARI[tara]; }
    static final String[] GENURI = {ALE_MELE, "Hituri", "Country", "Dance", "Rock", "Manele", "Populară", "Folk", "Retro", "Romantic", "Chill", "Hip-Hop", "Jazz și Blues",
        "Clasică", "Știri și Talk", "Sport", "Religios", "Copii", "Crăciun", "Latino și Țări", "Maghiare", "Regionale", "Diverse"};
    static final int FAVORITE = 3, GEN = 4; // benzile 0..2 sunt dupa viteza
    static String genAles(Context c) { return prefs(c).getString("gen", GENURI[0]); }
    static final String FARA_REGIUNE = "Fără regiune";
    /** Posturile unui gen sau ale unei regiuni dintr-o tara, cele usoare (bune pe 2G) primele. */
    static List<Post> din(Context c, int tara, String x, boolean eRegiune) {
        List<Post> l = new ArrayList<>();
        String r = x.equals(FARA_REGIUNE) ? "" : x;
        for (int b = 0; b < 3; b++) for (Post p : toate(c)) if (p.tara == tara && p.banda() == b && (eRegiune ? p.regiune.equals(r) : p.gen.contains("," + x + ","))) l.add(p);
        return l;
    }
    /** Genurile sau regiunile unei tari, cu numarul de posturi. */
    static Map<String, Integer> categorii(Context c, int tara, boolean regiuni) {
        Map<String, Integer> m = regiuni ? new TreeMap<String, Integer>(java.text.Collator.getInstance(new Locale("ro"))) : new LinkedHashMap<String, Integer>(), o = new LinkedHashMap<>();
        if (!regiuni) for (String g : GENURI) m.put(g, 0);
        int fara = 0;
        for (Post p : toate(c)) {
            if (p.tara != tara) continue;
            if (regiuni && p.regiune.isEmpty()) fara++;
            else for (String k : regiuni ? new String[]{p.regiune} : p.gen.substring(1, p.gen.length() - 1).split(",")) { Integer n = m.get(k); if (n != null || regiuni) m.put(k, n == null ? 1 : n + 1); }
        }
        if (fara > 0) o.put(FARA_REGIUNE, fara);
        for (Map.Entry<String, Integer> e : m.entrySet()) if (e.getValue() > 0) o.put(e.getKey(), e.getValue());
        return o;
    }
    /** Posturile prin care se trece cu ◄ ► pe banda aleasa, in tara aleasa. Favoritele sunt din toate tarile. */
    static List<Post> lista(Context c, int banda) {
        int t = tara(c);
        if (banda == GEN) return din(c, t, genAles(c), prefs(c).getBoolean("eRegiune", false));
        Set<String> f = favorite(c);
        List<Post> l = new ArrayList<>();
        for (Post p : toate(c)) if (banda == FAVORITE ? f.contains(p.url) : p.tara == t && p.banda() == banda) l.add(p);
        return l;
    }
    static Post dupaUrl(Context c, String u) { for (Post p : toate(c)) if (p.url.equals(u) || u != null && u.equals(p.usor)) return p; return null; }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("radio", 0); }
    static Set<String> favorite(Context c) { return new LinkedHashSet<>(prefs(c).getStringSet("fav", Collections.<String>emptySet())); }
    static boolean comutaFavorit(Context c, Post p) {
        Set<String> f = favorite(c); boolean adaugat = f.add(p.url); if (!adaugat) f.remove(p.url);
        prefs(c).edit().putStringSet("fav", f).apply(); return adaugat;
    }
}

package ro.radiovintage;

import android.content.Context;
import android.net.*;
import android.os.*;
import android.util.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/** Verifica toate posturile si aduce posturi noi din baza publica radio-browser.info. Doar la cerere si doar pe Wi-Fi. */
final class Actualizare {
    interface Ecran { void progres(int facute, int total); void gata(String mesaj); }
    private static final String CERERE = ".api.radio-browser.info/json/stations/search?hidebroken=true&order=clickcount&reverse=true&countrycode=";
    private static final int FIRE = 10, ZILE_MORT = 7;
    private static final class Nou { String nume, url, gen; int kbps; Post inlocuieste; boolean bun; String regiune = ""; }

    private final Context c;
    private final Ecran ecran;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final int tara;
    private volatile boolean oprit;
    private ExecutorService lucru;

    Actualizare(Context c, Ecran e) { this.c = c.getApplicationContext(); ecran = e; tara = Post.tara(c); Certificate.pregateste(this.c); }

    static boolean wifi(Context c) {
        NetworkInfo n = ((ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE)).getActiveNetworkInfo();
        return n != null && n.isConnected() && n.getType() == ConnectivityManager.TYPE_WIFI;
    }
    void porneste() { new Thread(this::ruleaza, "actualizare").start(); }
    void opreste() { oprit = true; ExecutorService l = lucru; if (l != null) l.shutdownNow(); }

    private void ruleaza() {
        final List<Post> vechi = new ArrayList<>();
        for (Post p : Post.toate(c)) if (p.tara == tara) vechi.add(p);
        final Set<Post> merg = Collections.newSetFromMap(new ConcurrentHashMap<Post, Boolean>());
        List<Nou> gasite = Collections.emptyList();
        String mesaj;
        try {
            if (!verifica(vechi, merg)) return;
            if (merg.size() < vechi.size() * 6 / 10) { // nu dam vina pe posturi cand internetul e slab
                termina("Internetul e prea slab: au răspuns doar " + merg.size() + " din " + vechi.size() + ". Nu am schimbat nimic.");
                return;
            }
            String extra = "";
            try { gasite = cauta(vechi, merg); verificaNoi(gasite); } catch (IOException e) { Log.w("RadioVintage", "lista noua: " + e); extra = "\n\nPosturile noi nu s-au putut căuta acum."; }
            if (oprit) return;
            if (!wifi(c)) { termina("S-a pierdut legătura Wi-Fi. Nu am schimbat nimic."); return; }
            final List<Nou> noi = gasite;
            final String coada = extra;
            ui.post(() -> { if (!oprit) ecran.gata(aplica(vechi, merg, noi) + coada); });
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
    private void termina(final String m) { ui.post(() -> { if (!oprit) ecran.gata(m); }); }

    private boolean verifica(final List<Post> l, final Set<Post> merg) throws InterruptedException {
        final AtomicInteger n = new AtomicInteger();
        lucru = Executors.newFixedThreadPool(FIRE);
        List<String> u = new ArrayList<>();
        for (Post p : l) u.add(p.url);
        for (final List<Integer> grup : peServere(u)) lucru.execute(() -> { for (int i : grup) {
            final Post p = l.get(i);
            if (oprit) return;
            boolean bun = Motor.proba(p.url) > 0 || p.usor != null && Motor.proba(p.usor) > 0;
            if (!bun && !oprit) { SystemClock.sleep(3000); bun = Motor.proba(p.url) > 0; } // poate a fost doar o clipa fara semnal
            if (bun) merg.add(p);
            final int k = n.incrementAndGet();
            if (k % 5 == 0) ui.post(() -> { if (!oprit) ecran.progres(k, l.size()); });
        } });
        return asteapta();
    }
    /** Posturile aceluiasi furnizor se iau pe rand: unele servere refuza mai multe conexiuni deodata si ar parea picate. */
    private static List<List<Integer>> peServere(List<String> adrese) {
        Map<String, List<Integer>> m = new HashMap<>();
        for (int i = 0; i < adrese.size(); i++) {
            String h = Uri.parse(adrese.get(i)).getHost();
            String[] a = String.valueOf(h).split("\\.");
            String k = a.length < 2 ? "" + h : h.matches("[0-9.]+") ? h : a[a.length - 2] + "." + a[a.length - 1];
            if (!m.containsKey(k)) m.put(k, new ArrayList<Integer>());
            m.get(k).add(i);
        }
        List<List<Integer>> g = new ArrayList<>();
        for (List<Integer> x : m.values()) {
            int parti = x.size() > 40 ? 3 : 1; // furnizorii mari suporta cateva deodata
            for (int p = 0; p < parti; p++) g.add(x.subList(x.size() * p / parti, x.size() * (p + 1) / parti));
        }
        Collections.sort(g, (a, b) -> b.size() - a.size()); // cele lungi primele
        return g;
    }
    private void verificaNoi(final List<Nou> l) throws InterruptedException {
        lucru = Executors.newFixedThreadPool(FIRE);
        List<String> u = new ArrayList<>();
        for (Nou x : l) u.add(x.url);
        for (final List<Integer> grup : peServere(u)) lucru.execute(() -> { for (int i : grup) {
            Nou x = l.get(i);
            int k = oprit ? 0 : Motor.proba(x.url);
            if (k <= 0) continue;
            if (x.kbps < 16 || x.kbps > 330) x.kbps = k;
            x.bun = true;
        } });
        asteapta();
    }
    private boolean asteapta() throws InterruptedException {
        lucru.shutdown();
        while (!lucru.awaitTermination(2, TimeUnit.SECONDS)) if (!oprit && !wifi(c)) { termina("S-a pierdut legătura Wi-Fi. Nu am schimbat nimic."); opreste(); }
        return !oprit;
    }

    private static String cheie(String nume) { return Post.simplu(nume).replaceAll("[^\\p{L}\\p{N}]", ""); }
    private static String adresa(String u) { int i = u.indexOf("://"), j = u.indexOf('#'); return u.substring(i < 0 ? 0 : i + 3, j < 0 ? u.length() : j); }

    private List<Nou> cauta(List<Post> vechi, Set<Post> merg) throws IOException {
        Set<String> adrese = new HashSet<>();
        Map<String, Post> nume = new HashMap<>();
        for (Post p : Post.toate(c)) { adrese.add(adresa(p.url)); if (p.usor != null) adrese.add(adresa(p.usor)); if (p.tara == tara) nume.put(cheie(p.nume), p); }
        try (BufferedReader r = text(c, "ignorate.txt")) { for (String s; (s = r.readLine()) != null; ) adrese.add(s); }
        Map<String, Pattern> genuri = new LinkedHashMap<>();
        try (BufferedReader r = text(c, "genuri.txt")) { for (String s; (s = r.readLine()) != null; ) { int i = s.indexOf('\t'); if (i > 0) genuri.put(s.substring(0, i), Pattern.compile(s.substring(i + 1))); } }
        List<Nou> l = new ArrayList<>();
        IOException esec = null;
        for (String srv : new String[]{"de1", "de2", "fi1", "all"}) {
            try (JsonReader j = new JsonReader(new InputStreamReader(deschide("https://" + srv + CERERE + Post.COD[tara] + "&limit=" + (tara == 0 ? 3000 : 700)), "UTF-8"))) {
                l.clear();
                Set<Post> inlocuite = new HashSet<>();
                j.beginArray();
                while (j.hasNext()) {
                    Nou x = new Nou();
                    String tags = "", codec = "";
                    int hls = 0;
                    j.beginObject();
                    while (j.hasNext()) {
                        String k = j.nextName();
                        if (j.peek() == JsonToken.NULL) j.nextNull();
                        else if (k.equals("name")) x.nume = j.nextString().replaceAll("[\\s]+", " ").trim();
                        else if (k.equals("url_resolved")) x.url = j.nextString().trim();
                        else if (k.equals("tags")) tags = Post.simplu(j.nextString());
                        else if (k.equals("state")) x.regiune = regiune(j.nextString().trim());
                        else if (k.equals("codec")) codec = j.nextString();
                        else if (k.equals("bitrate")) x.kbps = j.nextInt();
                        else if (k.equals("hls")) hls = j.nextInt();
                        else j.skipValue();
                    }
                    j.endObject();
                    if (hls != 0 || x.nume == null || x.url == null || !x.url.startsWith("http") || !(codec.startsWith("AAC") || codec.equals("MP3"))) continue;
                    if (x.nume.length() > 45) x.nume = x.nume.substring(0, 45).trim();
                    String k = cheie(x.nume);
                    if (k.isEmpty() || k.contains("offline")) continue;
                    Post p = nume.get(k);
                    if (p != null && (merg.contains(p) || !inlocuite.add(p))) continue;
                    if (!adrese.add(adresa(x.url))) continue;
                    if (p == null) nume.put(k, null);
                    x.inlocuieste = p;
                    x.gen = gen(genuri, Post.simplu(x.nume), tags);
                    l.add(x);
                }
                return l;
            } catch (IOException | IllegalStateException | NumberFormatException e) { esec = new IOException(srv + ": " + e); }
        }
        throw esec;
    }
    private String regiune(String s) {
        if (tara != 2) return s.replace('\t', ' ');
        for (String x : new String[]{"Scotland", "Wales", "Northern Ireland", "London"}) if (s.contains(x)) return x;
        return s.isEmpty() ? "" : "England";
    }
    private String gen(Map<String, Pattern> g, String nume, String tags) {
        StringBuilder s = new StringBuilder();
        for (Map.Entry<String, Pattern> e : g.entrySet()) {
            if (tara != 0 && Arrays.asList("Maghiare", "Regionale", "Populară", "Manele").contains(e.getKey())) continue;
            boolean da = e.getValue().matcher(nume).find();
            for (String t : tags.split(",")) da = da || e.getValue().matcher(t.trim()).find();
            if (da) s.append(s.length() > 0 ? "," : "").append(e.getKey());
        }
        return s.length() == 0 ? "Diverse" : s.toString();
    }
    private static InputStream deschide(String u) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(u).openConnection();
        h.setConnectTimeout(10000);
        h.setReadTimeout(15000);
        h.setRequestProperty("User-Agent", "RadioVintage/1.0");
        if (h.getResponseCode() != 200) throw new IOException("HTTP " + h.getResponseCode());
        return new BufferedInputStream(h.getInputStream());
    }
    static BufferedReader text(Context c, String f) throws IOException { return new BufferedReader(new InputStreamReader(c.getAssets().open(f), "UTF-8")); }

    /** Pe firul ecranului: schimba lista o singura data, la sfarsit. */
    private String aplica(List<Post> vechi, Set<Post> merg, List<Nou> noi) {
        List<Post> l = new ArrayList<>(Post.toate(c));
        int reparate = 0, adaugate = 0;
        for (Nou x : noi) {
            if (!x.bun) continue;
            if (x.inlocuieste != null) { Post.mutaAdresa(c, x.inlocuieste, x.url, x.kbps); merg.add(x.inlocuieste); reparate++; }
            else { Post p = new Post(x.nume, x.kbps, x.url, x.gen); p.tara = tara; p.regiune = x.regiune; l.add(p); adaugate++; }
        }
        for (Post p : vechi) Post.marcheaza(c, p, !merg.contains(p), ZILE_MORT * 24);
        try { Post.salveaza(c, l); } catch (IOException e) { return "Nu am putut salva lista: " + e.getMessage(); }
        Log.i("RadioVintage", "actualizat: " + merg.size() + " merg din " + vechi.size() + ", noi " + adaugate + ", reparate " + reparate);
        return Post.TARI[tara] + ": " + merg.size() + " posturi merg.\n" + (vechi.size() - merg.size()) + " nu răspund; ◄ ► le sar.\n" + adaugate + " posturi noi.\n" + reparate + " reparate cu adresa nouă.";
    }
}

package ro.radiovintage;
import android.media.*; import java.io.*; import java.net.*; import java.nio.*; import java.util.*;
import javax.net.ssl.HttpsURLConnection;
/** Motor de flux: un fir descarca si taie cadre AAC/MP3 intr-o rezerva, altul decodeaza.
 *  La caderea legaturii se reconecteaza cat timp canta din rezerva. */
final class Motor {
    static final int TINTA_WIFI = 25000, TINTA_SIM = 45000, MAX_MS = 90000;
    static final class Cadru { byte[] d; int ms1000; int cheie; } // cheie: mp3?, sr, canale, profil
    private final ArrayDeque<Cadru> rezerva = new ArrayDeque<>();
    private long rezervaUs; private volatile boolean viu = true; private volatile Closeable legatura;
    private final Post post; private Thread retea, sunet;
    volatile String stare = "Se conectează…", titlu = ""; volatile float vu, volum = 1; volatile boolean canta;
    volatile long octeti; volatile int intreruperi, kbps;
    Nivel nivel = new Nivel(false, Float.NaN);
    volatile boolean mort; // postul nu raspunde, desi internetul merge
    private volatile boolean mobil, areCadre, trezit; private final Object pauza = new Object();
    /** Cat se aduna inainte de sunet: putin pe Wi-Fi, mai mult pe date mobile; dupa fiecare pauza creste. */
    private static final int[] PRAG_MS = {3000, 8000, 15000, 25000, 35000};
    private int treapta;
    Motor(Post post, boolean mobil) { this(post, mobil, false); }
    /** lent = retea 2G: jurnalul din masina arata ca un post de 128 kbit/s sta stabil abia de la ~25 s de rezerva, iar unul de 48 merge de la 8 s. */
    Motor(Post post, boolean mobil, boolean lent) {
        this.post = post; this.mobil = mobil; kbps = mobil && post.usor != null ? post.kbpsUsor : post.kbps;
        treapta = !mobil ? 0 : !lent ? 1 : kbps > 96 ? 3 : kbps > 64 ? 2 : 1;
    }
    /** Cat creste rezerva in timpul redarii; pe SIM acopera goluri de semnal ca cel de 29 s din jurnal. */
    private int tinta() { return mobil ? TINTA_SIM : TINTA_WIFI; }
    /** Reteaua s-a schimbat: reincearca imediat; la trecerea SIM <-> Wi-Fi ia fluxul potrivit, cat timp canta rezerva. */
    void reteaNoua(boolean m) {
        boolean alta = m != mobil; mobil = m;
        synchronized (pauza) { trezit = true; pauza.notifyAll(); }
        final Closeable l = legatura;
        if (alta && l != null) new Thread(() -> { try { l.close(); } catch (Exception e) { } }).start();
    }
    void porneste() {
        retea = new Thread(this::descarca, "retea"); sunet = new Thread(this::reda, "sunet");
        sunet.setPriority(Thread.MAX_PRIORITY); retea.start(); sunet.start();
    }
    void opreste() {
        viu = false; canta = false; vu = 0; final Closeable l = legatura; retea.interrupt(); sunet.interrupt();
        new Thread(() -> { try { if (l != null) l.close(); } catch (Exception e) { } }).start();
        synchronized (rezerva) { rezerva.notifyAll(); }
    }
    int rezervaSec() { synchronized (rezerva) { return (int) (rezervaUs / 1000000); } }

    // ---------- retea ----------
    private void descarca() {
        int esec = 0, vina = 0; // vina = esecuri cu reteaua pornita; fara retea nu se schimba varianta
        while (viu) {
            boolean faraRetea = false;
            long inainte = octeti;
            boolean usor = post.usor != null && mobil == (vina % 4 < 2); // daca varianta potrivita cade de doua ori, o incearca pe cealalta
            kbps = usor ? post.kbpsUsor : post.kbps;
            try { citeste(usor ? post.usor : post.url, 0); } catch (Throwable t) { faraRetea = t instanceof UnknownHostException || t instanceof SocketException; if (viu) Jurnal.scrie("legatura cazuta, rezerva " + rezervaSec() + " s: " + t); }
            finally { try { if (legatura != null) legatura.close(); } catch (Exception e) { } legatura = null; }
            if (!viu) return;
            esec = areCadre && octeti - inainte > 30000 ? 0 : esec + 1;
            vina = esec == 0 ? 0 : faraRetea ? vina : vina + 1;
            if (!areCadre && esec >= 3 && internetul()) { mort = true; Jurnal.scrie("post indisponibil: " + post.nume); stare = "Post indisponibil · apasă ►"; viu = false; synchronized (rezerva) { rezerva.notifyAll(); } return; }
            if (!canta) stare = "Fără semnal, reîncerc…";
            synchronized (pauza) {
                try { if (!trezit) pauza.wait(new int[]{300, 1500, 4000, 8000, 15000, 30000}[Math.min(esec, 5)]); } catch (InterruptedException e) { return; }
                trezit = false;
            }
        }
    }
    /** Verifica doua servere mari de radio, ca sa nu dea vina pe post cand lipseste semnalul. */
    private boolean internetul() {
        for (String h : new String[]{"live.kissfm.ro:443", "astreaming.edi.ro:8443"})
            try (Socket s = new Socket()) { s.connect(new InetSocketAddress(h.split(":")[0], Integer.parseInt(h.split(":")[1])), 8000); return true; } catch (Exception e) { }
        return false;
    }
    /** Proba scurta, cu acelasi cod ca la redare: kbit/s daca fluxul da sunet, altfel 0. */
    static int proba(String u) {
        Motor m = new Motor(new Post("", 0, u, ""), false);
        m.proba = true;
        try { m.citeste(u, 0); } catch (Exception e) { android.util.Log.i("RadioVintage", "nu raspunde " + u + ": " + e); } finally { try { if (m.legatura != null) m.legatura.close(); } catch (Exception e) { } }
        long oct = 0;
        for (Cadru c : m.rezerva) oct += c.d.length;
        return m.rezervaUs == 0 ? 0 : (int) Math.max(1, (oct * 8000 + m.rezervaUs / 2) / m.rezervaUs);
    }
    private boolean proba;
    private void citeste(String u, int salt) throws Exception {
        if (salt > 5) throw new IOException("prea multe redirectionari");
        if (u.contains(".m3u8")) { hls(u); return; }
        InputStream in; int meta = 0; URL a = new URL(u);
        if (a.getProtocol().equals("https")) {
            final HttpsURLConnection c = (HttpsURLConnection) a.openConnection();
            c.setConnectTimeout(15000); c.setReadTimeout(10000); c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Icy-MetaData", "1"); c.setRequestProperty("User-Agent", "RadioVintage/1.0"); c.setRequestProperty("Accept-Encoding", "identity");
            Certificate.aplica(c); legatura = c::disconnect; int cod = c.getResponseCode();
            if (cod / 100 == 3) { String l = c.getHeaderField("Location"); c.disconnect(); citeste(new URL(a, l).toString(), salt + 1); return; }
            if (cod != 200) throw new IOException("HTTP " + cod);
            meta = c.getHeaderFieldInt("icy-metaint", 0); in = new BufferedInputStream(c.getInputStream(), 4096);
        } else { // client propriu: accepta si serverele vechi "ICY 200 OK"
            Socket s = new Socket(); legatura = s;
            s.connect(new InetSocketAddress(a.getHost(), a.getPort() < 0 ? 80 : a.getPort()), 15000); s.setSoTimeout(10000);
            String cale = a.getFile().isEmpty() ? "/" : a.getFile();
            s.getOutputStream().write(("GET " + cale + " HTTP/1.0\r\nHost: " + a.getHost() + (a.getPort() < 0 ? "" : ":" + a.getPort()) + "\r\nUser-Agent: RadioVintage/1.0\r\nIcy-MetaData: 1\r\nConnection: close\r\n\r\n").getBytes("ISO-8859-1"));
            in = new BufferedInputStream(s.getInputStream(), 4096); String prima = linie(in), loc = null;
            for (String h; !(h = linie(in)).isEmpty(); ) {
                String m = h.toLowerCase(Locale.ROOT); int p = h.indexOf(':'); if (p < 0) continue; String v = h.substring(p + 1).trim();
                if (m.startsWith("location:")) loc = v; else if (m.startsWith("icy-metaint:")) meta = Integer.parseInt(v);
            }
            if (prima.contains(" 30") && loc != null) { s.close(); citeste(new URL(a, loc).toString(), salt + 1); return; }
            if (!prima.contains(" 200")) throw new IOException(prima);
        }
        long start = octeti; Taietor t = new Taietor(); byte[] b = new byte[2048]; int pana = meta;
        while (viu) {
            int vrea = meta > 0 ? Math.min(b.length, pana) : b.length; int n = in.read(b, 0, vrea);
            if (n < 0) throw new EOFException("flux inchis"); octeti += n; t.adauga(b, n); if (!areCadre && octeti - start > 150000) throw new IOException("nu e sunet AAC/MP3");
            if (proba && rezervaUs > 400000) return;
            if (meta > 0 && (pana -= n) == 0) {
                int k = in.read() * 16; if (k < 0) throw new EOFException();
                if (k > 0) { byte[] m = new byte[k]; for (int i = 0; i < k; ) { int r = in.read(m, i, k - i); if (r < 0) throw new EOFException(); i += r; } octeti += k; titlu(m); }
                pana = meta;
            }
            synchronized (rezerva) { while (viu && rezervaUs > MAX_MS * 1000L) rezerva.wait(1000); }
        }
    }
    // ---------- HLS (BBC): fluxul vine in bucati de cateva secunde, anuntate intr-o lista ----------
    private long ultimaBucata = -1; // ramane si dupa reconectare: bucatile pierdute se recupereaza
    private void hls(String u) throws Exception {
        Taietor t = new Taietor(); boolean mobilLaInceput = mobil; long start = octeti;
        while (viu && mobil == mobilLaInceput) {
            String[] l = new String(aduce(u), "UTF-8").split("\\r?\\n"); String varianta = null; long nr = 0; int durata = 6; List<String> buc = new ArrayList<>();
            for (int i = 0; i < l.length; i++) {
                String x = l[i].trim();
                if (x.startsWith("#EXT-X-STREAM-INF")) { for (int k = i + 1; k < l.length && varianta == null; k++) if (!l[k].trim().isEmpty() && !l[k].startsWith("#")) varianta = l[k].trim(); }
                else if (x.startsWith("#EXT-X-MEDIA-SEQUENCE:")) nr = Long.parseLong(x.substring(22).trim());
                else if (x.startsWith("#EXT-X-TARGETDURATION:")) durata = Integer.parseInt(x.substring(22).trim());
                else if (x.startsWith("#EXT-X-KEY") && !x.contains("METHOD=NONE")) throw new IOException("flux protejat");
                else if (!x.isEmpty() && !x.startsWith("#")) buc.add(x);
            }
            if (varianta != null) { u = new URL(new URL(u), varianta).toString(); continue; }
            if (buc.isEmpty()) throw new IOException("lista HLS goala");
            if (ultimaBucata >= nr + buc.size()) ultimaBucata = -1; // numerotarea a luat-o de la capat
            boolean nou = false;
            for (int i = 0; i < buc.size() && viu && mobil == mobilLaInceput; i++) {
                if (nr + i <= ultimaBucata) continue;
                byte[] b = aduce(new URL(new URL(u), buc.get(i)).toString()); ultimaBucata = nr + i; nou = true;
                if (b.length > 188 && b[0] == 0x47 && b[188] == 0x47) desfaTs(b, t); else t.adauga(b, b.length);
                if (proba && rezervaUs > 400000) return;
                if (!areCadre && octeti - start > 400000) throw new IOException("nu e sunet AAC/MP3");
                synchronized (rezerva) { while (viu && rezervaUs > MAX_MS * 1000L) rezerva.wait(1000); }
            }
            if (viu && mobil == mobilLaInceput) synchronized (pauza) { if (!trezit) pauza.wait(nou ? durata * 600L : 1500); trezit = false; }
        }
    }
    private byte[] aduce(String u) throws IOException {
        final HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        if (c instanceof HttpsURLConnection) Certificate.aplica((HttpsURLConnection) c);
        c.setConnectTimeout(12000); c.setReadTimeout(10000); c.setRequestProperty("User-Agent", "RadioVintage/1.0"); legatura = c::disconnect;
        int cod = c.getResponseCode(); if (cod != 200) throw new IOException("HTTP " + cod);
        ByteArrayOutputStream o = new ByteArrayOutputStream(48000); byte[] b = new byte[4096];
        try (InputStream in = c.getInputStream()) { for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); octeti += n; if (o.size() > 4000000) throw new IOException("bucata prea mare"); } }
        legatura = null; return o.toByteArray();
    }
    /** Scoate sunetul dintr-o bucata MPEG-TS. */
    private static void desfaTs(byte[] b, Taietor t) {
        int audio = -1;
        for (int p = 0; p + 188 <= b.length && b[p] == 0x47; p += 188) {
            int pid = (b[p + 1] & 31) << 8 | b[p + 2] & 255, af = b[p + 3] >> 4 & 3, i = p + 4, sf = p + 188; if ((af & 1) == 0) continue; if (af == 3) i += 1 + (b[i] & 255);
            if ((b[p + 1] & 0x40) != 0 && i + 9 < sf && b[i] == 0 && b[i + 1] == 0 && b[i + 2] == 1) { if ((b[i + 3] & 0xE0) == 0xC0) { audio = pid; i += 9 + (b[i + 8] & 255); } else if (pid == audio) audio = -1; }
            else if ((b[p + 1] & 0x40) != 0) continue;
            if (pid == audio && i < sf) t.adauga(Arrays.copyOfRange(b, i, sf), sf - i);
        }
    }
    private static String linie(InputStream in) throws IOException {
        StringBuilder s = new StringBuilder(); for (int c; (c = in.read()) != '\n'; ) { if (c < 0 || s.length() > 4000) throw new IOException("antet invalid"); if (c != '\r') s.append((char) c); } return s.toString();
    }
    private void titlu(byte[] m) throws Exception {
        String s = new String(m, "UTF-8"); if (s.indexOf('\uFFFD') >= 0) s = new String(m, "ISO-8859-2");
        int i = s.indexOf("StreamTitle='"); if (i < 0) return; int j = s.indexOf("';", i); if (j > 0) titlu = s.substring(i + 13, j).trim();
    }

    private static final int[] SR = {96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000};
    private static final int[] K1 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320}, K2 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
    private final class Taietor {
        byte[] b = new byte[16384]; int n; int l, us, cheie, antet;
        boolean cadru(int p) {
            if ((b[p] & 255) != 255) return false; int x = b[p + 1] & 255, y = b[p + 2] & 255, z = b[p + 3] & 255;
            if ((x & 0xF6) == 0xF0) {
                int s = (y >> 2) & 15; if (s > 11) return false; int ch = ((y & 1) << 2) | (z >> 6);
                l = ((z & 3) << 11) | ((b[p + 4] & 255) << 3) | ((b[p + 5] & 255) >> 5); antet = (x & 1) == 1 ? 7 : 9;
                us = (int) (1024000000L / SR[s]); cheie = 1 << 16 | ((y >> 6) + 1) << 12 | s << 4 | ch; return l > antet && ch > 0 && ch < 3;
            }
            if ((x & 0xE6) == 0xE2) {
                int v = (x >> 3) & 3, k = y >> 4, s = (y >> 2) & 3; if (v == 1 || k == 0 || k == 15 || s == 3) return false;
                int r = new int[]{44100, 48000, 32000}[s] / (v == 3 ? 1 : v == 2 ? 2 : 4); l = (v == 3 ? 144 : 72) * (v == 3 ? K1 : K2)[k] * 1000 / r + ((y >> 1) & 1);
                antet = 0; us = (int) ((v == 3 ? 1152000000L : 576000000L) / r); cheie = 2 << 16 | (r / 25) << 2 | ((z >> 6) == 3 ? 1 : 2); return true;
            }
            return false;
        }
        void adauga(byte[] s, int k) {
            if (n + k > b.length) b = Arrays.copyOf(b, Math.max(b.length * 2, n + k)); System.arraycopy(s, 0, b, n, k); n += k; int p = 0;
            while (p + 8 < n) {
                if (!cadru(p)) { p++; continue; }
                int L = l, U = us, C = cheie, A = antet; if (p + L + 6 >= n) break;
                if (!cadru(p + L) || cheie != C) { p++; continue; }
                Cadru c = new Cadru(); c.d = Arrays.copyOfRange(b, p + A, p + L); c.ms1000 = U; c.cheie = C; p += L;
                areCadre = true; synchronized (rezerva) { rezerva.add(c); rezervaUs += U; rezerva.notifyAll(); }
            }
            System.arraycopy(b, p, b, 0, n - p); n -= p;
        }
    }

    // ---------- sunet ----------
    private void reda() {
        MediaCodec dec = null; AudioTrack at = null; int cheie = 0, rata = 0, can = 0; boolean incet = false; byte[] pcm = new byte[8192];
        MediaCodec.BufferInfo bi = new MediaCodec.BufferInfo(); long pts = 0; int prag = PRAG_MS[treapta];
        try {
            while (viu) {
                if (!canta) { // umple rezerva
                    synchronized (rezerva) {
                        while (viu && rezervaUs < prag * 1000L) {
                            if (rezervaUs > 0) stare = "Umplu rezerva… " + Math.min(99, rezervaUs / (prag * 10L)) + "%"; rezerva.wait(500);
                        }
                    }
                    if (!viu) break; canta = true; stare = ""; Jurnal.scrie("canta " + post.nume + " " + kbps);
                    if (at != null) at.play();
                }
                Cadru c;
                synchronized (rezerva) { c = rezerva.poll(); if (c != null) { rezervaUs -= c.ms1000; rezerva.notifyAll(); } }
                if (c == null) { canta = false; vu = 0; intreruperi++; Jurnal.scrie("PAUZA " + intreruperi + " la " + post.nume + " " + kbps); treapta = Math.min(treapta + 1, PRAG_MS.length - 1); prag = PRAG_MS[treapta]; stare = "Semnal slab, umplu rezerva…"; continue; }
                if (dec == null || c.cheie != cheie) {
                    if (dec != null) { dec.stop(); dec.release(); dec = null; }
                    cheie = c.cheie; dec = decodor(cheie);
                }
                try {
                    int i; while ((i = dec.dequeueInputBuffer(10000)) < 0 && viu) { at = scoate(dec, bi, at, pcm); }
                    if (!viu) break; ByteBuffer in = dec.getInputBuffer(i); in.clear(); in.put(c.d, 0, Math.min(c.d.length, in.capacity())); dec.queueInputBuffer(i, 0, Math.min(c.d.length, in.capacity()), pts, 0); pts += c.ms1000;
                    at = scoate(dec, bi, at, pcm);
                } catch (IllegalStateException e) { try { dec.release(); } catch (Exception x) { } dec = null; continue; }
                if (at != null) { // canta cu 1,2% mai rar pana se aduna rezerva: imperceptibil, dar castiga secunde
                    long r; synchronized (rezerva) { r = rezervaUs; } boolean vreau = incet ? r < tinta() * 1000L : r < (tinta() - 6000) * 1000L;
                    if (vreau != incet || rata != at.getSampleRate()) { incet = vreau; rata = at.getSampleRate(); at.setPlaybackRate(incet ? rata * 988 / 1000 : rata); }
                    at.setVolume(volum);
                }
            }
        } catch (InterruptedException e) { } catch (Throwable t) { android.util.Log.e("RadioVintage", "sunet", t); stare = "Post indisponibil · apasă ►"; mort = true; viu = false; try { if (legatura != null) legatura.close(); } catch (Exception e) { } }
        finally { canta = false; vu = 0; try { if (dec != null) dec.release(); } catch (Exception e) { } if (at != null) { try { at.pause(); at.flush(); } catch (Exception e) { } Egalizator.desprinde(at.getAudioSessionId()); at.release(); } }
    }
    private static MediaCodec decodor(int k) throws IOException {
        MediaFormat f; String tip;
        if (k >> 16 == 1) {
            int prof = (k >> 12) & 15, s = (k >> 4) & 15, ch = k & 15; tip = "audio/mp4a-latm"; f = MediaFormat.createAudioFormat(tip, SR[s], ch);
            f.setByteBuffer("csd-0", ByteBuffer.wrap(new byte[]{(byte) (prof << 3 | s >> 1), (byte) ((s & 1) << 7 | ch << 3)}));
        } else { tip = "audio/mpeg"; f = MediaFormat.createAudioFormat(tip, ((k & 0xFFFF) >> 2) * 25, k & 3); }
        MediaCodec c = MediaCodec.createDecoderByType(tip); c.configure(f, null, null, 0); c.start(); return c;
    }
    private AudioTrack scoate(MediaCodec dec, MediaCodec.BufferInfo bi, AudioTrack at, byte[] pcm) {
        for (int o; viu && (o = dec.dequeueOutputBuffer(bi, 0)) != MediaCodec.INFO_TRY_AGAIN_LATER; ) {
            if (o < 0) continue; MediaFormat f = dec.getOutputFormat(o); int sr = f.getInteger("sample-rate"), ch = f.getInteger("channel-count");
            if (at == null || at.getSampleRate() != sr || at.getChannelCount() != ch) {
                if (at != null) { Egalizator.desprinde(at.getAudioSessionId()); at.release(); } int m = ch == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
                at = new AudioTrack(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                    new AudioFormat.Builder().setSampleRate(sr).setChannelMask(m).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
                    Math.max(AudioTrack.getMinBufferSize(sr, m, AudioFormat.ENCODING_PCM_16BIT) * 2, sr * ch), AudioTrack.MODE_STREAM, AudioManager.AUDIO_SESSION_ID_GENERATE); at.play();
                Egalizator.ataseaza(at.getAudioSessionId(), post.url);
            }
            ByteBuffer b = dec.getOutputBuffer(o); b.position(bi.offset); b.limit(bi.offset + bi.size); int n = bi.size; if (n > pcm.length) n = pcm.length; 
            while (b.remaining() > 0 && viu) {
                n = Math.min(b.remaining(), pcm.length); b.get(pcm, 0, n); long e = 0; int q = 0;
                for (int i = 0; i + 1 < n; i += 64) { int v = (short) (pcm[i] & 255 | pcm[i + 1] << 8); e += (long) v * v; q++; }
                if (q > 0) vu = (float) Math.sqrt((double) e / q) / 32768f; nivel.prelucreaza(pcm, n, sr, ch); at.write(pcm, 0, n);
            }
            dec.releaseOutputBuffer(o, false);
        }
        return at;
    }
}

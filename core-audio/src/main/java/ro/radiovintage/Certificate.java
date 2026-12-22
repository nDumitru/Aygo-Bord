package ro.radiovintage;

import android.content.Context;
import android.util.Log;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.*;
import java.util.*;
import javax.net.ssl.*;

/**
 * Unele servere de radio isi trimit certificatul fara veriga intermediara. Aici se adauga verigile publice Let's Encrypt,
 * apoi decide tot verificarea normala a sistemului: nu se accepta nimic in plus fata de radacinile tabletei.
 */
final class Certificate implements X509TrustManager {
    private static SSLSocketFactory fabrica;
    private final X509TrustManager sistem;
    private final List<X509Certificate> verigi = new ArrayList<>();

    private Certificate(Context c) throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init((KeyStore) null);
        sistem = (X509TrustManager) f.getTrustManagers()[0];
        try (InputStream in = c.getAssets().open("intermediare.pem")) {
            for (java.security.cert.Certificate x : CertificateFactory.getInstance("X.509").generateCertificates(in)) verigi.add((X509Certificate) x);
        }
    }
    static synchronized void pregateste(Context c) {
        if (fabrica != null) return;
        try {
            SSLContext s = SSLContext.getInstance("TLS");
            s.init(null, new TrustManager[]{new Certificate(c)}, null);
            fabrica = s.getSocketFactory();
        } catch (Exception e) { Log.w("RadioVintage", "certificate: " + e); } // ramane verificarea obisnuita
    }
    static synchronized void aplica(HttpsURLConnection h) { if (fabrica != null) h.setSSLSocketFactory(fabrica); }

    @Override public void checkServerTrusted(X509Certificate[] lant, String tip) throws CertificateException {
        try { sistem.checkServerTrusted(lant, tip); } catch (CertificateException e) {
            List<X509Certificate> l = new ArrayList<>(Arrays.asList(lant));
            l.addAll(verigi);
            sistem.checkServerTrusted(l.toArray(new X509Certificate[0]), tip);
        }
    }
    @Override public void checkClientTrusted(X509Certificate[] lant, String tip) throws CertificateException { sistem.checkClientTrusted(lant, tip); }
    @Override public X509Certificate[] getAcceptedIssuers() { return sistem.getAcceptedIssuers(); }
}

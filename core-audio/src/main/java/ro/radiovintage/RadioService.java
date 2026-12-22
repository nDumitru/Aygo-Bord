package ro.radiovintage;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.telephony.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Exista doar cat timp canta radioul. Oprit = niciun serviciu activ, niciun octet consumat. */
public class RadioService extends Service implements AudioManager.OnAudioFocusChangeListener {
    static volatile Motor motor;
    static volatile Post post;
    private static final String CANAL = "radio";
    private final Handler h = new Handler();
    private MediaSession ses;
    private AudioManager am;
    private PowerManager.WakeLock wl;
    private WifiManager.WifiLock fl;
    private long numarat;
    private String afisat = "";
    private final BroadcastReceiver jack = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) { gata(); }
    };

    private TelephonyManager tel;
    private int ticuri;
    private final PhoneStateListener semnal = new PhoneStateListener() { @Override public void onSignalStrengthsChanged(SignalStrength s) { Jurnal.semnal = s.getLevel(); } };
    private ConnectivityManager cm;
    private int dupaMoarte;
    private final ConnectivityManager.NetworkCallback retea = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { h.postDelayed(anunta, 1500); }
        @Override public void onLost(Network n) { h.postDelayed(anunta, 1500); }
    };
    private final Runnable anunta = () -> { NetworkInfo n = cm.getActiveNetworkInfo(); if (motor != null && n != null && n.isConnected()) { Jurnal.scrie("retea"); motor.reteaNoua(mobil()); } };
    private boolean mobil() { NetworkInfo n = cm.getActiveNetworkInfo(); return n != null && n.getType() == ConnectivityManager.TYPE_MOBILE; }

    /** Pe SIM, cu retea 2G (E sau G). */
    static boolean lent(Context c) {
        NetworkInfo n = ((ConnectivityManager) c.getSystemService(CONNECTIVITY_SERVICE)).getActiveNetworkInfo(); if (n == null || n.getType() != ConnectivityManager.TYPE_MOBILE) return false;
        int t = n.getSubtype(); return t == TelephonyManager.NETWORK_TYPE_EDGE || t == TelephonyManager.NETWORK_TYPE_GPRS || t == TelephonyManager.NETWORK_TYPE_GSM;
    }
    static void canta(Context c, Post p) {
        Intent i = new Intent(c, RadioService.class).setAction("canta").putExtra("url", p.url);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }
    static void opreste(Context c) { c.stopService(new Intent(c, RadioService.class)); }
    static boolean pornit() { return motor != null; }
    static long luna(Context c) {
        SharedPreferences p = Post.prefs(c);
        return lunaAcum().equals(p.getString("luna", "")) ? p.getLong("octeti", 0) : 0;
    }
    private static String lunaAcum() { return new SimpleDateFormat("yyyyMM", Locale.ROOT).format(new Date()); }
    private NotificationManager nm() { return (NotificationManager) getSystemService(NOTIFICATION_SERVICE); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        Egalizator.app = getApplicationContext();
        Certificate.pregateste(this);
        Jurnal.pregateste(this);
        tel = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
        tel.listen(semnal, PhoneStateListener.LISTEN_SIGNAL_STRENGTHS);
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        cm.registerNetworkCallback(new NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), retea);
        wl = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "radio:canta");
        wl.acquire();
        fl = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).createWifiLock(WifiManager.WIFI_MODE_FULL, "radio:canta");
        fl.acquire();
        if (Build.VERSION.SDK_INT >= 26) nm().createNotificationChannel(new NotificationChannel(CANAL, "Radio", NotificationManager.IMPORTANCE_LOW));
        ses = new MediaSession(this, "RadioVintage");
        ses.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        ses.setCallback(new MediaSession.Callback() {
            public void onPause() { gata(); }
            public void onStop() { gata(); }
            public void onSkipToNext() { sari(1); }
            public void onSkipToPrevious() { sari(-1); }
        });
        ses.setActive(true);
        registerReceiver(jack, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        startForeground(1, notificare());
        String a = i == null ? null : i.getAction();
        if ("sari".equals(a) && post != null) sari(i.getIntExtra("d", 1));
        else if ("canta".equals(a)) {
            Post p = Post.dupaUrl(this, i.getStringExtra("url"));
            if (p != null) trece(p); else gata();
        } else gata();
        return START_NOT_STICKY;
    }

    private void trece(Post p) {
        if (motor != null) { contor(); motor.opreste(); motor = null; }
        post = p;
        if (am.requestAudioFocus(this, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { gata(); return; }
        Post.prefs(this).edit().putString("ultim", p.url).apply();
        numarat = 0;
        dupaMoarte = 0;
        Motor m = new Motor(p, mobil(), lent(this));
        SharedPreferences niv = getSharedPreferences("nivele", 0);
        m.nivel = new Nivel(Post.prefs(this).getBoolean("egal", true), niv.getFloat(p.url, Float.NaN));
        ticuri = 0;
        Jurnal.scrie("ales " + p.nume);
        motor = m;
        m.porneste();
        ses.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1)
            .setActions(PlaybackState.ACTION_STOP | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS).build());
        nm().notify(1, notificare());
        h.removeCallbacks(tic);
        h.postDelayed(tic, 10000);
    }

    private final Runnable tic = new Runnable() {
        public void run() {
            contor();
            if (motor != null && ++ticuri % 6 == 0) Jurnal.scrie("stare: rezerva " + motor.rezervaSec() + " s, " + motor.kbps + " kbit/s, pauze " + motor.intreruperi + ", " + motor.octeti / 1000 + " kB");
            if (motor != null && motor.mort) {
                if (dupaMoarte++ == 0) Post.marcheaza(RadioService.this, post, true, 12);
                if (dupaMoarte > 6) { gata(); return; } // nimeni n-a ales alt post: se stinge
            } else if (motor != null && motor.canta) Post.marcheaza(RadioService.this, post, false, 0);
            String t = motor == null ? "" : motor.titlu;
            if (!t.equals(afisat)) { afisat = t; nm().notify(1, notificare()); }
            h.postDelayed(this, 10000);
        }
    };

    private void contor() {
        if (motor == null) return;
        long o = motor.octeti, d = o - numarat;
        numarat = o;
        float niv = motor.nivel.masurat();
        if (!Float.isNaN(niv)) getSharedPreferences("nivele", 0).edit().putFloat(post.url, niv).apply();
        Post.prefs(this).edit().putLong("octeti", luna(this) + d).putString("luna", lunaAcum()).apply();
    }

    private void sari(int d) {
        List<Post> l = Post.lista(this, Post.prefs(this).getInt("banda", 0));
        if (l.isEmpty()) return;
        trece(l.get(Post.urmatorul(this, l, l.indexOf(post), d)));
    }

    private void gata() { stopForeground(true); stopSelf(); }

    @Override public void onAudioFocusChange(int c) {
        Motor m = motor;
        if (m == null) return;
        if (c == AudioManager.AUDIOFOCUS_LOSS) gata();
        else m.volum = c == AudioManager.AUDIOFOCUS_GAIN ? 1 : c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ? 0.3f : 0;
    }

    private PendingIntent cmd(String a, int d, int cod) {
        return PendingIntent.getService(this, cod, new Intent(this, RadioService.class).setAction(a).putExtra("d", d), PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification notificare() {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CANAL) : new Notification.Builder(this);
        Post p = post;
        Motor m = motor;
        return b.setSmallIcon(R.drawable.ic_n).setContentTitle(p == null ? "Radio" : p.nume)
            .setContentText(m == null ? "" : m.titlu).setColor(0xFFB8772A).setOngoing(true).setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(PendingIntent.getActivity(this, 0, getPackageManager().getLaunchIntentForPackage(getPackageName()), 0))
            .addAction(new Notification.Action(android.R.drawable.ic_media_previous, Radio.tr("Înapoi"), cmd("sari", -1, 1)))
            .addAction(new Notification.Action(android.R.drawable.ic_media_pause, Radio.tr("Oprește"), cmd("stop", 0, 2)))
            .addAction(new Notification.Action(android.R.drawable.ic_media_next, Radio.tr("Înainte"), cmd("sari", 1, 3)))
            .setStyle(new Notification.MediaStyle().setMediaSession(ses.getSessionToken()).setShowActionsInCompactView(0, 1, 2)).build();
    }

    @Override public void onDestroy() {
        h.removeCallbacksAndMessages(null);
        tel.listen(semnal, PhoneStateListener.LISTEN_NONE);
        if (motor != null) Jurnal.scrie("oprit: pauze " + motor.intreruperi + ", " + motor.octeti / 1000 + " kB");
        if (motor != null) { contor(); motor.opreste(); motor = null; }
        cm.unregisterNetworkCallback(retea);
        unregisterReceiver(jack);
        am.abandonAudioFocus(this);
        ses.release();
        if (wl.isHeld()) wl.release();
        if (fl.isHeld()) fl.release();
    }
}

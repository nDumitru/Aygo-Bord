package ro.radiovintage;

import android.app.Activity;
import android.content.Context;
import android.view.WindowManager;
import java.util.*;

/** Mod de noapte: singur dupa apusul din Romania, sau fixat de mana. Calculat din data si ora, fara locatie si fara internet. */
final class Noapte {
    static final int AUTO = 0, NOAPTE = 1, ZI = 2;

    static int mod(Context c) { return Post.prefs(c).getInt("noapte", AUTO); }
    static boolean acum(Context c) { int m = mod(c); return m == AUTO ? soareleApus(System.currentTimeMillis()) : m == NOAPTE; }

    static boolean soareleApus(long t) {
        Calendar u = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        u.setTimeInMillis(t);
        double ora = u.get(Calendar.HOUR_OF_DAY) + u.get(Calendar.MINUTE) / 60.0, zi = u.get(Calendar.DAY_OF_YEAR), b = 2 * Math.PI * (zi - 81) / 364;
        double ecuatia = (9.87 * Math.sin(2 * b) - 7.53 * Math.cos(b) - 1.5 * Math.sin(b)) / 60; // ore
        double decl = Math.toRadians(-23.44) * Math.cos(2 * Math.PI * (zi + 10) / 365), lat = Math.toRadians(45.9);
        double unghi = Math.toRadians(15 * (ora + 25.0 / 15 + ecuatia - 12)); // centrul tarii, 25 grade est
        double inaltime = Math.asin(Math.sin(lat) * Math.sin(decl) + Math.cos(lat) * Math.cos(decl) * Math.cos(unghi));
        return Math.toDegrees(inaltime) < -3;
    }

    /** Scade lumina doar in aplicatia radio; restul tabletei ramane cum e setat. */
    static void lumina(Activity a, boolean noapte) {
        WindowManager.LayoutParams p = a.getWindow().getAttributes();
        p.screenBrightness = noapte ? 0.12f : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        a.getWindow().setAttributes(p);
    }
}

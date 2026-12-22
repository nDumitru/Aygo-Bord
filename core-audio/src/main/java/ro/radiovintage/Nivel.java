package ro.radiovintage;

/** Aduce posturile la acelasi volum: masoara incet nivelul mediu si corecteaza, fara sa strice dinamica muzicii. */
final class Nivel {
    private static final double TINTA = -16, MIN = -12, MAX = 8; // dB
    private final boolean activ;
    private double medie, suma, corectie;
    private int blocuri, n;
    private float castig = 1, intrare;

    /** @param cunoscut nivelul masurat data trecuta, in dB, sau NaN */
    Nivel(boolean activ, float cunoscut) {
        this.activ = activ;
        if (!Float.isNaN(cunoscut)) { medie = Math.pow(10, cunoscut / 10); blocuri = 40; corectie = dorit(); }
        else corectie = -4; // cele mai multe posturi sunt date tare
        if (activ) castig = (float) Math.pow(10, corectie / 20);
    }
    private double dorit() { return Math.max(MIN, Math.min(MAX, TINTA - 10 * Math.log10(medie))); }
    /** Nivelul de tinut minte; NaN pana s-au strans 10 secunde. */
    float masurat() { return blocuri < 25 ? Float.NaN : (float) (10 * Math.log10(medie)); }

    void prelucreaza(byte[] b, int lung, int sr, int ch) {
        int cadru = 2 * ch, pas = 16 * cadru;
        for (int i = 0; i + 1 < lung; i += pas) { double v = (short) (b[i] & 255 | b[i + 1] << 8) / 32768.0; suma += v * v; n++; }
        if (n >= sr / 40) bloc(); // 0,4 s
        float crestere = 1f / (2.5f * sr); // la pornire sunetul intra lin, in 2,5 s
        for (int i = 0; i + cadru <= lung; i += cadru) {
            if (intrare < 1) intrare = Math.min(1, intrare + crestere);
            float g = castig * intrare * intrare;
            if (g == 1) return;
            for (int k = i; k < i + cadru; k += 2) {
                float v = (short) (b[k] & 255 | b[k + 1] << 8) / 32768f * g;
                float a = Math.abs(v);
                if (a > .8f) v = Math.signum(v) * (.8f + .2f * (float) Math.tanh((a - .8f) / .2f)); // varfurile se rotunjesc, nu se taie
                int s = (int) (v * 32767);
                b[k] = (byte) s;
                b[k + 1] = (byte) (s >> 8);
            }
        }
    }
    private void bloc() {
        double p = suma / n;
        suma = 0;
        n = 0;
        if (p < 3e-5 || blocuri > 10 && p < medie * .1) return; // linistea si pauzele de vorbire nu conteaza
        blocuri++;
        medie += (p - medie) * Math.max(1.0 / blocuri, .0067);
        double pas = blocuri < 25 ? 1 : .2, d = dorit() - corectie;
        if (blocuri < 5) return;
        corectie += Math.max(-pas, Math.min(pas, d));
        if (activ) castig = (float) Math.pow(10, corectie / 20);
    }
}

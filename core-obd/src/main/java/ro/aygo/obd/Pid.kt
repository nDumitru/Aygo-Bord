package ro.aygo.obd

/** Un parametru OBD-II standard (SAE J1979). [calc] primeste octetii de date; null = valoare imposibil de calculat. */
enum class Pid(val cod: Int, val octeti: Int, val unitate: String, val min: Double, val max: Double, val zecimale: Int, val ritm: Int, private val calc: (IntArray) -> Double?) {
    LOAD(0x04, 1, "%", 0.0, 100.0, 0, 2, { it[0] / 2.55 }),
    COOLANT(0x05, 1, "°C", -40.0, 130.0, 0, 3, { it[0] - 40.0 }),
    STFT(0x06, 1, "%", -25.0, 25.0, 1, 2, { it[0] / 1.28 - 100 }),
    LTFT(0x07, 1, "%", -25.0, 25.0, 1, 3, { it[0] / 1.28 - 100 }),
    MAP(0x0B, 1, "kPa", 0.0, 120.0, 0, 2, { it[0].toDouble() }),
    RPM(0x0C, 2, "rpm", 0.0, 8000.0, 0, 1, { (it[0] * 256 + it[1]) / 4.0 }),
    SPEED(0x0D, 1, "km/h", 0.0, 180.0, 0, 1, { it[0].toDouble() }),
    TIMING(0x0E, 1, "°", -20.0, 60.0, 1, 2, { it[0] / 2.0 - 64 }),
    INTAKE(0x0F, 1, "°C", -40.0, 80.0, 0, 3, { it[0] - 40.0 }),
    MAF(0x10, 2, "g/s", 0.0, 80.0, 2, 2, { (it[0] * 256 + it[1]) / 100.0 }),
    THROTTLE(0x11, 1, "%", 0.0, 100.0, 0, 2, { it[0] / 2.55 }),
    O2S1(0x14, 2, "V", 0.0, 1.275, 2, 2, { it[0] / 200.0 }),
    O2S2(0x15, 2, "V", 0.0, 1.275, 2, 3, { it[0] / 200.0 }),
    RUNTIME(0x1F, 2, "s", 0.0, 65535.0, 0, 3, { it[0] * 256.0 + it[1] }),
    DIST_MIL(0x21, 2, "km", 0.0, 65535.0, 0, 3, { it[0] * 256.0 + it[1] }),
    LAMBDA1(0x24, 4, "λ", 0.0, 2.0, 2, 2, { (it[0] * 256 + it[1]) / 32768.0 }),
    FUEL(0x2F, 1, "%", 0.0, 100.0, 0, 3, { it[0] / 2.55 }),
    DIST_CLR(0x31, 2, "km", 0.0, 65535.0, 0, 3, { it[0] * 256.0 + it[1] }),
    BARO(0x33, 1, "kPa", 0.0, 120.0, 0, 3, { it[0].toDouble() }),
    LAMBDA1C(0x34, 4, "λ", 0.0, 2.0, 2, 2, { (it[0] * 256 + it[1]) / 32768.0 }),
    ECUVOLT(0x42, 2, "V", 8.0, 16.0, 1, 3, { (it[0] * 256 + it[1]) / 1000.0 }),
    AMBIENT(0x46, 1, "°C", -40.0, 60.0, 0, 3, { it[0] - 40.0 });

    val hex: String get() = "%02X".format(cod)
    fun decodeaza(d: IntArray): Double? = if (d.size < octeti) null else calc(d)

    companion object { fun dupa(cod: Int): Pid? = values().firstOrNull { it.cod == cod } }
}

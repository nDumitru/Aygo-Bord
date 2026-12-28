package ro.aygo.obd

/** Descrieri pentru codurile standard mai des intalnite la un motor pe benzina cu 3 cilindri. Codurile necunoscute primesc doar categoria. */
object Dtc {
    private val T = """
P0010|Comandă arbore came admisie, circuit|Intake camshaft actuator circuit
P0011|Distribuție admisie prea avansată|Intake camshaft timing over-advanced
P0012|Distribuție admisie prea întârziată|Intake camshaft timing over-retarded
P0016|Arbore cotit și came desincronizate|Crankshaft/camshaft correlation
P0030|Încălzire sondă O2 nr. 1, circuit|O2 sensor 1 heater circuit
P0031|Încălzire sondă O2 nr. 1, semnal slab|O2 sensor 1 heater circuit low
P0032|Încălzire sondă O2 nr. 1, semnal mare|O2 sensor 1 heater circuit high
P0037|Încălzire sondă O2 nr. 2, semnal slab|O2 sensor 2 heater circuit low
P0038|Încălzire sondă O2 nr. 2, semnal mare|O2 sensor 2 heater circuit high
P0100|Debitmetru aer, circuit|Mass air flow circuit
P0101|Debitmetru aer, valori greșite|Mass air flow range/performance
P0102|Debitmetru aer, semnal slab|Mass air flow circuit low
P0103|Debitmetru aer, semnal mare|Mass air flow circuit high
P0105|Senzor presiune galerie, circuit|Manifold pressure sensor circuit
P0106|Senzor presiune galerie, valori greșite|Manifold pressure range/performance
P0107|Senzor presiune galerie, semnal slab|Manifold pressure circuit low
P0108|Senzor presiune galerie, semnal mare|Manifold pressure circuit high
P0110|Senzor temperatură aer, circuit|Intake air temperature circuit
P0112|Senzor temperatură aer, semnal slab|Intake air temperature circuit low
P0113|Senzor temperatură aer, semnal mare|Intake air temperature circuit high
P0115|Senzor temperatură lichid răcire, circuit|Coolant temperature circuit
P0116|Senzor temperatură lichid, valori greșite|Coolant temperature range/performance
P0117|Senzor temperatură lichid, semnal slab|Coolant temperature circuit low
P0118|Senzor temperatură lichid, semnal mare|Coolant temperature circuit high
P0120|Senzor clapetă accelerație, circuit|Throttle position sensor circuit
P0121|Senzor clapetă accelerație, valori greșite|Throttle position range/performance
P0122|Senzor clapetă accelerație, semnal slab|Throttle position circuit low
P0123|Senzor clapetă accelerație, semnal mare|Throttle position circuit high
P0125|Motorul se încălzește prea greu|Insufficient coolant temperature for closed loop
P0128|Termostat: motorul nu atinge temperatura|Coolant thermostat below regulating temperature
P0130|Sondă O2 nr. 1, circuit|O2 sensor 1 circuit
P0131|Sondă O2 nr. 1, tensiune mică|O2 sensor 1 low voltage
P0132|Sondă O2 nr. 1, tensiune mare|O2 sensor 1 high voltage
P0133|Sondă O2 nr. 1, răspuns lent|O2 sensor 1 slow response
P0134|Sondă O2 nr. 1, fără activitate|O2 sensor 1 no activity
P0135|Sondă O2 nr. 1, încălzire|O2 sensor 1 heater
P0136|Sondă O2 nr. 2, circuit|O2 sensor 2 circuit
P0137|Sondă O2 nr. 2, tensiune mică|O2 sensor 2 low voltage
P0138|Sondă O2 nr. 2, tensiune mare|O2 sensor 2 high voltage
P0139|Sondă O2 nr. 2, răspuns lent|O2 sensor 2 slow response
P0140|Sondă O2 nr. 2, fără activitate|O2 sensor 2 no activity
P0141|Sondă O2 nr. 2, încălzire|O2 sensor 2 heater
P0170|Corecție combustibil|Fuel trim malfunction
P0171|Amestec sărac|System too lean
P0172|Amestec bogat|System too rich
P0200|Circuit injectoare|Injector circuit
P0201|Injector cilindrul 1, circuit|Injector circuit, cylinder 1
P0202|Injector cilindrul 2, circuit|Injector circuit, cylinder 2
P0203|Injector cilindrul 3, circuit|Injector circuit, cylinder 3
P0220|Al doilea senzor clapetă, circuit|Throttle sensor B circuit
P0222|Al doilea senzor clapetă, semnal slab|Throttle sensor B circuit low
P0223|Al doilea senzor clapetă, semnal mare|Throttle sensor B circuit high
P0230|Pompă de benzină, circuit|Fuel pump primary circuit
P0261|Injector cilindrul 1, semnal slab|Cylinder 1 injector circuit low
P0262|Injector cilindrul 1, semnal mare|Cylinder 1 injector circuit high
P0264|Injector cilindrul 2, semnal slab|Cylinder 2 injector circuit low
P0265|Injector cilindrul 2, semnal mare|Cylinder 2 injector circuit high
P0267|Injector cilindrul 3, semnal slab|Cylinder 3 injector circuit low
P0268|Injector cilindrul 3, semnal mare|Cylinder 3 injector circuit high
P0300|Rateuri la mai mulți cilindri|Random/multiple cylinder misfire
P0301|Rateuri la cilindrul 1|Cylinder 1 misfire
P0302|Rateuri la cilindrul 2|Cylinder 2 misfire
P0303|Rateuri la cilindrul 3|Cylinder 3 misfire
P0325|Senzor detonație, circuit|Knock sensor circuit
P0327|Senzor detonație, semnal slab|Knock sensor circuit low
P0328|Senzor detonație, semnal mare|Knock sensor circuit high
P0335|Senzor turație arbore cotit, circuit|Crankshaft position sensor circuit
P0339|Senzor arbore cotit, semnal intermitent|Crankshaft position intermittent
P0340|Senzor arbore came, circuit|Camshaft position sensor circuit
P0341|Senzor arbore came, valori greșite|Camshaft position range/performance
P0350|Bobine de aprindere, circuit|Ignition coil circuit
P0351|Bobină aprindere 1, circuit|Ignition coil 1 circuit
P0352|Bobină aprindere 2, circuit|Ignition coil 2 circuit
P0353|Bobină aprindere 3, circuit|Ignition coil 3 circuit
P0420|Catalizator cu eficiență scăzută|Catalyst efficiency below threshold
P0440|Sistem vapori benzină|EVAP system
P0441|Sistem vapori benzină, debit greșit|EVAP incorrect purge flow
P0443|Supapă vapori benzină, circuit|EVAP purge valve circuit
P0442|Sistem vapori benzină, scăpare mică|EVAP small leak
P0444|Supapă vapori benzină, circuit întrerupt|EVAP purge valve circuit open
P0445|Supapă vapori benzină, scurtcircuit|EVAP purge valve circuit shorted
P0446|Sistem vapori benzină, aerisire|EVAP vent control
P0455|Sistem vapori benzină, scăpare mare|EVAP large leak
P0456|Sistem vapori benzină, scăpare foarte mică|EVAP very small leak
P0480|Ventilator răcire 1, circuit|Cooling fan 1 control circuit
P0481|Ventilator răcire 2, circuit|Cooling fan 2 control circuit
P0500|Senzor viteză vehicul|Vehicle speed sensor
P0504|Contact pedală frână|Brake switch correlation
P0505|Reglaj ralanti|Idle control system
P0506|Ralanti prea mic|Idle speed lower than expected
P0507|Ralanti prea mare|Idle speed higher than expected
P0511|Reglaj ralanti, circuit|Idle air control circuit
P0513|Cheie nerecunoscută de imobilizator|Incorrect immobiliser key
P0560|Tensiune sistem|System voltage
P0562|Tensiune sistem prea mică|System voltage low
P0563|Tensiune sistem prea mare|System voltage high
P0571|Contact pedală frână, circuit|Brake switch circuit
P0600|Comunicare internă calculator|Serial communication link
P0601|Memorie calculator motor|ECU memory checksum error
P0604|Memorie RAM calculator motor|ECU RAM error
P0605|Memorie ROM calculator motor|ECU ROM error
P0606|Procesor calculator motor|ECU processor fault
P0607|Performanță calculator motor|ECU performance
P0617|Releu demaror, semnal mare|Starter relay circuit high
P0657|Alimentare actuatori, circuit|Actuator supply voltage circuit
P0700|Cutia de viteze cere aprinderea martorului|Transmission control system (MIL request)
P0724|Contact frână, semnal blocat|Brake switch B circuit high
P2102|Motor clapetă electronică, circuit slab|Throttle actuator motor circuit low
P2103|Motor clapetă electronică, circuit mare|Throttle actuator motor circuit high
P2111|Clapetă electronică blocată deschisă|Throttle actuator stuck open
P2112|Clapetă electronică blocată închisă|Throttle actuator stuck closed
P2118|Motor clapetă electronică, curent|Throttle actuator motor current
P2119|Corp clapetă, valori greșite|Throttle body range/performance
P2120|Senzor pedală accelerație D, circuit|Pedal sensor D circuit
P2121|Senzor pedală accelerație D, valori greșite|Pedal sensor D range/performance
P2122|Senzor pedală accelerație D, semnal slab|Pedal sensor D circuit low
P2123|Senzor pedală accelerație D, semnal mare|Pedal sensor D circuit high
P2125|Senzor pedală accelerație E, circuit|Pedal sensor E circuit
P2127|Senzor pedală accelerație E, semnal slab|Pedal sensor E circuit low
P2128|Senzor pedală accelerație E, semnal mare|Pedal sensor E circuit high
P2135|Senzori clapetă, semnale diferite|Throttle sensor voltage correlation
P2138|Senzori pedală, semnale diferite|Pedal sensor voltage correlation
P2195|Sondă O2 blocată pe amestec sărac|O2 sensor stuck lean
P2196|Sondă O2 blocată pe amestec bogat|O2 sensor stuck rich
U0100|Comunicare pierdută cu calculatorul motorului|Lost communication with ECM
U0101|Comunicare pierdută cu cutia de viteze|Lost communication with TCM
U0121|Comunicare pierdută cu ABS|Lost communication with ABS
U0129|Comunicare pierdută cu frânele|Lost communication with brake control
U0131|Comunicare pierdută cu servodirecția|Lost communication with power steering
U0151|Comunicare pierdută cu airbagul|Lost communication with airbag
U0155|Comunicare pierdută cu bordul|Lost communication with instrument panel
""".trim().lines().associate { val a = it.split('|'); a[0] to (a[1] to a[2]) }

    val coduri: Set<String> get() = T.keys
    fun descriere(cod: String, ro: Boolean): String {
        T[cod]?.let { return if (ro) it.first else it.second }
        return (if (ro) "Cod fără descriere în aplicație; grupa: " else "No description in the app; group: ") + grupa(cod, ro)
    }

    /**
     * Grupa unui cod dupa standardul SAE J2012: litera spune sistemul, a treia cifra subsistemul (la P0/P2/P3).
     * Codurile Toyota (P1) urmeaza de obicei aceeasi impartire, dar nu e garantat, asa ca se spune.
     */
    fun grupa(cod: String, ro: Boolean): String {
        val c = cod.uppercase()
        fun t(a: String, b: String) = if (ro) a else b
        val g = when (c.firstOrNull()) {
            'C' -> return t("șasiu (ABS, direcție)", "chassis (ABS, steering)")
            'B' -> return t("caroserie (airbag, închidere, bord)", "body (airbag, locks, instruments)")
            'U' -> return t("rețeaua dintre calculatoare", "network between computers")
            'P' -> when (c.getOrNull(2)) {
                '0', '1', '2' -> t("benzină și aer", "fuel and air")
                '3' -> t("aprindere sau rateuri", "ignition or misfire")
                '4' -> t("emisii (catalizator, vapori de benzină)", "emissions (catalyst, fuel vapour)")
                '5' -> t("viteză, ralanti, intrări", "speed, idle, inputs")
                '6' -> t("calculatorul și ieșirile lui", "computer and its outputs")
                '7', '8', '9' -> t("cutia de viteze", "transmission")
                else -> t("motor", "engine")
            }
            else -> return t("necunoscută", "unknown")
        }
        return if (c.getOrNull(1) == '1') g + t(" (cod Toyota, grupa e orientativă)", " (Toyota code, the group is a guide only)") else g
    }

    /** Cautarea codului pe internet, pentru masina asta; din cod raman doar litere si cifre. */
    fun cautare(cod: String): String = "https://www.google.com/search?q=Toyota+Aygo+2006+1KR-FE+" + cod.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
}

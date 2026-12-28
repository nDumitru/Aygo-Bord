package ro.aygo.obd

/**
 * Explicatii pentru codurile standard, scrise pentru un motor mic pe benzina cu 3 cilindri, fara debitmetru.
 * Sunt orientative: codul spune ce a masurat calculatorul, nu ce piesa trebuie schimbata.
 */
object DtcDetalii {
    /** [grav] 1 = poti circula, repara cand poti; 2 = mergi atent si repara curand; 3 = opreste cat mai repede in siguranta. */
    class Detaliu(val grav: Int, val inseamna: String, val cauze: List<String>, val verifici: List<String>)
    private class G(val coduri: String, val grav: Int, val ro: String, val en: String)

    // fiecare text: ce inseamna | cauze; cauze | verificari; verificari
    private val L = listOf(
        G("P0010 P0011 P0012", 2, "Distribuția variabilă de pe admisie nu ajunge la poziția cerută.|ulei puțin sau vechi; supapa de ulei a distribuției murdară; mufă sau fir; lanț de distribuție întins|nivelul și starea uleiului, înainte de orice; mufa supapei de ulei; zgomot de lanț la pornirea la rece",
            "The variable intake timing does not reach the requested position.|low or old oil; dirty oil control valve; connector or wiring; stretched timing chain|oil level and condition first; oil control valve connector; chain noise on cold start"),
        G("P0016", 3, "Arborele cotit și arborele cu came nu mai sunt sincronizate.|lanț de distribuție întins sau sărit; senzor sau coroană deteriorată|nu insista cu motorul pornit; distribuția trebuie verificată la service",
            "The crankshaft and camshaft are no longer in sync.|stretched or jumped timing chain; damaged sensor or trigger wheel|avoid running the engine; have the timing checked by a workshop"),
        G("P0030 P0031 P0032 P0135", 1, "Încălzirea sondei lambda din fața catalizatorului nu lucrează corect. La rece, consumul poate crește.|rezistența din sondă arsă; siguranță; mufă sau fir|siguranța; mufa sondei; rezistența încălzitorului, măsurată cu multimetrul",
            "The heater of the oxygen sensor before the catalyst does not work properly. Cold fuel use may rise.|burnt heater inside the sensor; fuse; connector or wiring|fuse; sensor connector; heater resistance with a multimeter"),
        G("P0037 P0038 P0141", 1, "Încălzirea sondei lambda de după catalizator nu lucrează corect.|rezistența din sondă arsă; siguranță; fir atins de evacuare|siguranța; firul și mufa de sub mașină; rezistența încălzitorului",
            "The heater of the oxygen sensor after the catalyst does not work properly.|burnt heater inside the sensor; fuse; wire touching the exhaust|fuse; wire and connector under the car; heater resistance"),
        G("P0100 P0101 P0102 P0103", 2, "Semnalul pentru cantitatea de aer aspirat este greșit.|mufă sau fir; senzor murdar; aer tras pe lângă|mufa senzorului; furtunul dintre filtru și clapetă; filtrul de aer",
            "The intake air quantity signal is wrong.|connector or wiring; dirty sensor; air leak|sensor connector; hose between filter and throttle; air filter"),
        G("P0105 P0106 P0107 P0108", 2, "Senzorul de presiune din galeria de admisie dă valori greșite. Pe acest motor, după el se calculează benzina.|mufă sau fir; senzor defect; aer fals în admisie|valoarea „Presiune galerie”: cu contactul pus și motorul oprit ar trebui să fie aproape de 100 kPa, iar la ralanti cald mult mai mică; mufa senzorului",
            "The manifold pressure sensor gives wrong values. This engine uses it to calculate fuel.|connector or wiring; faulty sensor; intake air leak|“Manifold pressure”: near 100 kPa with ignition on and engine off, much lower at warm idle; sensor connector"),
        G("P0110 P0112 P0113", 1, "Senzorul de temperatură a aerului aspirat are un semnal greșit.|mufă desfăcută; fir întrerupt; senzor defect|valoarea „Aer admisie” cu motorul rece: trebuie să fie apropiată de temperatura de afară",
            "The intake air temperature sensor signal is wrong.|loose connector; broken wire; faulty sensor|“Intake air” with a cold engine: it should be close to the outside temperature"),
        G("P0115 P0116 P0117 P0118", 2, "Senzorul de temperatură a lichidului de răcire are un semnal greșit. Nu te mai poți baza pe temperatura afișată.|mufă sau fir; senzor defect; lichid puțin sau aer în instalație|nivelul lichidului, numai cu motorul rece; mufa senzorului; valoarea cu motorul rece față de temperatura de afară",
            "The coolant temperature sensor signal is wrong. The displayed temperature cannot be trusted.|connector or wiring; faulty sensor; low coolant or trapped air|coolant level, only with a cold engine; sensor connector; cold reading against outside temperature"),
        G("P0120 P0121 P0122 P0123 P0220 P0222 P0223 P2135", 2, "Senzorii de poziție ai clapetei nu se potrivesc. Mașina poate limita accelerația ca protecție.|mufă sau fir; clapetă murdară; corp clapetă uzat|mufa corpului de clapetă; depunerile de pe clapetă; tensiunea bateriei",
            "The throttle position sensors disagree. The car may limit acceleration for protection.|connector or wiring; dirty throttle; worn throttle body|throttle body connector; deposits on the throttle; battery voltage"),
        G("P2102 P2103 P2111 P2112 P2118 P2119", 2, "Clapeta electronică nu se mișcă așa cum cere calculatorul. Mașina poate trece în regim de avarie.|depuneri pe clapetă; motorul clapetei; siguranță; mufă sau fir|siguranța; mufa; curățarea clapetei, cu contactul luat",
            "The electronic throttle does not move as requested. The car may enter limp mode.|throttle deposits; throttle motor; fuse; connector or wiring|fuse; connector; throttle cleaning with ignition off"),
        G("P2120 P2121 P2122 P2123 P2125 P2127 P2128 P2138", 2, "Senzorii pedalei de accelerație nu se potrivesc. Accelerația poate fi limitată.|mufa de la pedală; fir; senzorul pedalei|mufa de la pedală; covorașul să nu apese pedala",
            "The accelerator pedal sensors disagree. Acceleration may be limited.|pedal connector; wiring; pedal sensor|pedal connector; make sure the mat does not press the pedal"),
        G("P0125 P0128", 1, "Motorul se încălzește prea greu. Consumul crește.|termostat blocat deschis; lichid puțin; senzor de temperatură|nivelul lichidului, la rece; în Istoric, timpul de încălzire până la 80 °C; termostatul",
            "The engine warms up too slowly. Fuel use rises.|thermostat stuck open; low coolant; temperature sensor|coolant level when cold; warm-up time to 80 °C in History; thermostat"),
        G("P0130 P0131 P0132 P0133 P0134 P2195 P2196", 2, "Sonda lambda din fața catalizatorului nu mai măsoară corect amestecul aer-benzină.|sondă îmbătrânită; evacuare neetanșă înaintea sondei; aer fals; mufă sau fir|„Sonda O2 1” la motor cald trebuie să urce și să coboare repede între aproximativ 0,1 și 0,9 V; scăpări la evacuare; mufa",
            "The oxygen sensor before the catalyst no longer measures the mixture correctly.|aged sensor; exhaust leak ahead of the sensor; intake leak; connector or wiring|“O2 sensor 1” on a warm engine should swing quickly between about 0.1 and 0.9 V; exhaust leaks; connector"),
        G("P0136 P0137 P0138 P0139 P0140", 1, "Sonda lambda de după catalizator dă un semnal greșit. Ea supraveghează mai ales catalizatorul.|sondă îmbătrânită; scăpări la evacuare; mufă sau fir|mufa și firul de sub mașină; scăpări la evacuare",
            "The oxygen sensor after the catalyst gives a wrong signal. It mainly monitors the catalyst.|aged sensor; exhaust leak; connector or wiring|connector and wire under the car; exhaust leaks"),
        G("P0170 P0171", 2, "Prea mult aer sau prea puțină benzină. Calculatorul adaugă benzină, dar a ajuns la limită.|aer fals prin garnituri sau furtunuri; filtru sau pompă de benzină slabă; injectoare murdare; senzor de presiune|STFT și LTFT la ralanti, apoi la 2500 rpm: dacă scad la turație, caută aer fals; furtunurile de vacuum; scăpări la evacuare",
            "Too much air or too little fuel. The computer adds fuel but has reached its limit.|air leak at gaskets or hoses; weak fuel pump or filter; dirty injectors; pressure sensor|STFT and LTFT at idle, then at 2500 rpm: if they drop with revs, look for an air leak; vacuum hoses; exhaust leaks"),
        G("P0172", 2, "Prea multă benzină sau prea puțin aer. Poate strica în timp catalizatorul.|filtru de aer înfundat; injector care curge; supapă de vapori blocată deschisă; senzor de presiune sau de temperatură|filtrul de aer; miros de benzină; temperatura lichidului afișată corect",
            "Too much fuel or too little air. Over time it can damage the catalyst.|clogged air filter; leaking injector; purge valve stuck open; pressure or temperature sensor|air filter; fuel smell; plausible coolant temperature"),
        G("P0200 P0201 P0202 P0203", 2, "Comanda electrică a unui injector este întreruptă. Cilindrul respectiv poate să nu lucreze.|mufa injectorului; fir întrerupt; injector defect|mufa injectorului; rezistența lui față de celelalte două",
            "The electrical control of an injector is interrupted. That cylinder may not work.|injector connector; broken wire; faulty injector|injector connector; its resistance against the other two"),
        G("P0230", 2, "Circuitul pompei de benzină are o problemă. Motorul se poate opri sau nu mai pornește.|releu; siguranță; pompă; fir|siguranța și releul pompei; zumzetul scurt al pompei la punerea contactului",
            "The fuel pump circuit has a problem. The engine may stop or not start.|relay; fuse; pump; wiring|pump fuse and relay; the short pump hum when ignition is switched on"),
        G("P0261 P0262 P0264 P0265 P0267 P0268", 2, "Circuitul unui injector are o problemă: cilindrul respectiv poate primi benzină prea puțină sau deloc, iar motorul merge pe 2 cilindri, cu rateuri.|mufa injectorului desfăcută sau oxidată; fir rupt sau atins de motor; injector defect|mufa injectorului de pe cilindrul din cod; firele până la calculator; dacă motorul tremură tare, nu insista, ca să nu strici catalizatorul",
            "An injector circuit has a problem: that cylinder may get too little or no fuel and the engine runs on 2 cylinders, with misfires.|loose or corroded injector connector; broken or chafed wire; faulty injector|connector of the injector on the cylinder in the code; wires to the computer; if the engine shakes badly, do not keep driving, to protect the catalyst"),
        G("P0700", 1, "Calculatorul cutiei de viteze a găsit o eroare și a cerut aprinderea martorului de motor. Contează doar la Aygo cu cutie robotizată (MMT); detaliile sunt în calculatorul cutiei, nu în cel al motorului.|eroare memorată în calculatorul cutiei; ambreiaj robotizat care trebuie reînvățat; ulei sau senzor de cutie|dacă ai cutie manuală clasică, codul nu se potrivește: verifică iar; la MMT, calculatorul cutiei se citește la service, cu un tester Toyota",
            "The transmission computer found a fault and asked for the engine light. It only matters on an Aygo with the automated gearbox (MMT); the details are in the gearbox computer, not the engine one.|fault stored in the gearbox computer; automated clutch that needs relearning; gearbox oil or sensor|with a normal manual gearbox the code does not fit: check again; with MMT the gearbox computer is read at a workshop with a Toyota tester"),
        G("P0300 P0301 P0302 P0303", 3, "Un cilindru sau mai mulți nu ard corect benzina. Dacă martorul motor CLIPEȘTE, oprește cât mai repede: benzina nearsă distruge catalizatorul.|bujii uzate; bobină de aprindere; injector; aer fals; compresie mică|mută bobina pe alt cilindru: dacă eroarea se mută cu ea (P0301, P0302, P0303), bobina e defectă; bujiile; compresia",
            "One or more cylinders do not burn fuel correctly. If the engine light is FLASHING, stop as soon as it is safe: unburnt fuel destroys the catalyst.|worn spark plugs; ignition coil; injector; air leak; low compression|move the coil to another cylinder: if the fault follows it (P0301, P0302, P0303), the coil is bad; spark plugs; compression"),
        G("P0325 P0327 P0328", 1, "Senzorul care aude detonațiile nu dă semnal bun. Calculatorul reduce avansul, deci motorul poate trage mai slab.|mufă sau fir; șurubul senzorului strâns greșit; senzor defect|mufa senzorului; strângerea lui",
            "The knock sensor signal is not good. The computer retards ignition, so power may drop.|connector or wiring; wrong sensor bolt torque; faulty sensor|sensor connector; its tightening"),
        G("P0335 P0339", 3, "Semnalul de turație lipsește sau se întrerupe. Motorul se poate opri în mers.|mufă sau fir; senzor defect; coroană murdară ori lovită|mufa senzorului; dacă turația afișată cade la 0 cu motorul pornit; nu pleca la drum lung",
            "The engine speed signal is missing or interrupted. The engine may stall while driving.|connector or wiring; faulty sensor; dirty or damaged trigger wheel|sensor connector; whether displayed RPM drops to 0 with the engine running; avoid long trips"),
        G("P0340 P0341", 2, "Semnalul de poziție al arborelui cu came este greșit. Motorul poate porni greu.|mufă sau fir; senzor defect; lanț de distribuție întins|mufa senzorului; zgomotul de lanț; uleiul",
            "The camshaft position signal is wrong. The engine may start with difficulty.|connector or wiring; faulty sensor; stretched timing chain|sensor connector; chain noise; oil"),
        G("P0350 P0351 P0352 P0353", 2, "Circuitul unei bobine de aprindere este întrerupt. Motorul poate merge în doi cilindri.|mufa bobinei; bobină defectă; fir|mufa; schimbă bobina cu cea de la alt cilindru și recitește erorile",
            "An ignition coil circuit is interrupted. The engine may run on two cylinders.|coil connector; faulty coil; wiring|connector; swap the coil with another cylinder and read the faults again"),
        G("P0420", 1, "Catalizatorul nu mai curăță destul gazele. La Aygo 1.0 el nu e o oală separată sub mașină: e chiar în galeria de evacuare, lângă motor, sub scutul de tablă, de aceea nu se vede. Calculatorul îl judecă după sonda a doua (cea de după el): la un catalizator bun ea stă liniștită pe la 0,6–0,7 V; când sare mult și urmează prima sondă, catalizatorul reține puțin oxigen. Mașina merge normal și nu e urgent, dar cu martorul aprins pică ITP-ul. „În așteptare” înseamnă că a picat testul o dată; dacă îl pică și la următorul drum lung se aprinde martorul, dacă îl trece de câteva ori dispare singur.|catalizator îmbătrânit sau golit (frecvent la mașini de 15–20 de ani); scăpări de gaze la galerie sau la flanșa de după ea, care păcălesc sonda a doua; sonda a doua leneșă; rateuri sau amestec bogat rămase nereparate, care strică un catalizator nou|în ordinea costului: scăpările de gaze la galerie și la flanșă (pocnituri sau funingine la îmbinări); apoi sonda a doua; abia apoi catalizatorul (galeria cu catalizator sau unul universal montat după ea); repară întâi orice altă eroare; nu o șterge doar ca să dispară: revine la primul drum lung și testele mașinii o iau de la capăt, iar la ITP se vede că nu sunt terminate; după reparație o poți șterge din Diagnoză → SERVICE (parolă) → „Șterge erorile”, apoi fă un drum de 20 de minute ca mașina să refacă testul",
            "The catalyst no longer cleans the gases enough. On the Aygo 1.0 it is not a separate box under the car: it sits inside the exhaust manifold, next to the engine, under the heat shield, so it cannot be seen. The engine computer judges it by the second oxygen sensor (the one after it): with a good catalyst that sensor stays steady around 0.6–0.7 V; when it swings and follows the first sensor, the catalyst stores little oxygen. The car runs normally and it is not urgent, but with the warning light on it fails inspection. “Pending” means it failed the test once; if it fails again on the next long drive the light comes on, if it passes a few times it clears by itself.|aged or emptied catalyst (common at 15–20 years); exhaust leak at the manifold or the flange after it, which fools the second sensor; lazy second oxygen sensor; unrepaired misfires or rich mixture, which ruin even a new catalyst|cheapest first: exhaust leaks at the manifold and flange (ticking or soot at the joints); then the second sensor; only then the catalyst (manifold with catalyst, or a universal one fitted after it); fix any other fault first; do not clear it just to make it go away: it returns on the first long drive, the car's self-tests start over and an inspection sees them unfinished; after the repair clear it from Diagnosis → SERVICE (password) → “Clear faults”, then drive 20 minutes so the car repeats the test"),
        G("P0440 P0441 P0442 P0443 P0444 P0445 P0446 P0455 P0456", 1, "Sistemul care recuperează vaporii de benzină nu lucrează corect.|bușon de rezervor neînchis bine; supapa de vapori; furtun crăpat|strânge bușonul; furtunurile de la supapa de vapori; mufa ei",
            "The system that recovers fuel vapour does not work correctly.|loose fuel cap; purge valve; cracked hose|tighten the cap; purge valve hoses; its connector"),
        G("P0480 P0481", 3, "Comanda ventilatorului de răcire are o problemă. În trafic motorul se poate supraîncălzi.|releu; siguranță; motorul ventilatorului; fir|urmărește temperatura; siguranța și releul ventilatorului",
            "The cooling fan control has a problem. The engine may overheat in traffic.|relay; fuse; fan motor; wiring|watch the temperature; fan fuse and relay"),
        G("P0500", 2, "Calculatorul nu primește viteza mașinii corect.|senzor de viteză sau de roată; fir; legătura cu ABS|compară viteza din aplicație cu bordul; martorul ABS",
            "The computer does not receive the vehicle speed correctly.|speed or wheel sensor; wiring; link with ABS|compare speed in the app with the dashboard; ABS light"),
        G("P0504 P0571 P0724", 2, "Contactul pedalei de frână dă semnale care nu se potrivesc. Luminile de frână pot să nu se aprindă.|contactul pedalei; bec sau siguranță|luminile de frână, chiar acum; contactul pedalei",
            "The brake pedal switch signals disagree. The brake lights may not work.|pedal switch; bulb or fuse|brake lights, right now; pedal switch"),
        G("P0505 P0506 P0507 P0511", 1, "Motorul nu poate ține turația de ralanti cerută.|clapetă murdară; aer fals; valori neînvățate după schimbarea bateriei|curățarea clapetei; furtunurile de vacuum; în Istoric, stabilitatea ralantiului",
            "The engine cannot hold the requested idle speed.|dirty throttle; air leak; idle values not relearned after a battery change|throttle cleaning; vacuum hoses; idle stability in History"),
        G("P0513", 2, "Cheia nu este recunoscută de imobilizator.|cheia sau cipul ei; interferențe de la alte chei|altă cheie; îndepărtează celelalte chei cu cip",
            "The immobiliser does not recognise the key.|key or its chip; interference from other keys|another key; move other chip keys away"),
        G("P0560 P0562 P0563", 2, "Tensiunea din instalația electrică este în afara limitelor.|baterie uzată; alternator; borne slăbite sau oxidate; curea|tensiunea cu motorul pornit: normal cam 13,5–14,8 V; bornele; cureaua",
            "Electrical system voltage is out of limits.|worn battery; alternator; loose or corroded terminals; belt|voltage with the engine running: normally about 13.5–14.8 V; terminals; belt"),
        G("P0600 P0601 P0604 P0605 P0606 P0607 P0657", 2, "Calculatorul motorului a găsit o problemă internă.|tensiune slabă în trecut; umezeală la mufă; calculator defect|bateria și masele; șterge o dată și vezi dacă revine; apoi service",
            "The engine computer found an internal problem.|past low voltage; moisture in the connector; faulty computer|battery and grounds; clear once and see if it returns; then a workshop"),
        G("P0617", 2, "Semnalul demarorului rămâne activ când nu trebuie.|releul demarorului; contactul cheii|releul; dacă demarorul se aude după pornire, oprește motorul",
            "The starter signal stays active when it should not.|starter relay; ignition switch|relay; if you hear the starter after starting, stop the engine"),
        G("U0100 U0101 U0121 U0129 U0131 U0151 U0155", 2, "Două calculatoare din mașină nu mai comunică între ele.|baterie slabă; siguranță; mufă sau fir; calculatorul respectiv|bateria; siguranțele; martorii aprinși în bord",
            "Two computers in the car no longer communicate.|weak battery; fuse; connector or wiring; the computer itself|battery; fuses; warning lights on the dashboard")
    )
    private val DUPA = HashMap<String, G>().apply { for (g in L) for (c in g.coduri.split(' ')) put(c, g) }
    private val GENERAL = G("", 2, "Codul nu are o explicație verificată în aplicație, așa că nu ghicesc.|—|notează codul și momentul în care apare; caută-l în manualul Toyota pentru Aygo din 2006; dacă martorul clipește sau mașina merge rău, oprește în siguranță",
        "The app has no verified explanation for this code, so it does not guess.|—|note the code and when it appears; look it up in the Toyota manual for the 2006 Aygo; if the light flashes or the car runs badly, stop safely")

    fun cunoscut(cod: String) = cod in DUPA
    /** Ce se verifica de obicei la fiecare grupa, pentru codurile fara explicatie (nu se ghiceste piesa). */
    private fun verificariGrupa(cod: String, ro: Boolean): List<String> {
        val c = cod.uppercase()
        val (a, b) = when {
            c.startsWith("U") -> "bateria și bornele; siguranțele; mufele calculatoarelor" to "battery and terminals; fuses; computer connectors"
            c.startsWith("B") || c.startsWith("C") -> "martorii aprinși pe bord; se citește cu un tester care vede și celelalte calculatoare (ABS, airbag)" to "warning lights on the dashboard; read with a tester that also sees the other computers (ABS, airbag)"
            !c.startsWith("P") -> "" to ""
            else -> when (c.getOrNull(2)) {
                '0', '1', '2' -> "corecția de benzină (STFT+LTFT) în Motor; furtunurile de vacuum, pentru aer fals; mufele senzorilor de pe admisie" to "fuel correction (STFT+LTFT) in Engine; vacuum hoses, for air leaks; intake sensor connectors"
                '3' -> "bujiile și bobinele (le poți schimba între cilindri ca să vezi dacă eroarea se mută); mufele bobinelor; dacă martorul clipește, nu insista" to "spark plugs and coils (swap them between cylinders to see if the fault follows); coil connectors; if the light flashes, do not keep driving"
                '4' -> "scăpări de gaze la evacuare; bușonul rezervorului; furtunurile supapei de vapori" to "exhaust leaks; fuel cap; purge valve hoses"
                '5' -> "viteza din aplicație față de bord; curățenia clapetei; tensiunea în mers" to "speed in the app against the dashboard; throttle cleanliness; voltage while driving"
                '6' -> "bateria și masele motorului; umezeală la mufele calculatorului" to "battery and engine grounds; moisture at the computer connectors"
                '7', '8', '9' -> "doar la cutia robotizată (MMT): se citește calculatorul cutiei la service" to "only with the automated gearbox (MMT): the gearbox computer is read at a workshop"
                else -> "" to ""
            }
        }
        return (if (ro) a else b).split(';').map { it.trim() }.filter { it.isNotEmpty() }
    }
    fun pentru(cod: String, ro: Boolean): Detaliu {
        if (cod !in DUPA) {
            val a = (if (ro) GENERAL.ro else GENERAL.en).split('|')
            val grupa = (if (ro) "Grupa codului, după standard: " else "Group of the code, by the standard: ") + Dtc.grupa(cod, ro) + ". "
            return Detaliu(GENERAL.grav, grupa + a[0], emptyList(), verificariGrupa(cod, ro) + a[2].split(';').map { it.trim() }.filter { it.isNotEmpty() && it != "—" })
        }
        val g = DUPA.getValue(cod)
        val a = (if (ro) g.ro else g.en).split('|')
        fun l(s: String) = s.split(';').map { it.trim() }.filter { it.isNotEmpty() && it != "—" }
        return Detaliu(g.grav, a[0], l(a[1]), l(a[2]))
    }
    internal fun verificaTexte() { for (g in L + GENERAL) for (s in listOf(g.ro, g.en)) require(s.split('|').size == 3) { g.coduri } }
}

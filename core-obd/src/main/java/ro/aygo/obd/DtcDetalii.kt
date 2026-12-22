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
        G("P0420", 1, "Catalizatorul nu mai curăță destul gazele. Mașina merge, dar poate pica la ITP.|catalizator îmbătrânit; scăpări la evacuare; sonda a doua; rateuri sau amestec bogat rămase nereparate|scăpările la evacuare; repară întâi orice altă eroare; testul catalizatorului din Raport",
            "The catalyst no longer cleans the gases enough. The car runs, but may fail inspection.|aged catalyst; exhaust leak; second oxygen sensor; unrepaired misfires or rich mixture|exhaust leaks; fix any other fault first; the catalyst test in the Report"),
        G("P0440 P0441 P0442 P0443 P0446 P0455 P0456", 1, "Sistemul care recuperează vaporii de benzină nu lucrează corect.|bușon de rezervor neînchis bine; supapa de vapori; furtun crăpat|strânge bușonul; furtunurile de la supapa de vapori; mufa ei",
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
    fun pentru(cod: String, ro: Boolean): Detaliu {
        val g = DUPA[cod] ?: GENERAL
        val a = (if (ro) g.ro else g.en).split('|')
        fun l(s: String) = s.split(';').map { it.trim() }.filter { it.isNotEmpty() && it != "—" }
        return Detaliu(g.grav, a[0], l(a[1]), l(a[2]))
    }
    internal fun verificaTexte() { for (g in L + GENERAL) for (s in listOf(g.ro, g.en)) require(s.split('|').size == 3) { g.coduri } }
}

# AYGO OBD DASHBOARD – AOD-01

Aplicație Android nativă pentru Toyota Aygo 1.0 (2006) și tableta AX503: date live, diagnoză, istoric și radio online. Fără cont, abonament sau server. Comunică direct cu adaptorul.

## Module

| Modul | Ce face |
|---|---|
| `core-obd` | PID-uri, citirea răspunsurilor, comenzile ELM327, codurile de eroare, legăturile Bluetooth clasic (SPP), Bluetooth LE și Wi-Fi |
| `core-data` | SQLite: `trips`, `samples`, `dtc_history`, `radio_stations`; export CSV, copie și restaurare |
| `core-audio` | Motorul radio din Radio Vintage, independent de OBD |
| `feature-analytics` | Grafic cu mai multe serii, ralanti, încălzire, corecții, tensiune |
| `app` | Ecranele, setările, serviciul OBD, pornirea cu mașina |

Două servicii separate: `ObdService` și `RadioService`. Dacă unul cade, celălalt merge mai departe.

## Siguranță

- Elm.kt are o listă de comenzi permise. Orice altceva e refuzat înainte să ajungă la mașină.
- Singura comandă care modifică ceva în mașină este `04` (ștergerea erorilor). Se trimite doar după două confirmări, cu motorul oprit.
- Canalele Bluetooth cunoscute ca fiind pentru rescrierea softului adaptorului nu sunt folosite.
- Ce nu oferă mașina apare `N/A`. Consumul și distanța sunt estimate: consumul se calculează din aerul aspirat, cu umplere presupusă 80 % dacă nu există debitmetru.
- Cu contactul luat, citirea se oprește după 1 minut sub pragul de tensiune (implicit 12,0 V) sau după 10 minute în orice caz.

## Construire

`bash construieste.sh` produce `AygoDashboard.apk`. Folosește Java 8, Python, `unelte/kotlinc` și uneltele și cheia din `../radio-vintage/unelte`. Păstrează cheia `cheie.jks`: fără ea aplicația nu se mai poate actualiza peste cea instalată.

`bash teste.sh` rulează testele modulului OBD pe calculator.

Fișierele Gradle sunt puse pentru deschiderea în Android Studio, dar **nu au fost încercate**: pe acest calculator nu există Android Studio.

## Instalare

`adb install -r AygoDashboard.apk`

## Simulator (numai pentru teste)

`python unelte/simulator.py k` sau `can`, apoi `adb reverse tcp:35000 tcp:35000`, iar în aplicație Adaptor → Wi-Fi → `127.0.0.1:35000`. Aplicația nu conține date simulate.

## Fișiere pe tabletă

În `/sdcard/Android/data/ro.aygo.dashboard/files/`: `obd-jurnal.txt`, `export/`, copiile bazei de date și `jurnal.txt` (radio). Se șterg odată cu aplicația.

## Service, kilometri, benzină, sigle

- `Comenzi.kt`: tot ce schimbă ceva în mașină stă după parolă, (i) și două confirmări. Acum: numai ștergerea erorilor (serviciul 04).
- `Registru.kt`: kilometraj, trip și benzină estimate din viteză și consum; mașina nu le trimite.
- `Embleme.kt` + `unelte/sigle.py`: siglele posturilor (adrese din radio-browser.info), descărcate o dată, cel mult 300 KB.

## Licențe

Codul este scris pentru acest proiect. Biblioteca standard Kotlin: Apache-2.0. Lista de posturi: radio-browser.info. Nu s-a folosit cod din AndrOBD (GPL-3.0), OBDvis (Apache-2.0) sau miskibin/obd2-dashboard (fără licență).

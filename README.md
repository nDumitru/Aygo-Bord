# Aygo Bord (AOD-01)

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

## Ce știe mașina (Aygo 1.0, 2006, probat 23.12.2026)

- Linia K, ISO 9141-2 (ATSP3), 10,4 kbit/s; ~250 ms pe citire, deci ~4 valori pe secundă. Toate reglajele adaptorului dau la fel, așa că rămâne cel obișnuit.
- 18 citiri standard; nu răspunde la 0A (erori permanente) și 0902 (VIN). Calibrare 10H02201, CVN 44647E92.
- Citiri Toyota (mod 21): 2100–217F repetă modul 01; în plus B0, C0, D1, D3, E0, E1, E4, E5, E8, E9, EB, EF. Le decodează aplicația singură, în mers (`Invatare.kt`, `Corelare`).
- ABS, airbag, bord și celelalte module nu răspund prin ELM327 pe priza OBD.
- Pentru laptop (Aygo OBD pentru Windows 1.3+): după fiecare drum aplicația scrie în `files/sincron/` drumurile (`drum_<id>.csv`), citirile Toyota (`toyota.tsv`) și erorile (`erori.tsv`); laptopul le ia singur prin cablu (adb), doar citind.
- Benzina și kilometrajul nu vin prin OBD: le ține `Registru.kt`. Rezervor 35 L, în bord 6 linii; km rămași din consumul mediu al drumurilor. Plinul și alimentarea parțială („Am pus litri”, de pe bon) se scriu din Registru.

## Funcții de diagnoză

- **Învățare completă** (la prima scanare): încearcă toate liniile, ce comenzi tac și ce citiri Toyota există; ține minte profilul.
- **Test viteză**: alege cel mai rapid reglaj al adaptorului care nu pierde răspunsuri.
- **Raport**, **Scanare module (doar citire)**: cu cerc de progres, timp trecut și rămas.
- **Doar ascultare**: tableta ascultă ce întreabă alt program (de ex. Techstream, pe un cablu Y) și nu trimite nimic.
- **Comunicare**: ce comenzi primesc răspuns, de câte ori, în cât timp, și ce a învățat despre citirile Toyota.
- **Tendințe** (Istoric → Tendințe): drum cu drum, încărcarea bateriei în mers, corecția de benzină, consumul, ralantiul la cald,
  stabilitatea lui și timpul de încălzire; media pe 30 de zile, cât se schimbă pe lună și dreapta de tendință pe grafic.
  Fiecare are verdict (bine / de urmărit / de verificat) și explicația, ca să vezi din timp o baterie, un termostat sau o sondă care slăbesc.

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

`python unelte/emulator_aygo.py jurnal.log` (răspunsurile reale ale mașinii, linia K, citiri Toyota, mod ascultare), apoi `adb reverse tcp:35000 tcp:35000`, iar în aplicație Adaptor → Wi-Fi → `127.0.0.1:35000`. La sfârșit: „Revino la adaptorul …”, „Uită ce a învățat despre mașină” și șterge drumurile de probă. Aplicația nu conține date simulate.

## Fișiere pe tabletă

În `/sdcard/Android/data/ro.aygo.dashboard/files/`: `obd-jurnal.txt`, `export/`, copiile bazei de date și `jurnal.txt` (radio). Se șterg odată cu aplicația.

## Service, kilometri, benzină, sigle

- `Comenzi.kt`: tot ce schimbă ceva în mașină stă după parolă, (i) și două confirmări. Acum: numai ștergerea erorilor (serviciul 04).
- `Registru.kt`: kilometraj, trip și benzină estimate din viteză și consum; mașina nu le trimite.
- `Embleme.kt` + `unelte/sigle.py`: siglele posturilor (adrese din radio-browser.info), descărcate o dată, cel mult 300 KB.

## Licențe

Codul este scris pentru acest proiect. Biblioteca standard Kotlin: Apache-2.0. Lista de posturi: radio-browser.info. Nu s-a folosit cod din AndrOBD (GPL-3.0), OBDvis (Apache-2.0) sau miskibin/obd2-dashboard (fără licență).

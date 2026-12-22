# Jurnal de teste

## Cu simulator, pe tabletă (20.12.2026)

| Test | Rezultat |
|---|---|
| 56 de verificări ale protocolului | trecut |
| Date live pe linie K (ISO 14230) | trecut, ~10 citiri/s în simulator |
| Date live pe CAN, mai multe PID-uri odată | trecut |
| Coduri, cadru înghețat, teste interne | trecut |
| Ștergere: refuzată cu motorul pornit, două confirmări cu motorul oprit, istoricul rămâne | trecut |
| Legătură ruptă: reconectare singură | trecut |
| Adaptor blocat: detectat, reconectare singură | trecut |
| Contact luat, repaus sub pragul de tensiune, trezire la deschiderea aplicației | trecut |
| Copie și restaurare a istoricului, export CSV | trecut |
| Procesor cu radio și OBD pornite | ~20 % dintr-un nucleu (din 4) |
| Motor prea cald: avertizare pe ecran | trecut (sunetul nu a fost verificat după ureche) |
| Română / engleză | trecut |
| Radio în același timp cu OBD | trecut |

Simulatorul arată că aplicația funcționează, **nu** că modulul ZUS e compatibil. Simulatorul merge prin rețea: legătura Bluetooth cu un adaptor real nu a fost testată.

## Modulul ZUS – de completat la mașină

| Întrebare | Rezultat |
|---|---|
| Nume și adresă Bluetooth | VHM-ble 00:00:00:34:33:33 (folosit), VHM-classic 00:00:00:33:33:33 (neîncercat) |
| Tip: clasic / LE / ambele | ambele; aplicația merge prin LE, fără PIN și fără cont |
| Servicii LE | fff0 (fff1 notificare, fff2 scriere) |
| Răspuns la ATZ / ATI | ELM327 v1.5 |
| Protocolul mașinii | ISO 9141-2 |
| PID-uri acceptate | 01 03–07 0B–0F 11 13 14 15 1C 20 21 |
| Viteza de citire | ~4 citiri/s |

## Rezultate pe mașină (20.12.2026, pe loc, motor pornit)

- Date live, recunoaștere motor pornit, scanare (0 erori), raport: trecut.
- Benzină și kilometraj: 012F, 01A6, 2128, 2129, bord la adresa 60 (ISO/KWP): NO DATA. Adresa 60 e presupusă.
- Serviciul Toyota 21 răspunde la motor: D1, D3 (= „0H022”), E1, E4, E5, E8, E9, EB, EF; sensul celorlalte e necunoscut.
- Corecție rapidă +15…18 % la 59–66 °C, apoi normală la cald: de urmărit.
- Neîncercat: motor oprit / cheie scoasă, ștergerea erorilor, drum (distanță, trip, benzină estimată), repornirea tabletei.

## Cheia, simulată pe tabletă (20.12.2026)

- Curent pus: sigla, apoi bordul și radioul. Curent luat: radio și OBD oprite, sigla pe negru, ecran stins, timpul de stingere pus la loc: trecut.
- Cădere scurtă de curent, ca la demaraj: radioul și OBD rămân pornite.
- Pe tabletă: ecranul de blocare dezactivat, permisiunea WRITE_SETTINGS dată aplicației, pornirea automată oprită în Radio Vintage.
- Radio pe E (din jurnalul Radio Vintage): 128 kbit/s avea 2 pauze până la ~25 s rezervă; acum pornește de la 25 s și crește spre 45 s. Neverificat încă pe SIM în noua aplicație.

## La mașină, în ordine

1. Mașina parcată afară, frâna de mână trasă.
2. Modulul ZUS în priza OBD. Contactul pus, motorul oprit.
3. Aplicația ZUS închisă și Bluetooth oprit pe telefon: modulul acceptă un singur aparat.
4. În Aygo Dashboard: ALEGE ADAPTOR, apoi modulul din listă (cele probabile au ★).
5. Se așteaptă „OBD: OK”. Dacă nu apare, se citește jurnalul conexiunii.
6. Diagnoză → Scanează. Codurile se notează, nu se șterg.
7. Motorul pornit: turația, temperatura și tensiunea se compară cu bordul.
8. Contactul luat: apare „CONTACT LUAT”, apoi repaus.
9. Contactul pus din nou: se reconectează.
10. Drum scurt, tableta fixată, fără atingerea ei în mers. Apoi Istoric: distanța se compară cu bordul.

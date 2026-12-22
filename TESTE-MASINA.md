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
4. În Aygo Bord: ALEGE ADAPTOR, apoi modulul din listă (cele probabile au ★).
5. Se așteaptă „OBD: OK”. Dacă nu apare, se citește jurnalul conexiunii.
6. Diagnoză → Scanează. Codurile se notează, nu se șterg.
7. Motorul pornit: turația, temperatura și tensiunea se compară cu bordul.
8. Contactul luat: apare „CONTACT LUAT”, apoi repaus.
9. Contactul pus din nou: se reconectează.
10. Drum scurt, tableta fixată, fără atingerea ei în mers. Apoi Istoric: distanța se compară cu bordul.
11. Scanare module (Setări → OBD → Scanare module), contactul pus, mașina pe loc: 5–8 minute. Rezultatul rămâne în `rapoarte/scanare_*.txt`.
12. Contactul luat 3 secunde și pus la loc: o singură reconectare, fără două căutări în paralel (se vede în jurnalul conexiunii).
13. Adaptorul scos din priză cu motorul pornit: bara arată că nu mai e legătură, ecranul rămâne fluid, revine singur când îl pui la loc.
14. Sigla la pornire (2,5 s): în jurnal, căutarea adaptorului pornește în timpul siglei.

## Actualizare și radio (se pot face și acasă)

- Două apăsări rapide pe „Actualizare aplicație”: apare „Actualizarea e deja în curs”, o singură descărcare.
- Wi-Fi oprit în mijlocul descărcării: apare eroare, fișierul neterminat se șterge, aplicația rămâne cea veche.
- După actualizare rămân setările, adaptorul ales, favoritele, registrul și egalizatorul.
- Trei posturi schimbate repede cu ►: interfața nu se blochează; un post care nu răspunde e sărit.

## La drum (după primele probe)

- Drum lung (peste 30 min): fără blocări; în Istoric, distanța și durata se compară cu bordul mașinii.
- La alimentare: „Am făcut plinul” cu litrii de la pompă. De la al doilea plin, aplicația își corectează singură consumul estimat; se compară bara de combustibil cu acul din bord.
- Pornire la rece (motorul stat o noapte): temperatura lichidului crește normal, fără avertizare de turație mare la rece decât dacă chiar se turează.
- Tableta repornită în mașină: bordul se deschide singur și se reconectează.
- Ștergerea erorilor (doar dacă e nevoie): Diagnoză → scanare, se notează codurile, apoi ștergerea cu parola și confirmarea; o nouă scanare după un drum scurt arată dacă revin.
- În jurnal (Salvează jurnalul): dacă apare „nu raspund, le sar 5 min”, PID-ul respectiv nu e citit de mașină și poate fi scos de pe bord.

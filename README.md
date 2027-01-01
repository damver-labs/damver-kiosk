[![Damver Kiosk: aan als jij er bent](docs/pagina.webp)](https://damver-labs.github.io/damver-kiosk/)

# Damver Kiosk

Zet je dashboard schermvullend op een Android-tablet. Is de kamer leeg, dan gaat het scherm uit. Voor Android 10 en nieuwer, nog een testversie.

**[Probeer de demo](https://damver-labs.github.io/damver-kiosk/demo/)** · [Download](https://github.com/damver-labs/damver-kiosk/releases/latest)

*In English: Damver Kiosk shows your web dashboard full screen on an Android tablet and turns the screen off when nobody is around. Free to use, source available, no modified versions. The app is in Dutch.*

## Het blijft gewoon jouw tablet

Zin in een film? Druk op de thuisknop. Zet je daarna het scherm uit, dan staat je dashboard weer klaar.

De app doet dit nooit:

- je tablet op slot zetten
- je startscherm vervangen
- helderheid of geluid van de tablet verstellen
- beheerder worden van je tablet

`test/test.sh` controleert dat bij elke bouw. Haal je de app eraf, dan is alles weg.

## Alles in te stellen

| | |
|---|---|
| ![Instellingen: dashboard](docs/beeld/app-dashboard.webp) | ![Instellingen: scherm en licht](docs/beeld/app-licht.webp) |
| **Meer dashboards.** Elk adres op een eigen regel, wisselen met twee vingers. | **Gedimd in het donker.** Met een eigen nachtstand, en uit als het lang genoeg donker is. |
| ![Instellingen: aanwezigheid](docs/beeld/app-aanwezig.webp) | ![Instellingen: blijven draaien](docs/beeld/app-blijf.webp) |
| **Wakker als je binnenkomt.** De camera ziet beweging, of alleen een gezicht. | **Na een herstart terug.** Met een waarschuwing als de accu leegraakt. |

## Zo weinig ziet de app

![Een lopend mens in 32 bij 24 grijze vakjes](docs/camera.webp)

Beelden blijven in het geheugen van de tablet en worden niet bewaard. Buiten het dashboard staat de camera uit.

## Home Assistant en beheer op afstand

- **Home Assistant:** vul het adres van je MQTT-server in en de tablet meldt zich vanzelf aan, met licht, accu, aanwezigheid, scherm, uitspreken en meer.
- **Beheerpagina:** `http://<adres van de tablet>:2424`, alleen in je eigen netwerk en met pincode. Hier kies je ook een stem en zet je een nieuwe versie op de tablet.

## Bediening

- Drie, vier of vijf vingers (instelbaar) 2 tellen stilhouden, waar dan ook: instellingen (kan ook met de hoek rechtsboven of via de meldingenbalk)
- Vanaf de bovenrand omlaag trekken: verversen
- Vlot opzij vegen met twee vingers: volgend of vorig dashboard

## Zo zit het in elkaar

| Bestand | Wat |
|---|---|
| `Dienst.java` | het hart: blijft draaien, beslist over scherm, aanwezigheid, Home Assistant |
| `Scherm.java` | het dashboard (WebView), vegen, helderheid van dit ene venster |
| `InstScherm.java` / `Inst.java` | instellingen; een nieuwe instelling is een regel in `Inst.VELDEN` |
| `Kijker.java` | camera: beweging en gezicht, beelden blijven in het geheugen |
| `Mqtt.java` | kleine MQTT-client, meldt de tablet vanzelf aan bij Home Assistant |
| `Web.java` + `beheer.html` | beheerpagina op poort 2424, alleen eigen netwerk en met pincode |
| `docs/` | promotiepagina en beelden; `docs/demo/` is de demo |
| `test/demo.py` | zet de instellingen en de beheerpagina uit de app in de demo, draait mee met elke bouw |
| `test/openbaar.sh` | zoekt naar privégegevens en losse eindjes voor je iets openbaar zet |
| `Bijwerken.java` | nieuwe versie via de beheerpagina; kan alleen deze app zelf bijwerken |
| `Kern.java` | rekenwerk, getest in `test/KernTest.java` |

## Bouwen

`./bouw.sh && test/test.sh` geeft `uit/damver-kiosk.apk`. Het versienummer staat in `VERSIE`; de site en de demo nemen dat over. De Android-gereedschappen staan in `/opt/android-bouw`, of in de map die je in `ANDROID_BOUW` zet. De sleutel staat in `_los/` en gaat nooit naar GitHub. Zonder die sleutel kan een update niet over de oude app heen.

## Gebruiken, niet aanpassen

De code is openbaar om te lezen en na te kijken. Het is geen open source, want aanpassen mag niet. De [PolyForm Strict-licentie 1.0.0](LICENSE) geldt, met één verruiming van de maker:

> Additional permission: you may also use the unmodified software for commercial purposes, for example in your office or shop. All other terms of the PolyForm Strict License 1.0.0 stay in force.

- **Mag wel:** de app gratis gebruiken, thuis en op je werk, en de link delen.
- **Mag niet:** aangepaste versies maken, of de app zelf aanbieden of verkopen.
- **Geen garantie:** je gebruikt de app op eigen risico.

Het lettertype op de website, Bricolage Grotesque, heeft een [eigen licentie](docs/beeld/bricolage-OFL.txt). De app zelf bevat geen code van anderen.

## Privacy en veiligheid

- De app stuurt niets naar de maker. Er zit geen reclame, account of meetsoftware in.
- Hij praat alleen met de adressen die jij invult. Kies je een stem die via internet werkt, dan gaat de uit te spreken tekst naar de maker van die stem.
- De beheerpagina gebruikt gewoon http. Gebruik hem alleen in een netwerk dat je vertrouwt en zet er geen poort voor open op je router.
- Hangt de tablet ergens waar anderen komen, vertel dan dat de camera meekijkt. In een bedrijf gelden daar regels voor.
- Lek gevonden? Meld het via het tabblad Security, niet in een openbaar bericht.

Echte bestanden zijn ondertekend met dit certificaat (SHA-256):
`80ed2f78930d9040bff8c7ad494405c439a9ad27893611fc8f7e2080f70079ba`

## Meedoen

Een fout of idee? Maak een issue. Zet er geen adressen, wachtwoorden of schermfoto's van je eigen huis in. Aangepaste code kan ik door de licentie niet aannemen.

Damver Kiosk is een hobbyproject en is niet verbonden aan Home Assistant, Google of Xiaomi. Die namen zijn van hun eigenaars.

# Sprint Dash

Dashboard-App für die Triumph Sprint ST 1050 auf einem Android-Handy (Querformat) mit ELM327-Bluetooth-Adapter am Diagnosestecker.

## Bedienung
- **Lange auf den Bildschirm drücken** → Menü: OBD-Adapter wählen, Ganganzeige anlernen, Demo-Modus, Akzentfarbe, Trip zurücksetzen, Diagnose-Scan, Log teilen, Helligkeit.
- **Demo-Modus**: simulierte Fahrt zum Ausprobieren ohne Motorrad.
- **Ganganzeige**: Die Sprint hat keinen Gangsensor. Der Gang wird aus km/h pro 1000 U/min berechnet und muss einmal angelernt werden (pro Gang ein paar Sekunden gleichmäßig fahren). Bei gezogener Kupplung, im Stand und unter ~1400 U/min zeigt die Anzeige „–“.

## OBD
- Diagnosestecker: Staufach vorne rechts.
- Die App probiert mehrere K-Line-Varianten (KWP2000 Fast-Init mit Standard- und physikalischer Adressierung, 5-Baud-Init, ISO 9141) und schreibt alles ins Log.
- Liefert das Steuergerät keine Geschwindigkeit, wird GPS benutzt.
- **Diagnose-Scan** fragt zusätzlich Hersteller-Kennungen (Dienst 21) ab. Das Log über „OBD-Log teilen“ verschicken, um Triumph-spezifische Werte (z. B. Leerlaufschalter) zu finden.

## Build
GitHub Actions baut bei jedem Push auf `main` eine APK und legt sie im Release **„neueste“** ab. Die Schrift Saira (SIL Open Font License) wird beim Build von Google Fonts geladen.

# Mail (JaaHu) 0.6.0

Eigenes E-Mail-Programm im Unified-Look für **Linux (Bazzite)** und **Android**, aus einem gemeinsamen Kotlin-Projekt (Compose Multiplatform).

## Was Version 0.1.0 kann

- **Konten:** Gmail, Infomaniak und beliebige andere IMAP/SMTP-Postfächer, beliebig viele.
- **Alle Konten** zusammen: Posteingang, Ungelesen, Markiert. Dazu alle Ordner je Konto mit Zähler für ungelesene Mails.
- **Lesen:** Absender, Empfänger, Datum, Text und Anhänge. Anhänge landen unter *Downloads/JaaHu* und lassen sich direkt öffnen.
- **Schreiben, Antworten, Allen antworten, Weiterleiten:** Absender-Konto wählbar, mit Anhängen.
- **Aktionen:** markieren, gelesen/ungelesen, archivieren, löschen (in den Papierkorb).
- **Suche und Filter:** Ungelesen, Markiert, Anhänge, pro Konto.
- **PC:** Tabs oben (Mail im eigenen Tab per Doppelklick oder über das Tab-Symbol), Ordner ein-/ausblendbar.
- **Handy:** Ordner im Seitenmenü, Leseansicht, schwebender „Schreiben“-Knopf. Die Zurück-Taste funktioniert.
- **Vier Designs:** Hell, Dunkel, Warm, Nachtblau. Umschalten unter *Einstellungen*.
- Holt alle 3 Minuten automatisch neue Mails, solange die App offen ist.
- Passwörter werden **verschlüsselt nur auf dem Gerät** gespeichert (Android-Keystore bzw. Schlüsseldatei am PC).

## Neu in 0.6.0

- Neuer Name **„Mail“** und neues App-Icon (weißer Brief mit türkisem Papierflieger)
- Neues Design **Blau** mit türkisen Akzenten (Standard); Hell und Dunkel ebenfalls mit Türkis. Warm und Nachtblau entfallen.
- Technisch bleibt alles beim Alten (Paketname, Ordner, Updates), Konten bleiben erhalten.

## Neu in 0.5.0

- **Konten sichern:** Einstellungen → „Konten sichern“ → Exportieren speichert alle Konten (mit Passwörtern) und Einstellungen als `JaaHu-Konten.jaahu`, verschlüsselt mit einem selbst gewählten Passwort (AES-256-GCM). Importieren liest die Datei wieder ein – auch am PC bzw. auf einem anderen Gerät.

## Neu in 0.4.0

- Push (Dauer-Verbindung) wieder entfernt – führte zu Abstürzen nach dem Update und zur Warnung von Play Protect.
- Stattdessen einstellbar: **jede Minute / alle 5 / alle 15 Minuten** nach neuen Mails sehen. Ruht das Handy, bremst Android auf etwa alle 10–15 Minuten.
- Signaturschlüssel liegt jetzt geheim bei GitHub (Secrets `JAAHU_KEYSTORE`, `JAAHU_KEY_PASSWORD`).

## Neu in 0.3.0

- **Push am Handy:** neue Mails kommen in Sekunden (IMAP IDLE), auch bei geschlossener App. Android zeigt dafür eine kleine Dauer-Benachrichtigung (in den Einstellungen abschaltbar). Die Prüfung alle 15 Minuten bleibt als Reserve.
- **Benachrichtigungen:** eine pro Mail (gebündelt) mit **Spam · Löschen · Antworten**; Antworten direkt aus der Benachrichtigung. Tippen öffnet genau diese Mail.
- **Liste springt nach oben**, sobald neue Mails da sind (Handy und PC).
- **Mails im Darkmode:** HTML-Mails werden im dunklen Design abgedunkelt (Einstellung: Wie Design / Immer dunkel / Immer hell). In der Mail: „Original anzeigen“.

## Neu in 0.2.0

- **Bilder in Mails** (PC und Handy): eingebettete Bilder und Bilder aus dem Internet; Zählpixel werden ausgeblendet. In den Einstellungen abschaltbar („Bilder aus dem Internet laden“).
- **Letzte Mails sofort da:** Beim Start stehen die Mails der letzten Sitzung sofort in der Liste, neue werden im Hintergrund abgerufen.
- **Benachrichtigungen:** PC, solange JaaHu offen ist; Handy etwa alle 15 Minuten auch bei geschlossener App.
- **Handy ohne untere Leiste:** Ordner und Einstellungen im Seitenmenü (Wischen nach rechts oder ☰).
- **Gesten am Handy:**
  - Mail nach links wischen → Archivieren (einstellbar)
  - Mail nach rechts wischen → Seitenmenü (oder eigene Aktion einstellen)
  - Mail lange drücken → Schnellmenü (Antworten, Weiterleiten, Markieren, Archivieren, Löschen)
  - Liste nach unten ziehen → neue Mails abrufen
  - Auf die Überschrift tippen → nach oben springen
  - Beim Lesen nach links/rechts wischen → nächste/vorige Mail
  - Beim Lesen mit zwei Fingern zoomen → Schriftgröße
  - Doppeltipp auf den Betreff → Mail markieren

## Grenzen (kommt später)

- HTML-Mails werden als Text mit Bildern angezeigt, ohne die genaue Formatierung des Absenders.
- PC: keine Benachrichtigungen, wenn JaaHu geschlossen ist.
- Pro Ordner werden die neuesten 100 Mails geladen, für „Alle Konten“ je Konto die neuesten 60.
- Entwürfe werden noch nicht gespeichert.
- Kontakte und Kalender gibt es noch nicht.

---

## Bauen

### Weg A – Android Studio (wie bei deinen anderen Apps)

1. ZIP entpacken und den Ordner **JaaHu** in Android Studio öffnen (*File → Open*). Gradle lädt beim ersten Mal alles herunter, das dauert ein paar Minuten.
2. **Android-App:** oben die Konfiguration **composeApp** wählen und starten, oder *Build → Build APK(s)*.
   Die App ist mit einem geheimen Schlüssel signiert (GitHub-Secrets `JAAHU_KEYSTORE` und `JAAHU_KEY_PASSWORD`). Spätere Versionen lassen sich darüber installieren, ohne vorher zu deinstallieren.
3. **PC-Version testen:** rechts das Gradle-Fenster öffnen → *JaaHu → composeApp → Tasks → compose desktop → **run***. JaaHu startet dann direkt als Fenster.

### Weg B – GitHub baut alles automatisch (ohne Einrichtung am PC)

1. Projekt in ein (privates) GitHub-Repository hochladen.
2. Unter *Actions* läuft **„JaaHu bauen“** automatisch an, oder du startest es mit *Run workflow*.
3. Nach ca. 10 Minuten stehen unten beim Lauf zwei Downloads bereit:
   - **JaaHu-Android-0.1.0** → die APK
   - **JaaHu-Linux-0.1.0** → `JaaHu-linux-0.1.0.tar.gz` für Bazzite

### Linux-Programm selbst bauen

```bash
./gradlew :composeApp:createDistributable
```
Ergebnis: `composeApp/build/compose/binaries/main/app/JaaHu/`. Java ist schon mit drin, auf Bazzite muss nichts extra installiert werden.
Zum Bauen braucht der Rechner ein JDK 17 oder neuer **mit jpackage**. Falls Android Studio „jpackage not found“ meldet, unter *Settings → Build Tools → Gradle → Gradle JDK* ein vollständiges JDK wählen (z. B. per *Download JDK… → Temurin 21*).

## Auf Bazzite installieren

Aus dem GitHub-Paket:
```bash
mkdir -p ~/JaaHu-paket && tar xzf JaaHu-linux-0.1.0.tar.gz -C ~/JaaHu-paket
~/JaaHu-paket/install-bazzite.sh
```
Oder nach dem eigenen Bauen im Projektordner:
```bash
./linux/install-bazzite.sh
```
JaaHu liegt dann in `~/.local/opt/JaaHu` und steht im Startmenü. Root-Rechte oder rpm-ostree sind nicht nötig.
Für ein Update führst du das Skript mit der neuen Version einfach noch einmal aus. Entfernen: `./install-bazzite.sh --deinstallieren`.

## Konten einrichten

**Gmail** braucht ein **App-Passwort**, das normale Google-Passwort funktioniert nicht:
Google-Konto → *Sicherheit* → *Bestätigung in zwei Schritten* einschalten → *App-Passwörter* → Namen „JaaHu“ eingeben → das 16-stellige Passwort in JaaHu eintragen. Leerzeichen sind egal.
Server (automatisch): `imap.gmail.com:993` und `smtp.gmail.com:465`.

**Infomaniak:** volle E-Mail-Adresse plus das Passwort der Adresse bzw. ein im Infomaniak-Kundenbereich erzeugtes Passwort für Mail-Apps.
Server (automatisch): `mail.infomaniak.com`, IMAP 993 (SSL), SMTP 587 (STARTTLS).

## Updates

**PC (Bazzite):** JaaHu sucht beim Start und danach alle 6 Stunden selbst nach einer neuen Version. Gibt es eine, erscheint oben ein Hinweis mit **„Jetzt aktualisieren“**. JaaHu schließt sich, installiert das Update und startet von selbst neu. Unter *Einstellungen* kannst du auch selbst nach Updates suchen.
Voraussetzung: Du hast einmal im Terminal `jaahu-update` ausgeführt und den GitHub-Zugangsschlüssel eingegeben.
Von Hand geht es weiterhin mit `jaahu-update` im Terminal.

**Android:** JaaHu sucht ebenfalls beim Start und alle 6 Stunden nach Updates. Einmalig unter *Optionen → Updates* den GitHub-Zugangsschlüssel eintragen (derselbe wie am PC). Bei einer neuen Version: **„Jetzt aktualisieren“** → die APK wird geladen → im Android-Dialog auf *Installieren* tippen. Beim ersten Mal fragt Android, ob JaaHu Apps installieren darf – erlauben.
Versionsnummern: Builds von GitHub haben die versionCode 1000 + Baunummer, Builds aus Android Studio die 3. Dadurch gilt jede GitHub-Version als Update. Willst du danach wieder aus Android Studio installieren, musst du die App vorher deinstallieren.

## Wo liegen die Daten?

- PC: `~/.local/share/JaaHu/` (Konten, Einstellungen, verschlüsselte Passwörter, Schlüsseldatei)
- Android: im privaten App-Speicher. Das Passwort ist mit dem Android-Keystore verschlüsselt.
- Mails bleiben auf dem Server und werden nur angezeigt.

## Projektaufbau

```
composeApp/src/
  commonMain/   Oberfläche (PC + Handy), Designs, App-Logik
  jvmShared/    IMAP/SMTP (Jakarta Mail), verschlüsselter Speicher, Datum
  androidMain/  Android-Start, Dateiauswahl, Zurück-Taste, Download-Ordner
  desktopMain/  PC-Start (Fenster), Dateiauswahl, Speicherort
linux/install-bazzite.sh   Installation auf Bazzite
.github/workflows/main.yml  automatischer Bau auf GitHub
```

## Download & Updates (seit 0.2.2)

Das Repository ist öffentlich. Jede neue Version erscheint unter **Releases**:
https://github.com/Husten123/JaaHu/releases/latest
Dort liegen die Android-App (`JaaHu-<Bau>.apk`) und das Linux-Paket (`JaaHu-linux.tar.gz`) – ohne Anmeldung ladbar.
JaaHu (PC und Handy) sucht dort selbst nach Updates; ein GitHub-Schlüssel ist nicht mehr nötig.

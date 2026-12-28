#!/usr/bin/env bash
# JaaHu auf Bazzite (oder jedem anderen Linux) für den eigenen Benutzer installieren.
# Kein Root und kein rpm-ostree nötig – alles landet im Home-Ordner.
#
#   ./install-bazzite.sh                     -> sucht das gebaute Programm automatisch
#   ./install-bazzite.sh /pfad/zu/JaaHu      -> bestimmter Programmordner
#   ./install-bazzite.sh JaaHu-linux.tar.gz  -> direkt aus dem Paket
#   ./install-bazzite.sh --deinstallieren    -> JaaHu wieder entfernen (Konten bleiben)
set -euo pipefail

HIER="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ZIEL="$HOME/.local/opt/JaaHu"
ICON_ZIEL="$HOME/.local/share/icons/hicolor/512x512/apps/jaahu.png"
DESKTOP="$HOME/.local/share/applications/jaahu.desktop"
UPDATER="$HOME/.local/bin/jaahu-update"

if [[ "${1:-}" == "--deinstallieren" ]]; then
    rm -rf "$ZIEL" "$ICON_ZIEL" "$DESKTOP" "$UPDATER"
    update-desktop-database "$HOME/.local/share/applications" >/dev/null 2>&1 || true
    echo "JaaHu wurde entfernt. Deine Konten liegen weiter in ~/.local/share/JaaHu"
    exit 0
fi

QUELLE="${1:-}"
TMP=""
if [[ -n "$QUELLE" && -f "$QUELLE" && "$QUELLE" == *.tar.gz ]]; then
    TMP="$(mktemp -d)"
    tar xzf "$QUELLE" -C "$TMP"
    QUELLE="$TMP/JaaHu"
    [[ -f "$TMP/jaahu.png" ]] && HIER="$TMP"
fi
if [[ -z "$QUELLE" ]]; then
    for k in "$HIER/JaaHu" "$HIER/../composeApp/build/compose/binaries/main/app/JaaHu"; do
        if [[ -x "$k/bin/JaaHu" ]]; then QUELLE="$k"; break; fi
    done
fi
if [[ -z "$QUELLE" || ! -x "$QUELLE/bin/JaaHu" ]]; then
    echo "Programmordner nicht gefunden. Erst bauen (./gradlew :composeApp:createDistributable)"
    echo "oder Pfad angeben: ./install-bazzite.sh /pfad/zu/JaaHu"
    exit 1
fi

echo "Installiere JaaHu nach $ZIEL …"
rm -rf "$ZIEL"
mkdir -p "$(dirname "$ZIEL")"
cp -r "$QUELLE" "$ZIEL"

mkdir -p "$(dirname "$ICON_ZIEL")"
for i in "$HIER/jaahu.png" "$HIER/../composeApp/icons/jaahu.png" "$ZIEL/lib/JaaHu.png"; do
    if [[ -f "$i" ]]; then cp "$i" "$ICON_ZIEL"; break; fi
done

mkdir -p "$(dirname "$DESKTOP")"
cat > "$DESKTOP" <<DESK
[Desktop Entry]
Type=Application
Name=JaaHu Mail
GenericName=E-Mail
Comment=E-Mail für Gmail und Infomaniak
Exec=$ZIEL/bin/JaaHu
Icon=jaahu
Terminal=false
Categories=Network;Email;
StartupWMClass=de-jaahu-mail-MainKt
DESK

update-desktop-database "$HOME/.local/share/applications" >/dev/null 2>&1 || true

# Update-Befehl "jaahu-update" mitinstallieren
for u in "$HIER/jaahu-update.sh" "$(dirname "$0")/jaahu-update.sh"; do
    if [[ -f "$u" ]]; then
        mkdir -p "$(dirname "$UPDATER")"
        cp "$u" "$UPDATER"
        chmod +x "$UPDATER"
        echo "Update-Befehl installiert: jaahu-update"
        break
    fi
done

[[ -n "$TMP" ]] && rm -rf "$TMP"
echo "Fertig! Mail findest du jetzt im Startmenü."

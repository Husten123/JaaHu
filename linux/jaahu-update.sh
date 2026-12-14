#!/usr/bin/env bash
# JaaHu-Update: holt die neueste Linux-Version aus den öffentlichen GitHub-Releases.
#
#   jaahu-update                  -> auf neueste Version aktualisieren
#   jaahu-update --erzwingen      -> neu installieren, auch wenn schon aktuell
#   jaahu-update --aus-app        -> wird von JaaHu selbst benutzt (ohne Rückfragen,
#                                    mit Desktop-Meldungen und Neustart von JaaHu)
# Ein GitHub-Schlüssel ist nicht mehr nötig. Ein vorhandener in ~/.config/JaaHu/update.conf
# wird trotzdem mitgeschickt.
set -euo pipefail

KONF="$HOME/.config/JaaHu/update.conf"
STAND="$HOME/.local/opt/JaaHu/.jaahu-build"
APP="$HOME/.local/opt/JaaHu/bin/JaaHu"

MODUS="${1:-}"
AUS_APP=0
[[ "$MODUS" == "--aus-app" ]] && AUS_APP=1

meldung() {
    echo "$2"
    if [[ $AUS_APP == 1 ]] && command -v notify-send >/dev/null 2>&1; then
        notify-send -a JaaHu -i jaahu "$1" "$2" || true
    fi
}

neu_starten() {
    if [[ $AUS_APP == 1 && -x "$APP" ]]; then
        setsid "$APP" >/dev/null 2>&1 < /dev/null &
    fi
}

fehler() {
    meldung "JaaHu-Update fehlgeschlagen" "Fehler: $*"
    neu_starten
    exit 1
}

for p in curl tar python3; do
    command -v "$p" >/dev/null 2>&1 || fehler "Das Programm '$p' fehlt."
done

REPO="Husten123/JaaHu"; TOKEN=""
[[ -f "$KONF" ]] && source "$KONF"
[[ -n "$REPO" ]] || REPO="Husten123/JaaHu"

AUTH=()
[[ -n "$TOKEN" ]] && AUTH=(-H "Authorization: Bearer $TOKEN")

echo "Suche neueste Version auf GitHub …"
JSON="$(curl -fsSL "${AUTH[@]}" -H "Accept: application/vnd.github+json" \
    "https://api.github.com/repos/$REPO/releases/latest")" \
    || fehler "GitHub nicht erreichbar."

INFO="$(python3 -c '
import json, sys
d = json.load(sys.stdin)
url = next((a["browser_download_url"] for a in d.get("assets", []) if a["name"].lower().endswith("linux.tar.gz")), "")
print(d.get("tag_name", ""), d.get("published_at", ""), url)
' <<<"$JSON")"
read -r TAG DATUM URL <<<"$INFO"
[[ -n "$TAG" && -n "$URL" ]] || fehler "Kein Linux-Paket in der neuesten Version gefunden."
DATUM="${DATUM/T/ um }"
DATUM="${DATUM%Z}"

if [[ -f "$STAND" && "$(cat "$STAND")" == "$TAG" && "$MODUS" != "--erzwingen" ]]; then
    meldung "JaaHu ist aktuell" "JaaHu ist schon aktuell ($TAG vom $DATUM UTC). Nichts zu tun."
    neu_starten
    exit 0
fi

if [[ $AUS_APP == 1 ]]; then
    for _ in $(seq 1 30); do
        pgrep -f "$HOME/.local/opt/JaaHu/" >/dev/null 2>&1 || break
        sleep 1
    done
    pgrep -f "$HOME/.local/opt/JaaHu/" >/dev/null 2>&1 && fehler "JaaHu läuft noch. Bitte schließen und erneut versuchen."
    meldung "JaaHu wird aktualisiert" "Neue Version wird geladen …"
else
    while pgrep -f "$HOME/.local/opt/JaaHu/" >/dev/null 2>&1; do
        read -rp "JaaHu läuft noch – bitte schließen und dann Enter drücken … "
    done
fi

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
echo "Lade $TAG vom $DATUM UTC herunter …"
curl -fL --progress-bar -o "$TMP/paket.tar.gz" "$URL" || fehler "Download fehlgeschlagen."
mkdir -p "$TMP/paket"
tar xzf "$TMP/paket.tar.gz" -C "$TMP/paket"

bash "$TMP/paket/install-bazzite.sh" "$TMP/paket/JaaHu"
echo "$TAG" > "$STAND"
meldung "JaaHu wurde aktualisiert" "JaaHu ist jetzt auf dem Stand $TAG ($DATUM UTC)."
neu_starten

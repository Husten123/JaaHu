#!/usr/bin/env bash
# JaaHu-Update: holt die neueste Linux-Version von GitHub und installiert sie.
#
#   jaahu-update                  -> auf neueste Version aktualisieren
#   jaahu-update --erzwingen      -> neu installieren, auch wenn schon aktuell
#   jaahu-update --neu-anmelden   -> Repository/Zugangsschlüssel neu eingeben
#   jaahu-update --aus-app        -> wird von JaaHu selbst benutzt (ohne Rückfragen,
#                                    mit Desktop-Meldungen und Neustart von JaaHu)
set -euo pipefail

KONF_DIR="$HOME/.config/JaaHu"
KONF="$KONF_DIR/update.conf"
STAND="$HOME/.local/opt/JaaHu/.jaahu-build"
APP="$HOME/.local/opt/JaaHu/bin/JaaHu"
REPO_STANDARD="Husten123/JaaHu"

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

for p in curl unzip tar python3; do
    command -v "$p" >/dev/null 2>&1 || fehler "Das Programm '$p' fehlt."
done

[[ "$MODUS" == "--neu-anmelden" ]] && rm -f "$KONF"

REPO=""; TOKEN=""
[[ -f "$KONF" ]] && source "$KONF"
if [[ -z "$REPO" || -z "$TOKEN" ]]; then
    [[ $AUS_APP == 1 ]] && fehler "Updates sind noch nicht eingerichtet – einmal im Terminal 'jaahu-update' ausführen."
    echo "== Einmalige Einrichtung =="
    read -rp "GitHub-Repository [$REPO_STANDARD]: " REPO
    REPO="${REPO:-$REPO_STANDARD}"
    read -rsp "Zugangsschlüssel (Token, wird beim Tippen nicht angezeigt): " TOKEN
    echo
    [[ -n "$TOKEN" ]] || fehler "Kein Zugangsschlüssel eingegeben."
    mkdir -p "$KONF_DIR"
    ( umask 077; printf 'REPO=%q\nTOKEN=%q\n' "$REPO" "$TOKEN" > "$KONF" )
    echo "Gespeichert in $KONF"
fi

api() {
    curl -fsSL \
        -H "Authorization: Bearer $TOKEN" \
        -H "Accept: application/vnd.github+json" \
        -H "X-GitHub-Api-Version: 2022-11-28" "$@"
}

echo "Suche neueste Version auf GitHub …"
JSON="$(api "https://api.github.com/repos/$REPO/actions/artifacts?per_page=100")" \
    || fehler "GitHub nicht erreichbar oder Zugangsschlüssel ungültig/abgelaufen. Neu eingeben: jaahu-update --neu-anmelden"

INFO="$(python3 -c '
import json, sys
d = json.load(sys.stdin)
a = [x for x in d.get("artifacts", []) if x["name"].startswith("JaaHu-Linux") and not x.get("expired")]
a.sort(key=lambda x: x["created_at"], reverse=True)
print(a[0]["id"], a[0]["created_at"]) if a else print("")
' <<<"$JSON")"
[[ -n "$INFO" ]] || fehler "Kein Linux-Paket gefunden. Ist der letzte Bau auf GitHub grün? (Pakete werden nach 90 Tagen gelöscht – dann einmal neu bauen lassen.)"
ART_ID="${INFO%% *}"
ART_DATUM="${INFO#* }"
ART_DATUM="${ART_DATUM/T/ um }"
ART_DATUM="${ART_DATUM%Z}"

if [[ -f "$STAND" && "$(cat "$STAND")" == "$ART_ID" && "$MODUS" != "--erzwingen" ]]; then
    meldung "JaaHu ist aktuell" "JaaHu ist schon aktuell (Bau vom $ART_DATUM UTC). Nichts zu tun."
    neu_starten
    exit 0
fi

if [[ $AUS_APP == 1 ]]; then
    # JaaHu beendet sich gerade selbst – kurz warten.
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
echo "Lade Bau vom $ART_DATUM UTC herunter …"
api -o "$TMP/paket.zip" "https://api.github.com/repos/$REPO/actions/artifacts/$ART_ID/zip" \
    || fehler "Download fehlgeschlagen."
unzip -q "$TMP/paket.zip" -d "$TMP/zip"
TAR="$(ls "$TMP"/zip/*.tar.gz 2>/dev/null | head -n 1)"
[[ -n "$TAR" ]] || fehler "Im Download ist kein Linux-Paket."
mkdir -p "$TMP/paket"
tar xzf "$TAR" -C "$TMP/paket"

bash "$TMP/paket/install-bazzite.sh" "$TMP/paket/JaaHu"
echo "$ART_ID" > "$STAND"
meldung "JaaHu wurde aktualisiert" "JaaHu ist jetzt auf dem Stand vom $ART_DATUM UTC."
neu_starten

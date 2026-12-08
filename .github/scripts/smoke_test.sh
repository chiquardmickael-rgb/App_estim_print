#!/usr/bin/env bash
# Test de fumée sur émulateur : lancement, navigation, import du modèle d'exemple, captures d'écran.
set -u
APK="$1"
PKG=com.printcost3d
OUT=shots
mkdir -p "$OUT"

adb wait-for-device
# Animations système coupées : l'app respecte ce réglage (et uiautomator peut lire l'écran).
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb install -r "$APK" || exit 1
adb logcat -c

shot() { sleep 1; adb exec-out screencap -p > "$OUT/$1.png"; echo "capture $1"; }
dump() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1
}
# wait_text TEXTE [SECONDES] : attend qu'un texte soit visible à l'écran.
wait_text() {
  local limit=${2:-30} start=$SECONDS
  while (( SECONDS - start < limit )); do
    dump
    if python3 .github/scripts/find_node.py /tmp/ui.xml "$1" > /dev/null; then
      echo "visible « $1 » après $((SECONDS - start)) s"
      return 0
    fi
    sleep 2
  done
  echo "::warning::non visible après ${limit} s : $1"
  cp /tmp/ui.xml "$OUT/ui_missing_$(echo "$1" | tr -cd 'a-zA-Z').xml" 2>/dev/null
  return 1
}
# tap_text TEXTE : attend le texte puis touche le nœud correspondant.
tap_text() {
  wait_text "$1" "${2:-30}" || return 1
  local pos
  pos=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1")
  echo "tap « $1 » @ $pos"
  adb shell input tap $pos
}
swipe_up() { adb shell input swipe 540 1900 540 700 350; sleep 1; }
alive() { adb shell pidof $PKG > /dev/null; }

adb shell am start -W -n $PKG/.MainActivity
wait_text "Calcul rapide" 60
shot 1_calcul
tap_text "exemple"
wait_text "Volume" 60 && sleep 4
shot 1b_apercu_3d
swipe_up; swipe_up
shot 2_resultat
swipe_up; swipe_up
shot 2b_repartition
tap_text "Bibliothèque" && wait_text "Filaments" && shot 3_bibliotheque
tap_text "Filaments" && sleep 2 && shot 3b_filaments
tap_text "Réglages" && wait_text "Prix de vente" && shot 4_reglages
tap_text "Prix de vente" && sleep 2 && shot 4b_prix
tap_text "Projets" && wait_text "Nouveau projet" && shot 5_projets
tap_text "Calcul" && wait_text "Coût de revient"
tap_text "Enregistrer" && sleep 3
tap_text "Projets" && wait_text "€" 20 && shot 5b_projets_apres
tap_text "Nouveau projet" && sleep 4 && shot 6_nouveau_projet
adb shell input keyevent KEYCODE_BACK; sleep 2

adb logcat -d > "$OUT/logcat.txt"
grep -iE "printcost|Import impossible" "$OUT/logcat.txt" | grep -iE "error|exception" | head -20
if grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG" "$OUT/logcat.txt"; then
  echo "::error::Crash détecté"
  grep -A 40 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -80
  exit 1
fi
alive || { echo "::error::L'application n'est plus en cours d'exécution"; exit 1; }
echo "Aucun crash détecté."

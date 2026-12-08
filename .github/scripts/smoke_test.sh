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

shot() { adb exec-out screencap -p > "$OUT/$1.png"; echo "capture $1"; }
tap_text() {
  for _ in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml > /dev/null 2>&1
    if pos=$(python3 .github/scripts/find_node.py /tmp/ui.xml "$1"); then
      echo "tap « $1 » @ $pos"
      adb shell input tap $pos
      return 0
    fi
    sleep 2
  done
  echo "introuvable : $1"
  cp /tmp/ui.xml "$OUT/ui_missing_$(echo "$1" | tr -cd 'a-zA-Z').xml" 2>/dev/null
  return 1
}
swipe_up() { adb shell input swipe 540 1900 540 700 350; sleep 1; }
alive() { adb shell pidof $PKG > /dev/null; }

adb shell am start -W -n $PKG/.MainActivity
sleep 12
shot 1_calcul
tap_text "exemple"
sleep 10
shot 1b_apercu_3d
swipe_up; swipe_up
sleep 2
shot 2_resultat
swipe_up; swipe_up
sleep 1
shot 2b_repartition
tap_text "Bibliothèque" && sleep 4 && shot 3_bibliotheque
tap_text "Filaments" && sleep 3 && shot 3b_filaments
tap_text "Réglages" && sleep 4 && shot 4_reglages
tap_text "Prix de vente" && sleep 2 && shot 4b_prix
tap_text "Projets" && sleep 4 && shot 5_projets
tap_text "Calcul" && sleep 4
tap_text "Enregistrer" && sleep 3
tap_text "Projets" && sleep 4 && shot 5b_projets_apres
tap_text "Nouveau projet" && sleep 6 && shot 6_nouveau_projet
adb shell input keyevent KEYCODE_BACK; sleep 2

adb logcat -d > "$OUT/logcat.txt"
if grep -E "FATAL EXCEPTION|AndroidRuntime: Process: $PKG" "$OUT/logcat.txt"; then
  echo "::error::Crash détecté"
  grep -A 40 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -80
  exit 1
fi
alive || { echo "::error::L'application n'est plus en cours d'exécution"; exit 1; }
echo "Aucun crash détecté."

# PrintCost 3D

**Le coût de revient réel de vos impressions 3D et un prix de vente cohérent, en moins de 30 secondes.**

Application Android native (Kotlin, Jetpack Compose), 100 % hors ligne, sans compte et sans publicité.
Interface holographique « cockpit » : grille 3D animée, cartes en verre, aperçu 3D du modèle, anneau 3D des coûts.

[![Android CI](https://github.com/chiquardmickael-rgb/App_estim_print/actions/workflows/android.yml/badge.svg)](https://github.com/chiquardmickael-rgb/App_estim_print/actions/workflows/android.yml)

## 📲 Installer l'APK (depuis le téléphone)

1. Ouvrez la page **[Releases](https://github.com/chiquardmickael-rgb/App_estim_print/releases/latest)** et touchez **`PrintCost3D.apk`**
   (lien direct : `https://github.com/chiquardmickael-rgb/App_estim_print/releases/latest/download/PrintCost3D.apk`).
2. Ouvrez le fichier téléchargé. Si Android affiche « Pour votre sécurité, votre téléphone n'est pas autorisé à installer
   des applications inconnues », touchez **Paramètres** puis activez **Autoriser cette source** pour votre navigateur
   (Chrome…) ou votre gestionnaire de fichiers, et revenez en arrière.
3. Touchez **Installer**. Si Play Protect affiche un avertissement, choisissez **Plus de détails → Installer quand même**
   (l'application n'est simplement pas publiée sur le Play Store).

Android 8.0 (API 26) minimum.

## 📸 Captures d'écran

Les captures sont produites automatiquement par la CI sur un émulateur Android (workflow *Screenshots*) et
déposées dans [`docs/screenshots`](docs/screenshots).

| Calcul rapide | Résultat | Bibliothèque | Réglages |
|---|---|---|---|
| ![](docs/screenshots/1b_apercu_3d.png) | ![](docs/screenshots/2_resultat.png) | ![](docs/screenshots/3_bibliotheque.png) | ![](docs/screenshots/4_reglages.png) |

## ✨ Fonctionnalités

- **Calcul rapide** (écran d'accueil) : importez un fichier ou saisissez un poids, choisissez l'imprimante et le filament
  (les derniers utilisés sont présélectionnés) : le coût et le prix s'affichent immédiatement. Réglages avancés repliables.
- **Import STL** (binaire et ASCII, parseur maison) : volume exact, surface, dimensions, nombre de triangles,
  détection des maillages non fermés.
- **Import 3MF** : plusieurs objets, transformations et instances (regroupées en quantités), extension *Production*
  (Bambu Studio / OrcaSlicer). **Les métadonnées du slicer sont prioritaires** : poids réel par plaque et par couleur,
  temps réel et type de filament (`Metadata/slice_info.config`, `project_settings.config`, `Slic3r_PE.config`,
  G-code embarqué). Un projet à plusieurs plaques devient un projet à plusieurs pièces.
- **Estimation sans slicer** : remplissage, parois, épaisseur dessus/dessous, buse, hauteur de couche, supports,
  jupe / bordure / radeau, densité du matériau, coefficient de correction du temps.
- **Saisie manuelle** multicolore / multi-matériau (une ligne par filament) et quantité par pièce.
- **Projets** multi-pièces : enregistrer, dupliquer, rechercher, historique.
- **Bibliothèques** : 13 imprimantes préréglées (Bambu Lab A1 mini/A1/P1S/X1C, Prusa MK4S/Core One/MINI+,
  Creality K1C/Ender-3 V3, Elegoo Centauri Carbon/Neptune 4 Pro, Anycubic Kobra 3, Voron 2.4) et 11 filaments,
  tous modifiables (prix, poids de bobine, densité, couleur, stock restant, taux d'échec).
- **Prix de vente** : coût + marge (ou marge cible), taux horaire machine, ou prix plancher / conseillé / premium ;
  frais de plateforme (Etsy, Vinted, Leboncoin, vente directe) et de paiement (PayPal, Stripe) ; statut fiscal
  (particulier, micro-entrepreneur, société) ; calcul inversé ; arrondi commercial ; prix dégressifs (1, 5, 10, 50).
- **Exports** : devis PDF (logo et coordonnées optionnels), partage texte ou image, sauvegarde / restauration JSON,
  export CSV de l'historique.
- **Ouvrir avec** : l'application apparaît pour les fichiers `.stl` et `.3mf` (gestionnaire de fichiers, Drive,
  téléchargements Thingiverse / Printables, partage).
- **Design** : thème sombre par défaut (clair disponible), shader AGSL sur Android 13+ (repli Canvas sinon),
  parallaxe selon l'inclinaison du téléphone (désactivable), compteurs animés, retours haptiques,
  respect du réglage « Supprimer les animations », tailles de texte, descriptions TalkBack.

## 🧮 Formules de calcul

Toutes les valeurs sont paramétrables (*Réglages* et *Bibliothèque*). `q` = quantité, `h` = heures d'impression par
exemplaire.

| Poste | Formule |
|---|---|
| Filament | `(grammes + changements de couleur × purge + tour de purge) × (1 + déchet %) × prix bobine / poids net × q` |
| Électricité | `(P_moy × h + P_préchauffe × durée préchauffe + P_accessoire × h) / 1000 × q × prix kWh` (+ part d'abonnement `abonnement / heures par mois × h × q`). Prix kWh = moyenne pondérée heures pleines / creuses si activé |
| Amortissement | `(prix d'achat + upgrades − revente) / durée de vie (h) × h × q` |
| Usure | `Σ (prix pièce / durée de vie pièce) × h × q` (buse, PEI, courroies, PTFE, ventilateurs, lubrifiant, hotend) |
| Consommables | `Σ coût par exemplaire × q + Σ forfaits + consommables spécifiques × q` |
| Main-d'œuvre | `(préparation + design* + (lancement + supports + post-traitement + assemblage) × q) / 60 × taux horaire` |
| Taux d'échec | `taux % × (filament + électricité + amortissement + usure)` — taux du matériau (PLA 5 %, PETG 7 %, ABS/ASA/TPU 10 %, PA/PC 12 %…) ou global |
| Emballage / expédition | `carton + calage + étiquette + port` (une fois par projet, si activés) |
| Frais fixes | `(loyer + logiciels + assurance + autres) / heures d'impression par mois × h × q` |

**Coût de revient** = somme des postes ; **coût par pièce** = coût / nombre total d'exemplaires.

### Estimation du poids et du temps (sans slicer)

- Largeur de ligne `l = 1,125 × buse`.
- Coques : `aire verticale × parois × l + aire horizontale × épaisseur dessus/dessous` (plafonnées au volume).
  Les aires viennent des normales des triangles.
- Intérieur : `(volume − coques) × remplissage %` ; supports : `+ x %` ; adhérence d'après l'emprise au sol.
- Poids : `volume extrudé (cm³) × densité` (PLA 1,24 · PETG 1,27 · ABS 1,04 · ASA 1,07 · TPU 1,21 · PA 1,14 · PC 1,20…).
- Temps : `(volume extrudé / débit volumique moyen + 6 s × nombre de couches) × correction`.
- Volume du maillage : somme des volumes signés des tétraèdres `(a · (b × c)) / 6`.

### Prix de vente (calcul inversé)

Le revenu net visé `N` vaut `coût × (1 + marge)` (ou `coût / (1 − marge)` en marge cible, ou
`heures × taux machine + coûts directs`). Le prix payé par le client `T` garantit ce revenu après frais :

```
T = (N + frais fixes plateforme + frais fixes paiement) / ((1 − cotisations) / (1 + TVA) − commissions %)
```

Puis arrondi commercial optionnel (x,90 / x,99 / entier). Affichés : bénéfice net, marge réelle (bénéfice / prix HT),
taux horaire effectif (`(bénéfice + main-d'œuvre) / heures de travail`) et bénéfice par heure machine.
Par défaut : statut **Particulier**, cotisations **0 %**, TVA **0 %** (HT/TTC affichés seulement si TVA > 0).

## 🔐 Ajouter votre propre clé de signature (sans ordinateur)

Sans secrets, la CI signe avec une clé de repli conservée dans son cache (les mises à jour restent installables).
Pour utiliser **votre** clé : sur github.com, ouvrez le dépôt → **Settings → Secrets and variables → Actions →
New repository secret**, puis créez `KEYSTORE_BASE64` (le fichier .jks encodé en base64), `KEYSTORE_PASSWORD`,
`KEY_ALIAS` et `KEY_PASSWORD`. Le prochain build les utilisera automatiquement
(désinstallez une fois l'ancienne version, car la signature change).

## 🛠️ Build

- Le build officiel passe par **GitHub Actions** (`.github/workflows/android.yml`) : à chaque push sur `main`,
  sur un tag `v*` ou manuellement (*Actions → Android CI → Run workflow*) : ktlint, tests unitaires, lint Android,
  `assembleRelease` signé, artifact `PrintCost3D.apk` et **Release GitHub** avec l'APK.
- En local (facultatif, JDK 17 + SDK Android) : `./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.
- Tests du moteur : `./gradlew :core:test` (cube de 20 mm = 8000 mm³, 3MF multi-objets, 3MF Bambu tranché,
  3MF PrusaSlicer avec G-code, fichiers corrompus).

## 🧱 Architecture

```
core/  Kotlin pur, testé : modèles, parseurs STL/3MF, estimation, moteur de coûts et de prix, préréglages
app/   Android : Compose + Material 3 personnalisé, MVVM, Hilt, Room, DataStore, Coroutines/Flow,
       aperçu OpenGL ES maison, export PDF (PdfDocument), FileProvider
```

## 📄 Licence

Code sous licence MIT (voir `LICENSE`). Polices Orbitron et Inter sous SIL Open Font License (voir `docs/fonts`).

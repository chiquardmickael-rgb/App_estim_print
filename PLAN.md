# PrintCost 3D — Plan de réalisation

## Objectif
Application Android native (Kotlin / Jetpack Compose) qui calcule le coût de revient réel d'une
impression 3D (pièce ou projet multi-pièces) et propose un prix de vente cohérent. Devis en < 30 s.

## Architecture
```
:core  (Kotlin/JVM pur, testé unitairement, sans dépendance Android)
  ├─ model      : Printer, Filament, Part, Project, CostSettings, PricingSettings…
  ├─ mesh       : StlParser (binaire + ASCII), ThreeMfParser (ZIP + XML SAX + métadonnées slicer), MeshStats
  ├─ estimate   : WeightEstimator (coques + remplissage + supports), TimeEstimator (débit volumique)
  ├─ engine     : CostEngine (9 postes), PricingEngine (marge, plateformes, fiscalité, calcul inversé,
  │               arrondis, dégressif, taux horaire effectif)
  └─ presets    : imprimantes, filaments et réglages par défaut réalistes
:app   (Android, MVVM + Clean Architecture légère)
  ├─ data       : Room (imprimantes, filaments, projets), DataStore (réglages), repositories, backup JSON
  ├─ di         : modules Hilt
  ├─ ui         : thème holographique (Orbitron + Inter), fond grille 3D AGSL / repli Canvas,
  │               cartes glass, anneau 3D, compteurs animés, parallaxe gyroscope
  ├─ viewer     : aperçu 3D OpenGL ES 3 maison (filaire / solide, rotation, zoom, ombre)
  ├─ export     : devis PDF (PdfDocument), partage texte/image, CSV, sauvegarde/restauration JSON
  └─ écrans     : Calcul rapide, Projets, Détail projet, Bibliothèques, Réglages
```

## Étapes
1. Squelette Gradle (Kotlin DSL, version catalog, wrapper), licence, .gitignore, PLAN.md.
2. Module `:core` : modèles, parsers STL/3MF, estimations, moteur de coûts et de prix + tests
   (cube 20 mm = 8000 mm³, 3MF multi-objets, 3MF slicer).
3. Module `:app` : données (Room/DataStore/Hilt), thème et composants futuristes.
4. Écrans : calcul rapide, projets, bibliothèques, réglages, résultats détaillés.
5. Aperçu 3D OpenGL, import « Ouvrir avec » (.stl/.3mf), parsing en arrière-plan avec progression.
6. Exports : PDF, partage, CSV, JSON.
7. CI GitHub Actions : ktlint + lint + tests + assembleRelease signé (secrets ou clé de repli),
   artifact `PrintCost3D.apk` et GitHub Release automatique.
8. README (fonctionnalités, formules, installation de l'APK), tag `v1.0.0`.

## Choix
- Pas de SDK Android dans l'environnement de développement : le module `:core` est vérifié
  localement, l'APK est construit uniquement par GitHub Actions.
- Rendu 3D : OpenGL ES 3 maison (léger, pas de dépendance lourde, contrôle total du style holographique).
- Fiscalité par défaut : Particulier, URSSAF 0 %, TVA 0 % (tout est réglable).

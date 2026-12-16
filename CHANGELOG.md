# Changelog

Toutes les évolutions visibles de Task Norris sont notées ici, au format
[Keep a Changelog](https://keepachangelog.com/fr/1.1.0/). Les versions suivent
[Semantic Versioning](https://semver.org/lang/fr/).

## [Non publié]

### Ajouté
- Lecture des listes et des tâches d'Agendula (version normale ou « offline »),
  mise à jour dès qu'Agendula signale un changement.
- Écran d'accueil quand Agendula manque, est trop ancien, n'a pas la permission,
  ne partage aucune liste ou répond mal, avec un bouton pour chaque cas.
- Demande des permissions de lecture et d'écriture des tâches, avec renvoi vers
  les réglages d'Android si elles ont été refusées pour de bon.
- Affichage en lecture seule de la première liste : éléments à faire, section
  « Cochés · N », et nombre de tâches récurrentes gérées dans Agendula.
- Squelette de l'appli : Kotlin, Jetpack Compose, Material 3 avec couleurs
  dynamiques (palette rouge karaté sur Android 10 et 11), thème clair et sombre,
  écran d'accueil provisoire, textes en français et en anglais.
- Compilation automatique sur GitHub Actions à chaque envoi : tests, lint et
  APK de debug téléchargeable.
- Garde-fou qui fait échouer la compilation si une permission réseau apparaît.
- Cahier des charges, captures des maquettes et contrat du fournisseur d'Agendula.
- Icône adaptative Android (avant-plan, fond, version monochrome), logo et
  versions Arcticons.
- Licence AGPL-3.0-or-later.

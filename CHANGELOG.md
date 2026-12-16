# Changelog

Toutes les évolutions visibles de Task Norris sont notées ici, au format
[Keep a Changelog](https://keepachangelog.com/fr/1.1.0/). Les versions suivent
[Semantic Versioning](https://semver.org/lang/fr/).

## [Non publié]

## [0.1.0] - 2026-12-16

### Ajouté
- Release GitHub signée à chaque tag `vX.Y.Z`, avec l'APK et sa somme SHA-256.
  Le tag peut être envoyé par git ou créé en publiant la release sur le site GitHub.
- Descriptions fastlane en français et en anglais pour F-Droid.
- Écran Réglages, depuis le menu ⋮ :
  - listes affichées en onglets et leur ordre (cocher, glisser) ;
  - ajout par un champ fixe ou par un bouton + flottant ;
  - lignes confort (56 dp) ou compactes (48 dp) ;
  - thème auto, clair ou sombre ;
  - langue : celle du système, français ou anglais ;
  - suggestions activées ou non ;
  - état d'Agendula et compte Nextcloud, version et licence.
- Suggestions à la saisie : dès le premier caractère, jusqu'à trois textes déjà
  saisis dans la liste, cochés ou supprimés depuis, sous le titre « Déjà
  saisis ». Toucher une suggestion ajoute l'élément, ou décoche celui qui est
  coché. L'historique garde 200 textes par liste, sur le téléphone.
- Réordonner les éléments à faire en les glissant par leur poignée ≡. L'ordre
  est enregistré dans Agendula, sur le téléphone, en écrivant le moins de
  tâches possible. Avec TalkBack, les actions « Monter » et « Descendre »
  remplacent le glisser.
- Trois modes pour les éléments cochés, réglés liste par liste dans « Réglages
  de la liste » : masquer, barrer en bas (par défaut) ou supprimer avec quelques
  secondes pour annuler. Une tâche qui a des sous-tâches est seulement cochée.
- Appui long sur un élément : modifier son texte sur place, le déplacer en bas
  d'une autre liste, ou le supprimer avec une barre « Annuler » de 5 secondes.
  La suppression a lieu tout de suite si l'appli passe en arrière-plan.
- Confirmation avant de supprimer ou de déplacer une tâche qui a des sous-tâches.
- Menu ⋮ : partager la liste en texte (nom puis une ligne « - élément » par
  élément à faire), vider les cochés après confirmation, réglages de la liste,
  à propos (version, licence, lien vers le code source).
- Écran vide avec l'icône Arcticons et une phrase tirée au hasard.
- Lecture des listes et des tâches d'Agendula (version normale ou « offline »),
  mise à jour dès qu'Agendula signale un changement.
- Écran d'accueil quand Agendula manque, est trop ancien, n'a pas la permission,
  ne partage aucune liste ou répond mal, avec un bouton pour chaque cas.
- Demande des permissions de lecture et d'écriture des tâches, avec renvoi vers
  les réglages d'Android si elles ont été refusées pour de bon.
- Un onglet par liste visible dans Agendula, avec la pastille de couleur de la
  liste, son nom et le nombre d'éléments à faire. On change de liste en
  touchant un onglet ou en balayant l'écran. La dernière liste ouverte est
  rouverte au lancement.
- Cocher et décocher un élément en touchant sa ligne. Les éléments cochés passent
  barrés dans la section « Cochés · N », et reviennent à leur place si on les décoche.
- Champ d'ajout en bas de la liste : le nouvel élément va en bas des éléments à
  faire, le champ reste ouvert pour enchaîner, un texte vide ne fait rien.
- Couleur des listes ajustée si elle manque de contraste avec le fond.
- Liste en lecture seule côté serveur : affichée sans case à cocher ni champ
  d'ajout dès la première modification refusée. Les autres refus d'Agendula
  donnent un message clair.
- Nombre de tâches récurrentes, gérées dans Agendula, en bas de chaque liste.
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

[Non publié]: https://github.com/auborddulit/task-norris/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/auborddulit/task-norris/releases/tag/v0.1.0

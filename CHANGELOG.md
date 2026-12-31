# Changelog

Toutes les évolutions visibles de Task Norris sont notées ici, au format
[Keep a Changelog](https://keepachangelog.com/fr/1.1.0/). Les versions suivent
[Semantic Versioning](https://semver.org/lang/fr/).

## [Non publié]

### Modifié
- **Se connecter** : le même écran que dans les autres applis d'auborddulit.
  L'adresse de ton Nextcloud, puis sa page de connexion dans le navigateur. Si
  Android ferme l'appli entre-temps, la connexion reprend. Tes comptes Nextcloud
  déjà connectés le restent.
- Se reconnecter garde tes listes et ce qui attend d'être envoyé.
- **Des écrans communs** à toutes les applis d'auborddulit : « À propos », « Quoi
  de neuf », le panneau de l'appui long, les listes vides et les questions avant
  d'effacer. « Annuler » reste affiché 8 secondes au lieu de 5.
- Dans les réglages, les comptes passent en premier. La fréquence de la synchro
  se choisit dans un panneau.
- Sans compte, l'appli s'ouvre directement sur l'écran de connexion.

### Retiré
- Les services autres que Nextcloud (Fastmail, iCloud, Posteo…), les autres
  serveurs CalDAV, la saisie d'un mot de passe et les adresses en `http://`. Un
  compte concerné s'arrête, sans rien effacer, et son écran explique pourquoi.
- La confiance donnée à un certificat dans l'appli : installe-le plutôt dans les
  réglages du téléphone.

### Modifié
- Nouvelle icône : la case cassée au trait, sur fond corail, dans le style commun
  à toutes les applis d'auborddulit.

### Modifié
- Six nouvelles couleurs d'accent, inspirées du Conflent : Grenat, Abricot,
  Genêt, Sapin, Torrent et Gentiane. La couleur que tu avais choisie devient
  celle qui la remplace.

### Corrigé
- Avec le réglage « Bouton + », toucher « Ajouter » faisait apparaître le champ
  de saisie puis le refermait aussitôt : on ne pouvait plus rien ajouter. Le
  champ reste maintenant ouvert, et se referme toujours quand on le quitte vide.

## [0.4.43] - 2026-12-28

### Ajouté
- **Ranger par rayon** : dans les réglages d'une liste de courses, les éléments
  se regroupent en cartes par rayon (fruits et légumes, boulangerie, crèmerie…),
  par ordre alphabétique sans compter les quantités. La poignée d'un rayon le
  déplace pour suivre l'ordre de ton magasin.
- **Changer de rayon**, par un appui long : la correction est écrite dans
  Nextcloud comme étiquette de la tâche, et le téléphone s'en souvient pour le
  même article.

### Corrigé
- Une modification faite pendant qu'une synchro téléchargeait la même tâche
  pouvait écraser sur le serveur ce qui venait d'y être changé. Le serveur gagne,
  et la modification abandonnée est signalée.

## [0.4.41] - 2026-12-28

### Supprimé
- **Le mode « Passer par Agendula »** : Task Norris synchronise désormais
  toujours lui-même avec ton serveur. Il ne demande plus l'accès aux tâches
  d'Agendula.
  - Si tu utilisais ce mode, ajoute ton compte dans Task Norris après la mise à
    jour. Tes listes sont sur ton serveur ; des listes gardées seulement dans
    Agendula restent dans Agendula.
  - L'ordre des éléments, l'ordre des onglets, les réglages par liste et les
    suggestions de ces listes ne suivent pas.

### Modifié
- La version passe à 0.4.

## [0.3.31] - 2026-12-22

### Ajouté
- **Partage en lecture seule** : en synchro intégrée, d'autres applis peuvent
  lire tes listes, par exemple Inspector Widget. Chacune doit d'abord te
  demander l'autorisation « lire tes listes Task Norris ». Elles ne peuvent rien
  modifier. En mode « Passer par Agendula », rien n'est partagé par Task Norris :
  ces applis lisent déjà Agendula.
- Une autre appli peut ouvrir Task Norris directement sur une liste (en touchant
  un élément dans le widget, par exemple).

## [0.3.29] - 2026-12-22

### Modifié
- La variante « contour » pour Arcticons est agrandie d'environ 9 % et recentrée.

## [0.3.27] - 2026-12-22

### Modifié
- L'icône en trait (en-tête, À propos, liste vide et fichiers pour Arcticons)
  est agrandie d'environ 18 % et recentrée, à la taille des autres icônes
  Arcticons.

## [0.3.0] - 2026-12-17

### Ajouté
- **Synchro intégrée** : Task Norris peut se connecter lui-même à ton serveur
  Nextcloud ou CalDAV, sans Agendula. Le code de synchronisation est repris
  d'Agendula.
  - Au premier lancement, tu choisis entre « Synchro intégrée » et « Passer par
    Agendula ». Le choix se change dans Réglages, section « Synchronisation ».
  - Si tu mets à jour depuis une version précédente, rien ne change : tu restes
    sur « Passer par Agendula ».
  - « Ajouter un compte » propose les mêmes possibilités qu'Agendula :
    Nextcloud (connexion approuvée dans le navigateur), Fastmail, iCloud,
    mailbox.org, Posteo, Zoho et Yandex par l'adresse e-mail, tout autre serveur
    CalDAV par son adresse, les adresses en `http` après un avertissement et
    les certificats auto-signés après comparaison de l'empreinte.
  - Les listes sont gardées sur le téléphone : tout marche sans réseau, et les
    changements partent dès qu'il revient.
  - Réglages du compte : listes synchronisées, fréquence (de 15 minutes à une
    fois par jour, ou à la main), « Synchroniser maintenant », se reconnecter,
    retirer le compte.
  - « Synchroniser maintenant » dans le menu ⋮.
  - Si une tâche a changé à la fois sur le téléphone et ailleurs, la version du
    serveur gagne et un bandeau te le signale.

### Modifié
- En synchro intégrée, Task Norris utilise Internet, uniquement pour parler au
  serveur que tu as configuré. Le mot de passe est chiffré sur le téléphone.
  Toujours aucune statistique, aucune publicité, aucun service Google. En mode
  Agendula, Task Norris n'utilise toujours pas Internet.
- « À propos » dit ce qui part sur Internet selon le mode choisi, et cite
  Agendula, floret-core et les nouvelles bibliothèques avec leurs licences.

## [0.2.0] - 2026-12-17

### Modifié
- Nouvelle apparence, commune aux applis d'auborddulit (kit graphisme) :
  - en-tête avec l'icône trait et « Task **Norris** », la roue ⚙ des réglages
    et le menu ⋮ de la liste ouverte ;
  - le menu ⋮ ne garde que « Partager la liste », « Vider les cochés » et
    « Réglages de la liste » ;
  - en mode « Bouton + », un bouton flottant « Ajouter » avec son texte ;
  - réglages et réglages de la liste en cartes, avec une phrase d'aide sous
    chaque réglage qui n'est pas évident ;
  - écrans secondaires avec une seule ligne d'en-tête et un bouton retour.
- Thème système, clair ou sombre, et sept couleurs d'accent, dans une section
  « Apparence ». « Système » prend les couleurs du fond d'écran à partir
  d'Android 12 et la couleur sarcelle sur Android 10 et 11 (le rouge karaté
  n'est plus la couleur de repli). Le thème choisi avant la mise à jour est
  gardé.
- Cocher un élément, supprimer un élément (même avec ses sous-tâches) et vider
  les cochés ne posent plus de question : un bandeau « Annuler » reste quelques
  secondes en bas de l'écran.
- Les actions d'un élément (modifier, déplacer, supprimer) s'ouvrent aussi sans
  appui long, par les actions de TalkBack.

### Ajouté
- Écran « À propos » : version, « Quoi de neuf » (ce journal), ce que l'appli
  envoie sur Internet (rien), licence, code source, auteur, bibliothèques et
  crédits.
- Choix de la langue dans les réglages : Système, Français, English.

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

[Non publié]: https://github.com/auborddulit/task-norris/compare/v0.3.31...HEAD
[0.3.31]: https://github.com/auborddulit/task-norris/compare/v0.3.29...v0.3.31
[0.3.29]: https://github.com/auborddulit/task-norris/compare/v0.3.27...v0.3.29
[0.3.27]: https://github.com/auborddulit/task-norris/compare/v0.3.25...v0.3.27
[0.3.0]: https://github.com/auborddulit/task-norris/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/auborddulit/task-norris/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/auborddulit/task-norris/releases/tag/v0.1.0

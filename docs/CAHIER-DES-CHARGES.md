# Task Norris — cahier des charges

16 décembre 2026

## Objet et principe

Task Norris est une appli Android de listes simples, synchronisées avec Nextcloud. C'est une surcouche d'Agendula : Agendula fait la synchro CalDAV, Task Norris ne fait que l'affichage et n'a aucun code réseau.

- **Usage visé** : une seule personne, surtout sur téléphone, avec quatre listes au départ : Courses perso, Courses pro, Mémo perso, Mémo pro.
- **Ce que fait l'appli** : afficher des listes en onglets, cocher, ajouter, modifier, déplacer et réordonner des éléments.
- **Ce qu'elle ne fait pas** : pas de dates, de rappels, de priorités ni de sous-tâches dans l'interface. Les listes se créent, se renomment et changent de couleur dans Agendula ou sur Nextcloud.
- **Ton** : interface sobre, celle du [kit graphisme commun](https://github.com/auborddulit/kit-graphisme-app) des applis d'auborddulit. L'humour pince-sans-rire est réservé aux écrans vides.

## Décisions techniques

L'appli vise Android 10 et plus, en Kotlin et Jetpack Compose, sans permission Internet.

| Sujet | Décision |
| --- | --- |
| Nom affiché | Task Norris |
| Identifiant Android (`applicationId`) | `io.github.auborddulit.tasknorris` |
| Dépôt | [github.com/auborddulit/task-norris](https://github.com/auborddulit/task-norris) |
| Android minimum | Android 10 (API 29), comme Agendula |
| Android cible | La dernière API stable au moment du build |
| Langage et interface | Kotlin, Jetpack Compose, Material 3, et le kit graphisme commun (sous-module Git `kit-graphisme-app/`, licence MIT) |
| Langues | Français et anglais. Par défaut, l'appli suit la langue du système |
| Licence | AGPL-3.0-or-later |
| Réseau | Aucun. Pas de permission `INTERNET`, pas de statistiques, pas de publicité |
| Stockage propre | Jetpack DataStore pour les réglages et l'historique des suggestions |
| Glisser-déposer | Une bibliothèque de réordonnancement pour `LazyColumn` (par exemple *Reorderable* de Calvin-LL), ou une implémentation maison |
| Version d'Agendula requise | 1.2.0 ou plus, la version qui a ouvert le fournisseur de tâches aux autres applis |

Les dépendances restent au strict minimum. Chaque bibliothèque ajoutée doit avoir une licence compatible avec l'AGPL.

## Source des données : le fournisseur de tâches d'Agendula

Task Norris lit et écrit les tâches par le fournisseur de contenu (`ContentProvider`) d'Agendula. Celui-ci suit le contrat OpenTasks. Toute écriture passe par le même code que dans Agendula, donc la tâche est marquée pour la prochaine synchro CalDAV. Référence : `docs/CONTENT_PROVIDER.md` dans le dépôt d'Agendula, sur [codeberg.org/jlmakiola/agendula](https://codeberg.org/jlmakiola/agendula).

**Task Norris ne parle jamais au réseau : Agendula fait la synchro.**

```mermaid
flowchart LR
    NC["Nextcloud<br/>tâches sur le serveur"] <-->|CalDAV| AG["Agendula<br/>synchro + stockage"]
    AG <-->|fournisseur de tâches| TN["Task Norris<br/>affichage seulement, aucun réseau"]
    TN <-->|sur le téléphone| DS["DataStore<br/>réglages, suggestions"]
```

Nextcloud ne parle qu'à Agendula. Task Norris ne passe que par le fournisseur de tâches d'Agendula, et garde ses réglages sur le téléphone.

**Accès**

- Autorité : `de.jeanlucmakiola.agendula.tasks`
- Permissions : `de.jeanlucmakiola.agendula.permission.READ_TASKS` et `…WRITE_TASKS`. Elles sont de niveau `dangerous`, donc demandées à l'exécution.
- Visibilité du paquet : `<provider android:authorities="de.jeanlucmakiola.agendula.tasks" />` dans `<queries>` du manifeste.
- Changements : un `ContentObserver` sur `content://de.jeanlucmakiola.agendula.tasks`, avec `notifyForDescendants = true`.

**Tables utilisées**

| Table | Accès | Colonnes utilisées |
| --- | --- | --- |
| `tasklists` | Lecture seule | `_id`, `list_name`, `list_color`, `visible`, `account_name` |
| `tasks` | Lecture, ajout, modification, suppression | `_id`, `list_id`, `title`, `status`, `is_closed`, `sorting`, `parent_id`, `rrule`, `original_instance_id`, `_deleted` |

**Opérations**

| Action dans Task Norris | Écriture dans Agendula |
| --- | --- |
| Ajouter un élément | `insert` dans `tasks` : `list_id`, `title`, `sorting` = le plus grand de la liste + 1 |
| Cocher | `update` : `status` = 2 (terminé). Agendula remplit l'heure de fin et le pourcentage |
| Décocher | `update` : `status` = 0 (à faire) |
| Modifier le texte | `update` : `title` |
| Déplacer vers une autre liste | `update` : `list_id`, et `sorting` placé en bas de la liste cible |
| Réordonner | `update` de `sorting` sur les éléments déplacés, en un seul `applyBatch` |
| Supprimer | `delete` sur `tasks/<id>`. Dans une liste synchronisée, la tâche reste cachée jusqu'à ce que la synchro l'enlève du serveur |

**Ordre des éléments.** Agendula garde `sorting` sur le téléphone et ne l'envoie pas à Nextcloud. C'est voulu : l'ordre ne se transmet pas au site Nextcloud. Un élément coché garde son `sorting`, donc il revient à sa place quand on le décoche.

**Cas à gérer**

- Agendula n'est pas installé, ou sa version est antérieure à 1.2.0 : un écran d'accueil explique quoi installer, avec un lien vers F-Droid.
- Permission refusée : le même écran, avec un bouton pour la redemander.
- Agendula fonctionne « par-dessus » Tasks.org ou OpenTasks : les tables sont vides et les écritures refusées (`IllegalStateException`). Un message demande de passer Agendula sur son propre stockage.
- Liste en lecture seule côté serveur : l'écriture est refusée (`UnsupportedOperationException`). La liste est affichée sans case à cocher ni champ d'ajout.
- Sous-tâches créées ailleurs : affichées à plat. Supprimer une tâche mère supprime ses sous-tâches : elles disparaissent avec elle, et la barre « Annuler » les ramène toutes.

## Fonctions

Chaque liste s'affiche dans un onglet. On y coche, ajoute, modifie, déplace et réordonne des éléments, et le comportement des éléments cochés se règle liste par liste.

**Listes et onglets**

- Un onglet par liste choisie dans les réglages, dans l'ordre choisi. Les onglets défilent à l'horizontale, et on peut aussi balayer l'écran pour changer de liste.
- Chaque onglet montre une pastille de la couleur de la liste, son nom et le nombre d'éléments à faire.
- L'onglet actif est souligné dans la couleur de la liste. Les cases à cocher de la liste prennent aussi cette couleur.
- La dernière liste ouverte est rouverte au lancement.

**Ajouter**

- Deux modes, au choix dans les réglages, valables pour toutes les listes : un champ fixe en bas de la liste, ou un bouton + flottant qui ouvre un champ.
- Le nouvel élément s'ajoute en bas des éléments à faire. Le champ reste ouvert pour enchaîner.
- Saisir un texte vide ne fait rien. Les espaces au début et à la fin sont retirés.

**Suggestions à la saisie** (désactivables)

- Dès le premier caractère, l'appli propose jusqu'à 3 éléments déjà saisis dans la même liste, à faire ou cochés. Elle propose aussi ceux qui ont été supprimés, grâce à un historique local.
- L'historique garde au maximum 200 textes par liste, sans doublons et sans tenir compte des majuscules.
- Toucher une suggestion ajoute l'élément tout de suite.

**Réordonner**

- Une poignée ≡ à droite de chaque élément à faire, à attraper pour le glisser. L'ordre est enregistré dans Agendula et reste sur le téléphone.
- Les éléments cochés n'ont pas de poignée.

**Éléments cochés**, réglable pour chaque liste :

| Mode | Quand on coche | Quand on décoche |
| --- | --- | --- |
| Masquer | L'élément disparaît de la liste | Sans objet |
| Barrer en bas (par défaut) | Il passe barré dans une section « Cochés · N » en bas de la liste | Il revient à sa place d'avant |
| Supprimer | Il disparaît, avec une barre « Annuler » pendant 5 secondes, puis il est supprimé | Sans objet |

En mode Supprimer, la suppression a lieu quand la barre disparaît, ou plus tôt si l'appli passe en arrière-plan.

Cocher un élément affiche aussi une barre « Annuler » de quelques secondes, qui le décoche. Ce qui se défait par « Annuler » ne pose jamais de question de confirmation.

**Appui long sur un élément** : une feuille s'ouvre en bas de l'écran avec trois actions. Avec TalkBack, la même feuille s'ouvre par les actions de l'élément, sans appui long.

1. Modifier le texte, sur place.
2. Déplacer vers une autre liste, qu'on choisit parmi les autres listes affichées.
3. Supprimer, avec une barre « Annuler ».

**En-tête** : l'icône trait et le nom « Task **Norris** », le menu ⋮ de la liste ouverte, puis la roue ⚙ qui ouvre les réglages.

**Menu ⋮** (en haut à droite, avant la roue ⚙). Il ne contient jamais Réglages ni À propos.

- Partager la liste : envoie le texte par la feuille de partage d'Android. Le format est le nom de la liste, puis une ligne `- élément` par élément à faire.
- Vider les cochés : les éléments cochés de la liste ouverte disparaissent, avec une barre « Annuler », puis sont supprimés.
- Réglages de la liste.

**Liste vide** : l'icône Arcticons en gris, avec une phrase tirée au hasard à chaque affichage.

| Français | English |
| --- | --- |
| Rien à faire. Quelqu'un est déjà passé. | Nothing to do. Someone already came by. |
| Liste vide. Elle n'a pas osé résister. | Empty list. It didn't dare to resist. |
| Tout est fait. Personne n'a rien vu. | All done. Nobody saw a thing. |
| Cette liste a pris un coup de pied retourné. | This list took a roundhouse kick. |
| Plus rien. Même pas peur. | Nothing left. Not even scared. |

Les textes ne nomment jamais l'acteur : le clin d'œil passe par le nom de l'appli et le ton.

## Écrans

Les maquettes sont sur [Task Norris — maquettes](https://claude.ai/artifact/RH9Y3VM2jZvz5NYSLsf2HB), et des captures de chaque écran sont dans [`docs/maquettes/`](maquettes/). Depuis l'adoption du kit graphisme, la barre du haut est l'en-tête d'accueil du kit (icône, nom, menu ⋮, roue ⚙), avec les onglets dessous. Les écrans secondaires ont une seule ligne d'en-tête : retour et titre, sans le nom de l'appli. Le guide de style du kit (`kit-graphisme-app/GUIDE-DE-STYLE.md`) s'applique, sauf là où ce cahier des charges dit autre chose.

| Écran | Contenu |
| --- | --- |
| Liste (principal) | En-tête (icône, nom, menu ⋮, roue ⚙), onglets, éléments à faire avec poignée, section « Cochés · N », champ d'ajout ou bouton flottant « Ajouter » |
| Appui long | Feuille du bas : Modifier le texte, Déplacer vers une autre liste (les autres listes en boutons de couleur), Supprimer en rouge |
| Menu ⋮ | Partager la liste, Vider les cochés (N), Réglages de la liste |
| Saisie | Jusqu'à 3 suggestions au-dessus du champ, sous le titre « Déjà saisis » |
| Liste vide | Icône grise, phrase au hasard, barre « Annuler » après une suppression |
| Réglages d'une liste | Choix pour les éléments cochés (masquer, barrer en bas, supprimer), et un rappel que la couleur et le nom se changent dans Agendula, avec un bouton pour l'ouvrir |
| Réglages de l'appli | En cartes, dans l'ordre : listes affichées et leur ordre, affichage (ajout, lignes, suggestions), état d'Agendula, apparence (thème, accent), langue, « À propos », puis la version et la licence en pied de page |
| À propos | Icône, nom et signature, version et « Quoi de neuf » (le CHANGELOG), ce que l'appli envoie sur Internet (rien), licence, code source, auteur, bibliothèques et leurs licences, crédits |
| Accueil (sans maquette) | Si Agendula manque, est trop ancien, n'a pas la permission ou n'utilise pas son propre stockage : une explication et un bouton d'action |

**Repères visuels**

- Police du système (Roboto) dans l'appli. Seul le nom de l'appli, dans l'en-tête et l'écran À propos, est en Outfit, fournie par le kit. Inter ne sert qu'au logo des fichiers `branding/`.
- Lignes « confort » de 56 dp ou « compactes » de 44 dp. Les zones de toucher font au moins 48 dp.
- Les couleurs de l'interface viennent du kit : un fond neutre et une couleur d'accent au choix (Système, sarcelle, bleu, prune, cuivre, ocre, vert). « Système » prend les couleurs du fond d'écran à partir d'Android 12, et la couleur sarcelle sur Android 10 et 11. Les couleurs des listes ne servent qu'à la pastille, au soulignement de l'onglet et aux cases à cocher.
- Thème système, clair ou sombre. En sombre, la couleur d'une liste est éclaircie si elle n'a pas assez de contraste.

## Réglages et stockage local

Tous les réglages restent sur le téléphone, dans Jetpack DataStore. Rien n'est envoyé à Agendula ni à Nextcloud.

| Réglage | Valeurs | Par défaut | Portée |
| --- | --- | --- | --- |
| Listes affichées | Les listes d'Agendula, cochées ou non | Toutes, jusqu'à ce que l'utilisateur choisisse | Appli |
| Ordre des onglets | Glisser-déposer dans les réglages | Ordre d'Agendula | Appli |
| Mode d'ajout | Champ en bas / bouton + flottant | Champ en bas | Appli |
| Hauteur des lignes | Confort (56 dp) / compacte (44 dp) | Confort | Appli |
| Thème | Système / clair / sombre | Système | Appli |
| Couleur d'accent | Système / sarcelle / bleu / prune / cuivre / ocre / vert | Système | Appli |
| Langue | Système / français / English | Système | Appli |
| Suggestions à la saisie | Activées / désactivées | Activées | Appli |
| Éléments cochés | Masquer / barrer en bas / supprimer | Barrer en bas | Par liste |
| Dernière liste ouverte | Identifiant de liste | La première | Appli |

Les réglages par liste utilisent l'`_id` de la liste dans Agendula. Une liste qui disparaît d'Agendula disparaît des onglets, et ses réglages sont effacés. La langue passe par l'API de langue par appli d'Android 13, avec AppCompat pour Android 10 à 12. L'historique des suggestions suit les mêmes règles que les réglages par liste. Le thème et l'accent sont enregistrés avec les clés du kit (`systeme`, `clair`, `sombre`) ; les valeurs des versions précédentes (`Auto`, `Light`, `Dark`) sont converties au premier lancement.

## Identité visuelle

L'icône est une case cochée cassée net en zigzag, comme une planche au karaté. Elle est blanche sur rouge karaté. Le rouge karaté reste celui de l'icône et du logo ; l'interface, elle, prend la couleur d'accent du kit.

Signature : « Une liste ne se termine pas. Elle abandonne. » (en anglais : “Lists don't get finished. They give up.”), dans le README et l'écran À propos.

| Élément | Valeur |
| --- | --- |
| Rouge karaté | `#C62828` |
| Encre | `#1A1A1A` |
| Blanc | `#FFFFFF` |
| Police du logo | Inter SemiBold (licence OFL), convertie en tracés |
| Icône adaptative Android | Avant-plan blanc, fond `#C62828`, version monochrome pour l'icône thématisée d'Android 13 et plus |
| Icône pour les magasins | 512 × 512 px |
| Arcticons | Deux versions en trait blanc de 1 px sur 48 px : `task_norris_trait.svg` (recommandée) et `task_norris_contour.svg`. `task_norris.svg` est une copie de la version trait, au nom attendu par Arcticons |

Les fichiers sont dans le kit d'icône, au format attendu par Android (`res/drawable`, `res/mipmap-anydpi-v26`, `res/values`). Ils iront dans le dépôt, sous `app/src/main/res` et `branding/`. Le dessin de l'avant-plan reste dans la zone sûre de 66 dp sur 108, vérifiée avec un masque rond et un masque carré arrondi.

Pour l'ajout à Arcticons, il faut proposer le SVG dans le dossier `newicons` de leur dépôt GitHub, avec le composant `ComponentInfo{io.github.auborddulit.tasknorris/io.github.auborddulit.tasknorris.MainActivity}`. Ce composant est à confirmer une fois l'appli créée.

## Hors périmètre

La première version se limite aux listes simples. Ces points sont exclus, ou repoussés à plus tard :

- Dates, rappels, priorités et sous-tâches dans l'interface.
- Créer, renommer, colorer ou supprimer une liste : ça se fait dans Agendula ou sur Nextcloud.
- Synchroniser l'ordre des éléments ou des onglets avec Nextcloud.
- Partager une liste avec une autre personne.
- Widget sur l'écran d'accueil.
- Fonctionner avec Tasks.org ou OpenTasks. Le contrat est le même, donc c'est possible plus tard en changeant d'autorité.
- Version iPhone, web ou ordinateur.

## Livraison et maintenance

GitHub Actions compile l'appli. Aucun ordinateur avec Android Studio n'est nécessaire : l'APK se télécharge depuis GitHub.

**Dépôt `auborddulit/task-norris`**

- `app/` : le code Kotlin et Compose, avec les ressources du kit d'icône.
- `branding/` : les originaux SVG, le logo avec le nom, les versions Arcticons et l'icône 512 px.
- `docs/CAHIER-DES-CHARGES.md` : ce document, exporté en Markdown.
- `CLAUDE.md` : les règles du projet pour Claude Code. Il contient les décisions de ce document, le contrat du fournisseur d'Agendula, les conventions de code et les commandes de build et de test.
- `README.md` en français et en anglais, avec le logo, ce que fait l'appli et le besoin d'Agendula.
- `LICENSE` : le texte de l'AGPL-3.0.
- `fastlane/metadata/android/` : descriptions et icône, prêtes pour F-Droid plus tard.

**Compilation**

1. À chaque envoi sur `main` : compilation, tests unitaires, lint, et un APK de debug en artefact téléchargeable.
2. À chaque tag `vX.Y.Z` : un APK signé attaché à une release GitHub. La clé de signature est stockée dans les secrets du dépôt, jamais dans le code. Il faut toujours la même clé pour que les mises à jour s'installent par-dessus.
3. Numéros de version au format X.Y.Z, et `versionCode` qui augmente à chaque release.

**Tests**

- Tests unitaires de la logique sans Android : ordre et renumérotation de `sorting`, modes des éléments cochés, suggestions, format du partage en texte.
- Un test d'intégration contre un faux fournisseur qui suit le contrat d'Agendula.

**Maintenance**

- Suivre les notes de version d'Agendula, et surtout tout changement de `docs/CONTENT_PROVIDER.md`.
- Garder les dépendances à jour avec Dependabot ou Renovate.
- Ajouter un `CHANGELOG.md` au format Keep a Changelog.

## Points à vérifier

Ces points se vérifient au début du développement, sur un vrai téléphone avec Agendula et Nextcloud.

- [ ] **Ordre d'installation.** Si Task Norris est installé avant Agendula, la permission n'existe pas encore. Vérifier que la demande marche une fois Agendula installé, sinon expliquer qu'il faut réinstaller.
- [ ] **Coût d'un réordonnancement.** Changer `sorting` marque-t-il la tâche à renvoyer à Nextcloud ? Si oui, mesurer le trafic quand on déplace un élément dans une longue liste.
- [ ] **Tâches récurrentes créées ailleurs.** Proposition : les masquer et afficher « N tâches récurrentes, gérées dans Agendula ». Sinon, les cocher par la table `instances`.
- [ ] **Compatibilité avec les versions d'Agendula.** Le projet est jeune et change vite. Tester avec chaque nouvelle version, et afficher un message clair si le fournisseur répond mal.
- [ ] **Composant pour Arcticons** : à confirmer une fois l'activité principale créée.
- [ ] **Nom et icône** : faire une recherche rapide de marques et une recherche d'images inversée avant toute publication sur F-Droid.

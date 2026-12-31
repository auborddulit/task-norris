# Task Norris — cahier des charges

16 décembre 2026, mis à jour le 28 décembre 2026 (retrait du mode Agendula, rangement par rayon)

## Objet et principe

Task Norris est une appli Android de listes simples, synchronisées avec Nextcloud. Il garde les listes sur le téléphone et parle lui-même au serveur CalDAV. Le code de synchro est repris d'Agendula.

Jusqu'à la version 0.3, un second mode, « Passer par Agendula », laissait la synchro à l'appli Agendula. Il a été retiré en 0.4.

- **Usage visé** : une seule personne, surtout sur téléphone, avec quatre listes au départ : Courses perso, Courses pro, Mémo perso, Mémo pro.
- **Ce que fait l'appli** : afficher des listes en onglets, cocher, ajouter, modifier, déplacer et réordonner des éléments.
- **Ce qu'elle ne fait pas** : pas de dates, de rappels, de priorités ni de sous-tâches dans l'interface. Les listes se créent, se renomment et changent de couleur sur Nextcloud.
- **Ton** : interface sobre, celle du [kit graphisme commun](https://github.com/auborddulit/kit-graphisme-app) des applis d'auborddulit. L'humour pince-sans-rire est réservé aux écrans vides.

## Décisions techniques

L'appli vise Android 10 et plus, en Kotlin et Jetpack Compose.

| Sujet | Décision |
| --- | --- |
| Nom affiché | Task Norris |
| Identifiant Android (`applicationId`) | `io.github.auborddulit.tasknorris` |
| Dépôt | [github.com/auborddulit/task-norris](https://github.com/auborddulit/task-norris) |
| Android minimum | Android 10 (API 29) |
| Android cible | La dernière API stable au moment du build |
| Langage et interface | Kotlin, Jetpack Compose, Material 3, et le kit graphisme commun (sous-module Git `kit-graphisme-app/`, licence MIT) |
| Langues | Français et anglais. Par défaut, l'appli suit la langue du système |
| Licence | AGPL-3.0-or-later |
| Réseau | Permission `INTERNET`, pour parler uniquement au serveur que l'utilisateur configure. Pas de statistiques, pas de publicité, pas de services Google |
| Permissions | Liste fermée, vérifiée à chaque compilation : `INTERNET`, `ACCESS_NETWORK_STATE`, et celles de la synchro en arrière-plan (`WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`) |
| Identifiants | Chiffrés avec le Keystore Android, jamais écrits dans les journaux |
| Synchro | Code repris d'Agendula (MIT) et de floret-core (Apache-2.0, avec dav4jvm en MPL-2.0), mentions dans `NOTICE.md` ; base locale SQLite ; planification par WorkManager |
| Stockage propre | Jetpack DataStore pour les réglages et l'historique des suggestions. Une base locale pour les listes et les comptes |
| Glisser-déposer | Une bibliothèque de réordonnancement pour `LazyColumn` (par exemple *Reorderable* de Calvin-LL), ou une implémentation maison |

Les dépendances restent au strict minimum. Chaque bibliothèque ajoutée doit avoir une licence compatible avec l'AGPL.

## Synchronisation

- « Ajouter un compte » : la connexion est celle du kit graphisme (guide § 10), la même dans toutes les applis. L'adresse du Nextcloud, puis la connexion acceptée sur sa page, dans le navigateur (Login Flow v2), puis les listes à synchroniser. Plusieurs comptes sont possibles.
  - Le mot de passe n'est jamais saisi dans l'appli ; le serveur crée un mot de passe d'application, rendu au serveur s'il ne sert finalement pas ou quand le compte est retiré.
  - `https://` seulement. Les certificats reconnus par le téléphone sont acceptés, y compris ceux que l'utilisateur y a installés.
  - Une connexion en cours est gardée chiffrée vingt minutes : elle reprend si Android a fermé l'appli.
  - Se reconnecter garde les listes du compte et ce qui attend d'être envoyé.
- Comptes d'avant cette règle : un compte hors Nextcloud ou en `http://` s'arrête. Rien n'est effacé, l'écran du compte dit pourquoi, et ce qui n'a pas été envoyé reste visible. Un compte en `http://` repart en se reconnectant en `https://`, un compte hors Nextcloud peut seulement être gardé tel quel ou retiré.
- Les listes sont gardées sur le téléphone. Tout se fait sans réseau ; les changements partent dès qu'il revient.
- Cocher = terminé (`STATUS:COMPLETED`). L'ordre des éléments (`sorting`) reste sur le téléphone et n'est pas envoyé à Nextcloud. Un élément coché garde le sien, donc il revient à sa place quand on le décoche.
- Une liste que le serveur met en lecture seule s'affiche sans case à cocher ni champ d'ajout.
- Sous-tâches créées ailleurs : affichées à plat. Supprimer une tâche mère supprime ses sous-tâches, et la barre « Annuler » les ramène toutes.
- Tout ce que Task Norris ne montre pas (dates, rappels, notes, étiquettes, propriétés d'autres applis) est conservé tel quel sur le serveur. Seule l'étiquette de rayon est écrite, quand on corrige un rayon (voir « Rangement par rayon »).
- Conflit : si une tâche a changé à la fois sur le téléphone et sur le serveur (y compris pendant une synchro), la version du serveur gagne. La modification abandonnée est signalée par un bandeau et listée dans les réglages du compte.
- Mot de passe refusé : le compte s'arrête et demande de se reconnecter ; les modifications en attente sont gardées.
- Synchro à l'ouverture de l'appli, peu après chaque modification, à la demande (« Synchroniser maintenant », dans le menu ⋮ et les réglages) et en arrière-plan à la fréquence choisie (15 min, 30 min, 1 h, 2 h, 4 h par défaut, 12 h, 1 jour, ou jamais).
- Retirer un compte ne supprime rien sur le serveur.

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

**Réordonner** (listes non rangées par rayon)

- Une poignée ≡ à droite de chaque élément à faire, à attraper pour le glisser. L'ordre est enregistré sur le téléphone.
- Les éléments cochés n'ont pas de poignée.

**Éléments cochés**, réglable pour chaque liste :

| Mode | Quand on coche | Quand on décoche |
| --- | --- | --- |
| Masquer | L'élément disparaît de la liste | Sans objet |
| Barrer en bas (par défaut) | Il passe barré dans une section « Cochés · N » en bas de la liste | Il revient à sa place d'avant |
| Supprimer | Il disparaît, avec une barre « Annuler » pendant 8 secondes, puis il est supprimé | Sans objet |

En mode Supprimer, la suppression a lieu quand la barre disparaît, ou plus tôt si l'appli passe en arrière-plan.

Cocher un élément affiche aussi une barre « Annuler » de quelques secondes, qui le décoche. Ce qui se défait par « Annuler » ne pose jamais de question de confirmation.

**Appui long sur un élément** : une feuille s'ouvre en bas de l'écran avec trois actions (quatre dans une liste rangée par rayon : « Changer de rayon »). Avec TalkBack, la même feuille s'ouvre par les actions de l'élément, sans appui long.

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

## Rangement par rayon

Pour les listes de courses : les éléments sont groupés par rayon du magasin. Un interrupteur « Ranger par rayon » dans les réglages de chaque liste l'active ; il est éteint par défaut, et une liste non rangée se comporte comme avant. Maquettes : [`08-rayons-liste.png`](maquettes/08-rayons-liste.png) et [`09-rayons-menu-et-reglages.png`](maquettes/09-rayons-menu-et-reglages.png).

**Affichage**

- Une carte par rayon, avec son nom et le nombre d'éléments à faire. Un rayon sans rien à afficher n'a pas de carte.
- Les éléments sont par ordre alphabétique sans compter les quantités (« 1,2 kg de pommes de terre » se classe à « pommes de terre »), sans poignée. Le texte affiché ne change jamais.
- Les éléments cochés restent barrés en bas de la carte de leur rayon (pas de section « Cochés · N ») et reprennent leur place quand on les décoche. En mode Masquer ou Supprimer, la carte disparaît avec son dernier élément.
- La poignée de l'en-tête déplace un rayon, pour suivre l'ordre du magasin ; pendant le glisser, les cartes se replient sur leur en-tête. « Autres » reste en dernier, sans poignée. L'ordre est gardé par liste, sur le téléphone ; un rayon vide, donc masqué, garde sa place. Avec TalkBack : « Monter le rayon » et « Descendre le rayon » sur l'en-tête.
- Le partage en texte suit l'ordre affiché.

**Les rayons**, dans l'ordre par défaut : Fruits et légumes, Boulangerie, Viandes et poissons, Charcuterie et traiteur, Crèmerie et œufs, Entretien et maison, Hygiène et bébé, Animaux, Épicerie salée, Épicerie sucrée, Boissons, Surgelés, Autres.

**Trouver le rayon d'un article** : la première réponse gagne.

1. L'étiquette de rayon de la tâche.
2. La dernière correction faite pour le même article, gardée sur le téléphone.
3. La liste de mots (`domain/aisle/AisleKeywords.kt`, en français et en anglais) : mots entiers, sans majuscules ni accents, « œ » lu « oe », pluriel en s ou x ; le groupe de mots le plus long gagne ; « surgelé » l'emporte.
4. « Autres ».

**Corriger** : « Changer de rayon », dans le menu d'appui long. Absent d'une liste en lecture seule.

**Dans Nextcloud** : la correction écrit le nom du rayon, dans la langue de l'appli, comme étiquette de la tâche (`CATEGORIES`). Rien n'est écrit pour un rayon trouvé automatiquement. La correction remplace l'ancienne étiquette de rayon et garde toutes les autres. À la lecture, les noms français et anglais sont reconnus ; la première étiquette de rayon gagne. En cas de conflit, le serveur gagne.

**Mémoire** : l'étiquette disparaît avec la tâche, donc le téléphone retient, liste par liste, le dernier rayon de chaque article, d'après les corrections faites ici et les étiquettes reçues d'autres appareils.

Limite connue : une étiquette personnelle qui porte le nom d'un rayon (« Animaux », « Boissons »…) est prise pour le rayon, et remplacée quand on corrige.

## Écrans

Les maquettes sont sur [Task Norris — maquettes](https://claude.ai/artifact/RH9Y3VM2jZvz5NYSLsf2HB), et des captures de chaque écran sont dans [`docs/maquettes/`](maquettes/). Depuis l'adoption du kit graphisme, la barre du haut est l'en-tête d'accueil du kit (icône, nom, menu ⋮, roue ⚙), avec les onglets dessous. Les écrans secondaires ont une seule ligne d'en-tête : retour et titre, sans le nom de l'appli. Le guide de style du kit (`kit-graphisme-app/GUIDE-DE-STYLE.md`) s'applique, sauf là où ce cahier des charges dit autre chose.

| Écran | Contenu |
| --- | --- |
| Liste (principal) | En-tête (icône, nom, menu ⋮, roue ⚙), onglets, éléments à faire avec poignée, section « Cochés · N », champ d'ajout ou bouton flottant « Ajouter » |
| Appui long | Feuille du bas : Modifier le texte, Changer de rayon (liste rangée par rayon), Déplacer vers une autre liste (les autres listes en boutons de couleur), Supprimer en rouge |
| Menu ⋮ | Partager la liste, Vider les cochés (N), Réglages de la liste , « Synchroniser maintenant » |
| Saisie | Jusqu'à 3 suggestions au-dessus du champ, sous le titre « Déjà saisis » |
| Liste vide | Icône grise, phrase au hasard, barre « Annuler » après une suppression |
| Réglages d'une liste | Interrupteur « Ranger par rayon », choix pour les éléments cochés (masquer, barrer en bas, supprimer), et un rappel que la couleur et le nom se changent sur le serveur |
| Réglages de l'appli | En cartes, dans l'ordre : synchronisation (comptes, fréquence et « Synchroniser maintenant »), listes affichées et leur ordre, affichage (ajout, lignes, suggestions), apparence (thème, accent), langue, « À propos », puis la version et la licence en pied de page |
| Ajouter un compte (sans maquette) | L'écran de connexion du kit (adresse, attente du navigateur), puis les listes à synchroniser |
| Compte (sans maquette) | État de la dernière synchro, se reconnecter, listes synchronisées, modifications abandonnées et tâches mises de côté, retirer le compte (avec confirmation) |
| À propos | Icône, nom et signature, version et « Quoi de neuf » (le CHANGELOG), ce que l'appli envoie sur Internet (seulement les tâches, vers le serveur configuré), licence, code source, auteur, bibliothèques et leurs licences, crédits |
| Accueil (sans maquette) | Sans compte : l'écran de connexion du kit, avec ⚙ en haut à droite. Sans liste synchronisée : un bouton vers les réglages. Base illisible : « Réessayer » |

**Repères visuels**

- Police du système (Roboto) dans l'appli. Seul le nom de l'appli, dans l'en-tête et l'écran À propos, est en Outfit, fournie par le kit. Inter ne sert qu'au logo des fichiers `branding/`.
- Lignes « confort » de 56 dp ou « compactes » de 44 dp. Les zones de toucher font au moins 48 dp.
- Les couleurs de l'interface viennent du kit : un fond neutre et une couleur d'accent au choix (Système, grenat, abricot, genêt, sapin, torrent, gentiane). « Système » prend les couleurs du fond d'écran à partir d'Android 12, et la couleur torrent sur Android 10 et 11. Les couleurs des listes ne servent qu'à la pastille, au soulignement de l'onglet et aux cases à cocher.
- Thème système, clair ou sombre. En sombre, la couleur d'une liste est éclaircie si elle n'a pas assez de contraste.

## Réglages et stockage local

Tous les réglages restent sur le téléphone, dans Jetpack DataStore. Rien n'est envoyé à Nextcloud.

| Réglage | Valeurs | Par défaut | Portée |
| --- | --- | --- | --- |
| Fréquence de la synchro | 15 min, 30 min, 1 h, 2 h, 4 h, 12 h, 1 jour, jamais | 4 h | Appli |

| Réglage | Valeurs | Par défaut | Portée |
| --- | --- | --- | --- |
| Listes affichées | Les listes synchronisées, cochées ou non | Toutes, jusqu'à ce que l'utilisateur choisisse | Appli |
| Ordre des onglets | Glisser-déposer dans les réglages | Ordre des comptes et de leurs listes | Appli |
| Mode d'ajout | Champ en bas / bouton + flottant | Champ en bas | Appli |
| Hauteur des lignes | Confort (56 dp) / compacte (44 dp) | Confort | Appli |
| Thème | Système / clair / sombre | Système | Appli |
| Couleur d'accent | Système / grenat / abricot / genêt / sapin / torrent / gentiane | Système | Appli |
| Langue | Système / français / English | Système | Appli |
| Suggestions à la saisie | Activées / désactivées | Activées | Appli |
| Éléments cochés | Masquer / barrer en bas / supprimer | Barrer en bas | Par liste |
| Dernière liste ouverte | Identifiant de liste | La première | Appli |
| Ranger par rayon | Oui / non | Non | Par liste |
| Ordre des rayons | Glisser-déposer dans la liste | Ordre ci-dessus | Par liste |
| Rayons retenus | Dernier rayon de chaque article corrigé ou étiqueté | Vide | Par liste |

Les réglages par liste utilisent l'identifiant de la liste dans la base locale (à partir d'un milliard). Une liste qui disparaît disparaît des onglets, et ses réglages sont effacés. La langue passe par l'API de langue par appli d'Android 13, avec AppCompat pour Android 10 à 12. L'historique des suggestions suit les mêmes règles que les réglages par liste. Le thème et l'accent sont enregistrés avec les clés du kit (`systeme`, `clair`, `sombre`) ; les valeurs des versions précédentes (`Auto`, `Light`, `Dark`) sont converties au premier lancement.

## Identité visuelle

L'icône est une case cochée cassée net en zigzag, comme une planche au karaté. Elle est dessinée au trait encre sur fond corail, comme les autres applis de la famille (guide du kit, § 2). Le rouge karaté reste celui du logo ; l'interface, elle, prend la couleur d'accent du kit.

Signature : « Une liste ne se termine pas. Elle abandonne. » (en anglais : “Lists don't get finished. They give up.”), dans le README et l'écran À propos.

| Élément | Valeur |
| --- | --- |
| Rouge karaté | `#C62828` |
| Encre | `#1A1A1A` |
| Blanc | `#FFFFFF` |
| Police du logo | Inter SemiBold (licence OFL), convertie en tracés |
| Icône adaptative Android | Trait encre `#14181A`, fond corail `#FF6B5E`, le même dessin pour l'icône thématisée d'Android 13 et plus |
| Icône pour les magasins | 512 × 512 px |
| Arcticons | Deux versions en trait blanc de 1 px sur 48 px : `task_norris_trait.svg` (recommandée) et `task_norris_contour.svg`. `task_norris.svg` est une copie de la version trait, au nom attendu par Arcticons |

Les fichiers sont dans le kit d'icône, au format attendu par Android (`res/drawable`, `res/mipmap-anydpi-v26`, `res/values`). Ils iront dans le dépôt, sous `app/src/main/res` et `branding/`. Le dessin de l'avant-plan reste dans la zone sûre de 66 dp sur 108, vérifiée avec un masque rond et un masque carré arrondi.

Pour l'ajout à Arcticons, il faut proposer le SVG dans le dossier `newicons` de leur dépôt GitHub, avec le composant `ComponentInfo{io.github.auborddulit.tasknorris/io.github.auborddulit.tasknorris.MainActivity}`. Ce composant est à confirmer une fois l'appli créée.

## Hors périmètre

La première version se limite aux listes simples. Ces points sont exclus, ou repoussés à plus tard :

- Dates, rappels, priorités et sous-tâches dans l'interface.
- Créer, renommer, colorer ou supprimer une liste : ça se fait sur Nextcloud.
- Synchroniser l'ordre des éléments ou des onglets avec Nextcloud.
- Reprendre une connexion par navigateur interrompue par l'arrêt de l'appli par Android : il faut la relancer.
- Partager une liste avec une autre personne.
- Widget sur l'écran d'accueil.
- Passer par une autre appli de tâches (Agendula, Tasks.org, OpenTasks) pour la synchro.
- Version iPhone, web ou ordinateur.

## Livraison et maintenance

GitHub Actions compile l'appli. Aucun ordinateur avec Android Studio n'est nécessaire : l'APK se télécharge depuis GitHub.

**Dépôt `auborddulit/task-norris`**

- `app/` : le code Kotlin et Compose, avec les ressources du kit d'icône.
- `branding/` : les originaux SVG, le logo avec le nom, les versions Arcticons et l'icône 512 px.
- `docs/CAHIER-DES-CHARGES.md` : ce document, exporté en Markdown.
- `CLAUDE.md` : les règles du projet pour Claude Code. Il contient les décisions de ce document, les conventions de code et les commandes de build et de test.
- `README.md` en français et en anglais, avec le logo, ce que fait l'appli et comment elle synchronise.
- `LICENSE` : le texte de l'AGPL-3.0.
- `NOTICE.md` : les mentions de licence du code repris d'Agendula et de floret-core.
- `third_party/floret-core/` : la copie, non modifiée, de la couche CalDAV de floret-core.
- `fastlane/metadata/android/` : descriptions et icône, prêtes pour F-Droid plus tard.

**Compilation**

1. À chaque envoi sur `main` : compilation, tests unitaires, lint, et un APK d'essai en artefact téléchargeable.
2. À chaque tag `vX.Y.Z` : un APK signé attaché à une release GitHub. La clé de signature est stockée dans les secrets du dépôt, jamais dans le code. Il faut toujours la même clé pour que les mises à jour s'installent par-dessus.
3. Numéros de version au format X.Y.Z, et `versionCode` qui augmente à chaque release.

**Tests**

- Tests unitaires de la logique sans Android : ordre et renumérotation de `sorting`, modes des éléments cochés, suggestions, format du partage en texte.
- Synchro : lecture et écriture des VTODO, déroulement de la synchro et conflits en tests unitaires ; la base locale, l'ajout d'un compte et une synchro de bout en bout contre un faux serveur CalDAV local. Aucun test ne sort sur Internet.

**Maintenance**

- Garder les dépendances à jour avec Dependabot ou Renovate.
- Ajouter un `CHANGELOG.md` au format Keep a Changelog.

## Points à vérifier

Ces points se vérifient sur un vrai téléphone avec Nextcloud.

- [ ] **Synchro sur un vrai serveur.** Elle n'a été testée que contre un faux serveur local. À vérifier sur le téléphone : la connexion à un Nextcloud, l'aller-retour avec Nextcloud, le mode avion, et la mise à jour depuis 0.3 (y compris depuis le mode Agendula).
- [ ] **Chiffrement du mot de passe.** Le Keystore Android n'existe pas dans les tests : à vérifier qu'un compte reste connecté après un redémarrage du téléphone.
- [ ] **Composant pour Arcticons** : à confirmer une fois l'activité principale créée.
- [ ] **Nom et icône** : faire une recherche rapide de marques et une recherche d'images inversée avant toute publication sur F-Droid.

# Task Norris — règles du projet

Appli Android de listes simples, synchronisées avec Nextcloud par CalDAV. Task
Norris garde les listes dans une base locale et parle lui-même au serveur, avec
le code de synchro repris d'Agendula. Le mode « Passer par Agendula » a été
retiré en 0.4 : ne pas le réintroduire.

La référence complète est `docs/CAHIER-DES-CHARGES.md`. Les captures d'écran des
maquettes sont dans `docs/maquettes/` (elles datent d'avant la synchro
intégrée). En cas de doute, ces fichiers font foi : relis-les avant de décider.

## Décisions figées

- `applicationId` et package : `io.github.auborddulit.tasknorris`
- `minSdk` 29 (Android 10), `targetSdk` = dernière API stable
- Kotlin, Jetpack Compose, Material 3, et le kit graphisme commun : sous-module
  Git `kit-graphisme-app/` (modules `:kit-base`, `:kit-compose`, `:kit-code` et `:kit-nextcloud`), à ne jamais
  modifier depuis ce dépôt. Son guide `kit-graphisme-app/GUIDE-DE-STYLE.md`
  s'applique, sauf là où le cahier des charges dit autre chose. Thème : `KitTheme`,
  couleurs : `Kit.couleurs` ou `MaterialTheme.colorScheme`, jamais de code couleur
  dans les écrans. Textes communs : les `kit_…` du kit, sans doublon.
- Langues : français et anglais (`values/strings.xml` en anglais,
  `values-fr/strings.xml` en français). Aucun texte d'interface en dur dans le code.
- Licence AGPL-3.0-or-later. Toute dépendance doit avoir une licence compatible.
- Permission `INTERNET` : **uniquement** pour parler au serveur que l'utilisateur
  configure. Pas de statistiques, pas de publicité, pas de services Google,
  aucun autre serveur contacté.
- Les permissions du manifeste fusionné sont une liste fermée : `allowedPermissions`
  dans `app/build.gradle.kts`. La compilation échoue si une bibliothèque en ajoute
  une autre (tâche `check<Variante>Permissions`). N'allonge cette liste qu'avec
  l'accord de l'utilisateur.
- Les identifiants sont chiffrés avec le Keystore Android (`KeystoreSecretCipher`)
  et n'apparaissent jamais dans les journaux, ni dans un `toString()`.
- Réglages et historique des suggestions dans Jetpack DataStore.
- Barre du haut : `EnTeteAccueil` du kit (icône trait, « Task Norris », menu ⋮ de la
  liste ouverte, roue ⚙), onglets dessous. Le menu ⋮ ne contient ni Réglages ni À propos.
- Ce qui se défait par « Annuler » ne demande pas de confirmation.

## Synchro (résumé)

- Le code vient d'Agendula (MIT) et de floret-core (Apache-2.0, avec dav4jvm en
  MPL-2.0). Les fichiers repris gardent leur en-tête ; les mentions sont dans
  `NOTICE.md`. `third_party/floret-core/` est une copie **non modifiée** : pour la
  mettre à jour, suivre `third_party/floret-core/ORIGINE.md`.
- Une ligne de la base locale par ressource CalDAV, avec le texte iCalendar
  d'origine : seuls le titre, l'état coché, la tâche mère et l'étiquette de rayon
  (`CATEGORIES`, seulement quand l'utilisateur corrige un rayon) sont réécrits,
  tout le reste (dates, rappels, autres étiquettes, propriétés inconnues) est
  renvoyé tel quel.
- Changer le schéma de `SyncDatabase` demande d'écrire `onUpgrade` : les comptes,
  les listes et les modifications non envoyées doivent survivre à la mise à jour.
- Conflit : **le serveur gagne**, la modification locale est abandonnée et
  signalée à l'utilisateur. L'ordre (`sorting`) reste sur le téléphone.
- Mot de passe refusé : le compte s'arrête (`needsSignIn`) et n'envoie plus rien
  jusqu'à une reconnexion.
- Planification par WorkManager, seulement quand il y a du réseau.
- Les identifiants de liste commencent à un milliard (`SyncDatabase.FIRST_LIST_ID`)
  et ne changent pas : les réglages par liste et les autres applis s'y fient.
- Les tests de synchro tournent contre un faux serveur local
  (`FakeCalDavServer`, `FakeRemoteCalendar`), **jamais Internet**.

## Partage avec d'autres applis

- `data/share/SharedTasksProvider` : fournisseur exporté, **en lecture seule**, des
  listes (autorité `<paquet>.tasks`), protégé par la permission `dangerous`
  `<paquet>.permission.READ_TASKS`.
  Contrat : `docs/reference/fournisseur-task-norris.md`.
- Jamais de `selection` ni de `sortOrder` venus d'ailleurs vers la base (elle garde
  les comptes) ; jamais d'écriture.
- `SyncDatabase` prévient les autres applis à chaque écriture (`onChanged`).
- Extra `io.github.auborddulit.tasknorris.extra.LIST_ID` sur `MainActivity` :
  ouvre cette liste.

## Architecture attendue

- Une couche `data` qui seule parle à la base locale et au réseau. L'interface
  `TasksRepository` est implémentée par `LocalTasksRepository` (dans `data/sync/`,
  avec le moteur, les comptes et la planification). Les tests la remplacent par
  un faux.
- Une couche `domain` en Kotlin pur, sans import Android : modèles, ordre et
  renumérotation de `sorting`, modes des éléments cochés, suggestions, format du
  partage en texte, et pour la synchro : lecture et écriture des VTODO
  (`domain/ical`, `domain/sync/TodoCodec`), rayons (`domain/aisle` : les noms
  de `Aisle` sont écrits dans Nextcloud, les textes `aisle_…` doivent leur être
  identiques), déroulement et conflits
  (`domain/sync/CollectionSyncer`). Toute cette logique a des tests unitaires.
- Une couche `ui` en Compose, avec des `ViewModel` et des `StateFlow`.
- Pas d'injection de dépendances lourde : une construction manuelle suffit, sauf
  si le projet grossit (`TaskNorrisApplication`, `BuiltInSync`).
- Les écrans « À propos », « Quoi de neuf », vides, les panneaux du bas, les
  bandeaux et les boîtes de confirmation sont ceux du kit : ne pas les redessiner.
- Connexion : celle du kit (`kit-nextcloud`), par le navigateur, en `https`
  seulement. `AccountConnection` (dans `data/sync/`) y ajoute ce qui est propre à
  l'appli : lire les listes, les faire choisir, garder le compte. Les comptes et
  leur mot de passe chiffré restent dans `SyncDatabase`, pas dans le coffre du kit.
- Un compte d'avant cette règle (hors Nextcloud, ou en `http`) est arrêté sans rien
  effacer (`AccountStop`).

## Commandes

- Tout vérifier (comme la CI) : `./gradlew test lint assembleDebug`
- Tests unitaires seuls : `./gradlew test`
- Sans la vraie clé, l'APK est une app d'essai (`….tasknorris.dev`, signée avec la
  clé publique du kit) : elle s'installe à côté de la vraie.
- Versions des dépendances : `gradle/libs.versions.toml` (suivies par Dependabot).
- La version, la signature, la copie du journal et le contrôle des traductions
  viennent de `kit-graphisme-app/gradle/commun/app.gradle`. `kit.composeBom` et
  `kit.compileSdk` (dans `gradle.properties`) suivent les versions de l'appli.

## Publier une version

`.github/workflows/build.yml` appelle la fabrication commune du kit graphisme
(guide du kit, § 13) :

- à chaque demande de fusion : `test lint`, puis l'APK d'essai en artefact
  (`apk-essai`, appli `….tasknorris.dev`) ;
- à chaque fusion dans `main` : APK de release signé, publié en version
  `v0.4.N` et sous `latest`, avec `TaskNorris.apk` et sa somme SHA-256.

La version est `0.4.N` : `0.4` se change à la main dans `app/build.gradle.kts`
quand le propriétaire le décide, N est le numéro de fabrication. La signature
utilise les secrets `RELEASE_KEYSTORE_BASE64` et `RELEASE_KEYSTORE_PASSWORD`
(première clé du fichier). Rien n'est publié si l'empreinte du certificat n'est pas
celle inscrite dans `build.yml` (`empreinte-certificat`).

Avant chaque fusion qui change l'appli, compléter `## [Non publié]` dans
`CHANGELOG.md` : c'est la première partie des notes de version.

## Façon de travailler

- Avance par petites étapes qui compilent, une fonction à la fois. Ordre conseillé :
  1. squelette Gradle + Compose + thème + icône (déjà dans `app/src/main/res`) ;
  2. GitHub Actions : build, tests, lint, APK de debug en artefact ;
  3. lecture des listes et des tâches, écran d'accueil ;
  4. onglets, cocher, ajouter ;
  5. modes des éléments cochés, appui long, menu ⋮, partage ;
  6. glisser-déposer, suggestions, réglages ;
  7. release signée à chaque fusion (fabrication commune du kit).
- Avant chaque commit : `./gradlew test lint assembleDebug` doit passer.
- Messages de commit courts, en français, à l'impératif.
- Ne jamais mettre de clé de signature, de mot de passe ou de jeton dans le dépôt :
  ils vont dans les secrets GitHub.
- Mettre à jour `CHANGELOG.md` (format Keep a Changelog) à chaque changement visible.
- Si une décision du cahier des charges pose problème, propose une alternative
  au lieu de la contourner en silence.

## Identité visuelle

- Rouge karaté `#C62828`, encre `#1A1A1A`, blanc : pour le logo.
  L'interface prend l'accent choisi dans les réglages (kit) ; « Système » donne
  torrent sur Android 10 et 11.
- Signature : « Une liste ne se termine pas. Elle abandonne. »
- Icône adaptative : trait encre sur fond corail `#FF6B5E` (guide du kit, § 2).
  Fabriquée depuis `branding/arcticons/task_norris.svg` par `outils/icones.py` du kit :
  `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`,
  `drawable/ic_launcher_foreground.xml`, `values/icone_fond.xml`. Ne pas les
  modifier à la main.
- Écran vide : l'icône Arcticons `branding/arcticons/task_norris_trait.svg` en gris,
  convertie en vector drawable, et une phrase tirée au hasard (liste dans le
  cahier des charges, en français et en anglais). Ne jamais nommer l'acteur dans
  les textes.
- Police de l'interface : celle du système. Seul le nom de l'appli (en-tête, À propos)
  est en Outfit, fournie par le kit. Inter ne sert qu'au logo de `branding/`.

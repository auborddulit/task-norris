# Task Norris — règles du projet

Appli Android de listes simples, synchronisées avec Nextcloud par CalDAV. Deux
modes, au choix de l'utilisateur :

- **Synchro intégrée** : Task Norris garde les listes dans une base locale et
  parle lui-même au serveur, avec le code de synchro repris d'Agendula.
- **Passer par Agendula** : Agendula synchronise ; Task Norris lit et écrit les
  tâches par le fournisseur de contenu d'Agendula et n'envoie rien sur Internet.

La référence complète est `docs/CAHIER-DES-CHARGES.md`. Les captures d'écran des
maquettes sont dans `docs/maquettes/`. Le contrat du fournisseur d'Agendula est
copié dans `docs/reference/agendula-content-provider.md`. En cas de doute, ces
fichiers font foi : relis-les avant de décider.

## Décisions figées

- `applicationId` et package : `io.github.auborddulit.tasknorris`
- `minSdk` 29 (Android 10), `targetSdk` = dernière API stable
- Kotlin, Jetpack Compose, Material 3, et le kit graphisme commun : sous-module
  Git `kit-graphisme-app/` (modules `:kit-base` et `:kit-compose`), à ne jamais
  modifier depuis ce dépôt. Son guide `kit-graphisme-app/GUIDE-DE-STYLE.md`
  s'applique, sauf là où le cahier des charges dit autre chose. Thème : `KitTheme`,
  couleurs : `Kit.couleurs` ou `MaterialTheme.colorScheme`, jamais de code couleur
  dans les écrans. Textes communs : les `kit_…` du kit, sans doublon.
- Langues : français et anglais (`values/strings.xml` en anglais,
  `values-fr/strings.xml` en français). Aucun texte d'interface en dur dans le code.
- Licence AGPL-3.0-or-later. Toute dépendance doit avoir une licence compatible.
- Permission `INTERNET` : **uniquement** pour parler au serveur que l'utilisateur
  configure (synchro intégrée). Pas de statistiques, pas de publicité, pas de
  services Google, aucun autre serveur contacté. En mode Agendula, aucune requête.
- Les permissions du manifeste fusionné sont une liste fermée : `allowedPermissions`
  dans `app/build.gradle.kts`. La compilation échoue si une bibliothèque en ajoute
  une autre (tâche `check<Variante>Permissions`). N'allonge cette liste qu'avec
  l'accord de l'utilisateur.
- Les identifiants sont chiffrés avec le Keystore Android (`KeystoreSecretCipher`)
  et n'apparaissent jamais dans les journaux, ni dans un `toString()`.
- Une mise à jour depuis une version d'avant les deux modes reste en mode
  Agendula sans rien demander (`SyncModeMigration`). Une installation neuve choisit.
- Réglages et historique des suggestions dans Jetpack DataStore.
- Barre du haut : `EnTeteAccueil` du kit (icône trait, « Task Norris », menu ⋮ de la
  liste ouverte, roue ⚙), onglets dessous. Le menu ⋮ ne contient ni Réglages ni À propos.
- Ce qui se défait par « Annuler » ne demande pas de confirmation.

## Fournisseur d'Agendula (résumé)

- Autorité `de.jeanlucmakiola.agendula.tasks`.
- Permissions `de.jeanlucmakiola.agendula.permission.READ_TASKS` et `…WRITE_TASKS`,
  de niveau `dangerous` : demande à l'exécution.
- `<queries><provider android:authorities="de.jeanlucmakiola.agendula.tasks" /></queries>`
  dans le manifeste.
- `tasklists` en lecture seule ; `tasks` en lecture, `insert`, `update`, `delete`.
- Cocher = `status` 2, décocher = `status` 0. Ordre = colonne `sorting`, que
  Agendula garde sur le téléphone (non synchronisée avec Nextcloud).
- Observer `content://de.jeanlucmakiola.agendula.tasks` avec
  `notifyForDescendants = true`.
- Cas d'erreur : Agendula absent ou antérieur à 1.2.0, permission refusée, mode
  « stockage externe » d'Agendula (`IllegalStateException`), liste en lecture seule
  (`UnsupportedOperationException`). Chacun a un message clair, jamais un plantage.

## Synchro intégrée (résumé)

- Le code vient d'Agendula (MIT) et de floret-core (Apache-2.0, avec dav4jvm en
  MPL-2.0). Les fichiers repris gardent leur en-tête ; les mentions sont dans
  `NOTICE.md`. `third_party/floret-core/` est une copie **non modifiée** : pour la
  mettre à jour, suivre `third_party/floret-core/ORIGINE.md`.
- Une ligne de la base locale par ressource CalDAV, avec le texte iCalendar
  d'origine : seuls le titre, l'état coché et la tâche mère sont réécrits, tout
  le reste (dates, rappels, propriétés inconnues) est renvoyé tel quel.
- Conflit : **le serveur gagne**, la modification locale est abandonnée et
  signalée à l'utilisateur. L'ordre (`sorting`) reste sur le téléphone.
- Mot de passe refusé : le compte s'arrête (`needsSignIn`) et n'envoie plus rien
  jusqu'à une reconnexion.
- Planification par WorkManager, seulement quand il y a du réseau.
- Les identifiants de liste des deux modes ne se chevauchent pas
  (`SyncMode.listIds`) : les réglages par liste d'un mode ne touchent pas l'autre.
- Les tests de synchro tournent contre un faux serveur local
  (`FakeCalDavServer`, `FakeRemoteCalendar`), **jamais Internet**.

## Partage avec d'autres applis

- `data/share/SharedTasksProvider` : fournisseur exporté, **en lecture seule**, des
  listes de la synchro intégrée (autorité `<paquet>.tasks`), protégé par la
  permission `dangerous` `<paquet>.permission.READ_TASKS`. Rien en mode Agendula.
  Contrat : `docs/reference/fournisseur-task-norris.md`.
- Jamais de `selection` ni de `sortOrder` venus d'ailleurs vers la base (elle garde
  les comptes) ; jamais d'écriture.
- `SyncDatabase` prévient les autres applis à chaque écriture (`onChanged`).
- Extra `io.github.auborddulit.tasknorris.extra.LIST_ID` sur `MainActivity` :
  ouvre cette liste.

## Architecture attendue

- Une couche `data` qui seule parle au `ContentResolver`, à la base locale et au
  réseau. L'interface `TasksRepository` a deux implémentations :
  `ContentProviderTasksRepository` (mode Agendula) et `LocalTasksRepository`
  (synchro intégrée, dans `data/sync/` avec le moteur, les comptes et la
  planification). Les tests la remplacent par un faux.
- Une couche `domain` en Kotlin pur, sans import Android : modèles, ordre et
  renumérotation de `sorting`, modes des éléments cochés, suggestions, format du
  partage en texte, et pour la synchro : lecture et écriture des VTODO
  (`domain/ical`, `domain/sync/TodoCodec`), déroulement et conflits
  (`domain/sync/CollectionSyncer`), choix du mode (`SyncMode`). Toute cette
  logique a des tests unitaires.
- Une couche `ui` en Compose, avec des `ViewModel` et des `StateFlow`.
- Pas d'injection de dépendances lourde : une construction manuelle suffit, sauf
  si le projet grossit (`TaskNorrisApplication`, `BuiltInSync`).
- Le kit n'a pas de champ de saisie : `ui/sync/SyncParts.kt` en garde un, local.

## Commandes

- Tout vérifier (comme la CI) : `./gradlew test lint assembleDebug`
- Tests unitaires seuls : `./gradlew test`
- APK de debug : `app/build/outputs/apk/debug/app-debug.apk`
- Versions des dépendances : `gradle/libs.versions.toml` (suivies par Dependabot).
- La CI (`.github/workflows/build.yml`) fabrique l'APK de debug sans clé fixe :
  un APK d'essai ne s'installe pas par-dessus le précédent.

## Publier une version

`.github/workflows/build.yml` appelle la fabrication commune du kit graphisme
(guide du kit, § 13) :

- à chaque demande de fusion : `test lint`, puis l'APK de debug en artefact
  (`apk-essai`, appli `….tasknorris.debug`) ;
- à chaque fusion dans `main` : APK de release signé, publié en version
  `v0.3.N` et sous `latest`, avec `TaskNorris.apk` et sa somme SHA-256.

La version est `0.3.N` : `0.3` se change à la main dans `app/build.gradle.kts`
quand le propriétaire le décide, N est le numéro de fabrication. La signature
utilise les secrets `RELEASE_KEYSTORE_BASE64` et `RELEASE_KEYSTORE_PASSWORD`
(alias `task-norris`). Rien n'est publié si l'empreinte du certificat n'est pas
celle inscrite dans `build.yml` (`empreinte-certificat`).

Avant chaque fusion qui change l'appli, compléter `## [Non publié]` dans
`CHANGELOG.md` : c'est la première partie des notes de version.

## Façon de travailler

- Avance par petites étapes qui compilent, une fonction à la fois. Ordre conseillé :
  1. squelette Gradle + Compose + thème + icône (déjà dans `app/src/main/res`) ;
  2. GitHub Actions : build, tests, lint, APK de debug en artefact ;
  3. lecture des listes et des tâches depuis Agendula, écran d'accueil d'erreur ;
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

- Rouge karaté `#C62828`, encre `#1A1A1A`, blanc : pour l'icône et le logo.
  L'interface prend l'accent choisi dans les réglages (kit) ; « Système » donne
  sarcelle sur Android 10 et 11.
- Signature : « Une liste ne se termine pas. Elle abandonne. »
- Icône adaptative déjà prête : `app/src/main/res/mipmap-anydpi-v26/ic_launcher*.xml`,
  `drawable/ic_launcher_foreground.xml`, `drawable/ic_launcher_monochrome.xml`,
  `values/ic_launcher_background.xml`. Ne pas les redessiner.
- Écran vide : l'icône Arcticons `branding/arcticons/task_norris_trait.svg` en gris,
  convertie en vector drawable, et une phrase tirée au hasard (liste dans le
  cahier des charges, en français et en anglais). Ne jamais nommer l'acteur dans
  les textes.
- Police de l'interface : celle du système. Seul le nom de l'appli (en-tête, À propos)
  est en Outfit, fournie par le kit. Inter ne sert qu'au logo de `branding/`.

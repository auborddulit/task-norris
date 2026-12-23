<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="branding/logo/logo-horizontal-sombre.svg">
    <img src="branding/logo/logo-horizontal.svg" alt="Task Norris" width="420">
  </picture>
</p>

<p align="center"><em>« Une liste ne se termine pas. Elle abandonne. »</em></p>

**Français** · [English](#english)

Task Norris est une appli Android de listes simples, synchronisées avec Nextcloud.
Tu coches, tu ajoutes, tu réordonnes en glissant, et chaque liste a sa couleur.
Pas de dates, pas de rappels, pas de sous-tâches : juste des listes.

Deux façons de synchroniser, au choix au premier lancement et dans les réglages :

- **Synchro intégrée** : Task Norris se connecte lui-même à ton serveur
  (Nextcloud ou un autre serveur CalDAV). Aucune autre appli n'est nécessaire.
  Tes listes restent sur le téléphone : tu peux tout faire sans réseau, et les
  changements partent quand il revient.
- **Passer par Agendula** : [Agendula](https://codeberg.org/jlmakiola/agendula)
  (version 1.2.0 ou plus) synchronise, et Task Norris affiche ses listes. Dans ce
  mode, Task Norris n'utilise jamais Internet.

Dans les deux cas : aucune statistique, aucune publicité, aucun service Google.
En synchro intégrée, Task Norris ne parle qu'au serveur que tu as configuré.

- Onglets par liste, avec la couleur de la liste
- Éléments cochés masqués, barrés en bas ou supprimés, au choix pour chaque liste
- Suggestions pendant la saisie, partage d'une liste en texte
- Cocher, supprimer ou vider les cochés se défait d'un geste : un bandeau
  « Annuler » reste quelques secondes en bas de l'écran
- Thème système, clair ou sombre, sept couleurs d'accent, français et anglais

### Réglages

La roue ⚙ en haut à droite ouvre les réglages, dans cet ordre :

1. **Listes affichées** : les listes à montrer en onglets, et leur ordre (glisser).
2. **Affichage** : ajout par un champ fixe ou par un bouton flottant « Ajouter »,
   lignes confort ou compactes, suggestions pendant la saisie.
3. **Synchronisation** : le mode (synchro intégrée ou Agendula). En synchro
   intégrée : tes comptes, les listes synchronisées, la fréquence et
   « Synchroniser maintenant ». En mode Agendula : l'état d'Agendula.
4. **Apparence** : thème (système, clair, sombre) et couleur d'accent.
   « Système » prend les couleurs du fond d'écran à partir d'Android 12, et la
   couleur sarcelle sur Android 10 et 11.
5. **Langue** : celle du système, français ou anglais.
6. **À propos** : version, nouveautés, ce que l'appli envoie sur Internet,
   licence, code source, bibliothèques.

### Afficher tes listes ailleurs

En synchro intégrée, Task Norris partage ses listes **en lecture seule** avec les
applis que tu autorises. Par exemple, le widget
[Inspector Widget](https://github.com/auborddulit/inspector-widget) peut les montrer
sur l'écran d'accueil. L'appli te demande d'abord l'autorisation « lire tes listes
Task Norris ». Elle ne peut rien modifier, et elle ne voit jamais tes comptes ni
tes mots de passe. En mode « Passer par Agendula », ces applis lisent Agendula.
Les détails techniques sont dans
[`docs/reference/fournisseur-task-norris.md`](docs/reference/fournisseur-task-norris.md).

### Se connecter en synchro intégrée

« Ajouter un compte » propose les mêmes possibilités qu'Agendula :

- **Nextcloud** : tu donnes l'adresse du serveur, puis tu approuves la connexion
  dans le navigateur. Ton mot de passe n'est jamais saisi dans Task Norris : le
  serveur lui crée un mot de passe d'application.
- **Fastmail, iCloud, mailbox.org, Posteo, Zoho, Yandex** : ton adresse e-mail
  suffit à trouver le serveur. Fastmail et iCloud demandent un mot de passe
  d'application, et l'assistant explique où le créer. Google n'est pas possible :
  il ne propose pas ses tâches en CalDAV.
- **Autre serveur CalDAV** (Baïkal, Radicale, SOGo, DAViCal…) : l'adresse du
  serveur, un nom d'utilisateur et un mot de passe.
- **Serveur à la maison** : une adresse en `http://` est acceptée après un
  avertissement, et un certificat auto-signé après comparaison de son empreinte.

Le mot de passe est chiffré avec le Keystore d'Android et n'apparaît jamais dans
les journaux. Si une tâche est modifiée à la fois sur le téléphone et ailleurs,
la version du serveur gagne, et les réglages du compte te le signalent.

Le menu ⋮ de la liste ouverte garde ce qui concerne cette liste : la partager en
texte, vider ses éléments cochés, ses réglages (mode des éléments cochés).

> État : en cours de développement. Le cahier des charges est dans
> [`docs/CAHIER-DES-CHARGES.md`](docs/CAHIER-DES-CHARGES.md).

### Installer

Les versions signées sont sur la page
[dernière version](https://github.com/auborddulit/task-norris/releases/latest) : télécharge
`TaskNorris.apk` et ouvre-le sur le téléphone. Chaque nouvelle version
s'installe par-dessus la précédente. Un gestionnaire comme Obtainium peut suivre
les releases pour toi. Si tu choisis de passer par Agendula, installe d'abord
Agendula, puis Task Norris.

### Essayer la version de test

Chaque envoi sur GitHub produit un APK de debug. Ouvre l'onglet **Actions**,
choisis la dernière exécution réussie de **Build**, puis télécharge l'artefact
`task-norris-debug-…` en bas de la page. C'est un zip qui contient l'APK.
La version de test s'appelle « Task Norris (debug) » et s'installe à côté de la
version normale.

### Bibliothèques

| Bibliothèque | Licence |
|---|---|
| [Kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (sous-module `kit-graphisme-app/`) | MIT |
| Jetpack Compose, Material 3 | Apache-2.0 |
| AndroidX Core, AppCompat, Activity, Lifecycle | Apache-2.0 |
| Jetpack DataStore | Apache-2.0 |
| Kotlin, kotlinx.coroutines | Apache-2.0 |
| [Reorderable](https://github.com/Calvin-LL/Reorderable) | Apache-2.0 |
| [Agendula](https://codeberg.org/jlmakiola/agendula) (code repris dans `app/`) | MIT |
| [floret-core](https://codeberg.org/jlmakiola/floret-core), module `caldav` (copie dans `third_party/`) | Apache-2.0 |
| [dav4jvm](https://github.com/bitfireAT/dav4jvm) (copie dans `third_party/`) | MPL-2.0 |
| [OkHttp](https://square.github.io/okhttp/), [Okio](https://square.github.io/okio/) | Apache-2.0 |
| [dnsjava](https://github.com/dnsjava/dnsjava) | BSD-3-Clause |
| [SLF4J API](https://www.slf4j.org/) (demandée par dnsjava) | MIT |
| kotlinx.serialization | Apache-2.0 |
| AndroidX WorkManager, Room, SQLite | Apache-2.0 |

La synchro intégrée reprend du code d'Agendula et de floret-core, de Jean-Luc
Makiola. Leurs mentions de licence sont dans [`NOTICE.md`](NOTICE.md).

Le nom de l'appli est écrit en Outfit (SIL Open Font License), fournie par le kit.

Pour compiler depuis une copie du dépôt, récupère aussi le kit :
`git clone --recurse-submodules`, ou `git submodule update --init` dans une copie
existante.

Licence : [AGPL-3.0-or-later](LICENSE).

---

## English

Task Norris is an Android app for simple lists, synced with Nextcloud. Check
items off, add them, drag them into order, and give each list its own colour. No
due dates, no reminders, no subtasks: just lists.

There are two ways to sync, chosen at first launch and in the settings:

- **Built-in sync**: Task Norris connects to your server by itself (Nextcloud or
  any other CalDAV server). No other app is needed. Lists are kept on the phone,
  so everything works offline and changes are sent when the network is back.
- **Go through Agendula**: [Agendula](https://codeberg.org/jlmakiola/agendula)
  (version 1.2.0 or later) syncs, and Task Norris shows its lists. In this mode
  Task Norris never uses the Internet.

Either way: no statistics, no ads, no Google services. With built-in sync, Task
Norris only talks to the server you set up. Sign-in offers what Agendula offers:
Nextcloud (approved in the browser), Fastmail, iCloud, mailbox.org, Posteo, Zoho
and Yandex by e-mail address, any other CalDAV server by address, plain `http`
after a warning and self-signed certificates after checking the fingerprint.
Passwords are encrypted with the Android Keystore.

With built-in sync, other apps you allow can read your lists (read-only), for
example the Inspector Widget app. They never see your accounts or passwords.

*"Lists don't get finished. They give up."*

The ⚙ button opens the settings: lists shown as tabs and their order, display,
sync status, appearance (system, light or dark theme and an accent colour),
language and About. The ⋮ menu holds what concerns the open list. Checking,
deleting or clearing checked items can be undone from a banner at the bottom.

Libraries: the shared [Kit graphisme](https://github.com/auborddulit/kit-graphisme-app)
(MIT, Git submodule in `kit-graphisme-app/`: clone with `--recurse-submodules`),
Jetpack Compose and Material 3, AndroidX, DataStore, Kotlin and coroutines,
Reorderable, OkHttp and Okio, kotlinx.serialization, WorkManager (all
Apache-2.0), dnsjava (BSD-3-Clause) and SLF4J API (MIT). Built-in sync reuses
code from Agendula (MIT) and floret-core (Apache-2.0, with dav4jvm under
MPL-2.0), by Jean-Luc Makiola: see [`NOTICE.md`](NOTICE.md). The app name uses
the Outfit font (SIL OFL).

> Status: in development. The specification (in French) is in
> [`docs/CAHIER-DES-CHARGES.md`](docs/CAHIER-DES-CHARGES.md).

### Install

Signed releases are on the
[latest release](https://github.com/auborddulit/task-norris/releases/latest) page: download
`TaskNorris.apk` and open it on your phone. Each new release installs
over the previous one. An app such as Obtainium can track releases for you.
If you choose to go through Agendula, install Agendula first, then Task Norris.

### Try the test build

Every push to GitHub builds a debug APK. Open the **Actions** tab, pick the
latest successful **Build** run, and download the `task-norris-debug-…`
artifact at the bottom of the page. It is a zip that holds the APK. The test
build is called "Task Norris (debug)" and installs next to the regular app.

Licence: [AGPL-3.0-or-later](LICENSE).

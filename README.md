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

Task Norris ne se connecte jamais à Internet. Il s'appuie sur
[Agendula](https://codeberg.org/jlmakiola/agendula) (version 1.2.0 ou plus), qui
synchronise les tâches avec Nextcloud par CalDAV.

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
3. **Synchronisation** : l'état d'Agendula et le compte Nextcloud.
4. **Apparence** : thème (système, clair, sombre) et couleur d'accent.
   « Système » prend les couleurs du fond d'écran à partir d'Android 12, et la
   couleur sarcelle sur Android 10 et 11.
5. **Langue** : celle du système, français ou anglais.
6. **À propos** : version, nouveautés, licence, code source, bibliothèques.

Le menu ⋮ de la liste ouverte garde ce qui concerne cette liste : la partager en
texte, vider ses éléments cochés, ses réglages (mode des éléments cochés).

> État : en cours de développement. Le cahier des charges est dans
> [`docs/CAHIER-DES-CHARGES.md`](docs/CAHIER-DES-CHARGES.md).

### Installer

Les versions signées sont sur la page
[Releases](https://github.com/auborddulit/task-norris/releases) : télécharge
`task-norris-X.Y.Z.apk` et ouvre-le sur le téléphone. Chaque nouvelle version
s'installe par-dessus la précédente. Un gestionnaire comme Obtainium peut suivre
les releases pour toi. Installe d'abord Agendula, puis Task Norris.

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

Task Norris never connects to the Internet. It relies on
[Agendula](https://codeberg.org/jlmakiola/agendula) (version 1.2.0 or later),
which syncs tasks with Nextcloud over CalDAV.

*"Lists don't get finished. They give up."*

The ⚙ button opens the settings: lists shown as tabs and their order, display,
sync status, appearance (system, light or dark theme and an accent colour),
language and About. The ⋮ menu holds what concerns the open list. Checking,
deleting or clearing checked items can be undone from a banner at the bottom.

Libraries: the shared [Kit graphisme](https://github.com/auborddulit/kit-graphisme-app)
(MIT, Git submodule in `kit-graphisme-app/`: clone with `--recurse-submodules`),
Jetpack Compose and Material 3, AndroidX, DataStore, Kotlin and coroutines,
Reorderable (all Apache-2.0). The app name uses the Outfit font (SIL OFL).

> Status: in development. The specification (in French) is in
> [`docs/CAHIER-DES-CHARGES.md`](docs/CAHIER-DES-CHARGES.md).

### Install

Signed releases are on the
[Releases](https://github.com/auborddulit/task-norris/releases) page: download
`task-norris-X.Y.Z.apk` and open it on your phone. Each new release installs
over the previous one. An app such as Obtainium can track releases for you.
Install Agendula first, then Task Norris.

### Try the test build

Every push to GitHub builds a debug APK. Open the **Actions** tab, pick the
latest successful **Build** run, and download the `task-norris-debug-…`
artifact at the bottom of the page. It is a zip that holds the APK. The test
build is called "Task Norris (debug)" and installs next to the regular app.

Licence: [AGPL-3.0-or-later](LICENSE).

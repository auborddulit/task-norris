<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="branding/logo/logo-horizontal-sombre.svg">
    <img src="branding/logo/logo-horizontal.svg" alt="Task Norris" width="420">
  </picture>
</p>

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
- Material You, thème clair et sombre, français et anglais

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

Licence : [AGPL-3.0-or-later](LICENSE).

---

## English

Task Norris is an Android app for simple lists, synced with Nextcloud. Check
items off, add them, drag them into order, and give each list its own colour. No
due dates, no reminders, no subtasks: just lists.

Task Norris never connects to the Internet. It relies on
[Agendula](https://codeberg.org/jlmakiola/agendula) (version 1.2.0 or later),
which syncs tasks with Nextcloud over CalDAV.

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

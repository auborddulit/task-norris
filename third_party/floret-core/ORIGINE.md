# floret-core : la couche CalDAV reprise d'Agendula

Ce dossier contient une copie de deux modules de
[floret-core](https://codeberg.org/jlmakiola/floret-core), la bibliothèque sur
laquelle [Agendula](https://codeberg.org/jlmakiola/agendula) appuie sa
synchronisation :

- `dav/` : le client WebDAV (dav4jvm 2.2.1 de bitfire web engineering, modifié
  par l'auteur d'Agendula). Licence **MPL-2.0**, fichier par fichier : texte dans
  `dav/LICENSE`, origine et liste des changements dans `dav/PROVENANCE.md`.
- `caldav/` : la couche CalDAV (découverte du serveur, connexion, certificats,
  Nextcloud Login Flow v2, lecture et écriture des collections).
  Licence **Apache-2.0** : texte dans `LICENSE`, mention obligatoire dans `NOTICE`.
  Copyright 2026 Jean-Luc Makiola.

## D'où vient cette copie

Archive de la branche `main` de floret-core, reçue le 17 décembre 2026 (la
dernière modification des fichiers y date du 14 décembre 2026). Les modules
`carddav`, `vcard`, `ical`, `core-time` et `core-reminders` de floret-core ne
sont pas repris : Task Norris n'en a pas besoin.

## Ce qui a été changé

**Rien.** Les sources, les tests et les fichiers `build.gradle.kts` des deux
modules sont ceux de floret-core, à l'octet près. Ce fichier `ORIGINE.md` est le
seul ajout. Pour que les fichiers de compilation d'origine marchent tels quels :

- `settings.gradle.kts` (à la racine de Task Norris) déclare les modules sous
  leurs noms d'origine, `:dav` et `:caldav` ;
- `gradle/libs.versions.toml` porte les mêmes noms de dépendances et les mêmes
  versions que le catalogue de floret-core ;
- `build.gradle.kts` (racine) fixe la cible Java 17, comme le fait la racine de
  floret-core.

Si un fichier de `dav/` doit un jour être modifié, il reste sous MPL-2.0, garde
son en-tête, et le changement s'ajoute à `dav/PROVENANCE.md`.

## Pourquoi une copie et pas un sous-module Git

Un sous-module ferait dépendre chaque compilation (y compris la CI de GitHub)
d'un téléchargement depuis Codeberg. Une copie garde la compilation autonome et
reproductible. Pour mettre à jour : remplacer `dav/` et `caldav/` par ceux d'une
archive plus récente, relancer `./gradlew :dav:test :caldav:test`, et corriger la
date ci-dessus.

## Tests

`./gradlew test` lance aussi `:dav:test` et `:caldav:test`, la suite d'origine,
contre un faux serveur local (MockWebServer). Aucun test ne sort sur Internet.

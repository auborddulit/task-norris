# Mentions et licences du code repris

Task Norris est publié sous licence [AGPL-3.0-or-later](LICENSE). Sa synchro
intégrée reprend du code d'autres projets libres. Leurs licences demandent de
garder leurs mentions : les voici. Elles sont toutes compatibles avec l'AGPL.

| Code repris | Où il se trouve | Auteur | Licence |
|---|---|---|---|
| [Agendula](https://codeberg.org/jlmakiola/agendula) : lecture et écriture des tâches au format iCalendar, moteur de synchro, comptes, connexion, planification | fichiers de `app/src/` dont l'en-tête dit « Agendula » | Jean-Luc Makiola | MIT |
| [floret-core](https://codeberg.org/jlmakiola/floret-core), module `caldav` : découverte du serveur, connexion, certificats, CalDAV | `third_party/floret-core/caldav/` | Jean-Luc Makiola | Apache-2.0 |
| [dav4jvm](https://github.com/bitfireAT/dav4jvm) 2.2.1, modifié dans floret-core : client WebDAV | `third_party/floret-core/dav/` | Ricki Hirner (bitfire web engineering) et contributeurs | MPL-2.0 |
| [Shopping List pour Nextcloud](https://github.com/otherworld-dev/Shopping-List) : mots français et anglais des rayons | `app/src/main/java/…/domain/aisle/AisleKeywords.kt` | otherworld-dev | AGPL-3.0-or-later |
| [Harry Popote](https://github.com/auborddulit/harry-popote) : découpage quantité, unité, nom d'un ingrédient | `app/src/main/java/…/domain/aisle/ItemName.kt` | Lukas Neugebauer | MIT |

## Agendula (MIT)

Les fichiers repris ou adaptés d'Agendula portent un en-tête qui nomme le
fichier d'origine et résume les changements. Ils restent sous la licence MIT
d'Agendula, dont voici le texte, à conserver :

```
MIT License

Copyright (c) 2026 Jean-Luc Makiola

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## floret-core (Apache-2.0) et dav4jvm (MPL-2.0)

Copie non modifiée de deux modules de floret-core, Copyright 2026 Jean-Luc
Makiola. Textes et mentions d'origine, à conserver :

- licence Apache-2.0 : [`third_party/floret-core/LICENSE`](third_party/floret-core/LICENSE) ;
- mention obligatoire : [`third_party/floret-core/NOTICE`](third_party/floret-core/NOTICE) ;
- licence MPL-2.0 de dav4jvm : [`third_party/floret-core/dav/LICENSE`](third_party/floret-core/dav/LICENSE),
  et la liste des changements faits par l'auteur de floret-core :
  [`third_party/floret-core/dav/PROVENANCE.md`](third_party/floret-core/dav/PROVENANCE.md) ;
- d'où vient la copie et comment la mettre à jour :
  [`third_party/floret-core/ORIGINE.md`](third_party/floret-core/ORIGINE.md).

La MPL-2.0 s'applique fichier par fichier : un fichier de `dav/` modifié reste
sous MPL-2.0 et son code source reste publié, ce que ce dépôt assure.

## Bibliothèques

Les bibliothèques téléchargées à la compilation, et leurs licences, sont listées
dans le [README](README.md#bibliothèques) et dans l'écran « À propos » de l'appli.
L'icône « synchroniser » vient des Material Icons de Google (Apache-2.0).

## Shopping List pour Nextcloud (AGPL-3.0-or-later)

Les mots des rayons partent des fichiers `fr.json` et `en.json` de Shopping
List (version aa3120c), redistribués sous la même licence que Task Norris :
son texte est dans [LICENSE](LICENSE).

## Harry Popote (MIT)

```
MIT License

Copyright (c) 2021 Lukas Neugebauer

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

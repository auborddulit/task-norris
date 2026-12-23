# Fournisseur de listes de Task Norris

Task Norris montre aux autres applis, **en lecture seule**, les listes de la
synchro intégrée. Un widget d'agenda (Inspector Widget, par exemple) peut ainsi
afficher leurs éléments.

En mode « Passer par Agendula », le fournisseur ne renvoie rien : ces listes se
lisent déjà dans le fournisseur d'Agendula.

## Accès

- Autorité : `io.github.auborddulit.tasknorris.tasks`
  (version de test : `io.github.auborddulit.tasknorris.debug.tasks`).
- Permission : `io.github.auborddulit.tasknorris.permission.READ_TASKS`
  (version de test : `io.github.auborddulit.tasknorris.debug.permission.READ_TASKS`).
  Elle est de niveau `dangerous` : l'appli la déclare avec `<uses-permission>`,
  puis la demande à l'utilisateur pendant qu'elle tourne.
- Visibilité (Android 11 et plus) :
  `<queries><package android:name="io.github.auborddulit.tasknorris" /></queries>`.
- Changements : observer `content://io.github.auborddulit.tasknorris.tasks` avec
  `notifyForDescendants = true`. Une notification part à chaque écriture dans la
  base de la synchro intégrée, et quand l'utilisateur change de mode.

## Tables

`content://…tasks/tasklists`

| Colonne | Type | Sens |
|---|---|---|
| `_id` | entier | Numéro de la liste (à partir de 1 000 000 000) |
| `list_name` | texte | Nom de la liste |
| `list_color` | entier | Couleur ARGB |
| `account_name` | texte | Compte (« utilisateur@serveur ») |
| `read_only` | 0 ou 1 | Liste que le serveur ne laisse pas modifier |

`content://…tasks/tasks`

| Colonne | Type | Sens |
|---|---|---|
| `_id` | entier | Numéro de l'élément |
| `list_id` | entier | Sa liste |
| `list_color` | entier | Couleur ARGB de sa liste |
| `title` | texte | Titre |
| `is_closed` | 0 ou 1 | 1 : élément coché |
| `parent_id` | entier ou nul | Élément parent (sous-tâche) |
| `sorting` | entier ou nul | Ordre gardé sur le téléphone |
| `is_recurring` | 0 ou 1 | Tâche répétée |

Les éléments n'ont pas de date : Task Norris n'en gère pas.

## Règles

- Le paramètre `list_id`, répétable, limite la lecture à certaines listes :
  `tasks?list_id=1000000001&list_id=1000000002`. Il marche aussi pour `tasklists`.
- `selection`, `selectionArgs` et `sortOrder` sont refusés
  (`IllegalArgumentException`) : rien de ce qu'envoie une autre appli n'arrive
  jusqu'à la base, qui garde aussi les comptes.
- Une colonne inconnue dans `projection` est refusée de la même façon.
- `insert`, `update` et `delete` lèvent `UnsupportedOperationException`.

## Ouvrir une liste

Lancer `io.github.auborddulit.tasknorris.MainActivity` avec l'extra
`io.github.auborddulit.tasknorris.extra.LIST_ID` (un `long`, la colonne `list_id`)
ouvre Task Norris sur cette liste, si elle fait partie des listes affichées.

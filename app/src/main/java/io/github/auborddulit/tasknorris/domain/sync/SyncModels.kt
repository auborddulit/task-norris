/*
 * Adapté d'Agendula (https://codeberg.org/jlmakiola/agendula), fichiers
 * app/src/full/java/de/jeanlucmakiola/agendula/data/sync/SyncReport.kt,
 * SyncStore.kt et QuarantineStore.kt.
 * Copyright (c) 2026 Jean-Luc Makiola. Licence MIT : texte dans NOTICE.md,
 * à la racine du dépôt.
 * SPDX-License-Identifier: MIT
 *
 * Changements pour Task Norris : une ligne par ressource CalDAV (le fichier
 * iCalendar entier) au lieu d'une ligne par composant ; pas de rappels, pas de
 * notifications poussées ; une révision par ligne pour ne pas perdre une
 * modification faite pendant une synchro.
 */
package io.github.auborddulit.tasknorris.domain.sync

/** Une liste synchronisée, telle que le moteur en a besoin. */
data class SyncList(
    val id: Long,
    val name: String,
    val readOnly: Boolean,
    /** Le curseur RFC 6578 de la dernière synchro, s'il y en a un. */
    val syncToken: String?,
)

/**
 * Une ressource CalDAV gardée sur le téléphone : une tâche et son fichier.
 *
 * [href] et [eTag] sont `null` tant que la tâche n'a jamais été envoyée. [body]
 * est le dernier fichier connu du serveur ; les colonnes [title], [isDone],
 * [parentUid] et [aisleTag] sont la vérité locale, que l'envoi recopie dans le fichier.
 */
data class SyncRow(
    val id: Long = 0L,
    val listId: Long,
    val uid: String,
    val href: String? = null,
    val eTag: String? = null,
    val body: String? = null,
    val title: String = "",
    val isDone: Boolean = false,
    val parentUid: String? = null,
    val isRecurring: Boolean = false,
    val isConfidential: Boolean = false,
    /** Ordre local, jamais envoyé au serveur (comme dans Agendula). */
    val sorting: Long? = null,
    /** Une modification locale attend d'être envoyée. */
    val isDirty: Boolean = false,
    /** Supprimée ici, suppression pas encore envoyée. */
    val isDeleted: Boolean = false,
    /** Augmente à chaque modification locale. */
    val revision: Long = 0L,
    /** L'étiquette de rayon, telle qu'elle est écrite dans le fichier. */
    val aisleTag: String? = null,
) {
    /**
     * What quarantine counts this resource under: the href once it has one, and
     * the UID before that — a resource that has never been uploaded still has to
     * be countable, or a body the server refuses forever is retried forever.
     */
    val key: String get() = href ?: "uid:$uid"

    val fields: TodoFields
        get() = TodoFields(uid, title, isDone, parentUid, isRecurring, isConfidential, aisleTag)
}

/** Ce qu'a donné l'écriture d'un fichier téléchargé : la ligne, et la modification locale qu'il a fallu abandonner. */
data class Applied(val id: Long, val discarded: DiscardedEdit? = null)

/** Ce que le moteur lit et écrit sur le téléphone. La couche data l'implémente. */
interface SyncStore {
    fun rowsIn(listId: Long): List<SyncRow>

    /**
     * Écrit une ressource téléchargée ([row].id à 0 : nouvelle ligne).
     *
     * Si la ligne a été modifiée sur le téléphone depuis la lecture ([row].revision
     * a changé) : quand le serveur a aussi changé le fichier (autre ETag), le
     * serveur gagne et la modification abandonnée est rendue ; sinon, seuls le
     * fichier, son adresse et son ETag sont remplacés, et la modification reste à
     * envoyer.
     */
    fun applyDownload(row: SyncRow): Applied

    /**
     * Note l'adresse, l'ETag et le fichier envoyé. La ligne n'est plus « à envoyer »,
     * sauf si elle a encore changé pendant l'envoi.
     */
    fun markSynced(row: SyncRow, href: String, eTag: String?, body: String)

    /** Annule une suppression locale que le serveur a refusée (sa version est plus récente). */
    fun clearTombstone(id: Long)

    fun deleteAll(ids: List<Long>)

    /** One column, deliberately: a whole-row update would revert what the user changed meanwhile. */
    fun setListReadOnly(listId: Long, readOnly: Boolean)

    /** The RFC 6578 cursor. Null resets the collection to a full reconciliation. */
    fun setSyncToken(listId: Long, token: String?)
}

/**
 * What a sync did, and — the part that matters — what it destroyed.
 *
 * ⚠️ Conflict policy is **server wins, local edit discarded**. That policy
 * terminates, but on its own it is indistinguishable from data loss: the user's
 * edit is gone and nothing said so. [discardedEdits] is why this type exists.
 */
data class SyncReport(
    val listId: Long,
    val listName: String,
    val downloaded: Int = 0,
    val uploaded: Int = 0,
    val deletedRemotely: Int = 0,
    val deletedLocally: Int = 0,
    /** Local edits thrown away because the server's copy was newer. */
    val discardedEdits: List<DiscardedEdit> = emptyList(),
    /** Resources the collection gave up on, so the rest of it could finish. */
    val quarantined: List<QuarantinedResource> = emptyList(),
    /** Writes sent without `If-Match` because the server offers no usable validator. */
    val unconditionalWrites: Int = 0,
    /** Whether this run reconciled against a full listing rather than a change log. */
    val reconciledInFull: Boolean = false,
    /** Why the change-log path was abandoned, on a run the full path then completed. */
    val incrementalNote: String? = null,
    /**
     * The server refused our credentials.
     *
     * ⚠️ Escalates to the whole account and stops it: Nextcloud's brute-force
     * protection throttles per source IP, so a client that keeps retrying a dead
     * app password takes the user's other clients down with it.
     */
    val authFailure: Boolean = false,
    /** Set when the collection failed as a whole. The account keeps going. */
    val failure: String? = null,
) {
    val hadWork: Boolean
        get() = downloaded > 0 || uploaded > 0 || deletedRemotely > 0 || deletedLocally > 0
}

/** One local edit that lost to the server. */
data class DiscardedEdit(
    val uid: String,
    val title: String?,
    val cause: Cause,
) {
    enum class Cause {
        /** The server's copy changed after we last read it. */
        SERVER_NEWER,

        /** The task was deleted on the server while it was edited here. */
        DELETED_ON_SERVER,

        /** Deleted here, but changed on the server after that. The delete lost. */
        DELETE_LOST,
    }
}

/**
 * A resource the collection stopped trying.
 *
 * ⚠️ Quarantine is a **counter, not a backoff**: the failure has to be contained
 * to the resource that caused it, and the rest of the collection has to complete.
 */
data class QuarantinedResource(
    val href: String,
    val reason: String,
    val failures: Int,
)

object Quarantine {
    /** Failures after which a resource is skipped. */
    const val THRESHOLD = 3

    fun key(listId: Long, href: String) = "$listId|$href"

    /** Le début des clés d'une liste, pour les oublier avec elle. */
    fun prefix(listId: Long) = "$listId|"
}

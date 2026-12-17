package io.github.auborddulit.tasknorris.ui.sync

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.jeanlucmakiola.caldav.ServerCertificate
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.tasknorris.R
import io.github.auborddulit.tasknorris.data.sync.AccountSummary
import io.github.auborddulit.tasknorris.data.sync.NoticeRecord
import io.github.auborddulit.tasknorris.domain.SyncIntervals
import io.github.auborddulit.tasknorris.domain.SyncMode
import io.github.auborddulit.tasknorris.domain.sync.DiscardedEdit
import io.github.auborddulit.tasknorris.domain.sync.SyncFailure

/**
 * Premier lancement : « Synchro intégrée » ou « Passer par Agendula ». Deux
 * cartes à toucher, sans bouton principal : aucun des deux choix n'est « le bon ».
 */
@Composable
fun ModeChoiceScreen(onChosen: (SyncMode) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        StepTitle(stringResource(R.string.mode_choose_title))
        StepBody(stringResource(R.string.mode_choose_body))
        Spacer(Modifier.height(20.dp))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            LigneReglage(
                titre = stringResource(R.string.mode_builtin),
                sousTitre = stringResource(R.string.mode_builtin_body),
                onClick = { onChosen(SyncMode.BuiltIn) },
            )
        }
        Spacer(Modifier.height(12.dp))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            LigneReglage(
                titre = stringResource(R.string.mode_agendula),
                sousTitre = stringResource(R.string.mode_agendula_body),
                onClick = { onChosen(SyncMode.Agendula) },
            )
        }
    }
}

/** Le choix du mode dans les réglages : sélecteur à deux cases du kit et une phrase d'aide. */
@Composable
fun SyncModeSetting(mode: SyncMode?, onMode: (SyncMode) -> Unit) {
    Carte {
        Selecteur(
            options = listOf(
                SyncMode.BuiltIn to stringResource(R.string.mode_builtin_short),
                SyncMode.Agendula to stringResource(R.string.mode_agendula_short),
            ),
            choisi = mode,
            onChoix = { chosen -> chosen?.let(onMode) },
        )
        Aide(
            stringResource(
                if (mode == SyncMode.BuiltIn) R.string.settings_sync_mode_help_builtin else R.string.settings_sync_mode_help_agendula,
            ),
        )
    }
}

/**
 * Synchro intégrée, dans les réglages : les comptes (état, dernière synchro),
 * « Ajouter un compte », la fréquence en arrière-plan et « Synchroniser maintenant ».
 */
@Composable
fun BuiltInSyncSettings(
    viewModel: SyncSettingsViewModel,
    onAccount: (Long) -> Unit,
    onAddAccount: () -> Unit,
) {
    val accounts by viewModel.summaries.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val interval by viewModel.intervalMinutes.collectAsStateWithLifecycle()
    var showIntervals by rememberSaveable { mutableStateOf(false) }

    Carte(Modifier.padding(top = 12.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
        accounts.forEach { account ->
            LigneReglage(
                titre = account.name,
                sousTitre = account.statusText(),
                onClick = { onAccount(account.id) },
                couleurTitre = if (account.needsSignIn) Kit.couleurs.erreur else Kit.couleurs.texte,
            )
            Separateur()
        }
        LigneReglage(titre = stringResource(R.string.settings_sync_add_account), onClick = onAddAccount)
    }

    if (accounts.isNotEmpty()) {
        Carte(Modifier.padding(top = 12.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
            LigneReglage(
                titre = stringResource(R.string.menu_sync_now),
                sousTitre = if (syncing) stringResource(R.string.settings_syncing) else null,
                onClick = viewModel::syncNow,
                chevron = false,
            )
            Separateur()
            val state = stringResource(if (showIntervals) R.string.about_libraries_open else R.string.about_libraries_closed)
            LigneReglage(
                titre = stringResource(R.string.settings_sync_frequency),
                valeur = stringResource(intervalLabel(interval)),
                onClick = { showIntervals = !showIntervals },
                modifier = Modifier.semantics { stateDescription = state },
            )
            if (showIntervals) {
                // Huit choix : trop pour le sélecteur à cases du kit, d'où cette liste à repli.
                val selectedLabel = stringResource(R.string.sync_interval_selected)
                SyncIntervals.PRESETS.forEach { minutes ->
                    Separateur()
                    val selected = minutes == interval
                    LigneReglage(
                        titre = stringResource(intervalLabel(minutes)),
                        onClick = {
                            viewModel.setInterval(minutes)
                            showIntervals = false
                        },
                        chevron = false,
                        couleurTitre = if (selected) Kit.couleurs.accent else Kit.couleurs.texte,
                        modifier = Modifier.semantics { if (selected) stateDescription = selectedLabel },
                    )
                }
            }
        }
        Aide(
            stringResource(R.string.settings_sync_frequency_help),
            Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
        )
    }
}

@StringRes
private fun intervalLabel(minutes: Int): Int = when (minutes) {
    15 -> R.string.sync_interval_15
    30 -> R.string.sync_interval_30
    60 -> R.string.sync_interval_60
    120 -> R.string.sync_interval_120
    720 -> R.string.sync_interval_720
    1440 -> R.string.sync_interval_1440
    SyncIntervals.MANUAL -> R.string.sync_interval_manual
    else -> R.string.sync_interval_240
}

/** L'état d'un compte en une phrase : ce qui bloque d'abord, sinon la dernière synchro. */
@Composable
private fun AccountSummary.statusText(): String {
    val parts = buildList {
        add(stateText())
        if (pendingChanges > 0) add(pluralStringResource(R.plurals.account_pending, pendingChanges, pendingChanges))
    }
    return parts.joinToString("\n")
}

@Composable
private fun AccountSummary.stateText(): String {
    if (needsSignIn) return stringResource(R.string.account_status_sign_in)
    val error = lastSyncError
    if (error != null) {
        val failure = SyncFailure.of(error)
        return when (failure.kind) {
            SyncFailure.Kind.SIGN_IN -> stringResource(R.string.account_status_sign_in)
            SyncFailure.Kind.UNREACHABLE -> stringResource(R.string.account_status_unreachable)
            SyncFailure.Kind.CERTIFICATE -> stringResource(R.string.account_status_certificate)
            SyncFailure.Kind.SERVER -> failure.httpCode?.let { stringResource(R.string.account_status_server, it) }
                ?: stringResource(R.string.account_status_other)
            SyncFailure.Kind.MISCONFIGURED -> stringResource(R.string.account_status_misconfigured)
            SyncFailure.Kind.OTHER -> stringResource(R.string.account_status_other)
        }
    }
    val at = lastSyncAt ?: return stringResource(R.string.account_status_never)
    return stringResource(R.string.account_status_synced, relativeTime(at))
}

/** « il y a 5 minutes », « hier » : donné par Android dans la langue de l'appli. */
private fun relativeTime(atMillis: Long): String = DateUtils.getRelativeTimeSpanString(
    atMillis,
    System.currentTimeMillis(),
    DateUtils.MINUTE_IN_MILLIS,
    DateUtils.FORMAT_ABBREV_RELATIVE,
).toString()

/**
 * Le détail d'un compte : état, reconnexion, listes synchronisées, messages de
 * la synchro, et « Retirer ce compte » (avec confirmation : cela ne se défait pas).
 */
@Composable
fun AccountScreen(
    accountId: Long,
    viewModel: SyncSettingsViewModel,
    onBack: () -> Unit,
    onLists: () -> Unit,
    onSignIn: () -> Unit,
) {
    val accounts by viewModel.summaries.collectAsStateWithLifecycle()
    val notices by viewModel.notices.collectAsStateWithLifecycle()
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(accountId) { viewModel.openAccount(accountId) }

    val account = accounts.firstOrNull { it.id == accountId }
    if (account == null) {
        // Le compte vient d'être retiré (ou n'est pas encore lu) : rien à montrer.
        SyncScaffold(title = "", onBack = onBack) {}
        return
    }

    SyncScaffold(title = account.name, onBack = onBack) {
        TitreSection(stringResource(R.string.account_section_state))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            LigneReglage(
                titre = account.stateText(),
                sousTitre = listOfNotNull(
                    lastSyncLine(account),
                    account.pendingChanges.takeIf { it > 0 }
                        ?.let { pluralStringResource(R.plurals.account_pending, it, it) },
                ).joinToString("\n").ifEmpty { null },
                couleurTitre = if (account.needsSignIn) Kit.couleurs.erreur else Kit.couleurs.texte,
            )
            if (!account.needsSignIn) {
                Separateur()
                LigneReglage(
                    titre = stringResource(R.string.menu_sync_now),
                    sousTitre = if (syncing) stringResource(R.string.settings_syncing) else null,
                    onClick = viewModel::syncNow,
                    chevron = false,
                )
            }
        }
        if (account.needsSignIn) {
            Aide(
                stringResource(R.string.account_sign_in_body),
                Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 12.dp),
            )
            BoutonPrincipal(stringResource(R.string.account_sign_in_again), onClick = onSignIn)
        }

        TitreSection(stringResource(R.string.account_section_connection))
        Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
            LigneReglage(titre = stringResource(R.string.account_server), valeur = account.host)
            Separateur()
            LigneReglage(titre = stringResource(R.string.add_account_username_label), valeur = account.username)
            Separateur()
            LigneReglage(
                titre = stringResource(R.string.account_lists),
                sousTitre = account.listNames.joinToString(", ").ifEmpty { null },
                valeur = account.listNames.size.toString(),
                onClick = onLists,
            )
            if (account.usesCleartext) {
                Separateur()
                LigneReglage(
                    titre = stringResource(R.string.account_security_cleartext),
                    sousTitre = stringResource(R.string.account_security_cleartext_body),
                    couleurTitre = Kit.couleurs.erreur,
                )
            }
            account.trustedCertificates.forEach { fingerprint ->
                Separateur()
                LigneReglage(
                    titre = stringResource(R.string.account_security_pinned),
                    sousTitre = ServerCertificate.formatFingerprint(fingerprint),
                )
            }
            if (!account.needsSignIn) {
                Separateur()
                LigneReglage(titre = stringResource(R.string.account_sign_in_again), onClick = onSignIn)
            }
        }

        if (notices.isNotEmpty()) {
            TitreSection(stringResource(R.string.account_notices_section))
            Carte {
                notices.forEach { notice ->
                    Text(notice.text(), style = MaterialTheme.typography.bodyMedium, color = Kit.couleurs.texte)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (notices.any { it.kind == NoticeRecord.Kind.QUARANTINED }) {
                BoutonSecondaire(
                    stringResource(R.string.account_notices_retry),
                    onClick = { viewModel.retryQuarantined(accountId) },
                )
                Spacer(Modifier.height(12.dp))
            }
            BoutonSecondaire(
                stringResource(R.string.account_notices_dismiss),
                onClick = { viewModel.dismissNotices(accountId) },
            )
        }

        Spacer(Modifier.height(32.dp))
        BoutonSecondaire(stringResource(R.string.account_remove), onClick = { confirmRemove = true })
    }

    if (confirmRemove) {
        ConfirmDialog(
            title = stringResource(R.string.account_remove_title, account.name),
            text = listOfNotNull(
                stringResource(R.string.account_remove_body),
                account.pendingChanges.takeIf { it > 0 }
                    ?.let { pluralStringResource(R.plurals.account_pending_lost, it, it) },
            ).joinToString("\n\n"),
            confirm = stringResource(R.string.account_remove_confirm),
            onConfirm = {
                confirmRemove = false
                viewModel.removeAccount(accountId)
                onBack()
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

/** Sous une erreur, la date de la dernière synchro réussie reste utile (guide de style § 10). */
@Composable
private fun lastSyncLine(account: AccountSummary): String? {
    if (account.lastSyncError == null && !account.needsSignIn) return null
    return account.lastSyncAt?.let { stringResource(R.string.account_status_synced, relativeTime(it)) }
}

@Composable
private fun NoticeRecord.text(): String = when (kind) {
    NoticeRecord.Kind.QUARANTINED -> stringResource(R.string.notice_quarantined, title, listName)
    NoticeRecord.Kind.DISCARDED_EDIT -> stringResource(
        when (detail) {
            DiscardedEdit.Cause.DELETED_ON_SERVER.name -> R.string.notice_discarded_deleted_on_server
            DiscardedEdit.Cause.DELETE_LOST.name -> R.string.notice_discarded_delete_lost
            else -> R.string.notice_discarded_server_newer
        },
        title,
        listName,
    )
}

/** Les listes du serveur pour ce compte : cocher celles à synchroniser. */
@Composable
fun AccountListsScreen(accountId: Long, viewModel: SyncSettingsViewModel, onBack: () -> Unit, onSignIn: () -> Unit) {
    val state by viewModel.lists.collectAsStateWithLifecycle()
    val warning by viewModel.dropWarning.collectAsStateWithLifecycle()
    LaunchedEffect(accountId) { viewModel.loadLists(accountId) }

    SyncScaffold(title = stringResource(R.string.account_lists), onBack = onBack) {
        when (val current = state) {
            AccountListsState.Loading -> Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(color = Kit.couleurs.accent)
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.add_account_working_reading_lists),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Kit.couleurs.texteSecondaire,
                )
            }
            is AccountListsState.Loaded -> {
                StepBody(stringResource(R.string.account_lists_body))
                Spacer(Modifier.height(16.dp))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    CollectionChoices(current.collections, current.selected, viewModel::toggleList)
                }
                if (current.selected.isEmpty()) {
                    Aide(stringResource(R.string.add_account_no_lists_selected), Modifier.padding(start = 4.dp, top = 12.dp))
                }
                Spacer(Modifier.height(24.dp))
                BoutonPrincipal(
                    stringResource(R.string.account_lists_save),
                    onClick = { viewModel.saveLists(accountId, onBack) },
                    actif = current.selected.isNotEmpty(),
                )
            }
            AccountListsState.NeedsSignIn -> {
                ErrorText(stringResource(R.string.account_lists_sign_in))
                Spacer(Modifier.height(24.dp))
                BoutonPrincipal(stringResource(R.string.account_sign_in_again), onClick = onSignIn)
            }
            is AccountListsState.Failed -> {
                ErrorText(
                    listOfNotNull(
                        stringResource(R.string.account_lists_failed),
                        current.cause?.let { stringResource(it.messageRes()) },
                    ).joinToString(" "),
                )
                Spacer(Modifier.height(24.dp))
                BoutonPrincipal(
                    stringResource(R.string.welcome_retry_button),
                    onClick = { viewModel.loadLists(accountId) },
                )
            }
        }
    }

    warning?.let { drop ->
        ConfirmDialog(
            title = stringResource(R.string.drop_lists_title),
            text = pluralStringResource(R.plurals.account_pending_lost, drop.pending, drop.pending),
            confirm = stringResource(R.string.drop_lists_confirm),
            onConfirm = { viewModel.confirmDrop(accountId, onBack) },
            onDismiss = viewModel::dismissDropWarning,
        )
    }
}

/** Question avant une action qui ne se défait pas (retirer un compte, perdre des modifications). */
@Composable
private fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = Kit.couleurs.erreur) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

package cc.ysocial.android.settings

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.account.AccountApis
import cc.ysocial.android.account.isSite
import cc.ysocial.android.account.SignedInBrowser
import cc.ysocial.android.dm.TextDialog
import cc.ysocial.android.R
import cc.ysocial.android.share.openInBrowser
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.ConnectionProvider
import cc.ysocial.shared.api.GithubState
import cc.ysocial.shared.api.LinkedAccount
import cc.ysocial.shared.api.LinkedAccountsApi
import cc.ysocial.shared.api.OwnedDomain
import cc.ysocial.shared.api.OwnedDomains
import cc.ysocial.shared.api.ProviderState
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import java.text.NumberFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

internal data class ProviderLook(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
    /** Null: in the text's colour. Unspecified: as drawn. */
    val color: Color? = null,
    @StringRes val about: Int = 0,
    val placeholder: String = "",
)

internal val ConnectionProvider.look: ProviderLook
    get() = when (this) {
        ConnectionProvider.Discord -> ProviderLook(R.string.provider_discord, R.drawable.ic_discord, Color(0xFF5865F2))
        ConnectionProvider.Twitch -> ProviderLook(R.string.provider_twitch, R.drawable.ic_twitch, Color(0xFF9146FF))
        ConnectionProvider.Steam -> ProviderLook(R.string.provider_steam, R.drawable.ic_steam)
        ConnectionProvider.Spotify -> ProviderLook(
            R.string.provider_spotify, R.drawable.ic_spotify, Color(0xFF1DB954),
            R.string.provider_spotify_about, "https://open.spotify.com/user/…",
        )
        ConnectionProvider.AppleMusic -> ProviderLook(
            R.string.provider_apple_music, R.drawable.ic_apple_music, Color.Unspecified,
            R.string.provider_apple_music_about, "https://music.apple.com/profile/…",
        )
    }

/** A page to sign in on, for the account called [label]. */
private class SignInPage(val url: String, val label: String)

/** What's to be removed, after asking. */
private class Removal(val name: String, val domain: Boolean, val run: suspend () -> Unit)

/**
 * Accounts and domains linked to the profile: add, remove, and whether each shows there. [onChanged]
 * follows every change that the profile shows.
 */
@Composable
internal fun ConnectionsSettings(apis: AccountApis, modifier: Modifier = Modifier, onChanged: () -> Unit) {
    val api = apis.links
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var providers by remember { mutableStateOf<List<ProviderState>?>(null) }
    var github by remember { mutableStateOf<GithubState?>(null) }
    var domains by remember { mutableStateOf<OwnedDomains?>(null) }
    var loadError by remember { mutableStateOf<ApiError?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        loadError = null
        supervisorScope {
            suspend fun load(block: suspend () -> Unit) = try {
                block()
            } catch (failure: ApiError) {
                loadError = failure
            }
            launch { load { providers = api.providers() } }
            launch { load { github = api.github() } }
            launch { load { domains = api.domains() } }
        }
    }
    val countPending = github?.github?.let { it.contributionCount == null } == true
    LaunchedEffect(countPending) {
        while (countPending) {
            delay(GITHUB_POLL_MS)
            try {
                github = api.github()
            } catch (_: ApiError) {
                // Asked again in a moment.
            }
        }
    }

    // What's being saved: a provider's id, "github", "domain" or a domain's id.
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf<SignInPage?>(null) }
    var linking by remember { mutableStateOf<ConnectionProvider?>(null) }
    var addingDomain by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<Removal?>(null) }

    fun act(key: String, action: suspend () -> Unit) {
        if (busy != null) return
        busy = key
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: ApiError) {
                error = errorMessage(context, failure)
            } finally {
                busy = null
            }
        }
    }

    fun changed(account: LinkedAccount?, provider: ConnectionProvider) {
        providers = providers?.map { if (it.provider == provider) it.copy(connection = account) else it }
        onChanged()
    }

    fun changed(domain: OwnedDomain) {
        domains = domains?.let { now -> now.copy(domains = now.domains.filter { it.id != domain.id } + domain) }
        onChanged()
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.connections_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.connections_add), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ConnectionProvider.entries.forEach { provider ->
                val look = provider.look
                val state = providers?.find { it.provider == provider }
                ProviderTile(
                    label = stringResource(look.label),
                    icon = look.icon,
                    color = look.color,
                    note = when {
                        state?.connection != null -> stringResource(R.string.connections_already)
                        state?.configured != true && providers != null -> stringResource(R.string.connections_unavailable)
                        else -> null
                    },
                    enabled = state?.configured == true && state.connection == null && busy == null,
                    busy = busy == provider.id,
                ) {
                    if (provider.byLink) {
                        linking = provider
                    } else {
                        val label = context.getString(look.label)
                        act(provider.id) { page = SignInPage(api.connect(provider), label) }
                    }
                }
            }
            ProviderTile(
                label = stringResource(R.string.provider_github),
                icon = LucideR.drawable.lucide_ic_github,
                color = null,
                note = when {
                    github?.github != null -> stringResource(R.string.connections_already)
                    github?.configured == false -> stringResource(R.string.connections_unavailable)
                    else -> null
                },
                enabled = github?.configured == true && github?.github == null && busy == null,
                busy = busy == GITHUB,
            ) {
                val label = context.getString(R.string.provider_github)
                act(GITHUB) { page = SignInPage(api.connectGithub(), label) }
            }
            val full = domains?.let { it.domains.size >= it.max } == true
            ProviderTile(
                label = stringResource(R.string.provider_domain),
                icon = LucideR.drawable.lucide_ic_globe,
                color = null,
                note = if (full) stringResource(R.string.connections_domain_limit) else null,
                enabled = domains != null && !full && busy == null,
                busy = false,
            ) { addingDomain = true }
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        loadError?.let { failure ->
            Text(errorMessage(failure), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.try_again)) }
        }

        val linked = providers.orEmpty().mapNotNull { it.connection }
        val githubAccount = github?.github
        val (verified, pending) = domains?.domains.orEmpty().partition { it.verified }
        val count = linked.size + (if (githubAccount != null) 1 else 0) + verified.size
        when {
            count + pending.size > 0 -> {
                Text(pluralStringResource(R.plurals.connections_count, count, count), style = MaterialTheme.typography.titleSmall)
                linked.forEach { account ->
                    val look = account.provider.look
                    ConnectionCard(
                        name = account.displayName.ifBlank { account.username },
                        provider = stringResource(look.label),
                        icon = look.icon,
                        color = look.color,
                        href = account.profileUrl,
                        visible = account.displayOnProfile,
                        enabled = busy == null,
                        onVisible = { act(account.provider.id) { changed(api.setVisible(account.provider, it), account.provider) } },
                        onRemove = {
                            removing = Removal(account.username, domain = false) {
                                api.disconnect(account.provider)
                                changed(null, account.provider)
                            }
                        },
                    )
                }
                githubAccount?.let { account ->
                    ConnectionCard(
                        name = "@${account.login}",
                        provider = stringResource(
                            R.string.connections_github_contributions,
                            account.contributionCount?.let { NumberFormat.getIntegerInstance().format(it) }
                                ?: stringResource(R.string.connections_github_pending),
                        ),
                        icon = LucideR.drawable.lucide_ic_github,
                        color = null,
                        href = "https://github.com/${account.login}",
                        visible = account.displayOnProfile,
                        enabled = busy == null,
                        onVisible = { visible ->
                            act(GITHUB) {
                                github = github?.copy(github = api.setGithubVisible(visible))
                                onChanged()
                            }
                        },
                        onRemove = {
                            removing = Removal(account.login, domain = false) {
                                api.disconnectGithub()
                                github = github?.copy(github = null)
                                onChanged()
                            }
                        },
                    )
                }
                (verified + pending).forEach { domain ->
                    ConnectionCard(
                        name = domain.domain,
                        provider = stringResource(if (domain.verified) R.string.provider_domain else R.string.connections_domain_pending),
                        icon = LucideR.drawable.lucide_ic_globe,
                        color = null,
                        href = "https://${domain.domain}".takeIf { domain.verified },
                        visible = domain.displayOnProfile.takeIf { domain.verified },
                        enabled = busy == null,
                        onVisible = { act(domain.id) { changed(api.setDomainVisible(domain.id, it)) } },
                        onRemove = {
                            removing = Removal(domain.domain, domain = true) {
                                api.removeDomain(domain.id)
                                domains = domains?.let { now -> now.copy(domains = now.domains.filter { it.id != domain.id }) }
                                onChanged()
                            }
                        },
                        onVerify = if (domain.verified) null else ({ verifying = domain.id }),
                    )
                }
            }
            providers != null && github != null && domains != null -> Text(
                stringResource(R.string.connections_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
            )
            loadError == null -> SettingsLoading()
        }
        Spacer(Modifier.height(12.dp))
    }

    page?.let { signIn ->
        SignedInBrowser(
            url = signIn.url,
            title = stringResource(R.string.connections_connect, signIn.label),
            token = apis.token,
            onUrl = { uri ->
                val result = uri.takeIf { it.isSite() }?.let {
                    it.getQueryParameter("github") ?: if (it.getQueryParameter("connection") != null) it.getQueryParameter("result").orEmpty() else null
                }
                if (result == null) return@SignedInBrowser false
                if (page != null) {
                    page = null
                    when (result) {
                        "connected" -> {
                            attempt++
                            onChanged()
                        }
                        "cancelled" -> Toast.makeText(context, R.string.connections_cancelled, Toast.LENGTH_SHORT).show()
                        else -> error = context.getString(connectProblem(result))
                    }
                }
                true
            },
            onClose = { page = null },
        )
    }
    linking?.let { provider ->
        val look = provider.look
        TextDialog(
            title = stringResource(R.string.connections_connect, stringResource(look.label)),
            body = stringResource(look.about),
            placeholder = look.placeholder,
            confirm = stringResource(R.string.connections_add_one),
            submit = { changed(api.link(provider, it), provider) },
            onDismiss = { linking = null },
        )
    }
    if (addingDomain) {
        TextDialog(
            title = stringResource(R.string.connections_add_domain),
            body = stringResource(R.string.connections_add_domain_body),
            placeholder = "example.com",
            confirm = stringResource(R.string.connections_add_domain),
            submit = { typed ->
                val added = api.addDomain(typed)
                changed(added)
                if (!added.verified) verifying = added.id
            },
            onDismiss = { addingDomain = false },
        )
    }
    domains?.domains?.find { it.id == verifying && !it.verified }?.let { domain ->
        VerifyDomainDialog(
            domain = domain,
            api = api,
            onVerified = {
                verifying = null
                changed(it)
            },
            onDismiss = { verifying = null },
        )
    }
    removing?.let { removal ->
        ConfirmDialog(
            title = stringResource(if (removal.domain) R.string.connections_remove_title else R.string.connections_disconnect_title, removal.name),
            text = stringResource(if (removal.domain) R.string.connections_remove_body else R.string.connections_disconnect_body),
            confirm = stringResource(if (removal.domain) R.string.connections_remove else R.string.connections_disconnect),
            onConfirm = {
                removing = null
                act("remove", removal.run)
            },
            onDismiss = { removing = null },
        )
    }
}

private const val GITHUB = "github"
private const val GITHUB_POLL_MS = 15_000L
private const val DOMAIN_POLL_MS = 8_000L

@StringRes
private fun connectProblem(code: String): Int = when (code) {
    "account_taken", "github_account_taken" -> R.string.connections_in_use
    "invalid_state", "github_invalid_state" -> R.string.connections_expired
    "not_configured" -> R.string.connections_not_now
    "unavailable" -> R.string.connections_no_answer
    "already_connected" -> R.string.error_already_connected
    else -> R.string.connections_failed
}

/** A service to connect: its logo and name, dimmed with the reason when it can't be. */
@Composable
private fun ProviderTile(label: String, icon: Int, color: Color?, note: String?, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .alpha(if (enabled || busy) 1f else 0.5f)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color ?: colors.onSurface)
        }
        Column {
            Text(label, style = MaterialTheme.typography.labelLarge)
            if (note != null) Text(note, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ConnectionCard(
    name: String,
    provider: String,
    icon: Int,
    color: Color?,
    href: String?,
    /** Null when it can't be shown yet. */
    visible: Boolean?,
    enabled: Boolean,
    onVisible: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onVerify: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, colors.outlineVariant, RoundedCornerShape(12.dp))) {
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color ?: colors.onSurface) }
            Column(
                Modifier
                    .weight(1f)
                    .then(if (href != null) Modifier.clickable(role = Role.Button) { openInBrowser(context, href) } else Modifier)
                    .padding(horizontal = 12.dp),
            ) {
                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(provider, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            IconButton(onClick = onRemove, enabled = enabled) {
                Icon(painterResource(LucideR.drawable.lucide_ic_x), stringResource(R.string.connections_disconnect_name, name), Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            }
        }
        if (onVerify != null) {
            TextButton(onClick = onVerify, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp)) {
                Text(stringResource(R.string.connections_finish))
                Icon(painterResource(LucideR.drawable.lucide_ic_chevron_right), null, Modifier.size(16.dp))
            }
        }
        if (visible != null) {
            HorizontalDivider(color = colors.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = visible, enabled = enabled, role = Role.Switch, onValueChange = onVisible)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.connections_display), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = visible, onCheckedChange = null, enabled = enabled)
            }
        }
    }
}

/** Asks for one line of text and sends it; stays open with the reason when that fails. */
@Composable
private fun TextDialog(
    title: String,
    body: String,
    placeholder: String,
    confirm: String,
    submit: suspend (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(body)
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it.take(300) },
                    enabled = !busy,
                    singleLine = true,
                    placeholder = { Text(placeholder, maxLines = 1) },
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        try {
                            submit(typed.trim())
                            onDismiss()
                        } catch (failure: ApiError) {
                            error = errorMessage(context, failure)
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && typed.isNotBlank(),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.cancel)) } },
    )
}

/** The DNS record to add, looked for every few seconds while this is open. */
@Composable
private fun VerifyDomainDialog(domain: OwnedDomain, api: LinkedAccountsApi, onVerified: (OwnedDomain) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val verified by rememberUpdatedState(onVerified)
    LaunchedEffect(domain.id) {
        while (true) {
            delay(DOMAIN_POLL_MS)
            try {
                val now = api.verifyDomain(domain.id)
                if (now.verified) return@LaunchedEffect verified(now)
            } catch (_: ApiError) {
                // Not there yet.
            }
        }
    }

    fun act(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (failure: ApiError) {
                error = errorMessage(context, failure)
            } finally {
                busy = false
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(domain.domain) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.connections_verify_body))
                domain.record?.let {
                    RecordField(stringResource(R.string.connections_record_type), it.type)
                    RecordField(stringResource(R.string.connections_record_name), it.name)
                    RecordField(stringResource(R.string.connections_record_value), it.value)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                OutlinedButton(
                    onClick = { act { openInBrowser(context, api.domainConnect(domain.id)) } },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.connections_domain_connect)) }
                Text(
                    stringResource(R.string.connections_domain_connect_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    act {
                        val now = api.verifyDomain(domain.id)
                        if (now.verified) onVerified(now)
                    }
                },
                enabled = !busy,
            ) { Text(stringResource(R.string.connections_verify)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun RecordField(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f)) {
                Text(
                    value,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(8.dp),
                )
            }
            CopyButton(value, stringResource(R.string.connections_copy, label))
        }
    }
}

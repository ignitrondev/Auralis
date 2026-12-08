/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.auralis.core.auth.SignInWebView
import com.ignitrondev.auralis.core.designsystem.component.Artwork
import com.ignitrondev.auralis.core.designsystem.component.GlassButton
import com.ignitrondev.auralis.core.designsystem.component.GlassCard
import com.ignitrondev.auralis.core.designsystem.component.GlassIconButton
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.component.GlassSwitch
import com.ignitrondev.auralis.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.core.designsystem.theme.OrbitersAppearanceStore
import com.ignitrondev.auralis.core.ui.LoadingState
import com.ignitrondev.auralis.core.ui.MessageState
import com.ignitrondev.auralis.domain.auth.AuthState
import com.ignitrondev.auralis.core.ui.R as UiR

private enum class SettingsSection {
    Account,
    Appearance,
    Updates,
    About,
}

@Composable
fun SettingsScreen(
    onSignIn: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.authState.collectAsStateWithLifecycle()
    val update by viewModel.update.collectAsStateWithLifecycle()
    val spacing = AuralisTheme.spacing
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var expandedSection by remember { mutableStateOf<SettingsSection?>(SettingsSection.Appearance) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = spacing.screenGutter,
                end = spacing.screenGutter,
                top = top + spacing.xl,
                bottom = LocalBottomChromePadding.current + spacing.xl,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Text(
            text = stringResource(R.string.feature_settings_title),
            style = AuralisTheme.typography.screenTitle,
            color = AuralisTheme.colors.contentPrimary,
            modifier = Modifier.padding(bottom = spacing.xs),
        )
        NowPlayingCard()

        SettingsCategoryCard(
            icon = AuralisIcons.Home,
            title = stringResource(R.string.feature_settings_account),
            subtitle = stringResource(R.string.feature_settings_account_subtitle),
            expanded = expandedSection == SettingsSection.Account,
            onToggle = {
                expandedSection = if (expandedSection == SettingsSection.Account) null else SettingsSection.Account
            },
        ) {
            AccountContent(state = state, onSignIn = onSignIn, onSignOut = viewModel::signOut)
        }

        SettingsCategoryCard(
            icon = AuralisIcons.Settings,
            title = stringResource(R.string.feature_settings_appearance),
            subtitle = stringResource(R.string.feature_settings_appearance_subtitle),
            expanded = expandedSection == SettingsSection.Appearance,
            onToggle = {
                expandedSection = if (expandedSection == SettingsSection.Appearance) null else SettingsSection.Appearance
            },
        ) {
            AppearanceContent()
        }

        SettingsCategoryCard(
            icon = AuralisIcons.Download,
            title = stringResource(R.string.feature_settings_updates),
            subtitle = stringResource(R.string.feature_settings_updates_subtitle),
            expanded = expandedSection == SettingsSection.Updates,
            onToggle = {
                expandedSection = if (expandedSection == SettingsSection.Updates) null else SettingsSection.Updates
            },
        ) {
            UpdatesContent(
                installedVersion = viewModel.installedVersion,
                update = update,
                onCheck = viewModel::checkForUpdates,
                onOpenWhatsNew = onOpenWhatsNew,
            )
        }

        SettingsCategoryCard(
            icon = AuralisIcons.Saved,
            title = stringResource(R.string.feature_settings_about),
            subtitle = stringResource(R.string.feature_settings_about_subtitle),
            expanded = expandedSection == SettingsSection.About,
            onToggle = {
                expandedSection = if (expandedSection == SettingsSection.About) null else SettingsSection.About
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                Text(
                    text = stringResource(R.string.feature_settings_installed_version, viewModel.installedVersion),
                    style = AuralisTheme.typography.itemTitle,
                    color = AuralisTheme.colors.contentPrimary,
                )
                Text(
                    text = stringResource(R.string.feature_settings_privacy),
                    style = AuralisTheme.typography.bodySmall,
                    color = AuralisTheme.colors.contentSecondary,
                )
            }
        }
    }
}

@Composable
private fun SettingsCategoryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive

    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = AuralisTheme.shapes.extraLarge,
        style = GlassStyle.Adaptive,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(adaptive.glassTint.copy(alpha = 0.28f))
                        .border(1.dp, adaptive.glassHighlight.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = adaptive.glassHighlight,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = AuralisTheme.typography.itemTitle,
                        color = colors.contentPrimary,
                    )
                    Text(
                        text = subtitle,
                        style = AuralisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                }
                Icon(
                    imageVector = if (expanded) AuralisIcons.Collapse else AuralisIcons.Forward,
                    contentDescription = null,
                    tint = colors.contentSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = spacing.lg, end = spacing.lg, bottom = spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    HorizontalDivider(color = colors.borderSubtle)
                    content()
                }
            }
        }
    }
}

@Composable
private fun AccountContent(state: AuthState, onSignIn: () -> Unit, onSignOut: () -> Unit) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    when (state) {
        AuthState.Restoring -> Text(stringResource(R.string.feature_settings_checking_account), style = AuralisTheme.typography.body, color = colors.contentSecondary)
        AuthState.SignedOut, AuthState.SessionExpired -> Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text(
                stringResource(if (state == AuthState.SignedOut) R.string.feature_settings_signed_out else R.string.feature_settings_session_expired),
                style = AuralisTheme.typography.body,
                color = colors.contentSecondary,
            )
            GlassButton(
                text = stringResource(if (state == AuthState.SignedOut) R.string.feature_settings_sign_in else R.string.feature_settings_sign_in_again),
                onClick = onSignIn,
            )
        }
        is AuthState.SignedIn -> Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                Artwork(uri = state.avatarUrl, contentDescription = null, shape = CircleShape, modifier = Modifier.size(48.dp))
                Column {
                    Text(state.name, style = AuralisTheme.typography.itemTitle, color = colors.contentPrimary)
                    state.handle?.let { Text(it, style = AuralisTheme.typography.itemSubtitle, color = colors.contentSecondary) }
                }
            }
            GlassButton(text = stringResource(R.string.feature_settings_sign_out), onClick = onSignOut)
        }
    }
}

/**
 * Sign-in: Google's own page inside a glass sheet, under a header that says what is happening.
 * It leaves as soon as the session is confirmed.
 */
@Composable
fun SignInScreen(
    onDone: () -> Unit,
    viewModel: SignInViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) { if (state == SignInState.Done) onDone() }
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    // Progress of Google's page, and whether it could be loaded at all. A new attempt is a new page.
    var progress by remember { mutableFloatStateOf(0f) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = spacing.screenGutter)
            .padding(bottom = LocalBottomChromePadding.current + spacing.md),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(
            modifier = Modifier.padding(top = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            GlassIconButton(
                icon = AuralisIcons.Back,
                contentDescription = stringResource(UiR.string.core_ui_back),
                onClick = onDone,
            )
            Column {
                Text(
                    stringResource(R.string.feature_settings_sign_in_title),
                    style = AuralisTheme.typography.itemTitle,
                    color = colors.contentPrimary,
                )
                Text(
                    stringResource(R.string.feature_settings_sign_in_note),
                    style = AuralisTheme.typography.itemSubtitle,
                    color = colors.contentSecondary,
                )
            }
        }
        GlassSurface(modifier = Modifier.weight(1f).fillMaxWidth(), shape = AuralisTheme.shapes.extraLarge) {
            when {
                state == SignInState.Failed -> MessageState(stringResource(R.string.feature_settings_sign_in_failed)) {
                    GlassButton(text = stringResource(R.string.feature_settings_sign_in_again), onClick = viewModel::retry)
                }
                state != SignInState.Browsing -> LoadingState()
                loadFailed -> MessageState(stringResource(R.string.feature_settings_sign_in_offline)) {
                    GlassButton(
                        text = stringResource(UiR.string.core_ui_retry),
                        onClick = {
                            loadFailed = false
                            progress = 0f
                            attempt++
                        },
                    )
                }
                else -> {
                    key(attempt) {
                        SignInWebView(
                            onSession = viewModel::onSession,
                            dark = colors.isDark,
                            onProgress = { progress = it },
                            onLoadFailed = { loadFailed = true },
                            modifier = Modifier.fillMaxSize().clip(AuralisTheme.shapes.extraLarge),
                        )
                    }
                    // Nothing of the page shows before its first draw, so say that it is coming.
                    if (progress < 1f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                                .height(2.dp)
                                .drawBehind { drawRect(colors.contentPrimary, size = size.copy(width = size.width * progress)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdatesContent(installedVersion: String, update: UpdateState, onCheck: () -> Unit, onOpenWhatsNew: () -> Unit) {
    val colors = AuralisTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloadState by remember(update) { mutableStateOf<ApkDownloadState>(ApkDownloadState.Idle) }
    val open = { url: String -> context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Column(verticalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.md)) {
        Text(
            stringResource(R.string.feature_settings_installed_version, installedVersion),
            style = AuralisTheme.typography.body,
            color = colors.contentPrimary,
        )
        val message = when (update) {
            UpdateState.Idle -> null
            UpdateState.Checking -> stringResource(R.string.feature_settings_checking_updates)
            UpdateState.UpToDate -> stringResource(R.string.feature_settings_up_to_date)
            is UpdateState.Available -> stringResource(R.string.feature_settings_update_available, update.version)
            UpdateState.Failed -> stringResource(R.string.feature_settings_update_failed)
        }
        message?.let {
            Text(
                it,
                style = AuralisTheme.typography.body,
                color = if (update is UpdateState.Available) colors.contentPrimary else colors.contentSecondary,
            )
        }
        if (update is UpdateState.Available) {
            update.notes.filterNot { it.isHeading }.take(MAX_NOTES_SHOWN).forEach { note ->
                Text(
                    text = "•  ${note.text}",
                    style = AuralisTheme.typography.bodySmall,
                    color = colors.contentSecondary,
                )
            }
            when (val currentDownload = downloadState) {
                is ApkDownloadState.Downloading -> {
                    val progress = currentDownload.progress
                    val progressLabel = if (progress != null) {
                        stringResource(R.string.feature_settings_downloading_update_percent, (progress * 100f).roundToInt())
                    } else {
                        stringResource(R.string.feature_settings_downloading_update)
                    }
                    Text(
                        text = progressLabel,
                        style = AuralisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.contentPrimary,
                            trackColor = colors.selection,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.contentPrimary,
                            trackColor = colors.selection,
                        )
                    }
                }
                is ApkDownloadState.ReadyToInstall -> {
                    if (currentDownload.needsPermission) {
                        Text(
                            text = stringResource(R.string.feature_settings_install_permission_note),
                            style = AuralisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                        )
                    }
                    GlassButton(
                        text = stringResource(R.string.feature_settings_install_update),
                        icon = AuralisIcons.Download,
                        onClick = {
                            val launched = ApkUpdateInstaller.installApk(context, currentDownload.file)
                            downloadState = currentDownload.copy(needsPermission = !launched)
                        },
                    )
                }
                ApkDownloadState.Idle, ApkDownloadState.Failed -> {
                    if (currentDownload == ApkDownloadState.Failed) {
                        Text(
                            text = stringResource(R.string.feature_settings_download_failed),
                            style = AuralisTheme.typography.bodySmall,
                            color = colors.contentSecondary,
                        )
                    }
                    GlassButton(
                        text = stringResource(R.string.feature_settings_download_update),
                        icon = AuralisIcons.Download,
                        onClick = {
                            if (!update.downloadUrl.endsWith(".apk", ignoreCase = true)) {
                                open(update.downloadUrl)
                                return@GlassButton
                            }
                            downloadState = ApkDownloadState.Downloading(progress = null)
                            scope.launch {
                                try {
                                    val apkFile = ApkUpdateInstaller.downloadApk(
                                        context = context,
                                        url = update.downloadUrl,
                                        version = update.version,
                                        onProgress = { value ->
                                            downloadState = ApkDownloadState.Downloading(progress = value)
                                        },
                                    )
                                    val launched = ApkUpdateInstaller.installApk(context, apkFile)
                                    downloadState = ApkDownloadState.ReadyToInstall(
                                        file = apkFile,
                                        needsPermission = !launched,
                                    )
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Throwable) {
                                    downloadState = ApkDownloadState.Failed
                                }
                            }
                        },
                    )
                }
            }
        } else {
            HorizontalDivider(color = colors.borderSubtle)
            SettingsActionRow(
                icon = AuralisIcons.Retry,
                label = stringResource(R.string.feature_settings_check_for_updates),
                enabled = update != UpdateState.Checking,
                onClick = onCheck,
            )
        }
        HorizontalDivider(color = colors.borderSubtle)
        SettingsActionRow(
            icon = AuralisIcons.Lyrics,
            label = stringResource(R.string.feature_settings_release_notes),
            trailingIcon = AuralisIcons.Forward,
            onClick = onOpenWhatsNew,
        )
        Text(
            stringResource(R.string.feature_settings_update_auto_check),
            style = AuralisTheme.typography.bodySmall,
            color = colors.contentTertiary,
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = null,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val contentColor = if (enabled) colors.contentPrimary else colors.contentDisabled
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AuralisTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = spacing.sm, horizontal = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = AuralisTheme.typography.itemTitle,
            color = contentColor,
            modifier = Modifier.weight(1f),
        )
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = colors.contentSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun AppearanceContent() {
    val context = LocalContext.current
    val appearance by OrbitersAppearanceStore.state.collectAsStateWithLifecycle()
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing

    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        SettingsToggleRow(
            title = stringResource(R.string.feature_settings_adaptive_theme),
            subtitle = stringResource(R.string.feature_settings_adaptive_theme_subtitle),
            checked = appearance.adaptiveArtworkTheme,
            onCheckedChange = { enabled ->
                OrbitersAppearanceStore.update(context) { it.copy(adaptiveArtworkTheme = enabled) }
            },
        )
        HorizontalDivider(color = colors.borderSubtle)
        SettingsToggleRow(
            title = stringResource(R.string.feature_settings_bg_animation),
            subtitle = stringResource(R.string.feature_settings_bg_animation_subtitle),
            checked = appearance.backgroundAnimation,
            onCheckedChange = { enabled ->
                OrbitersAppearanceStore.update(context) { it.copy(backgroundAnimation = enabled) }
            },
        )
        HorizontalDivider(color = colors.borderSubtle)
        SettingsToggleRow(
            title = stringResource(R.string.feature_settings_reduced_transparency),
            subtitle = stringResource(R.string.feature_settings_reduced_transparency_subtitle),
            checked = appearance.reducedTransparency,
            onCheckedChange = { enabled ->
                OrbitersAppearanceStore.update(context) { it.copy(reducedTransparency = enabled) }
            },
        )
        HorizontalDivider(color = colors.borderSubtle)
        SettingsToggleRow(
            title = stringResource(R.string.feature_settings_reduced_motion),
            subtitle = stringResource(R.string.feature_settings_reduced_motion_subtitle),
            checked = appearance.reducedMotion,
            onCheckedChange = { enabled ->
                OrbitersAppearanceStore.update(context) { it.copy(reducedMotion = enabled) }
            },
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(AuralisTheme.shapes.medium)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = spacing.xs, horizontal = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(text = title, style = AuralisTheme.typography.itemTitle, color = colors.contentPrimary)
            Text(text = subtitle, style = AuralisTheme.typography.bodySmall, color = colors.contentSecondary)
        }
        GlassSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private const val MAX_NOTES_SHOWN = 5

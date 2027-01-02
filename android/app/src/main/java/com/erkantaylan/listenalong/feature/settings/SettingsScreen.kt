package com.erkantaylan.listenalong.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.erkantaylan.listenalong.BuildConfig
import com.erkantaylan.listenalong.R
import com.erkantaylan.listenalong.app.AppInfo
import com.erkantaylan.listenalong.core.auth.SignInUi
import com.erkantaylan.listenalong.core.data.SettingsStore
import com.erkantaylan.listenalong.core.data.UpdateCheck
import com.erkantaylan.listenalong.core.designsystem.Alert
import com.erkantaylan.listenalong.core.designsystem.AlertKind
import com.erkantaylan.listenalong.core.designsystem.AppIcons
import com.erkantaylan.listenalong.core.designsystem.Card
import com.erkantaylan.listenalong.core.designsystem.DangerButton
import com.erkantaylan.listenalong.core.designsystem.Dimens
import com.erkantaylan.listenalong.core.designsystem.PageTopBar
import com.erkantaylan.listenalong.core.designsystem.Palette
import com.erkantaylan.listenalong.core.designsystem.PrimaryButton
import com.erkantaylan.listenalong.core.designsystem.SecondaryButton
import com.erkantaylan.listenalong.core.designsystem.SwitchRow
import com.erkantaylan.listenalong.core.designsystem.TextInput
import com.erkantaylan.listenalong.core.designsystem.Type
import com.erkantaylan.listenalong.core.model.formatBytes
import com.erkantaylan.listenalong.core.network.ServerUrl
import com.erkantaylan.listenalong.core.storage.MediaStoreAudio
import com.erkantaylan.listenalong.core.ui.AppActions
import com.erkantaylan.listenalong.core.ui.LocalMusicAccess

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, actions: AppActions, onBack: () -> Unit) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val overridden by viewModel.overridden.collectAsStateWithLifecycle()
    val signIn by viewModel.signIn.collectAsStateWithLifecycle()
    val snapshot by viewModel.storage.collectAsStateWithLifecycle()
    val connection by viewModel.connection.collectAsStateWithLifecycle()
    val serverNote by viewModel.serverNote.collectAsStateWithLifecycle()
    val sync by viewModel.sync.collectAsStateWithLifecycle()
    val update by viewModel.updateCheck.collectAsStateWithLifecycle()

    var url by rememberSaveable { mutableStateOf(ServerUrl.display(config.baseUrl)) }
    // The config can change under us (the debug override): show what is in force.
    LaunchedEffect(config.baseUrl) { url = ServerUrl.display(config.baseUrl) }
    fun saveServer() {
        viewModel.saveServer(url)?.let { url = it }
    }

    val scroll = rememberScrollState()
    val collapsed by remember { derivedStateOf { scroll.value > 120 } }
    Column(Modifier.fillMaxSize()) {
        PageTopBar("Settings", collapsed, onBack)
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Settings", style = Type.display, color = Palette.fg, modifier = Modifier.padding(horizontal = Dimens.inset).semantics { heading() })
            if (overridden) {
                Alert(
                    "Debug: this session uses ${ServerUrl.display(config.baseUrl)} (from dev.sh). " +
                        "Your saved server and sign-in are unchanged; restart the app to go back to them.",
                    AlertKind.WARNING, Modifier.padding(horizontal = Dimens.inset),
                )
            }

            Card(title = "Account") {
                val idle = signIn as? SignInUi.Idle
                if (config.signedIn) {
                    Text("Signed in as ${config.userName ?: "your account"}", style = Type.row, color = Palette.fg, modifier = Modifier.testTag("signed-in-as"))
                    Hint(
                        "On ${config.baseUrl.host}. The app keeps only a session of its own, stored encrypted on this device; it ends when " +
                            "you sign out, after 30 days, or when the server ends it.",
                    )
                    idle?.message?.let { Alert(it, if (idle.error) AlertKind.DANGER else AlertKind.INFO, Modifier.padding(top = 10.dp)) }
                    Buttons {
                        SecondaryButton(if (connection.checking) "Testing…" else "Test connection", viewModel::testConnection, enabled = !connection.checking, outlined = true, tag = "test-connection")
                        DangerButton("Sign out", viewModel::signOut, tag = "sign-out")
                    }
                    connection.lines.forEach { Answer(it.ok, it.text, if (it.ok) "check-ok" else "check-fail") }
                } else {
                    Text(
                        "Sign in with your listen-along account. The sign-in page of ${config.baseUrl.host} opens in the browser and sends you back here.",
                        style = Type.meta, color = Palette.fg2,
                    )
                    idle?.message?.let { Alert(it, if (idle.error) AlertKind.DANGER else AlertKind.INFO, Modifier.padding(top = 10.dp)) }
                    Buttons {
                        when (signIn) {
                            SignInUi.InBrowser -> {
                                PrimaryButton("Waiting for the browser…", {}, enabled = false, tag = "sign-in")
                                SecondaryButton("Cancel", viewModel::cancelSignIn, outlined = true, tag = "sign-in-cancel")
                            }
                            SignInUi.Exchanging -> PrimaryButton("Signing in…", {}, enabled = false, tag = "sign-in")
                            is SignInUi.Idle -> PrimaryButton("Sign in", actions.signIn, tag = "sign-in")
                        }
                    }
                }
            }

            Card(title = "Downloaded playlists") {
                Hint(
                    "Turn Download on for a playlist (on its page) to keep all its songs on this phone. Songs added to it later, by anyone, " +
                        "download by themselves: when the app opens, when you refresh, when the connection returns, and every 6 hours in the background.",
                )
                Spacer(Modifier.height(6.dp))
                SwitchRow(
                    "Download over mobile data",
                    if (sync.allowMetered) "On: playlists also download on mobile data (never while roaming or with Data Saver on)."
                    else "Off: playlists download on Wi-Fi only. Songs you download yourself still use any connection.",
                    sync.allowMetered, viewModel::setAllowMetered, tag = "setting-mobile-data",
                )
                SwitchRow(
                    "Remove downloads of songs removed from a playlist",
                    if (sync.removeUnlisted) "On: when a song leaves a downloaded playlist, its file is removed too, but only if the app " +
                        "downloaded it for that playlist, no other downloaded playlist holds it, and you did not download it yourself. " +
                        "A playlist that suddenly loses more than half of its songs waits a day first."
                    else "Off: songs removed from a playlist stay on this phone.",
                    sync.removeUnlisted, viewModel::setRemoveUnlisted, tag = "setting-remove-unlisted",
                )
            }

            Card(title = "On this device") {
                Field("Songs saved", "${snapshot.downloaded.size}")
                Field("Space used", formatBytes(snapshot.downloaded.values.sumOf { it.bytes }))
                Field("Queued", "${snapshot.pending.size}")
                Field("Folder", MediaStoreAudio.RELATIVE_PATH)
                val access = LocalMusicAccess.current
                Field("Music access", if (access.granted) "On" else "Off")
                if (!access.granted) Hint("Needed to recognise songs an earlier install left in the folder.")
                Buttons {
                    if (!access.granted) SecondaryButton("Allow music access", access.request, outlined = true, tag = "music-access")
                    SecondaryButton("Find songs already in the folder", viewModel::findInFolder, outlined = true, tag = "reclaim")
                    SecondaryButton("Forget files deleted elsewhere", viewModel::forgetDeleted, outlined = true, tag = "reconcile")
                }
            }

            Card(title = "Server") {
                TextInput(
                    value = url, onValueChange = { url = it }, placeholder = SettingsStore.DEFAULT_SERVER, tag = "server-url",
                    keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done, onSubmit = ::saveServer,
                )
                Hint("A sign-in belongs to its server: another address needs signing in again.")
                Buttons { SecondaryButton("Save", ::saveServer, outlined = true, tag = "save-server", enabled = url.isNotBlank()) }
                serverNote?.let { Answer(it.ok, it.text, "server-note") }
            }

            Card(title = stringResource(R.string.about_title)) {
                Field(stringResource(R.string.about_version), AppInfo.versionLabel(BuildConfig.VERSION_NAME))
                Buttons {
                    SecondaryButton(
                        if (update == UpdateCheckUi.Checking) "Checking…" else "Check for updates", viewModel::checkForUpdates,
                        enabled = update != UpdateCheckUi.Checking, outlined = true, tag = "check-updates",
                    )
                    SecondaryButton(stringResource(R.string.about_source), actions.openSource, icon = AppIcons.GitHub, outlined = true, tag = "open-source")
                }
                (update as? UpdateCheckUi.Done)?.result?.let { r ->
                    Text(
                        when (r) {
                            UpdateCheck.UpToDate -> "You're up to date."
                            is UpdateCheck.Available -> "Version ${r.notice.version} is available: see the card on Home."
                            UpdateCheck.Failed -> "Couldn't check right now. Try again when you're online."
                        },
                        style = Type.meta,
                        color = when (r) {
                            UpdateCheck.UpToDate -> Palette.success
                            is UpdateCheck.Available -> Palette.together
                            UpdateCheck.Failed -> Palette.fg3
                        },
                        modifier = Modifier.padding(top = 8.dp).testTag("update-result"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Buttons(content: @Composable () -> Unit) {
    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Hint(text: String) = Text(text, style = Type.meta, color = Palette.fg3, modifier = Modifier.padding(top = 6.dp))

/** What came of a button: a check or a cross, and words. */
@Composable
private fun Answer(ok: Boolean, text: String, tag: String) {
    val colour = if (ok) Palette.success else Palette.danger
    Row(Modifier.padding(top = 10.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) AppIcons.Check else AppIcons.Close, contentDescription = null, tint = colour, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = Type.meta, color = colour)
    }
}

@Composable
private fun Field(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = Type.meta, color = Palette.fg3)
        Spacer(Modifier.width(16.dp))
        Text(value, style = Type.metaMedium, color = Palette.fg)
    }
}

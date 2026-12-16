package net.reiga7953.otonaru.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import net.reiga7953.otonaru.shared.Language
import net.reiga7953.otonaru.shared.Library
import net.reiga7953.otonaru.shared.Server
import net.reiga7953.otonaru.shared.StreamQuality
import net.reiga7953.otonaru.shared.ThemeMode

private val SeekOptions = listOf(5, 10, 15, 30)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(library: Library, modifier: Modifier = Modifier) {
    val settings by library.settings.collectAsState()
    val s = LocalStrings.current
    var showLogin by rememberSaveable { mutableStateOf(false) }
    var showFilter by rememberSaveable { mutableStateOf(false) }
    var showLocalServer by rememberSaveable { mutableStateOf(false) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
        SectionTitle(s.account)
        val user = settings.userName
        if (user != null) {
            ListItem(
                headlineContent = { Text(user) },
                supportingContent = { Text(s.loggedIn) },
                leadingContent = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
                trailingContent = { TextButton(onClick = library::logout) { Text(s.logout) } },
            )
        } else {
            ListItem(
                headlineContent = { Text(s.login) },
                supportingContent = { Text(s.loginHint) },
                leadingContent = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
                modifier = Modifier.clickable { showLogin = true },
            )
        }

        SectionTitle(s.general)
        ChoiceRow(s.languageLabel, Language.entries, settings.language, { it.label }, library::setLanguage)
        ChoiceRow(s.server, Server.entries, settings.server, { it.label }, library::setServer)
        ListItem(
            headlineContent = { Text(s.localServer) },
            supportingContent = { Text(settings.localServer.ifEmpty { s.notSet }) },
            modifier = Modifier.clickable { showLocalServer = true },
        )
        ChoiceRow(s.theme, ThemeMode.entries, settings.theme, s::label, library::setTheme)

        SectionTitle(s.searchSettings)
        ListItem(
            headlineContent = { Text(s.globalFilter) },
            supportingContent = { Text(settings.globalFilter.ifBlank { s.notSet }) },
            modifier = Modifier.clickable { showFilter = true },
        )

        SectionTitle(s.player)
        ChoiceRow(s.forwardSeek, SeekOptions, settings.forwardSeconds, s.seconds, library::setForwardSeconds)
        ChoiceRow(s.rewindSeek, SeekOptions, settings.rewindSeconds, s.seconds, library::setRewindSeconds)
        ChoiceRow(s.streamingQuality, StreamQuality.entries, settings.quality, s::label, library::setQuality)
    }

    if (showLogin) LoginDialog(library, onDismiss = { showLogin = false })
    if (showFilter) FilterDialog(library, settings.globalFilter, onSave = library::setGlobalFilter, onDismiss = { showFilter = false })
    if (showLocalServer) LocalServerDialog(settings.localServer, onSave = library::setLocalServer, onDismiss = { showLocalServer = false })
}

/** [onSave] が false（URL として読めない）なら閉じずに知らせる。 */
@Composable
private fun LocalServerDialog(current: String, onSave: (String) -> Boolean, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    var url by rememberSaveable { mutableStateOf(current) }
    var invalid by remember { mutableStateOf(false) }
    fun save() {
        if (onSave(url)) onDismiss() else invalid = true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.localServer) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.localServerHint, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; invalid = false },
                    label = { Text("URL") },
                    singleLine = true,
                    isError = invalid,
                    supportingText = if (invalid) ({ Text(s.invalidUrl) }) else null,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { save() }) { Text(s.save) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
    )
}

@Composable
private fun FilterDialog(library: Library, current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    // 候補を選んだらカーソルを末尾に置くので、文字列ではなく TextFieldValue で持つ
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(current, TextRange(current.length))) }
    var focused by remember { mutableStateOf(false) }
    val suggestions = rememberSuggestions(library, text.text, focused)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.globalFilter) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.globalFilterHint, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(s.globalFilter) },
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                )
                // ダイアログは低いので、候補は 4 件まで
                if (suggestions.isNotEmpty()) {
                    SuggestionList(suggestions.take(4), onPick = { text = TextFieldValue(it, TextRange(it.length)) })
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text.text); onDismiss() }) { Text(s.save) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
    )
}

@Composable
private fun SectionTitle(text: String) = Text(
    text,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
)

/** 行を押すと選択肢のメニューが開く設定行。 */
@Composable
private fun <T> ChoiceRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(title) },
        trailingContent = {
            Box {
                TextButton(onClick = { open = true }) {
                    Text(label(selected))
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(label(option)) },
                            onClick = { onSelect(option); open = false },
                            trailingIcon = { if (option == selected) Icon(Icons.Filled.Check, contentDescription = null) },
                        )
                    }
                }
            }
        },
        modifier = Modifier.clickable { open = true },
    )
}

@Composable
private fun LoginDialog(library: Library, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val canSubmit = !loading && name.isNotBlank() && password.isNotEmpty()

    fun submit() {
        if (!canSubmit) return
        loading = true
        error = null
        scope.launch {
            try {
                library.login(name, password)
                onDismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = s.loginError(e)
            } finally {
                loading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!loading) onDismiss() },
        icon = { Icon(Icons.Filled.AccountCircle, contentDescription = null) },
        title = { Text(s.login) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.userName) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(s.password) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = canSubmit) {
                if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(s.login)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !loading) { Text(s.cancel) } },
    )
}

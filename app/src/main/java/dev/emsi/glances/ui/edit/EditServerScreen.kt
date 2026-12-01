@file:OptIn(ExperimentalMaterial3Api::class)

package dev.emsi.glances.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.emsi.glances.R
import dev.emsi.glances.fleet.SaveResult
import dev.emsi.glances.model.AddressResult
import dev.emsi.glances.model.Reachability
import dev.emsi.glances.ui.ServerDraft
import kotlinx.coroutines.launch

@Composable
fun EditServerScreen(
    initial: ServerDraft,
    onBack: () -> Unit,
    onSave: suspend (draft: ServerDraft, saveIfUnreachable: Boolean) -> SaveResult,
    onSaved: () -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var failedDraft by remember { mutableStateOf<ServerDraft?>(null) }
    var canSaveAnyway by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val addressError = (draft.address as? AddressResult.Invalid)?.message?.takeIf { draft.url.isNotBlank() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial.id == null) "Add server" else "Edit server") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                draft.name, { draft = draft.copy(name = it) },
                label = { Text("Name") },
                placeholder = { Text("Home server") },
                supportingText = { Text("Shown in the app and on widgets") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                draft.url, { draft = draft.copy(url = it) },
                label = { Text("Address") },
                placeholder = { Text("https://box1.your-tailnet.ts.net") },
                supportingText = { Text(addressError ?: "Glances web server address, e.g. http://100.64.0.1:61208") },
                isError = addressError != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Sign-in, only if Glances runs with --password",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 12.dp, start = 4.dp),
            )
            OutlinedTextField(draft.username, { draft = draft.copy(username = it) }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                draft.password, { draft = draft.copy(password = it) },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            if (draft.isPlainHttp) {
                Surface(
                    color = if (draft.allowPlainHttp) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Allow plain HTTP", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Traffic, including the password, is not encrypted by the app. Only allow this over Tailscale " +
                                    "or a network you trust. A tailscale serve HTTPS address is safer.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = draft.allowPlainHttp, onCheckedChange = { draft = draft.copy(allowPlainHttp = it) })
                    }
                }
            }
            fun save(saveIfUnreachable: Boolean) {
                val attempt = draft
                scope.launch {
                    busy = true
                    val result = onSave(attempt, saveIfUnreachable)
                    busy = false
                    val failed = result as? SaveResult.Failed
                    error = failed?.message
                    failedDraft = if (failed != null) attempt else null
                    // A blocked plain-HTTP address is fixed with the switch, not by saving it anyway.
                    canSaveAnyway = failed != null && failed.reachability != Reachability.INSECURE_BLOCKED
                    if (failed == null) onSaved()
                }
            }
            error?.let {
                Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Connection test failed", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                        if (failedDraft == draft && canSaveAnyway) {
                            TextButton(enabled = !busy, onClick = { save(saveIfUnreachable = true) }, modifier = Modifier.align(Alignment.End)) {
                                Text("Save anyway")
                            }
                        }
                    }
                }
            }
            Button(
                enabled = draft.canSave && !busy,
                onClick = { save(saveIfUnreachable = false) },
                modifier = Modifier.fillMaxWidth().height(52.dp).padding(top = 4.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(12.dp))
                    Text("Testing connection…")
                } else {
                    Text("Test connection and save")
                }
            }
        }
    }
}

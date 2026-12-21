package app.voidfiles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.voidfiles.net.NetConnection
import app.voidfiles.net.NetType
import app.voidfiles.ui.theme.VoidTheme
import app.voidfiles.ui.theme.headingStyle

/** Add or edit a network drive. The connection is tried before it is saved. */
@Composable
fun NetworkDialog(vm: MainViewModel, existing: NetConnection?, onDismiss: () -> Unit) {
    val c = VoidTheme.colors
    var type by remember { mutableStateOf(existing?.type ?: NetType.SMB) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var port by remember { mutableStateOf(existing?.port?.toString() ?: "") }
    var share by remember { mutableStateOf(existing?.share ?: "") }
    var user by remember { mutableStateOf(existing?.user ?: "") }
    var password by remember { mutableStateOf(existing?.password ?: "") }
    var path by remember { mutableStateOf(existing?.path ?: "") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val cleanHost = host.trim().removePrefix("smb://").removePrefix("ftp://").removePrefix("sftp://").trimEnd('/')
    val valid = cleanHost.isNotEmpty() && (type != NetType.SMB || share.isNotBlank()) &&
        (port.isBlank() || port.toIntOrNull() in 1..65535)

    fun save() {
        if (!valid || busy) return
        busy = true
        error = null
        val conn = NetConnection(
            id = existing?.id ?: java.util.UUID.randomUUID().toString().take(8),
            name = name.trim().ifEmpty { if (type == NetType.SMB) share.trim('/', '\\') else cleanHost },
            type = type,
            host = cleanHost,
            port = port.toIntOrNull() ?: type.defaultPort,
            share = share.trim().trim('/', '\\'),
            user = user.trim(),
            password = password,
            path = path.trim().let { if (it.isEmpty()) "" else app.voidfiles.net.NetPaths.normalize(it) },
        )
        vm.saveNetwork(conn) { e ->
            busy = false
            if (e == null) onDismiss() else error = e
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = c.surface,
        title = {
            Text((if (existing == null) "Netzlaufwerk" else "Bearbeiten").uppercase(), style = headingStyle(24), color = c.text)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    NetType.entries.forEach { t ->
                        Pill(t.name, type == t, { type = t; port = "" })
                    }
                }
                Spacer(Modifier.height(4.dp))
                Label(type.label)
                Spacer(Modifier.height(8.dp))
                Field("Server (IP oder Name)", host) { host = it }
                if (type == NetType.SMB) Field("Freigabe (z. B. Daten)", share) { share = it }
                Field("Benutzer (leer = Gast)", user) { user = it }
                OutlinedTextField(
                    value = password, onValueChange = { password = it }, singleLine = true,
                    label = { Text("Passwort") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Field("Name in der Liste (optional)", name) { name = it }
                Field("Port (leer = ${type.defaultPort})", port, KeyboardType.Number) { port = it.filter(Char::isDigit) }
                Field("Startordner (optional, z. B. /Fotos)", path) { path = it }
                Spacer(Modifier.height(8.dp))
                Label("Das Passwort wird verschlüsselt nur auf diesem Gerät gespeichert.")
                if (type == NetType.FTP) {
                    Label("Hinweis: Bei FTP werden Passwort und Daten unverschlüsselt übertragen.", color = c.accent)
                }
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = c.accent, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { save() }, enabled = valid && !busy) {
                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = c.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("VERBINDE …", style = MaterialTheme.typography.labelLarge, color = c.textMuted)
                    }
                } else {
                    Text("VERBINDEN", style = MaterialTheme.typography.labelLarge, color = c.accent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text("ABBRECHEN", style = MaterialTheme.typography.labelLarge, color = c.textMuted)
            }
        },
    )
}

@Composable
private fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Uri, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth(),
    )
}

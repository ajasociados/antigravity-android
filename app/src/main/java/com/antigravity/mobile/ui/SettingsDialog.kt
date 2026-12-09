package com.antigravity.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.antigravity.mobile.data.AppMode
import com.antigravity.mobile.data.AppSettings
import com.antigravity.mobile.data.ExpertMode
import com.antigravity.mobile.data.GeminiModelOption
import com.antigravity.mobile.data.LlmProvider
import com.antigravity.mobile.ui.theme.AccentTeal
import com.antigravity.mobile.ui.theme.BorderSubtle
import com.antigravity.mobile.ui.theme.ErrorRed
import com.antigravity.mobile.ui.theme.TextSecondary

@Composable
fun SettingsDialog(
    current: AppSettings,
    availableModels: List<GeminiModelOption>,
    isTestingConnection: Boolean,
    connectionTestStatus: String?,
    onTestConnection: (LlmProvider, String, String, String) -> Unit,
    onTestBridge: (String, String) -> Unit,
    onDismiss: () -> Unit,
    onSave: (AppSettings) -> Unit
) {
    var appMode by remember(current) { mutableStateOf(current.appMode) }
    var bridgeUrl by remember(current) { mutableStateOf(current.bridgeUrl) }
    var bridgeToken by remember(current) { mutableStateOf(current.bridgeToken) }

    var provider by remember(current) { mutableStateOf(current.provider) }
    val keysByProvider = remember(current) {
        mutableStateMapOf<LlmProvider, String>().apply {
            putAll(current.apiKeys)
        }
    }
    var modelId by remember(current) { mutableStateOf(current.modelId) }
    var customBaseUrl by remember(current) { mutableStateOf(current.customBaseUrl) }
    var expertMode by remember(current) { mutableStateOf(current.expertMode) }
    var customPrompt by remember(current) { mutableStateOf(current.customSystemPrompt) }
    var showKey by remember { mutableStateOf(false) }

    val activeKey = keysByProvider[provider].orEmpty()
    val modelChoices = remember(provider, availableModels) {
        if (provider == LlmProvider.GEMINI) availableModels else provider.suggestedModels
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Ajustes de AntigravityDJ")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Modo de conexión",
                    style = MaterialTheme.typography.titleSmall
                )

                AppMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { appMode = mode }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = appMode == mode,
                            onClick = { appMode = mode }
                        )
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }

                if (appMode == AppMode.MAC_BRIDGE) {
                    OutlinedTextField(
                        value = bridgeUrl,
                        onValueChange = { bridgeUrl = it },
                        label = { Text("URL del Puente Mac") },
                        placeholder = { Text("http://100.x.x.x:8765") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = bridgeToken,
                        onValueChange = { bridgeToken = it },
                        label = { Text("Token del Puente") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onTestBridge(bridgeUrl, bridgeToken) },
                            enabled = !isTestingConnection && bridgeUrl.isNotBlank() && bridgeToken.isNotBlank()
                        ) {
                            if (isTestingConnection) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Probar puente")
                            }
                        }
                        if (!connectionTestStatus.isNullOrBlank()) {
                            val isOk = connectionTestStatus.startsWith("OK:")
                            Text(
                                text = connectionTestStatus.removePrefix("OK:").removePrefix("ERROR:").trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOk) AccentTeal else ErrorRed,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Text(
                        text = "Usa Tailscale (http://100.x.x.x:8765) o la URL de mac-bridge/start_bridge.sh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                HorizontalDivider(color = BorderSubtle)

                Text(
                    text = "Proveedor de IA (Modo Directo)",
                    style = MaterialTheme.typography.titleSmall
                )

                LlmProvider.entries.forEach { p ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                provider = p
                                modelId = p.defaultModel
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = provider == p,
                            onClick = {
                                provider = p
                                modelId = p.defaultModel
                            }
                        )
                        Text(
                            text = p.label,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }

                if (provider == LlmProvider.OPENAI_COMPATIBLE) {
                    OutlinedTextField(
                        value = customBaseUrl,
                        onValueChange = { customBaseUrl = it },
                        label = { Text("URL Base (OpenAI compatible)") },
                        placeholder = { Text("https://openrouter.ai/api/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = activeKey,
                    onValueChange = { keysByProvider[provider] = it },
                    label = { Text("API Key (${provider.label})") },
                    placeholder = { Text("Pega tu clave...") },
                    singleLine = true,
                    visualTransformation = if (showKey) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) {
                                    Icons.Default.VisibilityOff
                                } else {
                                    Icons.Default.Visibility
                                },
                                contentDescription = "Mostrar u ocultar clave"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Todas las claves se cifran con Android Keystore y se guardan por separado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Text(
                    text = "Modelo",
                    style = MaterialTheme.typography.titleSmall
                )

                modelChoices.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { modelId = option.id }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = modelId == option.id,
                            onClick = { modelId = option.id }
                        )
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("O escribe cualquier ID de modelo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (appMode == AppMode.DIRECTO_GEMINI) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onTestConnection(provider, activeKey, modelId, customBaseUrl)
                            },
                            enabled = !isTestingConnection && activeKey.isNotBlank()
                        ) {
                            if (isTestingConnection) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Probar conexión")
                            }
                        }
                        if (!connectionTestStatus.isNullOrBlank()) {
                            val isOk = connectionTestStatus.startsWith("OK:")
                            Text(
                                text = connectionTestStatus.removePrefix("OK:").removePrefix("ERROR:").trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isOk) AccentTeal else ErrorRed,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "Perfil de Experto",
                    style = MaterialTheme.typography.titleSmall
                )

                ExpertMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expertMode = mode }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = expertMode == mode,
                            onClick = { expertMode = mode }
                        )
                        Column(modifier = Modifier.padding(start = 6.dp)) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = mode.instruction,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = customPrompt,
                    onValueChange = { customPrompt = it },
                    label = { Text("Contexto fijo adicional (opcional)") },
                    placeholder = { Text("Ej: Mi app del carro usa Kotlin, OBD2 y Android Auto...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        AppSettings(
                            provider = provider,
                            apiKeys = keysByProvider.toMap(),
                            modelId = modelId.trim().ifBlank { provider.defaultModel },
                            customBaseUrl = customBaseUrl.trim(),
                            expertMode = expertMode,
                            customSystemPrompt = customPrompt.trim(),
                            appMode = appMode,
                            bridgeUrl = bridgeUrl.trim().trimEnd('/'),
                            bridgeToken = bridgeToken.trim()
                        )
                    )
                    onDismiss()
                }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

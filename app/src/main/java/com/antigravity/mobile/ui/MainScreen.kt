package com.antigravity.mobile.ui

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.antigravity.mobile.data.AppMode
import com.antigravity.mobile.data.AttachedFile
import com.antigravity.mobile.data.ChatMessage
import com.antigravity.mobile.data.ExpertMode
import com.antigravity.mobile.data.GeminiModels
import com.antigravity.mobile.data.MessageRole
import com.antigravity.mobile.ui.components.MarkdownMessage
import com.antigravity.mobile.ui.theme.AccentBlue
import com.antigravity.mobile.ui.theme.AccentTeal
import com.antigravity.mobile.ui.theme.BgElevated
import com.antigravity.mobile.ui.theme.BgPrimary
import com.antigravity.mobile.ui.theme.BgSurface
import com.antigravity.mobile.ui.theme.BorderSubtle
import com.antigravity.mobile.ui.theme.ErrorRed
import com.antigravity.mobile.ui.theme.TextPrimary
import com.antigravity.mobile.ui.theme.TextSecondary
import com.antigravity.mobile.ui.theme.UserBubbleBg
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val quickActions = listOf(
    "Revisar código" to "Revisa este código y dime si ves errores o mejoras:\n\n",
    "Explicar error" to "Explícame qué causa este error y cómo resolverlo:\n\n",
    "Corregir bug" to "Corrige este código y devuélveme la versión lista para copiar:\n\n",
    "Bluetooth / OBD2" to "Revisa este flujo de Bluetooth/OBD2 en Android y dime por qué falla o se cierra:\n\n",
    "Logcat" to "Analiza este Logcat y dime exactamente qué excepción lo causa y cómo arreglarlo:\n\n",
    "Optimizar" to "Optimiza este código manteniendo su comportamiento:\n\n",
    "Tests" to "Escribe pruebas unitarias claras para este código:\n\n"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsState()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val showScrollToBottom by remember { derivedStateOf { listState.canScrollForward } }

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showMacExplorer by rememberSaveable { mutableStateOf(false) }
    var renameTargetId by remember { mutableStateOf<String?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var showModeMenu by remember { mutableStateOf(false) }
    var inputText by rememberSaveable { mutableStateOf("") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val speaker = remember(context) { SpeechSpeaker(context) }
    val speakingMessageId by speaker.speakingMessageId.collectAsState()
    DisposableEffect(speaker) {
        onDispose { speaker.shutdown() }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachLocalFile(uri)
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(uri)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.attachImageFromUri(uri)
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                inputText = if (inputText.isBlank()) spoken else "$inputText\n$spoken"
            }
        }
    }

    LaunchedEffect(state.sharedDraftText) {
        val draft = state.sharedDraftText
        if (!draft.isNullOrBlank()) {
            inputText = if (inputText.isBlank()) draft else "$inputText\n$draft"
            viewModel.consumeSharedDraft()
        }
    }

    val activeSession = state.activeSession
    val messages = activeSession?.messages.orEmpty()
    val filteredSessions = remember(state.displayedSessions, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) {
            state.displayedSessions
        } else {
            state.displayedSessions.filter { session ->
                session.title.lowercase().contains(q) ||
                    session.messages.any { it.text.lowercase().contains(q) }
            }
        }
    }

    val lastMsgTextLength = messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(messages.size, lastMsgTextLength) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.size - 1)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = BgSurface,
                drawerContentColor = TextPrimary
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AntigravityDJ",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = AccentBlue
                    )
                    Button(
                        onClick = {
                            viewModel.createNewSession()
                            scope.launch { drawerState.close() }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Nueva")
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar revisiones...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = TextSecondary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Limpiar búsqueda",
                                    tint = TextSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle,
                        focusedContainerColor = BgPrimary,
                        unfocusedContainerColor = BgPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )

                HorizontalDivider(color = BorderSubtle)

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(filteredSessions, key = { it.id }) { session ->
                        val isSelected = session.id == state.displayedActiveId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) BgElevated else BgSurface)
                                .clickable {
                                    viewModel.selectSession(session.id)
                                    scope.launch { drawerState.close() }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) AccentBlue else TextPrimary
                                )
                                Text(
                                    text = formatTimestamp(session.updatedAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            if (!state.isMacMode) {
                                IconButton(
                                    onClick = {
                                        renameTargetId = session.id
                                        renameDraft = session.title
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Renombrar conversación",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.togglePinSession(session.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = "Fijar conversación",
                                        tint = if (session.isPinned) AccentBlue else TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteSession(session.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Eliminar conversación",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) {
        Scaffold(
            containerColor = BgPrimary,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = BgSurface,
                        titleContentColor = TextPrimary
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Default.Menu, contentDescription = "Historial")
                        }
                    },
                    title = {
                        Box {
                            Column(
                                modifier = Modifier.clickable { showModeMenu = true }
                            ) {
                                Text(
                                    text = activeSession?.title ?: "Antigravity",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val subtitleText = if (state.isMacMode) {
                                    "Tu Mac • Antigravity ▾"
                                } else {
                                    val modelName = if (state.settings.provider == com.antigravity.mobile.data.LlmProvider.GEMINI) {
                                        state.availableModels
                                            .firstOrNull { it.id == state.settings.modelId }
                                            ?.displayName ?: state.settings.modelId
                                    } else {
                                        state.settings.modelId
                                    }
                                    "$modelName • ${state.settings.expertMode.label} ▾"
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AccentBlue
                                )
                            }
                            DropdownMenu(
                                expanded = showModeMenu,
                                onDismissRequest = { showModeMenu = false },
                                modifier = Modifier.background(BgElevated)
                            ) {
                                AppMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = mode.label,
                                                fontWeight = if (mode == state.settings.appMode) {
                                                    FontWeight.Bold
                                                } else {
                                                    FontWeight.Normal
                                                },
                                                color = if (mode == state.settings.appMode) {
                                                    AccentBlue
                                                } else {
                                                    TextPrimary
                                                }
                                            )
                                        },
                                        onClick = {
                                            viewModel.setAppMode(mode)
                                            showModeMenu = false
                                        }
                                    )
                                }
                                HorizontalDivider(color = BorderSubtle)
                                ExpertMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(
                                                    text = mode.label,
                                                    fontWeight = if (mode == state.settings.expertMode) {
                                                        FontWeight.Bold
                                                    } else {
                                                        FontWeight.Normal
                                                    },
                                                    color = if (mode == state.settings.expertMode) {
                                                        AccentBlue
                                                    } else {
                                                        TextPrimary
                                                    }
                                                )
                                                Text(
                                                    text = mode.instruction,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        onClick = {
                                            viewModel.setExpertMode(mode)
                                            showModeMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        if (state.isMacMode) {
                            IconButton(
                                onClick = {
                                    viewModel.refreshMacConversations()
                                    viewModel.refreshActiveMacConversation()
                                }
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Sincronizar con Mac")
                            }
                        }
                        if (messages.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val transcript = viewModel.buildShareTranscript()
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, transcript)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Exportar revisión")
                                    )
                                }
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Compartir conversación")
                            }
                        }
                        IconButton(onClick = { viewModel.createNewSession() }) {
                            Icon(Icons.Default.Add, contentDescription = "Nueva revisión")
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Ajustes")
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                val needsSetup = if (state.isMacMode) {
                    state.settings.bridgeUrl.isBlank() || state.settings.bridgeToken.isBlank()
                } else {
                    state.settings.activeApiKey.isBlank()
                }
                if (needsSetup) {
                    Surface(
                        color = BgElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showSettings = true }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (state.isMacMode) {
                                    "Configura la URL y Token de tu Mac para sincronizar"
                                } else {
                                    "Configura tu API Key de ${state.settings.provider.label} para empezar"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = AccentBlue,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { showSettings = true }) {
                                Text("Abrir Ajustes")
                            }
                        }
                    }
                }

                if (state.errorMessage != null) {
                    Surface(
                        color = ErrorRed.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .border(1.dp, ErrorRed.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                color = TextPrimary,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (messages.isNotEmpty() && !state.isLoading) {
                                TextButton(onClick = { viewModel.regenerateLastResponse() }) {
                                    Text("Reintentar", color = AccentBlue)
                                }
                            }
                            IconButton(
                                onClick = { viewModel.clearError() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar error",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty()) {
                        EmptyWelcomeState(
                            activeMode = state.settings.expertMode,
                            onModeSelected = { viewModel.setExpertMode(it) },
                            onPasteAndReview = {
                                val clipText = clipboard.getText()?.text.orEmpty()
                                inputText = if (clipText.isNotBlank()) {
                                    "Revisa este código y dime si ves errores o mejoras:\n\n$clipText"
                                } else {
                                    "Revisa este código:\n\n"
                                }
                            }
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                                val isLastModelMessage =
                                    index == messages.lastIndex && msg.role == MessageRole.MODEL
                                MessageBubble(
                                    message = msg,
                                    isStreaming = state.isLoading && isLastModelMessage,
                                    isSpeaking = speakingMessageId == msg.id,
                                    canRegenerate = !state.isLoading && isLastModelMessage,
                                    onSpeakToggle = { speaker.toggleSpeak(msg.id, msg.text) },
                                    onRegenerate = { viewModel.regenerateLastResponse() },
                                    onReusePrompt = { text -> inputText = text }
                                )
                            }
                        }

                        if (showScrollToBottom && messages.isNotEmpty()) {
                            SmallFloatingActionButton(
                                onClick = {
                                    scope.launch {
                                        listState.animateScrollToItem(messages.size - 1)
                                    }
                                },
                                containerColor = BgElevated,
                                contentColor = AccentBlue,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Bajar al final"
                                )
                            }
                        }
                    }
                }

                ComposerBar(
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    pendingImageBase64 = state.pendingImageBase64,
                    pendingFile = state.pendingFile,
                    isMacMode = state.isMacMode,
                    isLoading = state.isLoading,
                    onPasteClick = {
                        val clip = clipboard.getText()?.text.orEmpty()
                        if (clip.isNotBlank()) {
                            inputText = if (inputText.isBlank()) clip else "$inputText\n$clip"
                        }
                    },
                    onPickImageClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickFileClick = {
                        filePicker.launch(arrayOf("text/*", "application/json", "application/xml", "*/*"))
                    },
                    onOpenMacExplorer = {
                        viewModel.loadMacProjects()
                        showMacExplorer = true
                    },
                    onCameraClick = {
                        val cameraDir = File(context.cacheDir, "camera").apply { mkdirs() }
                        val photoFile = File(cameraDir, "capture_${System.currentTimeMillis()}.jpg")
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            photoFile
                        )
                        pendingCameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    onVoiceClick = {
                        val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla para dictar tu consulta...")
                        }
                        runCatching { speechLauncher.launch(speechIntent) }
                            .onFailure {
                                Toast.makeText(
                                    context,
                                    "Dictado por voz no disponible en este dispositivo.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                    },
                    onClearImage = { viewModel.clearPendingImage() },
                    onClearFile = { viewModel.clearPendingFile() },
                    onQuickAction = { prefix ->
                        val current = inputText.trim()
                        if (current.isEmpty()) {
                            inputText = prefix
                        } else {
                            viewModel.sendPrompt("$prefix$current")
                            inputText = ""
                        }
                    },
                    onSend = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val toSend = inputText
                        inputText = ""
                        viewModel.sendPrompt(toSend)
                    },
                    onStop = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.stopGeneration()
                    }
                )
            }
        }
    }

    if (renameTargetId != null) {
        AlertDialog(
            onDismissRequest = { renameTargetId = null },
            title = { Text("Renombrar conversación") },
            text = {
                OutlinedTextField(
                    value = renameDraft,
                    onValueChange = { renameDraft = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        renameTargetId?.let { id ->
                            viewModel.renameSession(id, renameDraft)
                        }
                        renameTargetId = null
                    }
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTargetId = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showMacExplorer) {
        MacExplorerDialog(
            currentPath = state.explorerPath,
            entries = state.explorerEntries,
            isLoading = state.isExplorerLoading,
            onNavigateUp = { viewModel.navigateMacExplorerUp() },
            onEntryClick = { entry ->
                viewModel.openMacExplorerEntry(entry) {
                    showMacExplorer = false
                }
            },
            onDismiss = { showMacExplorer = false }
        )
    }

    if (showSettings) {
        SettingsDialog(
            current = state.settings,
            availableModels = state.availableModels,
            isTestingConnection = state.isTestingConnection,
            connectionTestStatus = state.connectionTestStatus,
            onTestConnection = { prov, key, model, baseUrl ->
                viewModel.testConnection(prov, key, model, baseUrl)
            },
            onTestBridge = { url, token -> viewModel.testBridgeConnection(url, token) },
            onDismiss = {
                viewModel.clearConnectionTest()
                showSettings = false
            },
            onSave = { viewModel.updateSettings(it) }
        )
    }
}

@Composable
private fun EmptyWelcomeState(
    activeMode: ExpertMode,
    onModeSelected: (ExpertMode) -> Unit,
    onPasteAndReview: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(BgSurface)
                .border(1.dp, BorderSubtle, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Code,
                contentDescription = null,
                tint = AccentBlue,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "AntigravityDJ",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Pega código, dicta por voz o toma una foto para revisarlo al instante.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpertMode.entries.forEach { mode ->
                val selected = mode == activeMode
                AssistChip(
                    onClick = { onModeSelected(mode) },
                    label = { Text(mode.label) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (selected) AccentBlue.copy(alpha = 0.2f) else BgSurface,
                        labelColor = if (selected) AccentBlue else TextSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Button(onClick = onPasteAndReview) {
            Icon(
                imageVector = Icons.Default.ContentPaste,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Pegar del portapapeles")
        }
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isStreaming: Boolean,
    isSpeaking: Boolean,
    canRegenerate: Boolean,
    onSpeakToggle: () -> Unit,
    onRegenerate: () -> Unit,
    onReusePrompt: (String) -> Unit
) {
    val isUser = message.role == MessageRole.USER
    val clipboard = LocalClipboardManager.current
    var copiedAll by remember { mutableStateOf(false) }

    LaunchedEffect(copiedAll) {
        if (copiedAll) {
            delay(1600)
            copiedAll = false
        }
    }

    val bitmap = remember(message.imageBase64) {
        message.imageBase64?.let { b64 ->
            runCatching {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth(if (isUser) 0.88f else 0.96f)
                .clip(RoundedCornerShape(14.dp))
                .background(if (isUser) UserBubbleBg else BgSurface)
                .border(
                    width = 1.dp,
                    color = if (isUser) AccentBlue.copy(alpha = 0.35f) else BorderSubtle,
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isUser) "Tú" else "Antigravity",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isUser) AccentBlue else TextSecondary
                )
                if (isStreaming) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = AccentBlue
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Imagen adjunta",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (isUser) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(
                        onClick = { onReusePrompt(message.text) },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Reutilizar mensaje",
                            tint = TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else {
                if (message.text.isBlank() && isStreaming) {
                    Text(
                        text = "Pensando...",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                } else {
                    MarkdownMessage(text = message.text)
                    if (!isStreaming && message.text.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onSpeakToggle,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Default.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isSpeaking) "Detener voz" else "Escuchar respuesta",
                                    tint = if (isSpeaking) AccentBlue else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(message.text))
                                    copiedAll = true
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (copiedAll) Icons.Default.Check else Icons.Default.ContentCopy,
                                    contentDescription = "Copiar respuesta completa",
                                    tint = if (copiedAll) AccentTeal else TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            if (canRegenerate) {
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = onRegenerate,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Regenerar respuesta",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    pendingImageBase64: String?,
    pendingFile: AttachedFile?,
    isMacMode: Boolean,
    isLoading: Boolean,
    onPasteClick: () -> Unit,
    onPickImageClick: () -> Unit,
    onPickFileClick: () -> Unit,
    onOpenMacExplorer: () -> Unit,
    onCameraClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onClearImage: () -> Unit,
    onClearFile: () -> Unit,
    onQuickAction: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    val previewBitmap = remember(pendingImageBase64) {
        pendingImageBase64?.let { b64 ->
            runCatching {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BgSurface)
            .border(1.dp, BorderSubtle)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickActions.forEach { (label, prefix) ->
                AssistChip(
                    onClick = { onQuickAction(prefix) },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = BgElevated,
                        labelColor = TextPrimary
                    )
                )
            }
        }

        if (pendingFile != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(BgElevated)
                    .border(1.dp, AccentBlue.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = pendingFile.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Quitar archivo",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onClearFile() }
                )
            }
        }

        if (previewBitmap != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Box(modifier = Modifier.size(72.dp)) {
                Image(
                    bitmap = previewBitmap,
                    contentDescription = "Imagen pendiente",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, BorderSubtle, RoundedCornerShape(8.dp))
                )
                IconButton(
                    onClick = onClearImage,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(22.dp)
                        .background(BgPrimary.copy(alpha = 0.8f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Quitar imagen",
                        tint = TextPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        OutlinedTextField(
            value = inputText,
            onValueChange = onInputChange,
            placeholder = { Text("Pega tu código, error o pregunta...") },
            maxLines = 6,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentBlue,
                unfocusedBorderColor = BorderSubtle,
                focusedContainerColor = BgPrimary,
                unfocusedContainerColor = BgPrimary
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPasteClick) {
                    Icon(
                        imageVector = Icons.Default.ContentPaste,
                        contentDescription = "Pegar código",
                        tint = AccentBlue
                    )
                }
                IconButton(onClick = onCameraClick) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Tomar foto",
                        tint = TextSecondary
                    )
                }
                IconButton(onClick = onPickImageClick) {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = "Elegir imagen",
                        tint = TextSecondary
                    )
                }
                IconButton(onClick = onPickFileClick) {
                    Icon(
                        imageVector = Icons.Default.AttachFile,
                        contentDescription = "Adjuntar archivo de código",
                        tint = TextSecondary
                    )
                }
                if (isMacMode) {
                    IconButton(onClick = onOpenMacExplorer) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Explorar archivos de la Mac",
                            tint = AccentBlue
                        )
                    }
                }
                IconButton(onClick = onVoiceClick) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Dictar por voz",
                        tint = TextSecondary
                    )
                }
            }

            if (isLoading) {
                IconButton(onClick = onStop) {
                    Icon(
                        imageVector = Icons.Default.StopCircle,
                        contentDescription = "Detener generación",
                        tint = ErrorRed,
                        modifier = Modifier.size(28.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = onSend,
                    enabled = inputText.isNotBlank() || pendingImageBase64 != null || pendingFile != null
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Enviar",
                        tint = if (inputText.isNotBlank() || pendingImageBase64 != null || pendingFile != null) {
                            AccentBlue
                        } else {
                            TextSecondary
                        }
                    )
                }
            }
        }
    }
}

private fun formatTimestamp(millis: Long): String {
    if (millis <= 0L) return ""
    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
    return fmt.format(Date(millis))
}

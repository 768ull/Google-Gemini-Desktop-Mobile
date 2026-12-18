package com.gemini.desktop.mobile.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardVoice
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.gemini.desktop.mobile.data.ConnectedFolderRepository
import com.gemini.desktop.mobile.data.ConversationStore
import com.gemini.desktop.mobile.data.GeminiApiClient
import com.gemini.desktop.mobile.data.SecureSecretStore
import com.gemini.desktop.mobile.capture.OneShotScreenCaptureService
import com.gemini.desktop.mobile.model.GeminiAttachment
import com.gemini.desktop.mobile.model.GeminiConversation
import com.gemini.desktop.mobile.model.GeminiMessage
import com.gemini.desktop.mobile.model.GeminiModel
import kotlinx.coroutines.launch
import java.util.UUID
import java.io.File

private val Canvas = Color(0xFF111214)
private val Sidebar = Color(0xFF191A1D)
private val SurfaceRaised = Color(0xFF202226)
private val SurfaceInput = Color(0xFF292C31)
private val Outline = Color(0xFF363A40)
private val Ink = Color(0xFFE7E9EC)
private val MutedInk = Color(0xFF9AA0A8)
private val Blue = Color(0xFFA8C7FA)
private val BlueDark = Color(0xFF24364F)
private val Danger = Color(0xFFFFA6A6)

private enum class Destination { CHAT, FILES, SETTINGS }

@Composable
fun GeminiDesktopApp() {
    val context = LocalContext.current
    val store = remember { ConversationStore(context) }
    val secrets = remember { SecureSecretStore(context) }
    val api = remember { GeminiApiClient(context.contentResolver) }
    val connectedFolderRepository = remember { ConnectedFolderRepository(context) }
    val mediaProjectionManager = remember(context) {
        context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }
    val preferences = remember {
        context.getSharedPreferences("gemini_desktop_settings", Context.MODE_PRIVATE)
    }

    val initialConversations = remember { store.load() }
    var conversations by remember { mutableStateOf(initialConversations) }
    var activeConversationId by remember { mutableStateOf(initialConversations.firstOrNull()?.id) }
    var destination by remember { mutableStateOf(Destination.CHAT) }
    var draft by remember { mutableStateOf("") }
    var pendingAttachments by remember { mutableStateOf(emptyList<GeminiAttachment>()) }
    var apiKeyDraft by remember { mutableStateOf(secrets.get(API_KEY_NAME).orEmpty()) }
    var models by remember { mutableStateOf(emptyList<GeminiModel>()) }
    var selectedModel by remember { mutableStateOf(preferences.getString("selected_model", "").orEmpty()) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    var modelsLoading by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var folderUris by remember {
        mutableStateOf(preferences.getStringSet("connected_folders", emptySet()).orEmpty().toList())
    }
    var indexedFolderFiles by remember { mutableStateOf(emptyList<GeminiAttachment>()) }
    var folderIndexLoading by remember { mutableStateOf(false) }
    var folderIndexError by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val activeConversation = conversations.firstOrNull { it.id == activeConversationId }

    LaunchedEffect(conversations) {
        store.save(conversations)
    }

    LaunchedEffect(folderUris) {
        folderIndexLoading = true
        folderIndexError = ""
        try {
            indexedFolderFiles = connectedFolderRepository.listFiles(folderUris)
        } catch (exception: Exception) {
            indexedFolderFiles = emptyList()
            folderIndexError = exception.message ?: "Não foi possível ler as pastas selecionadas."
        } finally {
            folderIndexLoading = false
        }
    }

    fun upsertConversation(updated: GeminiConversation) {
        conversations = (conversations.filterNot { it.id == updated.id } + updated)
            .sortedByDescending { it.updatedAt }
    }

    fun createConversation() {
        val id = UUID.randomUUID().toString()
        val newConversation = GeminiConversation(
            id = id,
            title = "Nova conversa",
            model = selectedModel,
            updatedAt = System.currentTimeMillis(),
            messages = emptyList()
        )
        upsertConversation(newConversation)
        activeConversationId = id
        destination = Destination.CHAT
        draft = ""
        pendingAttachments = emptyList()
        errorMessage = ""
    }

    fun addAttachments(uris: List<Uri>) {
        val next = uris.mapNotNull { uri ->
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Some providers grant a temporary read-only handle; use it for this session.
            }
            val metadata = queryAttachmentMetadata(context, uri)
            GeminiAttachment(
                id = UUID.randomUUID().toString(),
                name = metadata.first,
                mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream",
                uri = uri.toString(),
                sizeBytes = metadata.second
            )
        }
        pendingAttachments = (pendingAttachments + next).distinctBy { it.uri }.take(MAX_PENDING_ATTACHMENTS)
        errorMessage = ""
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> addAttachments(uris) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Keep the folder URI in this session even if the provider does not persist it.
            }
            folderUris = (folderUris + uri.toString()).distinct()
            preferences.edit().putStringSet("connected_folders", folderUris.toSet()).apply()
        }
    }

    val voiceResult = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                draft = listOf(draft.trim(), spoken.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
            }
        }
    }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val captureIntent = Intent(context, OneShotScreenCaptureService::class.java).apply {
                putExtra(OneShotScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(OneShotScreenCaptureService.EXTRA_RESULT_DATA, data)
            }
            try {
                ContextCompat.startForegroundService(context, captureIntent)
                errorMessage = ""
            } catch (exception: Exception) {
                errorMessage = exception.message ?: "Não foi possível iniciar a captura autorizada da tela."
            }
        } else {
            errorMessage = "A captura de tela foi cancelada. Nenhuma imagem foi capturada."
        }
    }

    val captureReceiver = remember(context) {
        object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                when (intent?.action) {
                    OneShotScreenCaptureService.ACTION_CAPTURE_READY -> {
                        val path = intent.getStringExtra(OneShotScreenCaptureService.EXTRA_CAPTURE_PATH)
                        val file = path?.let(::File)
                        if (file != null && file.isFile) {
                            val attachment = GeminiAttachment(
                                id = UUID.randomUUID().toString(),
                                name = "Captura de tela.jpg",
                                mimeType = "image/jpeg",
                                uri = Uri.fromFile(file).toString(),
                                sizeBytes = file.length()
                            )
                            pendingAttachments = (pendingAttachments + attachment)
                                .distinctBy { it.uri }
                                .take(MAX_PENDING_ATTACHMENTS)
                            destination = Destination.CHAT
                            errorMessage = ""
                        } else {
                            errorMessage = "A captura foi concluída, mas o arquivo não pôde ser localizado."
                        }
                    }
                    OneShotScreenCaptureService.ACTION_CAPTURE_ERROR -> {
                        errorMessage = intent.getStringExtra(OneShotScreenCaptureService.EXTRA_ERROR)
                            ?: "A captura da tela não pôde ser concluída."
                    }
                }
            }
        }
    }

    DisposableEffect(context, captureReceiver) {
        val filter = android.content.IntentFilter().apply {
            addAction(OneShotScreenCaptureService.ACTION_CAPTURE_READY)
            addAction(OneShotScreenCaptureService.ACTION_CAPTURE_ERROR)
        }
        ContextCompat.registerReceiver(
            context,
            captureReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(captureReceiver) }
        }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchVoiceInput(voiceResult::launch)
        } else {
            errorMessage = "A permissão do microfone foi negada. Ative-a nas configurações do Android para usar a entrada por voz."
        }
    }

    fun requestVoiceInput() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchVoiceInput(voiceResult::launch)
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun requestScreenCapture() {
        try {
            screenCaptureLauncher.launch(mediaProjectionManager.createScreenCaptureIntent())
        } catch (exception: Exception) {
            errorMessage = exception.message ?: "Não foi possível abrir a confirmação de captura de tela do Android."
        }
    }

    fun refreshModels() {
        val key = secrets.get(API_KEY_NAME).orEmpty()
        if (key.isBlank()) {
            modelStatus = "Salve primeiro sua chave da Gemini Developer API."
            return
        }
        scope.launch {
            modelsLoading = true
            modelStatus = "Consultando os modelos liberados para esta chave…"
            try {
                val discovered = api.listModels(key)
                models = discovered
                if (selectedModel.isBlank() && discovered.isNotEmpty()) {
                    selectedModel = discovered.first().id
                    preferences.edit().putString("selected_model", selectedModel).apply()
                }
                modelStatus = if (discovered.isEmpty()) {
                    "Nenhum modelo com generateContent foi disponibilizado para esta chave."
                } else {
                    discovered.size.toString() + " modelos disponíveis."
                }
            } catch (exception: Exception) {
                modelStatus = exception.message ?: "Não foi possível consultar a lista de modelos."
            } finally {
                modelsLoading = false
            }
        }
    }

    fun sendMessage() {
        val prompt = draft.trim()
        val files = pendingAttachments
        if (prompt.isBlank() && files.isEmpty()) return
        val key = secrets.get(API_KEY_NAME).orEmpty()
        if (key.isBlank()) {
            errorMessage = "Configure uma chave da Gemini Developer API antes de enviar mensagens."
            destination = Destination.SETTINGS
            return
        }
        if (selectedModel.isBlank()) {
            errorMessage = "Selecione um modelo nas configurações antes de continuar."
            destination = Destination.SETTINGS
            return
        }

        val conversationId = activeConversation?.id ?: UUID.randomUUID().toString()
        val existing = activeConversation ?: GeminiConversation(
            id = conversationId,
            title = "Nova conversa",
            model = selectedModel,
            updatedAt = System.currentTimeMillis(),
            messages = emptyList()
        )
        val userMessage = GeminiMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = prompt,
            attachments = files
        )
        val baseMessages = existing.messages
        val responseMessageId = UUID.randomUUID().toString()
        val responsePlaceholder = GeminiMessage(
            id = responseMessageId,
            role = "model",
            text = ""
        )
        upsertConversation(
            existing.copy(
                title = if (existing.messages.isEmpty()) {
                    prompt.take(54).ifBlank { files.firstOrNull()?.name ?: "Nova conversa" }
                } else existing.title,
                model = selectedModel,
                updatedAt = System.currentTimeMillis(),
                messages = baseMessages + userMessage + responsePlaceholder
            )
        )
        activeConversationId = conversationId
        destination = Destination.CHAT
        draft = ""
        pendingAttachments = emptyList()
        errorMessage = ""
        isSending = true

        scope.launch {
            try {
                api.generateStreaming(
                    apiKey = key,
                    model = selectedModel,
                    history = baseMessages,
                    prompt = prompt,
                    attachments = files,
                    onText = { partialText ->
                        val latest = conversations.firstOrNull { it.id == conversationId } ?: return@generateStreaming
                        upsertConversation(
                            latest.copy(
                                updatedAt = System.currentTimeMillis(),
                                messages = latest.messages.map { message ->
                                    if (message.id == responseMessageId) message.copy(text = partialText) else message
                                }
                            )
                        )
                    }
                )
            } catch (exception: Exception) {
                val latest = conversations.firstOrNull { it.id == conversationId }
                if (latest != null) {
                    upsertConversation(
                        latest.copy(messages = latest.messages.filterNot { it.id == responseMessageId })
                    )
                }
                errorMessage = exception.message ?: "Não foi possível concluir a solicitação."
            } finally {
                isSending = false
            }
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Canvas,
            surface = SurfaceRaised,
            surfaceVariant = SurfaceInput,
            primary = Blue,
            onPrimary = Color(0xFF172235),
            onBackground = Ink,
            onSurface = Ink,
            outline = Outline,
            error = Danger
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Canvas)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Sidebar(
                conversations = conversations,
                activeId = activeConversationId,
                destination = destination,
                onNewConversation = ::createConversation,
                onSelectConversation = {
                    activeConversationId = it
                    destination = Destination.CHAT
                    errorMessage = ""
                },
                onNavigate = { destination = it }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Canvas)
            ) {
                TopBar(
                    title = when (destination) {
                        Destination.CHAT -> activeConversation?.title ?: "Nova conversa"
                        Destination.FILES -> "Arquivos e pastas conectadas"
                        Destination.SETTINGS -> "Configurações"
                    },
                    model = selectedModel,
                    models = models,
                    menuExpanded = modelMenuExpanded,
                    onMenuExpandedChange = { modelMenuExpanded = it },
                    onSelectModel = {
                        selectedModel = it
                        preferences.edit().putString("selected_model", it).apply()
                        activeConversation?.let { conversation ->
                            upsertConversation(conversation.copy(model = it, updatedAt = System.currentTimeMillis()))
                        }
                    },
                    onOpenSettings = { destination = Destination.SETTINGS }
                )

                when (destination) {
                    Destination.CHAT -> ChatWorkspace(
                        conversation = activeConversation,
                        draft = draft,
                        onDraftChange = { draft = it },
                        pendingAttachments = pendingAttachments,
                        onAttach = { documentPicker.launch(arrayOf("*/*")) },
                        onRemoveAttachment = { id ->
                            pendingAttachments = pendingAttachments.filterNot { it.id == id }
                        },
                        onVoice = ::requestVoiceInput,
                        onShareScreen = ::requestScreenCapture,
                        onSend = ::sendMessage,
                        isSending = isSending,
                        errorMessage = errorMessage,
                        onSuggestion = { draft = it }
                    )
                    Destination.FILES -> FilesWorkspace(
                        folderUris = folderUris,
                        folderFiles = indexedFolderFiles,
                        isLoadingFiles = folderIndexLoading,
                        indexError = folderIndexError,
                        onAddFolder = { folderPicker.launch(null) },
                        onRemoveFolder = { uri ->
                            try {
                                context.contentResolver.releasePersistableUriPermission(
                                    Uri.parse(uri),
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                )
                            } catch (_: Exception) {
                                // The provider may not persist this grant.
                            }
                            folderUris = folderUris.filterNot { it == uri }
                            preferences.edit().putStringSet("connected_folders", folderUris.toSet()).apply()
                        },
                        onAttachFromFolder = { file ->
                            pendingAttachments = (pendingAttachments + file)
                                .distinctBy { it.uri }
                                .take(MAX_PENDING_ATTACHMENTS)
                            destination = Destination.CHAT
                        },
                        onAttachFile = { documentPicker.launch(arrayOf("*/*")) }
                    )
                    Destination.SETTINGS -> SettingsWorkspace(
                        apiKey = apiKeyDraft,
                        onApiKeyChange = { apiKeyDraft = it },
                        onSaveKey = {
                            if (apiKeyDraft.isBlank()) {
                                secrets.remove(API_KEY_NAME)
                                modelStatus = "Chave removida deste dispositivo."
                            } else {
                                secrets.put(API_KEY_NAME, apiKeyDraft.trim())
                                modelStatus = "Chave armazenada criptografada no Android Keystore."
                            }
                        },
                        models = models,
                        selectedModel = selectedModel,
                        onSelectModel = {
                            selectedModel = it
                            preferences.edit().putString("selected_model", it).apply()
                        },
                        onRefreshModels = ::refreshModels,
                        isLoadingModels = modelsLoading,
                        modelStatus = modelStatus
                    )
                }

                if (destination == Destination.CHAT && errorMessage.isBlank()) {
                    Text(
                        text = "O Gemini pode cometer erros. Confira respostas importantes antes de agir.",
                        color = MutedInk,
                        fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Sidebar(
    conversations: List<GeminiConversation>,
    activeId: String?,
    destination: Destination,
    onNewConversation: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onNavigate: (Destination) -> Unit
) {
    Column(
        modifier = Modifier
            .width(244.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(22.dp))
            .background(Sidebar)
            .padding(horizontal = 12.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 7.dp)) {
            Surface(color = BlueDark, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(38.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Blue, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Gemini", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Text("Desktop para Android", color = MutedInk, fontSize = 10.sp)
            }
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onNewConversation,
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BlueDark, contentColor = Ink)
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Nova conversa", fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(16.dp))
        NavigationItem(
            icon = { Icon(Icons.Default.ChatBubbleOutline, contentDescription = null) },
            label = "Chat",
            selected = destination == Destination.CHAT,
            onClick = { onNavigate(Destination.CHAT) }
        )
        NavigationItem(
            icon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
            label = "Arquivos conectados",
            selected = destination == Destination.FILES,
            onClick = { onNavigate(Destination.FILES) }
        )
        NavigationItem(
            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
            label = "Configurações",
            selected = destination == Destination.SETTINGS,
            onClick = { onNavigate(Destination.SETTINGS) }
        )

        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp)) {
            Icon(Icons.Default.History, contentDescription = null, tint = MutedInk, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            Text("Recentes", color = MutedInk, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(7.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items(conversations.take(30), key = { it.id }) { conversation ->
                val selected = conversation.id == activeId && destination == Destination.CHAT
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) SurfaceRaised else Color.Transparent)
                        .clickable { onSelectConversation(conversation.id) }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.title,
                        color = if (selected) Ink else MutedInk,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
            Icon(Icons.Default.AccountCircle, contentDescription = null, tint = MutedInk, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text("Espaço local", color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                Text("Histórico neste dispositivo", color = MutedInk, fontSize = 9.sp)
            }
        }
    }
}

@Composable
private fun NavigationItem(
    icon: @Composable () -> Unit,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) SurfaceRaised else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CompositionLocalProviderTint(icon = icon, tint = if (selected) Blue else MutedInk)
        Spacer(Modifier.width(10.dp))
        Text(label, color = if (selected) Ink else MutedInk, fontSize = 12.sp)
    }
}

@Composable
private fun CompositionLocalProviderTint(icon: @Composable () -> Unit, tint: Color) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides tint
    ) {
        androidx.compose.foundation.layout.Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            icon()
        }
    }
}

@Composable
private fun TopBar(
    title: String,
    model: String,
    models: List<GeminiModel>,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    onSelectModel: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        Box {
            Surface(
                color = SurfaceRaised,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.clickable { onMenuExpandedChange(true) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Blue, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        model.ifBlank { "Escolher modelo" },
                        color = Ink,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = MutedInk)
                }
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { onMenuExpandedChange(false) }) {
                if (models.isEmpty()) {
                    DropdownMenuItem(
                        text = { Text("Atualizar modelos nas configurações") },
                        onClick = {
                            onMenuExpandedChange(false)
                            onOpenSettings()
                        }
                    )
                } else {
                    models.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(option.displayName, fontSize = 13.sp)
                                    Text(option.id, color = MutedInk, fontSize = 10.sp)
                                }
                            },
                            onClick = {
                                onSelectModel(option.id)
                                onMenuExpandedChange(false)
                            }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onOpenSettings) {
            Icon(Icons.Default.Settings, contentDescription = "Configurações", tint = MutedInk, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun ChatWorkspace(
    conversation: GeminiConversation?,
    draft: String,
    onDraftChange: (String) -> Unit,
    pendingAttachments: List<GeminiAttachment>,
    onAttach: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onVoice: () -> Unit,
    onShareScreen: () -> Unit,
    onSend: () -> Unit,
    isSending: Boolean,
    errorMessage: String,
    onSuggestion: (String) -> Unit
) {
    val messages = conversation?.messages.orEmpty()
    Column(modifier = Modifier.fillMaxSize()) {
        if (messages.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier.widthIn(max = 720.dp).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(color = BlueDark, shape = RoundedCornerShape(20.dp), modifier = Modifier.size(54.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Blue, modifier = Modifier.size(27.dp))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Olá. Vamos trabalhar?", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "Um espaço de trabalho do Gemini adaptado para paisagem e toque.",
                        color = MutedInk,
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(22.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SuggestionCard("Analisar um arquivo", "Resuma ou explique um documento.", onClick = { onSuggestion("Analise o arquivo anexado e apresente os pontos principais.") })
                        SuggestionCard("Planejar uma tarefa", "Divida um objetivo em etapas.", onClick = { onSuggestion("Ajude-me a planejar esta tarefa passo a passo: ") })
                        SuggestionCard("Criar uma ideia", "Transforme uma ideia em um projeto.", onClick = { onSuggestion("Ajude-me a transformar esta ideia em um projeto: ") })
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(message)
                }
                if (isSending) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp, top = 6.dp)) {
                            CircularProgressIndicator(color = Blue, modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Gemini está pensando…", color = MutedInk, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (errorMessage.isNotBlank()) {
            Surface(
                color = Color(0xFF3A2528),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Row(modifier = Modifier.padding(11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = Danger, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(errorMessage, color = Danger, fontSize = 11.sp)
                }
            }
        }

        Composer(
            draft = draft,
            onDraftChange = onDraftChange,
            pendingAttachments = pendingAttachments,
            onAttach = onAttach,
            onRemoveAttachment = onRemoveAttachment,
            onVoice = onVoice,
            onShareScreen = onShareScreen,
            onSend = onSend,
            isSending = isSending
        )
    }
}

@Composable
private fun SuggestionCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(195.dp).height(92.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceRaised),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.Center) {
            Text(title, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(subtitle, color = MutedInk, fontSize = 10.sp, lineHeight = 14.sp)
        }
    }
}

@Composable
private fun MessageBubble(message: GeminiMessage) {
    val fromUser = message.role == "user"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = if (fromUser) 680.dp else 850.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (fromUser) BlueDark else SurfaceRaised)
                .padding(horizontal = 16.dp, vertical = 13.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (fromUser) "Você" else "Gemini",
                    color = if (fromUser) Blue else Ink,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    android.text.format.DateFormat.format("HH:mm", message.createdAt).toString(),
                    color = MutedInk,
                    fontSize = 9.sp
                )
            }
            if (message.text.isNotBlank()) {
                Spacer(Modifier.height(7.dp))
                SelectionContainer {
                    Text(
                        message.text,
                        color = Ink,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                }
            }
            if (message.attachments.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    message.attachments.forEach { file ->
                        Surface(color = Color(0x332A9DFF), shape = RoundedCornerShape(9.dp)) {
                            Text(
                                file.name,
                                color = Ink,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(
    draft: String,
    onDraftChange: (String) -> Unit,
    pendingAttachments: List<GeminiAttachment>,
    onAttach: () -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onVoice: () -> Unit,
    onShareScreen: () -> Unit,
    onSend: () -> Unit,
    isSending: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(SurfaceInput)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (pendingAttachments.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                pendingAttachments.forEach { file ->
                    Surface(color = BlueDark, shape = RoundedCornerShape(9.dp)) {
                        Row(
                            modifier = Modifier.padding(start = 9.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(file.name, color = Ink, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { onRemoveAttachment(file.id) }, modifier = Modifier.size(22.dp)) {
                                Icon(Icons.Default.Close, contentDescription = "Remover anexo", tint = MutedInk, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(7.dp))
        }
        Row(verticalAlignment = Alignment.Bottom) {
            IconButton(onClick = onAttach, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.AttachFile, contentDescription = "Anexar arquivos", tint = MutedInk)
            }
            IconButton(onClick = onVoice, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.KeyboardVoice, contentDescription = "Entrada por voz", tint = MutedInk)
            }
            IconButton(onClick = onShareScreen, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.ScreenShare, contentDescription = "Capturar tela após confirmação do Android", tint = MutedInk)
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Ink, fontSize = 13.sp, lineHeight = 19.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Blue),
                keyboardOptions = KeyboardOptions.Default,
                maxLines = 5,
                decorationBox = { inner ->
                    Box {
                        if (draft.isBlank()) {
                            Text("Digite uma mensagem para o Gemini…", color = MutedInk, fontSize = 13.sp)
                        }
                        inner()
                    }
                }
            )
            Spacer(Modifier.width(7.dp))
            Button(
                onClick = onSend,
                enabled = !isSending && (draft.isNotBlank() || pendingAttachments.isNotEmpty()),
                shape = CircleShape,
                modifier = Modifier.size(42.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue, disabledContainerColor = Outline)
            ) {
                if (isSending) {
                    CircularProgressIndicator(color = Color(0xFF172235), modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Send, contentDescription = "Enviar", tint = Color(0xFF172235), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun FilesWorkspace(
    folderUris: List<String>,
    folderFiles: List<GeminiAttachment>,
    isLoadingFiles: Boolean,
    indexError: String,
    onAddFolder: () -> Unit,
    onRemoveFolder: (String) -> Unit,
    onAttachFromFolder: (GeminiAttachment) -> Unit,
    onAttachFile: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp)
    ) {
        Text("Pastas autorizadas e arquivos disponíveis para anexar ao Gemini.", color = MutedInk, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Button(onClick = onAddFolder, colors = ButtonDefaults.buttonColors(containerColor = BlueDark, contentColor = Ink)) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Conectar pasta")
            }
            Button(onClick = onAttachFile, colors = ButtonDefaults.buttonColors(containerColor = SurfaceRaised, contentColor = Ink)) {
                Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Escolher arquivos")
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Pastas conectadas", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(7.dp))
        if (folderUris.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = SurfaceRaised), shape = RoundedCornerShape(13.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MutedInk)
                    Spacer(Modifier.width(9.dp))
                    Text("Nenhuma pasta conectada. O seletor do Android permite escolher apenas as pastas autorizadas por você.", color = MutedInk, fontSize = 11.sp)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                folderUris.forEach { uri ->
                    Surface(color = SurfaceRaised, shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Blue, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(9.dp))
                            Text(
                                uri.substringAfterLast('/').ifBlank { "Pasta Android" },
                                color = Ink,
                                fontSize = 10.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(onClick = { onRemoveFolder(uri) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Desconectar pasta", tint = MutedInk, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Arquivos encontrados", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text(folderFiles.size.toString(), color = MutedInk, fontSize = 10.sp)
        }
        Spacer(Modifier.height(7.dp))
        if (isLoadingFiles) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                CircularProgressIndicator(color = Blue, modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(9.dp))
                Text("Lendo as pastas autorizadas…", color = MutedInk, fontSize = 11.sp)
            }
        } else if (indexError.isNotBlank()) {
            Text(indexError, color = Danger, fontSize = 11.sp)
        } else if (folderFiles.isEmpty()) {
            Text("Nenhum arquivo encontrado nas pastas conectadas. Você também pode escolher arquivos diretamente.", color = MutedInk, fontSize = 11.sp)
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(folderFiles, key = { it.id }) { file ->
                    Surface(color = SurfaceRaised, shape = RoundedCornerShape(11.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, tint = Blue, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.name, color = Ink, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    file.mimeType + " · " + formatFileSize(file.sizeBytes),
                                    color = MutedInk,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { onAttachFromFolder(file) }) {
                                Text("Anexar", color = Blue, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            "O aplicativo lê somente as pastas que você autorizou. Até 100 arquivos por conexão são listados para seleção manual; nenhum arquivo é enviado até você anexá-lo a uma mensagem.",
            color = MutedInk,
            fontSize = 9.sp,
            lineHeight = 13.sp
        )
    }
}

private fun formatFileSize(sizeBytes: Long): String {
    if (sizeBytes <= 0L) return "Tamanho indisponível"
    if (sizeBytes < 1024L) return "$sizeBytes B"
    val kilobytes = sizeBytes / 1024.0
    if (kilobytes < 1024.0) return String.format(java.util.Locale.ROOT, "%.1f KB", kilobytes)
    return String.format(java.util.Locale.ROOT, "%.1f MB", kilobytes / 1024.0)
}

@Composable
private fun SettingsWorkspace(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    onSaveKey: () -> Unit,
    models: List<GeminiModel>,
    selectedModel: String,
    onSelectModel: (String) -> Unit,
    onRefreshModels: () -> Unit,
    isLoadingModels: Boolean,
    modelStatus: String
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(17.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceRaised)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Conexão com o Gemini", color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Esta compilação usa a Gemini Developer API. Ela não reutiliza automaticamente o login, os limites ou a assinatura do aplicativo Gemini para consumidores.",
                    color = MutedInk,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = onApiKeyChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("Chave da Gemini Developer API") },
                    placeholder = { Text("Cole sua chave") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Blue,
                        unfocusedBorderColor = Outline,
                        focusedTextColor = Ink,
                        unfocusedTextColor = Ink,
                        cursorColor = Blue
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSaveKey,
                        colors = ButtonDefaults.buttonColors(containerColor = BlueDark, contentColor = Ink)
                    ) {
                        Text("Salvar chave")
                    }
                    TextButton(onClick = onRefreshModels, enabled = !isLoadingModels) {
                        if (isLoadingModels) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Blue)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Atualizar modelos")
                    }
                }
                if (modelStatus.isNotBlank()) {
                    Text(modelStatus, color = MutedInk, fontSize = 10.sp)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(17.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceRaised)
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Modelo de geração", color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "A lista é consultada na API com a sua chave, em vez de presumir que um identificador antigo ainda está disponível.",
                    color = MutedInk,
                    fontSize = 11.sp
                )
                if (models.isEmpty()) {
                    Text("Nenhum modelo carregado. Atualize a lista depois de salvar a chave.", color = MutedInk, fontSize = 11.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        models.take(12).forEach { model ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (model.id == selectedModel) BlueDark else Color.Transparent)
                                    .clickable { onSelectModel(model.id) }
                                    .padding(horizontal = 11.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(model.displayName, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(model.id, color = MutedInk, fontSize = 9.sp)
                                }
                                if (model.id == selectedModel) {
                                    Text("Selecionado", color = Blue, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun queryAttachmentMetadata(context: Context, uri: Uri): Pair<String, Long> {
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "Arquivo"
    var size = 0L
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
            if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
        }
    }
    return name to size
}

private fun launchVoiceInput(launch: (Intent) -> Unit) {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Fale sua mensagem para o Gemini")
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }
    try {
        launch(intent)
    } catch (_: Exception) {
        // The activity result launcher will surface no result when a recognizer is unavailable.
    }
}

private const val API_KEY_NAME = "gemini_developer_api_key"
private const val MAX_PENDING_ATTACHMENTS = 8

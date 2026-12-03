package com.myai.companion.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.ModelCapabilities
import com.myai.companion.domain.ModelSource
import com.myai.companion.domain.Persona
import com.myai.companion.engine.ModelFileValidator
import com.myai.companion.ui.AppViewModel
import com.myai.companion.ui.components.DropdownField
import com.myai.companion.ui.components.PersonaAvatar
import com.myai.companion.ui.components.PersonaDraft
import com.myai.companion.ui.components.PersonaTweaker
import com.myai.companion.ui.theme.THEMES
import com.myai.companion.ui.theme.themeById
import kotlinx.coroutines.launch

private fun Persona.toDraft() = PersonaDraft(
    name = name, tagline = tagline, description = description, traits = personalityTraits,
    tone = tone, systemPrompt = systemPrompt, scenarioId = scenarioId,
    modelId = modelId, avatarColor = avatarColor, avatarAsset = avatarAsset,
)

private fun PersonaDraft.toPersona(existing: Persona?) = Persona(
    id = existing?.id ?: 0,
    name = name.trim(), tagline = tagline.trim(), description = description,
    personalityTraits = traits, tone = tone, systemPrompt = systemPrompt,
    scenarioId = scenarioId, modelId = modelId, avatarColor = avatarColor,
    avatarAsset = avatarAsset,
    isFavorite = existing?.isFavorite ?: false,
    createdAt = existing?.createdAt ?: System.currentTimeMillis(),
)

/** Persona creation flow AND screen 3 of the mockup (AI Profile):
 *  the same screen + [PersonaTweaker] component serves both, as specified. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonaEditorScreen(
    vm: AppViewModel,
    personaId: Long?,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    val personas by vm.personas.collectAsState()
    val models by vm.models.collectAsState()
    val existing = personas.firstOrNull { it.id == personaId }
    var draft by remember(personaId, existing?.id) {
        mutableStateOf(existing?.toDraft() ?: PersonaDraft(modelId = models.firstOrNull()?.id))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (personaId == null) "New Companion" else "AI Profile") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { vm.savePersona(draft.toPersona(existing), onSaved) }) {
                        Icon(Icons.Default.Check, "Save")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
        ) {
            PersonaTweaker(draft = draft, models = models, onChange = { draft = it })
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { vm.savePersona(draft.toPersona(existing), onSaved) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (personaId == null) "Create companion" else "Save changes") }
        }
    }
}

/** Model Manager: list + load + delete (guarded) + entry to Add Model.
 *  "Load" really initialises the engine for local models (LiteRT-LM) or
 *  validates the configuration for API models. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(vm: AppViewModel, onBack: () -> Unit, onAddModel: () -> Unit, onEditModel: (Long) -> Unit = {}) {
    val models by vm.models.collectAsState()
    val engineStatus by vm.engineStatus.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Model Manager") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddModel) { Icon(Icons.Default.Add, "Add model") }
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Engine status: $engineStatus",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    if (vm.loadedModelName() != null) {
                        OutlinedButton(onClick = { vm.unloadModels() }) { Text("Unload") }
                    }
                }
            }
            items(models, key = { it.id }) { model ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(model.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                when (model.source) {
                                    ModelSource.LOCAL -> model.localPath ?: "Demo / no file"
                                    else -> model.remoteModelName ?: model.baseUrl ?: "API model"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                "Context ${model.contextSize} • Backend ${model.gpuLayers}" +
                                    " • Temp ${model.temperature} • Top-K ${model.topK} • Top-P ${model.topP}",
                                style = MaterialTheme.typography.labelSmall,
                            )
                            if (vm.loadedModelName() == model.name) {
                                Text(
                                    "● Loaded",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        OutlinedButton(onClick = { vm.loadModel(model) }) { Text("Load") }
                        OutlinedButton(onClick = { onEditModel(model.id) }) { Text("Edit") }
                        IconButton(onClick = { vm.deleteModel(model) }) {
                            Icon(Icons.Default.Delete, "Delete model")
                        }
                    }
                }
            }
            if (models.isEmpty()) {
                item { Text("No models yet. Tap + to add one.") }
            }
        }
    }
}
/** Screen 4 of the mockup, completed: Add AND Edit Model.
 *  Every model configuration the engines actually use is editable here:
 *  source, file path (SAF picker or typed absolute path), context size,
 *  backend (Auto/GPU/CPU), sampler (temperature / top-K / top-P),
 *  capability flags (which drive the chat composer's buttons and the
 *  LiteRT-LM vision/audio backends), and — for API sources — base URL,
 *  model name and API key. Test Model validates a local file for real;
 *  for API models it validates the configuration. Load lives in the
 *  Model Manager (and happens automatically on first chat). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddModelScreen(vm: AppViewModel, modelId: Long? = null, onBack: () -> Unit) {
    val models by vm.models.collectAsState()
    val existing = models.firstOrNull { it.id == modelId }

    var source by remember(modelId, existing?.id) { mutableStateOf(existing?.source ?: ModelSource.LOCAL) }
    var name by remember(modelId, existing?.id) { mutableStateOf(existing?.name ?: "") }
    var path by remember(modelId, existing?.id) { mutableStateOf(existing?.localPath ?: "") }
    var baseUrl by remember(modelId, existing?.id) { mutableStateOf(existing?.baseUrl ?: "") }
    var remoteName by remember(modelId, existing?.id) { mutableStateOf(existing?.remoteModelName ?: "") }
    var apiKey by remember(modelId, existing?.id) { mutableStateOf(existing?.apiKey ?: "") }
    var contextSize by remember(modelId, existing?.id) { mutableStateOf((existing?.contextSize ?: 8192).toString()) }
    var gpuLayers by remember(modelId, existing?.id) { mutableStateOf(existing?.gpuLayers ?: "Auto") }
    var temperature by remember(modelId, existing?.id) { mutableStateOf((existing?.temperature ?: 0.8).toString()) }
    var topK by remember(modelId, existing?.id) { mutableStateOf((existing?.topK ?: 40).toString()) }
    var topP by remember(modelId, existing?.id) { mutableStateOf((existing?.topP ?: 0.95).toString()) }
    var caps by remember(modelId, existing?.id) { mutableStateOf(existing?.capabilities ?: ModelCapabilities()) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            // SAF URIs are stored as-is, but the native engine cannot open
            // them — the UI warns about this below the path field.
            path = uri.toString()
            testResult = null
        }
    }

    val sources = listOf(
        ModelSource.LOCAL to "Local Model",
        ModelSource.OPENAI_COMPATIBLE to "OpenAI Compatible API",
        ModelSource.ANTHROPIC to "Anthropic Claude",
        ModelSource.GEMINI to "Google Gemini",
        ModelSource.OTHER_API to "Other API",
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Add Model" else "Edit Model") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Model Source", style = MaterialTheme.typography.titleMedium)
            sources.forEach { (value, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    RadioButton(selected = source == value, onClick = { source = value; testResult = null })
                    Text(label)
                }
            }
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Display name") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (source == ModelSource.LOCAL) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = path, onValueChange = { path = it; testResult = null },
                        label = { Text("Model Path") }, singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) { Text("Pick") }
                }
                if (path.startsWith("content://")) {
                    Text(
                        "⚠ This is a picker URI (content://…). The on-device engine needs a real " +
                            "file path — type the absolute path instead, e.g. " +
                            "/storage/emulated/0/models/your-model.litertlm",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("Context Size", style = MaterialTheme.typography.labelLarge)
                        DropdownField("", contextSize, listOf("1024", "2048", "4096", "8192", "16384", "32768")) {
                            contextSize = it
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Backend", style = MaterialTheme.typography.labelLarge)
                        DropdownField("", gpuLayers, listOf("Auto", "GPU", "CPU")) { gpuLayers = it }
                    }
                }
                Text(
                    "Backend: Auto tries GPU first and falls back to CPU if the device " +
                        "cannot initialise it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Models are supplied by you and governed by their own licenses — " +
                        "please check the model's license before importing it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                OutlinedTextField(
                    value = baseUrl, onValueChange = { baseUrl = it },
                    label = { Text("Base URL") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = remoteName, onValueChange = { remoteName = it },
                    label = { Text("Model name") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it },
                    label = { Text("API key (optional for local servers)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (source == ModelSource.OPENAI_COMPATIBLE || source == ModelSource.OTHER_API) {
                        "This provider talks to the API for real (streaming chat completions). " +
                            "The key is stored only on this device and sent only to the base URL above."
                    } else {
                        "The Anthropic/Gemini adapters are not implemented yet — chats linked to " +
                            "this model will say so instead of faking replies."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text("Sampling", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = temperature, onValueChange = { temperature = it },
                    label = { Text("Temperature") }, singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = topK, onValueChange = { topK = it },
                    label = { Text("Top-K") }, singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = topP, onValueChange = { topP = it },
                    label = { Text("Top-P") }, singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                "Lower temperature = more focused; higher = more creative. " +
                    "Used by both the on-device and API engines.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Capabilities", style = MaterialTheme.typography.titleMedium)
            Text(
                "Turn on only what this model really supports — these flags control " +
                    "the chat composer's buttons and the on-device vision/audio backends.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SwitchRow("Vision input (images)", caps.visionInput) { caps = caps.copy(visionInput = it) }
            SwitchRow("Image generation", caps.imageGeneration) { caps = caps.copy(imageGeneration = it) }
            SwitchRow("Speech input (microphone)", caps.speechInput) { caps = caps.copy(speechInput = it) }
            SwitchRow("Speech output (voice replies)", caps.speechOutput) { caps = caps.copy(speechOutput = it) }
            SwitchRow("File uploads", caps.fileUpload) { caps = caps.copy(fileUpload = it) }
            SwitchRow("Web access", caps.webAccess) { caps = caps.copy(webAccess = it) }
            SwitchRow("Tools / function calling", caps.tools) { caps = caps.copy(tools = it) }

            Button(
                onClick = {
                    if (source == ModelSource.LOCAL) {
                        when (val result = ModelFileValidator.validate(path)) {
                            is AppResult.Ok -> {
                                testOk = true
                                testResult = "Model file is valid (${result.value.length() / 1_000_000} MB). " +
                                    "Use Load in Model Manager to initialise the engine."
                            }
                            is AppResult.Err -> {
                                testOk = false
                                testResult = result.error.userMessage
                            }
                        }
                    } else {
                        val problems = buildList {
                            if (baseUrl.isBlank()) add("base URL is empty")
                            if (remoteName.isBlank()) add("model name is empty")
                        }
                        testOk = problems.isEmpty()
                        testResult = if (problems.isEmpty()) {
                            "Configuration looks complete. Chats will call the API for real."
                        } else {
                            "Configuration incomplete: ${problems.joinToString(", ")}."
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("▶  Test Model") }
            if (testResult != null) {
                Text(
                    (if (testOk) "✓ " else "✕ ") + testResult,
                    color = if (testOk) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                )
            }
            Button(
                onClick = {
                    if (name.isBlank()) {
                        vm.notify("Give the model a display name first.")
                        return@Button
                    }
                    vm.saveModel(
                        AiModel(
                            id = existing?.id ?: 0,
                            name = name.trim(), source = source,
                            localPath = if (source == ModelSource.LOCAL) path.trim().ifEmpty { null } else null,
                            baseUrl = baseUrl.trim().ifEmpty { null },
                            remoteModelName = remoteName.trim().ifEmpty { null },
                            apiKey = apiKey.trim().ifEmpty { null },
                            contextSize = contextSize.toIntOrNull() ?: 8192,
                            gpuLayers = gpuLayers,
                            temperature = temperature.toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.8,
                            topK = topK.toIntOrNull()?.coerceIn(1, 200) ?: 40,
                            topP = topP.toDoubleOrNull()?.coerceIn(0.0, 1.0) ?: 0.95,
                            capabilities = caps,
                            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                        ),
                        onDone = onBack,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (existing == null) "Save model" else "Save changes") }
        }
    }
}



/** Screen 7 of the mockup: AI Memory. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(vm: AppViewModel, onBack: () -> Unit) {
    val memories by vm.memories.collectAsState()
    val settings by vm.settings.collectAsState()
    var newMemory by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Memory") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (settings.memoryEnabled) "Memory is enabled" else "Memory is off",
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "Your AI remembers important details you save, for more personal chats.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = settings.memoryEnabled,
                            onCheckedChange = { on ->
                                vm.updateSettings { it.copy(memoryEnabled = on) }
                            },
                        )
                    }
                }
            }
            item {
                Text(
                    "Saved Memories — ${memories.size} items",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            items(memories, key = { it.id }) { item ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.text, Modifier.weight(1f))
                        IconButton(onClick = { vm.deleteMemory(item) }) {
                            Icon(Icons.Default.Delete, "Delete memory")
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newMemory, onValueChange = { newMemory = it },
                        label = { Text("New memory") }, modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = { vm.addMemory(newMemory); newMemory = "" },
                        enabled = newMemory.isNotBlank(),
                    ) { Text("+ Add") }
                }
            }
            item {
                Text("Memory Controls", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.resetMemories() }) { Text("Reset Memory") }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val text = vm.exportMemoriesText()
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("memories", text))
                            vm.notify("Memories copied to clipboard.")
                        }
                    }) { Text("Export Memories") }
                }
            }
        }
    }
}

/** Screen 6 of the mockup: Settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("General", style = MaterialTheme.typography.titleMedium)
            DropdownField(
                "Appearance", themeById(settings.themeId).displayName,
                THEMES.map { it.displayName },
            ) { name ->
                vm.updateSettings { it.copy(themeId = THEMES.first { t -> t.displayName == name }.id) }
            }
            DropdownField("Language", settings.languageTag, listOf("English", "Persian", "Japanese", "German", "French")) {
                vm.updateSettings { s -> s.copy(languageTag = it) }
            }
            SwitchRow("Chat Behaviour: Auto Save", settings.autoSaveChats) {
                vm.updateSettings { s -> s.copy(autoSaveChats = it) }
            }
            OutlinedTextField(
                value = settings.globalSystemPrompt,
                onValueChange = { value -> vm.updateSettings { it.copy(globalSystemPrompt = value) } },
                label = { Text("Global system prompt") },
                supportingText = { Text("Applied to every persona, before its own prompt.") },
                minLines = 2, modifier = Modifier.fillMaxWidth(),
            )
            Text("Notifications", style = MaterialTheme.typography.titleMedium)
            SwitchRow("Notifications", settings.notificationsEnabled) {
                vm.updateSettings { s -> s.copy(notificationsEnabled = it) }
            }
            SwitchRow("Sound", settings.soundEnabled) {
                vm.updateSettings { s -> s.copy(soundEnabled = it) }
            }
            SwitchRow("Vibration", settings.vibrationEnabled) {
                vm.updateSettings { s -> s.copy(vibrationEnabled = it) }
            }
            Text("Privacy & Data", style = MaterialTheme.typography.titleMedium)
            SwitchRow("Privacy Mode", settings.privacyMode) {
                vm.updateSettings { s -> s.copy(privacyMode = it) }
            }
            OutlinedButton(
                onClick = { vm.resetMemories(); vm.notify("Saved memories cleared.") },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Clear Data (memories)") }
            Spacer(Modifier.height(8.dp))
            Text(
                "MyAI Companion • Version 0.1.0\nOn-device first. Models are user-supplied " +
                    "under their own licenses — see Licenses in the project docs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** "My Companions" — persona list used by the drawer and Profile tab. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanionsScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenPersona: (Long) -> Unit,
    onNewPersona: () -> Unit,
    onOpenChat: (Long) -> Unit,
) {
    val personas by vm.personas.collectAsState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My Companions") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewPersona) { Icon(Icons.Default.Add, "New companion") }
        },
        bottomBar = {
            BottomNavBar(
                selected = 4, onChats = onBack, onExplore = {},
                onNew = onNewPersona, onMemories = {}, onProfile = {},
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(personas, key = { it.id }) { persona ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { onOpenPersona(persona.id) },
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        PersonaAvatar(persona, persona.name)
                        Column(Modifier.weight(1f)) {
                            Text(persona.name, fontWeight = FontWeight.SemiBold)
                            Text(persona.tagline, style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(onClick = { vm.openChatForPersona(persona, onOpenChat) }) {
                            Text("Chat")
                        }
                    }
                }
            }
        }
    }
}

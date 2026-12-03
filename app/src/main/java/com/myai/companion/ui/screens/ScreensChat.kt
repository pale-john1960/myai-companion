package com.myai.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.myai.companion.domain.Message
import com.myai.companion.domain.MessageRole
import com.myai.companion.domain.ResolvedDirection
import com.myai.companion.domain.TextDirectionDetector
import com.myai.companion.ui.AppViewModel
import com.myai.companion.ui.components.ArtworkImage
import com.myai.companion.ui.components.PersonaAvatar
import com.myai.companion.ui.theme.LocalThemeSpec

/** Screen 2 of the mockup: the chat window. Unicode throughout; each bubble
 *  resolves its own direction (auto RTL/LTR with a per-chat override);
 *  composer buttons appear only when the linked model supports them. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    vm: AppViewModel,
    chatId: Long,
    onBack: () -> Unit,
    onOpenPersona: (Long) -> Unit,
) {
    val messages by vm.messages.collectAsState()
    val personas by vm.personas.collectAsState()
    val chats by vm.chats.collectAsState()
    val streaming by vm.streamingText.collectAsState()
    val generating by vm.generating.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val chat = chats.firstOrNull { it.id == chatId }
    val persona = personas.firstOrNull { it.id == chat?.personaId }
    val caps = vm.capabilitiesFor(persona)

    LaunchedEffect(chatId) { vm.openChat(chatId) }
    LaunchedEffect(messages.size, streaming) {
        val count = messages.size + if (streaming != null) 1 else 0
        if (count > 0) listState.animateScrollToItem(count - 1)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.then(
                            if (persona != null) Modifier else Modifier
                        ),
                    ) {
                        if (persona != null) {
                            PersonaAvatar(persona, persona.name, size = 36)
                            Column {
                                Text(persona.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "● " + vm.engineLabelFor(persona),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        } else {
                            Text("Chat")
                        }
                    }
                },
                actions = {
                    if (persona != null) {
                        IconButton(onClick = { onOpenPersona(persona.id) }) {
                            Icon(Icons.Default.MoreVert, "AI Profile")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            // Faint theme artwork behind the conversation.
            ArtworkImage(
                path = LocalThemeSpec.current.backgroundAsset,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.16f,
            )
            Column(Modifier.fillMaxSize()) {
            if (persona != null) {
                Text(
                    text = "\"Always here for you\"",
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(messages, key = { it.id }) { message ->
                    MessageBubble(message, chat?.directionOverride)
                    if (message.choices.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            message.choices.forEach { choice ->
                                AssistChip(
                                    onClick = { vm.chooseOption(chatId, choice) },
                                    label = { Text(choice) },
                                    enabled = !generating,
                                )
                            }
                        }
                    }
                }
                val streamText = streaming
                if (streamText != null) {
                    item {
                        BubbleShell(isUser = false) {
                            Text(streamText.ifEmpty { "…" })
                        }
                    }
                }
            }
            // Composer — capability-gated.
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (caps.fileUpload || caps.visionInput) {
                    IconButton(onClick = { vm.notify("Attachments arrive with the real model engine (Phase 1/2).") }) {
                        Icon(Icons.Default.Add, "Attach")
                    }
                }
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    placeholder = { Text("Type a message…") },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                )
                if (caps.speechInput) {
                    IconButton(onClick = { vm.notify("Voice input arrives with the real model engine.") }) {
                        Icon(Icons.Default.Mic, "Voice input")
                    }
                }
                if (generating) {
                    IconButton(onClick = { vm.stopGenerating() }) {
                        Icon(Icons.Default.Close, "Stop")
                    }
                } else {
                    IconButton(
                        onClick = {
                            vm.sendMessage(chatId, input)
                            input = ""
                        },
                        enabled = input.isNotBlank(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Send")
                    }
                }
            }
            if (!caps.fileUpload && !caps.speechInput) {
                Text(
                    "This model supports text only — attach and voice controls are hidden.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
                )
            }
            }
        }
    }
}

@Composable
private fun BubbleShell(isUser: Boolean, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 18.dp, topEnd = 18.dp,
                        bottomStart = if (isUser) 18.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 18.dp,
                    )
                )
                .background(
                    if (isUser) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) { content() }
    }
}

@Composable
private fun MessageBubble(message: Message, override: com.myai.companion.domain.ChatDirection?) {
    if (message.role == MessageRole.SYSTEM_NOTICE) {
        Card(Modifier.fillMaxWidth()) {
            Text(
                message.text,
                modifier = Modifier.padding(12.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }
    val isUser = message.role == MessageRole.USER
    val direction = TextDirectionDetector.resolve(
        message.text, override ?: com.myai.companion.domain.ChatDirection.AUTO,
    )
    val layoutDirection = if (direction == ResolvedDirection.RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BubbleShell(isUser = isUser) {
                Text(
                    message.text,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = if (direction == ResolvedDirection.RTL) TextAlign.Right else TextAlign.Left,
                )
            }
            if (message.imagePlaceholder) {
                // Bundled story artwork renders where a model-generated image
                // will appear once a real image-generation engine is wired.
                val spec = LocalThemeSpec.current
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(spec.gradientStart, spec.gradientEnd))),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtworkImage(
                        path = "story_forest_bridge.webp",
                        contentDescription = "Story illustration",
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

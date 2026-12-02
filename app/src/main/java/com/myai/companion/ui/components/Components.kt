package com.myai.companion.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myai.companion.domain.AVATAR_OPTIONS
import com.myai.companion.domain.AiModel
import com.myai.companion.domain.SUGGESTED_TRAITS
import com.myai.companion.domain.Scenario
import com.myai.companion.domain.TONES
import com.myai.companion.ui.theme.AVATAR_COLORS
import com.myai.companion.ui.theme.avatarColor

/** Original placeholder avatar: coloured circle + initial letter. */
@Composable
fun InitialAvatar(name: String, colorIndex: Int, size: Int = 48, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(avatarColor(colorIndex)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().firstOrNull()?.uppercase() ?: "?",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
fun DropdownField(label: String, value: String, options: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $value", modifier = Modifier.weight(1f))
            Text("▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { onSelect(option); expanded = false })
            }
        }
    }
}

/**
 * The personality tweaker — ONE component shared by the persona-creation
 * flow and the AI Profile editor, as specified. Edits a [PersonaDraft].
 */
data class PersonaDraft(
    val name: String = "",
    val tagline: String = "",
    val description: String = "",
    val traits: List<String> = emptyList(),
    val customTrait: String = "",
    val tone: String = TONES.first(),
    val systemPrompt: String = "",
    val scenarioId: String = Scenario.GENERAL_ID,
    val modelId: Long? = null,
    val avatarColor: Int = 0,
    val avatarAsset: String? = null,
)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PersonaTweaker(
    draft: PersonaDraft,
    models: List<AiModel>,
    onChange: (PersonaDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (draft.avatarAsset.isNullOrBlank()) {
                InitialAvatar(draft.name.ifBlank { "?" }, draft.avatarColor, size = 64)
            } else {
                ArtworkImage(
                    path = "avatars/${draft.avatarAsset}",
                    contentDescription = draft.name,
                    modifier = Modifier.size(64.dp).clip(CircleShape),
                )
            }
            Column {
                Text("Avatar colour (fallback)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AVATAR_COLORS.indices.forEach { i ->
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(AVATAR_COLORS[i])
                                .then(
                                    if (draft.avatarColor == i)
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                    else Modifier
                                )
                                .clickable { onChange(draft.copy(avatarColor = i)) },
                        )
                    }
                }
            }
        }
        Text("Avatar portrait", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // "None" option: coloured initial avatar.
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(avatarColor(draft.avatarColor))
                    .then(
                        if (draft.avatarAsset.isNullOrBlank())
                            Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        else Modifier
                    )
                    .clickable { onChange(draft.copy(avatarAsset = null)) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = draft.name.trim().firstOrNull()?.uppercase() ?: "?",
                    color = Color.White, fontWeight = FontWeight.Bold,
                )
            }
            AVATAR_OPTIONS.forEach { option ->
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(avatarColor(0))
                        .then(
                            if (draft.avatarAsset == option.file)
                                Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            else Modifier
                        )
                        .clickable { onChange(draft.copy(avatarAsset = option.file)) },
                ) {
                    ArtworkImage(
                        path = "avatars/${option.file}",
                        contentDescription = option.label,
                        modifier = Modifier.matchParentSize().clip(CircleShape),
                    )
                }
            }
        }
        OutlinedTextField(
            value = draft.name, onValueChange = { onChange(draft.copy(name = it)) },
            label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = draft.tagline, onValueChange = { onChange(draft.copy(tagline = it)) },
            label = { Text("Tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Text("Personality", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SUGGESTED_TRAITS.forEach { trait ->
                FilterChip(
                    selected = trait in draft.traits,
                    onClick = {
                        onChange(
                            draft.copy(
                                traits = if (trait in draft.traits) draft.traits - trait else draft.traits + trait
                            )
                        )
                    },
                    label = { Text(trait) },
                )
            }
            draft.traits.filter { it !in SUGGESTED_TRAITS }.forEach { trait ->
                FilterChip(
                    selected = true,
                    onClick = { onChange(draft.copy(traits = draft.traits - trait)) },
                    label = { Text("$trait ✕") },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = draft.customTrait, onValueChange = { onChange(draft.copy(customTrait = it)) },
                label = { Text("Custom trait") }, singleLine = true, modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    val t = draft.customTrait.trim()
                    if (t.isNotEmpty() && t !in draft.traits) {
                        onChange(draft.copy(traits = draft.traits + t, customTrait = ""))
                    }
                },
            ) { Text("Add") }
        }
        OutlinedTextField(
            value = draft.description,
            onValueChange = { if (it.length <= 500) onChange(draft.copy(description = it)) },
            label = { Text("Description") },
            supportingText = { Text("${draft.description.length}/500") },
            minLines = 3, modifier = Modifier.fillMaxWidth(),
        )
        DropdownField("Tone", draft.tone, TONES) { onChange(draft.copy(tone = it)) }
        DropdownField(
            "Scenario", Scenario.byId(draft.scenarioId).title,
            Scenario.ALL.map { it.title },
        ) { title ->
            onChange(draft.copy(scenarioId = Scenario.ALL.first { it.title == title }.id))
        }
        if (models.isEmpty()) {
            Text(
                "No models yet — the built-in demo engine will be used.",
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            DropdownField(
                "Model",
                models.firstOrNull { it.id == draft.modelId }?.name ?: models.first().name,
                models.map { it.name },
            ) { name -> onChange(draft.copy(modelId = models.first { it.name == name }.id)) }
        }
        OutlinedTextField(
            value = draft.systemPrompt, onValueChange = { onChange(draft.copy(systemPrompt = it)) },
            label = { Text("System prompt (optional)") },
            supportingText = { Text("Added after the global prompt from Settings.") },
            minLines = 3, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        AssistChip(onClick = {}, label = { Text("Chat background follows the app theme (Settings → Appearance)") })
    }
}

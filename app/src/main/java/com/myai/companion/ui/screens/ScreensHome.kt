package com.myai.companion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myai.companion.domain.Chat
import com.myai.companion.domain.Persona
import com.myai.companion.domain.Scenario
import com.myai.companion.ui.AppViewModel
import com.myai.companion.ui.components.ArtworkImage
import com.myai.companion.ui.components.PersonaAvatar
import com.myai.companion.ui.theme.LocalThemeSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Screen 1 of the mockup: welcome / onboarding over the theme's hero
 *  artwork (original, generated for this project), with the theme gradient
 *  underneath as fallback and a scrim for text legibility. */
@Composable
fun WelcomeScreen(vm: AppViewModel, onGetStarted: () -> Unit, onSettings: () -> Unit) {
    val spec = LocalThemeSpec.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(spec.gradientStart, spec.gradientEnd))),
    ) {
        ArtworkImage(
            path = spec.backgroundAsset,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier.fillMaxSize()
                .background(Color(0xFF0B0620).copy(alpha = 0.38f)),
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(56.dp))
            ArtworkImage(
                path = "app_cat_logo.webp",
                contentDescription = "MyAI Companion logo",
                modifier = Modifier.size(110.dp).clip(CircleShape),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                "MyAI Companion", color = Color.White,
                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
            )
            Text(
                "Your AI friend, always with you", color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Chat • Explore • Create • Be inspired",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    vm.updateSettings { it.copy(welcomeSeen = true) }
                    onGetStarted()
                },
                colors = ButtonDefaults.buttonColors(containerColor = spec.gold, contentColor = Color(0xFF3A2A00)),
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(27.dp),
            ) { Text("Get Started", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onSettings,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(27.dp),
            ) { Text("Settings", color = Color.White) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun timeLabel(epoch: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epoch))

/** Screen 5 of the mockup: chats list with All/Favorites/Pinned tabs,
 *  search, bottom navigation and a centre "new" action. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsScreen(
    vm: AppViewModel,
    onOpenDrawer: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onNewPersona: () -> Unit,
    onExplore: () -> Unit,
    onMemory: () -> Unit,
    onProfile: () -> Unit,
) {
    val chats by vm.chats.collectAsState()
    val personas by vm.personas.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }

    val personaById = personas.associateBy { it.id }
    val filtered = chats.filter { chat ->
        val persona = personaById[chat.personaId]
        val tabOk = when (tab) {
            1 -> chat.favorite || persona?.isFavorite == true
            2 -> chat.pinned
            else -> true
        }
        val queryOk = query.isBlank() ||
            chat.title.contains(query, ignoreCase = true) ||
            persona?.name?.contains(query, ignoreCase = true) == true
        tabOk && queryOk
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Chats", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) { Icon(Icons.Default.Menu, "Menu") }
                },
                actions = {
                    IconButton(onClick = {}) { Icon(Icons.Default.Search, "Search") }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewPersona) { Icon(Icons.Default.Add, "New companion") }
        },
        bottomBar = {
            BottomNavBar(
                selected = 0,
                onChats = {},
                onExplore = onExplore,
                onNew = onNewPersona,
                onMemories = onMemory,
                onProfile = onProfile,
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                listOf("All", "Favorites", "Pinned").forEachIndexed { index, label ->
                    Tab(selected = tab == index, onClick = { tab = index }, text = { Text(label) })
                }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search chats") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(12.dp),
            )
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No chats here yet — tap + to create a companion.")
                }
            }
            LazyColumn {
                items(filtered, key = { it.id }) { chat ->
                    ChatRowItem(chat, personaById[chat.personaId]) { onOpenChat(chat.id) }
                }
            }
        }
    }
}

@Composable
private fun ChatRowItem(chat: Chat, persona: Persona?, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PersonaAvatar(persona, chat.title)
        Column(Modifier.weight(1f)) {
            Text(persona?.name ?: chat.title, fontWeight = FontWeight.SemiBold)
            Text(
                persona?.tagline?.ifBlank { "Tap to chat" } ?: "Tap to chat",
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(timeLabel(chat.lastMessageAt), style = MaterialTheme.typography.labelMedium)
            if (chat.pinned) Badge { Text("pinned") }
        }
    }
}

/** Bottom navigation shared by top-level screens (mockup screen 5). */
@Composable
fun BottomNavBar(
    selected: Int,
    onChats: () -> Unit,
    onExplore: () -> Unit,
    onNew: () -> Unit,
    onMemories: () -> Unit,
    onProfile: () -> Unit,
) {
    val items = listOf("Chats", "Explore", "+", "Memories", "Profile")
    val actions = listOf(onChats, onExplore, onNew, onMemories, onProfile)
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, label ->
            if (label == "+") {
                FloatingActionButton(
                    onClick = onNew,
                    modifier = Modifier.padding(2.dp),
                ) { Icon(Icons.Default.Add, "New") }
            } else {
                Text(
                    text = label,
                    modifier = Modifier.clickable(onClick = actions[index]).padding(10.dp),
                    fontWeight = if (selected == index) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected == index) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Explore: scenario catalogue + persona shortcuts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onNewPersona: () -> Unit,
) {
    val personas by vm.personas.collectAsState()
    Scaffold(
        topBar = { TopAppBar(title = { Text("Explore") }) },
        bottomBar = {
            BottomNavBar(
                selected = 1, onChats = onBack, onExplore = {},
                onNew = onNewPersona, onMemories = {}, onProfile = {},
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Scenarios", style = MaterialTheme.typography.titleMedium) }
            items(Scenario.ALL) { scenario ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(scenario.title, fontWeight = FontWeight.SemiBold)
                        Text(scenario.tagline, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            item { Text("Your companions", style = MaterialTheme.typography.titleMedium) }
            items(personas) { persona ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable {
                        vm.openChatForPersona(persona, onOpenChat)
                    }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PersonaAvatar(persona, persona.name, size = 40)
                    Column {
                        Text(persona.name, fontWeight = FontWeight.SemiBold)
                        Text(Scenario.byId(persona.scenarioId).title, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

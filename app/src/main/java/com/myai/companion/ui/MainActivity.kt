package com.myai.companion.ui

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.myai.companion.data.AppContainer
import com.myai.companion.ui.screens.AddModelScreen
import com.myai.companion.ui.screens.ChatScreen
import com.myai.companion.ui.screens.ChatsScreen
import com.myai.companion.ui.screens.CompanionsScreen
import com.myai.companion.ui.screens.ExploreScreen
import com.myai.companion.ui.screens.MemoryScreen
import com.myai.companion.ui.screens.ModelsScreen
import com.myai.companion.ui.screens.PersonaEditorScreen
import com.myai.companion.ui.screens.SettingsScreen
import com.myai.companion.ui.screens.WelcomeScreen
import com.myai.companion.ui.theme.MyAiTheme
import kotlinx.coroutines.launch

class MyAiApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

object Routes {
    const val WELCOME = "welcome"
    const val CHATS = "chats"
    const val EXPLORE = "explore"
    const val CHAT = "chat/{chatId}"
    const val PERSONA_NEW = "persona/new"
    const val PERSONA_EDIT = "persona/{personaId}"
    const val COMPANIONS = "companions"
    const val MODELS = "models"
    const val MODEL_ADD = "model/add"
    const val MODEL_EDIT = "model/{modelId}"
    const val MEMORY = "memory"
    const val SETTINGS = "settings"

    fun chat(chatId: Long) = "chat/$chatId"
    fun persona(personaId: Long) = "persona/$personaId"
    fun model(modelId: Long) = "model/$modelId"
}

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels {
        AppViewModel.Factory((application as MyAiApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val settings by vm.settings.collectAsState()
            MyAiTheme(themeId = settings.themeId) {
                AppRoot(vm)
            }
        }
    }
}

@Composable
private fun AppRoot(vm: AppViewModel) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val drawerState = androidx.compose.material3.rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()

    LaunchedEffect(Unit) {
        vm.events.collect { message -> snackbar.showSnackbar(message) }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    "MyAI Companion",
                    modifier = Modifier.padding(16.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                )
                DrawerItem("New Chat") { nav.navigate(Routes.EXPLORE) }
                DrawerItem("My Companions") { nav.navigate(Routes.COMPANIONS) }
                DrawerItem("Model Manager") { nav.navigate(Routes.MODELS) }
                DrawerItem("Memory") { nav.navigate(Routes.MEMORY) }
                DrawerItem("Settings") { nav.navigate(Routes.SETTINGS) }
                DrawerItem("Import / Export") {
                    vm.notify("Import/Export arrives in Phase 2 — memories export lives on the Memory screen.")
                }
                DrawerItem("About") {
                    vm.notify("MyAI Companion • Version 0.1.0 • Original code; models are user-supplied under their own licenses.")
                }
                Text(
                    "♥ MyAI Companion\nVersion 0.1.0",
                    modifier = Modifier.padding(16.dp),
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                )
            }
        },
    ) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
            NavHost(
                navController = nav,
                startDestination = if (settings.welcomeSeen) Routes.CHATS else Routes.WELCOME,
                modifier = Modifier.padding(padding),
            ) {
                composable(Routes.WELCOME) {
                    WelcomeScreen(
                        vm,
                        onGetStarted = { nav.navigate(Routes.CHATS) { popUpTo(Routes.WELCOME) { inclusive = true } } },
                        onSettings = { nav.navigate(Routes.SETTINGS) },
                    )
                }
                composable(Routes.CHATS) {
                    ChatsScreen(
                        vm,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenChat = { nav.navigate(Routes.chat(it)) },
                        onNewPersona = { nav.navigate(Routes.PERSONA_NEW) },
                        onExplore = { nav.navigate(Routes.EXPLORE) },
                        onMemory = { nav.navigate(Routes.MEMORY) },
                        onProfile = { nav.navigate(Routes.COMPANIONS) },
                    )
                }
                composable(Routes.EXPLORE) {
                    ExploreScreen(
                        vm,
                        onBack = { nav.popBackStack() },
                        onOpenChat = { nav.navigate(Routes.chat(it)) },
                        onNewPersona = { nav.navigate(Routes.PERSONA_NEW) },
                    )
                }
                composable(
                    Routes.CHAT,
                    arguments = listOf(navArgument("chatId") { type = NavType.LongType }),
                ) { entry ->
                    ChatScreen(
                        vm,
                        chatId = entry.arguments?.getLong("chatId") ?: 0L,
                        onBack = { nav.popBackStack() },
                        onOpenPersona = { nav.navigate(Routes.persona(it)) },
                    )
                }
                composable(Routes.PERSONA_NEW) {
                    PersonaEditorScreen(
                        vm, personaId = null,
                        onBack = { nav.popBackStack() },
                        onSaved = { nav.popBackStack() },
                    )
                }
                composable(
                    Routes.PERSONA_EDIT,
                    arguments = listOf(navArgument("personaId") { type = NavType.LongType }),
                ) { entry ->
                    PersonaEditorScreen(
                        vm,
                        personaId = entry.arguments?.getLong("personaId"),
                        onBack = { nav.popBackStack() },
                        onSaved = { nav.popBackStack() },
                    )
                }
                composable(Routes.COMPANIONS) {
                    CompanionsScreen(
                        vm,
                        onBack = { nav.popBackStack() },
                        onOpenPersona = { nav.navigate(Routes.persona(it)) },
                        onNewPersona = { nav.navigate(Routes.PERSONA_NEW) },
                        onOpenChat = { nav.navigate(Routes.chat(it)) },
                    )
                }
                composable(Routes.MODELS) {
                    ModelsScreen(
                        vm,
                        onBack = { nav.popBackStack() },
                        onAddModel = { nav.navigate(Routes.MODEL_ADD) },
                        onEditModel = { nav.navigate(Routes.model(it)) },
                    )
                }
                composable(Routes.MODEL_ADD) {
                    AddModelScreen(vm, onBack = { nav.popBackStack() })
                }
                composable(Routes.MODEL_EDIT) { backStack ->
                    val modelId = backStack.arguments?.getString("modelId")?.toLongOrNull()
                    AddModelScreen(vm, modelId = modelId, onBack = { nav.popBackStack() })
                }
                composable(Routes.MEMORY) {
                    MemoryScreen(vm, onBack = { nav.popBackStack() })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(vm, onBack = { nav.popBackStack() })
                }
            }
        }
    }
}

@Composable
private fun DrawerItem(label: String, onClick: () -> Unit) {
    NavigationDrawerItem(
        label = { Text(label) },
        selected = false,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp),
    )
}

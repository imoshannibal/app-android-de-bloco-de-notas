package com.blocodenotas

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.blocodenotas.lock.LockableActivity
import com.blocodenotas.ui.DiaryScreen
import com.blocodenotas.ui.EditorScreen
import com.blocodenotas.ui.EditorViewModel
import com.blocodenotas.ui.HomeBar
import com.blocodenotas.ui.HomeMenu
import com.blocodenotas.ui.NoteListScreen
import com.blocodenotas.ui.NotesTheme
import com.blocodenotas.ui.SettingsScreen
import com.blocodenotas.ui.TrashScreen
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : LockableActivity() {
    /** Tela pedida por um widget, um aviso ou outro app e ainda não aberta. */
    private var requestedRoute by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Ao recriar a tela, a navegação já é restaurada sozinha.
        if (savedInstanceState == null) handle(intent)
        setContent {
            NotesTheme { NotesNavigation(requestedRoute, onRequestHandled = { requestedRoute = null }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        val reopenedFromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (reopenedFromRecents) return
        val app = application as NotesApp
        when {
            intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE ->
                app.repository.scope.launch {
                    val id = app.saveShared(intent)
                    if (id != null) requestedRoute = "editor/$id"
                    else Toast.makeText(app, R.string.share_empty, Toast.LENGTH_LONG).show()
                }
            intent.data == todayUri -> app.repository.scope.launch {
                val today = LocalDate.now().toEpochDay()
                val page = app.repository.diary.first().firstOrNull { it.diaryDay == today }
                requestedRoute = "editor/${page?.id ?: 0}?day=$today"
            }
            else -> requestedRoute = intent.data?.lastPathSegment?.toLongOrNull()?.let { "editor/$it" }
        }
    }

    companion object {
        /** O id vai na URI para que cada nota tenha um PendingIntent distinto. */
        fun noteUri(id: Long): Uri = Uri.parse("blocodenotas://nota/$id")

        /** Página de hoje no diário. */
        val todayUri: Uri = Uri.parse("blocodenotas://diario/hoje")

        /** Intent que abre o app; com [noteUri] em data, vai direto para a nota. */
        fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

@Composable
private fun NotesNavigation(requestedRoute: String?, onRequestHandled: () -> Unit) {
    val navController = rememberNavController()
    val menu = @Composable {
        HomeMenu(
            onTrash = { navController.navigate("trash") { launchSingleTop = true } },
            onSettings = { navController.navigate("settings") { launchSingleTop = true } },
        )
    }
    // O editor cresce por cima da lista e encolhe de volta ao sair.
    NavHost(
        navController = navController,
        startDestination = "list",
        modifier = Modifier.background(MaterialTheme.colorScheme.background),
        enterTransition = { fadeIn(tween(220)) + scaleIn(tween(320), initialScale = 0.92f) },
        exitTransition = { fadeOut(tween(160)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { fadeOut(tween(180)) + scaleOut(tween(260), targetScale = 0.92f) },
    ) {
        composable("list") {
            NoteListScreen(
                onOpen = { id -> navController.navigate("editor/$id") { launchSingleTop = true } },
                menu = menu,
                bottomBar = {
                    HomeBar(
                        diary = false,
                        onNotes = {},
                        onDiary = { navController.navigate("diary") { launchSingleTop = true } },
                    )
                },
            )
        }
        composable("diary") {
            DiaryScreen(
                onOpen = { id, day -> navController.navigate("editor/$id?day=$day") { launchSingleTop = true } },
                menu = menu,
                bottomBar = {
                    HomeBar(diary = true, onNotes = { navController.popBackStack("list", false) }, onDiary = {})
                },
            )
        }
        composable("trash") { TrashScreen(onBack = dropUnlessResumed { navController.popBackStack() }) }
        composable("settings") { SettingsScreen(onBack = dropUnlessResumed { navController.popBackStack() }) }
        composable(
            route = "editor/{${EditorViewModel.NOTE_ID}}?day={${EditorViewModel.DIARY_DAY}}",
            arguments = listOf(
                navArgument(EditorViewModel.NOTE_ID) { type = NavType.LongType },
                navArgument(EditorViewModel.DIARY_DAY) { type = NavType.LongType; defaultValue = 0L },
            ),
        ) {
            // dropUnlessResumed evita que um toque duplo feche também a lista.
            EditorScreen(onBack = dropUnlessResumed { navController.popBackStack() })
        }
    }
    // Depois do NavHost, que é quem define o destino inicial.
    LaunchedEffect(requestedRoute) {
        if (requestedRoute != null) {
            navController.navigate(requestedRoute) { popUpTo("list") }
            onRequestHandled()
        }
    }
}

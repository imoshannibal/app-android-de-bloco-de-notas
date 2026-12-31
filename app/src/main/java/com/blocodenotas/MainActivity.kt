package com.blocodenotas

import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.blocodenotas.ui.EditorScreen
import com.blocodenotas.ui.EditorViewModel
import com.blocodenotas.ui.NoteListScreen
import com.blocodenotas.ui.NotesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NotesTheme { NotesNavigation() }
        }
    }
}

@Composable
private fun NotesNavigation() {
    val navController = rememberNavController()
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
            )
        }
        composable(
            route = "editor/{${EditorViewModel.NOTE_ID}}",
            arguments = listOf(navArgument(EditorViewModel.NOTE_ID) { type = NavType.LongType }),
        ) {
            // dropUnlessResumed evita que um toque duplo feche também a lista.
            EditorScreen(onBack = dropUnlessResumed { navController.popBackStack() })
        }
    }
}

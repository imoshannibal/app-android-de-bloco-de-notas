package com.blocodenotas

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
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
    NavHost(navController, startDestination = "list") {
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

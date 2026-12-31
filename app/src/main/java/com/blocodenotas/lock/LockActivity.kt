package com.blocodenotas.lock

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.ui.NotesTheme
import kotlinx.coroutines.launch

/** Base das telas que mostram notas: enquanto o app está bloqueado, elas ficam ocultas. */
abstract class LockableActivity : ComponentActivity() {
    private val lock get() = (application as NotesApp).lock

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch { lock.enabled.collect(::hideFromRecents) }
    }

    override fun onStart() {
        super.onStart()
        lock.onEnter()
        val locked = lock.isLocked
        findViewById<View>(android.R.id.content).visibility = if (locked) View.INVISIBLE else View.VISIBLE
        if (locked) startActivity(Intent(this, LockActivity::class.java))
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) lock.onLeave()
    }

    /** A miniatura dos apps recentes também mostraria as notas. */
    private fun hideFromRecents(hide: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(!hide)
        } else {
            window.setFlags(if (hide) WindowManager.LayoutParams.FLAG_SECURE else 0, WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

/** Cobre o app e pede a digital, o rosto ou a senha do celular. */
class LockActivity : ComponentActivity() {
    private val lock get() = (application as NotesApp).lock

    private val confirm = registerForActivityResult(StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            lock.unlock()
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            NotesTheme {
                BackHandler { moveTaskToBack(true) }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(stringResource(R.string.notes_locked), style = MaterialTheme.typography.titleLarge)
                        Button(onClick = ::ask) { Text(stringResource(R.string.unlock)) }
                    }
                }
            }
        }
        if (savedInstanceState == null) ask()
    }

    private fun ask() {
        // Obsoleto em favor do BiometricPrompt, mas é o único que cobre do Android 8 ao atual
        // e já oferece a biometria cadastrada, com a senha como alternativa.
        @Suppress("DEPRECATION")
        val intent = getSystemService(KeyguardManager::class.java)
            .createConfirmDeviceCredentialIntent(getString(R.string.app_name), getString(R.string.unlock_reason))
        if (intent == null) {
            // A senha do celular foi removida: não há mais o que confirmar.
            lock.unlock()
            finish()
        } else {
            confirm.launch(intent)
        }
    }
}

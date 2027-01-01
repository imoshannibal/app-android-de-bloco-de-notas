package com.blocodenotas.reminder

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blocodenotas.R
import com.blocodenotas.ui.NotesTheme
import com.blocodenotas.ui.timeLabel

/** Tela do alarme, que aparece mesmo com o celular bloqueado. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val ringing by AlarmService.ringing.collectAsStateWithLifecycle()
            // Parou por aqui, pela notificação ou porque o tempo acabou.
            LaunchedEffect(ringing) { if (ringing == null) finishAndRemoveTask() }
            // Sair sem escolher deixaria o alarme tocando sem nada na tela.
            BackHandler {}
            NotesTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.safeDrawingPadding().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Column(
                            Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_alarm),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                remember { timeLabel(System.currentTimeMillis()) },
                                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 80.sp, lineHeight = 92.sp),
                            )
                            Spacer(Modifier.height(20.dp))
                            Text(
                                ringing?.title.orEmpty(),
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Button(
                            onClick = { AlarmService.stop(this@AlarmActivity) },
                            modifier = Modifier.fillMaxWidth().height(72.dp),
                        ) { Text(stringResource(R.string.stop), style = MaterialTheme.typography.titleLarge) }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { AlarmService.snooze(this@AlarmActivity) },
                            modifier = Modifier.fillMaxWidth().height(60.dp),
                        ) { Text(stringResource(R.string.snooze, AlarmService.SNOOZE_MINUTES)) }
                    }
                }
            }
        }
    }
}

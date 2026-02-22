package com.bazenga.eggtimer

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.CountDownTimer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// ─── Egg type enum ───────────────────────────────────────────────────────────

enum class EggType(val label: String, val minutes: Int) {
    SOFT("Soft", 5),
    MEDIUM("Medium", 7),
    HARD("Hard", 10);

    val totalSeconds: Long get() = minutes * 60L
}

// ─── UI state ────────────────────────────────────────────────────────────────

data class EggTimerUiState(
    val selectedEgg: EggType? = null,
    val remainingSeconds: Long? = null,
    val isRunning: Boolean = false,
    val isFinished: Boolean = false
) {
    val timerText: String
        get() = when {
            remainingSeconds != null -> {
                val m = remainingSeconds / 60
                val s = remainingSeconds % 60
                "%02d:%02d".format(m, s)
            }
            else -> "--:--"
        }

    val canStart: Boolean get() = selectedEgg != null && !isRunning && !isFinished
    val canPause: Boolean get() = isRunning
}

// ─── ViewModel ───────────────────────────────────────────────────────────────

class EggTimerViewModel : ViewModel() {

    private val _state = MutableStateFlow(EggTimerUiState())
    val state: StateFlow<EggTimerUiState> = _state.asStateFlow()

    private var countDownTimer: CountDownTimer? = null

    fun selectEgg(egg: EggType) {
        if (_state.value.isRunning) return          // ignore while running
        countDownTimer?.cancel()
        _state.value = EggTimerUiState(
            selectedEgg = egg,
            remainingSeconds = egg.totalSeconds,
            isRunning = false,
            isFinished = false
        )
    }

    fun start() {
        val current = _state.value
        val seconds = current.remainingSeconds ?: return
        if (current.isRunning || current.isFinished) return

        countDownTimer = object : CountDownTimer(seconds * 1000, 1000) {
            override fun onTick(millisUntilFinished: Long) {
                _state.value = _state.value.copy(
                    remainingSeconds = (millisUntilFinished + 500) / 1000,  // round
                    isRunning = true
                )
            }

            override fun onFinish() {
                _state.value = _state.value.copy(
                    remainingSeconds = 0,
                    isRunning = false,
                    isFinished = true
                )
                playBeep()
            }
        }.start()

        _state.value = _state.value.copy(isRunning = true)
    }

    fun pause() {
        countDownTimer?.cancel()
        _state.value = _state.value.copy(isRunning = false)
    }

    fun reset() {
        countDownTimer?.cancel()
        val egg = _state.value.selectedEgg
        _state.value = EggTimerUiState(
            selectedEgg = egg,
            remainingSeconds = egg?.totalSeconds,
            isRunning = false,
            isFinished = false
        )
    }

    private fun playBeep() {
        try {
            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            toneGen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 500)
            // release after tone duration
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                toneGen.release()
            }, 600)
        } catch (_: Exception) { /* silent fallback */ }
    }

    override fun onCleared() {
        super.onCleared()
        countDownTimer?.cancel()
    }
}

// ─── Activity ────────────────────────────────────────────────────────────────

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.White
            ) { innerPadding ->
                EggTimerScreen(modifier = Modifier.padding(innerPadding))
            }
        }
    }
}

// ─── Main screen composable ─────────────────────────────────────────────────

@Composable
fun EggTimerScreen(
    modifier: Modifier = Modifier,
    vm: EggTimerViewModel = viewModel()
) {
    val uiState by vm.state.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {

        // ── Title ────────────────────────────────────────────────────────
        Text(
            text = "Egg Timer",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black
        )

        Spacer(modifier = Modifier.height(48.dp))

        // ── Egg type buttons ─────────────────────────────────────────────
        Row(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            EggType.entries.forEachIndexed { index, egg ->
                if (index > 0) Spacer(modifier = Modifier.width(12.dp))
                EggButton(
                    egg = egg,
                    isSelected = uiState.selectedEgg == egg,
                    onClick = { vm.selectEgg(egg) }
                )
            }
        }

        Spacer(modifier = Modifier.height(56.dp))

        // ── Countdown display ────────────────────────────────────────────
        Text(
            text = uiState.timerText,
            fontSize = 72.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            letterSpacing = 4.sp
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ── "Your egg is ready!" message ─────────────────────────────────
        if (uiState.isFinished) {
            Text(
                text = "Your egg is ready!",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        }

        Spacer(modifier = Modifier.height(48.dp))

        // ── Control buttons ──────────────────────────────────────────────
        Row(
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Start
            ControlButton(
                label = "Start",
                enabled = uiState.canStart,
                onClick = { vm.start() }
            )
            Spacer(modifier = Modifier.width(12.dp))
            // Pause
            ControlButton(
                label = "Pause",
                enabled = uiState.canPause,
                onClick = { vm.pause() }
            )
            Spacer(modifier = Modifier.width(12.dp))
            // Reset
            ControlButton(
                label = "Reset",
                enabled = uiState.selectedEgg != null,
                onClick = { vm.reset() }
            )
        }
    }
}

// ─── Egg type button ─────────────────────────────────────────────────────────

@Composable
fun EggButton(egg: EggType, isSelected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)

    if (isSelected) {
        Button(
            onClick = onClick,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Black,
                contentColor = Color.White
            )
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = egg.label, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(text = "${egg.minutes} min", fontSize = 12.sp)
            }
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = shape,
            border = BorderStroke(1.5.dp, Color.Black),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color.White,
                contentColor = Color.Black
            )
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = egg.label, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(text = "${egg.minutes} min", fontSize = 12.sp)
            }
        }
    }
}

// ─── Control button ──────────────────────────────────────────────────────────

@Composable
fun ControlButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.5.dp, if (enabled) Color.Black else Color.LightGray),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White,
            contentColor = Color.Black,
            disabledContainerColor = Color.White,
            disabledContentColor = Color.LightGray
        )
    ) {
        Text(text = label, fontWeight = FontWeight.SemiBold)
    }
}
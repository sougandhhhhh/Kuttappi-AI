package com.daykeeper.reminder

import android.app.KeyguardManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlarmOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.daykeeper.R
import com.daykeeper.ui.components.GlassButton
import com.daykeeper.ui.theme.DayKeeperTheme
import com.daykeeper.ui.theme.KuttappiColors
import com.daykeeper.ui.theme.KuttappiType
import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Full-screen alarm ringing popup (shows over lock screen, rings alarm sound continuously,
 * vibrates continuously, and lets the user tap DISMISS like a standard alarm clock).
 */
class AlarmRingActivity : ComponentActivity() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var alarmId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        turnScreenOnAndUnlock()

        alarmId = intent.getLongExtra("alarm_id", -1L)
        val title = intent.getStringExtra("alarm_title") ?: "Kuttappi Alarm"
        val location = intent.getStringExtra("alarm_location").orEmpty()
        val eventTime = intent.getStringExtra("alarm_event_time").orEmpty()
        val soundEnabled = intent.getBooleanExtra("sound_enabled", true)
        val vibrateEnabled = intent.getBooleanExtra("vibrate_enabled", true)

        if (intent.getBooleanExtra("dismiss_only", false)) {
            dismissAlarm()
            return
        }

        val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isNormalRinger = (audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL) == AudioManager.RINGER_MODE_NORMAL
        val isSilentRinger = audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT

        // Respect silent/vibrate mode: always show popup, play sound ONLY in normal mode
        if (soundEnabled && isNormalRinger) startAlarmSound()
        if (vibrateEnabled && !isSilentRinger) startVibration()

        val nowTime = Clock.System.now().toLocalDateTime(TimeZone.of("Asia/Kolkata")).time
        val h12 = when {
            nowTime.hour == 0 -> 12
            nowTime.hour > 12 -> nowTime.hour - 12
            else -> nowTime.hour
        }
        val ampm = if (nowTime.hour >= 12) "PM" else "AM"
        val timeDisplay = eventTime.ifBlank { "%d:%02d %s".format(h12, nowTime.minute, ampm) }

        setContent {
            DayKeeperTheme(darkTheme = true) {
                AlarmRingScreen(
                    title = title,
                    location = location,
                    timeText = timeDisplay,
                    onDismiss = { dismissAlarm() }
                )
            }
        }
    }

    private fun turnScreenOnAndUnlock() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun startAlarmSound() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            mediaPlayer = MediaPlayer().apply {
                setDataSource(this@AlarmRingActivity, uri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                isLooping = true
                prepare()
                start()
            }
        }
    }

    private fun startVibration() {
        runCatching {
            val pattern = longArrayOf(0, 700, 350, 700, 350)
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        }
    }

    private fun dismissAlarm() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        if (alarmId != -1L) {
            NotificationManagerCompat.from(this).cancel(200_000 + alarmId.toInt())
        }
        finish()
    }

    override fun onDestroy() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        super.onDestroy()
    }
}

@Composable
private fun AlarmRingScreen(
    title: String,
    location: String,
    timeText: String,
    onDismiss: () -> Unit
) {
    val pulse by rememberInfiniteTransition(label = "ringPulse").animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulseScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E1B2E), Color(0xFF162C4A), Color(0xFF0A1422))
                )
            )
            .padding(horizontal = 24.dp, vertical = 48.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "KUTTAPPI ALARM",
                    style = KuttappiType.sectionHeading.copy(
                        color = Color(0xFF82C4FF),
                        letterSpacing = 2.sp
                    )
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = timeText,
                    fontSize = 56.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = title,
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                if (location.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = Color(0xFF82C4FF),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = location,
                            fontSize = 23.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD6ECFF),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            Image(
                painter = painterResource(id = R.drawable.mascot_speaking),
                contentDescription = "Kuttappi Alarm",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(210.dp)
                    .scale(pulse)
            )

            GlassButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp),
                shape = RoundedCornerShape(22.dp),
                containerColor = KuttappiColors.Error,
                isAccent = true,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AlarmOff,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "DISMISS ALARM",
                    color = Color.White,
                    style = KuttappiType.cardHeading.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                )
            }
        }
    }
}

package com.daykeeper.ui.voice

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daykeeper.R
import com.daykeeper.ui.components.GlassIconButton
import com.daykeeper.ui.components.glassBorder
import com.daykeeper.ui.components.glassGradient
import com.daykeeper.ui.theme.KuttappiColors
import com.daykeeper.ui.theme.KuttappiType
import com.daykeeper.ui.theme.LocalIsMalayalam

@Composable
fun VoiceScreen(
    hasUpdate: Boolean = false,
    onUpdateClick: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onEventSaved: () -> Unit = {},
    viewModel: VoiceViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshEnvironmentStatus()
        if (granted) viewModel.onMicPressed()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshEnvironmentStatus()
    }

    val isMl = LocalIsMalayalam.current
    val stateLabel = when (uiState.assistantState) {
        AssistantState.IDLE -> if (isMl) "സംസാരിക്കാൻ ടാപ്പ് ചെയ്യുക" else "Tap to speak"
        AssistantState.LISTENING -> if (isMl) "കേൾക്കുന്നു..." else "Listening..."
        AssistantState.PROCESSING -> if (isMl) "ചിന്തിക്കുന്നു..." else "Thinking..."
        AssistantState.SPEAKING -> if (isMl) "സംസാരിക്കുന്നു..." else "Speaking..."
        AssistantState.WAITING_FOR_RESPONSE -> if (isMl) "മറുപടി കേൾക്കാൻ തയ്യാറാണ്" else "Waiting for response"
        AssistantState.SUCCESS -> if (isMl) "ശരി, സെറ്റ് ചെയ്തു!" else "Done!"
        AssistantState.ERROR -> if (isMl) "ക്ഷമിക്കണം, വീണ്ടും ശ്രമിക്കാം" else "Sorry, please try again"
    }

    val accentColor by animateColorAsState(
        targetValue = when (uiState.assistantState) {
            AssistantState.IDLE -> MaterialTheme.colorScheme.primary
            AssistantState.LISTENING -> KuttappiColors.Listening
            AssistantState.PROCESSING -> KuttappiColors.Info
            AssistantState.SPEAKING -> KuttappiColors.Speaking
            AssistantState.WAITING_FOR_RESPONSE -> KuttappiColors.Warning
            AssistantState.SUCCESS -> KuttappiColors.Success
            AssistantState.ERROR -> KuttappiColors.Error
        },
        animationSpec = tween(280),
        label = "accentColor"
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Clean top bar: no title text, only optional mic-active dot + 2 icon toggles on the right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.CenterStart) {
                    if (uiState.assistantState == AssistantState.LISTENING ||
                        uiState.assistantState == AssistantState.WAITING_FOR_RESPONSE
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(KuttappiColors.Listening)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasUpdate) {
                        Box {
                            GlassIconButton(
                                onClick = onUpdateClick,
                                size = 40.dp,
                                containerColor = MaterialTheme.colorScheme.primary,
                                isAccent = true
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdateAlt,
                                    contentDescription = "Update available",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(KuttappiColors.Error)
                            )
                        }
                    }
                    GlassIconButton(
                        onClick = { viewModel.toggleLanguage() },
                        size = 40.dp,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = "Toggle language",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    GlassIconButton(
                        onClick = { viewModel.toggleTheme() },
                        size = 40.dp,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Icon(
                            imageVector = if (uiState.isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = "Toggle theme",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Full-focus mascot figure — NO box, NO black bg, NO shadow!
            KuttappiMascot(
                state = uiState.assistantState,
                amplitude = uiState.amplitude,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(vertical = 4.dp)
            )

            // Status label
            Text(
                text = stateLabel,
                style = KuttappiType.cardHeading.copy(
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onBackground
                ),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Compact live waveform
            VoiceWaveform(
                state = uiState.assistantState,
                amplitude = uiState.amplitude,
                color = accentColor,
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(34.dp)
            )

            val notice = when {
                !uiState.hasApiKey -> if (isMl) "local.properties-ൽ AI കീ ചേർത്തിട്ടില്ല" else "AI key missing in local.properties"
                uiState.statusHint != null -> uiState.statusHint
                !uiState.isMalayalamTtsAvailable && isMl -> "ഈ ഫോണിൽ മലയാളം ശബ്ദം ഇൻസ്റ്റാൾ ചെയ്തിട്ടില്ല"
                else -> null
            }
            if (notice != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = notice,
                    style = KuttappiType.caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom voice controls
            Row(
                modifier = Modifier.padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val showStop = uiState.assistantState != AssistantState.IDLE &&
                    uiState.assistantState != AssistantState.ERROR

                if (showStop) {
                    Surface(
                        onClick = { viewModel.onStopPressed() },
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(
                                elevation = 8.dp,
                                shape = CircleShape,
                                ambientColor = Color.Black.copy(alpha = 0.14f),
                                spotColor = Color.Black.copy(alpha = 0.14f)
                            ),
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = glassBorder(isAccent = false)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(glassGradient(MaterialTheme.colorScheme.surface, isAccent = false)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = "നിർത്തുക",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                Surface(
                    onClick = {
                        if (!uiState.hasRecordPermission) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            viewModel.onMicPressed()
                        }
                    },
                    modifier = Modifier
                        .size(72.dp)
                        .shadow(
                            elevation = 12.dp,
                            shape = CircleShape,
                            ambientColor = accentColor.copy(alpha = 0.35f),
                            spotColor = accentColor.copy(alpha = 0.38f)
                        ),
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = glassBorder(isAccent = true, width = 1.2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(glassGradient(accentColor, isAccent = true)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "കുട്ടാപ്പിയോട് സംസാരിക്കുക",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun KuttappiMascot(
    state: AssistantState,
    amplitude: Float,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "mascot")
    val breathe by transition.animateFloat(
        initialValue = 1f,
        targetValue = when (state) {
            AssistantState.LISTENING -> 1.04f
            AssistantState.SPEAKING -> 1.035f
            AssistantState.PROCESSING -> 1.025f
            AssistantState.SUCCESS -> 1.05f
            else -> 1.015f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (state) {
                    AssistantState.LISTENING -> 650
                    AssistantState.SPEAKING -> 500
                    AssistantState.PROCESSING -> 900
                    AssistantState.SUCCESS -> 700
                    else -> 2200
                },
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val drawableRes = when (state) {
        AssistantState.IDLE -> R.drawable.mascot_default
        AssistantState.LISTENING, AssistantState.WAITING_FOR_RESPONSE -> R.drawable.mascot_listening
        AssistantState.PROCESSING -> R.drawable.mascot_thinking
        AssistantState.SPEAKING -> R.drawable.mascot_speaking
        AssistantState.SUCCESS -> R.drawable.mascot_success
        AssistantState.ERROR -> R.drawable.mascot_error
    }

    val ampBoost = if (state == AssistantState.LISTENING) amplitude * 0.04f else 0f

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Crossfade(
            targetState = drawableRes,
            animationSpec = tween(220),
            label = "mascotCrossfade",
            modifier = Modifier.fillMaxSize()
        ) { resId ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = "Kuttappi mascot",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(breathe + ampBoost)
                )
            }
        }
    }
}

@Composable
private fun VoiceWaveform(
    state: AssistantState,
    amplitude: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "phase"
    )

    Canvas(modifier = modifier) {
        val barCount = 9
        val spacing = size.width / (barCount + 1)
        val centerY = size.height / 2f
        for (i in 0 until barCount) {
            val weight = 1f - kotlin.math.abs(i - barCount / 2).toFloat() / (barCount / 2f + 1f)
            val baseHeight = when (state) {
                AssistantState.LISTENING -> (0.25f + amplitude * 0.9f) * weight * (0.65f + ((i + phase * 3f) % 1f) * 0.35f)
                AssistantState.SPEAKING -> (0.35f + phase * 0.5f) * weight
                AssistantState.PROCESSING -> (0.25f + kotlin.math.abs(kotlin.math.sin((phase + i * 0.15f) * Math.PI)).toFloat() * 0.45f)
                AssistantState.WAITING_FOR_RESPONSE -> 0.18f + phase * 0.12f
                else -> 0.12f
            }
            val barH = (size.height * baseHeight).coerceIn(5f, size.height)
            val x = spacing * (i + 1)
            drawLine(
                color = color.copy(alpha = if (state == AssistantState.IDLE) 0.3f else 0.9f),
                start = Offset(x, centerY - barH / 2f),
                end = Offset(x, centerY + barH / 2f),
                strokeWidth = 7f,
                cap = StrokeCap.Round
            )
        }
    }
}

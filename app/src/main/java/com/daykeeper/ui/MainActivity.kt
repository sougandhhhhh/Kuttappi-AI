package com.daykeeper.ui

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import com.daykeeper.ui.components.GlassButton
import com.daykeeper.ui.components.glassBorder
import com.daykeeper.ui.components.glassGradient
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Upcoming
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daykeeper.BuildConfig
import com.daykeeper.updater.AppUpdateInfo
import com.daykeeper.updater.AppUpdateManager
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.daykeeper.sync.CloudSyncManager
import com.daykeeper.ui.calendar.CalendarScreen
import com.daykeeper.ui.event.EventFormScreen
import com.daykeeper.ui.theme.DayKeeperTheme
import com.daykeeper.ui.theme.KuttappiType
import com.daykeeper.ui.theme.LocalIsMalayalam
import com.daykeeper.ui.upcoming.UpcomingScreen
import com.daykeeper.ui.voice.VoiceScreen
import com.daykeeper.util.PreferencesManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

private data class KuttappiTab(
    val route: String,
    val labelEn: String,
    val labelMl: String,
    val icon: ImageVector
)

private val kuttappiTabs = listOf(
    KuttappiTab("ai", "Kuttappi AI", "കുട്ടാപ്പി AI", Icons.Filled.Mic),
    KuttappiTab("upcoming", "Upcoming", "വരാനിരിക്കുന്നത്", Icons.Filled.Upcoming),
    KuttappiTab("add", "Add", "ചേർക്കുക", Icons.Filled.AddCircle),
    KuttappiTab("calendar", "Calendar", "കലണ്ടർ", Icons.Filled.CalendarMonth)
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesManager: PreferencesManager

    @Inject
    lateinit var cloudSyncManager: CloudSyncManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        requestNotificationPermissionIfNeeded()
        setContent {
            val themeValue by preferencesManager.observeTheme().collectAsState(initial = 1)
            val language by preferencesManager.observeLanguage().collectAsState(initial = "en")
            val isMl = language == "ml"
            val darkTheme = themeValue == 2
            androidx.compose.runtime.CompositionLocalProvider(LocalIsMalayalam provides isMl) {
                DayKeeperTheme(darkTheme = darkTheme) {
                    var showIntro by remember { mutableStateOf(true) }
                    if (showIntro) {
                        KuttappiIntroScreen(onFinished = { showIntro = false })
                    } else {
                        KuttappiApp(cloudSyncManager = cloudSyncManager)
                    }
                }
            }
        }
    }
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    1001
                )
            }
        }
        // Request "Display over other apps" so the full-screen alarm pops up over any app or screen-off
        val prefs = getSharedPreferences("kuttappi_perm_prefs", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            !android.provider.Settings.canDrawOverlays(this) &&
            !prefs.getBoolean("asked_overlay", false)
        ) {
            prefs.edit().putBoolean("asked_overlay", true).apply()
            runCatching {
                val intent = android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        } else if (Build.VERSION.SDK_INT >= 34) {
            // On Android 14+ (API 34), full-screen alarm popups also require explicit approval
            val nm = getSystemService(android.app.NotificationManager::class.java)
            if (nm != null && !nm.canUseFullScreenIntent() && !prefs.getBoolean("asked_fsi", false)) {
                prefs.edit().putBoolean("asked_fsi", true).apply()
                runCatching {
                    val intent = android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        android.net.Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                }
            }
        }
    }
}

@Composable
fun KuttappiApp(cloudSyncManager: CloudSyncManager? = null) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isMl = LocalIsMalayalam.current

    var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var downloadedApkFile by remember { mutableStateOf<File?>(null) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun dismissUpdateDialog() {
        if (isDownloadingUpdate) {
            downloadJob?.cancel()
            downloadJob = null
            isDownloadingUpdate = false
            downloadProgress = 0f
            updateMessage = null
        }
        showUpdateDialog = false
    }

    // Live 4-device Neon Postgres sync (on launch + every 15s while open)
    LaunchedEffect(cloudSyncManager) {
        if (cloudSyncManager != null) {
            while (true) {
                cloudSyncManager.syncNow()
                delay(15_000L)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (cloudSyncManager != null) {
                    scope.launch { cloudSyncManager.syncNow() }
                }
                if (availableUpdate == null) {
                    scope.launch {
                        val found = AppUpdateManager.checkForUpdate()
                        if (found != null) {
                            availableUpdate = found
                            showUpdateDialog = true
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val activeUpdate = availableUpdate
    if (showUpdateDialog && activeUpdate != null) {
        val update = activeUpdate
        val currentVersion = BuildConfig.VERSION_NAME.substringBefore('-')
        AlertDialog(
            onDismissRequest = { dismissUpdateDialog() },
            title = {
                Text(
                    text = if (isMl) "പുതിയ അപ്‌ഡേറ്റ് ലഭ്യമാണ്" else "Update Available",
                    style = KuttappiType.cardHeading
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isMl) {
                            "പതിപ്പ് $currentVersion → ${update.versionName}"
                        } else {
                            "Version $currentVersion → ${update.versionName}"
                        },
                        style = KuttappiType.body.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    )
                    if (update.releaseNotes.isNotBlank()) {
                        Text(
                            text = update.releaseNotes,
                            style = KuttappiType.secondary,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isDownloadingUpdate) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${(downloadProgress * 100).toInt()}%",
                            style = KuttappiType.metadata
                        )
                    }
                    updateMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = KuttappiType.secondary.copy(color = MaterialTheme.colorScheme.error)
                        )
                    }
                }
            },
            confirmButton = {
                GlassButton(
                    enabled = !isDownloadingUpdate,
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        val readyFile = downloadedApkFile
                        if (readyFile != null && readyFile.exists()) {
                            val launched = AppUpdateManager.installApk(context, readyFile)
                            if (!launched) {
                                updateMessage = if (isMl) {
                                    "സെറ്റിംഗ്സിൽ ഇൻസ്റ്റാൾ ചെയ്യാനുള്ള അനുമതി നൽകിയിട്ട് വീണ്ടും 'ഇൻസ്റ്റാൾ' അമർത്തുക."
                                } else {
                                    "Allow 'Install unknown apps' in Settings, then tap Install again."
                                }
                            } else {
                                showUpdateDialog = false
                            }
                        } else {
                            isDownloadingUpdate = true
                            updateMessage = null
                            downloadProgress = 0f
                            downloadJob?.cancel()
                            downloadJob = scope.launch {
                                val result = AppUpdateManager.downloadApk(context, update) { progress ->
                                    downloadProgress = progress
                                }
                                isDownloadingUpdate = false
                                downloadJob = null
                                result.onSuccess { file ->
                                    downloadedApkFile = file
                                    val launched = AppUpdateManager.installApk(context, file)
                                    if (!launched) {
                                        updateMessage = if (isMl) {
                                            "സെറ്റിംഗ്സിൽ ഇൻസ്റ്റാൾ ചെയ്യാനുള്ള അനുമതി നൽകിയിട്ട് വീണ്ടും 'ഇൻസ്റ്റാൾ' അമർത്തുക."
                                        } else {
                                            "Allow 'Install unknown apps' in Settings, then tap Install again."
                                        }
                                    } else {
                                        showUpdateDialog = false
                                    }
                                }.onFailure { err ->
                                    if (err !is kotlinx.coroutines.CancellationException) {
                                        updateMessage = if (isMl) {
                                            "ഡൗൺലോഡ് പരാജയപ്പെട്ടു. വീണ്ടും ശ്രമിക്കുക."
                                        } else {
                                            err.message ?: "Download failed. Please try again."
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) {
                    Text(
                        text = when {
                            isDownloadingUpdate -> if (isMl) "ഡൗൺലോഡ്..." else "Downloading..."
                            downloadedApkFile != null -> if (isMl) "ഇൻസ്റ്റാൾ" else "Install"
                            else -> if (isMl) "അപ്‌ഡേറ്റ്" else "Update Now"
                        },
                        color = Color.White,
                        style = KuttappiType.buttonLabel
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { dismissUpdateDialog() }
                ) {
                    Text(if (isMl) "പിന്നീട്" else "Later")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            IosFloatingTabBar(
                currentRoute = currentRoute,
                onSelect = { route ->
                    navController.navigate(route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "ai",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("ai") {
                VoiceScreen(
                    hasUpdate = availableUpdate != null,
                    onUpdateClick = { showUpdateDialog = true },
                    onEventSaved = {
                        navController.navigate("upcoming") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable("upcoming") {
                UpcomingScreen(
                    onEditEvent = { eventId ->
                        navController.navigate("edit/$eventId")
                    }
                )
            }
            composable("add") {
                EventFormScreen(
                    eventId = null,
                    onSave = {
                        navController.navigate("upcoming") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onCancel = {
                        navController.navigate("ai") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onAddWithAi = {
                        navController.navigate("ai") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(
                route = "edit/{eventId}",
                arguments = listOf(navArgument("eventId") { type = NavType.LongType })
            ) { entry ->
                val eventId = entry.arguments?.getLong("eventId")
                EventFormScreen(
                    eventId = eventId,
                    onSave = {
                        navController.popBackStack()
                    },
                    onCancel = {
                        navController.popBackStack()
                    },
                    onAddWithAi = {
                        navController.navigate("ai") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable("calendar") {
                CalendarScreen(
                    onEventClick = { eventId ->
                        navController.navigate("edit/$eventId")
                    },
                    onAddClick = {
                        navController.navigate("add") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun KuttappiIntroScreen(onFinished: () -> Unit) {
    val logoScale = remember { Animatable(0.86f) }
    val logoAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(18f) }
    val barProgress = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    val infinite = rememberInfiniteTransition(label = "sleekIntro")
    val arcAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
        label = "arcAngle"
    )
    val glowPulse by infinite.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glowPulse"
    )

    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        launch { logoScale.animateTo(1f, tween(680, easing = FastOutSlowInEasing)) }
        delay(320)
        launch { titleAlpha.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        launch { titleOffsetY.animateTo(0f, tween(520, easing = FastOutSlowInEasing)) }
        launch { barProgress.animateTo(1f, tween(2100, easing = FastOutSlowInEasing)) }
        delay(2420)
        // Smooth, understated fade & subtle lift transition into the app (~3000ms total)
        launch { exitAlpha.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
        launch { exitScale.animateTo(1.03f, tween(260, easing = FastOutSlowInEasing)) }
        delay(260)
        onFinished()
    }

    val deepInk = Color(0xFF0F1E33)
    val mutedSlate = Color(0xFF64748B)
    val accentBlue = Color(0xFF007AFF)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .alpha(exitAlpha.value)
            .scale(exitScale.value)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFF5F8FC),
                        Color(0xFFEDF3FA)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        val minDim = minOf(maxWidth, maxHeight)
        val logoSize = (minDim * 0.44f).coerceIn(190.dp, 340.dp)
        val titleSize = (minDim.value * 0.088f).coerceIn(28f, 48f).sp
        val barWidth = (maxWidth * 0.30f).coerceIn(110.dp, 210.dp)

        // Soft ambient radial glow & ultra-thin rotating hairline arcs
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.44f)
            val baseR = size.minDimension * 0.32f

            // Whisper-soft breathing radial ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentBlue.copy(alpha = 0.09f),
                        Color(0xFF5AC8FA).copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = baseR * 2.0f * glowPulse
                ),
                radius = baseR * 2.0f * glowPulse,
                center = center
            )

            // Crisp minimal concentric hairline circles
            drawCircle(
                color = deepInk.copy(alpha = 0.045f),
                radius = baseR * 1.15f,
                center = center,
                style = Stroke(width = 1.2f)
            )
            drawCircle(
                color = deepInk.copy(alpha = 0.03f),
                radius = baseR * 1.46f,
                center = center,
                style = Stroke(width = 1.0f)
            )

            // Two subtle, slow-rotating hairline accent arcs
            val arcRect1 = androidx.compose.ui.geometry.Rect(
                center.x - baseR * 1.15f,
                center.y - baseR * 1.15f,
                center.x + baseR * 1.15f,
                center.y + baseR * 1.15f
            )
            drawArc(
                color = accentBlue.copy(alpha = 0.32f),
                startAngle = arcAngle,
                sweepAngle = 68f,
                useCenter = false,
                topLeft = arcRect1.topLeft,
                size = arcRect1.size,
                style = Stroke(width = 2.0f, cap = StrokeCap.Round)
            )
            val arcRect2 = androidx.compose.ui.geometry.Rect(
                center.x - baseR * 1.46f,
                center.y - baseR * 1.46f,
                center.x + baseR * 1.46f,
                center.y + baseR * 1.46f
            )
            drawArc(
                color = accentBlue.copy(alpha = 0.16f),
                startAngle = -arcAngle * 0.7f + 160f,
                sweepAngle = 52f,
                useCenter = false,
                topLeft = arcRect2.topLeft,
                size = arcRect2.size,
                style = Stroke(width = 1.5f, cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier.offset(y = (-14).dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = com.daykeeper.R.drawable.kuttappi_logo),
                contentDescription = "Kuttappi AI",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(logoSize)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Clean geometric sans-serif with normal letter spacing
            Text(
                text = "Kuttappi AI",
                fontFamily = FontFamily.SansSerif,
                fontSize = titleSize,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp,
                color = deepInk,
                modifier = Modifier
                    .offset(y = titleOffsetY.value.dp)
                    .alpha(titleAlpha.value)
            )
        }

        // Sleek minimal hairline progress bar at the bottom
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 58.dp)
                .width(barWidth)
                .height(2.5.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(deepInk.copy(alpha = 0.08f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(barProgress.value)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(accentBlue.copy(alpha = 0.65f), accentBlue)
                        )
                    )
            )
        }
    }
}

/**
 * Sleek frosted-glass floating iOS capsule tab bar with a smooth sliding glass window indicator.
 */
@Composable
private fun IosFloatingTabBar(
    currentRoute: String?,
    onSelect: (String) -> Unit
) {
    val effectiveRoute = if (currentRoute?.startsWith("edit/") == true) "add" else currentRoute
    val selectedIndex = kuttappiTabs.indexOfFirst { it.route == effectiveRoute }.coerceAtLeast(0)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .wrapContentHeight()
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(34.dp),
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.28f else 0.10f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.32f else 0.12f)
                ),
            shape = RoundedCornerShape(34.dp),
            color = Color.Transparent,
            border = glassBorder(isAccent = false, width = 1.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        glassGradient(
                            MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.90f else 0.92f),
                            isAccent = false
                        )
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                val tabWidth = maxWidth / kuttappiTabs.size
                val indicatorOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "slidingTabOffset"
                )

                // Soft, airy frosted glass sliding window behind the active tab
                Box(
                    modifier = Modifier.matchParentSize()
                ) {
                    Box(
                        modifier = Modifier
                            .offset(x = indicatorOffset)
                            .width(tabWidth)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = if (isDark) {
                                        listOf(
                                            Color(0xFF4DA3FF).copy(alpha = 0.24f),
                                            Color(0xFF4DA3FF).copy(alpha = 0.12f)
                                        )
                                    } else {
                                        listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
                                        )
                                    }
                                )
                            )
                            .border(
                                width = 0.8.dp,
                                brush = Brush.verticalGradient(
                                    colors = if (isDark) {
                                        listOf(
                                            Color.White.copy(alpha = 0.30f),
                                            Color(0xFF4DA3FF).copy(alpha = 0.14f)
                                        )
                                    } else {
                                        listOf(
                                            Color.White.copy(alpha = 0.85f),
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                        )
                                    }
                                ),
                                shape = RoundedCornerShape(26.dp)
                            )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    kuttappiTabs.forEach { tab ->
                        val selected = effectiveRoute == tab.route
                        val label = tab.labelEn
                        val activeColor = if (isDark) Color(0xFF82C4FF) else MaterialTheme.colorScheme.primary
                        val inactiveColor = if (isDark) Color(0xFFB8C4D4) else MaterialTheme.colorScheme.onSurfaceVariant
                        val contentColor by animateColorAsState(
                            targetValue = if (selected) activeColor else inactiveColor,
                            animationSpec = tween(180),
                            label = "tabColor"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(26.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelect(tab.route) }
                                )
                                .padding(horizontal = 4.dp, vertical = 9.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = label,
                                style = KuttappiType.metadata.copy(
                                    color = contentColor,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

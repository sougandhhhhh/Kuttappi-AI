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
            onDismissRequest = {
                if (!isDownloadingUpdate) showUpdateDialog = false
            },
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
                            scope.launch {
                                val result = AppUpdateManager.downloadApk(context, update) { progress ->
                                    downloadProgress = progress
                                }
                                isDownloadingUpdate = false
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
                                    updateMessage = if (isMl) {
                                        "ഡൗൺലോഡ് പരാജയപ്പെട്ടു. വീണ്ടും ശ്രമിക്കുക."
                                    } else {
                                        err.message ?: "Download failed. Please try again."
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
                    enabled = !isDownloadingUpdate,
                    onClick = { showUpdateDialog = false }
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
    val logoScale = remember { Animatable(0.55f) }
    val logoRotate = remember { Animatable(-8f) }
    val logoAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(26f) }
    val lineProgress = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "introLoop")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(6500, easing = LinearEasing)),
        label = "orbit"
    )
    val ripple by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "ripple"
    )
    val dotPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dotPulse"
    )

    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
        launch {
            logoScale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)
            )
        }
        launch {
            logoRotate.animateTo(
                0f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
            )
        }
        delay(260)
        launch { textAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
        launch { textOffsetY.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }
        delay(180)
        launch { lineProgress.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        delay(2560) // Total intro duration: 260 + 180 + 2560 = 3000ms (3 seconds)
        onFinished()
    }

    // Always light, crisp airy sky-white palette
    val bgBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFF9FBFF),
            Color(0xFFEDF4FF),
            Color(0xFFF6F8FC)
        )
    )
    val accentBlue = Color(0xFF007AFF)
    val deepInk = Color(0xFF10243E)
    val softCyan = Color(0xFF32ADE6)
    val warmCoral = Color(0xFFFF7A59)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.Center
    ) {
        // Animated geometric rings & orbiting accent dots
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height * 0.44f)
            val baseR = size.minDimension * 0.28f

            // Expanding subtle ripple rings
            drawCircle(
                color = accentBlue.copy(alpha = (1f - ripple) * 0.14f),
                radius = baseR + ripple * 135f,
                center = center,
                style = Stroke(width = 3f)
            )
            drawCircle(
                color = softCyan.copy(alpha = 0.14f),
                radius = baseR * 1.18f,
                center = center,
                style = Stroke(width = 2f)
            )
            drawCircle(
                color = accentBlue.copy(alpha = 0.08f),
                radius = baseR * 1.48f,
                center = center,
                style = Stroke(width = 1.5f)
            )

            // Orbiting vibrant dots
            val rad1 = Math.toRadians(orbitAngle.toDouble())
            val rad2 = Math.toRadians((orbitAngle + 145f).toDouble())
            val rad3 = Math.toRadians((orbitAngle + 255f).toDouble())
            drawCircle(
                color = accentBlue,
                radius = 9f,
                center = Offset(center.x + cos(rad1).toFloat() * baseR * 1.18f, center.y + sin(rad1).toFloat() * baseR * 1.18f)
            )
            drawCircle(
                color = warmCoral,
                radius = 7f,
                center = Offset(center.x + cos(rad2).toFloat() * baseR * 1.48f, center.y + sin(rad2).toFloat() * baseR * 1.48f)
            )
            drawCircle(
                color = softCyan,
                radius = 6f,
                center = Offset(center.x + cos(rad3).toFloat() * baseR * 1.18f, center.y + sin(rad3).toFloat() * baseR * 1.18f)
            )
        }

        Column(
            modifier = Modifier.offset(y = (-24).dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = com.daykeeper.R.drawable.kuttappi_logo),
                contentDescription = "Kuttappi AI",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(220.dp)
                    .scale(logoScale.value)
                    .rotate(logoRotate.value)
                    .alpha(logoAlpha.value)
            )

            Spacer(modifier = Modifier.height(22.dp))

            // Unique refined Serif display typography
            Text(
                text = "Kuttappi AI",
                fontFamily = FontFamily.Serif,
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                color = deepInk,
                modifier = Modifier
                    .offset(y = textOffsetY.value.dp)
                    .alpha(textAlpha.value)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Expanding stylish accent underline bar
            Canvas(
                modifier = Modifier
                    .size(width = 110.dp, height = 6.dp)
                    .alpha(textAlpha.value)
            ) {
                val half = (size.width * lineProgress.value) / 2f
                val cx = size.width / 2f
                drawLine(
                    brush = Brush.horizontalGradient(listOf(softCyan, accentBlue, warmCoral)),
                    start = Offset(cx - half, size.height / 2f),
                    end = Offset(cx + half, size.height / 2f),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Minimal 3-dot animated loading indicator at bottom
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 52.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(accentBlue, softCyan, warmCoral).forEachIndexed { i, color ->
                val phase = ((dotPulse + i * 0.33f) % 1f)
                val sz = (7f + phase * 4f).dp
                Box(
                    modifier = Modifier
                        .size(sz)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(color.copy(alpha = 0.45f + phase * 0.55f))
                )
            }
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

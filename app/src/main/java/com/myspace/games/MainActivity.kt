package com.myspace.games

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.background
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {
    /** يتغير حتى تنعاد قراءة حالة الصلاحيات. */
    private var refresh by mutableIntStateOf(0)

    private val binderListener = Shizuku.OnBinderReceivedListener { changed() }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ -> changed() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        setContent { Root(refresh) }
    }

    override fun onResume() {
        super.onResume()
        changed()
    }

    private fun changed() {
        runOnUiThread { refresh++ }
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderListener)
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }
}

fun toast(context: Context, text: String) =
    Toast.makeText(context, text, Toast.LENGTH_LONG).show()

@Composable
private fun Root(refresh: Int) {
    val context = LocalContext.current
    val store = remember { GameStore(context) }
    var accent by remember { mutableIntStateOf(store.accent()) }
    accentColor = accent

    val colors = darkColorScheme(
        primary = Color(accent),
        onPrimary = Color.White,
        secondaryContainer = Color(accent).copy(alpha = 0.35f),
        background = Color(0xFF0A0B10),
        surface = Color(0xFF12141C),
        surfaceVariant = Color(0xFF181A24)
    )
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize()) {
                val glow = Brush.linearGradient(
                    listOf(Color(accent).copy(alpha = 0.22f), Color.Transparent, Color.Transparent)
                )
                Box(Modifier.background(glow).safeDrawingPadding()) {
                    var splash by rememberSaveable { mutableStateOf(true) }
                    val firstTime = remember { !store.prefs.getBoolean("intro_seen", false) }
                    if (splash) Splash(firstTime) {
                        store.prefs.edit().putBoolean("intro_seen", true).apply()
                        splash = false
                    }
                    else App(refresh, store) { accent = store.accent() }
                }
            }
        }
    }
}

@Composable
private fun App(refresh: Int, store: GameStore, onThemeChanged: () -> Unit) {
    val context = LocalContext.current
    var page by remember {
        mutableIntStateOf(if (store.prefs.getBoolean("welcomed", false)) 0 else 2)
    }

    // إذا بقت الشاشة متغيرة من جلسة سابقة ترجع أول ما يصير Shizuku جاهز
    LaunchedEffect(refresh) {
        if (!OverlayService.running && Shell.ready()) Restore.all(context)
    }

    BackHandler(enabled = page != 0) { page = 0 }

    val pages = listOf(
        "الألعاب" to Icons.Filled.Home,
        "الجهاز" to Icons.Filled.Info,
        "الصلاحيات" to Icons.Filled.Build,
        "الإعدادات" to Icons.Filled.SettingsIcon,
        "القياسات" to Icons.Filled.Menu
    )

    Column(Modifier.fillMaxSize()) {
        // شريط علوي صغير حتى تاخذ الأغلفة الشاشة كلها
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("مساحة ألعابي", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            pages.forEachIndexed { i, (name, icon) ->
                IconButton(onClick = { page = i }) {
                    Icon(
                        icon, contentDescription = name,
                        tint = if (page == i) MaterialTheme.colorScheme.primary else Color.LightGray
                    )
                }
            }
            ShizukuChip(refresh)
            val battery = remember(refresh, page) { Tools.battery(context) }
            Text("${battery.level}%", fontSize = 12.sp, color = Color.LightGray)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (page) {
                0 -> LibraryScreen(refresh, store) {
                    toast(context, "امنح صلاحية الظهور فوق التطبيقات أولاً")
                    page = 2
                }
                1 -> DeviceScreen()
                2 -> SetupScreen(refresh) {
                    store.prefs.edit().putBoolean("welcomed", true).apply()
                    page = 0
                }
                4 -> SizesScreen(store)
                else -> SettingsScreen(store, onThemeChanged)
            }
        }
    }
}

/** حالة Shizuku بالشريط العلوي، والضغط يشغل أو يطلب السماح. */
@Composable
private fun ShizukuChip(refresh: Int) {
    val context = LocalContext.current
    val ready = remember(refresh) { Shell.ready() }
    TextButton(onClick = {
        if (ready) toast(context, "Shizuku شغال")
        else if (Shell.running()) Shell.requestPermission()
        else {
            val app = context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
            if (app != null) context.startActivity(app)
            else toast(context, "نزّل Shizuku أولاً من Google Play")
        }
    }) {
        Text(
            if (ready) "● Shizuku" else "○ شغّل Shizuku",
            color = if (ready) Color(0xFF55CC77) else Color(0xFFFFCC66),
            fontSize = 12.sp
        )
    }
}

/** يشغل جلسة اللعب ثم اللعبة. يرجع false إذا تنقص الصلاحية. */
fun play(context: Context, store: GameStore, pkg: String): Boolean {
    if (!Settings.canDrawOverlays(context)) return false
    context.startForegroundService(Intent(context, OverlayService::class.java).putExtra("pkg", pkg))
    if (!store.launch(pkg)) toast(context, "ما كدرت أشغل اللعبة")
    return true
}
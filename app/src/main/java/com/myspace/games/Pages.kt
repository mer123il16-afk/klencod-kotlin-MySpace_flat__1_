package com.myspace.games

import android.Manifest
import android.app.NotificationManager
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DeviceScreen() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1500)
            tick++
        }
    }
    val memory = remember(tick) { Tools.memory(context) }
    val storage = remember(tick) { Tools.storage() }
    val battery = remember(tick) { Tools.battery(context) }
    val hz = remember(tick) { Math.round(Tools.display(context).refreshRate) }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("حالة الجهاز", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Ring("الذاكرة", memory.percent, "${Tools.gb(memory.used)} / ${Tools.gb(memory.total)}")
            Ring("التخزين", storage.percent, "${Tools.gb(storage.used)} / ${Tools.gb(storage.total)}")
            Ring(
                "البطارية", battery.level,
                "${battery.temp}°C" + if (battery.charging) " • تشحن" else ""
            )
        }
        Text("${Build.MANUFACTURER} ${Build.MODEL}  •  أندرويد ${Build.VERSION.RELEASE}  •  ${hz}Hz")
        if (battery.temp >= 42) {
            Text("حرارة الجهاز عالية، ريّح الموبايل شوية.", color = Color(0xFFFF7777))
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { Tools.clean(context) { toast(context, it) } },
            enabled = Shell.ready()
        ) { Text("تنظيف الخلفية") }
        if (!Shell.ready()) Text("التنظيف يحتاج Shizuku", color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
private fun Ring(name: String, percent: Int, detail: String) {
    val value by animateFloatAsState(percent / 100f, label = name)
    val accent = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val stroke = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
                drawArc(Color(0xFF232634), 135f, 270f, useCenter = false, style = stroke)
                drawArc(accent, 135f, 270f * value, useCenter = false, style = stroke)
            }
            Text("$percent%", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Text(name)
        Text(detail, color = Color.Gray, fontSize = 12.sp)
    }
}

@Composable
fun SettingsScreen(store: GameStore, onThemeChanged: () -> Unit) {
    val prefs = store.prefs
    var advanced by remember { mutableStateOf(prefs.getBoolean("advanced", false)) }
    var hud by remember { mutableStateOf(prefs.getBoolean("hud", false)) }
    var breaks by remember { mutableIntStateOf(prefs.getInt("break_minutes", 45)) }
    var size by remember { mutableFloatStateOf(prefs.getInt("bubble_size", 48).toFloat()) }
    var alpha by remember { mutableFloatStateOf(prefs.getInt("bubble_alpha", 80).toFloat()) }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("الإعدادات", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("لون الواجهة")
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            ACCENTS.forEachIndexed { i, color ->
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color(color))
                        .clickable { prefs.edit().putInt("accent", i).apply(); onThemeChanged() },
                    contentAlignment = Alignment.Center
                ) { if (prefs.getInt("accent", 0) == i) Text("✓", color = Color.White) }
            }
        }
        Text("حجم الدائرة العائمة: ${size.toInt()}")
        Slider(size, { size = it }, valueRange = 32f..80f, onValueChangeFinished = {
            prefs.edit().putInt("bubble_size", size.toInt()).apply()
        })
        Text("وضوح الدائرة: ${alpha.toInt()}%")
        Slider(alpha, { alpha = it }, valueRange = 30f..100f, onValueChangeFinished = {
            prefs.edit().putInt("bubble_alpha", alpha.toInt()).apply()
        })
        Toggle("شريط القراءات فوق اللعبة", hud) {
            hud = it
            prefs.edit().putBoolean("hud", it).apply()
        }
        Toggle("الوضع المتقدم (تحكم يدوي بالعرض والكثافة)", advanced) {
            advanced = it
            prefs.edit().putBoolean("advanced", it).apply()
        }
        WallpaperCard()
        KeepList(store)
        TextButton(onClick = {
            breaks = when (breaks) { 0 -> 30; 30 -> 45; 45 -> 60; else -> 0 }
            prefs.edit().putInt("break_minutes", breaks).apply()
        }) { Text(if (breaks == 0) "تذكير الاستراحة: متوقف" else "تذكير الاستراحة: كل $breaks دقيقة") }
    }
}

@Composable
private fun WallpaperCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun change(done: String, action: (WallpaperManager) -> Unit) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    action(WallpaperManager.getInstance(context))
                    true
                } catch (e: Exception) {
                    false
                }
            }
            toast(context, if (ok) done else "ما كدرت أغير الخلفية")
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) change("تغيرت خلفية الموبايل") { manager ->
            context.contentResolver.openInputStream(uri)!!.use { manager.setStream(it) }
        }
    }
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text("خلفية الموبايل", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "خلفيتك الحالية ما أكدر أحفظها. زر الأصلية يرجع خلفية الشركة.",
                color = Color.Gray, fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { pick.launch("image/*") }) { Text("اختار صورة") }
                OutlinedButton(onClick = { change("رجعت الخلفية الأصلية") { it.clear() } }) {
                    Text("الأصلية")
                }
            }
        }
    }
}

@Composable
private fun KeepList(store: GameStore) {
    var open by remember { mutableStateOf(false) }
    var kept by remember { mutableStateOf(store.prefs.getStringSet("keep", emptySet())!!.toSet()) }
    TextButton(onClick = { open = true }) { Text("تطبيقات ما تنغلق بوضع التركيز (${kept.size})") }
    if (!open) return
    val apps = remember { store.installedApps() }
    fun flip(pkg: String) {
        kept = if (pkg in kept) kept - pkg else kept + pkg
        store.prefs.edit().putStringSet("keep", kept).apply()
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("خليها شغالة") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                apps.forEach { app ->
                    Row(
                        Modifier.fillMaxWidth().clickable { flip(app.pkg) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = app.pkg in kept, onCheckedChange = { flip(app.pkg) })
                        Text(app.name)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { open = false }) { Text("تم") } }
    )
}

@Composable
fun SetupScreen(refresh: Int, onDone: () -> Unit) {
    val context = LocalContext.current

    // قراءة الحالة من جديد كل ما تغير refresh
    val overlay = remember(refresh) { Settings.canDrawOverlays(context) }
    val dnd = remember(refresh) {
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .isNotificationPolicyAccessGranted
    }
    val notifications = remember(refresh) {
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }
    val shizukuRunning = remember(refresh) { Shell.running() }
    val shizuku = remember(refresh) { Shell.ready() }

    fun open(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            toast(context, "افتحها يدوياً من إعدادات الموبايل")
        }
    }
    val self = Uri.parse("package:${context.packageName}")

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Text("الصلاحيات", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Step("الظهور فوق التطبيقات", "حتى تطلع الدائرة فوق اللعبة. ضرورية.", overlay) {
            open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, self))
        }
        Step("الإشعارات", "حتى يظهر زر استرجاع الشاشة.", notifications) {
            if (Build.VERSION.SDK_INT >= 33) {
                (context as ComponentActivity).requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2
                )
            }
        }
        Step("عدم الإزعاج", "لمنع الإشعارات وقت اللعب. اختيارية.", dnd) {
            open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
        Step(
            "Shizuku",
            "للمنظور واللقطة والتسجيل والتنظيف. مجاني وبدون روت:\n" +
                "1. نزّل Shizuku من Google Play.\n" +
                "2. فعّل خيارات المطور (اضغط رقم الإصدار 7 مرات).\n" +
                "3. فعّل التصحيح اللاسلكي (أندرويد 11+).\n" +
                "4. داخل Shizuku اختار الإقران ثم التشغيل.\n" +
                "5. ارجع هنا واضغط سماح. تعيده بعد كل إعادة تشغيل للموبايل.",
            shizuku
        ) {
            if (shizukuRunning) Shell.requestPermission()
            else open(
                context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                    ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
            )
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("تم") }
    }
}

@Composable
private fun Step(title: String, text: String, done: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(14.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(text, color = Color.Gray)
            if (done) Text("✓ مفعّلة", color = Color(0xFF55CC77))
            else Button(onClick = onClick) { Text("سماح") }
        }
    }
}

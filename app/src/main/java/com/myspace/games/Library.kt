package com.myspace.games

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val Gold = Color(0xFFFFC94D)
private val CardBg = Color(0xCC181A24)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(refresh: Int, store: GameStore, onNeedPermission: () -> Unit) {
    val context = LocalContext.current
    val apps = remember(refresh) { store.installedApps() }
    var version by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<AppInfo?>(null) }
    var coverFor by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val chooseCover = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && coverFor.isNotEmpty()) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            store.setCover(coverFor, uri.toString())
            version++
        }
    }

    if (picking) {
        BackHandler { picking = false }
        Picker(apps.filter { it.pkg !in store.saved() }, onBack = { picking = false }) {
            store.add(it.pkg)
            version++
            picking = false
        }
        return
    }

    // المفضلة أولاً ثم آخر ما لعبت
    val games = remember(apps, version, refresh) {
        val saved = store.saved()
        apps.filter { it.pkg in saved }.sortedWith(
            compareByDescending<AppInfo> { store.stats(it.pkg).favorite }
                .thenByDescending { store.stats(it.pkg).lastPlayed }
        )
    }

    /** البطاقة الأقرب لمنتصف الشاشة هي المختارة. */
    val centered by remember {
        derivedStateOf {
            val info = list.layoutInfo
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - middle) }?.index ?: 0
        }
    }
    val current = games.getOrNull(centered)

    Box(Modifier.fillMaxSize()) {
        Crossfade(targetState = current, animationSpec = tween(450), label = "bg") { game ->
            if (game != null) {
                val cover = rememberCover(remember(game.pkg, version) { store.cover(game.pkg) })
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (cover != null) 0.55f else 0.16f }) {
                    if (cover != null) {
                        Image(cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Box(Modifier.align(Alignment.CenterEnd)) { AppIcon(game.icon, 320.dp) }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE0A0B10)))
            )
        )

        Column(Modifier.fillMaxSize().padding(vertical = 6.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val cardWidth = 118.dp
                val side = ((maxWidth - cardWidth) / 2).coerceAtLeast(0.dp)
                LazyRow(
                    state = list,
                    flingBehavior = rememberSnapFlingBehavior(list),
                    contentPadding = PaddingValues(horizontal = side),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(games.size + 1) { index ->
                        val game = games.getOrNull(index)
                        val selected = index == centered
                        val scale by animateFloatAsState(if (selected) 1.12f else 0.88f, label = "scale")
                        Box(
                            Modifier.width(cardWidth).fillMaxHeight(0.82f).heightIn(max = 180.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = if (selected) 1f else 0.65f
                                }
                                .clip(RoundedCornerShape(16.dp))
                                .background(CardBg)
                                .border(
                                    2.dp,
                                    if (selected) Color.White else Color.Transparent,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    if (game == null) picking = true
                                    else scope.launch { list.animateScrollToItem(index) }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (game == null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.Add, contentDescription = null, Modifier.size(42.dp))
                                    Text("إضافة لعبة")
                                }
                            } else {
                                val cover = rememberCover(
                                    remember(game.pkg, version) { store.cover(game.pkg) }
                                )
                                if (cover != null) {
                                    Image(cover, game.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                } else {
                                    AppIcon(game.icon, 82.dp)
                                }
                            }
                        }
                    }
                }
            }

            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                if (current == null) {
                    Text("اسحب واختار، أو أضف لعبة جديدة", color = Color.Gray)
                    Button(onClick = { picking = true }) { Text("إضافة لعبة") }
                } else {
                    val stats = remember(current.pkg, version, refresh) { store.stats(current.pkg) }
                    Text(
                        current.name, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    val last = if (stats.lastPlayed == 0L) "ما لعبتها بعد"
                    else DateUtils.getRelativeTimeSpanString(stats.lastPlayed).toString()
                    Text(
                        "$last  •  ${Tools.duration(stats.seconds)}  •  ${stats.sessions} جلسة",
                        color = Color.LightGray, fontSize = 12.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = {
                            if (!play(context, store, current.pkg)) onNeedPermission()
                        }) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Text("تشغيل", fontSize = 17.sp)
                        }
                        TextButton(onClick = { editing = current }) { Text("التفاصيل") }
                        TextButton(onClick = {
                            coverFor = current.pkg
                            chooseCover.launch(arrayOf("image/*"))
                        }) { Text("تغيير الغلاف") }
                        if (store.cover(current.pkg) != null) {
                            TextButton(onClick = { store.clearCover(current.pkg); version++ }) {
                                Text("الغلاف الأصلي")
                            }
                        }
                        IconButton(onClick = { store.toggleFavorite(current.pkg); version++ }) {
                            Icon(
                                Icons.Filled.Star, contentDescription = "المفضلة",
                                tint = if (stats.favorite) Gold else Color.Gray
                            )
                        }
                    }
                }
            }
        }
    }

    editing?.let { game ->
        GameDialog(game, store, onClose = { editing = null; version++ }) {
            store.remove(game.pkg)
            editing = null
            version++
        }
    }
}

/** يحمّل صورة الغلاف بحجم صغير بالخلفية. */
@Composable
private fun rememberCover(uri: String?): ImageBitmap? {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, uri) {
        value = if (uri == null) null else withContext(Dispatchers.IO) {
            try {
                val parsed = Uri.parse(uri)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(parsed)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (bounds.outWidth / sample > 1280 || bounds.outHeight / sample > 1280) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(parsed)?.use {
                    BitmapFactory.decodeStream(it, null, options)
                }?.asImageBitmap()
            } catch (e: Exception) {
                null
            }
        }
    }
    return image
}

@Composable
private fun GameDialog(game: AppInfo, store: GameStore, onClose: () -> Unit, onRemove: () -> Unit) {
    var config by remember(game.pkg) { mutableStateOf(store.config(game.pkg)) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(game.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        config = config.copy(dnd = true, maxHz = true, clean = true)
                    }) { Text("وضع التنافس") }
                    OutlinedButton(onClick = {
                        config = config.copy(dnd = false, maxHz = false, clean = false, mode = 0, perf = 0, focus = false)
                    }) { Text("الوضع العادي") }
                }
                Toggle("منع الإشعارات", config.dnd) { config = config.copy(dnd = it) }
                Toggle("أعلى نسبة تحديث (Shizuku)", config.maxHz) { config = config.copy(maxHz = it) }
                Toggle("تنظيف الخلفية عند التشغيل (Shizuku)", config.clean) {
                    config = config.copy(clean = it)
                }
                Toggle("وضع التركيز: إغلاق كل التطبيقات (Shizuku)", config.focus) {
                    config = config.copy(focus = it)
                }
                Text(
                    "المغلقة ما توصلك رسائلها وتتلغي منبهاتها لحد ما تفتحها. استثنِ المهم من الإعدادات.",
                    color = Color.Gray, fontSize = 12.sp
                )
                Toggle("علامة تصويب (قد تكون ممنوعة)", config.crosshair) {
                    config = config.copy(crosshair = it)
                }
                Text("وضع السلاسة للأجهزة الضعيفة (Shizuku)")
                PERF_NAMES.forEachIndexed { i, name ->
                    Row(
                        Modifier.fillMaxWidth().clickable { config = config.copy(perf = i) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = config.perf == i, onClick = { config = config.copy(perf = i) })
                        Text(name)
                    }
                }
                Text("المنظور عند التشغيل (Shizuku)")
                MODE_NAMES.forEachIndexed { i, name ->
                    Row(
                        Modifier.fillMaxWidth().clickable { config = config.copy(mode = i) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = config.mode == i, onClick = { config = config.copy(mode = i) })
                        Text(name)
                    }
                }
                Text(
                    "تغيير المنظور قد تمنعه قوانين بعض الألعاب، وقد تظهر حواف سوداء.",
                    color = Color.Gray, fontSize = 12.sp
                )
                OutlinedTextField(
                    value = config.note,
                    onValueChange = { config = config.copy(note = it) },
                    label = { Text("ملاحظاتك") }
                )
            }
        },
        confirmButton = {
            Button(onClick = { store.save(game.pkg, config); onClose() }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onRemove) { Text("إزالة من المكتبة") } }
    )
}

@Composable
fun Toggle(name: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun Picker(apps: List<AppInfo>, onBack: () -> Unit, onPick: (AppInfo) -> Unit) {
    var search by remember { mutableStateOf("") }
    val shown = apps.filter { it.name.contains(search.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("ابحث عن لعبة") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onBack) { Text("رجوع") }
        }
        LazyColumn {
            items(shown, key = { it.pkg }) { app ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(app) }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(app.icon, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(app.name)
                }
            }
        }
    }
}

@Composable
private fun AppIcon(icon: Drawable, size: Dp) {
    val bitmap = remember(icon) {
        val b = android.graphics.Bitmap.createBitmap(192, 192, android.graphics.Bitmap.Config.ARGB_8888)
        icon.setBounds(0, 0, 192, 192)
        icon.draw(android.graphics.Canvas(b))
        b.asImageBitmap()
    }
    Image(bitmap, contentDescription = null, modifier = Modifier.size(size))
}

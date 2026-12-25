package com.myspace.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun SizesScreen(store: GameStore) {
    val context = LocalContext.current
    val physical = remember {
        val mode = Tools.display(context).mode
        Size(mode.physicalWidth, mode.physicalHeight)
    }
    var selected by remember { mutableIntStateOf(3) }
    var short by remember { mutableFloatStateOf(100f) }
    var long by remember { mutableFloatStateOf(70f) }
    var testing by remember { mutableStateOf<Size?>(null) }
    val slot = selected - MODE_RATIOS.size

    fun choose(index: Int) {
        selected = index
        if (index >= MODE_RATIOS.size) {
            val saved = store.slot(index - MODE_RATIOS.size)
            short = saved.first.toFloat()
            long = saved.second.toFloat()
        }
    }

    val result = when {
        selected == 0 -> physical
        slot < 0 -> Screen.preset(physical, MODE_RATIOS[selected])
        else -> Screen.custom(physical, short.roundToInt(), long.roundToInt())
    }

    Row(Modifier.fillMaxSize().padding(12.dp)) {
        Column(Modifier.width(150.dp).verticalScroll(rememberScrollState())) {
            MODE_NAMES.forEachIndexed { i, name ->
                Row(
                    Modifier.fillMaxWidth().clickable { choose(i) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected == i, onClick = { choose(i) })
                    Text(name, fontSize = 13.sp)
                }
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("معاينة تقريبية", fontWeight = FontWeight.Bold)
            Preview(physical, result)
            Text("الأبعاد: $result  •  الأصلي: $physical", fontSize = 12.sp, color = Color.Gray)
            if (slot >= 0) {
                Text("العرض القصير: ${short.roundToInt()}%")
                Slider(short, { short = it }, valueRange = 60f..100f)
                Text("العرض الطويل: ${long.roundToInt()}%")
                Slider(long, { long = it }, valueRange = 50f..100f)
                Button(onClick = {
                    store.saveSlot(slot, short.roundToInt(), long.roundToInt())
                    toast(context, "انحفظ ${MODE_NAMES[selected]}، اختاره من ملف اللعبة")
                }) { Text("حفظ القياس") }
            }
            OutlinedButton(
                enabled = Shell.ready() && selected != 0 && testing == null,
                onClick = {
                    Restore.apply(context, result, null) { ok, out ->
                        if (ok) testing = result else toast(context, "الجهاز رفض: $out")
                    }
                }
            ) { Text("جرّبه على الشاشة 10 ثواني") }
            if (!Shell.ready()) Text("التجربة تحتاج Shizuku", fontSize = 12.sp, color = Color.Gray)
        }
    }

    if (testing != null) {
        var left by remember { mutableIntStateOf(10) }
        LaunchedEffect(Unit) {
            while (left > 0) {
                delay(1000)
                left--
            }
            testing = null
        }
        // ترجع الشاشة بأي طريقة انسدت بيها التجربة
        DisposableEffect(Unit) { onDispose { Restore.screen(context) } }
        AlertDialog(
            onDismissRequest = { testing = null },
            title = { Text("تجربة القياس") },
            text = { Text("ترجع الشاشة خلال $left") },
            confirmButton = { Button(onClick = { testing = null }) { Text("رجّع هسه") } }
        )
    }
}

/** يرسم شاشة الموبايل بالعرض وداخلها المساحة الجديدة مع الحواف السوداء. */
@Composable
private fun Preview(physical: Size, result: Size) {
    val phone = max(physical.width, physical.height).toFloat() / min(physical.width, physical.height)
    val view = max(result.width, result.height).toFloat() / min(result.width, result.height)
    Canvas(Modifier.padding(8.dp).height(140.dp).aspectRatio(phone)) {
        drawRect(Color.Black)
        var w = size.height * view
        var h = size.height
        if (w > size.width) {
            w = size.width
            h = w / view
        }
        val x = (size.width - w) / 2
        val y = (size.height - h) / 2
        drawRect(Color(0xFF5BA4E5), Offset(x, y), androidx.compose.ui.geometry.Size(w, h * 0.55f))
        drawRect(Color(0xFFC9A45C), Offset(x, y + h * 0.55f), androidx.compose.ui.geometry.Size(w, h * 0.45f))
        drawRect(
            Color(0xFF8C4A2F), Offset(x + w * 0.62f, y + h * 0.3f),
            androidx.compose.ui.geometry.Size(w * 0.25f, h * 0.35f)
        )
        drawCircle(Color(0xFF2E3A46), h * 0.09f, Offset(x + w / 2, y + h * 0.62f))
        drawRect(
            Color(0xFF2E3A46), Offset(x + w / 2 - h * 0.09f, y + h * 0.68f),
            androidx.compose.ui.geometry.Size(h * 0.18f, h * 0.22f)
        )
        drawCircle(Color.White, h * 0.03f, Offset(x + w * 0.1f, y + h * 0.82f))
        drawCircle(Color.White, h * 0.03f, Offset(x + w * 0.9f, y + h * 0.82f))
    }
}

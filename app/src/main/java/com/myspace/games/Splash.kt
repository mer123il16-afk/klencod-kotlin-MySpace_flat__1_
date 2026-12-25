package com.myspace.games

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

const val DEVELOPER = "مهند العايدي"

/**
 * مقدمة متحركة مرسومة بالكود. أول دخول تكون أطول وتعرض اسم المطور،
 * وبعدها مقدمة قصيرة بدون الاسم. ما تتخطى.
 */
@Composable
fun Splash(firstTime: Boolean, done: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(if (firstTime) 2800 else 1600, easing = LinearEasing))
        done()
    }
    val loop = rememberInfiniteTransition(label = "intro")
    val spin by loop.animateFloat(
        0f, 360f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "spin"
    )
    val pulse by loop.animateFloat(
        0.92f, 1.08f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse"
    )
    val accent = MaterialTheme.colorScheme.primary
    val time = progress.value

    /** جزء من الزمن بين نقطتين، من 0 إلى 1. */
    fun stage(from: Float, to: Float) = ((time - from) / (to - from)).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize()) {
        // نجوم تطير من المركز
        Canvas(Modifier.fillMaxSize()) {
            val reach = size.maxDimension * 0.6f
            for (i in 0 until 70) {
                val angle = i * 2.39996f
                val travel = (time * (1.5f + i % 5 * 0.4f) + i * 0.137f) % 1f
                val distance = travel * reach
                val point = Offset(center.x + cos(angle) * distance, center.y + sin(angle) * distance)
                val color = if (i % 3 == 0) Color.White else accent
                drawCircle(color.copy(alpha = travel * 0.8f), 1.dp.toPx() + travel * 2.dp.toPx(), point)
            }
            drawCircle(
                Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent)),
                radius = size.minDimension * 0.55f * pulse
            )
        }

        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Canvas(Modifier.size(150.dp)) {
                val appear = stage(0f, 0.35f)
                val line = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
                for (i in 0 until 3) {
                    drawArc(accent, spin + i * 120f, 70f * appear, useCenter = false, style = line)
                }
                scale(appear * pulse) {
                    // يد تحكم
                    val w = size.width
                    val h = size.height
                    drawRoundRect(
                        accent, Offset(w * 0.2f, h * 0.36f),
                        androidx.compose.ui.geometry.Size(w * 0.6f, h * 0.3f),
                        CornerRadius(h * 0.15f)
                    )
                    val thick = w * 0.04f
                    drawLine(Color.White, Offset(w * 0.3f, h * 0.51f), Offset(w * 0.42f, h * 0.51f), thick, StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.36f, h * 0.45f), Offset(w * 0.36f, h * 0.57f), thick, StrokeCap.Round)
                    drawCircle(Color.White, w * 0.028f, Offset(w * 0.63f, h * 0.47f))
                    drawCircle(Color.White, w * 0.028f, Offset(w * 0.69f, h * 0.55f))
                }
            }
            Spacer(Modifier.height(14.dp))
            val title = stage(0.2f, 0.5f)
            Text(
                "مساحة ألعابي", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.graphicsLayer {
                    alpha = title
                    translationY = (1f - title) * 60f
                }
            )
            if (firstTime) {
                val credit = stage(0.45f, 0.7f)
                Column(
                    Modifier.graphicsLayer {
                        alpha = credit
                        scaleX = 0.7f + 0.3f * credit
                        scaleY = 0.7f + 0.3f * credit
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("تطوير", fontSize = 13.sp, color = Color.LightGray)
                    Text(DEVELOPER, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = accent)
                }
            }
            Spacer(Modifier.height(16.dp))
            LinearProgressIndicator(progress = { time }, modifier = Modifier.width(220.dp))
        }
    }
}

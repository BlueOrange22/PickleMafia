package com.picklemafia.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private data class MapRoom(
    val id: String,
    val label: String,
    val bounds: Rect,
    val floorColor: Color,
    val tileAccentColor: Color
)

// World coordinates: 900 x 900 cross-shaped Goose-Goose-Duck style 5-room map
private val WORLD_ROOMS = listOf(
    MapRoom("plaza", "🏠 광장", Rect(300f, 300f, 600f, 600f), Color(0xFFE9E0C9), Color(0xFFDCD1B4)),
    MapRoom("hospital", "🏥 병원", Rect(300f, 20f, 600f, 240f), Color(0xFFD5EFEA), Color(0xFFC1E3DC)),
    MapRoom("alley", "🌙 뒷골목", Rect(300f, 660f, 600f, 880f), Color(0xFF424B5E), Color(0xFF363E4F)),
    MapRoom("office", "🔍 사무소", Rect(20f, 300f, 240f, 600f), Color(0xFFDCC3A1), Color(0xFFCEB28C)),
    MapRoom("library", "📚 도서관", Rect(660f, 300f, 880f, 600f), Color(0xFFD9C7D8), Color(0xFFC9B3C8))
)

// Corridors connecting Plaza to the 4 outer rooms
private val WORLD_CORRIDORS = listOf(
    Rect(410f, 220f, 490f, 320f),
    Rect(410f, 580f, 490f, 680f),
    Rect(220f, 410f, 320f, 490f),
    Rect(580f, 410f, 680f, 490f)
)

private val WALKABLE_RECTS: List<Rect> = WORLD_ROOMS.map { it.bounds } + WORLD_CORRIDORS

private fun isWalkable(x: Float, y: Float, radius: Float): Boolean {
    val points = listOf(
        Offset(x - radius, y - radius),
        Offset(x + radius, y - radius),
        Offset(x - radius, y + radius),
        Offset(x + radius, y + radius)
    )
    return points.all { pt ->
        WALKABLE_RECTS.any { rect -> rect.contains(pt) }
    }
}

private fun currentRoomName(x: Float, y: Float): String {
    val pt = Offset(x, y)
    WORLD_ROOMS.firstOrNull { it.bounds.contains(pt) }?.let { return it.label }
    return "🚪 복도"
}

@Composable
fun MafiaMapPlayArea(
    modifier: Modifier = Modifier
) {
    var playerX by remember { mutableFloatStateOf(450f) }
    var playerY by remember { mutableFloatStateOf(450f) }
    var facingRight by remember { mutableStateOf(true) }
    var walkPhase by remember { mutableFloatStateOf(0f) }

    // Normalized 8-direction movement vector (Offset.Zero when idle)
    var moveVec by remember { mutableStateOf(Offset.Zero) }
    val isMoving = moveVec != Offset.Zero

    // Demo: Pickle 5-second wall-peek anonymous silhouettes pulsing in adjacent rooms
    var peekTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000L)
            peekTick++
        }
    }

    // Smooth 60fps 8-way movement loop while circular pad is touched/dragged
    LaunchedEffect(Unit) {
        val speed = 4.8f
        val radius = 16f
        while (true) {
            val v = moveVec
            if (v != Offset.Zero) {
                val dx = v.x * speed
                val dy = v.y * speed
                if (dx < -0.1f) facingRight = false
                else if (dx > 0.1f) facingRight = true

                val nextX = playerX + dx
                val nextY = playerY + dy
                if (isWalkable(nextX, playerY, radius)) {
                    playerX = nextX
                }
                if (isWalkable(playerX, nextY, radius)) {
                    playerY = nextY
                }
                walkPhase += 0.35f
            }
            delay(16L)
        }
    }

    val roomLabel = remember(playerX, playerY) { currentRoomName(playerX, playerY) }
    val darkOutline = Color(0xFF232B3A)
    val accentYellow = Color(0xFFF3B73F)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Location & Wall-Peek status header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF213049))
                .border(1.5.dp, Color(0xFF3A4F73), RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "현재 위치: $roomLabel",
                color = accentYellow,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "👁️ 5초 투시 #${peekTick + 1}",
                color = Color(0xFFAEC0D8),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // 2D Goose-Goose-Duck style interactive map viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(370.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1A2232))
                .border(2.5.dp, darkOutline, RoundedCornerShape(20.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scale = (size.width / 500f).coerceAtLeast(0.65f)
                val camOffsetX = size.width / 2f - playerX * scale
                val camOffsetY = size.height / 2f - playerY * scale

                fun worldToScreen(wx: Float, wy: Float) =
                    Offset(wx * scale + camOffsetX, wy * scale + camOffsetY)

                fun worldRectToScreen(r: Rect): Pair<Offset, Size> =
                    worldToScreen(r.left, r.top) to Size(r.width * scale, r.height * scale)

                // 1) Outer dark walls
                val wallPad = 10f * scale
                WALKABLE_RECTS.forEach { rect ->
                    val (topLeft, sz) = worldRectToScreen(rect)
                    drawRoundRect(
                        color = Color(0xFF101520),
                        topLeft = Offset(topLeft.x - wallPad, topLeft.y - wallPad),
                        size = Size(sz.width + wallPad * 2f, sz.height + wallPad * 2f),
                        cornerRadius = CornerRadius(14f * scale, 14f * scale)
                    )
                }

                // 2) Corridor floors
                WORLD_CORRIDORS.forEach { rect ->
                    val (topLeft, sz) = worldRectToScreen(rect)
                    drawRect(
                        color = Color(0xFFB8B2A3),
                        topLeft = topLeft,
                        size = sz
                    )
                }

                // 3) Room floors + subtle tiles
                WORLD_ROOMS.forEach { room ->
                    val (topLeft, sz) = worldRectToScreen(room.bounds)
                    drawRoundRect(
                        color = room.floorColor,
                        topLeft = topLeft,
                        size = sz,
                        cornerRadius = CornerRadius(8f * scale, 8f * scale)
                    )
                    val step = 60f * scale
                    var tx = topLeft.x + step
                    while (tx < topLeft.x + sz.width - 4f) {
                        drawLine(
                            color = room.tileAccentColor,
                            start = Offset(tx, topLeft.y),
                            end = Offset(tx, topLeft.y + sz.height),
                            strokeWidth = 1.5f
                        )
                        tx += step
                    }
                    var ty = topLeft.y + step
                    while (ty < topLeft.y + sz.height - 4f) {
                        drawLine(
                            color = room.tileAccentColor,
                            start = Offset(topLeft.x, ty),
                            end = Offset(topLeft.x + sz.width, ty),
                            strokeWidth = 1.5f
                        )
                        ty += step
                    }
                }

                // 4) Anonymous wall-peek silhouettes in other rooms
                val demoSilhouettes = listOf(
                    Offset(450f, 120f + (peekTick % 2) * 20f),
                    Offset(760f - (peekTick % 2) * 25f, 440f),
                    Offset(430f + (peekTick % 2) * 30f, 770f)
                )
                demoSilhouettes.forEach { pos ->
                    val sameRoom = WORLD_ROOMS.any { it.bounds.contains(pos) && it.bounds.contains(Offset(playerX, playerY)) }
                    if (!sameRoom) {
                        drawAnonymousSilhouette(worldToScreen(pos.x, pos.y), scale)
                    }
                }

                // 5) Goose-Goose-Duck style Pickle character
                val playerScreen = worldToScreen(playerX, playerY)
                val bobOffset = if (isMoving) abs(sin(walkPhase)) * 5f * scale else 0f
                drawPickleCharacter(
                    center = Offset(playerScreen.x, playerScreen.y - bobOffset),
                    scale = scale,
                    facingRight = facingRight,
                    walkPhase = if (isMoving) walkPhase else 0f
                )
            }

            // Mini-map overlay in top-right corner
            MiniMapOverlay(
                playerX = playerX,
                playerY = playerY,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            )
        }

        // Bottom control row: Circular 8-way pad + Role hint
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Circular8WayPad(
                onDirectionVectorChanged = { moveVec = it }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF213049))
                    .border(1.5.dp, Color(0xFF3A4F73), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "🎮 8방향 원형 패드",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "• 동그라미 패드를 터치·드래그해 상하좌우·대각선 8방향으로 이동하세요.\n• 벽은 막혀있고 통로로만 이동됩니다.\n• 회색 실루엣은 피클의 5초 투시 감지입니다.",
                    color = Color(0xFFC5D4EA),
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

private fun DrawScope.drawAnonymousSilhouette(center: Offset, scale: Float) {
    val w = 26f * scale
    val h = 38f * scale
    drawOval(
        color = Color(0x55000000),
        topLeft = Offset(center.x - w * 0.55f, center.y + h * 0.35f),
        size = Size(w * 1.1f, h * 0.28f)
    )
    drawRoundRect(
        color = Color(0xAA8E9BB0),
        topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
        size = Size(w, h),
        cornerRadius = CornerRadius(w / 2f, w / 2f)
    )
    drawRoundRect(
        color = Color(0xCC2A3342),
        topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
        size = Size(w, h),
        cornerRadius = CornerRadius(w / 2f, w / 2f),
        style = Stroke(width = 2.5f * scale)
    )
}

private fun DrawScope.drawPickleCharacter(
    center: Offset,
    scale: Float,
    facingRight: Boolean,
    walkPhase: Float
) {
    val outline = Color(0xFF2B241D)
    val pickleBody = Color(0xFF72B842)
    val pickleShadow = Color(0xFF56942E)
    val scarfRed = Color(0xFFD94436)
    val w = 32f * scale
    val h = 48f * scale
    val strokeW = 3.2f * scale

    drawOval(
        color = Color(0x55000000),
        topLeft = Offset(center.x - w * 0.6f, center.y + h * 0.42f),
        size = Size(w * 1.2f, h * 0.25f)
    )

    val legSwing = sin(walkPhase) * 4f * scale
    drawRoundRect(
        color = pickleShadow,
        topLeft = Offset(center.x - w * 0.32f, center.y + h * 0.32f + legSwing),
        size = Size(w * 0.24f, h * 0.22f),
        cornerRadius = CornerRadius(4f * scale, 4f * scale)
    )
    drawRoundRect(
        color = pickleShadow,
        topLeft = Offset(center.x + w * 0.08f, center.y + h * 0.32f - legSwing),
        size = Size(w * 0.24f, h * 0.22f),
        cornerRadius = CornerRadius(4f * scale, 4f * scale)
    )

    drawRoundRect(
        color = pickleBody,
        topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
        size = Size(w, h),
        cornerRadius = CornerRadius(w / 2f, w / 2f)
    )
    drawCircle(pickleShadow, radius = 2.4f * scale, center = Offset(center.x - w * 0.22f, center.y + h * 0.12f))
    drawCircle(pickleShadow, radius = 2.0f * scale, center = Offset(center.x + w * 0.24f, center.y + h * 0.18f))

    drawRoundRect(
        color = outline,
        topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
        size = Size(w, h),
        cornerRadius = CornerRadius(w / 2f, w / 2f),
        style = Stroke(width = strokeW)
    )

    drawRoundRect(
        color = scarfRed,
        topLeft = Offset(center.x - w * 0.56f, center.y + h * 0.02f),
        size = Size(w * 1.12f, h * 0.2f),
        cornerRadius = CornerRadius(6f * scale, 6f * scale)
    )
    drawRoundRect(
        color = outline,
        topLeft = Offset(center.x - w * 0.56f, center.y + h * 0.02f),
        size = Size(w * 1.12f, h * 0.2f),
        cornerRadius = CornerRadius(6f * scale, 6f * scale),
        style = Stroke(width = strokeW * 0.8f)
    )

    val dirShift = if (facingRight) 4f * scale else -4f * scale
    val eyeY = center.y - h * 0.16f
    val leftEyeX = center.x - w * 0.18f + dirShift
    val rightEyeX = center.x + w * 0.18f + dirShift
    val eyeR = 4.6f * scale

    drawCircle(Color.White, radius = eyeR, center = Offset(leftEyeX, eyeY))
    drawCircle(Color.White, radius = eyeR, center = Offset(rightEyeX, eyeY))
    drawCircle(outline, radius = eyeR, center = Offset(leftEyeX, eyeY), style = Stroke(width = 1.8f * scale))
    drawCircle(outline, radius = eyeR, center = Offset(rightEyeX, eyeY), style = Stroke(width = 1.8f * scale))

    val pupilShift = if (facingRight) 1.5f * scale else -1.5f * scale
    drawCircle(outline, radius = 2.3f * scale, center = Offset(leftEyeX + pupilShift, eyeY))
    drawCircle(outline, radius = 2.3f * scale, center = Offset(rightEyeX + pupilShift, eyeY))

    val mouthPath = Path().apply {
        val my = center.y - h * 0.04f
        moveTo(center.x - 4f * scale + dirShift, my)
        quadraticTo(center.x + dirShift, my + 4f * scale, center.x + 4f * scale + dirShift, my)
    }
    drawPath(mouthPath, color = outline, style = Stroke(width = 2f * scale))
}

@Composable
private fun MiniMapOverlay(
    playerX: Float,
    playerY: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(76.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xCC101827))
            .border(1.5.dp, Color(0xFF4B6287), RoundedCornerShape(10.dp))
            .padding(6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val s = size.width / 900f
            WALKABLE_RECTS.forEach { r ->
                drawRect(
                    color = Color(0xFF6B81A3),
                    topLeft = Offset(r.left * s, r.top * s),
                    size = Size(r.width * s, r.height * s)
                )
            }
            drawCircle(
                color = Color(0xFFF3B73F),
                radius = 4.2f,
                center = Offset(playerX * s, playerY * s)
            )
        }
    }
}

/**
 * Circular 8-way virtual joystick pad.
 * Touching or dragging snaps the direction to 8 crisp angles (N, NE, E, SE, S, SW, W, NW).
 */
@Composable
private fun Circular8WayPad(
    onDirectionVectorChanged: (Offset) -> Unit
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var activeOctant by remember { mutableIntStateOf(-1) }

    Box(
        modifier = Modifier
            .size(132.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.width * 0.34f
                    val deadZone = size.width * 0.08f

                    fun updateFromPos(pos: Offset) {
                        val dx = pos.x - center.x
                        val dy = pos.y - center.y
                        val dist = hypot(dx, dy)
                        if (dist < deadZone) {
                            knobOffset = Offset.Zero
                            activeOctant = -1
                            onDirectionVectorChanged(Offset.Zero)
                        } else {
                            val rawAngle = atan2(dy.toDouble(), dx.toDouble())
                            val step = PI / 4.0 // 45 degrees -> 8 directions
                            val octantIdx = ((rawAngle / step).roundToInt() + 8) % 8
                            val snappedAngle = octantIdx * step
                            val clampedDist = dist.coerceAtMost(maxRadius)
                            val nx = cos(snappedAngle).toFloat()
                            val ny = sin(snappedAngle).toFloat()
                            knobOffset = Offset(nx * clampedDist, ny * clampedDist)
                            activeOctant = octantIdx
                            onDirectionVectorChanged(Offset(nx, ny))
                        }
                    }

                    updateFromPos(down.position)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            break
                        }
                        updateFromPos(change.position)
                        change.consume()
                    }

                    knobOffset = Offset.Zero
                    activeOctant = -1
                    onDirectionVectorChanged(Offset.Zero)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.width / 2f - 4f

            // Outer circular base
            drawCircle(
                color = Color(0xFF1F2D45),
                radius = outerR,
                center = center
            )
            drawCircle(
                color = Color(0xFF475E84),
                radius = outerR,
                center = center,
                style = Stroke(width = 3.5f)
            )

            // 8 direction indicator dots around the ring
            val dotRingR = outerR * 0.76f
            for (i in 0 until 8) {
                val angle = i * (PI / 4.0)
                val dotPos = Offset(
                    center.x + (cos(angle) * dotRingR).toFloat(),
                    center.y + (sin(angle) * dotRingR).toFloat()
                )
                val isCardinal = i % 2 == 0
                val isSelected = i == activeOctant
                drawCircle(
                    color = when {
                        isSelected -> Color(0xFFF3B73F)
                        isCardinal -> Color(0xFF9FB4D1)
                        else -> Color(0xFF5D7294)
                    },
                    radius = when {
                        isSelected -> 6.5f
                        isCardinal -> 4.5f
                        else -> 3.0f
                    },
                    center = dotPos
                )
            }

            // Inner draggable circular thumb/knob
            val knobCenter = center + knobOffset
            val knobR = size.width * 0.21f
            drawCircle(
                color = Color(0x55000000),
                radius = knobR,
                center = knobCenter + Offset(0f, 3f)
            )
            drawCircle(
                color = if (activeOctant >= 0) Color(0xFFF3B73F) else Color(0xFF5FA838),
                radius = knobR,
                center = knobCenter
            )
            drawCircle(
                color = Color(0xFF162032),
                radius = knobR,
                center = knobCenter,
                style = Stroke(width = 3f)
            )
        }
    }
}

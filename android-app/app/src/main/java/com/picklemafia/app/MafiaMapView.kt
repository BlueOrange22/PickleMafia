package com.picklemafia.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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

private const val WORLD_W = 1344f
private const val WORLD_H = 756f

private data class MapRoom(
    val id: String,
    val label: String,
    val shortName: String,
    val bounds: Rect
)

private enum class PickleRoleSkin(val label: String, val drawableRes: Int) {
    GREEN_P("🟢 ㅍ(기본)", R.drawable.pickle_green_p),
    RED_G("🔴 ㄱ", R.drawable.pickle_red_g),
    BLUE_B("🔵 ㅂ", R.drawable.pickle_blue_b),
    LAVENDER_H("🟣 ㅎ", R.drawable.pickle_lavender_h)
}

// 8 themed rooms mapped directly onto map_wide_manor.jpg (1344 x 756)
private val WORLD_ROOMS = listOf(
    MapRoom("plaza", "🏛️ 중앙 광장", "광장", Rect(522f, 262f, 822f, 538f)),
    MapRoom("hospital", "🏥 병원", "병원", Rect(554f, 54f, 790f, 208f)),
    MapRoom("office", "🔍 탐정 사무소", "사무소", Rect(224f, 58f, 446f, 232f)),
    MapRoom("library", "📚 도서관", "도서관", Rect(898f, 58f, 1120f, 232f)),
    MapRoom("power", "⚡ 발전실", "발전실", Rect(58f, 298f, 330f, 460f)),
    MapRoom("dining", "🍽️ 식당·카페", "식당", Rect(1012f, 298f, 1286f, 460f)),
    MapRoom("alley", "🌙 뒷골목", "뒷골목", Rect(556f, 568f, 788f, 710f)),
    MapRoom("storage", "📦 창고·감옥", "창고", Rect(898f, 524f, 1140f, 708f))
)

// Inner and outer looping corridors connecting all 8 rooms
private val WORLD_CORRIDORS = listOf(
    // Center spokes (N, S, W, E)
    Rect(638f, 196f, 706f, 276f), // Plaza <-> Hospital
    Rect(638f, 524f, 706f, 582f), // Plaza <-> Alley
    Rect(318f, 344f, 536f, 404f), // Power <-> Plaza
    Rect(810f, 344f, 1026f, 404f), // Plaza <-> Dining

    // Top horizontal corridors
    Rect(434f, 98f, 566f, 156f),  // Office <-> Hospital
    Rect(778f, 98f, 910f, 156f),  // Hospital <-> Library

    // North-West outer loop (Office <-> Power)
    Rect(120f, 134f, 236f, 182f),
    Rect(120f, 168f, 168f, 310f),

    // North-East outer loop (Library <-> Dining)
    Rect(1108f, 134f, 1224f, 182f),
    Rect(1176f, 168f, 1224f, 310f),

    // South-West outer loop (Power <-> Alley)
    Rect(178f, 448f, 226f, 670f),
    Rect(178f, 622f, 568f, 670f),

    // South-East corridors (Alley <-> Storage <-> Dining)
    Rect(776f, 596f, 910f, 654f),
    Rect(1176f, 448f, 1224f, 670f),
    Rect(1128f, 622f, 1224f, 670f)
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
    return "🚪 순환 복도"
}

@Composable
fun MafiaMapPlayArea(
    modifier: Modifier = Modifier
) {
    // Spawn in Central Plaza just below the meeting bell table
    var playerX by remember { mutableFloatStateOf(672f) }
    var playerY by remember { mutableFloatStateOf(462f) }
    var facingRight by remember { mutableStateOf(true) }
    var walkPhase by remember { mutableFloatStateOf(0f) }

    // Default character is the green base Pickle ('ㅍ')
    var selectedSkin by remember { mutableStateOf(PickleRoleSkin.GREEN_P) }

    val mapBmp = ImageBitmap.imageResource(id = R.drawable.map_wide_manor)
    val greenPBmp = ImageBitmap.imageResource(id = R.drawable.pickle_green_p)
    val redGBmp = ImageBitmap.imageResource(id = R.drawable.pickle_red_g)
    val blueBBmp = ImageBitmap.imageResource(id = R.drawable.pickle_blue_b)
    val lavenderHBmp = ImageBitmap.imageResource(id = R.drawable.pickle_lavender_h)

    val currentPickleBmp = when (selectedSkin) {
        PickleRoleSkin.GREEN_P -> greenPBmp
        PickleRoleSkin.RED_G -> redGBmp
        PickleRoleSkin.BLUE_B -> blueBBmp
        PickleRoleSkin.LAVENDER_H -> lavenderHBmp
    }

    // Normalized 8-direction movement vector
    var moveVec by remember { mutableStateOf(Offset.Zero) }
    val isMoving = moveVec != Offset.Zero

    // Demo: Pickle 5-second wall-peek anonymous silhouettes pulsing in other rooms
    var peekTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000L)
            peekTick++
        }
    }

    // Smooth 60fps 8-way movement loop
    LaunchedEffect(Unit) {
        val speed = 4.6f
        val radius = 14f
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
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact Location & Wall-Peek status bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF213049))
                .border(1.dp, Color(0xFF3A4F73), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "위치: $roomLabel",
                color = accentYellow,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "👁️ 5초 투시 #${peekTick + 1}",
                color = Color(0xFFAEC0D8),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Compact Pickle character selector (Default: Green base pickle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PickleRoleSkin.entries.forEach { skin ->
                val active = skin == selectedSkin
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) Color(0xFF5FA838) else Color(0xFF213049))
                        .border(
                            1.dp,
                            if (active) accentYellow else Color(0xFF3A4F73),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { selectedSkin = skin }
                        .padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = skin.label,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // Wide Goose-Goose-Duck style 2D map viewport (fills remaining screen space cleanly!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1A222D))
                .border(2.dp, darkOutline, RoundedCornerShape(16.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Zoom camera so 1 room + surrounding hallway fills the mobile screen cleanly
                val scale = (size.width / 460f).coerceAtLeast(0.85f)
                val mapDrawW = (WORLD_W * scale).roundToInt()
                val mapDrawH = (WORLD_H * scale).roundToInt()

                val rawCamX = size.width / 2f - playerX * scale
                val rawCamY = size.height / 2f - playerY * scale
                val minCamX = (size.width - mapDrawW).coerceAtMost(0f)
                val minCamY = (size.height - mapDrawH).coerceAtMost(0f)
                val camOffsetX = rawCamX.coerceIn(minCamX, 0f)
                val camOffsetY = rawCamY.coerceIn(minCamY, 0f)

                fun worldToScreen(wx: Float, wy: Float) =
                    Offset(wx * scale + camOffsetX, wy * scale + camOffsetY)

                // 1) Draw full wide Goose-Goose-Duck style 2D map artwork
                drawImage(
                    image = mapBmp,
                    dstOffset = IntOffset(camOffsetX.roundToInt(), camOffsetY.roundToInt()),
                    dstSize = IntSize(mapDrawW, mapDrawH)
                )

                // 2) Anonymous 5-second wall-peek silhouettes in non-current rooms
                val demoSilhouettes = listOf(
                    Offset(672f, 140f + (peekTick % 2) * 18f),  // Hospital
                    Offset(1010f - (peekTick % 2) * 24f, 150f), // Library
                    Offset(195f + (peekTick % 2) * 22f, 380f),  // Power Room
                    Offset(665f + (peekTick % 2) * 26f, 645f)   // Dark Alley
                )
                demoSilhouettes.forEach { pos ->
                    val sameRoom = WORLD_ROOMS.any { it.bounds.contains(pos) && it.bounds.contains(Offset(playerX, playerY)) }
                    if (!sameRoom) {
                        drawAnonymousSilhouette(worldToScreen(pos.x, pos.y), scale)
                    }
                }

                // 3) Draw Pickle character sprite with walk bounce & directional flip
                val playerScreen = worldToScreen(playerX, playerY)
                val bobOffset = if (isMoving) abs(sin(walkPhase)) * 5.5f * scale else 0f
                val tiltDeg = if (isMoving) sin(walkPhase) * 5f else 0f
                drawPickleSprite(
                    bitmap = currentPickleBmp,
                    center = playerScreen,
                    bobOffset = bobOffset,
                    tiltDeg = tiltDeg,
                    scale = scale,
                    facingRight = facingRight
                )
            }

            // Schematic Goose-Goose-Duck style Mini-map overlay (tap to expand/collapse)
            var mapExpanded by remember { mutableStateOf(false) }
            SchematicMiniMapOverlay(
                playerX = playerX,
                playerY = playerY,
                expanded = mapExpanded,
                onToggleExpand = { mapExpanded = !mapExpanded },
                modifier = Modifier
                    .align(if (mapExpanded) Alignment.Center else Alignment.TopEnd)
                    .padding(10.dp)
            )
        }

        // Bottom control row lifted cleanly above the compact bottom bar (never clipped)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Circular8WayPad(
                onDirectionVectorChanged = { moveVec = it }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF213049))
                    .border(1.dp, Color(0xFF3A4F73), RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "🗺️ 8개 방 넓은 맵",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "• 동그라미 패드로 8방향 이동\n• 우측 상단 미니맵 탭 시 확대/축소",
                    color = Color(0xFFC5D4EA),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

private fun DrawScope.drawAnonymousSilhouette(center: Offset, scale: Float) {
    val w = 22f * scale
    val h = 32f * scale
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
        style = Stroke(width = 2.2f * scale)
    )
}

private fun DrawScope.drawPickleSprite(
    bitmap: ImageBitmap,
    center: Offset,
    bobOffset: Float,
    tiltDeg: Float,
    scale: Float,
    facingRight: Boolean
) {
    val spriteSize = (56f * scale).roundToInt().coerceAtLeast(28)

    val drawCenter = Offset(center.x, center.y - bobOffset)
    withTransform({
        translate(left = drawCenter.x, top = drawCenter.y)
        rotate(degrees = tiltDeg, pivot = Offset.Zero)
        if (!facingRight) {
            scale(scaleX = -1f, scaleY = 1f, pivot = Offset.Zero)
        }
    }) {
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(-spriteSize / 2, -spriteSize / 2),
            dstSize = IntSize(spriteSize, spriteSize)
        )
    }
}

@Composable
private fun SchematicMiniMapOverlay(
    playerX: Float,
    playerY: Float,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    val boxWidth = if (expanded) 310.dp else 136.dp
    val boxHeight = if (expanded) 184.dp else 82.dp

    Box(
        modifier = modifier
            .width(boxWidth)
            .height(boxHeight)
            .clip(RoundedCornerShape(if (expanded) 14.dp else 10.dp))
            .background(Color(0xE0111927))
            .border(
                width = if (expanded) 2.dp else 1.5.dp,
                color = if (expanded) Color(0xFFF3B73F) else Color(0xFF5A7399),
                shape = RoundedCornerShape(if (expanded) 14.dp else 10.dp)
            )
            .clickable { onToggleExpand() }
            .padding(if (expanded) 8.dp else 5.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sx = size.width / WORLD_W
            val sy = size.height / WORLD_H
            val strokeW = if (expanded) 2.2f else 1.4f
            val corner = if (expanded) 6f else 3.5f

            // 1) Corridors as simple flat solid bars
            WORLD_CORRIDORS.forEach { r ->
                drawRect(
                    color = Color(0xFF2D3E59),
                    topLeft = Offset(r.left * sx, r.top * sy),
                    size = Size(r.width * sx, r.height * sy)
                )
            }

            // 2) Rooms as clean flat solid shapes with crisp blueprint outline
            val playerPt = Offset(playerX, playerY)
            val textPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = if (expanded) 24f else 13.5f
                isFakeBoldText = true
            }

            WORLD_ROOMS.forEach { room ->
                val isHere = room.bounds.contains(playerPt)
                val r = room.bounds
                val topLeft = Offset(r.left * sx, r.top * sy)
                val sz = Size(r.width * sx, r.height * sy)

                drawRoundRect(
                    color = if (isHere) Color(0xFF395645) else Color(0xFF24344D),
                    topLeft = topLeft,
                    size = sz,
                    cornerRadius = CornerRadius(corner, corner)
                )
                drawRoundRect(
                    color = if (isHere) Color(0xFFF3B73F) else Color(0xFF88A3C7),
                    topLeft = topLeft,
                    size = sz,
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = if (isHere) strokeW * 1.4f else strokeW)
                )

                // Short room name centered inside each schematic box
                textPaint.color = if (isHere) android.graphics.Color.parseColor("#FFF3B73F")
                else android.graphics.Color.parseColor("#FFE4ECF7")
                val cx = topLeft.x + sz.width / 2f
                val cy = topLeft.y + sz.height / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
                drawContext.canvas.nativeCanvas.drawText(room.shortName, cx, cy, textPaint)
            }

            // 3) Player marker dot
            val px = playerX * sx
            val py = playerY * sy
            drawCircle(
                color = Color(0xFF101827),
                radius = if (expanded) 7.5f else 5.2f,
                center = Offset(px, py)
            )
            drawCircle(
                color = Color(0xFF6BE04A),
                radius = if (expanded) 5.5f else 3.6f,
                center = Offset(px, py)
            )
        }
    }
}

/**
 * Circular 8-way virtual joystick pad.
 */
@Composable
private fun Circular8WayPad(
    onDirectionVectorChanged: (Offset) -> Unit
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var activeOctant by remember { mutableIntStateOf(-1) }

    Box(
        modifier = Modifier
            .size(114.dp)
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
                            val step = PI / 4.0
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

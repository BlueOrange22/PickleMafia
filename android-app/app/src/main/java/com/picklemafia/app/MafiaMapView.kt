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
import androidx.compose.ui.graphics.Brush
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
import kotlinx.coroutines.launch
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

private enum class GameRole(
    val id: String,
    val shortLabel: String,
    val fullName: String,
    val refreshSec: Int,
    val skillId: String,
    val skillBtnLabel: String
) {
    CHAMELEON_MAFIA("CHAMELEON_MAFIA", "🎨카멜레온", "🎨 카멜레온 마피아", 10, "CHAMELEON", "🎨 15초 색깔 위장"),
    INSPECTOR("INSPECTOR", "🔍감식관", "🔍 감식관", 10, "INSPECT", "🔍 진실의 눈 감식"),
    DOCTOR("DOCTOR", "🩺의사", "🩺 의사", 5, "PROTECT", "🩺 15초 아군 보호"),
    SCOUT("SCOUT", "⚡정찰병", "⚡ 정찰병", 2, "FAST_SCAN", "⚡ 초고속 스캔")
}

private data class PatrolNpc(
    val id: String,
    val displayName: String,
    val skin: PickleRoleSkin,
    val waypoints: List<Offset>,
    val speed: Float
)

private data class NpcRuntimeState(
    val npc: PatrolNpc,
    val x: Float,
    val y: Float,
    val wpIndex: Int,
    val facingRight: Boolean,
    val walkPhase: Float
)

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
    Rect(638f, 196f, 706f, 276f),
    Rect(638f, 524f, 706f, 582f),
    Rect(318f, 344f, 536f, 404f),
    Rect(810f, 344f, 1026f, 404f),
    Rect(434f, 98f, 566f, 156f),
    Rect(778f, 98f, 910f, 156f),
    Rect(120f, 134f, 236f, 182f),
    Rect(120f, 168f, 168f, 310f),
    Rect(1108f, 134f, 1224f, 182f),
    Rect(1176f, 168f, 1224f, 310f),
    Rect(178f, 448f, 226f, 670f),
    Rect(178f, 622f, 568f, 670f),
    Rect(776f, 596f, 910f, 654f),
    Rect(1176f, 448f, 1224f, 670f),
    Rect(1128f, 622f, 1224f, 670f)
)

private val WALKABLE_RECTS: List<Rect> = WORLD_ROOMS.map { it.bounds } + WORLD_CORRIDORS

private val TEST_NPCS = listOf(
    PatrolNpc(
        id = "npc_red",
        displayName = "빨강 ㄱ 피클",
        skin = PickleRoleSkin.RED_G,
        waypoints = listOf(
            Offset(672f, 310f), // Plaza North
            Offset(672f, 130f), // Hospital
            Offset(350f, 130f), // Office
            Offset(672f, 130f), // Hospital
            Offset(672f, 340f)  // Plaza
        ),
        speed = 2.0f
    ),
    PatrolNpc(
        id = "npc_blue",
        displayName = "파랑 ㅂ 피클",
        skin = PickleRoleSkin.BLUE_B,
        waypoints = listOf(
            Offset(1010f, 140f), // Library
            Offset(1200f, 155f), // NE Corridor
            Offset(1200f, 375f), // Dining
            Offset(760f, 375f),  // Plaza East
            Offset(1200f, 375f)
        ),
        speed = 1.85f
    ),
    PatrolNpc(
        id = "npc_lavender",
        displayName = "연파랑 ㅎ 피클",
        skin = PickleRoleSkin.LAVENDER_H,
        waypoints = listOf(
            Offset(672f, 640f),  // Alley
            Offset(1010f, 625f), // Storage
            Offset(672f, 625f),  // Alley
            Offset(672f, 495f)   // Plaza South
        ),
        speed = 1.75f
    )
)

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

private fun currentRoomOf(x: Float, y: Float): MapRoom? {
    val pt = Offset(x, y)
    return WORLD_ROOMS.firstOrNull { it.bounds.contains(pt) }
}

private fun currentRoomName(x: Float, y: Float): String =
    currentRoomOf(x, y)?.label ?: "🚪 순환 복도"

private fun relativeDirectionText(fromX: Float, fromY: Float, toX: Float, toY: Float): String {
    val dx = toX - fromX
    val dy = toY - fromY
    val horiz = when {
        dx > 45f -> "오른쪽"
        dx < -45f -> "왼쪽"
        else -> ""
    }
    val vert = when {
        dy > 45f -> "아래쪽"
        dy < -45f -> "위쪽"
        else -> ""
    }
    return when {
        horiz.isNotEmpty() && vert.isNotEmpty() -> "$horiz $vert"
        horiz.isNotEmpty() -> horiz
        vert.isNotEmpty() -> vert
        else -> "바로 코앞"
    }
}

@Composable
fun MafiaMapPlayArea(
    modifier: Modifier = Modifier,
    liveSession: LiveRoomSession? = null,
    onSessionUpdated: (LiveRoomSession) -> Unit = {}
) {
    // Spawn in Central Plaza just below the meeting bell table
    var playerX by remember { mutableFloatStateOf(672f) }
    var playerY by remember { mutableFloatStateOf(462f) }
    var facingRight by remember { mutableStateOf(true) }
    var walkPhase by remember { mutableFloatStateOf(0f) }

    // Vision mode toggle: true = Blind Owner (default), false = Pickle's Eyes (comparison preview)
    var blindOwnerMode by remember { mutableStateOf(true) }

    // Default character is the green base Pickle ('ㅍ')
    var selectedSkin by remember { mutableStateOf(PickleRoleSkin.GREEN_P) }

    // Local test role (synced automatically when live room assigns a role)
    var localRole by remember { mutableStateOf(GameRole.SCOUT) }
    val activeRole = remember(liveSession?.roleId, liveSession?.gameStarted, localRole) {
        if (liveSession?.gameStarted == true) {
            GameRole.entries.firstOrNull { it.id == liveSession.roleId } ?: localRole
        } else {
            localRole
        }
    }
    val scope = rememberCoroutineScope()
    var skillNotice by remember { mutableStateOf<String?>(null) }
    var localMeetingOpen by remember { mutableStateOf(false) }
    val showMeetingOverlay = localMeetingOpen ||
        liveSession?.phase == "MEETING" ||
        liveSession?.phase == "RESULT"

    val mapBmp = ImageBitmap.imageResource(id = R.drawable.map_wide_manor)
    val greenPBmp = ImageBitmap.imageResource(id = R.drawable.pickle_green_p)
    val redGBmp = ImageBitmap.imageResource(id = R.drawable.pickle_red_g)
    val blueBBmp = ImageBitmap.imageResource(id = R.drawable.pickle_blue_b)
    val lavenderHBmp = ImageBitmap.imageResource(id = R.drawable.pickle_lavender_h)

    fun bitmapFor(skin: PickleRoleSkin): ImageBitmap = when (skin) {
        PickleRoleSkin.GREEN_P -> greenPBmp
        PickleRoleSkin.RED_G -> redGBmp
        PickleRoleSkin.BLUE_B -> blueBBmp
        PickleRoleSkin.LAVENDER_H -> lavenderHBmp
    }

    fun skinFromId(id: String): PickleRoleSkin =
        PickleRoleSkin.entries.firstOrNull { it.name == id } ?: PickleRoleSkin.RED_G

    // Patrol NPCs state
    var npcStates by remember {
        mutableStateOf(
            TEST_NPCS.map { npc ->
                val start = npc.waypoints.first()
                NpcRuntimeState(
                    npc = npc,
                    x = start.x,
                    y = start.y,
                    wpIndex = 1 % npc.waypoints.size,
                    facingRight = true,
                    walkPhase = 0f
                )
            }
        )
    }

    // Normalized 8-direction movement vector
    var moveVec by remember { mutableStateOf(Offset.Zero) }
    val isMoving = moveVec != Offset.Zero

    // Sound ripple animation phase when an NPC is nearby in Blind Owner mode
    var ripplePhase by remember { mutableFloatStateOf(0f) }

    // Pickle's live observation briefing text (updated every ~1.2s simulating Pickle's eyes)
    var pickleBriefing by remember {
        mutableStateOf("🥒 피클: \"주인님, 중앙 광장에 도착했어요. 주변을 살피고 있어요...\"")
    }

    // Smooth 60fps player + NPC patrol movement loop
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

            // Advance patrol NPCs
            npcStates = npcStates.map { st ->
                val target = st.npc.waypoints[st.wpIndex]
                val dx = target.x - st.x
                val dy = target.y - st.y
                val dist = hypot(dx, dy)
                if (dist <= st.npc.speed + 1f) {
                    st.copy(
                        x = target.x,
                        y = target.y,
                        wpIndex = (st.wpIndex + 1) % st.npc.waypoints.size,
                        walkPhase = st.walkPhase + 0.25f
                    )
                } else {
                    val nx = dx / dist
                    val ny = dy / dist
                    st.copy(
                        x = st.x + nx * st.npc.speed,
                        y = st.y + ny * st.npc.speed,
                        facingRight = if (abs(nx) > 0.05f) nx > 0f else st.facingRight,
                        walkPhase = st.walkPhase + 0.25f
                    )
                }
            }

            ripplePhase = (ripplePhase + 0.045f) % 1f
            delay(16L)
        }
    }

    // Periodic Pickle observation briefing loop — respects activeRole.refreshSec (2s / 5s / 10s)!
    LaunchedEffect(activeRole.id) {
        while (true) {
            val myRoom = currentRoomOf(playerX, playerY)
            val myRoomLabel = myRoom?.shortName ?: "복도"
            val nearbyVisible = npcStates.filter { st ->
                val sameRoom = myRoom != null && currentRoomOf(st.x, st.y)?.id == myRoom.id
                val dist = hypot(st.x - playerX, st.y - playerY)
                sameRoom || dist < 210f
            }

            val prefix = "🥒 피클(${activeRole.refreshSec}초)"
            pickleBriefing = if (nearbyVisible.isNotEmpty()) {
                val first = nearbyVisible.minBy { hypot(it.x - playerX, it.y - playerY) }
                val dirText = relativeDirectionText(playerX, playerY, first.x, first.y)
                val extra = if (nearbyVisible.size > 1) " 외 ${nearbyVisible.size - 1}명" else ""
                "$prefix: \"주인님! $dirText 쪽에 ${first.npc.displayName}${extra}이(가) 보여요!\""
            } else {
                val otherRooms = npcStates
                    .mapNotNull { currentRoomOf(it.x, it.y)?.shortName }
                    .distinct()
                    .take(2)
                    .joinToString("·")
                if (otherRooms.isNotEmpty()) {
                    "$prefix: \"$myRoomLabel 주변엔 아무도 없어요. 벽 너머(${otherRooms}) 쪽에 기척이 느껴져요.\""
                } else {
                    "$prefix: \"$myRoomLabel 주변이 조용해요. 계속 살피고 있을게요.\""
                }
            }
            delay(activeRole.refreshSec * 1000L)
        }
    }

    // Sync owner's live position & room state to Cloudflare Pages pairing server every 2s when room is active
    LaunchedEffect(liveSession?.roomCode, liveSession?.pairToken) {
        val initial = liveSession ?: return@LaunchedEffect
        var current = initial
        while (true) {
            val myRoom = currentRoomOf(playerX, playerY)
            val myRoomFull = myRoom?.label ?: "🚪 순환 복도"
            val nearbyVisible = npcStates.filter { st ->
                val sameRoom = myRoom != null && currentRoomOf(st.x, st.y)?.id == myRoom.id
                val dist = hypot(st.x - playerX, st.y - playerY)
                sameRoom || dist < 210f
            }.map { st ->
                val dirText = relativeDirectionText(playerX, playerY, st.x, st.y)
                "${st.npc.displayName} ($dirText)"
            }
            val otherRoomsSummary = npcStates
                .mapNotNull { currentRoomOf(it.x, it.y)?.shortName }
                .groupingBy { it }
                .eachCount()
                .entries
                .joinToString(", ") { "${it.key} ${it.value}명" }
                .ifEmpty { "기척 없음" }

            current = PairingClient.syncState(
                session = current,
                ownerRoom = myRoomFull,
                ownerX = playerX,
                ownerY = playerY,
                facingRight = facingRight,
                skinId = selectedSkin.name,
                skinLabel = selectedSkin.label,
                visibleNpcs = nearbyVisible,
                wallPeekSummary = otherRoomsSummary
            )
            onSessionUpdated(current)
            delay(2000L)
        }
    }

    val remotePlayers = liveSession?.otherPlayers.orEmpty()
    val roomLabel = remember(playerX, playerY) { currentRoomName(playerX, playerY) }
    val nearbyNpcCount = npcStates.count { hypot(it.x - playerX, it.y - playerY) < 165f } +
        remotePlayers.count { hypot(it.ownerX - playerX, it.ownerY - playerY) < 165f }
    val darkOutline = Color(0xFF232B3A)
    val accentYellow = Color(0xFFF3B73F)

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Compact Location + Vision Mode Toggle bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF213049))
                .border(1.dp, Color(0xFF3A4F73), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (blindOwnerMode && nearbyNpcCount > 0) {
                    "$roomLabel  👣기척!"
                } else {
                    "위치: $roomLabel"
                },
                color = if (blindOwnerMode && nearbyNpcCount > 0) Color(0xFFFF7A70) else accentYellow,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Emergency Meeting / Discussion button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFD94436))
                        .clickable {
                            val sess = liveSession
                            if (sess != null) {
                                scope.launch {
                                    val updated = PairingClient.setMeetingPhase(sess, "START")
                                    onSessionUpdated(updated)
                                }
                            } else {
                                localMeetingOpen = true
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "🔔 회의",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Vision toggle pill: Blind Owner vs Pickle Eyes
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (blindOwnerMode) Color(0xFF3D2E54) else Color(0xFF2F6638))
                        .border(
                            1.dp,
                            if (blindOwnerMode) Color(0xFFB593F5) else Color(0xFF7BE063),
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { blindOwnerMode = !blindOwnerMode }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (blindOwnerMode) "🙈 주인" else "🥒 피클",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Live Pickle Eyes Briefing Box (주인은 이 설명에 의존해 추리!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF19263B))
                .border(1.2.dp, Color(0xFF5FA838), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Text(
                text = pickleBriefing,
                color = Color(0xFFE7F5E1),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // If Emergency Meeting / Voting phase is active, show full-height MeetingChatOverlay
        if (showMeetingOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 6.dp)
            ) {
                MeetingChatOverlay(
                    liveSession = liveSession,
                    onSessionUpdated = onSessionUpdated,
                    onCloseLocalMeeting = { localMeetingOpen = false }
                )
            }
            return@Column
        }

        // Wide Goose-Goose-Duck style 2D map viewport (fills remaining space cleanly!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1A222D))
                .border(2.dp, darkOutline, RoundedCornerShape(16.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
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

                // 1) Draw wide 2D map artwork
                drawImage(
                    image = mapBmp,
                    dstOffset = IntOffset(camOffsetX.roundToInt(), camOffsetY.roundToInt()),
                    dstSize = IntSize(mapDrawW, mapDrawH)
                )

                // 2) Draw NPCs & real remote players ONLY in Pickle Eyes mode; in Blind Owner mode hide them completely!
                if (!blindOwnerMode) {
                    npcStates.forEach { st ->
                        val sp = worldToScreen(st.x, st.y)
                        val npcBob = abs(sin(st.walkPhase)) * 4.5f * scale
                        val npcTilt = sin(st.walkPhase) * 4f
                        drawPickleSprite(
                            bitmap = bitmapFor(st.npc.skin),
                            center = sp,
                            bobOffset = npcBob,
                            tiltDeg = npcTilt,
                            scale = scale,
                            facingRight = st.facingRight
                        )
                    }
                    val namePaint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        textAlign = android.graphics.Paint.Align.CENTER
                        textSize = 20f * scale
                        isFakeBoldText = true
                        color = android.graphics.Color.WHITE
                    }
                    remotePlayers.forEach { rp ->
                        val sp = worldToScreen(rp.ownerX, rp.ownerY)
                        drawPickleSprite(
                            bitmap = bitmapFor(skinFromId(rp.skinId)),
                            center = sp,
                            bobOffset = 0f,
                            tiltDeg = 0f,
                            scale = scale,
                            facingRight = rp.facingRight
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            rp.ownerName,
                            sp.x,
                            sp.y - 34f * scale,
                            namePaint
                        )
                    }
                }

                // 3) In Blind Owner mode, apply dark sensory veil so only rough room/furniture layout is dimly felt
                val playerScreen = worldToScreen(playerX, playerY)
                if (blindOwnerMode) {
                    val senseRadius = 155f * scale
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0x9E0B101A),
                                0.55f to Color(0xC8090D16),
                                1.0f to Color(0xEA060910)
                            ),
                            center = playerScreen,
                            radius = senseRadius * 1.45f
                        )
                    )

                    // Subtle footsteps/presence ripples when an unseen NPC or remote player is nearby (no color/identity!)
                    val nearbyPositions = npcStates
                        .filter { hypot(it.x - playerX, it.y - playerY) < 165f }
                        .map { Offset(it.x, it.y) } +
                        remotePlayers
                            .filter { hypot(it.ownerX - playerX, it.ownerY - playerY) < 165f }
                            .map { Offset(it.ownerX, it.ownerY) }

                    nearbyPositions.forEach { pos ->
                        val sp = worldToScreen(pos.x, pos.y)
                        val r1 = (12f + ripplePhase * 34f) * scale
                        val alpha1 = (1f - ripplePhase) * 0.65f
                        drawCircle(
                            color = Color(0xFFFF8A80).copy(alpha = alpha1),
                            radius = r1,
                            center = sp,
                            style = Stroke(width = 2.5f * scale)
                        )
                    }
                }

                // 4) Draw player's own Pickle character sprite
                val bobOffset = if (isMoving) abs(sin(walkPhase)) * 5.5f * scale else 0f
                val tiltDeg = if (isMoving) sin(walkPhase) * 5f else 0f
                drawPickleSprite(
                    bitmap = bitmapFor(selectedSkin),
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

        // Bottom control row: 8-way circular pad + 4-role switcher & skill action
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
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // 4-Role selector chips (2x2) showing refresh speed
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(GameRole.CHAMELEON_MAFIA, GameRole.INSPECTOR).forEach { role ->
                        val active = role == activeRole
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) Color(0xFF5FA838) else Color(0xFF213049))
                                .border(1.dp, if (active) accentYellow else Color(0xFF3A4F73), RoundedCornerShape(7.dp))
                                .clickable {
                                    localRole = role
                                    skillNotice = "${role.fullName} 선택 (피클 갱신 ${role.refreshSec}초)"
                                }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${role.shortLabel}(${role.refreshSec}초)",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf(GameRole.DOCTOR, GameRole.SCOUT).forEach { role ->
                        val active = role == activeRole
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (active) Color(0xFF5FA838) else Color(0xFF213049))
                                .border(1.dp, if (active) accentYellow else Color(0xFF3A4F73), RoundedCornerShape(7.dp))
                                .clickable {
                                    localRole = role
                                    skillNotice = "${role.fullName} 선택 (피클 갱신 ${role.refreshSec}초)"
                                }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${role.shortLabel}(${role.refreshSec}초)",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Active Role Skill trigger button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentYellow)
                        .clickable {
                            val sess = liveSession
                            if (sess != null) {
                                scope.launch {
                                    val res = PairingClient.useSkill(sess, activeRole.skillId)
                                    res.onSuccess { msg -> skillNotice = msg }
                                        .onFailure { skillNotice = "${activeRole.skillBtnLabel} 실행!" }
                                }
                            } else {
                                skillNotice = when (activeRole) {
                                    GameRole.CHAMELEON_MAFIA -> "🎨 15초간 다른 피클 색깔로 위장했습니다!"
                                    GameRole.INSPECTOR -> "🔍 진실의 눈으로 현재 방 위장 여부를 감식했습니다!"
                                    GameRole.DOCTOR -> "🩺 15초간 현재 방 아군을 보호합니다!"
                                    GameRole.SCOUT -> "⚡ 2초 초고속 벽 너머 투시 스캔 완료!"
                                }
                            }
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeRole.skillBtnLabel,
                        color = Color(0xFF162032),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Text(
                    text = skillNotice ?: liveSession?.lastSkillLog ?: "직업을 눌러 갱신 속도(2·5·10초)와 스킬을 테스트해 보세요!",
                    color = Color(0xFFC5D4EA),
                    fontSize = 10.5.sp,
                    lineHeight = 13.5.sp,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun SkinMiniChip(
    skin: PickleRoleSkin,
    active: Boolean,
    accentYellow: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Color(0xFF5FA838) else Color(0xFF213049))
            .border(
                1.dp,
                if (active) accentYellow else Color(0xFF3A4F73),
                RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(vertical = 6.dp),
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

            WORLD_CORRIDORS.forEach { r ->
                drawRect(
                    color = Color(0xFF2D3E59),
                    topLeft = Offset(r.left * sx, r.top * sy),
                    size = Size(r.width * sx, r.height * sy)
                )
            }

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

                textPaint.color = if (isHere) android.graphics.Color.parseColor("#FFF3B73F")
                else android.graphics.Color.parseColor("#FFE4ECF7")
                val cx = topLeft.x + sz.width / 2f
                val cy = topLeft.y + sz.height / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
                drawContext.canvas.nativeCanvas.drawText(room.shortName, cx, cy, textPaint)
            }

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

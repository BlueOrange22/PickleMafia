package com.picklemafia.app

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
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

private class MapTouchHolder(
    var active: Boolean = false,
    var screenX: Float = 0f,
    var screenY: Float = 0f
)

private val MAP_EMOTES = listOf("👋", "❓", "😂", "😱", "👍", "💢")

private data class MapRoom(
    val id: String,
    val label: String,
    val shortName: String,
    val bounds: Rect
)

enum class PickleRoleSkin(val label: String, val drawableRes: Int) {
    GREEN_P("🟢 초록", R.drawable.pickle_green_p),
    RED_G("🔴 빨강", R.drawable.pickle_red_g),
    BLUE_B("🔵 파랑", R.drawable.pickle_blue_b),
    LAVENDER_H("🟣 보라", R.drawable.pickle_lavender_h)
}

enum class PenguinHat(val label: String, val drawableRes: Int?) {
    NONE("없음", null),
    DETECTIVE("탐정", R.drawable.hat_detective),
    FEDORA("페도라", R.drawable.hat_fedora),
    PROPELLER("프로펠러", R.drawable.hat_propeller),
    CROWN("왕관", R.drawable.hat_crown),
    BERET("베레모", R.drawable.hat_beret),
    CHEF("요리사", R.drawable.hat_chef);

    companion object {
        fun fromId(id: String?): PenguinHat =
            entries.firstOrNull { it.name == id } ?: NONE
    }
}

enum class PvpHumanRole(
    val id: String,
    val shortLabel: String,
    val fullName: String,
    val isMafia: Boolean
) {
    MAFIA_A("MAFIA_A", "🗡️마피아A", "🗡️ 라이벌 마피아 A", true),
    MAFIA_B("MAFIA_B", "🗡️마피아B", "🗡️ 라이벌 마피아 B", true),
    DODO("DODO", "🐦도도새", "🐦 훼방꾼 도도새", false)
}

data class AiCitizenSpec(
    val id: String,
    val displayName: String,
    val skin: PickleRoleSkin,
    val hat: PenguinHat = PenguinHat.NONE,
    val waypoints: List<Offset>,
    val speed: Float
)

data class AiCitizenState(
    val spec: AiCitizenSpec,
    val x: Float,
    val y: Float,
    val wpIndex: Int,
    val facingRight: Boolean,
    val walkPhase: Float,
    val alive: Boolean = true,
    val bodyReported: Boolean = false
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

// 5 Autonomous AI Citizens (Jury & Witnesses) patrolling the 8-room map at 60fps
private val FIVE_AI_CITIZENS = listOf(
    AiCitizenSpec(
        id = "ai_alpha",
        displayName = "🤖 알파",
        skin = PickleRoleSkin.RED_G,
        hat = PenguinHat.DETECTIVE,
        waypoints = listOf(
            Offset(672f, 310f),
            Offset(672f, 130f),
            Offset(350f, 130f),
            Offset(672f, 130f)
        ),
        speed = 2.0f
    ),
    AiCitizenSpec(
        id = "ai_beta",
        displayName = "🤖 베타",
        skin = PickleRoleSkin.BLUE_B,
        hat = PenguinHat.BERET,
        waypoints = listOf(
            Offset(1010f, 140f),
            Offset(1200f, 155f),
            Offset(1200f, 375f),
            Offset(760f, 375f)
        ),
        speed = 1.9f
    ),
    AiCitizenSpec(
        id = "ai_gamma",
        displayName = "🤖 감마",
        skin = PickleRoleSkin.LAVENDER_H,
        hat = PenguinHat.PROPELLER,
        waypoints = listOf(
            Offset(672f, 640f),
            Offset(1010f, 625f),
            Offset(672f, 625f),
            Offset(672f, 495f)
        ),
        speed = 1.8f
    ),
    AiCitizenSpec(
        id = "ai_delta",
        displayName = "🤖 델타",
        skin = PickleRoleSkin.BLUE_B,
        hat = PenguinHat.CHEF,
        waypoints = listOf(
            Offset(195f, 380f),
            Offset(145f, 160f),
            Offset(340f, 160f),
            Offset(145f, 160f),
            Offset(195f, 380f),
            Offset(560f, 375f)
        ),
        speed = 1.85f
    ),
    AiCitizenSpec(
        id = "ai_epsilon",
        displayName = "🤖 엡실론",
        skin = PickleRoleSkin.RED_G,
        hat = PenguinHat.NONE,
        waypoints = listOf(
            Offset(1150f, 380f),
            Offset(1200f, 640f),
            Offset(1010f, 640f),
            Offset(1200f, 640f)
        ),
        speed = 1.75f
    )
)

data class MapInteractable(
    val id: String,
    val emoji: String,
    val name: String,
    val actionLabel: String,
    val roomShort: String,
    val pos: Offset
)

private val WORLD_INTERACTABLES = listOf(
    MapInteractable("power_switch", "⚡", "배전반", "정전 일으키기", "발전실", Offset(195f, 380f)),
    MapInteractable("med_scan", "💉", "의무대", "건강 스캔", "병원", Offset(672f, 130f)),
    MapInteractable("cctv", "📹", "CCTV", "광장·식당 감시", "도서관", Offset(1010f, 145f)),
    MapInteractable("coffee", "☕", "커피포트", "커피 내리기", "식당", Offset(1150f, 380f)),
    MapInteractable("alarm_lever", "🚨", "비상 레버", "경보 울리기", "창고", Offset(1020f, 615f)),
    MapInteractable("plaza_bell", "🔔", "비상 종", "긴급 회의 소집", "광장", Offset(672f, 395f))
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

/**
 * Smooth corner-gliding movement step:
 * If X or Y axis snags on a doorway/corridor corner, probes gentle perpendicular nudges
 * (6..22px) to glide cleanly around the corner without getting stuck.
 */
private fun stepWithCornerGlide(
    curX: Float,
    curY: Float,
    dx: Float,
    dy: Float,
    speed: Float,
    radius: Float
): Offset {
    var nx = curX
    var ny = curY
    val tryFullX = curX + dx
    val tryFullY = curY + dy
    if (isWalkable(tryFullX, tryFullY, radius)) {
        return Offset(tryFullX, tryFullY)
    }

    val xMoved = if (abs(dx) > 0.01f && isWalkable(tryFullX, ny, radius)) {
        nx = tryFullX
        true
    } else false

    val yMoved = if (abs(dy) > 0.01f && isWalkable(nx, tryFullY, radius)) {
        ny = tryFullY
        true
    } else false

    // Corner-nudge when blocked on X: steer gently along Y toward open doorway/corridor
    if (!xMoved && abs(dx) > 0.3f) {
        val nudgeSpeed = speed * 0.72f
        val preferredSign = if (dy >= 0f) 1f else -1f
        val probes = listOf(6f, 12f, 18f, 24f)
        var nudged = false
        for (sign in listOf(preferredSign, -preferredSign)) {
            if (probes.any { p -> isWalkable(tryFullX, ny + sign * p, radius) }) {
                val candY = ny + sign * nudgeSpeed
                if (isWalkable(nx, candY, radius)) {
                    ny = candY
                    if (isWalkable(nx + dx * 0.5f, ny, radius)) nx += dx * 0.5f
                    nudged = true
                    break
                }
            }
        }
        if (nudged) return Offset(nx, ny)
    }

    // Corner-nudge when blocked on Y: steer gently along X toward open doorway/corridor
    if (!yMoved && abs(dy) > 0.3f) {
        val nudgeSpeed = speed * 0.72f
        val preferredSign = if (dx >= 0f) 1f else -1f
        val probes = listOf(6f, 12f, 18f, 24f)
        for (sign in listOf(preferredSign, -preferredSign)) {
            if (probes.any { p -> isWalkable(nx + sign * p, tryFullY, radius) }) {
                val candX = nx + sign * nudgeSpeed
                if (isWalkable(candX, ny, radius)) {
                    nx = candX
                    if (isWalkable(nx, ny + dy * 0.5f, radius)) ny += dy * 0.5f
                    break
                }
            }
        }
    }

    return Offset(nx, ny)
}

private fun currentRoomOf(x: Float, y: Float): MapRoom? {
    val pt = Offset(x, y)
    return WORLD_ROOMS.firstOrNull { it.bounds.contains(pt) }
}

private fun currentRoomName(x: Float, y: Float): String =
    currentRoomOf(x, y)?.label ?: "🚪 순환 복도"

@Composable
fun MafiaMapPlayArea(
    modifier: Modifier = Modifier,
    liveSession: LiveRoomSession? = null,
    onSessionUpdated: (LiveRoomSession) -> Unit = {}
) {
    val scope = rememberCoroutineScope()

    // Spawn in Central Plaza just below the meeting bell table
    var playerX by remember { mutableFloatStateOf(672f) }
    var playerY by remember { mutableFloatStateOf(462f) }
    var facingRight by remember { mutableStateOf(true) }
    var walkPhase by remember { mutableFloatStateOf(0f) }

    // Player base skin & Chameleon 15s disguise state
    val baseSkin = PickleRoleSkin.GREEN_P
    var disguisedSkin by remember { mutableStateOf<PickleRoleSkin?>(null) }
    var disguiseRemainSec by remember { mutableIntStateOf(0) }
    val shownSkin = disguisedSkin ?: baseSkin

    // Human 3-player PvP role (synced from live room if game started, else local toggle)
    var localRole by remember { mutableStateOf(PvpHumanRole.MAFIA_A) }
    val activeRole = remember(liveSession?.roleId, liveSession?.gameStarted, localRole) {
        if (liveSession?.gameStarted == true) {
            PvpHumanRole.entries.firstOrNull { it.id == liveSession.roleId } ?: localRole
        } else {
            localRole
        }
    }

    // Kill cooldown (10s) & brief auto-hiding floating toast (no permanent tutorial text)
    var killCooldownSec by remember { mutableIntStateOf(0) }
    var toastMsg by remember { mutableStateOf<String?>(null) }
    var toastSeq by remember { mutableIntStateOf(0) }
    fun showToast(msg: String) {
        toastMsg = msg
        toastSeq += 1
    }
    LaunchedEffect(toastSeq) {
        if (toastMsg != null) {
            delay(2300L)
            toastMsg = null
        }
    }

    // 5 AI Citizens patrolling state + real witness logs recorded when they see the player
    var aiCitizens by remember {
        mutableStateOf(
            FIVE_AI_CITIZENS.map { spec ->
                val start = spec.waypoints.first()
                AiCitizenState(
                    spec = spec,
                    x = start.x,
                    y = start.y,
                    wpIndex = 1 % spec.waypoints.size,
                    facingRight = true,
                    walkPhase = 0f
                )
            }
        )
    }
    var witnessLogs by remember { mutableStateOf<List<String>>(emptyList()) }
    var meetingBanner by remember { mutableStateOf<String?>(null) }
    var localMeetingOpen by remember { mutableStateOf(false) }
    var blackoutRemainSec by remember { mutableIntStateOf(0) }
    var completedTasks by remember { mutableIntStateOf(0) }

    val showMeetingOverlay = localMeetingOpen ||
        liveSession?.phase == "MEETING" ||
        liveSession?.phase == "RESULT"

    val context = LocalContext.current
    val hatPrefs = remember { context.getSharedPreferences("pickle_mafia_prefs", Context.MODE_PRIVATE) }
    var selectedHat by remember {
        mutableStateOf(PenguinHat.fromId(hatPrefs.getString("selected_hat", PenguinHat.NONE.name)))
    }
    var hatPickerOpen by remember { mutableStateOf(false) }

    val mapBmp = ImageBitmap.imageResource(id = R.drawable.map_wide_manor)
    val greenPBmp = ImageBitmap.imageResource(id = R.drawable.pickle_green_p)
    val redGBmp = ImageBitmap.imageResource(id = R.drawable.pickle_red_g)
    val blueBBmp = ImageBitmap.imageResource(id = R.drawable.pickle_blue_b)
    val lavenderHBmp = ImageBitmap.imageResource(id = R.drawable.pickle_lavender_h)
    val deadGreenBmp = ImageBitmap.imageResource(id = R.drawable.penguin_dead_green)
    val deadRedBmp = ImageBitmap.imageResource(id = R.drawable.penguin_dead_red)
    val deadBlueBmp = ImageBitmap.imageResource(id = R.drawable.penguin_dead_blue)
    val deadPurpleBmp = ImageBitmap.imageResource(id = R.drawable.penguin_dead_purple)
    val hatDetectiveBmp = ImageBitmap.imageResource(id = R.drawable.hat_detective)
    val hatFedoraBmp = ImageBitmap.imageResource(id = R.drawable.hat_fedora)
    val hatPropellerBmp = ImageBitmap.imageResource(id = R.drawable.hat_propeller)
    val hatCrownBmp = ImageBitmap.imageResource(id = R.drawable.hat_crown)
    val hatBeretBmp = ImageBitmap.imageResource(id = R.drawable.hat_beret)
    val hatChefBmp = ImageBitmap.imageResource(id = R.drawable.hat_chef)

    fun hatBitmapFor(hat: PenguinHat): ImageBitmap? = when (hat) {
        PenguinHat.NONE -> null
        PenguinHat.DETECTIVE -> hatDetectiveBmp
        PenguinHat.FEDORA -> hatFedoraBmp
        PenguinHat.PROPELLER -> hatPropellerBmp
        PenguinHat.CROWN -> hatCrownBmp
        PenguinHat.BERET -> hatBeretBmp
        PenguinHat.CHEF -> hatChefBmp
    }

    fun bitmapFor(skin: PickleRoleSkin): ImageBitmap = when (skin) {
        PickleRoleSkin.GREEN_P -> greenPBmp
        PickleRoleSkin.RED_G -> redGBmp
        PickleRoleSkin.BLUE_B -> blueBBmp
        PickleRoleSkin.LAVENDER_H -> lavenderHBmp
    }

    fun deadBitmapFor(skin: PickleRoleSkin): ImageBitmap = when (skin) {
        PickleRoleSkin.GREEN_P -> deadGreenBmp
        PickleRoleSkin.RED_G -> deadRedBmp
        PickleRoleSkin.BLUE_B -> deadBlueBmp
        PickleRoleSkin.LAVENDER_H -> deadPurpleBmp
    }

    fun skinFromId(id: String): PickleRoleSkin =
        PickleRoleSkin.entries.firstOrNull { it.name == id } ?: PickleRoleSkin.RED_G

    // Normalized 8-direction movement vector & zero-lag touch-follow / tap-to-move
    var moveVec by remember { mutableStateOf(Offset.Zero) }
    var tapTarget by remember { mutableStateOf<Offset?>(null) }
    var isMapHolding by remember { mutableStateOf(false) }
    val mapTouch = remember { MapTouchHolder() }
    var mapCanvasSize by remember { mutableStateOf(IntSize.Zero) }
    val isMoving = moveVec != Offset.Zero || tapTarget != null || isMapHolding

    // Map Emote Radial Wheel state (pure visual expression, 2.5s display, 2s cooldown)
    var emoteWheelOpen by remember { mutableStateOf(false) }
    var activeEmote by remember { mutableStateOf<String?>(null) }
    var emoteHideAtMs by remember { mutableLongStateOf(0L) }
    var emoteCooldownSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(emoteHideAtMs) {
        if (emoteHideAtMs > 0L) {
            delay(2500L)
            if (System.currentTimeMillis() >= emoteHideAtMs - 50L) {
                activeEmote = null
            }
        }
    }

    // 1s timer for Kill cooldown, Chameleon disguise, Blackout, & Emote cooldown
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            if (killCooldownSec > 0) killCooldownSec--
            if (emoteCooldownSec > 0) emoteCooldownSec--
            if (blackoutRemainSec > 0) {
                blackoutRemainSec--
                if (blackoutRemainSec == 0) {
                    showToast("💡 전력 복구")
                }
            }
            if (disguiseRemainSec > 0) {
                disguiseRemainSec--
                if (disguiseRemainSec == 0) {
                    disguisedSkin = null
                    showToast("🎨 위장 해제")
                }
            }
        }
    }

    // Smooth 60fps player + 5 AI citizens patrol + body discovery loop
    LaunchedEffect(showMeetingOverlay) {
        if (showMeetingOverlay) return@LaunchedEffect
        val speed = 4.7f
        val radius = 11f
        var witnessTick = 0
        var smoothVx = 0f
        var smoothVy = 0f

        while (true) {
            val v = moveVec
            var desiredVx = 0f
            var desiredVy = 0f
            var activeMove = false

            if (v != Offset.Zero) {
                tapTarget = null
                desiredVx = v.x * speed
                desiredVy = v.y * speed
                activeMove = true
            } else if (mapTouch.active && mapCanvasSize.width > 0 && mapCanvasSize.height > 0) {
                // Continuous zero-lag hold-to-follow: recompute world target from live camera every frame
                val w = mapCanvasSize.width.toFloat()
                val h = mapCanvasSize.height.toFloat()
                val sc = (w / 310f).coerceAtLeast(1.15f)
                val drawW = (WORLD_W * sc).roundToInt()
                val drawH = (WORLD_H * sc).roundToInt()
                val camX = (w / 2f - playerX * sc).coerceIn((w - drawW).coerceAtMost(0f), 0f)
                val camY = (h / 2f - playerY * sc).coerceIn((h - drawH).coerceAtMost(0f), 0f)
                val wx = ((mapTouch.screenX - camX) / sc).coerceIn(28f, WORLD_W - 28f)
                val wy = ((mapTouch.screenY - camY) / sc).coerceIn(28f, WORLD_H - 28f)
                tapTarget = Offset(wx, wy)

                val tdx = wx - playerX
                val tdy = wy - playerY
                val tdist = hypot(tdx, tdy)
                if (tdist > speed + 3f) {
                    desiredVx = (tdx / tdist) * speed
                    desiredVy = (tdy / tdist) * speed
                    activeMove = true
                }
            } else {
                val target = tapTarget
                if (target != null) {
                    val tdx = target.x - playerX
                    val tdy = target.y - playerY
                    val tdist = hypot(tdx, tdy)
                    if (tdist <= speed + 4f) {
                        tapTarget = null
                    } else {
                        desiredVx = (tdx / tdist) * speed
                        desiredVy = (tdy / tdist) * speed
                        activeMove = true
                    }
                }
            }

            if (activeMove) {
                // Smooth steering interpolation so direction/corner turns feel fluid
                smoothVx += (desiredVx - smoothVx) * 0.34f
                smoothVy += (desiredVy - smoothVy) * 0.34f
                if (smoothVx < -0.25f) facingRight = false
                else if (smoothVx > 0.25f) facingRight = true

                val prevX = playerX
                val prevY = playerY
                val stepped = stepWithCornerGlide(playerX, playerY, smoothVx, smoothVy, speed, radius)
                playerX = stepped.x
                playerY = stepped.y

                val movedDist = hypot(playerX - prevX, playerY - prevY)
                if (movedDist < 0.25f && !mapTouch.active && v == Offset.Zero) {
                    tapTarget = null
                    smoothVx = 0f
                    smoothVy = 0f
                } else {
                    walkPhase += 0.35f
                }
            } else {
                smoothVx *= 0.5f
                smoothVy *= 0.5f
            }

            // Advance alive AI citizens
            val updatedList = aiCitizens.map { st ->
                if (!st.alive) return@map st
                val target = st.spec.waypoints[st.wpIndex]
                val dx = target.x - st.x
                val dy = target.y - st.y
                val dist = hypot(dx, dy)
                if (dist <= st.spec.speed + 1f) {
                    st.copy(
                        x = target.x,
                        y = target.y,
                        wpIndex = (st.wpIndex + 1) % st.spec.waypoints.size,
                        walkPhase = st.walkPhase + 0.25f
                    )
                } else {
                    val nx = dx / dist
                    val ny = dy / dist
                    st.copy(
                        x = st.x + nx * st.spec.speed,
                        y = st.y + ny * st.spec.speed,
                        facingRight = if (abs(nx) > 0.05f) nx > 0f else st.facingRight,
                        walkPhase = st.walkPhase + 0.25f
                    )
                }
            }

            // Check if any alive AI citizen discovers an unreported dead body!
            var discoveredBodyId: String? = null
            var discovererName: String? = null
            var bodyRoomLabel: String? = null
            val bodies = updatedList.filter { !it.alive && !it.bodyReported }
            if (bodies.isNotEmpty()) {
                for (citizen in updatedList.filter { it.alive }) {
                    val hitBody = bodies.firstOrNull { hypot(it.x - citizen.x, it.y - citizen.y) < 92f }
                    if (hitBody != null) {
                        discoveredBodyId = hitBody.spec.id
                        discovererName = citizen.spec.displayName
                        bodyRoomLabel = currentRoomName(hitBody.x, hitBody.y)
                        break
                    }
                }
            }

            aiCitizens = if (discoveredBodyId != null) {
                updatedList.map { if (it.spec.id == discoveredBodyId) it.copy(bodyReported = true) else it }
            } else {
                updatedList
            }

            if (discoveredBodyId != null && discovererName != null && bodyRoomLabel != null) {
                val alert = "🚨 [시체 발견!] $discovererName 가 $bodyRoomLabel 에서 쓰러진 AI 시민을 발견해 광장 회의를 소집했습니다!"
                meetingBanner = alert
                witnessLogs = (witnessLogs + alert).takeLast(8)
                val sess = liveSession
                if (sess != null) {
                    scope.launch {
                        val updated = PairingClient.setMeetingPhase(sess, "START")
                        onSessionUpdated(updated)
                    }
                } else {
                    localMeetingOpen = true
                }
                break
            }

            // Every ~1.5s record real spatial witness logs when an alive AI citizen sees the player
            witnessTick++
            if (witnessTick % 90 == 0) {
                val myRoom = currentRoomOf(playerX, playerY)
                if (myRoom != null) {
                    val witness = updatedList.firstOrNull { st ->
                        st.alive && hypot(st.x - playerX, st.y - playerY) < 165f
                    }
                    if (witness != null) {
                        val perceived = shownSkin.label
                        val logEntry = "${witness.spec.displayName}: ${myRoom.label}에서 $perceived 개체를 목격했습니다."
                        if (witnessLogs.lastOrNull() != logEntry) {
                            witnessLogs = (witnessLogs + logEntry).takeLast(8)
                        }
                    }
                }
            }

            delay(16L)
        }
    }

    // Sync live multiplayer room state every 2s when connected
    LaunchedEffect(liveSession?.roomCode, liveSession?.pairToken) {
        val initial = liveSession ?: return@LaunchedEffect
        var current = initial
        while (true) {
            val myRoomFull = currentRoomName(playerX, playerY)
            current = PairingClient.syncState(
                session = current,
                ownerRoom = myRoomFull,
                ownerX = playerX,
                ownerY = playerY,
                facingRight = facingRight,
                skinId = shownSkin.name,
                skinLabel = shownSkin.label,
                visibleNpcs = witnessLogs.takeLast(3),
                wallPeekSummary = "생존 AI 시민 ${aiCitizens.count { it.alive }}명",
                emote = activeEmote,
                hatId = selectedHat.name
            )
            onSessionUpdated(current)
            delay(2000L)
        }
    }

    val remotePlayers = liveSession?.otherPlayers.orEmpty()
    val roomLabel = remember(playerX, playerY) { currentRoomName(playerX, playerY) }
    val aliveAiCount = aiCitizens.count { it.alive }
    val killTarget = remember(aiCitizens, playerX, playerY) {
        aiCitizens.firstOrNull { it.alive && hypot(it.x - playerX, it.y - playerY) < 95f }
    }
    val nearbyInteractable = remember(playerX, playerY) {
        WORLD_INTERACTABLES.firstOrNull { hypot(it.pos.x - playerX, it.pos.y - playerY) < 92f }
    }

    val darkOutline = Color(0xFF232B3A)
    val accentYellow = Color(0xFFF3B73F)

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Top Compact Status Bar: Location + Alive AI + Meeting button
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
                text = "$roomLabel · 🤖$aliveAiCount",
                color = accentYellow,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tap role badge directly to cycle test roles (MAFIA_A -> MAFIA_B -> DODO)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (activeRole.isMafia) Color(0xFF6B2430) else Color(0xFF543C78))
                        .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(7.dp))
                        .clickable {
                            val list = PvpHumanRole.entries
                            val next = list[(list.indexOf(activeRole) + 1) % list.size]
                            localRole = next
                            showToast(next.shortLabel)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (disguiseRemainSec > 0) "🎨 ${disguiseRemainSec}s" else activeRole.shortLabel,
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFFD94436))
                        .clickable {
                            meetingBanner = "🔔 긴급 회의"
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
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text("🔔 회의", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // If Meeting / Voting phase is active, show MeetingChatOverlay with real AI witness logs!
        if (showMeetingOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 6.dp)
            ) {
                MeetingChatOverlay(
                    liveSession = liveSession,
                    playerRole = activeRole,
                    playerSkin = shownSkin,
                    playerHat = selectedHat,
                    aiCitizens = aiCitizens,
                    witnessLogs = witnessLogs,
                    meetingBanner = meetingBanner,
                    onAiCitizenEjected = { ejectedId ->
                        aiCitizens = aiCitizens.map { if (it.spec.id == ejectedId) it.copy(alive = false, bodyReported = true) else it }
                    },
                    onSessionUpdated = onSessionUpdated,
                    onCloseLocalMeeting = {
                        localMeetingOpen = false
                        meetingBanner = null
                    }
                )
            }
            return@Column
        }

        // Full-Vision Goose-Goose-Duck style 8-room 2D Map (Crystal Clear!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1A222D))
                .border(2.dp, darkOutline, RoundedCornerShape(16.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { mapCanvasSize = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (emoteWheelOpen || hatPickerOpen) {
                                emoteWheelOpen = false
                                hatPickerOpen = false
                                do {
                                    val ev = awaitPointerEvent()
                                } while (ev.changes.any { it.pressed })
                                return@awaitEachGesture
                            }
                            mapTouch.screenX = down.position.x
                            mapTouch.screenY = down.position.y
                            mapTouch.active = true
                            isMapHolding = true
                            if (mapCanvasSize.width > 0 && mapCanvasSize.height > 0) {
                                val w = mapCanvasSize.width.toFloat()
                                val h = mapCanvasSize.height.toFloat()
                                val sc = (w / 310f).coerceAtLeast(1.15f)
                                val drawW = (WORLD_W * sc).roundToInt()
                                val drawH = (WORLD_H * sc).roundToInt()
                                val camX = (w / 2f - playerX * sc).coerceIn((w - drawW).coerceAtMost(0f), 0f)
                                val camY = (h / 2f - playerY * sc).coerceIn((h - drawH).coerceAtMost(0f), 0f)
                                tapTarget = Offset(
                                    ((down.position.x - camX) / sc).coerceIn(28f, WORLD_W - 28f),
                                    ((down.position.y - camY) / sc).coerceIn(28f, WORLD_H - 28f)
                                )
                            }
                            try {
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val activeChange = ev.changes.firstOrNull { it.pressed }
                                    if (activeChange == null) {
                                        break
                                    }
                                    mapTouch.screenX = activeChange.position.x
                                    mapTouch.screenY = activeChange.position.y
                                }
                            } finally {
                                mapTouch.active = false
                                isMapHolding = false
                            }
                        }
                    }
            ) {
                // Expanded 1.5x deeper map scale for spacious Goose-Goose-Duck exploration
                val scale = (size.width / 310f).coerceAtLeast(1.15f)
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

                // 1) Wide 8-room map artwork (Full Vision!)
                drawImage(
                    image = mapBmp,
                    dstOffset = IntOffset(camOffsetX.roundToInt(), camOffsetY.roundToInt()),
                    dstSize = IntSize(mapDrawW, mapDrawH)
                )

                val namePaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    textAlign = android.graphics.Paint.Align.CENTER
                    textSize = 15f * scale
                    isFakeBoldText = true
                    color = android.graphics.Color.WHITE
                }

                // 1.5) Draw 6 interactive map objects with glowing proximity rings
                WORLD_INTERACTABLES.forEach { obj ->
                    val sp = worldToScreen(obj.pos.x, obj.pos.y)
                    val isNear = nearbyInteractable?.id == obj.id
                    drawCircle(
                        color = if (isNear) Color(0x66F3B73F) else Color(0x3347C8FF),
                        radius = (if (isNear) 28f else 20f) * scale,
                        center = sp
                    )
                    drawCircle(
                        color = if (isNear) Color(0xFFF3B73F) else Color(0xAA6AD7FF),
                        radius = (if (isNear) 28f else 20f) * scale,
                        center = sp,
                        style = Stroke(width = 2.2f * scale)
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        obj.emoji,
                        sp.x,
                        sp.y + 6f * scale,
                        namePaint
                    )
                }

                // 2) Draw 5 AI Citizens (alive patrol or dead body marker ☠️)
                aiCitizens.forEach { st ->
                    val sp = worldToScreen(st.x, st.y)
                    if (st.alive) {
                        val npcBob = abs(sin(st.walkPhase)) * 4.5f * scale
                        val npcTilt = sin(st.walkPhase) * 4f
                        drawPickleSprite(
                            bitmap = bitmapFor(st.spec.skin),
                            center = sp,
                            bobOffset = npcBob,
                            tiltDeg = npcTilt,
                            scale = scale,
                            facingRight = st.facingRight,
                            hatBitmap = hatBitmapFor(st.spec.hat)
                        )
                        val nameY = if (st.spec.hat != PenguinHat.NONE) sp.y - 42f * scale else sp.y - 32f * scale
                        drawContext.canvas.nativeCanvas.drawText(
                            st.spec.displayName,
                            sp.x,
                            nameY,
                            namePaint
                        )
                    } else {
                        // Knocked-out penguin body sprite on the floor
                        drawPickleSprite(
                            bitmap = deadBitmapFor(st.spec.skin),
                            center = sp,
                            bobOffset = 0f,
                            tiltDeg = 0f,
                            scale = scale * 1.05f,
                            facingRight = st.facingRight
                        )
                    }
                }

                // 3) Draw real remote human players (Rival Mafia / Dodo)
                remotePlayers.forEach { rp ->
                    val sp = worldToScreen(rp.ownerX, rp.ownerY)
                    val rpHat = PenguinHat.fromId(rp.hatId)
                    drawPickleSprite(
                        bitmap = bitmapFor(skinFromId(rp.skinId)),
                        center = sp,
                        bobOffset = 0f,
                        tiltDeg = 0f,
                        scale = scale,
                        facingRight = rp.facingRight,
                        hatBitmap = hatBitmapFor(rpHat)
                    )
                    val nameY = if (rpHat != PenguinHat.NONE) sp.y - 42f * scale else sp.y - 32f * scale
                    drawContext.canvas.nativeCanvas.drawText(
                        rp.ownerName,
                        sp.x,
                        nameY,
                        namePaint
                    )
                    if (!rp.emote.isNullOrBlank()) {
                        drawEmoteBubble(
                            center = Offset(sp.x, sp.y - if (rpHat != PenguinHat.NONE) 10f * scale else 0f),
                            emoji = rp.emote,
                            scale = scale
                        )
                    }
                }

                // 3.5) Tap-to-move destination ring on floor
                val curTap = tapTarget
                if (curTap != null) {
                    val tsp = worldToScreen(curTap.x, curTap.y)
                    drawCircle(
                        color = Color(0x445FA838),
                        radius = 16f * scale,
                        center = tsp
                    )
                    drawCircle(
                        color = Color(0xFF8BE28B),
                        radius = 16f * scale,
                        center = tsp,
                        style = Stroke(width = 2.2f * scale)
                    )
                }

                // 4) Draw player's own Penguin character (shows disguised skin when Chameleon active!)
                val playerScreen = worldToScreen(playerX, playerY)
                val bobOffset = if (isMoving) abs(sin(walkPhase)) * 5.5f * scale else 0f
                val tiltDeg = if (isMoving) sin(walkPhase) * 5f else 0f
                drawPickleSprite(
                    bitmap = bitmapFor(shownSkin),
                    center = playerScreen,
                    bobOffset = bobOffset,
                    tiltDeg = tiltDeg,
                    scale = scale,
                    facingRight = facingRight,
                    hatBitmap = hatBitmapFor(selectedHat)
                )
                val myEmote = activeEmote
                if (!myEmote.isNullOrBlank()) {
                    drawEmoteBubble(
                        center = Offset(
                            playerScreen.x,
                            playerScreen.y - bobOffset - if (selectedHat != PenguinHat.NONE) 10f * scale else 0f
                        ),
                        emoji = myEmote,
                        scale = scale
                    )
                }

                // Blackout sabotage dimming overlay (when 발전실 power switch triggered)
                if (blackoutRemainSec > 0) {
                    drawRect(color = Color(0x99060A14))
                    drawCircle(
                        color = Color(0x33FFF0B3),
                        radius = 120f * scale,
                        center = playerScreen
                    )
                }
            }

            // Brief auto-hiding floating toast pill (top-center inside map)
            val currentToast = toastMsg
            if (!currentToast.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xDD141E30))
                        .border(1.dp, accentYellow, RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = currentToast,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Floating Bottom-Left 8-way D-Pad (Goose Goose Duck style — leaves full screen for map)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Circular8WayPad(
                    onDirectionVectorChanged = { moveVec = it }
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

            // Bottom-Right Map Emote Trigger & 6-Emote Radial Wheel
            if (emoteWheelOpen) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(164.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(156.dp)
                            .clip(CircleShape)
                            .background(Color(0xD8141E30))
                            .border(1.5.dp, accentYellow, CircleShape)
                    )
                    MAP_EMOTES.forEachIndexed { idx, emoji ->
                        val angleRad = (idx * 60.0 - 90.0) * PI / 180.0
                        val offX = (cos(angleRad) * 52.0).dp
                        val offY = (sin(angleRad) * 52.0).dp
                        Box(
                            modifier = Modifier
                                .offset(x = offX, y = offY)
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF253754))
                                .border(1.dp, Color(0xFF5A7399), CircleShape)
                                .clickable {
                                    emoteWheelOpen = false
                                    if (emoteCooldownSec == 0) {
                                        activeEmote = emoji
                                        emoteHideAtMs = System.currentTimeMillis() + 2500L
                                        emoteCooldownSec = 2
                                        val sess = liveSession
                                        if (sess != null) {
                                            scope.launch {
                                                val updated = PairingClient.syncState(
                                                    session = sess,
                                                    ownerRoom = currentRoomName(playerX, playerY),
                                                    ownerX = playerX,
                                                    ownerY = playerY,
                                                    facingRight = facingRight,
                                                    skinId = shownSkin.name,
                                                    skinLabel = shownSkin.label,
                                                    visibleNpcs = witnessLogs.takeLast(3),
                                                    wallPeekSummary = "생존 AI 시민 ${aiCitizens.count { it.alive }}명",
                                                    emote = emoji,
                                                    hatId = selectedHat.name
                                                )
                                                onSessionUpdated(updated)
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 18.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF3A4D6B))
                            .clickable { emoteWheelOpen = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✕", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Floating Hat Picker Panel (modular cosmetic hat switcher)
                    if (hatPickerOpen) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 280.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xEE141E30))
                                .border(1.5.dp, accentYellow, RoundedCornerShape(12.dp))
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🎩 모자 장착 (${selectedHat.label})",
                                    color = accentYellow,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "✕",
                                    color = Color(0xFFAEC0D8),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { hatPickerOpen = false }
                                        .padding(horizontal = 4.dp)
                                )
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(PenguinHat.entries) { hat ->
                                    val active = hat == selectedHat
                                    Column(
                                        modifier = Modifier
                                            .width(50.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (active) Color(0xFF3A5230) else Color(0xFF21314A))
                                            .border(
                                                1.5.dp,
                                                if (active) accentYellow else Color(0xFF445A7C),
                                                RoundedCornerShape(9.dp)
                                            )
                                            .clickable {
                                                selectedHat = hat
                                                hatPrefs.edit().putString("selected_hat", hat.name).apply()
                                                hatPickerOpen = false
                                                showToast(if (hat == PenguinHat.NONE) "🎩 해제" else "🎩 ${hat.label}")
                                                val sess = liveSession
                                                if (sess != null) {
                                                    scope.launch {
                                                        val updated = PairingClient.syncState(
                                                            session = sess,
                                                            ownerRoom = currentRoomName(playerX, playerY),
                                                            ownerX = playerX,
                                                            ownerY = playerY,
                                                            facingRight = facingRight,
                                                            skinId = shownSkin.name,
                                                            skinLabel = shownSkin.label,
                                                            visibleNpcs = witnessLogs.takeLast(3),
                                                            wallPeekSummary = "생존 AI 시민 ${aiCitizens.count { it.alive }}명",
                                                            emote = activeEmote,
                                                            hatId = hat.name
                                                        )
                                                        onSessionUpdated(updated)
                                                    }
                                                }
                                            }
                                            .padding(vertical = 5.dp, horizontal = 3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(32.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (hat.drawableRes != null) {
                                                Image(
                                                    painter = painterResource(id = hat.drawableRes),
                                                    contentDescription = hat.label,
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                            } else {
                                                Text(
                                                    text = "🚫",
                                                    fontSize = 15.sp
                                                )
                                            }
                                        }
                                        Text(
                                            text = hat.label,
                                            color = if (active) accentYellow else Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Contextual Interact button (ONLY appears when standing near one of the 6 room objects!)
                    val obj = nearbyInteractable
                    if (obj != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color(0xEE0E8FA8))
                                .border(1.5.dp, Color(0xFF9DF0FF), RoundedCornerShape(22.dp))
                                .clickable {
                                    when (obj.id) {
                                        "power_switch" -> {
                                            if (blackoutRemainSec > 0) {
                                                blackoutRemainSec = 0
                                                showToast("💡 전력 복구")
                                            } else {
                                                blackoutRemainSec = 8
                                                witnessLogs = (witnessLogs + "⚡ 발전실 정전 발생").takeLast(8)
                                                showToast("⚡ 정전 8초")
                                            }
                                        }
                                        "med_scan" -> {
                                            completedTasks += 1
                                            witnessLogs = (witnessLogs + "💉 병원: ${shownSkin.label} 스캔").takeLast(8)
                                            showToast("💉 스캔 완료 (${completedTasks})")
                                        }
                                        "cctv" -> {
                                            val summary = aiCitizens.filter { it.alive }.take(3).joinToString(" · ") {
                                                "${it.spec.skin.label}(${currentRoomName(it.x, it.y).replace(Regex("[^가-힣]"), "")})"
                                            }
                                            showToast("📹 $summary")
                                        }
                                        "coffee" -> {
                                            completedTasks += 1
                                            witnessLogs = (witnessLogs + "☕ 식당: ${shownSkin.label} 커피").takeLast(8)
                                            showToast("☕ 커피 완료 (${completedTasks})")
                                        }
                                        "alarm_lever" -> {
                                            witnessLogs = (witnessLogs + "🚨 창고 경보 (${shownSkin.label})").takeLast(8)
                                            showToast("🚨 창고 경보")
                                        }
                                        "plaza_bell" -> {
                                            meetingBanner = "🔔 광장 비상 회의"
                                            localMeetingOpen = true
                                        }
                                    }
                                }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val shortInteract = when {
                                obj.id == "power_switch" && blackoutRemainSec > 0 -> "💡 전력 복구"
                                else -> "${obj.emoji} ${obj.name}"
                            }
                            Text(
                                text = shortInteract,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    // Row 1: Utility icons (Hat + Emote)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Hat cosmetic trigger button
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (hatPickerOpen) Color(0xFF334E2E) else Color(0xE01C2B42))
                                .border(
                                    1.5.dp,
                                    if (hatPickerOpen || selectedHat != PenguinHat.NONE) accentYellow else Color(0xFF566B8A),
                                    CircleShape
                                )
                                .clickable {
                                    hatPickerOpen = !hatPickerOpen
                                    emoteWheelOpen = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selectedHat.drawableRes != null) {
                                Image(
                                    painter = painterResource(id = selectedHat.drawableRes!!),
                                    contentDescription = selectedHat.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else {
                                Text(text = "🎩", fontSize = 17.sp)
                            }
                        }

                        // Map Emote trigger button
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (emoteCooldownSec > 0) Color(0xCC243247) else Color(0xE01C2B42))
                                .border(
                                    1.5.dp,
                                    if (emoteCooldownSec > 0) Color(0xFF566B8A) else accentYellow,
                                    CircleShape
                                )
                                .clickable(enabled = emoteCooldownSec == 0) {
                                    hatPickerOpen = false
                                    emoteWheelOpen = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (emoteCooldownSec > 0) "${emoteCooldownSec}s" else "😊",
                                color = Color.White,
                                fontSize = if (emoteCooldownSec > 0) 11.sp else 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Row 2: Main Goose Goose Duck-style Circular Action Buttons (Disguise + Kill / Dodo Aggro)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        if (activeRole.isMafia) {
                            // Disguise circular button
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .background(if (disguiseRemainSec > 0) Color(0xE8D49B2A) else Color(0xE8F3B73F))
                                    .border(2.dp, Color(0xFF162032), CircleShape)
                                    .clickable {
                                        val pool = PickleRoleSkin.entries.filter { it != shownSkin }
                                        disguisedSkin = pool.random()
                                        disguiseRemainSec = 15
                                        showToast("🎨 ${disguisedSkin!!.label} 위장")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(text = "🎨", fontSize = 16.sp)
                                    Text(
                                        text = if (disguiseRemainSec > 0) "${disguiseRemainSec}s" else "위장",
                                        color = Color(0xFF162032),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            // Big Kill circular button
                            val canKill = killTarget != null && killCooldownSec == 0
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(if (canKill) Color(0xF0D94436) else Color(0xCC2C2630))
                                    .border(
                                        2.5.dp,
                                        if (canKill) Color(0xFFFFB4A8) else Color(0xFF564B58),
                                        CircleShape
                                    )
                                    .clickable(enabled = canKill) {
                                        val victim = killTarget ?: return@clickable
                                        aiCitizens = aiCitizens.map {
                                            if (it.spec.id == victim.spec.id) it.copy(alive = false) else it
                                        }
                                        killCooldownSec = 10
                                        showToast("🔪 ${victim.spec.displayName} 제거")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(text = "🔪", fontSize = 21.sp)
                                    Text(
                                        text = if (killCooldownSec > 0) "${killCooldownSec}s" else "제거",
                                        color = if (canKill) Color.White else Color(0xFF9E8D93),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        } else {
                            // Dodo big circular aggro button
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xF08B5CF6))
                                    .border(2.5.dp, Color(0xFFD8B4FE), CircleShape)
                                    .clickable {
                                        val logEntry = "⚠️ $roomLabel: ${shownSkin.label} 수상함"
                                        witnessLogs = (witnessLogs + logEntry).takeLast(8)
                                        showToast("🎭 어그로 완료")
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(text = "🎭", fontSize = 21.sp)
                                    Text(
                                        text = "어그로",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawPickleSprite(
    bitmap: ImageBitmap,
    center: Offset,
    bobOffset: Float,
    tiltDeg: Float,
    scale: Float,
    facingRight: Boolean,
    hatBitmap: ImageBitmap? = null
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
        if (hatBitmap != null) {
            val hatSize = (spriteSize * 0.56f).roundToInt().coerceAtLeast(16)
            val hatCx = -(spriteSize * 0.01f).roundToInt()
            val hatCy = -(spriteSize * 0.45f).roundToInt()
            drawImage(
                image = hatBitmap,
                dstOffset = IntOffset(hatCx - hatSize / 2, hatCy - hatSize / 2),
                dstSize = IntSize(hatSize, hatSize)
            )
        }
    }
}

private fun DrawScope.drawEmoteBubble(
    center: Offset,
    emoji: String,
    scale: Float
) {
    val bubbleW = 36f * scale
    val bubbleH = 30f * scale
    val topLeft = Offset(center.x - bubbleW / 2f, center.y - 68f * scale)
    drawRoundRect(
        color = Color(0xF8FFFFFF),
        topLeft = topLeft,
        size = Size(bubbleW, bubbleH),
        cornerRadius = CornerRadius(12f * scale, 12f * scale)
    )
    drawRoundRect(
        color = Color(0xFF232B3A),
        topLeft = topLeft,
        size = Size(bubbleW, bubbleH),
        cornerRadius = CornerRadius(12f * scale, 12f * scale),
        style = Stroke(width = 2f * scale)
    )
    val emotePaint = android.graphics.Paint().apply {
        isAntiAlias = true
        textAlign = android.graphics.Paint.Align.CENTER
        textSize = 18f * scale
    }
    drawContext.canvas.nativeCanvas.drawText(
        emoji,
        center.x,
        topLeft.y + bubbleH * 0.72f,
        emotePaint
    )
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

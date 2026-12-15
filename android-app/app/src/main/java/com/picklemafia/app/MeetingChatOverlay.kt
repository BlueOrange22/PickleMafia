package com.picklemafia.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CARD_TARGETS = listOf("나", "🔴 빨강", "🔵 파랑", "🟣 보라", "🟢 초록", "누군가")
private val CARD_PLACES = listOf("광장", "병원", "사무소", "도서관", "발전실", "식당", "뒷골목", "창고")
private val CARD_ACTIONS = listOf("있었음", "지나감", "수상함", "시신근처", "같이있음", "거짓말함")
private val CARD_PUNCTS = listOf(".", "?", "...", "!", "ㅋㅋ")

private const val CHAT_COOLDOWN_SEC = 4
private const val MEETING_DURATION_SEC = 45

private data class EjectionSceneData(
    val ejectedName: String?,
    val ejectedSkin: PickleRoleSkin?,
    val ejectedHat: PenguinHat,
    val headline: String,
    val subline: String,
    val juryDetails: String,
    val accentColor: Color
)

private fun buildCardSentence(
    target: String?,
    place: String?,
    action: String?,
    punct: String?
): String {
    val pu = punct.orEmpty()
    val body = when {
        target == null && place == null && action == null -> ""
        target != null && place == null && action == null -> target
        target == null && place != null && action == null -> place
        target == null && place == null && action != null -> action
        target != null && place != null && action == null -> "$place $target"
        target != null && place == null && action != null -> "$target $action"
        target == null && place != null && action != null -> when (action) {
            "있었음" -> "${place}에 있었음"
            "지나감" -> "$place 지나감"
            "시신근처" -> "$place 시신 근처"
            "같이있음" -> "${place}에서 같이 있었음"
            else -> "$place $action"
        }
        else -> when {
            target == "나" && action == "있었음" -> "나 아까 ${place}에 있었음"
            target == "나" && action == "지나감" -> "나 방금 $place 지나감"
            target == "나" && action == "시신근처" -> "나 $place 시신 근처 있었음"
            target == "나" && action == "같이있음" -> "나 ${place}에서 같이 있었음"
            target == "나" && action == "수상함" -> "나 ${place}에서 좀 수상했음"
            target == "나" && action == "거짓말함" -> "나 $place 얘기 거짓말함"
            action == "거짓말함" -> "$target $place 얘기 거짓말 같음"
            action == "수상함" -> "${place}에서 $target 좀 수상함"
            action == "시신근처" -> "$place 시신 근처에서 $target 봄"
            action == "지나감" -> "$place 쪽으로 $target 지나감"
            action == "같이있음" -> "${place}에서 ${target}이랑 같이 있었음"
            else -> "${place}에 $target 있었음"
        }
    }
    return if (body.isEmpty()) pu else "$body$pu"
}

private fun roomShortNameAt(x: Float, y: Float): String {
    return when {
        x in 522f..822f && y in 262f..538f -> "광장"
        x in 554f..790f && y in 54f..208f -> "병원"
        x in 224f..446f && y in 58f..232f -> "사무소"
        x in 898f..1120f && y in 58f..232f -> "도서관"
        x in 58f..330f && y in 298f..460f -> "발전실"
        x in 1012f..1286f && y in 298f..460f -> "식당"
        x in 556f..788f && y in 568f..710f -> "뒷골목"
        x in 898f..1140f && y in 524f..708f -> "창고"
        else -> "광장"
    }
}

private fun skinFromLabel(label: String): PickleRoleSkin = when {
    label.contains("빨강") -> PickleRoleSkin.RED_G
    label.contains("파랑") -> PickleRoleSkin.BLUE_B
    label.contains("보라") -> PickleRoleSkin.LAVENDER_H
    else -> PickleRoleSkin.GREEN_P
}

@Composable
fun MeetingChatOverlay(
    liveSession: LiveRoomSession?,
    playerRole: PvpHumanRole,
    playerSkin: PickleRoleSkin = PickleRoleSkin.GREEN_P,
    playerHat: PenguinHat = PenguinHat.NONE,
    aiCitizens: List<AiCitizenState>,
    witnessLogs: List<String>,
    meetingBanner: String?,
    onAiCitizenEjected: (String) -> Unit,
    onSessionUpdated: (LiveRoomSession) -> Unit,
    onCloseLocalMeeting: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var subTab by remember { mutableStateOf("CHAT") } // CHAT | VOTE
    var isSending by remember { mutableStateOf(false) }

    // Goose Goose Duck-style Meeting Countdown Timer (45s -> auto finalize vote)
    var meetingRemainSec by remember { mutableIntStateOf(MEETING_DURATION_SEC) }
    var voteFinalized by remember { mutableStateOf(false) }
    var pendingVoteTargetId by remember { mutableStateOf<String?>(null) } // inline confirm before locking
    var ejectionScene by remember { mutableStateOf<EjectionSceneData?>(null) }

    // 4-slot Card Combiner state (each nullable = "선택안함") — card-only, no free keyboard input
    var selTarget by remember { mutableStateOf<String?>(null) }
    var selPlace by remember { mutableStateOf<String?>(null) }
    var selAction by remember { mutableStateOf<String?>(null) }
    var selPunct by remember { mutableStateOf<String?>(null) }
    val assembledText = remember(selTarget, selPlace, selAction, selPunct) {
        buildCardSentence(selTarget, selPlace, selAction, selPunct)
    }

    // Free real-time chat with per-send cooldown
    var chatCooldownSec by remember { mutableIntStateOf(0) }

    // Seed meeting chat with short natural AI witness logs
    val initialLocalMsgs = remember(meetingBanner, witnessLogs) {
        val list = mutableListOf<ChatMessageDto>()
        list.add(
            ChatMessageDto(
                id = "sys_open",
                senderName = "시스템",
                senderSkin = "",
                text = meetingBanner ?: "🔔 광장 토론 시작! 제한시간 ${MEETING_DURATION_SEC}초 안에 토론하고 투표하세요.",
                time = "지금",
                isSystem = true
            )
        )
        if (witnessLogs.isEmpty()) {
            list.add(
                ChatMessageDto(
                    id = "ai_init_1",
                    senderName = "🤖 알파",
                    senderSkin = "🔴 빨강",
                    text = "다들 어디 있었음?",
                    time = "방금",
                    isSystem = false
                )
            )
        } else {
            witnessLogs.takeLast(3).forEachIndexed { idx, log ->
                list.add(
                    ChatMessageDto(
                        id = "wit_$idx",
                        senderName = "목격 메모",
                        senderSkin = "📌",
                        text = log,
                        time = "방금",
                        isSystem = true
                    )
                )
            }
        }
        list
    }

    var localMessages by remember { mutableStateOf<List<ChatMessageDto>>(initialLocalMsgs) }
    var localVotes by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var localVoteResult by remember { mutableStateOf<String?>(null) }

    val localRoster = remember(aiCitizens, playerSkin, playerRole) {
        listOf(RosterPlayerDto("me", "나 (${playerRole.shortLabel})", playerSkin.label, true, true)) +
            aiCitizens.map { st ->
                RosterPlayerDto(st.spec.id, st.spec.displayName, st.spec.skin.label, st.alive, false)
            }
    }

    val votes = liveSession?.votes ?: localVotes
    val voteResult = liveSession?.voteResult ?: localVoteResult
    val roster = if (liveSession != null && liveSession.rosterPlayers.isNotEmpty()) {
        liveSession.rosterPlayers
    } else {
        localRoster
    }
    val myPlayerId = liveSession?.playerId ?: "me"
    val myVotedTarget = votes[myPlayerId]

    fun hatForRosterPlayer(p: RosterPlayerDto): PenguinHat {
        if (p.isMe || p.playerId == "me") return playerHat
        val ai = aiCitizens.firstOrNull { it.spec.id == p.playerId }
        if (ai != null) return ai.spec.hat
        val remote = liveSession?.otherPlayers?.firstOrNull { it.playerId == p.playerId }
        if (remote != null) return PenguinHat.fromId(remote.hatId)
        return PenguinHat.NONE
    }

    fun skinForRosterPlayer(p: RosterPlayerDto): PickleRoleSkin {
        if (p.isMe || p.playerId == "me") return playerSkin
        val ai = aiCitizens.firstOrNull { it.spec.id == p.playerId }
        if (ai != null) return ai.spec.skin
        return skinFromLabel(p.skinLabel)
    }

    fun finalizeMeetingVote() {
        if (voteFinalized || isSending) return
        voteFinalized = true
        pendingVoteTargetId = null

        if (liveSession != null) {
            isSending = true
            scope.launch {
                val updated = PairingClient.castVote(liveSession, myVotedTarget ?: "SKIP", finalize = true)
                onSessionUpdated(updated)
                val resText = updated.voteResult ?: "투표가 집계되었습니다."
                ejectionScene = EjectionSceneData(
                    ejectedName = null,
                    ejectedSkin = null,
                    ejectedHat = PenguinHat.NONE,
                    headline = "⚖️ 투표 집계 완료",
                    subline = resText,
                    juryDetails = "",
                    accentColor = Color(0xFFF3B73F)
                )
                isSending = false
            }
        } else {
            isSending = true
            scope.launch {
                val aliveAis = aiCitizens.filter { it.alive }
                val aiPayload = aliveAis.map { st ->
                    Triple(
                        st.spec.id,
                        st.spec.displayName,
                        st.spec.skin.label to roomShortNameAt(st.x, st.y)
                    )
                }
                val juryRes = PairingClient.requestAiJury(
                    mode = "VOTE",
                    witnessLogs = witnessLogs,
                    chatHistory = localMessages,
                    aliveAis = aiPayload,
                    candidates = localRoster
                )
                val combined = localVotes.toMutableMap()
                if (myPlayerId !in combined) combined[myPlayerId] = "SKIP"
                juryRes.votes.forEach { v ->
                    combined[v.aiId] = v.targetId
                }
                localVotes = combined

                val tally = mutableMapOf<String, Int>()
                combined.values.forEach { t ->
                    if (t != "SKIP") tally[t] = (tally[t] ?: 0) + 1
                }
                val sorted = tally.entries.sortedByDescending { it.value }
                val topTargetId = when {
                    sorted.isEmpty() -> null
                    sorted.size >= 2 && sorted[0].value == sorted[1].value -> null
                    else -> sorted[0].key
                }
                val chosen = localRoster.firstOrNull { it.playerId == topTargetId }
                val juryDetails = if (juryRes.votes.isNotEmpty()) {
                    "🤖 AI 배심원(${juryRes.engine}): " + juryRes.votes.take(4).joinToString(" · ") { v ->
                        val tName = localRoster.firstOrNull { it.playerId == v.targetId }?.skinLabel ?: "스킵"
                        "${v.aiName.replace("🤖 ", "")}→$tName(${v.reason})"
                    }
                } else ""

                // Brief pause on vote board so player sees the revealed voter badges before cutscene!
                subTab = "VOTE"
                delay(900L)

                when {
                    chosen == null -> {
                        localVoteResult = "⚖️ 동률 또는 건너뛰기로 아무도 추방되지 않았습니다."
                        ejectionScene = EjectionSceneData(
                            ejectedName = null,
                            ejectedSkin = null,
                            ejectedHat = PenguinHat.NONE,
                            headline = "아무도 추방되지 않았습니다",
                            subline = "동률 또는 건너뛰기가 우세했습니다.",
                            juryDetails = juryDetails,
                            accentColor = Color(0xFF7BB7FF)
                        )
                    }
                    chosen.playerId == "me" && playerRole == PvpHumanRole.DODO -> {
                        localVoteResult = "🐦 AI 배심원 투표로 추방되었습니다! [훼방꾼 도도새 단독 승리]"
                        ejectionScene = EjectionSceneData(
                            ejectedName = "나 (${playerSkin.label})",
                            ejectedSkin = playerSkin,
                            ejectedHat = playerHat,
                            headline = "${playerSkin.label}님이 추방되었습니다...",
                            subline = "정체: 🐦 훼방꾼 도도새! [도도새 단독 승리]",
                            juryDetails = juryDetails,
                            accentColor = Color(0xFFC084FC)
                        )
                    }
                    chosen.playerId == "me" -> {
                        localVoteResult = "🛡️ 인간 마피아임이 들켜 추방되었습니다! [AI 시민 배심원단 승리]"
                        ejectionScene = EjectionSceneData(
                            ejectedName = "나 (${playerSkin.label})",
                            ejectedSkin = playerSkin,
                            ejectedHat = playerHat,
                            headline = "${playerSkin.label}님이 추방되었습니다...",
                            subline = "정체: 🗡️ 인간 마피아! [AI 시민 배심원단 승리]",
                            juryDetails = juryDetails,
                            accentColor = Color(0xFFFF6B6B)
                        )
                    }
                    else -> {
                        onAiCitizenEjected(chosen.playerId)
                        val remainAi = aiCitizens.count { it.alive && it.spec.id != chosen.playerId }
                        val isMafiaWin = remainAi <= 2 && playerRole.isMafia
                        localVoteResult = if (isMafiaWin) {
                            "🚨 ${chosen.ownerName} 추방! AI 시민이 2명 이하로 줄어 [${playerRole.fullName} 승리]"
                        } else {
                            "🚨 ${chosen.ownerName}님이 추방되었습니다! (정체: AI 시민 · 생존 AI ${remainAi}명)"
                        }
                        ejectionScene = EjectionSceneData(
                            ejectedName = chosen.ownerName,
                            ejectedSkin = skinForRosterPlayer(chosen),
                            ejectedHat = hatForRosterPlayer(chosen),
                            headline = "${chosen.ownerName}님이 추방되었습니다...",
                            subline = if (isMafiaWin) {
                                "정체: 🤖 AI 시민 · [${playerRole.fullName} 승리!]"
                            } else {
                                "정체: 🤖 AI 시민이었습니다 (생존 AI ${remainAi}명)"
                            },
                            juryDetails = juryDetails,
                            accentColor = if (isMafiaWin) Color(0xFFF3B73F) else Color(0xFFFF7A70)
                        )
                    }
                }
                isSending = false
            }
        }
    }

    // Meeting countdown timer ticker
    LaunchedEffect(voteFinalized, ejectionScene) {
        while (!voteFinalized && ejectionScene == null && meetingRemainSec > 0) {
            delay(1000L)
            meetingRemainSec -= 1
            if (meetingRemainSec == 12 && subTab == "CHAT") {
                localMessages = localMessages + ChatMessageDto(
                    id = "sys_warn_${System.currentTimeMillis()}",
                    senderName = "시스템",
                    senderSkin = "",
                    text = "⏰ 투표 마감까지 12초 남았습니다! 투표 탭에서 용의자를 선택하세요.",
                    time = "알림",
                    isSystem = true
                )
            }
        }
        if (meetingRemainSec <= 0 && !voteFinalized && ejectionScene == null) {
            finalizeMeetingVote()
        }
    }

    // Chat cooldown ticker
    LaunchedEffect(chatCooldownSec) {
        if (chatCooldownSec > 0) {
            delay(1000L)
            chatCooldownSec -= 1
        }
    }

    // Natural background AI citizen chatter every 5~7s in local CHAT mode
    LaunchedEffect(subTab, liveSession, voteFinalized) {
        while (subTab == "CHAT" && liveSession == null && !voteFinalized) {
            delay((5000L..7000L).random())
            if (voteFinalized) break
            val aliveAis = aiCitizens.filter { it.alive }
            val ai = aliveAis.randomOrNull() ?: continue
            val shortRoom = roomShortNameAt(ai.x, ai.y)
            val otherSkins = listOf("🔴 빨강", "🔵 파랑", "🟣 보라", "🟢 초록").filter { it != ai.spec.skin.label }
            val aiPunct = listOf(".", "?", "...", null).random()
            val text = when ((0..3).random()) {
                0 -> buildCardSentence("나", shortRoom, "있었음", aiPunct)
                1 -> buildCardSentence(otherSkins.random(), shortRoom, "지나감", aiPunct)
                2 -> buildCardSentence(null, shortRoom, null, "?")
                else -> buildCardSentence(otherSkins.random(), null, "수상함", aiPunct)
            }
            localMessages = localMessages + ChatMessageDto(
                id = "ai_bg_${System.currentTimeMillis()}",
                senderName = ai.spec.displayName,
                senderSkin = ai.spec.skin.label,
                text = text,
                time = "방금",
                isSystem = false
            )
        }
    }

    val messages = if (liveSession != null && liveSession.chatMessages.isNotEmpty()) {
        liveSession.chatMessages
    } else {
        localMessages
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val bgDark = Color(0xF5121B2B)
    val accentYellow = Color(0xFFF3B73F)
    val pickleGreen = Color(0xFF5FA838)

    fun updateCards(
        t: String? = selTarget,
        p: String? = selPlace,
        a: String? = selAction,
        pu: String? = selPunct
    ) {
        selTarget = t
        selPlace = p
        selAction = a
        selPunct = pu
    }

    // If Ejection Cutscene is active, render full animated Goose Goose Duck ejection scene!
    val activeCutscene = ejectionScene
    if (activeCutscene != null) {
        EjectionCutsceneOverlay(
            data = activeCutscene,
            onReturnToMap = {
                if (liveSession != null) {
                    scope.launch {
                        val updated = PairingClient.setMeetingPhase(liveSession, "RESUME")
                        onSessionUpdated(updated)
                        onCloseLocalMeeting()
                    }
                } else {
                    onCloseLocalMeeting()
                }
            }
        )
        return
    }

    val timerFraction by animateFloatAsState(
        targetValue = (meetingRemainSec.toFloat() / MEETING_DURATION_SEC.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 400),
        label = "meetingTimerBar"
    )
    val timerColor = when {
        meetingRemainSec <= 10 -> Color(0xFFFF5A5F)
        meetingRemainSec <= 20 -> accentYellow
        else -> pickleGreen
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(bgDark)
            .border(2.dp, if (meetingRemainSec <= 10) Color(0xFFFF5A5F) else accentYellow, RoundedCornerShape(16.dp))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header + Countdown Timer + Sub-tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🔔 광장 회의",
                    color = accentYellow,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(timerColor.copy(alpha = 0.22f))
                        .border(1.dp, timerColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "⏱️ ${meetingRemainSec}s",
                        color = timerColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (subTab == "CHAT") pickleGreen else Color(0xFF24344F))
                        .clickable { subTab = "CHAT" }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("💬 토론", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            when {
                                subTab == "VOTE" -> Color(0xFFD94436)
                                meetingRemainSec <= 15 && myVotedTarget == null -> Color(0xFFB33A30)
                                else -> Color(0xFF24344F)
                            }
                        )
                        .clickable { subTab = "VOTE" }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (myVotedTarget != null) "🗳️ 완료" else "🗳️ 투표",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF334766))
                        .clickable {
                            if (liveSession != null) {
                                scope.launch {
                                    val updated = PairingClient.setMeetingPhase(liveSession, "RESUME")
                                    onSessionUpdated(updated)
                                    onCloseLocalMeeting()
                                }
                            } else {
                                onCloseLocalMeeting()
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text("🗺️ 지도", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Smooth visual countdown progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF223149))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(timerFraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(timerColor)
            )
        }

        if (!voteResult.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF2C1E26))
                    .border(1.5.dp, Color(0xFFFF7A70), RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = voteResult,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp
                )
            }
        }

        if (subTab == "CHAT") {
            // Chat timeline
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF192438))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(messages) { msg ->
                    if (msg.isSystem) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF283752))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = msg.text,
                                color = accentYellow,
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF213049))
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${msg.senderSkin} ${msg.senderName}",
                                    color = Color(0xFF9EC0FF),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = msg.time,
                                    color = Color(0xFF7D92B2),
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                text = msg.text,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }

            // 4-Slot Card Combiner with "없음" (선택안함) support
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A273D))
                    .border(1.dp, Color(0xFF33496B), RoundedCornerShape(10.dp))
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CardChipRow(
                    label = "대상",
                    labelColor = Color(0xFF8BE28B),
                    items = CARD_TARGETS,
                    selected = selTarget,
                    onSelect = { updateCards(t = it) }
                )
                CardChipRow(
                    label = "장소",
                    labelColor = Color(0xFF7BB7FF),
                    items = CARD_PLACES,
                    selected = selPlace,
                    onSelect = { updateCards(p = it) }
                )
                CardChipRow(
                    label = "행동",
                    labelColor = Color(0xFFF3B73F),
                    items = CARD_ACTIONS,
                    selected = selAction,
                    onSelect = { updateCards(a = it) }
                )
                CardChipRow(
                    label = "부호",
                    labelColor = Color(0xFFFF96B8),
                    items = CARD_PUNCTS,
                    selected = selPunct,
                    onSelect = { updateCards(pu = it) }
                )
            }

            // Read-only Card Preview Bar (no keyboard / free-text input) + Real-time Send with Cooldown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF142033))
                        .border(
                            1.5.dp,
                            if (assembledText.isNotEmpty()) accentYellow else Color(0xFF3A4F73),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = assembledText.ifEmpty { "위 카드를 눌러 문장을 조합하세요" },
                        color = if (assembledText.isNotEmpty()) Color.White else Color(0xFF7B8FA8),
                        fontSize = 13.sp,
                        fontWeight = if (assembledText.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    if (assembledText.isNotEmpty()) {
                        Text(
                            text = "✕",
                            color = Color(0xFFAEC0D8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    selTarget = null
                                    selPlace = null
                                    selAction = null
                                    selPunct = null
                                }
                                .padding(start = 8.dp)
                        )
                    }
                }
                val canSend = !isSending && !voteFinalized && chatCooldownSec == 0 && assembledText.trim().isNotEmpty()
                Button(
                    onClick = {
                        val trimmed = assembledText.trim()
                        if (trimmed.isEmpty() || isSending || voteFinalized || chatCooldownSec > 0) return@Button
                        chatCooldownSec = CHAT_COOLDOWN_SEC
                        selTarget = null
                        selPlace = null
                        selAction = null
                        selPunct = null

                        if (liveSession != null) {
                            isSending = true
                            scope.launch {
                                val updated = PairingClient.sendChat(liveSession, trimmed)
                                onSessionUpdated(updated)
                                isSending = false
                            }
                        } else {
                            val myMsg = ChatMessageDto(
                                id = "me_${System.currentTimeMillis()}",
                                senderName = "나 (${playerSkin.label})",
                                senderSkin = playerSkin.label,
                                text = trimmed,
                                time = "방금",
                                isSystem = false
                            )
                            val updatedHistory = localMessages + myMsg
                            localMessages = updatedHistory

                            val aliveAis = aiCitizens.filter { it.alive }
                            if (aliveAis.isNotEmpty()) {
                                scope.launch {
                                    val aiPayload = aliveAis.map { st ->
                                        Triple(
                                            st.spec.id,
                                            st.spec.displayName,
                                            st.spec.skin.label to roomShortNameAt(st.x, st.y)
                                        )
                                    }
                                    val juryRes = PairingClient.requestAiJury(
                                        mode = "DISCUSS",
                                        witnessLogs = witnessLogs,
                                        chatHistory = updatedHistory,
                                        aliveAis = aiPayload,
                                        candidates = localRoster
                                    )
                                    if (juryRes.replies.isNotEmpty()) {
                                        juryRes.replies.forEachIndexed { idx, rep ->
                                            delay(if (idx == 0) 900L else 1300L)
                                            if (!voteFinalized) {
                                                localMessages = localMessages + ChatMessageDto(
                                                    id = "ai_j_${System.currentTimeMillis()}_$idx",
                                                    senderName = rep.name,
                                                    senderSkin = rep.skin,
                                                    text = rep.text,
                                                    time = if (juryRes.engine != "rule-fallback" && juryRes.engine != "offline") "AI" else "방금",
                                                    isSystem = false
                                                )
                                            }
                                        }
                                    } else {
                                        val responder = aliveAis.random()
                                        delay(1200L)
                                        if (!voteFinalized) {
                                            val rRoom = roomShortNameAt(responder.x, responder.y)
                                            val looksHuman = trimmed.contains("!") || trimmed.contains("ㅋㅋ")
                                            val reply = if (looksHuman) "${playerSkin.label} 좀 수상함." else "나 ${rRoom}에 있었음."
                                            localMessages = localMessages + ChatMessageDto(
                                                id = "ai_r_${System.currentTimeMillis()}",
                                                senderName = responder.spec.displayName,
                                                senderSkin = responder.spec.skin.label,
                                                text = reply,
                                                time = "방금",
                                                isSystem = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    enabled = canSend,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pickleGreen,
                        disabledContainerColor = Color(0xFF2B3D59),
                        disabledContentColor = Color(0xFF9FB2CC)
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (chatCooldownSec > 0) "⏳${chatCooldownSec}s" else "전송",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            // Goose Goose Duck-style 2-Column Intuitive Character Voting Board
            Text(
                text = if (myVotedTarget == null) {
                    "의심되는 펭귄을 누른 뒤 ✅ 버튼으로 투표를 확정하세요."
                } else {
                    "✅ 투표 완료! 시간이 끝나거나 아래 버튼으로 바로 개표할 수 있습니다."
                },
                color = Color(0xFFAEC0D8),
                fontSize = 11.sp
            )

            val rows = remember(roster) { roster.chunked(2) }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(rows) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        pair.forEach { p ->
                            val votersForP = votes.entries
                                .filter { it.value == p.playerId }
                                .map { entry ->
                                    roster.firstOrNull { it.playerId == entry.key }?.skinLabel?.take(2) ?: "🗳️"
                                }
                            val isLockedTarget = myVotedTarget == p.playerId
                            val isPendingTarget = pendingVoteTargetId == p.playerId
                            val pSkin = skinForRosterPlayer(p)
                            val pHat = hatForRosterPlayer(p)

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        when {
                                            !p.alive -> Color(0xFF1A2230)
                                            isLockedTarget -> Color(0xFF4A252C)
                                            isPendingTarget -> Color(0xFF2D3F5E)
                                            else -> Color(0xFF213049)
                                        }
                                    )
                                    .border(
                                        width = if (isLockedTarget || isPendingTarget) 2.dp else 1.dp,
                                        color = when {
                                            !p.alive -> Color(0xFF2F3B4F)
                                            isLockedTarget -> Color(0xFFFF7A70)
                                            isPendingTarget -> accentYellow
                                            else -> Color(0xFF3A4F73)
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = p.alive && !voteFinalized && myVotedTarget == null) {
                                        pendingVoteTargetId = if (isPendingTarget) null else p.playerId
                                    }
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF141E30))
                                            .alpha(if (p.alive) 1f else 0.35f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PenguinAvatarWithHat(
                                            skin = pSkin,
                                            hat = pHat,
                                            size = 38.dp
                                        )
                                        if (!p.alive) {
                                            Text("☠️", fontSize = 18.sp)
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p.ownerName,
                                            color = if (p.alive) Color.White else Color(0xFF7B8CA6),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (p.alive) p.skinLabel else "탈락",
                                            color = if (p.alive) Color(0xFFAEC0D8) else Color(0xFFFF7A70),
                                            fontSize = 10.sp,
                                            maxLines = 1
                                        )
                                    }
                                }

                                // Inline Goose Goose Duck-style Confirm / Cancel bar
                                if (isPendingTarget && myVotedTarget == null && !voteFinalized) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(pickleGreen)
                                                .clickable {
                                                    pendingVoteTargetId = null
                                                    if (liveSession != null) {
                                                        scope.launch {
                                                            val updated = PairingClient.castVote(liveSession, p.playerId, finalize = false)
                                                            onSessionUpdated(updated)
                                                        }
                                                    } else {
                                                        localVotes = localVotes + (myPlayerId to p.playerId)
                                                    }
                                                }
                                                .padding(vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("✅ 투표", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(0.7f)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(Color(0xFF475B7A))
                                                .clickable { pendingVoteTargetId = null }
                                                .padding(vertical = 5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("✕", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else if (votersForP.isNotEmpty() || isLockedTarget) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = votersForP.joinToString(" "),
                                            fontSize = 11.sp,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${votersForP.size}표",
                                            color = accentYellow,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Bottom Skip + Finalize Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isSkipPending = pendingVoteTargetId == "SKIP"
                val isSkipLocked = myVotedTarget == "SKIP"
                val skipCount = votes.values.count { it == "SKIP" }

                if (isSkipPending && myVotedTarget == null && !voteFinalized) {
                    Button(
                        onClick = {
                            pendingVoteTargetId = null
                            if (liveSession != null) {
                                scope.launch {
                                    val updated = PairingClient.castVote(liveSession, "SKIP", finalize = false)
                                    onSessionUpdated(updated)
                                }
                            } else {
                                localVotes = localVotes + (myPlayerId to "SKIP")
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4C6488)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("✅ 건너뛰기 확정", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            if (myVotedTarget == null && !voteFinalized) {
                                pendingVoteTargetId = "SKIP"
                            }
                        },
                        enabled = myVotedTarget == null && !voteFinalized,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (isSkipLocked) "✅ 건너뜀 ($skipCount)" else "⏭️ 건너뛰기 ($skipCount)",
                            color = if (isSkipLocked) accentYellow else Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = { finalizeMeetingVote() },
                    enabled = !voteFinalized && !isSending,
                    modifier = Modifier.weight(1.15f),
                    colors = ButtonDefaults.buttonColors(containerColor = accentYellow, contentColor = Color(0xFF162032)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (isSending) "🤖 AI 집계 중..." else "⚖️ 바로 개표 (${meetingRemainSec}s)",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PenguinAvatarWithHat(
    skin: PickleRoleSkin,
    hat: PenguinHat,
    size: Dp
) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = skin.drawableRes),
            contentDescription = skin.label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(size * 0.88f)
                .offset(y = size * 0.08f)
        )
        if (hat.drawableRes != null) {
            Image(
                painter = painterResource(id = hat.drawableRes),
                contentDescription = hat.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size * 0.50f)
                    .offset(x = -size * 0.01f, y = -size * 0.30f)
            )
        }
    }
}

@Composable
private fun EjectionCutsceneOverlay(
    data: EjectionSceneData,
    onReturnToMap: () -> Unit
) {
    val flightProgress = remember { Animatable(0f) }
    var showHeadline by remember { mutableStateOf(false) }
    var showSubline by remember { mutableStateOf(false) }
    var showReturnBtn by remember { mutableStateOf(false) }

    LaunchedEffect(data) {
        launch {
            flightProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2600, easing = LinearEasing)
            )
        }
        delay(550L)
        showHeadline = true
        delay(1100L)
        showSubline = true
        delay(550L)
        showReturnBtn = true
    }

    val stars = remember {
        List(42) { idx ->
            Triple(
                ((idx * 73 + 17) % 100) / 100f,
                ((idx * 41 + 29) % 100) / 100f,
                1.2f + (idx % 3) * 0.9f
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF070C18), Color(0xFF101A30), Color(0xFF090F1E))
                )
            )
            .border(2.dp, data.accentColor, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center
    ) {
        // Animated starry night sky backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val drift = flightProgress.value * 28f
            stars.forEachIndexed { idx, (fx, fy, r) ->
                val sx = ((fx * size.width - drift * (1f + idx % 2)) % size.width + size.width) % size.width
                val sy = fy * size.height
                val alpha = 0.35f + 0.55f * ((idx + (flightProgress.value * 6).toInt()) % 2)
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = r * density,
                    center = Offset(sx, sy)
                )
            }
        }

        // Flying spinning ejected penguin animation!
        if (data.ejectedSkin != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .align(Alignment.TopCenter)
                    .padding(top = 34.dp)
            ) {
                val p = flightProgress.value
                val xDp = (-70f + (maxWidth.value + 140f) * p).dp
                val yDp = (38f - kotlin.math.sin(p * Math.PI).toFloat() * 34f).dp
                val rotDeg = p * 540f
                val shrink = 1.15f - p * 0.45f

                Box(
                    modifier = Modifier
                        .offset(x = xDp, y = yDp)
                        .graphicsLayer {
                            rotationZ = rotDeg
                            scaleX = shrink
                            scaleY = shrink
                        }
                ) {
                    PenguinAvatarWithHat(
                        skin = data.ejectedSkin,
                        hat = data.ejectedHat,
                        size = 86.dp
                    )
                }
            }
        }

        // Center dramatic reveal text & AI jury summary
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp)
                .align(Alignment.BottomCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (data.ejectedSkin == null) {
                AnimatedVisibility(
                    visible = showHeadline,
                    enter = fadeIn(tween(450)) + scaleIn(tween(450, easing = FastOutSlowInEasing))
                ) {
                    Text(text = "⚖️", fontSize = 52.sp)
                }
            }

            AnimatedVisibility(
                visible = showHeadline,
                enter = fadeIn(tween(500))
            ) {
                Text(
                    text = data.headline,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
            }

            AnimatedVisibility(
                visible = showSubline,
                enter = fadeIn(tween(550)) + scaleIn(tween(450))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(data.accentColor.copy(alpha = 0.18f))
                        .border(1.5.dp, data.accentColor, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = data.subline,
                        color = data.accentColor,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                }
            }

            if (data.juryDetails.isNotBlank()) {
                AnimatedVisibility(
                    visible = showSubline,
                    enter = fadeIn(tween(600))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xCC162238))
                            .border(1.dp, Color(0xFF33496B), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = data.juryDetails,
                            color = Color(0xFFC5D4EA),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            AnimatedVisibility(
                visible = showReturnBtn,
                enter = fadeIn(tween(400))
            ) {
                Button(
                    onClick = onReturnToMap,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF3B73F),
                        contentColor = Color(0xFF162032)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "🗺️ 맵으로 돌아가기",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun CardChipRow(
    label: String,
    labelColor: Color,
    items: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            color = labelColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.width(24.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(1f)
        ) {
            item {
                val isNone = selected == null
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isNone) Color(0xFF475B7A) else Color(0xFF1F2E46))
                        .border(
                            1.dp,
                            if (isNone) Color(0xFFAEC0D8) else Color.Transparent,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable { onSelect(null) }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "없음",
                        color = if (isNone) Color.White else Color(0xFF8EA2BF),
                        fontSize = 10.5.sp,
                        fontWeight = if (isNone) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            items(items) { item ->
                val isSel = item == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSel) labelColor else Color(0xFF263854))
                        .clickable { onSelect(if (isSel) null else item) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = item,
                        color = if (isSel) Color(0xFF111A29) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = if (isSel) FontWeight.ExtraBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

package com.picklemafia.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CARD_TARGETS = listOf("나", "🔴 빨강", "🔵 파랑", "🟣 보라", "🟢 초록", "누군가")
private val CARD_PLACES = listOf("광장", "병원", "사무소", "도서관", "발전실", "식당", "뒷골목", "창고")
private val CARD_ACTIONS = listOf("있었음", "지나감", "수상함", "시신근처", "같이있음", "거짓말함")
private val CARD_PUNCTS = listOf(".", "?", "...", "!", "ㅋㅋ")

private const val CHAT_COOLDOWN_SEC = 4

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

@Composable
fun MeetingChatOverlay(
    liveSession: LiveRoomSession?,
    playerRole: PvpHumanRole,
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
                text = meetingBanner ?: "🔔 광장 토론 시작! 자유롭게 발언하되 전송 후 ${CHAT_COOLDOWN_SEC}초 쿨타임이 돕니다.",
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

    val localRoster = remember(aiCitizens) {
        listOf(RosterPlayerDto("me", "나 (${playerRole.shortLabel})", "🟢 초록", true, true)) +
            aiCitizens.map { st ->
                RosterPlayerDto(st.spec.id, st.spec.displayName, st.spec.skin.label, st.alive, false)
            }
    }

    // Cooldown ticker
    LaunchedEffect(chatCooldownSec) {
        if (chatCooldownSec > 0) {
            delay(1000L)
            chatCooldownSec -= 1
        }
    }

    // Natural background AI citizen chatter every 5~7s in local CHAT mode
    LaunchedEffect(subTab, liveSession) {
        while (subTab == "CHAT" && liveSession == null) {
            delay((5000L..7000L).random())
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

    val votes = liveSession?.votes ?: localVotes
    val voteResult = liveSession?.voteResult ?: localVoteResult
    val roster = if (liveSession != null && liveSession.rosterPlayers.isNotEmpty()) {
        liveSession.rosterPlayers
    } else {
        localRoster
    }
    val myPlayerId = liveSession?.playerId ?: "me"
    val myVotedTarget = votes[myPlayerId]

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(bgDark)
            .border(2.dp, accentYellow, RoundedCornerShape(16.dp))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header + Sub-tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🔔 광장 토론",
                color = accentYellow,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold
            )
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
                        .background(if (subTab == "VOTE") Color(0xFFD94436) else Color(0xFF24344F))
                        .clickable { subTab = "VOTE" }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("🗳️ 투표(${votes.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                val canSend = !isSending && chatCooldownSec == 0 && assembledText.trim().isNotEmpty()
                Button(
                    onClick = {
                        val trimmed = assembledText.trim()
                        if (trimmed.isEmpty() || isSending || chatCooldownSec > 0) return@Button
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
                                senderName = "나 (🟢 초록)",
                                senderSkin = "🟢 초록",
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
                                            localMessages = localMessages + ChatMessageDto(
                                                id = "ai_j_${System.currentTimeMillis()}_$idx",
                                                senderName = rep.name,
                                                senderSkin = rep.skin,
                                                text = rep.text,
                                                time = if (juryRes.engine != "rule-fallback" && juryRes.engine != "offline") "AI" else "방금",
                                                isSystem = false
                                            )
                                        }
                                    } else {
                                        // Offline safety fallback
                                        val responder = aliveAis.random()
                                        delay(1200L)
                                        val rRoom = roomShortNameAt(responder.x, responder.y)
                                        val looksHuman = trimmed.contains("!") || trimmed.contains("ㅋㅋ")
                                        val reply = if (looksHuman) "🟢 초록 좀 수상함." else "나 ${rRoom}에 있었음."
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(roster) { p ->
                    val voteCount = votes.values.count { it == p.playerId }
                    val isSelected = myVotedTarget == p.playerId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) Color(0xFF4A252C) else Color(0xFF213049))
                            .border(
                                1.5.dp,
                                if (isSelected) Color(0xFFFF7A70) else Color(0xFF3A4F73),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable(enabled = p.alive) {
                                if (liveSession != null) {
                                    scope.launch {
                                        val updated = PairingClient.castVote(liveSession, p.playerId, finalize = false)
                                        onSessionUpdated(updated)
                                    }
                                } else {
                                    localVotes = localVotes + (myPlayerId to p.playerId)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${p.skinLabel} ${p.ownerName}${if (!p.alive) " (☠️탈락)" else ""}",
                            color = if (p.alive) Color.White else Color(0xFF7B8CA6),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSelected) "✅ 투표함 ($voteCount 표)" else "$voteCount 표",
                            color = if (isSelected) accentYellow else Color(0xFFAEC0D8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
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
                    shape = RoundedCornerShape(10.dp)
                ) {
                    val skipCount = votes.values.count { it == "SKIP" }
                    Text("건너뛰기 ($skipCount)", color = Color.White, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        if (liveSession != null) {
                            scope.launch {
                                val updated = PairingClient.castVote(liveSession, myVotedTarget, finalize = true)
                                onSessionUpdated(updated)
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
                                val jurySummary = if (juryRes.votes.isNotEmpty()) {
                                    "\n🤖 AI 배심원(${juryRes.engine}): " + juryRes.votes.take(3).joinToString(", ") { v ->
                                        val tName = localRoster.firstOrNull { it.playerId == v.targetId }?.skinLabel ?: "스킵"
                                        "${v.aiName.replace("🤖 ", "")}→$tName(${v.reason})"
                                    }
                                } else ""

                                localVoteResult = when {
                                    chosen == null -> "⚖️ 동률 또는 스킵으로 아무도 추방되지 않았습니다.$jurySummary"
                                    chosen.playerId == "me" && playerRole == PvpHumanRole.DODO ->
                                        "🐦 AI 배심원 투표로 추방되었습니다! [훼방꾼 도도새 단독 승리]$jurySummary"
                                    chosen.playerId == "me" ->
                                        "🛡️ 인간 마피아임이 들켜 추방되었습니다! [AI 시민 배심원단 승리]$jurySummary"
                                    else -> {
                                        onAiCitizenEjected(chosen.playerId)
                                        val remainAi = aiCitizens.count { it.alive && it.spec.id != chosen.playerId }
                                        if (remainAi <= 2 && playerRole.isMafia) {
                                            "🚨 ${chosen.ownerName} 추방! AI 시민이 2명 이하로 줄어 [${playerRole.fullName} 승리]$jurySummary"
                                        } else {
                                            "🚨 ${chosen.ownerName}님이 추방되었습니다! (정체: AI 시민 · 생존 AI ${remainAi}명)$jurySummary"
                                        }
                                    }
                                }
                                isSending = false
                            }
                        }
                    },
                    modifier = Modifier.weight(1.2f),
                    colors = ButtonDefaults.buttonColors(containerColor = accentYellow, contentColor = Color(0xFF162032)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("⚖️ 투표 마감 & 결과", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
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

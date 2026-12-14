package com.picklemafia.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
    var subTab by remember { mutableStateOf("CHAT") } // CHAT | VOTE
    var inputText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    // Seed meeting chat with real 2D map witness logs from alive AI Citizens
    val initialLocalMsgs = remember(meetingBanner, witnessLogs) {
        val list = mutableListOf<ChatMessageDto>()
        list.add(
            ChatMessageDto(
                id = "sys_open",
                senderName = "시스템",
                senderSkin = "",
                text = meetingBanner ?: "🔔 광장 토론 시작! AI 시민 5명 앞에서 끝까지 AI인 척 연기하세요.",
                time = "지금",
                isSystem = true
            )
        )
        if (witnessLogs.isEmpty()) {
            list.add(
                ChatMessageDto(
                    id = "ai_init_1",
                    senderName = "🤖 알파",
                    senderSkin = "🔴 ㄱ",
                    text = "보고합니다. 현재까지 이상 징후는 미확인 상태입니다. 각 개체의 이동 경로를 진술해 주십시오.",
                    time = "지금",
                    isSystem = false
                )
            )
        } else {
            witnessLogs.takeLast(4).forEachIndexed { idx, log ->
                list.add(
                    ChatMessageDto(
                        id = "wit_$idx",
                        senderName = "AI 목격 로그",
                        senderSkin = "🤖",
                        text = log,
                        time = "방금",
                        isSystem = false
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
        listOf(RosterPlayerDto("me", "나 (${playerRole.shortLabel})", "🟢 ㅍ", true, true)) +
            aiCitizens.map { st ->
                RosterPlayerDto(st.spec.id, st.spec.displayName, st.spec.skin.label, st.alive, false)
            }
    }

    val messages = if (liveSession != null && liveSession.chatMessages.isNotEmpty()) {
        liveSession.chatMessages
    } else {
        localMessages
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(bgDark)
            .border(2.dp, accentYellow, RoundedCornerShape(16.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header + Sub-tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🔔 광장 토론 (역 튜링 테스트)",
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
                    .padding(10.dp)
            ) {
                Text(
                    text = voteResult,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 18.sp
                )
            }
        }

        if (subTab == "CHAT") {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF192438))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(messages) { msg ->
                    if (msg.isSystem) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF283752))
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = msg.text,
                                color = accentYellow,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF213049))
                                .padding(horizontal = 9.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${msg.senderSkin} ${msg.senderName}",
                                color = Color(0xFF9EC0FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = msg.text,
                                color = Color.White,
                                fontSize = 13.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it.take(150) },
                    placeholder = {
                        Text(
                            text = if (playerRole.isMafia) "AI인 척 차분하게 변명하세요..." else "일부러 인간 티를 내서 어그로!",
                            color = Color(0xFF8A9BB5),
                            fontSize = 12.sp
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = accentYellow,
                        unfocusedBorderColor = Color(0xFF475E84)
                    )
                )
                Button(
                    onClick = {
                        val trimmed = inputText.trim()
                        if (trimmed.isEmpty() || isSending) return@Button
                        inputText = ""
                        if (liveSession != null) {
                            isSending = true
                            scope.launch {
                                val updated = PairingClient.sendChat(liveSession, trimmed)
                                onSessionUpdated(updated)
                                isSending = false
                            }
                        } else {
                            localMessages = localMessages + ChatMessageDto(
                                id = "l_${System.currentTimeMillis()}",
                                senderName = "나 (🟢 ㅍ)",
                                senderSkin = "🟢 ㅍ",
                                text = trimmed,
                                time = "방금",
                                isSystem = false
                            )
                            // Local Step-1 Reverse Turing AI reaction preview (Step 2 replaces with live Gemini Flash!)
                            val looksHuman = trimmed.contains("ㅋ") || trimmed.contains("!") ||
                                trimmed.contains("아니") || trimmed.contains("진짜") || trimmed.contains(";")
                            val responder = aiCitizens.firstOrNull { it.alive }
                            if (responder != null) {
                                scope.launch {
                                    delay(700L)
                                    val reply = if (looksHuman) {
                                        "경고: 방금 발언에서 인간 특유의 감정적 어투가 감지되었습니다. 인간 마피아 또는 도도새로 의심됩니다."
                                    } else {
                                        "진술 접수 완료. 어투는 표준 AI 규격과 유사하나 방금 이동 동선과 교차 대조 중입니다."
                                    }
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
                    },
                    enabled = !isSending,
                    colors = ButtonDefaults.buttonColors(containerColor = pickleGreen),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("전송", fontWeight = FontWeight.Bold, fontSize = 13.sp)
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
                            val chosen = localRoster.firstOrNull { it.playerId == myVotedTarget }
                            localVoteResult = when {
                                chosen == null -> "⚖️ 건너뛰기(스킵)로 아무도 추방되지 않았습니다."
                                chosen.playerId == "me" && playerRole == PvpHumanRole.DODO ->
                                    "🐦 투표로 추방되었습니다! [훼방꾼 도도새 단독 승리]!"
                                chosen.playerId == "me" ->
                                    "🛡️ 인간 마피아임이 들켜 추방되었습니다! [AI 시민 배심원단 승리]!"
                                else -> {
                                    onAiCitizenEjected(chosen.playerId)
                                    val remainAi = aiCitizens.count { it.alive && it.spec.id != chosen.playerId }
                                    if (remainAi <= 2 && playerRole.isMafia) {
                                        "🚨 ${chosen.ownerName} 추방! AI 시민이 2명 이하로 줄어 [${playerRole.fullName} 승리]!"
                                    } else {
                                        "🚨 ${chosen.ownerName}님이 추방되었습니다! (정체: AI 시민 · 생존 AI ${remainAi}명)"
                                    }
                                }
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

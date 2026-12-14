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
import kotlinx.coroutines.launch

@Composable
fun MeetingChatOverlay(
    liveSession: LiveRoomSession?,
    onSessionUpdated: (LiveRoomSession) -> Unit,
    onCloseLocalMeeting: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableStateOf("CHAT") } // CHAT | VOTE
    var inputText by remember { mutableStateOf("") }
    var isSending by remember { mutableStateOf(false) }

    // Offline solo demo fallback states (when not connected to a live room)
    var localMessages by remember {
        mutableStateOf(
            listOf(
                ChatMessageDto("sys1", "시스템", "", "🔔 광장 토론이 시작되었습니다! 피클에게 들은 정보를 공유하고 투표하세요.", "지금", true),
                ChatMessageDto("npc1", "지은(테스트)", "🔴 ㄱ", "제 피클이 방금 뒷골목에서 수상한 기척을 봤대요!", "지금", false)
            )
        )
    }
    var localVotes by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var localVoteResult by remember { mutableStateOf<String?>(null) }
    val localRoster = remember {
        listOf(
            RosterPlayerDto("me", "나(주인)", "🟢 ㅍ", true, true),
            RosterPlayerDto("npc_red", "지은(테스트)", "🔴 ㄱ", true, false),
            RosterPlayerDto("npc_blue", "민수(테스트)", "🔵 ㅂ", true, false),
            RosterPlayerDto("npc_lav", "철수(테스트)", "🟣 ㅎ", true, false)
        )
    }

    val messages = liveSession?.chatMessages ?: localMessages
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
        // Header + Sub-tabs (토론 채팅 / 투표) + Back to Map
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🔔 광장 긴급 회의",
                color = accentYellow,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (subTab == "CHAT") pickleGreen else Color(0xFF24344F))
                        .clickable { subTab = "CHAT" }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("💬 토론", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (subTab == "VOTE") Color(0xFFD94436) else Color(0xFF24344F))
                        .clickable { subTab = "VOTE" }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text("🗳️ 투표(${votes.size})", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                ) {
                    Text("🗺️ 지도", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Vote result banner if finalized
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
            // Discussion chat list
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

            // Owner chat input row (주인이 직접 입력!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it.take(150) },
                    placeholder = { Text("피클에게 들은 내용을 공유하세요...", color = Color(0xFF8A9BB5), fontSize = 12.sp) },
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
                                senderName = "나(주인)",
                                senderSkin = "🟢 ㅍ",
                                text = trimmed,
                                time = "방금",
                                isSystem = false
                            )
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
            // Voting panel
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
                            localVoteResult = if (chosen == null) {
                                "⚖️ 건너뛰기(스킵)로 아무도 추방되지 않았습니다."
                            } else {
                                "🚨 ${chosen.ownerName}님이 추방되었습니다! (테스트 투표 완료)"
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

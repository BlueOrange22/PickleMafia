package com.picklemafia.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RemotePlayerState(
    val playerId: String,
    val ownerName: String,
    val skinId: String,
    val skinLabel: String,
    val ownerRoom: String,
    val ownerX: Float,
    val ownerY: Float,
    val facingRight: Boolean,
    val picklePaired: Boolean,
    val emote: String? = null,
    val hatId: String = "NONE"
)

data class ChatMessageDto(
    val id: String,
    val senderName: String,
    val senderSkin: String,
    val text: String,
    val time: String,
    val isSystem: Boolean
)

data class RosterPlayerDto(
    val playerId: String,
    val ownerName: String,
    val skinLabel: String,
    val alive: Boolean,
    val isMe: Boolean
)

data class AiJuryReplyDto(
    val aiId: String,
    val name: String,
    val skin: String,
    val text: String
)

data class AiJuryVoteDto(
    val aiId: String,
    val aiName: String,
    val targetId: String,
    val reason: String
)

data class AiJuryResponseDto(
    val engine: String = "offline",
    val replies: List<AiJuryReplyDto> = emptyList(),
    val votes: List<AiJuryVoteDto> = emptyList()
)

data class LiveRoomSession(
    val roomCode: String,
    val playerId: String,
    val pairToken: String,
    val ownerName: String,
    val eyesUrl: String,
    val invitePrompt: String,
    val phase: String = "PLAYING",
    val playerCount: Int = 1,
    val gameStarted: Boolean = false,
    val roleId: String = "MAFIA_A",
    val roleName: String = "🗡️ 라이벌 마피아 A",
    val team: String = "MAFIA_A",
    val refreshSec: Int = 2,
    val alive: Boolean = true,
    val disguisedSkinLabel: String? = null,
    val picklePaired: Boolean = false,
    val picklePairClicks: Int = 0,
    val lastSkillLog: String? = null,
    val chatMessages: List<ChatMessageDto> = emptyList(),
    val votes: Map<String, String> = emptyMap(),
    val voteResult: String? = null,
    val winner: String? = null,
    val rosterPlayers: List<RosterPlayerDto> = emptyList(),
    val otherPlayers: List<RemotePlayerState> = emptyList()
)

object PairingClient {
    private const val BASE_URL = "https://pickle-mafia.pages.dev"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun createRoom(
        ownerName: String = "주인",
        skinId: String = "GREEN_P",
        skinLabel: String = "🟢 초록"
    ): Result<LiveRoomSession> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("ownerName", ownerName.ifBlank { "주인" })
                put("skinId", skinId)
                put("skinLabel", skinLabel)
            }
            val req = Request.Builder()
                .url("$BASE_URL/api/room/create")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${res.code}"))
                }
                val json = JSONObject(text)
                Result.success(
                    LiveRoomSession(
                        roomCode = json.getString("roomCode"),
                        playerId = json.optString("playerId", ""),
                        pairToken = json.getString("pairToken"),
                        ownerName = json.optString("ownerName", ownerName),
                        eyesUrl = json.getString("eyesUrl"),
                        invitePrompt = json.getString("pickleInvitePrompt"),
                        playerCount = json.optInt("playerCount", 1)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun joinRoom(
        roomCode: String,
        ownerName: String = "플레이어",
        skinId: String = "RED_G",
        skinLabel: String = "🔴 빨강"
    ): Result<LiveRoomSession> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("roomCode", roomCode.trim().uppercase())
                put("ownerName", ownerName.ifBlank { "플레이어" })
                put("skinId", skinId)
                put("skinLabel", skinLabel)
            }
            val req = Request.Builder()
                .url("$BASE_URL/api/room/join")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val errMsg = runCatching { JSONObject(text).optString("error", "") }.getOrDefault("")
                    return@withContext Result.failure(IllegalStateException(errMsg.ifBlank { "HTTP ${res.code}" }))
                }
                val json = JSONObject(text)
                Result.success(
                    LiveRoomSession(
                        roomCode = json.getString("roomCode"),
                        playerId = json.optString("playerId", ""),
                        pairToken = json.getString("pairToken"),
                        ownerName = json.optString("ownerName", ownerName),
                        eyesUrl = json.getString("eyesUrl"),
                        invitePrompt = json.getString("pickleInvitePrompt"),
                        playerCount = json.optInt("playerCount", 2)
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncState(
        session: LiveRoomSession,
        ownerRoom: String,
        ownerX: Float,
        ownerY: Float,
        facingRight: Boolean,
        skinId: String,
        skinLabel: String,
        visibleNpcs: List<String>,
        wallPeekSummary: String,
        emote: String? = null,
        hatId: String = "NONE"
    ): LiveRoomSession = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("roomCode", session.roomCode)
                put("pairToken", session.pairToken)
                put("ownerName", session.ownerName)
                put("ownerRoom", ownerRoom)
                put("ownerX", ownerX.toInt())
                put("ownerY", ownerY.toInt())
                put("facingRight", facingRight)
                put("skinId", skinId)
                put("skinLabel", skinLabel)
                put("visibleNpcs", JSONArray(visibleNpcs))
                put("wallPeekSummary", wallPeekSummary)
                put("hatId", hatId)
                if (!emote.isNullOrBlank()) put("emote", emote)
            }
            val req = Request.Builder()
                .url("$BASE_URL/api/room/sync")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext session
                val json = JSONObject(res.body?.string().orEmpty())
                val arr = json.optJSONArray("otherPlayers")
                val others = mutableListOf<RemotePlayerState>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        others.add(
                            RemotePlayerState(
                                playerId = obj.optString("playerId", "p_$i"),
                                ownerName = obj.optString("ownerName", "유저"),
                                skinId = obj.optString("skinId", "RED_G"),
                                skinLabel = obj.optString("skinLabel", "🔴 빨강"),
                                ownerRoom = obj.optString("ownerRoom", "🏛️ 중앙 광장"),
                                ownerX = obj.optDouble("ownerX", 672.0).toFloat(),
                                ownerY = obj.optDouble("ownerY", 462.0).toFloat(),
                                facingRight = obj.optBoolean("facingRight", true),
                                picklePaired = obj.optBoolean("picklePaired", false),
                                emote = obj.optString("emote", "").ifBlank { null },
                                hatId = obj.optString("hatId", "NONE").ifBlank { "NONE" }
                            )
                        )
                    }
                }
                val chatArr = json.optJSONArray("chatMessages")
                val chats = parseChatMessages(chatArr)
                val votesMap = parseVotes(json.optJSONObject("votes"))
                val rosterArr = json.optJSONArray("rosterPlayers")
                val roster = mutableListOf<RosterPlayerDto>()
                if (rosterArr != null) {
                    for (i in 0 until rosterArr.length()) {
                        val obj = rosterArr.optJSONObject(i) ?: continue
                        roster.add(
                            RosterPlayerDto(
                                playerId = obj.optString("playerId", "r_$i"),
                                ownerName = obj.optString("ownerName", "유저"),
                                skinLabel = obj.optString("skinLabel", "🟢 초록"),
                                alive = obj.optBoolean("alive", true),
                                isMe = obj.optBoolean("isMe", false)
                            )
                        )
                    }
                }
                session.copy(
                    phase = json.optString("phase", session.phase),
                    playerCount = json.optInt("playerCount", others.size + 1),
                    gameStarted = json.optBoolean("gameStarted", session.gameStarted),
                    roleId = json.optString("roleId", session.roleId),
                    roleName = json.optString("roleName", session.roleName),
                    team = json.optString("team", session.team),
                    refreshSec = json.optInt("refreshSec", session.refreshSec),
                    alive = json.optBoolean("alive", session.alive),
                    disguisedSkinLabel = json.optString("disguisedSkinLabel", "").ifEmpty { null },
                    picklePaired = json.optBoolean("picklePaired", session.picklePaired),
                    picklePairClicks = json.optInt("picklePairClicks", session.picklePairClicks),
                    lastSkillLog = json.optString("lastSkillLog", "").ifEmpty { session.lastSkillLog },
                    chatMessages = chats,
                    votes = votesMap,
                    voteResult = json.optString("voteResult", "").ifEmpty { null },
                    winner = json.optString("winner", "").ifEmpty { null },
                    rosterPlayers = roster,
                    otherPlayers = others
                )
            }
        } catch (_: Exception) {
            session
        }
    }

    suspend fun startGame(
        session: LiveRoomSession,
        roleOverride: String? = null
    ): Result<LiveRoomSession> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("roomCode", session.roomCode)
                put("pairToken", session.pairToken)
                if (!roleOverride.isNullOrBlank()) put("roleOverride", roleOverride)
            }
            val req = Request.Builder()
                .url("$BASE_URL/api/room/start")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${res.code}"))
                }
                val json = JSONObject(res.body?.string().orEmpty())
                val roleObj = json.optJSONObject("myRole")
                Result.success(
                    session.copy(
                        gameStarted = true,
                        roleId = roleObj?.optString("roleId", session.roleId) ?: session.roleId,
                        roleName = roleObj?.optString("roleName", session.roleName) ?: session.roleName,
                        team = roleObj?.optString("team", session.team) ?: session.team,
                        refreshSec = roleObj?.optInt("refreshSec", session.refreshSec) ?: session.refreshSec
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun useSkill(
        session: LiveRoomSession,
        skillId: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("roomCode", session.roomCode)
                put("pairToken", session.pairToken)
                put("skillId", skillId)
            }
            val req = Request.Builder()
                .url("$BASE_URL/api/room/skill")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${res.code}"))
                }
                val json = JSONObject(res.body?.string().orEmpty())
                Result.success(json.optString("lastSkillLog", "스킬 실행 완료"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setMeetingPhase(session: LiveRoomSession, action: String): LiveRoomSession =
        withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("roomCode", session.roomCode)
                    put("pairToken", session.pairToken)
                    put("action", action)
                }
                val req = Request.Builder()
                    .url("$BASE_URL/api/room/meeting")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext session
                    val json = JSONObject(res.body?.string().orEmpty())
                    session.copy(
                        phase = json.optString("phase", session.phase),
                        chatMessages = parseChatMessages(json.optJSONArray("chatMessages")),
                        voteResult = if (action == "RESUME") null else session.voteResult
                    )
                }
            } catch (_: Exception) {
                session
            }
        }

    suspend fun sendChat(session: LiveRoomSession, text: String): LiveRoomSession =
        withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("roomCode", session.roomCode)
                    put("pairToken", session.pairToken)
                    put("text", text)
                }
                val req = Request.Builder()
                    .url("$BASE_URL/api/room/chat")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext session
                    val json = JSONObject(res.body?.string().orEmpty())
                    session.copy(chatMessages = parseChatMessages(json.optJSONArray("chatMessages")))
                }
            } catch (_: Exception) {
                session
            }
        }

    suspend fun castVote(
        session: LiveRoomSession,
        targetPlayerId: String?,
        finalize: Boolean
    ): LiveRoomSession = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("roomCode", session.roomCode)
                put("pairToken", session.pairToken)
                if (!targetPlayerId.isNullOrBlank()) put("targetPlayerId", targetPlayerId)
                put("finalize", finalize)
            }
            val req = Request.Builder()
                .url("$BASE_URL/api/room/vote")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext session
                val json = JSONObject(res.body?.string().orEmpty())
                session.copy(
                    phase = json.optString("phase", session.phase),
                    votes = parseVotes(json.optJSONObject("votes")),
                    voteResult = json.optString("voteResult", "").ifEmpty { null },
                    winner = json.optString("winner", "").ifEmpty { null },
                    chatMessages = parseChatMessages(json.optJSONArray("chatMessages"))
                )
            }
        } catch (_: Exception) {
            session
        }
    }

    suspend fun requestAiJury(
        mode: String,
        witnessLogs: List<String>,
        chatHistory: List<ChatMessageDto>,
        aliveAis: List<Triple<String, String, Pair<String, String>>>,
        candidates: List<RosterPlayerDto>
    ): AiJuryResponseDto = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("mode", mode)
                put("witnessLogs", JSONArray(witnessLogs.takeLast(8)))
                put(
                    "chatHistory",
                    JSONArray().apply {
                        chatHistory.takeLast(10).forEach { m ->
                            put(
                                JSONObject().apply {
                                    put("senderName", m.senderName)
                                    put("senderSkin", m.senderSkin)
                                    put("text", m.text)
                                }
                            )
                        }
                    }
                )
                put(
                    "aliveAis",
                    JSONArray().apply {
                        aliveAis.forEach { (id, name, skinRoom) ->
                            put(
                                JSONObject().apply {
                                    put("id", id)
                                    put("name", name)
                                    put("skin", skinRoom.first)
                                    put("room", skinRoom.second)
                                }
                            )
                        }
                    }
                )
                put(
                    "candidates",
                    JSONArray().apply {
                        candidates.filter { it.alive }.forEach { c ->
                            put(
                                JSONObject().apply {
                                    put("id", c.playerId)
                                    put("name", c.ownerName)
                                    put("skin", c.skinLabel)
                                }
                            )
                        }
                    }
                )
            }
            val req = Request.Builder()
                .url("$BASE_URL/api/ai/jury")
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext AiJuryResponseDto()
                val json = JSONObject(res.body?.string().orEmpty())
                val engine = json.optString("engine", "rule-fallback")
                val replies = mutableListOf<AiJuryReplyDto>()
                val rArr = json.optJSONArray("replies")
                if (rArr != null) {
                    for (i in 0 until rArr.length()) {
                        val o = rArr.optJSONObject(i) ?: continue
                        val text = o.optString("text", "").trim()
                        if (text.isNotEmpty()) {
                            replies.add(
                                AiJuryReplyDto(
                                    aiId = o.optString("aiId", "ai_$i"),
                                    name = o.optString("name", "🤖 AI"),
                                    skin = o.optString("skin", "🔴 빨강"),
                                    text = text
                                )
                            )
                        }
                    }
                }
                val votes = mutableListOf<AiJuryVoteDto>()
                val vArr = json.optJSONArray("votes")
                if (vArr != null) {
                    for (i in 0 until vArr.length()) {
                        val o = vArr.optJSONObject(i) ?: continue
                        votes.add(
                            AiJuryVoteDto(
                                aiId = o.optString("aiId", "ai_$i"),
                                aiName = o.optString("aiName", "🤖 AI"),
                                targetId = o.optString("targetId", "SKIP"),
                                reason = o.optString("reason", "")
                            )
                        )
                    }
                }
                AiJuryResponseDto(engine = engine, replies = replies, votes = votes)
            }
        } catch (_: Exception) {
            AiJuryResponseDto()
        }
    }

    private fun parseChatMessages(arr: JSONArray?): List<ChatMessageDto> {
        val list = mutableListOf<ChatMessageDto>()
        if (arr == null) return list
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                ChatMessageDto(
                    id = obj.optString("id", "m_$i"),
                    senderName = obj.optString("senderName", ""),
                    senderSkin = obj.optString("senderSkin", ""),
                    text = obj.optString("text", ""),
                    time = obj.optString("time", ""),
                    isSystem = obj.optBoolean("isSystem", false)
                )
            )
        }
        return list
    }

    private fun parseVotes(obj: JSONObject?): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (obj == null) return map
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            map[k] = obj.optString(k, "")
        }
        return map
    }
}

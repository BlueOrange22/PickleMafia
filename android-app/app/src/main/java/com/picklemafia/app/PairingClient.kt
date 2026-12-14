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
    val picklePaired: Boolean
)

data class LiveRoomSession(
    val roomCode: String,
    val playerId: String,
    val pairToken: String,
    val ownerName: String,
    val eyesUrl: String,
    val invitePrompt: String,
    val playerCount: Int = 1,
    val picklePaired: Boolean = false,
    val picklePairClicks: Int = 0,
    val lastSkillLog: String? = null,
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
        skinLabel: String = "🟢 ㅍ(기본)"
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
        skinLabel: String = "🔴 ㄱ"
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
        wallPeekSummary: String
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
                                skinLabel = obj.optString("skinLabel", "🔴 ㄱ"),
                                ownerRoom = obj.optString("ownerRoom", "🏛️ 중앙 광장"),
                                ownerX = obj.optDouble("ownerX", 672.0).toFloat(),
                                ownerY = obj.optDouble("ownerY", 462.0).toFloat(),
                                facingRight = obj.optBoolean("facingRight", true),
                                picklePaired = obj.optBoolean("picklePaired", false)
                            )
                        )
                    }
                }
                session.copy(
                    playerCount = json.optInt("playerCount", others.size + 1),
                    picklePaired = json.optBoolean("picklePaired", session.picklePaired),
                    picklePairClicks = json.optInt("picklePairClicks", session.picklePairClicks),
                    lastSkillLog = json.optString("lastSkillLog", "").ifEmpty { session.lastSkillLog },
                    otherPlayers = others
                )
            }
        } catch (_: Exception) {
            session
        }
    }
}

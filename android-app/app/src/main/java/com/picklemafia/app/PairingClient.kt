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

data class LiveRoomSession(
    val roomCode: String,
    val pairToken: String,
    val eyesUrl: String,
    val invitePrompt: String,
    val picklePaired: Boolean = false,
    val picklePairClicks: Int = 0,
    val lastSkillLog: String? = null
)

object PairingClient {
    private const val BASE_URL = "https://pickle-mafia.pages.dev"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun createRoom(ownerName: String = "주인"): Result<LiveRoomSession> =
        withContext(Dispatchers.IO) {
            try {
                val payload = JSONObject().apply {
                    put("ownerName", ownerName)
                }
                val req = Request.Builder()
                    .url("$BASE_URL/api/room/create")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .build()

                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("HTTP ${res.code}"))
                    }
                    val json = JSONObject(res.body?.string().orEmpty())
                    Result.success(
                        LiveRoomSession(
                            roomCode = json.getString("roomCode"),
                            pairToken = json.getString("pairToken"),
                            eyesUrl = json.getString("eyesUrl"),
                            invitePrompt = json.getString("pickleInvitePrompt")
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
        skinLabel: String,
        visibleNpcs: List<String>,
        wallPeekSummary: String
    ): LiveRoomSession = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("roomCode", session.roomCode)
                put("pairToken", session.pairToken)
                put("ownerRoom", ownerRoom)
                put("ownerX", ownerX.toInt())
                put("ownerY", ownerY.toInt())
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
                session.copy(
                    picklePaired = json.optBoolean("picklePaired", session.picklePaired),
                    picklePairClicks = json.optInt("picklePairClicks", session.picklePairClicks),
                    lastSkillLog = json.optString("lastSkillLog", "").ifEmpty { session.lastSkillLog }
                )
            }
        } catch (_: Exception) {
            session
        }
    }
}

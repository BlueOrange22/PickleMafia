package com.picklemafia.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class UpdateCheckResult(
    val statusText: String,
    val latestTag: String? = null,
    val downloadUrl: String? = null,
    val hasUpdate: Boolean = false
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PickleMafiaApp()
        }
    }
}

@Composable
fun PickleMafiaApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentVersion = BuildConfig.VERSION_NAME
    var isChecking by remember { mutableStateOf(false) }
    var updateResult by remember {
        mutableStateOf(
            UpdateCheckResult(
                statusText = "아래 [업데이트 확인] 버튼을 눌러 최신 APK 버전을 확인하세요."
            )
        )
    }
    var selectedRoom by remember { mutableStateOf("🏠 광장") }
    val rooms = listOf("🏠 광장", "🏥 병원", "🔍 사무소", "🌙 뒷골목", "📚 도서관")

    val bgNavy = Color(0xFF162032)
    val cardCream = Color(0xFFFAF8F2)
    val pickleGreen = Color(0xFF5FA838)
    val accentYellow = Color(0xFFF3B73F)
    val darkOutline = Color(0xFF2B3445)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = bgNavy
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "🥒 피클 마피아",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "주인과 피클의 한몸 채팅 마피아",
                        color = Color(0xFFAEC0D8),
                        fontSize = 13.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(pickleGreen)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "v$currentVersion",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            // Update Card (Core Requested Feature)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardCream)
                    .border(2.dp, darkOutline, RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "🔄 앱 업데이트",
                    color = darkOutline,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = updateResult.statusText,
                    color = Color(0xFF3F4A5C),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )

                Button(
                    onClick = {
                        if (!isChecking) {
                            isChecking = true
                            updateResult = UpdateCheckResult("GitHub에서 최신 버전을 확인하는 중...")
                            scope.launch {
                                updateResult = checkLatestRelease(currentVersion)
                                isChecking = false
                            }
                        }
                    },
                    enabled = !isChecking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = pickleGreen,
                        contentColor = Color.White
                    )
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("확인 중...", fontWeight = FontWeight.Bold)
                    } else {
                        Text("🔄 업데이트 확인", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (updateResult.downloadUrl != null) {
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(updateResult.downloadUrl))
                            context.startActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentYellow,
                            contentColor = darkOutline
                        )
                    ) {
                        val label = if (updateResult.hasUpdate) {
                            "⬇️ 새 버전(${updateResult.latestTag}) APK 다운로드"
                        } else {
                            "⬇️ 최신 APK 다시 다운로드 (${updateResult.latestTag})"
                        }
                        Text(label, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.RELEASES_PAGE_URL))
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("릴리스 페이지 브라우저로 열기", color = darkOutline, fontSize = 13.sp)
                }
            }

            // Minimal Interactive Preview Card (5-room text map)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF213049))
                    .border(1.5.dp, Color(0xFF3A4F73), RoundedCornerShape(18.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "🗺️ 한몸(2인 1역) 장소 이동 테스트",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "현재 내 위치: $selectedRoom",
                    color = accentYellow,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rooms.chunked(3).forEach { rowRooms ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowRooms.forEach { room ->
                                val isSelected = room == selectedRoom
                                Button(
                                    onClick = { selectedRoom = room },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSelected) accentYellow else Color(0xFF2F4263),
                                        contentColor = if (isSelected) darkOutline else Color.White
                                    )
                                ) {
                                    Text(room, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "🔒 시민 주인은 이동·투표 담당 / 채팅·능력은 피클 담당\n🎭 마피아는 반대로 피클이 이동하고 주인이 AI인 척 채팅!",
                    color = Color(0xFFC5D4EA),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

private suspend fun checkLatestRelease(currentVersion: String): UpdateCheckResult =
    withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()

        val request = Request.Builder()
            .url(BuildConfig.UPDATE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "PickleMafia-Android/$currentVersion")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult(
                        statusText = "릴리스 확인 실패 (HTTP ${response.code}). 잠시 후 다시 시도하거나 아래 릴리스 페이지를 열어주세요."
                    )
                }
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "").trim()
                val normalizedTag = tag.removePrefix("v").removePrefix("V")
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", null)
                            break
                        }
                    }
                }
                val fallbackUrl = json.optString("html_url", BuildConfig.RELEASES_PAGE_URL)
                val finalUrl = apkUrl ?: fallbackUrl

                val hasUpdate = normalizedTag.isNotEmpty() && normalizedTag != currentVersion
                val msg = if (hasUpdate) {
                    "새 버전($tag)이 출시되었습니다! (현재: v$currentVersion)\n아래 버튼을 눌러 최신 APK를 다운로드하세요."
                } else {
                    "현재 최신 버전(v$currentVersion)을 사용 중입니다. (최신 릴리스: ${tag.ifEmpty { "v$currentVersion" }})"
                }

                UpdateCheckResult(
                    statusText = msg,
                    latestTag = tag.ifEmpty { "v$currentVersion" },
                    downloadUrl = finalUrl,
                    hasUpdate = hasUpdate
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult(
                statusText = "네트워크 오류: ${e.localizedMessage ?: "연결 실패"}\n인터넷 연결을 확인한 뒤 다시 눌러주세요."
            )
        }
    }

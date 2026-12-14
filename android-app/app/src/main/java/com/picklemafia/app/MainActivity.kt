package com.picklemafia.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import kotlinx.coroutines.launch

enum class BottomTab(val label: String, val icon: String) {
    HOME("홈", "🏠"),
    SETTINGS("설정", "⚙️")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Automatically clean up any cached APK files after an update or previous launch
        val cleanedCount = AppUpdater.cleanupCachedApks(applicationContext)
        setContent {
            PickleMafiaApp(initialCleanedApkCount = cleanedCount)
        }
    }
}

@Composable
fun PickleMafiaApp(initialCleanedApkCount: Int = 0) {
    var currentTab by remember { mutableStateOf(BottomTab.HOME) }

    val currentVersion = BuildConfig.VERSION_NAME
    var isChecking by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var updateResult by remember {
        mutableStateOf(
            UpdateCheckResult(
                statusText = if (initialCleanedApkCount > 0) {
                    "이전 업데이트 캐시 APK(${initialCleanedApkCount}개)를 자동 삭제했습니다.\n아래 버튼으로 최신 버전을 확인하세요."
                } else {
                    "아래 [업데이트 확인] 버튼을 눌러 최신 APK 버전을 확인하세요."
                }
            )
        )
    }

    val bgNavy = Color(0xFF162032)
    val navBarNavy = Color(0xFF101827)
    val pickleGreen = Color(0xFF5FA838)
    val accentYellow = Color(0xFFF3B73F)

    Scaffold(
        containerColor = bgNavy,
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(navBarNavy)
                    .navigationBarsPadding()
                    .height(36.dp)
                    .padding(horizontal = 36.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(vertical = 3.dp, horizontal = 18.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) Color(0xFF24344F) else Color.Transparent)
                            .clickable { currentTab = tab },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.icon,
                            fontSize = 16.sp,
                            color = if (selected) accentYellow else Color(0xFF8A9BB5)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            when (currentTab) {
                BottomTab.HOME -> HomeTabScreen(
                    currentVersion = currentVersion,
                    pickleGreen = pickleGreen
                )
                BottomTab.SETTINGS -> SettingsTabScreen(
                    currentVersion = currentVersion,
                    isChecking = isChecking,
                    isDownloading = isDownloading,
                    downloadProgress = downloadProgress,
                    updateResult = updateResult,
                    onCheckingChange = { isChecking = it },
                    onDownloadingChange = { isDownloading = it },
                    onProgressChange = { downloadProgress = it },
                    onUpdateResult = { updateResult = it },
                    pickleGreen = pickleGreen,
                    accentYellow = accentYellow
                )
            }
        }
    }
}

@Composable
private fun HomeTabScreen(
    currentVersion: String,
    pickleGreen: Color
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var liveSession by remember { mutableStateOf<LiveRoomSession?>(null) }
    var showLobbyDialog by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var nicknameInput by remember { mutableStateOf("이삭") }
    var joinCodeInput by remember { mutableStateOf("") }
    var lobbyError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🥒 피클 마피아",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val session = liveSession
                val pairBtnColor = when {
                    session?.picklePaired == true -> Color(0xFF2E8B57)
                    session != null -> Color(0xFF4E7CF6)
                    else -> Color(0xFF4E7CF6)
                }
                val pairBtnLabel = when {
                    session?.picklePaired == true -> "🟢 ${session.roomCode} (${session.playerCount}명)"
                    session != null -> "👥 ${session.roomCode} (${session.playerCount}명)"
                    else -> "🔗 방 만들기·입장"
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(pairBtnColor)
                        .clickable {
                            lobbyError = null
                            showLobbyDialog = true
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = pairBtnLabel,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(pickleGreen)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "v$currentVersion",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                }
            }
        }

        MafiaMapPlayArea(
            modifier = Modifier.weight(1f),
            liveSession = liveSession,
            onSessionUpdated = { liveSession = it }
        )
    }

    if (showLobbyDialog) {
        val current = liveSession
        AlertDialog(
            onDismissRequest = { if (!isBusy) showLobbyDialog = false },
            containerColor = Color(0xFF1C2940),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFDCE6F5),
            title = {
                Text(
                    text = if (current == null) "🔗 멀티플레이 방 만들기 · 입장" else "🏠 방 ${current.roomCode} (${current.playerCount}명 접속)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (current == null) {
                        OutlinedTextField(
                            value = nicknameInput,
                            onValueChange = { nicknameInput = it.take(10) },
                            label = { Text("내 닉네임", color = Color(0xFFAEC0D8), fontSize = 12.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFF3B73F),
                                unfocusedBorderColor = Color(0xFF475E84)
                            )
                        )
                        Button(
                            onClick = {
                                isBusy = true
                                lobbyError = null
                                scope.launch {
                                    val res = PairingClient.createRoom(ownerName = nicknameInput)
                                    isBusy = false
                                    res.onSuccess { created ->
                                        liveSession = created
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("pickle_invite", created.invitePrompt))
                                        Toast.makeText(context, "방 ${created.roomCode} 생성 & 피클 초대 복사됨!", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        lobbyError = "방 생성 실패: ${err.localizedMessage}"
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = pickleGreen)
                        ) {
                            Text(if (isBusy) "⏳ 처리 중..." else "➕ 새 방 만들기 (피클 초대 자동 복사)", fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider(color = Color(0xFF364968))

                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it.uppercase().take(6) },
                            label = { Text("친구 방 코드 (예: AB12)", color = Color(0xFFAEC0D8), fontSize = 12.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFF3B73F),
                                unfocusedBorderColor = Color(0xFF475E84)
                            )
                        )
                        Button(
                            onClick = {
                                if (joinCodeInput.isBlank()) {
                                    lobbyError = "방 코드를 입력해 주세요."
                                    return@Button
                                }
                                isBusy = true
                                lobbyError = null
                                scope.launch {
                                    val res = PairingClient.joinRoom(
                                        roomCode = joinCodeInput,
                                        ownerName = nicknameInput
                                    )
                                    isBusy = false
                                    res.onSuccess { joined ->
                                        liveSession = joined
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("pickle_invite", joined.invitePrompt))
                                        Toast.makeText(context, "방 ${joined.roomCode} 입장 & 내 피클 초대 복사됨!", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        lobbyError = "입장 실패: ${err.localizedMessage}"
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4E7CF6))
                        ) {
                            Text("🚪 방 코드로 입장하기", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            text = "방 코드: ${current.roomCode}\n내 닉네임: ${current.ownerName}\n배정 직업: ${current.roleName} (갱신 ${current.refreshSec}초)\n내 피클 상태: ${if (current.picklePaired) "✅ 연결됨 (${current.picklePairClicks}회 확인)" else "⏳ 피클 접속 대기 중"}",
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp
                        )
                        if (!current.lastSkillLog.isNullOrBlank()) {
                            Text(
                                text = "최근 스킬: ${current.lastSkillLog}",
                                color = Color(0xFFF3B73F),
                                fontSize = 12.sp
                            )
                        }
                        Button(
                            onClick = {
                                isBusy = true
                                lobbyError = null
                                scope.launch {
                                    val res = PairingClient.startGame(current)
                                    isBusy = false
                                    res.onSuccess { updated ->
                                        liveSession = updated
                                        Toast.makeText(context, "직업 배정 완료: ${updated.roleName}", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        lobbyError = "게임 시작 실패: ${err.localizedMessage}"
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3B73F), contentColor = Color(0xFF162032))
                        ) {
                            Text(if (current.gameStarted) "🎲 3인 PvP 역할 다시 무작위 배정" else "🎮 3인 PvP 역할 배정 & 게임 시작", fontWeight = FontWeight.ExtraBold)
                        }
                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("pickle_invite", current.invitePrompt))
                                Toast.makeText(context, "내 피클 초대 명령어 복사 완료!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = pickleGreen)
                        ) {
                            Text("📋 내 피클 초대 명령어 다시 복사", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("room_code", current.roomCode))
                                Toast.makeText(context, "방 코드 ${current.roomCode} 복사됨! 친구에게 알려주세요.", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4E7CF6))
                        ) {
                            Text("🔑 친구 초대용 방 코드(${current.roomCode}) 복사", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                liveSession = null
                                showLobbyDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🚪 방 나가기", color = Color(0xFFFF8A80))
                        }
                    }

                    if (!lobbyError.isNullOrBlank()) {
                        Text(text = lobbyError!!, color = Color(0xFFFF8A80), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { if (!isBusy) showLobbyDialog = false }) {
                    Text("닫기", color = Color(0xFFF3B73F))
                }
            }
        )
    }
}

@Composable
private fun SettingsTabScreen(
    currentVersion: String,
    isChecking: Boolean,
    isDownloading: Boolean,
    downloadProgress: Float,
    updateResult: UpdateCheckResult,
    onCheckingChange: (Boolean) -> Unit,
    onDownloadingChange: (Boolean) -> Unit,
    onProgressChange: (Float) -> Unit,
    onUpdateResult: (UpdateCheckResult) -> Unit,
    pickleGreen: Color,
    accentYellow: Color
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cardCream = Color(0xFFFAF8F2)
    val darkOutline = Color(0xFF2B3445)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "⚙️ 설정",
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF213049))
                .border(1.5.dp, Color(0xFF3A4F73), RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "현재 설치 버전",
                color = Color(0xFFC5D4EA),
                fontSize = 14.sp
            )
            Text(
                text = "v$currentVersion",
                color = accentYellow,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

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
                text = "🔄 앱 업데이트 (자동 캐시 정리)",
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

            if (isDownloading) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = pickleGreen,
                    trackColor = Color(0xFFDDE3EC)
                )
                Text(
                    text = "캐시로 다운로드 중... ${(downloadProgress * 100).toInt()}%",
                    color = darkOutline,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = {
                    if (!isChecking && !isDownloading) {
                        onCheckingChange(true)
                        onUpdateResult(UpdateCheckResult("GitHub에서 최신 버전을 확인하는 중..."))
                        scope.launch {
                            val res = AppUpdater.checkLatestRelease(currentVersion)
                            onUpdateResult(res)
                            onCheckingChange(false)
                        }
                    }
                },
                enabled = !isChecking && !isDownloading,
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
                        if (!isDownloading) {
                            onDownloadingChange(true)
                            onProgressChange(0f)
                            scope.launch {
                                val result = AppUpdater.downloadApkToCache(
                                    context = context,
                                    apkUrl = updateResult.downloadUrl,
                                    onProgress = onProgressChange
                                )
                                onDownloadingChange(false)
                                result.onSuccess { apkFile ->
                                    onUpdateResult(
                                        updateResult.copy(
                                            statusText = "다운로드 완료! 설치 화면을 엽니다.\n설치 후 앱을 다시 열면 캐시 APK가 자동 삭제됩니다."
                                        )
                                    )
                                    AppUpdater.launchApkInstaller(context, apkFile)
                                }.onFailure { err ->
                                    onUpdateResult(
                                        updateResult.copy(
                                            statusText = "다운로드 실패: ${err.localizedMessage ?: "알 수 없는 오류"}"
                                        )
                                    )
                                }
                            }
                        }
                    },
                    enabled = !isDownloading,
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
                        "⬇️ 새 버전(${updateResult.latestTag}) 바로 설치"
                    } else {
                        "⬇️ 최신 APK 다시 설치 (${updateResult.latestTag})"
                    }
                    Text(label, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val deleted = AppUpdater.cleanupCachedApks(context)
                        onUpdateResult(
                            updateResult.copy(
                                statusText = if (deleted > 0) {
                                    "캐시된 APK ${deleted}개를 삭제했습니다."
                                } else {
                                    "삭제할 캐시 APK가 없습니다. (이미 깨끗함)"
                                }
                            )
                        )
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("🧹 캐시 비우기", color = darkOutline, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.RELEASES_PAGE_URL))
                        context.startActivity(intent)
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("릴리스 페이지", color = darkOutline, fontSize = 12.sp)
                }
            }
        }
    }
}

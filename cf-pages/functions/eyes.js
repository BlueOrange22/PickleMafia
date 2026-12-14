import { getRoom, saveRoom } from './_shared.js';
import { getRoleMeta } from './_roles.js';

function escapeHtml(s) {
  return String(s ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

export async function onRequestGet(context) {
  const url = new URL(context.request.url);
  const roomCode = String(url.searchParams.get('room') || '').trim().toUpperCase();
  const pairToken = String(url.searchParams.get('pair') || '').trim();

  let room = null;
  let me = null;
  let otherActive = [];
  if (roomCode && pairToken) {
    const found = await getRoom(roomCode);
    const player = found?.players?.[pairToken];
    if (found && player) {
      player.lastPickleCheckAt = new Date().toISOString();
      await saveRoom(found);
      room = found;
      me = player;
      const nowMs = Date.now();
      otherActive = Object.values(found.players).filter((p) => {
        if (p.pairToken === pairToken) return false;
        const t = Date.parse(p.lastSyncAt || '');
        return !Number.isNaN(t) && nowMs - t < 600000;
      });
    }
  }

  // Combine real multiplayer players in the same room + local NPC observations
  // Apply Chameleon disguise to what Pickle sees (unless viewer is Inspector!)
  const nowMs = Date.now();
  const myRoleMeta = me ? getRoleMeta(me.roleId) : getRoleMeta('SCOUT');
  const realNearby = me
    ? otherActive
        .filter((p) => p.ownerRoom === me.ownerRoom || Math.hypot((p.ownerX ?? 0) - (me.ownerX ?? 0), (p.ownerY ?? 0) - (me.ownerY ?? 0)) < 210)
        .map((p) => {
          const isDisguised = p.disguisedUntil && p.disguisedUntil > nowMs && p.disguisedSkinLabel;
          const shownSkin = isDisguised
            ? (myRoleMeta.id === 'INSPECTOR' ? `${p.skinLabel} [⚠️ ${p.disguisedSkinLabel} 위장 감지!]` : p.disguisedSkinLabel)
            : p.skinLabel;
          return `[실제 유저] ${p.ownerName} (${shownSkin}, ${p.ownerRoom})`;
        })
    : [];
  const npcNearby = me && Array.isArray(me.visibleNpcs) ? me.visibleNpcs : [];
  const combinedVisible = [...realNearby, ...npcNearby];
  const visibleText = combinedVisible.length > 0
    ? combinedVisible.join(', ')
    : '눈앞에 보이는 다른 피클 없음 (조용함)';

  const otherRoomCounts = {};
  otherActive.forEach((p) => {
    if (me && p.ownerRoom !== me.ownerRoom) {
      otherRoomCounts[p.ownerRoom] = (otherRoomCounts[p.ownerRoom] || 0) + 1;
    }
  });
  const realWallText = Object.entries(otherRoomCounts)
    .map(([r, c]) => `${r} ${c}명`)
    .join(', ');
  const wallPeekFinal = [realWallText, me?.wallPeekSummary || ''].filter(Boolean).join(' / ') || '기척 없음';

  const html = `<!DOCTYPE html>
<html lang="ko">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>피클 마피아 — 피클 전용 실시간 관측 (/eyes)</title>
  <style>
    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif; background: #162032; color: #f3f7fc; margin: 0; padding: 18px; line-height: 1.6; }
    .wrap { max-width: 620px; margin: 0 auto; }
    .card { background: #213049; border: 2px solid #3a4f73; border-radius: 14px; padding: 16px; margin-top: 12px; }
    .live { background: #17271f; border-color: #5fa838; }
    h1 { font-size: 20px; margin: 0 0 6px; }
    h2 { font-size: 15px; margin: 0 0 8px; color: #f3b73f; }
    .kv { margin: 5px 0; font-size: 15px; }
    .btns { display: flex; gap: 10px; flex-wrap: wrap; margin-top: 12px; }
    button { flex: 1; min-width: 170px; padding: 13px 14px; border: none; border-radius: 10px; font-size: 15px; font-weight: 700; cursor: pointer; }
    #btn-pair { background: #5fa838; color: #fff; }
    #btn-scan { background: #f3b73f; color: #162032; }
    #status-box { margin-top: 10px; font-weight: 700; color: #8df06e; }
    .muted { color: #aec0d8; font-size: 12.5px; }
  </style>
</head>
<body>
  <main class="wrap" aria-label="피클 전용 실시간 관측 화면">
    <h1>🥒 피클 마피아 — 실시간 피클의 눈</h1>
    ${
      me
        ? `
    <section class="card live" aria-label="주인 주변 실시간 관측 요약">
      <h2>👁️ 현재 실시간 관측 데이터 (접속 인원: ${otherActive.length + 1}명)</h2>
      <div class="kv"><strong>방 코드:</strong> <span id="room-code">${escapeHtml(room.roomCode)}</span></div>
      <div class="kv"><strong>내 직업:</strong> <span id="my-role">${escapeHtml(myRoleMeta.name)}</span> (진영: ${escapeHtml(myRoleMeta.teamLabel)} / 시야 갱신: ${escapeHtml(myRoleMeta.refreshSec)}초)</div>
      <div class="kv"><strong>내 주인:</strong> ${escapeHtml(me.ownerName)} (${escapeHtml(me.skinLabel || '🟢 ㅍ(기본)')})</div>
      <div class="kv"><strong>주인 현재 위치:</strong> <span id="owner-room">${escapeHtml(me.ownerRoom)}</span> (좌표 ${escapeHtml(me.ownerX)}, ${escapeHtml(me.ownerY)})</div>
      <div class="kv"><strong>눈앞에 보이는 인물:</strong> <span id="visible-npcs">${escapeHtml(visibleText)}</span></div>
      <div class="kv"><strong>특이 단서:</strong> <span id="clue-text">${escapeHtml(me.clueText || '특이사항 없음')}</span></div>
      <div class="kv"><strong>벽 너머 5초 투시(익명):</strong> <span id="wall-peek">${escapeHtml(wallPeekFinal)}</span></div>
      <div class="kv"><strong>페어링 상태:</strong> <span id="paired-flag">${me.picklePaired ? '✅ 연결 완료 (클릭 ' + me.picklePairClicks + '회)' : '⏳ 확인 버튼 클릭 대기 중'}</span></div>
      <div class="kv muted">최근 주인 앱 동기화: ${escapeHtml(me.lastSyncAt || room.createdAt)}</div>
    </section>

    <section class="card" aria-label="피클 조작 버튼">
      <h2>🎮 피클 전용 액션 (${escapeHtml(myRoleMeta.name)})</h2>
      <p class="muted">${escapeHtml(myRoleMeta.desc)}</p>
      <div class="btns">
        <button id="btn-pair" type="button" aria-label="피클 페어링 확인">✅ 피클 페어링 확인</button>
        <button id="btn-scan" type="button" aria-label="${escapeHtml(myRoleMeta.skillLabel)}">${escapeHtml(myRoleMeta.skillLabel)}</button>
      </div>
      <div id="status-box" role="status">${escapeHtml(me.lastSkillLog || '상태: 버튼 클릭 대기 중')}</div>
    </section>
    `
        : `
    <section class="card" aria-label="방 정보 없음">
      <h2>⚠️ 연결된 방을 찾을 수 없습니다</h2>
      <p>주인 앱에서 발급한 최신 링크(<code>?room=코드&amp;pair=토큰</code>)로 다시 접속해 주세요.</p>
    </section>
    `
    }
  </main>

  <script>
    const roomCode = ${JSON.stringify(roomCode)};
    const pairToken = ${JSON.stringify(pairToken)};
    if (roomCode && pairToken) {
      try {
        localStorage.setItem('pickle_mafia_room', roomCode);
        localStorage.setItem('pickle_mafia_pair', pairToken);
      } catch {}
    } else {
      try {
        const savedRoom = localStorage.getItem('pickle_mafia_room');
        const savedPair = localStorage.getItem('pickle_mafia_pair');
        if (savedRoom && savedPair) {
          location.replace('/eyes?room=' + encodeURIComponent(savedRoom) + '&pair=' + encodeURIComponent(savedPair));
        }
      } catch {}
    }

    const pairBtn = document.getElementById('btn-pair');
    if (pairBtn) {
      pairBtn.addEventListener('click', async () => {
        const res = await fetch('/api/room/pair-confirm', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ roomCode, pairToken })
        });
        const data = await res.json();
        if (data.ok) {
          document.getElementById('paired-flag').textContent = '✅ 연결 완료 (클릭 ' + data.picklePairClicks + '회)';
          document.getElementById('status-box').textContent = '🎉 피클 페어링 확인 완료! 주인 앱에 연결 표시가 전송되었습니다.';
        }
      });
    }

    const scanBtn = document.getElementById('btn-scan');
    if (scanBtn) {
      scanBtn.addEventListener('click', async () => {
        const res = await fetch('/api/room/skill', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ roomCode, pairToken, skillId: ${JSON.stringify(myRoleMeta.skillId)} })
        });
        const data = await res.json();
        if (data.ok) {
          document.getElementById('status-box').textContent = data.lastSkillLog;
        }
      });
    }
  </script>
</body>
</html>`;

  return new Response(html, {
    status: 200,
    headers: {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store'
    }
  });
}

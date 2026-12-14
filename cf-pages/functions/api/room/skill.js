import { corsHeaders, getRoom, jsonResponse, saveRoom } from '../../_shared.js';
import { getRoleMeta } from '../../_roles.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: corsHeaders() });
}

const DISGUISE_POOL = ['🔴 ㄱ', '🔵 ㅂ', '🟣 ㅎ', '🟢 ㅍ(기본)'];

export async function onRequestPost(context) {
  let body = {};
  try {
    body = await context.request.json();
  } catch {
    return jsonResponse({ ok: false, error: 'Invalid JSON' }, 400);
  }

  const roomCode = String(body.roomCode || '').trim().toUpperCase();
  const pairToken = String(body.pairToken || '').trim();
  const requestedSkill = String(body.skillId || body.skillName || '').trim();

  const room = await getRoom(roomCode);
  const me = room?.players?.[pairToken];
  if (!room || !me) {
    return jsonResponse({ ok: false, error: 'Room or player not found' }, 404);
  }

  const roleMeta = getRoleMeta(me.roleId);
  const skillId = requestedSkill || roleMeta.skillId;
  const nowMs = Date.now();
  const nowStr = new Date(nowMs).toISOString().slice(11, 19);
  const others = Object.values(room.players || {}).filter((p) => p.pairToken !== pairToken);
  const sameRoomOthers = others.filter((p) => p.ownerRoom === me.ownerRoom);

  let logText = '';
  if (skillId === 'CHAMELEON') {
    const candidates = DISGUISE_POOL.filter((s) => s !== me.skinLabel);
    const disguised = candidates[Math.floor(Math.random() * candidates.length)] || '🔴 ㄱ';
    me.disguisedSkinLabel = disguised;
    me.disguisedUntil = nowMs + 15000;
    logText = `🎨 [카멜레온 위장] 15초간 '${disguised}' 모습으로 위장했습니다! (${nowStr})`;
  } else if (skillId === 'INSPECT') {
    if (sameRoomOthers.length > 0) {
      const target = sameRoomOthers[0];
      const isDisguised = target.disguisedUntil && target.disguisedUntil > nowMs;
      const teamLabel = target.team === 'MAFIA' ? '⚠️ 마피아' : '✅ 시민';
      logText = isDisguised
        ? `🔍 [진실의 눈] ${target.ownerName} 위장 간파! 진짜 모습: ${target.skinLabel} / 진영: ${teamLabel} (${nowStr})`
        : `🔍 [진실의 눈] ${target.ownerName}(${target.skinLabel}) 감식 완료 → 진영: ${teamLabel} (${nowStr})`;
    } else {
      logText = `🔍 [진실의 눈] 현재 ${me.ownerRoom}에 감식할 다른 유저가 없습니다. (${nowStr})`;
    }
  } else if (skillId === 'PROTECT') {
    me.protectedUntil = nowMs + 15000;
    sameRoomOthers.forEach((p) => {
      p.protectedUntil = nowMs + 15000;
    });
    logText = `🩺 [의사 보호] 15초간 ${me.ownerRoom} 내 아군을 보호합니다! (${nowStr})`;
  } else {
    logText = `⚡ [초고속 스캔] 벽 너머 감지: ${me.wallPeekSummary || '기척 없음'} (${nowStr})`;
  }

  me.lastPickleCheckAt = new Date(nowMs).toISOString();
  me.lastSkillLog = logText;
  await saveRoom(room);

  return jsonResponse({
    ok: true,
    skillId,
    lastSkillLog: logText,
    disguisedSkinLabel: me.disguisedUntil > nowMs ? me.disguisedSkinLabel : null,
    ownerRoom: me.ownerRoom,
    wallPeekSummary: me.wallPeekSummary
  });
}

import { corsHeaders, getRoom, jsonResponse, saveRoom } from '../../_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: corsHeaders() });
}

export async function onRequestPost(context) {
  let body = {};
  try {
    body = await context.request.json();
  } catch {
    return jsonResponse({ ok: false, error: 'Invalid JSON' }, 400);
  }

  const roomCode = String(body.roomCode || '').trim().toUpperCase();
  const pairToken = String(body.pairToken || '').trim();
  const skillName = String(body.skillName || '투시 스캔').trim();

  const room = await getRoom(roomCode);
  const player = room?.players?.[pairToken];
  if (!room || !player) {
    return jsonResponse({ ok: false, error: 'Room or player not found' }, 404);
  }

  const now = new Date().toISOString();
  player.lastPickleCheckAt = now;
  player.lastSkillLog = `[${skillName}] 실행 완료 (${now.slice(11, 19)} UTC)`;
  await saveRoom(room);

  return jsonResponse({
    ok: true,
    lastSkillLog: player.lastSkillLog,
    ownerRoom: player.ownerRoom,
    visibleNpcs: player.visibleNpcs,
    wallPeekSummary: player.wallPeekSummary,
    clueText: player.clueText
  });
}

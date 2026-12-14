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
  if (!room || room.pairToken !== pairToken) {
    return jsonResponse({ ok: false, error: 'Room not found or invalid pairToken' }, 404);
  }

  const now = new Date().toISOString();
  room.lastPickleCheckAt = now;
  room.lastSkillLog = `[${skillName}] 실행 완료 (${now.slice(11, 19)} UTC)`;
  await saveRoom(room);

  return jsonResponse({
    ok: true,
    lastSkillLog: room.lastSkillLog,
    ownerRoom: room.ownerRoom,
    visibleNpcs: room.visibleNpcs,
    wallPeekSummary: room.wallPeekSummary,
    clueText: room.clueText
  });
}

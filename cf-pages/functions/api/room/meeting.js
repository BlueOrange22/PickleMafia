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
  const action = String(body.action || 'START').trim().toUpperCase(); // START | RESUME

  const room = await getRoom(roomCode);
  const me = room?.players?.[pairToken];
  if (!room || !me) {
    return jsonResponse({ ok: false, error: 'Room or player not found' }, 404);
  }

  if (!Array.isArray(room.chatMessages)) room.chatMessages = [];
  const nowStr = new Date().toISOString().slice(11, 19);

  if (action === 'RESUME') {
    room.phase = 'PLAYING';
    room.votes = {};
    room.voteResult = null;
    if (room.winner) {
      // Reset alive flags when restarting after game over
      Object.values(room.players).forEach((p) => { p.alive = true; });
      room.winner = null;
    }
    room.chatMessages.push({
      id: 'sys_' + Date.now(),
      senderName: '시스템',
      senderSkin: '',
      text: `🗺️ ${me.ownerName}님이 회의를 종료하고 활동 시간으로 돌아갔습니다.`,
      time: nowStr,
      isSystem: true
    });
  } else {
    room.phase = 'MEETING';
    room.votes = {};
    room.voteResult = null;
    room.chatMessages.push({
      id: 'sys_' + Date.now(),
      senderName: '시스템',
      senderSkin: '',
      text: `🔔 ${me.ownerName}님이 광장 긴급 회의를 소집했습니다! 피클에게 들은 정보를 공유하고 투표하세요.`,
      time: nowStr,
      isSystem: true
    });
  }

  room.chatMessages = room.chatMessages.slice(-50);
  await saveRoom(room);

  return jsonResponse({
    ok: true,
    phase: room.phase,
    chatMessages: room.chatMessages
  });
}

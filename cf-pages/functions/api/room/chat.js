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
  const text = String(body.text || '').trim().slice(0, 200);

  if (!text) {
    return jsonResponse({ ok: false, error: 'Empty message' }, 400);
  }

  const room = await getRoom(roomCode);
  const me = room?.players?.[pairToken];
  if (!room || !me) {
    return jsonResponse({ ok: false, error: 'Room or player not found' }, 404);
  }
  if (me.alive === false) {
    return jsonResponse({ ok: false, error: '탈락한 플레이어는 발언할 수 없습니다.' }, 403);
  }

  if (!Array.isArray(room.chatMessages)) room.chatMessages = [];
  const msg = {
    id: 'msg_' + Date.now() + '_' + Math.floor(Math.random() * 1000),
    senderId: me.playerId,
    senderName: me.ownerName,
    senderSkin: me.skinLabel || '🟢 ㅍ',
    text,
    time: new Date().toISOString().slice(11, 19),
    isSystem: false
  };
  room.chatMessages.push(msg);
  room.chatMessages = room.chatMessages.slice(-50);
  await saveRoom(room);

  return jsonResponse({
    ok: true,
    message: msg,
    chatMessages: room.chatMessages
  });
}

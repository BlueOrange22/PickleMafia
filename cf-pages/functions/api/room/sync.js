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
  if (!roomCode || !pairToken) {
    return jsonResponse({ ok: false, error: 'roomCode and pairToken are required' }, 400);
  }

  let room = await getRoom(roomCode);
  if (!room) {
    // Auto-rehydrate room if edge cache evicted
    room = {
      roomCode,
      pairToken,
      ownerName: body.ownerName || '주인',
      picklePaired: false,
      picklePairClicks: 0,
      lastPickleCheckAt: null,
      lastSkillLog: null,
      createdAt: new Date().toISOString()
    };
  } else if (room.pairToken !== pairToken) {
    return jsonResponse({ ok: false, error: 'Invalid pairToken' }, 403);
  }

  if (typeof body.ownerRoom === 'string') room.ownerRoom = body.ownerRoom;
  if (typeof body.ownerX === 'number') room.ownerX = Math.round(body.ownerX);
  if (typeof body.ownerY === 'number') room.ownerY = Math.round(body.ownerY);
  if (typeof body.skinLabel === 'string') room.skinLabel = body.skinLabel;
  if (Array.isArray(body.visibleNpcs)) room.visibleNpcs = body.visibleNpcs;
  if (typeof body.wallPeekSummary === 'string') room.wallPeekSummary = body.wallPeekSummary;
  if (typeof body.clueText === 'string') room.clueText = body.clueText;
  room.lastOwnerSyncAt = new Date().toISOString();

  await saveRoom(room);

  return jsonResponse({
    ok: true,
    roomCode: room.roomCode,
    picklePaired: !!room.picklePaired,
    picklePairClicks: room.picklePairClicks || 0,
    lastPickleCheckAt: room.lastPickleCheckAt,
    lastSkillLog: room.lastSkillLog
  });
}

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
  const room = await getRoom(roomCode);
  if (!room || room.pairToken !== pairToken) {
    return jsonResponse({ ok: false, error: 'Room not found or invalid pairToken' }, 404);
  }

  room.picklePaired = true;
  room.picklePairClicks = (room.picklePairClicks || 0) + 1;
  room.lastPickleCheckAt = new Date().toISOString();
  await saveRoom(room);

  return jsonResponse({
    ok: true,
    picklePaired: true,
    picklePairClicks: room.picklePairClicks,
    lastPickleCheckAt: room.lastPickleCheckAt
  });
}

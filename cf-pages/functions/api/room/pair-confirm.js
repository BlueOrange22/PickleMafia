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
  const player = room?.players?.[pairToken];
  if (!room || !player) {
    return jsonResponse({ ok: false, error: 'Room or player not found' }, 404);
  }

  player.picklePaired = true;
  player.picklePairClicks = (player.picklePairClicks || 0) + 1;
  player.lastPickleCheckAt = new Date().toISOString();
  await saveRoom(room);

  return jsonResponse({
    ok: true,
    picklePaired: true,
    picklePairClicks: player.picklePairClicks,
    lastPickleCheckAt: player.lastPickleCheckAt
  });
}

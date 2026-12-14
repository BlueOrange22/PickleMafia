import { corsHeaders, getRoom, jsonResponse, saveRoom } from '../../_shared.js';
import { ROLE_ORDER, getRoleMeta } from '../../_roles.js';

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
  const roleOverride = body.roleOverride ? String(body.roleOverride).trim().toUpperCase() : null;

  const room = await getRoom(roomCode);
  if (!room || !room.players) {
    return jsonResponse({ ok: false, error: 'Room not found' }, 404);
  }

  const players = Object.values(room.players);
  if (players.length === 0) {
    return jsonResponse({ ok: false, error: 'No players in room' }, 400);
  }

  // Shuffle 4-role pool and assign to all players in room
  const shuffled = [...ROLE_ORDER].sort(() => Math.random() - 0.5);
  players.forEach((p, idx) => {
    let assigned = shuffled[idx % shuffled.length];
    if (roleOverride && p.pairToken === pairToken && ROLE_ORDER.includes(roleOverride)) {
      assigned = roleOverride;
    }
    const meta = getRoleMeta(assigned);
    p.roleId = meta.id;
    p.roleName = meta.name;
    p.team = meta.team;
    p.refreshSec = meta.refreshSec;
    p.alive = true;
    p.disguisedUntil = 0;
    p.disguisedSkinLabel = null;
    p.protectedUntil = 0;
    p.lastSkillLog = `게임 시작! 배정 직업: ${meta.name} (갱신 ${meta.refreshSec}초)`;
  });

  room.gameStarted = true;
  room.startedAt = new Date().toISOString();
  await saveRoom(room);

  const me = room.players[pairToken] || players[0];
  return jsonResponse({
    ok: true,
    roomCode: room.roomCode,
    gameStarted: true,
    myRole: {
      roleId: me.roleId,
      roleName: me.roleName,
      team: me.team,
      refreshSec: me.refreshSec
    },
    playerCount: players.length
  });
}

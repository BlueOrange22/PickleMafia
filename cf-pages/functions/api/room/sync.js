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

  const nowIso = new Date().toISOString();
  const nowMs = Date.now();
  let room = await getRoom(roomCode);
  if (!room) {
    room = {
      roomCode,
      pairToken,
      players: {},
      createdAt: nowIso
    };
  }
  if (!room.players || typeof room.players !== 'object') {
    room.players = {};
  }

  let me = room.players[pairToken];
  if (!me) {
    me = {
      playerId: 'p_' + pairToken.slice(0, 4),
      pairToken,
      ownerName: body.ownerName || '주인',
      skinId: body.skinId || 'GREEN_P',
      skinLabel: body.skinLabel || '🟢 초록',
      hatId: body.hatId || 'NONE',
      ownerRoom: body.ownerRoom || '🏛️ 중앙 광장',
      ownerX: typeof body.ownerX === 'number' ? Math.round(body.ownerX) : 672,
      ownerY: typeof body.ownerY === 'number' ? Math.round(body.ownerY) : 462,
      facingRight: body.facingRight !== false,
      visibleNpcs: [],
      wallPeekSummary: '기척 없음',
      clueText: '특이사항 없음',
      picklePaired: false,
      picklePairClicks: 0,
      lastPickleCheckAt: null,
      lastSkillLog: null,
      lastSyncAt: nowIso
    };
    room.players[pairToken] = me;
  }

  if (typeof body.ownerName === 'string' && body.ownerName.trim()) me.ownerName = body.ownerName.trim();
  if (typeof body.ownerRoom === 'string') me.ownerRoom = body.ownerRoom;
  if (typeof body.ownerX === 'number') me.ownerX = Math.round(body.ownerX);
  if (typeof body.ownerY === 'number') me.ownerY = Math.round(body.ownerY);
  if (typeof body.facingRight === 'boolean') me.facingRight = body.facingRight;
  if (typeof body.skinId === 'string') me.skinId = body.skinId;
  if (typeof body.skinLabel === 'string') me.skinLabel = body.skinLabel;
  if (typeof body.hatId === 'string') me.hatId = body.hatId.trim().slice(0, 24) || 'NONE';
  if (Array.isArray(body.visibleNpcs)) me.visibleNpcs = body.visibleNpcs;
  if (typeof body.wallPeekSummary === 'string') me.wallPeekSummary = body.wallPeekSummary;
  if (typeof body.clueText === 'string') me.clueText = body.clueText;
  if (typeof body.emote === 'string' && body.emote.trim()) {
    me.emote = body.emote.trim().slice(0, 8);
    me.emoteUntil = nowMs + 2800;
  }
  me.lastSyncAt = nowIso;

  await saveRoom(room);

  // Return active other players in the same room (synced within last 10m)
  const activeAll = Object.values(room.players).filter((p) => {
    const t = Date.parse(p.lastSyncAt || '');
    return !Number.isNaN(t) && nowMs - t < 600000;
  });

  const otherPlayers = activeAll
    .filter((p) => p.pairToken !== pairToken)
    .map((p) => ({
      playerId: p.playerId,
      ownerName: p.ownerName,
      skinId: p.skinId || 'RED_G',
      skinLabel: p.skinLabel || '🔴 빨강',
      hatId: p.hatId || 'NONE',
      ownerRoom: p.ownerRoom || '🏛️ 중앙 광장',
      ownerX: p.ownerX ?? 672,
      ownerY: p.ownerY ?? 462,
      facingRight: p.facingRight !== false,
      alive: p.alive !== false,
      emote: p.emoteUntil && p.emoteUntil > nowMs ? p.emote : null,
      picklePaired: !!p.picklePaired
    }));

  const rosterPlayers = activeAll.map((p) => ({
    playerId: p.playerId,
    ownerName: p.ownerName,
    skinLabel: p.skinLabel || '🟢 초록',
    alive: p.alive !== false,
    isMe: p.pairToken === pairToken
  }));

  return jsonResponse({
    ok: true,
    roomCode: room.roomCode,
    phase: room.phase || 'PLAYING',
    gameStarted: !!room.gameStarted,
    playerCount: otherPlayers.length + 1,
    roleId: me.roleId || 'SCOUT',
    roleName: me.roleName || '⚡ 정찰병',
    team: me.team || 'CITIZEN',
    refreshSec: me.refreshSec || 2,
    alive: me.alive !== false,
    disguisedSkinLabel: me.disguisedUntil && me.disguisedUntil > nowMs ? me.disguisedSkinLabel : null,
    picklePaired: !!me.picklePaired,
    picklePairClicks: me.picklePairClicks || 0,
    lastPickleCheckAt: me.lastPickleCheckAt,
    lastSkillLog: me.lastSkillLog,
    chatMessages: Array.isArray(room.chatMessages) ? room.chatMessages.slice(-30) : [],
    votes: room.votes || {},
    voteResult: room.voteResult || null,
    winner: room.winner || null,
    rosterPlayers,
    otherPlayers
  });
}

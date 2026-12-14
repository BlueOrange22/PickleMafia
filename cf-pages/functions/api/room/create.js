import { corsHeaders, jsonResponse, randomCode, randomDigits, saveRoom } from '../../_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: corsHeaders() });
}

export async function onRequestPost(context) {
  let body = {};
  try {
    body = await context.request.json();
  } catch {
    body = {};
  }

  const roomCode = (body.roomCode ? String(body.roomCode).trim().toUpperCase() : '') || randomCode(4);
  const pairToken = (body.pairToken ? String(body.pairToken).trim() : '') || randomDigits(6);
  const playerId = 'p_' + randomCode(6);
  const ownerName = (body.ownerName ? String(body.ownerName).trim() : '') || '주인1';
  const skinId = String(body.skinId || 'GREEN_P');
  const skinLabel = String(body.skinLabel || '🟢 ㅍ(기본)');

  const origin = new URL(context.request.url).origin;
  const eyesUrl = `${origin}/eyes?room=${encodeURIComponent(roomCode)}&pair=${encodeURIComponent(pairToken)}`;
  const now = new Date().toISOString();

  const hostPlayer = {
    playerId,
    pairToken,
    ownerName,
    skinId,
    skinLabel,
    ownerRoom: body.ownerRoom || '🏛️ 중앙 광장',
    ownerX: typeof body.ownerX === 'number' ? Math.round(body.ownerX) : 672,
    ownerY: typeof body.ownerY === 'number' ? Math.round(body.ownerY) : 462,
    facingRight: true,
    visibleNpcs: Array.isArray(body.visibleNpcs) ? body.visibleNpcs : [],
    wallPeekSummary: body.wallPeekSummary || '아직 벽 너머 기척 없음',
    clueText: body.clueText || '특이사항 없음',
    picklePaired: false,
    picklePairClicks: 0,
    lastPickleCheckAt: null,
    lastSkillLog: null,
    lastSyncAt: now
  };

  const room = {
    roomCode,
    pairToken, // backward-compatible host token
    players: { [pairToken]: hostPlayer },
    createdAt: now
  };

  await saveRoom(room);

  return jsonResponse({
    ok: true,
    roomCode,
    playerId,
    pairToken,
    ownerName,
    eyesUrl,
    playerCount: 1,
    pickleInvitePrompt: `${eyesUrl} 에 들어가서 [피클 페어링 확인] 버튼을 누르고, 화면에 적힌 내 현재 위치와 주변 상황을 설명해 줘!`
  });
}

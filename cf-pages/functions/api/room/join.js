import { corsHeaders, getRoom, jsonResponse, randomCode, randomDigits, saveRoom } from '../../_shared.js';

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
  if (!roomCode) {
    return jsonResponse({ ok: false, error: '방 코드를 입력해 주세요.' }, 400);
  }

  const room = await getRoom(roomCode);
  if (!room) {
    return jsonResponse({ ok: false, error: `방(${roomCode})을 찾을 수 없습니다.` }, 404);
  }

  if (!room.players || typeof room.players !== 'object') {
    room.players = {};
  }

  const pairToken = randomDigits(6);
  const playerId = 'p_' + randomCode(6);
  const existingCount = Object.keys(room.players).length;
  const ownerName = (body.ownerName ? String(body.ownerName).trim() : '') || `플레이어${existingCount + 1}`;
  const defaultSkins = [
    { id: 'GREEN_P', label: '🟢 ㅍ(기본)' },
    { id: 'RED_G', label: '🔴 ㄱ' },
    { id: 'BLUE_B', label: '🔵 ㅂ' },
    { id: 'LAVENDER_H', label: '🟣 ㅎ' }
  ];
  const picked = defaultSkins[existingCount % defaultSkins.length];
  const skinId = String(body.skinId || picked.id);
  const skinLabel = String(body.skinLabel || picked.label);

  const origin = new URL(context.request.url).origin;
  const eyesUrl = `${origin}/eyes?room=${encodeURIComponent(roomCode)}&pair=${encodeURIComponent(pairToken)}`;
  const now = new Date().toISOString();

  room.players[pairToken] = {
    playerId,
    pairToken,
    ownerName,
    skinId,
    skinLabel,
    ownerRoom: '🏛️ 중앙 광장',
    ownerX: 650 + (existingCount % 3) * 24,
    ownerY: 462,
    facingRight: true,
    visibleNpcs: [],
    wallPeekSummary: '주변 살피는 중...',
    clueText: '특이사항 없음',
    picklePaired: false,
    picklePairClicks: 0,
    lastPickleCheckAt: null,
    lastSkillLog: null,
    lastSyncAt: now
  };

  await saveRoom(room);

  return jsonResponse({
    ok: true,
    roomCode,
    playerId,
    pairToken,
    ownerName,
    skinId,
    eyesUrl,
    playerCount: Object.keys(room.players).length,
    pickleInvitePrompt: `${eyesUrl} 에 들어가서 [피클 페어링 확인] 버튼을 누르고, 화면에 적힌 내 현재 위치와 주변 상황을 설명해 줘!`
  });
}

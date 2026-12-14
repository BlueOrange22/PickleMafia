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
  const targetPlayerId = body.targetPlayerId ? String(body.targetPlayerId).trim() : null; // playerId or 'SKIP'
  const finalize = body.finalize === true;

  const room = await getRoom(roomCode);
  const me = room?.players?.[pairToken];
  if (!room || !me) {
    return jsonResponse({ ok: false, error: 'Room or player not found' }, 404);
  }

  if (!room.votes || typeof room.votes !== 'object') room.votes = {};
  if (!Array.isArray(room.chatMessages)) room.chatMessages = [];

  if (targetPlayerId && me.alive !== false) {
    room.votes[me.playerId] = targetPlayerId;
  }

  const alivePlayers = Object.values(room.players).filter((p) => p.alive !== false);
  const allVoted = alivePlayers.length > 0 && alivePlayers.every((p) => Boolean(room.votes[p.playerId]));

  if (finalize || allVoted) {
    // Tally votes
    const counts = {};
    Object.values(room.votes).forEach((tid) => {
      counts[tid] = (counts[tid] || 0) + 1;
    });

    let topId = null;
    let topCount = 0;
    let tie = false;
    for (const [tid, cnt] of Object.entries(counts)) {
      if (cnt > topCount) {
        topId = tid;
        topCount = cnt;
        tie = false;
      } else if (cnt === topCount && cnt > 0) {
        tie = true;
      }
    }

    const nowStr = new Date().toISOString().slice(11, 19);
    let resultMsg = '';
    let ejectedVictim = null;
    if (!topId || topId === 'SKIP' || tie) {
      resultMsg = tie
        ? '⚖️ 투표가 동률로 아무도 추방되지 않았습니다.'
        : '⚖️ 건너뛰기(스킵)로 아무도 추방되지 않았습니다.';
    } else {
      const victim = Object.values(room.players).find((p) => p.playerId === topId);
      if (victim) {
        victim.alive = false;
        ejectedVictim = victim;
        const roleTxt = victim.roleName || 'AI 시민';
        resultMsg = `🚨 ${victim.ownerName}님이 추방되었습니다! (정체: ${roleTxt})`;
      } else {
        resultMsg = '⚖️ 대상을 찾지 못해 아무도 추방되지 않았습니다.';
      }
    }

    // Check 3-player Reverse Turing PvP win conditions
    let winner = null;
    if (ejectedVictim && ejectedVictim.team === 'DODO') {
      winner = 'DODO';
      resultMsg += `\n🐦 ${ejectedVictim.ownerName}님이 투표로 추방되어 [훼방꾼 도도새 단독 승리]!`;
    } else if (room.gameStarted) {
      const remaining = Object.values(room.players).filter((p) => p.alive !== false);
      const aliveMafiaA = remaining.some((p) => p.team === 'MAFIA_A');
      const aliveMafiaB = remaining.some((p) => p.team === 'MAFIA_B');
      if (aliveMafiaA && !aliveMafiaB) {
        winner = 'MAFIA_A';
        resultMsg += '\n🗡️ 라이벌 마피아 B가 탈락하여 [라이벌 마피아 A 단독 승리]!';
      } else if (!aliveMafiaA && aliveMafiaB) {
        winner = 'MAFIA_B';
        resultMsg += '\n🗡️ 라이벌 마피아 A가 탈락하여 [라이벌 마피아 B 단독 승리]!';
      } else if (!aliveMafiaA && !aliveMafiaB) {
        winner = 'AI_CITIZEN';
        resultMsg += '\n🛡️ 인간 마피아가 모두 추방되어 [AI 시민 배심원단 승리]!';
      }
    }

    room.voteResult = resultMsg;
    room.winner = winner;
    room.phase = 'RESULT';
    room.chatMessages.push({
      id: 'res_' + Date.now(),
      senderName: '시스템',
      senderSkin: '',
      text: resultMsg,
      time: nowStr,
      isSystem: true
    });
    room.chatMessages = room.chatMessages.slice(-50);
  }

  await saveRoom(room);

  return jsonResponse({
    ok: true,
    phase: room.phase || 'MEETING',
    votes: room.votes,
    voteResult: room.voteResult || null,
    winner: room.winner || null,
    chatMessages: room.chatMessages
  });
}

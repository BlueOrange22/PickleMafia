import { corsHeaders, jsonResponse } from '../../_shared.js';

const ROOMS = ['광장', '병원', '사무소', '도서관', '발전실', '식당', '뒷골목', '창고'];
const COLORS = ['🟢 초록', '🔴 빨강', '🔵 파랑', '🟣 보라'];

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: corsHeaders() });
}

function buildRuleFallback(mode, witnessLogs, chatHistory, aliveAis, candidates) {
  const lastHuman = [...chatHistory].reverse().find((m) => String(m.senderName || '').startsWith('나'));
  const lastText = String(lastHuman?.text || '');
  const hasHumanTell = /[!ㅋ]/.test(lastText);
  const hasDodoTaunt = witnessLogs.some((l) => l.includes('수상하게 배회') || l.includes('경보'));

  // Extract claimed room from human's latest message vs actual witnessed room
  const claimedRoom = ROOMS.find((r) => lastText.includes(r)) || null;
  const witnessedRooms = witnessLogs
    .filter((l) => l.includes('초록') || l.includes('목격'))
    .map((l) => ROOMS.find((r) => l.includes(r)))
    .filter(Boolean);
  const latestWitnessRoom = witnessedRooms.length > 0 ? witnessedRooms[witnessedRooms.length - 1] : null;
  const alibiMismatch = Boolean(claimedRoom && latestWitnessRoom && claimedRoom !== latestWitnessRoom);

  // Check if human accused a specific color
  const accusedColor = COLORS.find((c) => c !== '🟢 초록' && lastText.includes(c)) || null;
  const accusedCandidate = accusedColor
    ? candidates.find((c) => c.id !== 'me' && String(c.skin || '').includes(accusedColor))
    : null;

  const meCandidate = candidates.find((c) => c.id === 'me') || candidates[0];

  if (mode === 'VOTE') {
    const votes = aliveAis.map((ai, idx) => {
      let target = null;
      let reason = '동선 비교 결과 의심';
      if ((hasHumanTell || hasDodoTaunt || alibiMismatch) && idx < Math.ceil(aliveAis.length * 0.7)) {
        target = meCandidate;
        reason = alibiMismatch
          ? `${latestWitnessRoom} 목격과 ${claimedRoom} 진술 불일치`
          : hasDodoTaunt
            ? '수상한 배회 기록 감지'
            : '인간 특유의 감정 부호 감지';
      } else if (accusedCandidate && idx % 2 === 0) {
        target = accusedCandidate;
        reason = `${accusedColor} 지목 의견에 동조`;
      } else {
        const pool = candidates.filter((c) => c.id !== ai.id);
        target = pool[idx % Math.max(1, pool.length)] || meCandidate;
        reason = '알리바이 미확인';
      }
      return {
        aiId: ai.id,
        aiName: ai.name,
        targetId: target ? target.id : 'SKIP',
        reason
      };
    });
    return { engine: 'rule-fallback', replies: [], votes };
  }

  // DISCUSS mode: 1~2 alive AIs respond in the exact short card-combiner style
  const speakers = aliveAis.slice(0, Math.min(2, aliveAis.length));
  const replies = speakers.map((ai, idx) => {
    let text = '';
    if (idx === 0 && alibiMismatch) {
      text = `🟢 초록 ${claimedRoom} 얘기 거짓말 같음?`;
    } else if (idx === 0 && hasHumanTell) {
      text = '🟢 초록 좀 수상함.';
    } else if (idx === 0 && hasDodoTaunt) {
      text = `${latestWitnessRoom || '광장'}에서 🟢 초록 좀 수상함.`;
    } else if (idx === 0 && accusedColor) {
      text = `${accusedColor} ${claimedRoom || ai.room || '광장'} 있었음?`;
    } else if (idx === 1 && accusedColor) {
      text = `${accusedColor} 얘기 거짓말 같음...`;
    } else {
      const r = ai.room || '광장';
      text = idx === 0 ? `나 아까 ${r}에 있었음.` : `${r} 쪽으로 누군가 지나감.`;
    }
    return {
      aiId: ai.id,
      name: ai.name,
      skin: ai.skin,
      text
    };
  });

  return { engine: 'rule-fallback', replies, votes: [] };
}

function buildJuryPrompts(mode, witnessLogs, chatHistory, aliveAis, candidates) {
  const systemPrompt = [
    '너는 "피클 마피아(역 튜링 테스트 마피아)" 앱의 AI 시민 배심원단 시뮬레이터다.',
    '게임 세계관: 8개 방(광장, 병원, 사무소, 도서관, 발전실, 식당, 뒷골목, 창고)으로 이뤄진 저택에서 AI 시민 5명이 순찰하며, 인간(라이벌 마피아 또는 도도새)이 AI인 척 숨어 있다.',
    '',
    '[필수 말투 규칙 - 앱의 4슬롯 카드 조합기와 100% 동일한 톤 유지]',
    '1. 모든 AI 발언(text)은 반드시 10~24자 이내의 짧은 한국어 반말 음슴체 1문장으로만 쓴다.',
    '   허용 패턴 예시:',
    '   - "나 아까 식당에 있었음."',
    '   - "🟢 초록 병원 얘기 거짓말 같음."',
    '   - "식당에서 🟢 초록 좀 수상함?"',
    '   - "뒷골목 시신 근처에서 🔴 빨강 봄."',
    '   - "광장 쪽으로 🔵 파랑 지나감."',
    '   - "병원에서 🟣 보라랑 같이 있었음."',
    '   - "누군가 거짓말함..."',
    '2. 자기 자신을 가리킬 때는 절대 자기 색깔 이름을 쓰지 말고 반드시 "나"라고 말한다. (예: 알파가 🔴 빨강이면 "🔴 빨강은~" 금지, "나 아까~" 사용)',
    '3. AI 시민은 차분한 논리형이므로 절대 느낌표(!)나 웃음(ㅋㅋ)을 쓰지 않는다. 문장 끝은 ".", "?", "..." 중 하나만 사용한다.',
    '4. "경고:", "시스템:", "분석 결과", "보고합니다" 같은 로봇 말투나 긴 설명 문장을 절대 쓰지 않는다.',
    '5. 캐릭터 호칭은 반드시 색깔 이름(🟢 초록, 🔴 빨강, 🔵 파랑, 🟣 보라)만 사용하고, 장소는 8개 방 이름(광장, 병원, 사무소, 도서관, 발전실, 식당, 뒷골목, 창고)만 사용한다.',
    '',
    '[추리 및 토론 규칙]',
    '6. 알리바이 모순 최우선(비중 70%): witnessLogs에 "X가 A방에서 목격됨" 기록이 있는데 recentChat에서 X가 "나 B방에 있었음"이라고 거짓말하면, 목격한 AI가 즉시 그 모순을 짚어 반박한다.',
    '7. 인간 말투·어그로 감지(비중 30%): recentChat에서 "!" 또는 "ㅋㅋ"를 쓰거나, witnessLogs에 "수상함", "정전", "경보" 기록이 남은 대상을 인간으로 의심한다.',
    '8. DISCUSS 모드에서는 생존 AI 중 서로 다른 2명(1명만 남았으면 1명)이 답한다. 1번 화자는 최신 발언/목격 모순에 직접 반응하고, 2번 화자는 다른 시각(질문, 동조, 또는 본인 위치 알리바이)을 말한다. 두 사람이 똑같은 말을 반복하지 마라.',
    '9. VOTE 모드에서는 aliveAis의 모든 AI가 정확히 1표씩 투표한다. targetId는 반드시 candidates 중 alive=true인 id 또는 "SKIP"이어야 하며, 절대 자기 자신(ai.id)에게 투표하지 마라. 직접 목격·모순 증거가 뚜렷하면 그 대상에게 표를 모으고, 근거가 약한 AI는 다른 의심 대상이나 "SKIP"을 선택해 자연스러운 투표를 만든다. reason은 6~14자 한국어로 아주 짧게 쓴다.',
    '10. 반드시 유효한 JSON 객체만 출력한다.'
  ].join('\n');

  const userPayload = {
    mode,
    witnessLogs: witnessLogs.slice(-8),
    recentChat: chatHistory.slice(-10),
    aliveAis,
    candidates: candidates.filter((c) => c.alive !== false),
    requiredOutputFormat:
      mode === 'VOTE'
        ? {
            votes: [
              {
                aiId: 'aliveAis[].id',
                aiName: 'aliveAis[].name',
                targetId: 'alive candidate id or SKIP (never aiId)',
                reason: '6~14자 짧은 투표 사유'
              }
            ]
          }
        : {
            replies: [
              {
                aiId: 'aliveAis[].id',
                name: 'aliveAis[].name',
                skin: 'aliveAis[].skin',
                text: '10~24자 카드 조합 말투 1줄 (!, ㅋㅋ 금지)'
              }
            ]
          }
  };

  return { systemPrompt, userPayload };
}

function sanitizeJuryResult(engine, mode, parsed, aliveAis, candidates) {
  const aiMap = new Map(aliveAis.map((a) => [a.id, a]));
  const aliveCandIds = new Set(candidates.filter((c) => c.alive !== false).map((c) => c.id));

  if (mode === 'VOTE') {
    const rawVotes = Array.isArray(parsed.votes) ? parsed.votes : [];
    const seen = new Set();
    const votes = [];
    for (const v of rawVotes) {
      const ai = aiMap.get(v?.aiId);
      if (!ai || seen.has(ai.id)) continue;
      seen.add(ai.id);
      let targetId = String(v?.targetId || 'SKIP');
      if (targetId !== 'SKIP' && (!aliveCandIds.has(targetId) || targetId === ai.id)) {
        targetId = 'SKIP';
      }
      const reason = String(v?.reason || '동선 의심').replace(/\s+/g, ' ').trim().slice(0, 18);
      votes.push({
        aiId: ai.id,
        aiName: ai.name,
        targetId,
        reason: reason || '동선 의심'
      });
    }
    return { engine, replies: [], votes };
  }

  const rawReplies = Array.isArray(parsed.replies) ? parsed.replies : [];
  const replies = [];
  for (const r of rawReplies.slice(0, 2)) {
    const ai = aiMap.get(r?.aiId) || aliveAis[replies.length];
    if (!ai) continue;
    let text = String(r?.text || '')
      .replace(/[!ㅋ]+/g, '.')
      .replace(/\.{4,}/g, '...')
      .replace(/\s+/g, ' ')
      .trim()
      .slice(0, 32);
    if (!text) continue;
    replies.push({
      aiId: ai.id,
      name: ai.name,
      skin: ai.skin,
      text
    });
  }
  return { engine, replies, votes: [] };
}

async function callOpenAiJury(apiKey, mode, witnessLogs, chatHistory, aliveAis, candidates) {
  const model = 'gpt-4o-mini';
  const { systemPrompt, userPayload } = buildJuryPrompts(mode, witnessLogs, chatHistory, aliveAis, candidates);

  const resp = await fetch('https://api.openai.com/v1/chat/completions', {
    method: 'POST',
    headers: {
      'content-type': 'application/json',
      authorization: `Bearer ${apiKey}`
    },
    body: JSON.stringify({
      model,
      temperature: 0.65,
      max_tokens: 512,
      response_format: { type: 'json_object' },
      messages: [
        { role: 'system', content: systemPrompt },
        { role: 'user', content: JSON.stringify(userPayload) }
      ]
    })
  });

  if (!resp.ok) {
    throw new Error(`OpenAI HTTP ${resp.status}`);
  }
  const data = await resp.json();
  const rawText = data?.choices?.[0]?.message?.content || '';
  const parsed = JSON.parse(rawText);
  return sanitizeJuryResult(model, mode, parsed, aliveAis, candidates);
}

async function callGeminiJury(apiKey, mode, witnessLogs, chatHistory, aliveAis, candidates) {
  const model = 'gemini-2.5-flash';
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${encodeURIComponent(apiKey)}`;
  const { systemPrompt, userPayload } = buildJuryPrompts(mode, witnessLogs, chatHistory, aliveAis, candidates);

  const resp = await fetch(url, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: systemPrompt }] },
      contents: [{ role: 'user', parts: [{ text: JSON.stringify(userPayload) }] }],
      generationConfig: {
        temperature: 0.65,
        maxOutputTokens: 512,
        responseMimeType: 'application/json'
      }
    })
  });

  if (!resp.ok) {
    throw new Error(`Gemini HTTP ${resp.status}`);
  }
  const data = await resp.json();
  const rawText = data?.candidates?.[0]?.content?.parts?.[0]?.text || '';
  const parsed = JSON.parse(rawText);
  return sanitizeJuryResult(model, mode, parsed, aliveAis, candidates);
}

export async function onRequestPost(context) {
  let body = {};
  try {
    body = await context.request.json();
  } catch {
    return jsonResponse({ ok: false, error: 'Invalid JSON' }, 400);
  }

  const mode = String(body.mode || 'DISCUSS').toUpperCase() === 'VOTE' ? 'VOTE' : 'DISCUSS';
  const witnessLogs = Array.isArray(body.witnessLogs) ? body.witnessLogs.map(String) : [];
  const chatHistory = Array.isArray(body.chatHistory) ? body.chatHistory : [];
  const aliveAis = Array.isArray(body.aliveAis) ? body.aliveAis : [];
  const candidates = Array.isArray(body.candidates) ? body.candidates : [];

  if (aliveAis.length === 0) {
    return jsonResponse({ ok: true, engine: 'none', replies: [], votes: [] });
  }

  const openAiKey = context.env?.OPENAI_API_KEY || '';
  const geminiKey = context.env?.GEMINI_API_KEY || '';
  let lastError = null;

  if (openAiKey) {
    try {
      const result = await callOpenAiJury(openAiKey, mode, witnessLogs, chatHistory, aliveAis, candidates);
      if ((mode === 'DISCUSS' && result.replies.length > 0) || (mode === 'VOTE' && result.votes.length > 0)) {
        return jsonResponse({ ok: true, ...result });
      }
    } catch (err) {
      lastError = String(err?.message || 'openai_error');
    }
  }

  if (geminiKey) {
    try {
      const result = await callGeminiJury(geminiKey, mode, witnessLogs, chatHistory, aliveAis, candidates);
      if ((mode === 'DISCUSS' && result.replies.length > 0) || (mode === 'VOTE' && result.votes.length > 0)) {
        return jsonResponse({ ok: true, ...result });
      }
    } catch (err) {
      lastError = String(err?.message || 'gemini_error');
    }
  }

  const fallback = buildRuleFallback(mode, witnessLogs, chatHistory, aliveAis, candidates);
  return jsonResponse({ ok: true, ...fallback, ...(lastError ? { fallbackReason: lastError } : {}) });
}

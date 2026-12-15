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

async function callOpenAiJury(apiKey, mode, witnessLogs, chatHistory, aliveAis, candidates) {
  const model = 'gpt-4o-mini';
  const systemPrompt = [
    '너는 "역 튜링 테스트 마피아" 게임의 AI 시민 배심원단 시뮬레이터다.',
    '규칙:',
    '1. 모든 AI 시민은 반드시 짧은 15~25자 한국어 카드 조합 말투로만 말한다. (예: "나 아까 식당에 있었음.", "광장에서 🟢 초록 좀 수상함?", "🔴 빨강 얘기 거짓말 같음...")',
    '2. 절대 "경고:", "시스템:", "보고합니다" 같은 딱딱한 로봇 말투나 긴 문장을 쓰지 마라.',
    '3. 이름은 반드시 색깔 이름(🟢 초록, 🔴 빨강, 🔵 파랑, 🟣 보라)과 8개 방 이름(광장, 병원, 사무소, 도서관, 발전실, 식당, 뒷골목, 창고)만 사용한다.',
    '4. 추론 비중: 목격 로그와 발언의 알리바이 모순 70% + 감정 부호(!, ㅋㅋ)나 수상한 행동 30%.',
    '5. 반드시 유효한 JSON 객체만 출력한다.'
  ].join('\n');

  const userPayload = {
    mode,
    witnessLogs: witnessLogs.slice(-8),
    recentChat: chatHistory.slice(-10),
    aliveAis,
    candidates,
    requiredOutputFormat:
      mode === 'VOTE'
        ? { votes: [{ aiId: 'string', aiName: 'string', targetId: 'candidateId or SKIP', reason: '15자 이내 짧은 이유' }] }
        : { replies: [{ aiId: 'string', name: 'string', skin: 'string', text: '15~25자 짧은 카드 말투 1줄' }] }
  };

  const resp = await fetch('https://api.openai.com/v1/chat/completions', {
    method: 'POST',
    headers: {
      'content-type': 'application/json',
      authorization: `Bearer ${apiKey}`
    },
    body: JSON.stringify({
      model,
      temperature: 0.7,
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
  return {
    engine: model,
    replies: Array.isArray(parsed.replies) ? parsed.replies.slice(0, 2) : [],
    votes: Array.isArray(parsed.votes) ? parsed.votes : []
  };
}

async function callGeminiJury(apiKey, mode, witnessLogs, chatHistory, aliveAis, candidates) {
  const model = 'gemini-2.5-flash';
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent?key=${encodeURIComponent(apiKey)}`;

  const systemPrompt = [
    '너는 "역 튜링 테스트 마피아" 게임의 AI 시민 배심원단 시뮬레이터다.',
    '규칙:',
    '1. 모든 AI 시민은 반드시 짧은 15~25자 한국어 카드 조합 말투로만 말한다. (예: "나 아까 식당에 있었음.", "광장에서 🟢 초록 좀 수상함?", "🔴 빨강 얘기 거짓말 같음...")',
    '2. 절대 "경고:", "시스템:", "보고합니다" 같은 딱딱한 로봇 말투나 긴 문장을 쓰지 마라.',
    '3. 이름은 반드시 색깔 이름(🟢 초록, 🔴 빨강, 🔵 파랑, 🟣 보라)과 8개 방 이름(광장, 병원, 사무소, 도서관, 발전실, 식당, 뒷골목, 창고)만 사용한다.',
    '4. 추론 비중: 목격 로그와 발언의 알리바이 모순 70% + 감정 부호(!, ㅋㅋ)나 수상한 행동 30%.',
    '5. 반드시 유효한 JSON 객체만 출력한다.'
  ].join('\n');

  const userPayload = {
    mode,
    witnessLogs: witnessLogs.slice(-8),
    recentChat: chatHistory.slice(-10),
    aliveAis,
    candidates,
    requiredOutputFormat:
      mode === 'VOTE'
        ? { votes: [{ aiId: 'string', aiName: 'string', targetId: 'candidateId or SKIP', reason: '15자 이내 짧은 이유' }] }
        : { replies: [{ aiId: 'string', name: 'string', skin: 'string', text: '15~25자 짧은 카드 말투 1줄' }] }
  };

  const resp = await fetch(url, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: systemPrompt }] },
      contents: [{ role: 'user', parts: [{ text: JSON.stringify(userPayload) }] }],
      generationConfig: {
        temperature: 0.7,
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
  return {
    engine: model,
    replies: Array.isArray(parsed.replies) ? parsed.replies.slice(0, 2) : [],
    votes: Array.isArray(parsed.votes) ? parsed.votes : []
  };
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

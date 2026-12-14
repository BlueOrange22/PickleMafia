const MEM_ROOMS = (globalThis.__PICKLE_MAFIA_ROOMS__ ||= new Map());

export function corsHeaders(extra = {}) {
  return {
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type',
    ...extra
  };
}

export function jsonResponse(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: corsHeaders({ 'Content-Type': 'application/json; charset=utf-8' })
  });
}

function cacheKeyUrl(roomCode) {
  return `https://pickle-mafia-cache.internal/room/${encodeURIComponent(roomCode.toUpperCase())}`;
}

export async function getRoom(roomCode) {
  const key = String(roomCode || '').trim().toUpperCase();
  if (!key) return null;

  // Prefer Cloudflare edge shared cache first so all isolates in the edge PoP share latest state
  try {
    const cache = caches.default;
    const cached = await cache.match(cacheKeyUrl(key));
    if (cached) {
      const parsed = await cached.json();
      MEM_ROOMS.set(key, parsed);
      return parsed;
    }
  } catch {
    // Fallback to in-memory map
  }

  return MEM_ROOMS.get(key) || null;
}

export async function saveRoom(room) {
  const key = String(room.roomCode || '').trim().toUpperCase();
  room.roomCode = key;
  room.updatedAt = new Date().toISOString();
  MEM_ROOMS.set(key, room);

  try {
    const cache = caches.default;
    const resp = new Response(JSON.stringify(room), {
      headers: {
        'Content-Type': 'application/json; charset=utf-8',
        'Cache-Control': 'public, max-age=3600'
      }
    });
    await cache.put(cacheKeyUrl(key), resp);
  } catch {
    // Ignore cache write errors in local preview
  }
  return room;
}

export function randomCode(len = 4) {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let out = '';
  for (let i = 0; i < len; i++) {
    out += chars[Math.floor(Math.random() * chars.length)];
  }
  return out;
}

export function randomDigits(len = 6) {
  let out = '';
  for (let i = 0; i < len; i++) {
    out += String(Math.floor(Math.random() * 10));
  }
  return out;
}

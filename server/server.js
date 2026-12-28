// MawjaChat relay server  —  developer: khader abo salha
// Features: private rooms, presence (online/offline), unique usernames,
// offline queue (messages are held until the receiver connects, then removed).
const http = require('http');
const fs = require('fs');
const path = require('path');
const { WebSocketServer } = require('ws');

const PORT = process.env.PORT || 8080;
const DATA_DIR = process.env.DATA_DIR || __dirname;
const NAMES_FILE = path.join(DATA_DIR, 'names.json');
const MAX_PAYLOAD = 4 * 1024 * 1024;       // 4 MB per message
const MAX_QUEUE_PER_USER = 50;             // offline messages kept per receiver
const QUEUE_TTL_MS = 48 * 60 * 60 * 1000;  // 48 hours

// ---------- username registry (name -> device), persisted ----------
let names = {};                            // key(lowercase name) -> { device, display }
try { names = JSON.parse(fs.readFileSync(NAMES_FILE, 'utf8')); } catch (_) { names = {}; }

function saveNames() {
  try {
    const tmp = NAMES_FILE + '.tmp';
    fs.writeFileSync(tmp, JSON.stringify(names));
    fs.renameSync(tmp, NAMES_FILE);
  } catch (e) { console.error('could not save names:', e.message); }
}

// returns true if the name is now owned by this device
function registerName(name, device) {
  const key = name.toLowerCase();
  const owner = names[key];
  if (owner && owner.device !== device) return false;
  let changed = !owner;
  for (const k of Object.keys(names)) {    // a device owns only one name
    if (names[k].device === device && k !== key) { delete names[k]; changed = true; }
  }
  if (!owner) names[key] = { device, display: name };
  if (changed) saveNames();
  return true;
}

// ---------- rooms, presence, queue ----------
const rooms = new Map();                   // roomId -> Map(userKey -> ws)
const queues = new Map();                  // roomId|userKey -> [{ts, text}]

function send(ws, obj) {
  if (ws.readyState === ws.OPEN) ws.send(JSON.stringify(obj));
}

function broadcastPresence(roomId, exceptKey, user, online) {
  const room = rooms.get(roomId);
  if (!room) return;
  for (const [k, peer] of room) {
    if (k !== exceptKey) send(peer, { type: 'presence', user, online });
  }
}

function enqueue(roomId, userKey, text) {
  const qk = roomId + '|' + userKey;
  const q = queues.get(qk) || [];
  q.push({ ts: Date.now(), text });
  while (q.length > MAX_QUEUE_PER_USER) q.shift();
  queues.set(qk, q);
}

function flushQueue(roomId, userKey, ws) {
  const qk = roomId + '|' + userKey;
  const q = queues.get(qk);
  if (!q) return;
  queues.delete(qk);                       // delivered once, then deleted from the server
  const now = Date.now();
  for (const item of q) {
    if (now - item.ts < QUEUE_TTL_MS && ws.readyState === ws.OPEN) ws.send(item.text);
  }
}

setInterval(() => {                        // drop expired queued messages
  const now = Date.now();
  for (const [qk, q] of queues) {
    const fresh = q.filter(i => now - i.ts < QUEUE_TTL_MS);
    if (fresh.length) queues.set(qk, fresh); else queues.delete(qk);
  }
}, 10 * 60 * 1000).unref();

// ---------- HTTP + WebSocket ----------
const server = http.createServer((req, res) => {
  res.writeHead(200, { 'Content-Type': 'text/plain; charset=utf-8' });
  res.end(req.url === '/health' ? 'ok' : 'MawjaChat relay is running');
});

const wss = new WebSocketServer({ server, maxPayload: MAX_PAYLOAD });

wss.on('connection', (ws, req) => {
  const url = new URL(req.url, 'http://localhost');
  const roomId = (url.searchParams.get('room') || '').trim();
  const user = (url.searchParams.get('user') || '').trim();
  const device = (url.searchParams.get('device') || '').trim();

  if (!roomId || !user || !device || user.length > 40) {
    send(ws, { type: 'error', code: 'bad_request' });
    return ws.close(4000, 'bad_request');
  }
  if (!registerName(user, device)) {
    send(ws, { type: 'error', code: 'name_taken' });
    return ws.close(4001, 'name_taken');
  }

  const userKey = user.toLowerCase();
  let room = rooms.get(roomId);
  if (!room) { room = new Map(); rooms.set(roomId, room); }

  const old = room.get(userKey);           // same user reconnecting: replace old socket
  if (old && old !== ws) { old.replaced = true; old.close(4002, 'replaced'); }
  room.set(userKey, ws);
  ws.isAlive = true;
  ws.on('pong', () => { ws.isAlive = true; });

  const others = [];
  for (const [k, peer] of room) if (k !== userKey) others.push(peer.displayName);
  ws.displayName = user;
  send(ws, { type: 'welcome', online: others });
  flushQueue(roomId, userKey, ws);
  broadcastPresence(roomId, userKey, user, true);

  ws.on('message', (data) => {
    const text = data.toString();
    let pkt;
    try { pkt = JSON.parse(text); } catch (_) { return; }
    if (!pkt || pkt.type) return;          // clients only send wave packets
    if (pkt.roomId !== roomId) return;
    if (String(pkt.senderName || '').trim().toLowerCase() !== userKey) return; // no spoofing

    const targetKey = String(pkt.receiverName || '').trim().toLowerCase();
    if (!targetKey || targetKey === userKey) return;
    const target = room.get(targetKey);
    if (target && target.readyState === target.OPEN) target.send(text);
    else enqueue(roomId, targetKey, text); // receiver offline: hold until they connect
  });

  ws.on('close', () => {
    if (ws.replaced) return;
    const r = rooms.get(roomId);
    if (r && r.get(userKey) === ws) {
      r.delete(userKey);
      broadcastPresence(roomId, userKey, user, false);
      if (r.size === 0) rooms.delete(roomId);
    }
  });
  ws.on('error', () => {});
});

setInterval(() => {                        // detect dead connections
  for (const ws of wss.clients) {
    if (ws.isAlive === false) { ws.terminate(); continue; }
    ws.isAlive = false;
    try { ws.ping(); } catch (_) {}
  }
}, 30000).unref();

server.listen(PORT, () => console.log('MawjaChat relay listening on port ' + PORT));

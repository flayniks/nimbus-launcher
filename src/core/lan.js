'use strict';
// Nimbus LAN: play in a friend's singleplayer world over the internet, with their say-so.
//
//   host (in game)  Nimbus Core opens the world on a local port and tells the launcher
//                   through a small local HTTP "bridge". Friends see "Hosting".
//   friend          presses Join → a join request goes to the host through the friends
//                   service → Nimbus Core shows "NICK wants to join your world" → Y or N.
//   yes             the two launchers connect directly with WebRTC (the handshake travels
//                   through the friends service). The friend's launcher opens a local port and
//                   every TCP connection to it is carried over a data channel to the host's
//                   world. No port forwarding, no server. A Minecraft that's already open on
//                   the right version is told to go there by itself (they may have pressed Join
//                   in its own Nimbus menu); otherwise the launcher starts one.
const EventEmitter = require('events');
const http = require('http');
const net = require('net');
const crypto = require('crypto');

const ASK_TIMEOUT = 90_000;
const CONNECT_TIMEOUT = 30_000;
/** A game that hasn't asked for news for this long isn't listening. */
const LISTENING = 10_000;
/** How long a finished visit's address keeps working, for going straight back in. */
const LINGER = 120_000;
const OVER = ['failed', 'done', 'cancelled'];

/** Versions that speak the same protocol, so their games can meet. */
const TOGETHER = [
  ['1.7.2', '1.7.3', '1.7.4', '1.7.5'], ['1.7.6', '1.7.7', '1.7.8', '1.7.9', '1.7.10'],
  ['1.8', '1.8.1', '1.8.2', '1.8.3', '1.8.4', '1.8.5', '1.8.6', '1.8.7', '1.8.8', '1.8.9'],
  ['1.9.3', '1.9.4'], ['1.10', '1.10.1', '1.10.2'], ['1.11.1', '1.11.2'], ['1.16.4', '1.16.5'], ['1.18', '1.18.1'],
  ['1.19.1', '1.19.2'], ['1.20', '1.20.1'], ['1.20.3', '1.20.4'], ['1.20.5', '1.20.6'], ['1.21', '1.21.1'], ['1.21.2', '1.21.3'],
  ['1.21.7', '1.21.8'], ['1.21.9', '1.21.10'], ['26.1', '26.1.1', '26.1.2'],
];
const canMeet = (a, b) => Boolean(a) && (a === b || TOGETHER.some((g) => g.includes(a) && g.includes(b)));

class Lan extends EventEmitter {
  /**
   * @param {object} opts
   * @param {object} opts.launcher
   * @param {object} opts.friends the Friends client (relay + incoming messages)
   * @param {() => {send(msg: object): void}} opts.netWindow the hidden WebRTC window, made on demand
   */
  constructor({ launcher, friends, netWindow }) {
    super();
    this.launcher = launcher;
    this.friends = friends;
    this.netWindow = netWindow;
    this.hosting = null; // { port, world, mc, loader, game }
    this.news = new Map(); // instance id -> what its Nimbus Core has still to collect
    this.heard = new Map(); // instance id -> when it last did
    this.actions = {}; // more things the game can ask for (main.js adds them)
    this.requests = new Map(); // host: id -> { from, name, at, timer }
    this.approved = new Map(); // host: id -> { from, name }
    this.joining = null; // joiner: { id, to, name, status, address, error, game: the instance that asked or goes there }
    this.waiters = new Map(); // id:kind -> resolve
    this.sessions = new Map(); // sid -> { role, sockets: Map(cid -> socket), server }
    this.seq = 0;
    friends.on('message', (m) => this.onMessage(m).catch(() => {}));
    launcher.on('game-state', (e) => {
      if (e.running) return;
      this.news.delete(e.instanceId);
      this.heard.delete(e.instanceId);
      if (this.hosting && (this.hosting.game === e.instanceId || !launcher.running.size)) this.stopHosting();
      const j = this.joining;
      if (j && (j.game === e.instanceId || j.instanceId === e.instanceId) && ['ready', 'playing'].includes(j.status)) this.endJoin();
      if (!launcher.running.size) this.gameStatus = null;
    });
  }

  // ------------------------------------------------------------------ the bridge to Nimbus Core
  async startBridge() {
    const token = crypto.randomBytes(16).toString('hex');
    this.server = http.createServer((req, res) => this.bridgeRequest(req, res, token).catch((err) => {
      res.writeHead(500, { 'content-type': 'application/json' });
      res.end(JSON.stringify({ error: err.message }));
    }));
    await new Promise((resolve) => this.server.listen(0, '127.0.0.1', resolve));
    this.launcher.bridgeUrl = `http://127.0.0.1:${this.server.address().port}/${token}`;
    return this.launcher.bridgeUrl;
  }

  async bridgeRequest(req, res, token) {
    // each game's address says which game it is: /<token>~<instance>/<action>
    const url = new URL(req.url, 'http://bridge');
    const [, who = '', action] = url.pathname.split('/');
    const [t, game = null] = who.split('~').map(decodeURIComponent);
    const reply = (data, status = 200) => {
      res.writeHead(status, { 'content-type': 'application/json' });
      res.end(JSON.stringify(data));
    };
    if (t !== token) return reply({ error: 'no' }, 403);
    let body = {};
    if (req.method === 'POST') {
      const chunks = [];
      for await (const c of req) chunks.push(c);
      try { body = JSON.parse(Buffer.concat(chunks).toString() || '{}'); } catch { body = {}; }
    }
    if (action === 'host' && req.method === 'POST') {
      this.hosting = {
        port: Number(body.port) || 0,
        world: String(body.world || 'World').slice(0, 60),
        mc: String(body.mc || ''),
        loader: String(body.loader || ''),
        game,
      };
      this.friends.hot(20_000);
      this.changed();
      return reply({ ok: true });
    }
    if (action === 'clip' && req.method === 'POST') {
      // F8 in game: the launcher saves the last seconds it recorded (see clips.js)
      if (!this.onClip) return reply({ ok: false, error: 'Replay clips need a newer Nimbus Launcher.' });
      try {
        return reply({ ok: true, ...(await this.onClip(game)) });
      } catch (err) {
        return reply({ ok: false, error: err.message });
      }
    }
    if (action === 'unhost' && req.method === 'POST') {
      this.stopHosting();
      return reply({ ok: true });
    }
    if (action === 'status' && req.method === 'POST') {
      // where Nimbus Core says you are, for the Discord status
      const where = ['menu', 'singleplayer', 'multiplayer'].includes(body.where) ? body.where : 'menu';
      this.gameStatus = {
        where,
        server: typeof body.server === 'string' ? body.server.slice(0, 120) : null,
        world: typeof body.world === 'string' ? body.world.slice(0, 60) : null,
        lan: Boolean(body.lan),
      };
      // the hosted world is gone (left, or another world opened): friends shouldn't see it any more
      if (this.hosting && (this.hosting.game ?? game) === game && (where !== 'singleplayer' || !this.gameStatus.lan)) this.stopHosting();
      this.arrived(game, where, this.gameStatus.server);
      this.emit('game-status', this.gameStatus);
      return reply({ ok: true });
    }
    if (action === 'news') {
      // Nimbus Core asks every second or two, so what it's told here is done right away
      this.heard.set(game, Date.now());
      const events = this.news.get(game) || [];
      this.news.delete(game);
      return reply({ events, hosting: this.hosting?.game === game, joining: this.joinState(game) });
    }
    if (action === 'events') {
      // Nimbus Core up to 2.6
      const events = this.news.get(game) || [];
      this.news.delete(game);
      return reply({ events, hosting: Boolean(this.hosting) });
    }
    if (action === 'friends') {
      this.friends.hot(15_000);
      return reply(this.friendsFor(game));
    }
    if (action === 'join' && req.method === 'POST') {
      try {
        await this.join(String(body.uuid || ''), { game });
        return reply({ ok: true, joining: this.joinState(game) });
      } catch (err) {
        return reply({ ok: false, error: err.message });
      }
    }
    if (action === 'join-cancel' && req.method === 'POST') {
      await this.cancelJoin();
      return reply({ ok: true });
    }
    if (action === 'decide' && req.method === 'POST') {
      await this.decide(String(body.id || ''), Boolean(body.allow));
      return reply({ ok: true });
    }
    if (Object.hasOwn(this.actions, action || '')) {
      const answer = await this.actions[action]({ game, query: url.searchParams, body, req, res });
      return answer === undefined ? undefined : reply(answer);
    }
    return reply({ error: 'unknown' }, 404);
  }

  /** Something for one game's Nimbus Core to know. */
  tell(game, event) {
    const list = this.news.get(game) || [];
    list.push(event);
    this.news.set(game, list.slice(-50));
  }

  /** Where a join stands, as the game shows it. */
  joinState(game) {
    const j = this.joining;
    if (!j || j.left || ['done', 'cancelled'].includes(j.status)) return null;
    return { id: j.id, uuid: j.to, name: j.name, world: j.world || '', mc: j.mc || '', status: j.status, error: j.error || null, note: j.note || null, here: j.game === game };
  }

  /** The Nimbus LAN page in the game's own menu. */
  friendsFor(game) {
    const s = this.friends.snapshot();
    const mine = this.launcher.running.get(game)?.instance;
    const rank = (f) => (f.hosting ? 2 : 0) + (f.online ? 1 : 0);
    return {
      signedIn: Boolean(s.signedIn),
      error: s.error || null,
      friends: [...(s.friends || [])].sort((a, b) => rank(b) - rank(a) || a.name.localeCompare(b.name)).map((f) => ({
        uuid: f.uuid, name: f.name, online: Boolean(f.online), seen: f.seen || 0,
        playing: f.status === 'playing' && f.playing ? { mc: f.playing.mc || '', loader: f.playing.loader || '' } : null,
        hosting: f.hosting ? { mc: f.hosting.mc || '', loader: f.hosting.loader || '', world: f.hosting.world || '', fits: canMeet(mine?.mcVersion, f.hosting.mc) } : null,
      })),
      hosting: this.hosting?.game === game ? this.hosting.world : null,
      requests: this.hosting?.game === game ? [...this.requests.entries()].map(([id, r]) => ({ id, uuid: r.from, name: r.name })) : [],
      guests: this.hosting?.game === game ? [...this.approved.values()].map((a) => a.name) : [],
      joining: this.joinState(game),
    };
  }

  hostingInfo() {
    return this.hosting ? { mc: this.hosting.mc, loader: this.hosting.loader, world: this.hosting.world } : null;
  }

  stopHosting() {
    this.hosting = null;
    for (const r of this.requests.values()) clearTimeout(r.timer);
    this.requests.clear();
    this.approved.clear();
    for (const [sid, s] of this.sessions) if (s.role === 'host') this.closeSession(sid);
    this.friends.hot(20_000);
    this.changed();
  }

  state() {
    return {
      hosting: this.hostingInfo(),
      requests: [...this.requests.entries()].map(([id, r]) => ({ id, uuid: r.from, name: r.name, at: r.at })),
      guests: [...this.approved.values()].map((a) => a.name),
      joining: this.joining ? { ...this.joining } : null,
    };
  }

  changed() {
    this.emit('state', this.state());
  }

  // ------------------------------------------------------------------ messages from friends
  async onMessage(m) {
    const data = m.data || {};
    if (m.type === 'join-request') {
      if (!this.hosting) {
        await this.friends.relay(m.from, 'join-reply', { id: data.id, allow: false, reason: `${this.friends.state.me?.name || 'They'} is not hosting a world right now.` });
        return;
      }
      const id = String(data.id);
      const timer = setTimeout(() => this.decide(id, false, 'They did not answer in time.').catch(() => {}), ASK_TIMEOUT);
      this.requests.set(id, { from: m.from, name: m.name, at: Date.now(), timer });
      this.tell(this.hosting.game, { type: 'join-request', id, name: m.name, uuid: m.from });
      this.changed();
      this.emit('request', { id, name: m.name });
      return;
    }
    if (m.type === 'join-cancel') {
      const r = this.requests.get(String(data.id));
      if (r) {
        clearTimeout(r.timer);
        this.requests.delete(String(data.id));
        this.tell(this.hosting?.game, { type: 'join-cancel', id: String(data.id), name: m.name });
        this.changed();
      }
      return;
    }
    if (m.type === 'join-reply') {
      this.resolve(`${data.id}:reply`, data);
      return;
    }
    if (m.type === 'signal') {
      if (data.role === 'offer' && this.approved.has(String(data.id))) {
        await this.answerOffer(String(data.id), m.from, data.sdp);
      } else if (data.role === 'answer') {
        this.resolve(`${data.id}:answer`, data);
      }
    }
  }

  /** The host said yes or no (in game, or in the launcher). */
  async decide(id, allow, reason = null) {
    const r = this.requests.get(id);
    if (!r) return;
    clearTimeout(r.timer);
    this.requests.delete(id);
    if (allow && this.hosting) {
      this.approved.set(id, { from: r.from, name: r.name });
      this.tell(this.hosting.game, { type: 'joining', id, name: r.name });
    } else if (this.hosting) {
      this.tell(this.hosting.game, { type: 'decided', id, name: r.name });
    }
    await this.friends.relay(r.from, 'join-reply', {
      id, allow: Boolean(allow && this.hosting), reason: allow ? null : reason || `${this.friends.state.me?.name || 'The host'} said no.`,
      mc: this.hosting?.mc, loader: this.hosting?.loader, world: this.hosting?.world,
    });
    this.changed();
  }

  // ------------------------------------------------------------------ joining a friend
  /** @param {string|null} [opts.game] the running instance it was asked from */
  async join(uuid, { game = null } = {}) {
    const last = this.joining;
    if (last && !OVER.includes(last.status)) {
      // back from an earlier visit: that one is over
      if (['ready', 'playing'].includes(last.status) && !this.sessions.get(last.id)?.sockets.size) this.endJoin();
      else throw new Error(last.status === 'playing' ? `You're still in ${last.name}'s world.` : `Already joining ${last.name}.`);
    }
    const friend = (this.friends.state.friends || []).find((f) => f.uuid === uuid);
    if (!friend) throw new Error('That friend is not in your list.');
    if (!friend.hosting) throw new Error(`${friend.name} is not hosting a world right now.`);
    const id = crypto.randomBytes(8).toString('hex');
    this.joining = { id, to: uuid, name: friend.name, world: friend.hosting.world, mc: friend.hosting.mc, status: 'asking', game };
    this.changed();
    this.run(id, friend).catch((err) => {
      if (this.joining?.id !== id || OVER.includes(this.joining.status)) return; // cancelled meanwhile
      this.joining = { ...this.joining, status: 'failed', error: err.message };
      this.closeSession(id);
      this.changed();
    });
    return this.state();
  }

  /** The visit is over. */
  endJoin() {
    const j = this.joining;
    if (!j || OVER.includes(j.status)) return;
    this.closeSession(j.id);
    this.joining = { ...j, status: 'done' };
    this.changed();
  }

  /** What a game says about where it is, for the one that was sent to a friend's world. */
  arrived(game, where, server) {
    const j = this.joining;
    if (!j || j.game !== game || !j.address) return;
    if (j.status === 'ready' && where === 'multiplayer' && server === j.address) {
      this.joining = { ...j, status: 'playing', note: null };
      this.changed();
    }
    // out again: the way back stays open for a bit, but the next friend can be asked
    if (j.status === 'playing') j.left = where !== 'multiplayer' || server !== j.address;
  }

  /** The way to the friend's world closes when nothing has used it for a while. */
  idle(sid, ms) {
    const s = this.sessions.get(sid);
    if (!s || s.role !== 'join') return;
    clearTimeout(s.idleTimer);
    s.idleTimer = setTimeout(() => {
      if (!s.sockets.size && this.joining?.id === sid && ['ready', 'playing'].includes(this.joining.status)) this.endJoin();
    }, ms);
    s.idleTimer.unref?.();
  }

  async cancelJoin() {
    const j = this.joining;
    if (!j || OVER.includes(j.status)) return this.state();
    if (j.status === 'asking') await this.friends.relay(j.to, 'join-cancel', { id: j.id }).catch(() => {});
    this.closeSession(j.id);
    this.resolve(`${j.id}:reply`, { allow: false, reason: 'cancelled' });
    this.joining = { ...j, status: 'cancelled' };
    this.changed();
    return this.state();
  }

  async run(id, friend) {
    const step = (patch) => {
      if (this.joining?.id !== id || OVER.includes(this.joining.status)) throw new Error('cancelled');
      this.joining = { ...this.joining, ...patch };
      this.changed();
    };
    await this.friends.relay(friend.uuid, 'join-request', { id });
    const reply = await this.wait(`${id}:reply`, ASK_TIMEOUT + 10_000, `${friend.name} did not answer.`);
    if (!reply.allow) throw new Error(reply.reason === 'cancelled' ? 'cancelled' : reply.reason || `${friend.name} said no.`);
    step({ status: 'connecting', mc: reply.mc || friend.hosting.mc, loader: reply.loader || friend.hosting.loader });

    // WebRTC: offer → (friends service) → answer
    const session = { role: 'join', to: friend.uuid, sockets: new Map(), server: null, paused: new Set() };
    this.sessions.set(id, session);
    const connected = new Promise((resolve, reject) => { session.onState = (s) => (s === 'connected' ? resolve() : s === 'failed' ? reject(new Error(`Could not reach ${friend.name}'s computer. One of your networks blocks direct connections.`)) : null); });
    const local = new Promise((resolve) => { session.onLocalSdp = resolve; });
    this.cmd({ type: 'offer', sid: id });
    const offer = await local;
    await this.friends.relay(friend.uuid, 'signal', { id, role: 'offer', sdp: offer });
    const answer = await this.wait(`${id}:answer`, CONNECT_TIMEOUT, `${friend.name}'s launcher did not answer.`);
    this.cmd({ type: 'remote-sdp', sid: id, sdp: answer.sdp });
    await Promise.race([connected, new Promise((_, rej) => setTimeout(() => rej(new Error(`Could not reach ${friend.name}'s computer.`)), CONNECT_TIMEOUT).unref?.())]);

    // a local address Minecraft can connect to; each connection rides its own data channel
    session.server = net.createServer((socket) => this.carry(id, socket));
    await new Promise((resolve) => session.server.listen(0, '127.0.0.1', resolve));
    const address = `127.0.0.1:${session.server.address().port}`;
    step({ status: 'starting', address });

    // a Minecraft that's open on the right version goes there by itself
    const byHand = `Minecraft is already open: Multiplayer → Direct Connection → ${address}`;
    const game = this.pickGame(this.joining.mc, this.joining.game);
    if (game !== null) {
      step({ status: 'ready', game });
      this.idle(id, LINGER);
      const event = { type: 'connect', id, address, name: friend.name, world: this.joining.world || '' };
      this.tell(game, event);
      setTimeout(() => {
        // it stopped listening just now: say how to get there by hand
        if (this.joining?.id === id && this.joining.status === 'ready' && this.news.get(game)?.includes(event)) step({ note: byHand });
      }, LISTENING).unref?.();
      return;
    }

    // start the matching Minecraft pointed at that address
    if (process.env.NIMBUS_LAN_NO_LAUNCH === '1') {
      step({ status: 'ready', note: `Connect to ${address}` });
      return;
    }
    const inst = await this.pickInstance(this.joining.mc, this.joining.loader);
    if (this.launcher.running.has(inst.id)) {
      step({ status: 'ready', note: byHand });
      this.idle(id, LINGER * 5);
      return;
    }
    step({ status: 'starting', instanceId: inst.id, instanceName: inst.name, mc: inst.mcVersion });
    await this.launcher.launch(inst.id, { joinServer: address });
    step({ status: 'playing' });
  }

  /** The running instance to send to a world on `mc`: the one it was asked from, or any other that fits and listens. */
  pickGame(mc, asked) {
    const fits = ([id, run]) => canMeet(run.instance?.mcVersion, mc) && Date.now() - (this.heard.get(id) || 0) < LISTENING;
    const all = [...this.launcher.running].filter(fits).map(([id]) => id);
    return all.includes(asked) ? asked : all[0] ?? null;
  }

  /** An instance on the host's Minecraft version (same loader if we have one), made if missing. */
  async pickInstance(mc, loader) {
    const all = await this.launcher.instances.list();
    const exact = all.filter((i) => i.mcVersion === mc);
    const same = exact.length ? exact : all.filter((i) => canMeet(i.mcVersion, mc));
    const pick = same.find((i) => i.loader === loader) || same.find((i) => i.loader === 'fabric' || i.loader === 'quilt') || same[0];
    if (pick) return pick;
    return this.launcher.instances.create({ name: `Nimbus LAN ${mc}`, mcVersion: mc, loader: loader === 'fabric' || loader === 'quilt' ? loader : 'vanilla' });
  }

  // ------------------------------------------------------------------ hosting: the other end
  async answerOffer(id, from, sdp) {
    if (!this.hosting) return;
    const session = { role: 'host', to: from, sockets: new Map(), paused: new Set() };
    this.sessions.set(id, session);
    const local = new Promise((resolve) => { session.onLocalSdp = resolve; });
    this.cmd({ type: 'answer', sid: id, sdp });
    const answer = await local;
    await this.friends.relay(from, 'signal', { id, role: 'answer', sdp: answer });
  }

  // ------------------------------------------------------------------ bytes both ways
  carry(sid, socket) {
    const session = this.sessions.get(sid);
    if (!session) return socket.destroy();
    const cid = `tcp:${++this.seq}`;
    session.sockets.set(cid, socket);
    socket.pause(); // until the channel is open
    this.cmd({ type: 'open-channel', sid, cid });
    this.pipeSocket(sid, cid, socket);
  }

  pipeSocket(sid, cid, socket) {
    socket.on('data', (data) => this.cmd({ type: 'send', sid, cid, data: new Uint8Array(data) }));
    socket.on('close', () => {
      const s = this.sessions.get(sid);
      s?.sockets.delete(cid);
      if (s && !s.sockets.size) this.idle(sid, LINGER);
      this.cmd({ type: 'close-channel', sid, cid });
    });
    socket.on('error', () => socket.destroy());
  }

  /** Events from the WebRTC window. */
  netEvent(msg) {
    const session = this.sessions.get(msg.sid);
    if (!session) return;
    switch (msg.type) {
      case 'local-sdp': session.onLocalSdp?.(msg.sdp); break;
      case 'state':
        session.onState?.(msg.state);
        if (['failed', 'closed'].includes(msg.state) && session.role === 'host') {
          // that friend has left
          this.approved.delete(msg.sid);
          this.closeSession(msg.sid);
          this.changed();
          break;
        }
        if (['failed', 'closed'].includes(msg.state) && session.role === 'join' && this.joining?.id === msg.sid && ['ready', 'playing', 'starting'].includes(this.joining.status)) {
          this.joining = { ...this.joining, status: 'failed', error: 'The connection to your friend dropped.' };
          this.changed();
        }
        break;
      case 'channel': {
        // the joiner opened a channel: connect it to the world
        if (session.role !== 'host' || !msg.cid.startsWith('tcp:') || !this.hosting) return;
        const socket = net.connect(this.hosting.port, '127.0.0.1');
        session.sockets.set(msg.cid, socket);
        this.pipeSocket(msg.sid, msg.cid, socket);
        break;
      }
      case 'channel-open': session.sockets.get(msg.cid)?.resume(); break;
      case 'data': session.sockets.get(msg.cid)?.write(Buffer.from(msg.data)); break;
      case 'pause': session.sockets.get(msg.cid)?.pause(); break;
      case 'resume': session.sockets.get(msg.cid)?.resume(); break;
      case 'channel-closed': session.sockets.get(msg.cid)?.end(); break;
      default:
    }
  }

  cmd(msg) {
    this.netWindow().send(msg);
  }

  closeSession(sid) {
    const s = this.sessions.get(sid);
    if (!s) return;
    clearTimeout(s.idleTimer);
    for (const sock of s.sockets.values()) sock.destroy();
    s.server?.close();
    this.sessions.delete(sid);
    try { this.cmd({ type: 'close', sid }); } catch { /* window gone */ }
  }

  wait(key, ms, message) {
    return new Promise((resolve, reject) => {
      const t = setTimeout(() => { this.waiters.delete(key); reject(new Error(message)); }, ms);
      this.waiters.set(key, (v) => { clearTimeout(t); resolve(v); });
    });
  }

  resolve(key, value) {
    const fn = this.waiters.get(key);
    if (fn) {
      this.waiters.delete(key);
      fn(value);
    }
  }
}

module.exports = { Lan, canMeet };

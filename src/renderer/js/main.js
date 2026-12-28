import { h, icon, clear, fail, info, toast, fmtBytes, liveProgress, taskProgress, closeModals } from './ui.js';
import { api, store } from './store.js';
import { go, registerPages, applyLook } from './router.js';
import * as home from './pages/home.js';
import * as browse from './pages/browse.js';
import * as boost from './pages/boost.js';
import * as accounts from './pages/accounts.js';
import * as settings from './pages/settings.js';
import * as instance from './pages/instance.js';
import * as skins from './pages/skins.js';
import * as friendsPage from './pages/friends.js';
import * as cosmeticsPage from './pages/cosmetics.js';
import * as serversPage from './pages/servers.js';
import * as galleryPage from './pages/gallery.js';
import * as adminPage from './pages/admin.js';
import { head as skinHead } from './skinart.js';
import { presencePill } from './look.js';
import { showDoctor } from './doctor.js';

registerPages({ home, browse, boost, accounts, settings, instance, skins, friends: friendsPage, cosmetics: cosmeticsPage, servers: serversPage, gallery: galleryPage, admin: adminPage });

const NAV = [
  { group: 'Play' },
  { page: 'home', icon: 'home', label: 'Home' },
  { page: 'browse', icon: 'compass', label: 'Browse' },
  { page: 'servers', icon: 'server', label: 'Servers' },
  { page: 'boost', icon: 'zap', label: 'FPS Boost' },
  { group: 'You' },
  { page: 'skins', icon: 'shirt', label: 'Skins & capes' },
  { page: 'cosmetics', icon: 'sparkles', label: 'Cosmetics' },
  { page: 'friends', icon: 'users', label: 'Friends' },
  { page: 'gallery', icon: 'image', label: 'Gallery' },
  { group: 'Nimbus' },
  { page: 'settings', icon: 'settings', label: 'Settings' },
  { page: 'admin', icon: 'lock', label: 'Admin', admin: true },
];

// ---------------------------------------------------------------- task dock

function renderTaskPill() {
  const pill = document.querySelector('.task-pill');
  const active = [...store.tasks.values()].filter((t) => t.state === 'running');
  pill.classList.toggle('show', store.tasks.size > 0);
  const ring = pill.querySelector('.ring circle.v');
  const label = pill.querySelector('.lbl');
  if (!active.length) {
    clearTimeout(pillSpin.timer);
    Object.assign(pillSpin, { timer: null, on: false, seen: false });
    ring.parentElement.style.animation = '';
    const failed = [...store.tasks.values()].some((t) => t.state === 'error');
    label.textContent = failed ? 'A task failed' : 'All done';
    ring.style.strokeDashoffset = failed ? 44 : 0;
    return;
  }
  const t = active[active.length - 1];
  const p = taskProgress(t);
  const text = active.length > 1 ? `${active.length} tasks running` : t.label;
  if (label.textContent !== text) label.textContent = text;
  // like the bars: only start spinning if the number stays away for a moment
  if (p == null) {
    if (!pillSpin.timer && !pillSpin.on) {
      pillSpin.timer = setTimeout(() => {
        pillSpin.timer = null;
        pillSpin.on = true;
        ring.style.strokeDashoffset = 33;
        ring.parentElement.style.animation = 'spin 1s linear infinite';
      }, pillSpin.seen ? 450 : 0);
    }
    return;
  }
  clearTimeout(pillSpin.timer);
  pillSpin.timer = null;
  pillSpin.on = false;
  pillSpin.seen = true;
  ring.style.strokeDashoffset = 44 - 44 * p;
  ring.parentElement.style.animation = '';
}
const pillSpin = { timer: null, on: false, seen: false };

function openDock() {
  if (document.querySelector('.dock')) { document.querySelector('.dock').remove(); return; }
  const dock = h('div.dock');
  // one row per task, kept and updated in place so the bars run smoothly
  const rows = new Map();
  const none = h('div.none', 'Nothing running right now.');
  const draw = () => {
    for (const [id, row] of rows) {
      if (store.tasks.has(id)) continue;
      row.live.dispose();
      row.el.remove();
      rows.delete(id);
    }
    if (!store.tasks.size) { if (!none.isConnected) dock.appendChild(none); return; }
    none.remove();
    for (const t of store.tasks.values()) {
      let row = rows.get(t.id);
      if (!row) {
        const live = liveProgress();
        const el = h('div.task', h('div.row', h('b', t.label), live.detail), h('div.muted', { style: { fontSize: '12px', marginBottom: '7px' } }, live.stage), live.bar);
        row = { el, live };
        rows.set(t.id, row);
        dock.appendChild(el);
      }
      const detail = t.state === 'error' ? t.error
        : t.state === 'done' ? 'Done'
          : t.checking ? ''
            : t.totalBytes ? `${fmtBytes(t.bytes)} / ${fmtBytes(t.totalBytes)}`
              : t.total ? `${t.done} / ${t.total}` : '';
      row.el.classList.toggle('error', t.state === 'error');
      row.live.update(t.stage, taskProgress(t), detail);
      row.live.bar.firstChild.classList.toggle('striped', t.state === 'running');
    }
  };
  draw();
  const off = store.on('tasks', draw);
  document.body.appendChild(dock);
  const away = (e) => {
    if (dock.contains(e.target) || e.target.closest('.task-pill')) return;
    dock.remove();
    off();
    rows.forEach((r) => r.live.dispose());
    document.removeEventListener('mousedown', away);
  };
  setTimeout(() => document.addEventListener('mousedown', away));
}

// ---------------------------------------------------------------- updates

export async function installUpdate() {
  if (store.update.state !== 'ready') return;
  try {
    await api.updates.install();
  } catch (err) {
    fail('Update will install later', err);
  }
}

// A downloaded update restarts the launcher by itself, after a short countdown, as soon as
// nothing would be interrupted: no game running and no downloads going.
const autoUpdate = { announced: null, closeAnnounce: null, later: false, countdown: null, waitingShown: false };

function busyWith() {
  if (store.running.size > 0) return 'game';
  if ([...store.tasks.values()].some((t) => t.state === 'running')) return 'tasks';
  return null;
}

function maybeRestartForUpdate() {
  const u = store.update;
  if (u.state !== 'ready' || autoUpdate.later || autoUpdate.countdown) return;
  const busy = busyWith();
  if (busy) {
    if (!autoUpdate.waitingShown) {
      autoUpdate.waitingShown = true;
      toast('info', `Nimbus ${u.version} is ready`, busy === 'game'
        ? 'It installs as soon as you close Minecraft.'
        : 'It installs as soon as your downloads finish.', { timeout: 7000 });
    }
    return;
  }
  let left = 5;
  const text = h('span', `Restarting to update in ${left}s…`);
  const tick = setInterval(() => {
    left -= 1;
    if (busyWith()) { stop(); maybeRestartForUpdate(); return; }
    if (left <= 0) { stop(); installUpdate(); return; }
    text.textContent = `Restarting to update in ${left}s…`;
  }, 1000);
  const close = toast('info', `Updating to Nimbus ${u.version}`, text, {
    timeout: 0,
    actions: [
      { label: 'Restart now', run: () => { stop(); installUpdate(); } },
      { label: 'Later', run: () => { stop(); autoUpdate.later = true; toast('info', 'Update saved for later', 'It installs next time you close Nimbus, or from Settings.'); } },
    ],
  });
  function stop() {
    clearInterval(tick);
    autoUpdate.countdown = null;
    close();
  }
  autoUpdate.countdown = { stop };
}

function onUpdateState(u) {
  renderUpdatePill();
  if (u.state === 'downloading' && u.version && autoUpdate.announced !== u.version) {
    autoUpdate.announced = u.version;
    autoUpdate.closeAnnounce = toast('info', `Nimbus ${u.version} is out`, 'Downloading it now — the launcher restarts into it when it is done.', { timeout: 6000 });
  }
  if (u.state === 'ready') {
    autoUpdate.closeAnnounce?.();
    autoUpdate.closeAnnounce = null;
    maybeRestartForUpdate();
  }
}

/** Says so once after the launcher restarts into a new version. */
function announceNewVersion() {
  try {
    const now = store.update.current;
    const before = localStorage.getItem('nimbus.lastVersion');
    if (now && before && before !== now) toast('ok', `Updated to Nimbus ${now}`, 'You are on the newest version.', { timeout: 6000 });
    if (now) localStorage.setItem('nimbus.lastVersion', now);
  } catch { /* storage unavailable */ }
}

function renderUpdatePill() {
  const el = document.querySelector('.update-pill');
  const u = store.update;
  const show = u.state === 'ready' || u.state === 'downloading';
  el.classList.toggle('show', show);
  el.classList.toggle('ready', u.state === 'ready');
  el.replaceChildren(icon(u.state === 'ready' ? 'refresh' : 'download'),
    u.state === 'ready' ? `Update ${u.version} ready · Restart` : `Downloading update ${Math.round(u.percent || 0)}%`);
  el.title = u.state === 'ready' ? 'Restart Nimbus to finish updating' : 'A new version is downloading in the background';
}

// ---------------------------------------------------------------- shell

function renderAccountChip() {
  const chip = document.querySelector('.account-chip');
  const acc = store.activeAccount();
  clear(chip);
  const pic = h('div.pic');
  if (acc) {
    const img = h('img', { src: `https://mc-heads.net/avatar/${acc.uuid}/64`, alt: '' });
    img.onerror = () => img.replaceWith(h('div.ph', icon('user')));
    // draw the head from the real skin when we have it; the avatar service can lag behind a change
    if (acc.skin) api.skins.texture(acc.skin).then((t) => skinHead(t, 64)).then((src) => { img.src = src; }).catch(() => {});
    pic.append(img, h(`i.dot${acc.needsLogin ? '.off' : ''}`));
    chip.append(pic, h('div.who', h('b', acc.name), h('span', acc.needsLogin ? 'Sign in again' : 'Switch account')));
    chip.title = acc.name;
  } else {
    pic.append(h('div.ph', icon('user')), h('i.dot.off'));
    chip.append(pic, h('div.who', h('b', 'Sign in'), h('span', 'With Microsoft')));
    chip.title = 'Sign in';
  }
}

function buildShell() {
  const app = document.getElementById('app');
  if (api.platform === 'darwin') document.body.classList.add('mac');

  const ringSvg = '<svg class="ring" viewBox="0 0 18 18"><circle cx="9" cy="9" r="7" fill="none" stroke="rgba(255,255,255,.15)" stroke-width="2.4"/><circle class="v" cx="9" cy="9" r="7" fill="none" stroke="url(#g-accent)" stroke-width="2.4" stroke-linecap="round" stroke-dasharray="44" stroke-dashoffset="44" transform="rotate(-90 9 9)" style="transition:stroke-dashoffset .3s"/></svg>';
  const presence = presencePill();
  store.presence = presence;
  const pill = h('button.task-pill.no-drag', { onclick: openDock, title: 'Downloads and tasks' });
  pill.innerHTML = ringSvg;
  pill.appendChild(h('span.lbl', ''));

  app.append(
    h('header.titlebar',
      h('div.brand', h('img.mark', { src: 'img/logo.svg', alt: '', draggable: false }), 'Nimbus', h('small', 'Launcher')),
      h('div.center', presence),
      h('div.spacer'),
      h('button.update-pill.no-drag', { onclick: installUpdate }),
      pill,
      h('div.winbtns',
        h('button', { icon: 'min', title: 'Minimize', onclick: () => api.app.minimize() }),
        h('button', { icon: 'max', title: 'Maximize', onclick: () => api.app.maximize() }),
        h('button.close', { icon: 'x', title: 'Close', onclick: () => api.app.close() }))),
    h('nav.sidebar',
      h('i.nav-pill'),
      NAV.map((n) => (n.group ? h('div.nav-group', n.group) : h('button.nav-item', { dataset: { page: n.page }, hidden: Boolean(n.admin), onclick: () => go(n.page) }, icon(n.icon), h('span.tip', n.label)))),
      h('div.grow'),
      h('button.account-chip', { onclick: () => go('accounts') })),
    h('main#view'),
  );
  // one shared gradient for every SVG that wants the accent (gauge, rings)
  const defs = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  defs.setAttribute('width', '0');
  defs.setAttribute('height', '0');
  defs.style.position = 'absolute';
  defs.innerHTML = '<defs><linearGradient id="g-accent" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="var(--a1)"/><stop offset="1" stop-color="var(--a2)"/></linearGradient></defs>';
  document.body.appendChild(defs);
}

/** Covers the whole window (all but the title bar, so it can still be closed) while banned. */
let banScreen = null;
let banShown = '';
function drawBan() {
  const b = store.friends?.banned || null;
  const key = b ? JSON.stringify(b) : '';
  if (key === banShown) return;
  banShown = key;
  banScreen?.remove();
  banScreen = null;
  if (!b) return;
  closeModals();
  const again = h('button.btn', { icon: 'refresh' }, 'Check again');
  again.onclick = async () => {
    again.disabled = true;
    try {
      const still = await api.friends.checkBan();
      if (still) info('Still banned', still.until ? `Until ${new Date(still.until).toLocaleString()}.` : null);
    } catch (err) { fail('Could not check', err); } finally { again.disabled = false; }
  };
  banScreen = h('div.ban-screen',
    h('div.ban-card',
      h('span.ban-icon', icon('lock')),
      h('h2', 'You\'re banned from Nimbus'),
      h('p', b.reason ? `Reason: ${b.reason}` : 'A Nimbus admin banned this account.'),
      h('p.muted', b.until ? `It ends ${new Date(b.until).toLocaleString()}.` : 'It doesn\'t end by itself.'),
      h('div.ban-acts', again, h('button.btn.ghost', { onclick: () => api.app.close() }, 'Close Nimbus'))));
  document.body.appendChild(banScreen);
}

async function boot() {
  buildShell();
  store.settings = await api.settings.get();
  applyLook(store.settings);
  await Promise.all([store.refreshInstances(), store.refreshAccounts()]);
  renderAccountChip();
  store.on('accounts', renderAccountChip);
  store.on('skin-changed', () => store.refreshAccounts().catch(() => {}));
  // a file dropped outside a drop zone must not make the window navigate to it
  document.addEventListener('dragover', (e) => e.preventDefault());
  document.addEventListener('drop', (e) => e.preventDefault());
  store.on('tasks', renderTaskPill);
  store.update = await api.updates.state().catch(() => ({ state: 'idle' }));
  renderUpdatePill();
  announceNewVersion();
  store.on('update', onUpdateState);
  // friends: a badge on the sidebar, and a toast for messages you're not looking at
  const friendsBadge = () => {
    const item = document.querySelector('.nav-item[data-page="friends"]');
    if (!item) return;
    const s = store.friends || {};
    const n = Object.values(s.unread || {}).reduce((a, b) => a + b, 0) + (s.requests?.length || 0);
    let b = item.querySelector('.nav-badge');
    if (!n) { b?.remove(); return; }
    if (!b) item.appendChild(b = h('span.nav-badge'));
    b.textContent = n > 9 ? '9+' : String(n);
  };
  store.on('friends', friendsBadge);
  friendsBadge();
  // admins get the Admin page; a banned launcher gets nothing but the ban screen
  const adminNav = () => {
    const item = document.querySelector('.nav-item[data-page="admin"]');
    if (item) item.hidden = !store.friends?.me?.admin;
  };
  store.on('friends', adminNav);
  adminNav();
  store.on('friends', drawBan);
  drawBan();
  // Nimbus LAN: someone wants into your world, or your join changed state
  let lastAsk = '';
  store.on('lan', (l) => {
    const r = l.requests?.[l.requests.length - 1];
    if (r && r.id !== lastAsk) {
      lastAsk = r.id;
      toast('info', `${r.name} wants to join your world`, 'Press Y in game, or answer here.', { timeout: 20000, actions: [{ label: 'Let them in', run: () => api.lan.decide(r.id, true) }, { label: 'No', run: () => api.lan.decide(r.id, false) }] });
    }
    const j = l.joining;
    if (j?.status === 'failed' && j.id !== lastAsk) { lastAsk = j.id; toast('err', `Couldn't join ${j.name}`, j.error); }
  });
  store.on('friend-message', (m) => {
    const onFriends = document.querySelector('.nav-item.active')?.dataset.page === 'friends';
    if (m.type === 'chat' && !onFriends) {
      const text = m.image ? `📷 ${m.text || 'Sent you a screenshot'}` : m.text;
      toast('info', m.name, text.length > 90 ? `${text.slice(0, 90)}…` : text, { actions: [{ label: m.image ? 'Look' : 'Reply', run: () => go('friends', { uuid: m.from }) }] });
    }
    if (m.type === 'friend-request') toast('info', `${m.name} wants to be friends`, 'Open Friends to accept.', { actions: [{ label: 'Open', run: () => go('friends') }] });
    if (m.type === 'friend-added') toast('ok', `You and ${m.name} are friends now`, null);
  });
  // Nimbus coins paid out: tasks, achievements, the daily log-in
  api.on('cosmetics:coins', (events) => {
    const total = events.reduce((a, e) => a + (e.coins || 0), 0);
    if (!total) return;
    const names = events.map((e) => e.title).filter(Boolean);
    const achievement = events.find((e) => e.type === 'achievement');
    toast('ok', `+${total.toLocaleString('en-US')} Nimbus coins`, achievement ? `Achievement: ${achievement.title}${names.length > 1 ? ` · ${names.filter((n) => n !== achievement.title).join(' · ')}` : ''}` : names.join(' · '),
      { timeout: 7000, actions: [{ label: 'Spend them', run: () => go('cosmetics') }] });
  });
  // a finished game or download may be all a ready update was waiting for
  store.on('game-state', () => setTimeout(maybeRestartForUpdate, 1500));
  store.on('tasks', () => { if (!busyWith()) maybeRestartForUpdate(); });
  if (store.update.state === 'ready') maybeRestartForUpdate();
  for (const t of await api.tasks.list()) store.tasks.set(t.id, t);
  renderTaskPill();

  store.on('task', (t) => {
    if (t.state === 'error' && !t.label.startsWith('Launching')) fail(`${t.label} failed`, t.error);
  });
  store.on('game-state', (e) => {
    if (e.running || e.killed || e.code === 0 || e.code == null) return;
    const inst = store.instances.find((i) => i.id === e.instanceId);
    // the crash doctor had a look: show what it found
    if (e.doctor && inst) {
      showDoctor(inst, e.doctor, { crashFile: e.crash });
      return;
    }
    toast('err', `${inst?.name || 'Minecraft'} crashed`, `Exit code ${e.code}. The console tab has the log.`, {
      timeout: 0,
      actions: [
        ...(e.crash ? [{ label: 'Crash report', run: () => api.game.openCrash(e.crash) }] : []),
        { label: 'Open console', run: () => go('instance', { id: e.instanceId, tab: 'console' }) },
      ],
    });
  });
  // F8 in game saved a replay clip
  api.on('gallery:changed', () => store.reloadGallery?.()); // deleted from inside the game
  api.on('clip:saved', (e) => {
    store.reloadGallery?.();
    toast('ok', 'Clip saved', `${e.seconds} seconds${e.sound ? ' with sound' : ''}. It's in Gallery → Clips.`, { timeout: 6000, actions: [{ label: 'Watch', run: () => go('gallery', { tab: 'clips' }) }] });
  });
  // mod loading failed and the game is showing its error window: the doctor's take, right away
  api.on('game:doctor', (e) => {
    const inst = store.instances.find((i) => i.id === e.instanceId);
    if (inst && e.doctor) showDoctor(inst, e.doctor);
  });
  document.addEventListener('keydown', (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'k') { e.preventDefault(); go('browse', { focus: true }); }
  });
  document.addEventListener('error', (e) => {
    if (e.target instanceof HTMLImageElement) e.target.classList.add('broken');
  }, true);
  // external links anywhere in the app open in the browser
  document.addEventListener('click', (e) => {
    const a = e.target.closest('a[href]');
    if (!a) return;
    e.preventDefault();
    const href = a.getAttribute('href');
    if (/^https:\/\//.test(href)) api.app.external(href);
  });
  go('home');
}

boot().catch((err) => {
  console.error(err);
  document.body.appendChild(h('div.empty', h('b', 'Nimbus could not start'), err.message));
});

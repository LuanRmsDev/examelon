// Examelon admin dashboard. No framework and no build step. Everything the server sends is put on the page with
// textContent (never innerHTML), so a transcript or file name can never run as code.
import { listeningViews } from './listening.js';
import { speakingViews } from './speaking.js';
import { usersViews } from './users.js';
import { limitsViews } from './limits.js';
import { exercisesViews } from './exercises.js';

const API = '/admin/api';
const app = document.getElementById('app');

function h(tag, props, ...kids) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (v === null || v === undefined || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'text') el.textContent = v;
    else if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else if (['value', 'checked', 'disabled', 'multiple', 'required', 'hidden'].includes(k)) el[k] = v;
    else el.setAttribute(k, v === true ? '' : v);
  }
  for (const kid of kids.flat(Infinity)) {
    if (kid === null || kid === undefined || kid === false) continue;
    el.append(kid.nodeType ? kid : document.createTextNode(String(kid)));
  }
  return el;
}

const fmtDate = (iso) => (iso ? new Date(iso).toLocaleString() : '—');
const fmtSeconds = (ms) => (ms == null ? '—' : (ms / 1000).toFixed(1) + ' s');
const fmtBytes = (n) => (n == null ? '—' : n < 1024 * 1024 ? (n / 1024).toFixed(0) + ' KB' : (n / 1024 / 1024).toFixed(1) + ' MB');
const cap = (s) => s.charAt(0).toUpperCase() + s.slice(1);

let toastTimer;
function toast(message, bad = false) {
  document.querySelector('.toast')?.remove();
  const t = h('div', { class: 'toast' + (bad ? ' bad' : ''), role: 'status', text: message });
  document.body.append(t);
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.remove(), bad ? 6000 : 3500);
}

class ApiError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

async function raw(path, opts = {}) {
  const headers = { 'X-Examelon-Admin': '1', ...(opts.headers || {}) };
  let body;
  if (opts.json !== undefined) { headers['Content-Type'] = 'application/json'; body = JSON.stringify(opts.json); }
  if (opts.form) body = opts.form;
  return fetch(API + path, { method: opts.method || 'GET', headers, body, credentials: 'same-origin', cache: 'no-store' });
}

let refreshing = null;
function refreshSession() {
  refreshing ||= raw('/refresh', { method: 'POST' }).then((r) => r.ok).catch(() => false).finally(() => { refreshing = null; });
  return refreshing;
}

async function api(path, opts = {}) {
  let res = await raw(path, opts);
  if (res.status === 401 && !opts.auth && (await refreshSession())) res = await raw(path, opts);
  if (res.status === 204) return null;
  const data = await res.json().catch(() => null);
  if (!res.ok) {
    if (res.status === 401 && !opts.auth) signedOut('Your session ended. Sign in again.');
    throw new ApiError(res.status, data?.error || 'The request failed');
  }
  return data;
}

function applyTheme(theme) {
  document.documentElement.dataset.theme = theme;
  localStorage.setItem('exl-theme', theme);
}
applyTheme(localStorage.getItem('exl-theme') || (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'));

let me = null;

function signedOut(message) {
  me = null;
  renderLogin(message);
}

function renderLogin(message) {
  const error = h('div', { class: 'error', role: 'alert', hidden: !message, text: message || '' });
  const email = h('input', { type: 'email', autocomplete: 'username', required: true, maxlength: '254' });
  const password = h('input', { type: 'password', autocomplete: 'current-password', required: true, maxlength: '256' });
  const go = h('button', { class: 'btn primary', type: 'submit', text: 'Continue' });
  const form = h('form', {
    onsubmit: async (e) => {
      e.preventDefault();
      go.disabled = true; error.hidden = true;
      try {
        const r = await api('/login', { method: 'POST', json: { email: email.value, password: password.value }, auth: true });
        password.value = '';
        r.next === 'mfa_enroll' ? await renderEnroll() : renderCode(r.factorId);
      } catch (err) { error.textContent = err.message; error.hidden = false; go.disabled = false; }
    },
  },
    h('label', {}, 'E-mail', email), h('label', {}, 'Password', password), error, go);
  loginFrame('Admin sign in', 'Only listed administrators can enter. You will need your authenticator app next.', form);
  email.focus();
}

// Supabase's REST API returns the QR code as raw SVG text; only its JavaScript library wraps it in a data URL.
// Accept both, and encode the markup so characters such as # and " cannot cut the URL short.
function qrSource(qr) {
  if (typeof qr !== 'string') return '';
  if (qr.startsWith('data:image/')) return qr;
  if (/^\s*(<\?xml|<!DOCTYPE svg|<svg)/i.test(qr)) return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(qr.trim());
  return '';
}

async function renderEnroll() {
  let setup;
  try { setup = await api('/mfa/enroll', { method: 'POST', auth: true }); }
  catch (err) { return renderLogin(err.message); }
  const code = codeInput();
  const error = h('div', { class: 'error', role: 'alert', hidden: true });
  const form = h('form', { onsubmit: (e) => submitCode(e, setup.factorId, code, error) },
    h('div', { class: 'qr' },
      qrSource(setup.qrCode) ? h('img', { src: qrSource(setup.qrCode), alt: 'QR code to add Examelon admin to your authenticator app' }) : null,
      h('span', { class: 'small muted', text: qrSource(setup.qrCode) ? 'Or type this key in your app:' : 'Type this key in your authenticator app:' }),
      h('code', { class: 'mono', text: setup.secret })),
    h('label', {}, 'Code from the app', code), error, h('button', { class: 'btn primary', type: 'submit', text: 'Turn on two-step sign in' }));
  loginFrame('Set up two-step sign in', 'Scan the code with an authenticator app (1Password, Google Authenticator, Authy), then enter the 6 digits it shows. You only do this once.', form);
  code.focus();
}

function renderCode(factorId) {
  const code = codeInput();
  const error = h('div', { class: 'error', role: 'alert', hidden: true });
  const form = h('form', { onsubmit: (e) => submitCode(e, factorId, code, error) },
    h('label', {}, 'Authenticator code', code), error, h('button', { class: 'btn primary', type: 'submit', text: 'Sign in' }));
  loginFrame('Two-step check', 'Open your authenticator app and enter the 6-digit code.', form);
  code.focus();
}

const codeInput = () => h('input', { type: 'text', inputmode: 'numeric', autocomplete: 'one-time-code', pattern: '[0-9]{6}', maxlength: '6', required: true });

async function submitCode(e, factorId, input, error) {
  e.preventDefault();
  error.hidden = true;
  try {
    const s = await api('/mfa/verify', { method: 'POST', json: { factorId, code: input.value.trim() }, auth: true });
    me = s;
    route();
  } catch (err) {
    input.value = ''; error.textContent = err.message; error.hidden = false;
    if (err.status === 401 && /Sign in again/.test(err.message)) renderLogin(err.message);
  }
}

function loginFrame(title, lead, form) {
  app.replaceChildren(h('div', { class: 'login' }, h('div', { class: 'card' },
    h('span', { class: 'brand', text: 'Examelon' }), h('h1', { text: title }), h('p', { class: 'muted', text: lead }), form)));
}

function shell(active, ...content) {
  const link = (href, label, key) => h('a', { href, 'aria-current': active === key ? 'page' : null, text: label });
  app.replaceChildren(
    h('header', { class: 'top' },
      h('a', { class: 'brand', href: '#/', text: 'Examelon admin' }),
      h('nav', { 'aria-label': 'Main' }, link('#/', 'Features', 'features'), link('#/users', 'Users', 'users'), link('#/limits', 'Plan limits', 'limits'), link('#/system', 'System', 'system'), link('#/audit', 'Audit log', 'audit'),
        h('a', { href: '/admin/docs', target: '_blank', rel: 'noopener', text: 'API docs' })),
      h('div', { class: 'who' },
        h('span', { class: 'small muted', text: me?.email || '' }),
        h('button', { class: 'btn small', text: 'Theme', onclick: () => applyTheme(document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark') }),
        h('button', { class: 'btn small', text: 'Sign out', onclick: logout }))),
    h('main', {}, content));
}

async function logout() {
  try { await api('/logout', { method: 'POST', auth: true }); } catch { /* the cookies are cleared either way */ }
  signedOut('You signed out.');
}

let listeningScreens = null;
let speakingScreens = null;
let exercisesScreens = null;
let usersScreens = null;
let limitsScreens = null;

async function route() {
  if (!me) return;
  const [section, tab, third] = location.hash.replace(/^#\/?/, '').split('/');
  try {
    if (section === 'listening') {
      listeningScreens ||= listeningViews({ h, api, shell, toast, dialog, fmtSeconds, cap, select, route });
      if (tab === 'passage') await listeningScreens.viewPassageEditor(third === 'new' ? null : third);
      else if (tab === 'test') await listeningScreens.viewTestEditor(third === 'new' ? null : third);
      else await listeningScreens.viewListening(tab === 'passages' ? 'passages' : 'tests');
    } else if (section === 'speaking') {
      speakingScreens ||= speakingViews({ h, api, shell, toast, dialog, select, route, runWithProgress });
      if (tab === 'prompt') await speakingScreens.viewPromptEditor(third === 'new' ? null : third);
      else await speakingScreens.viewSpeaking();
    } else if (section === 'limits') {
      limitsScreens ||= limitsViews({ h, api, shell, toast, route });
      await limitsScreens.viewLimits();
    } else if (section === 'users' || section === 'plans') {
      // "plans" was the old address of the page that is now Users.
      usersScreens ||= usersViews({ h, api, shell, toast, dialog, route });
      if (section === 'users' && tab) await usersScreens.viewUser(tab);
      else await usersScreens.viewUsers();
    } else if (['grammar', 'vocabulary', 'reading', 'writing', 'listen_write', 'read_write'].includes(section)) {
      exercisesScreens ||= exercisesViews({ h, api, shell, toast, dialog, select, route, runWithProgress });
      if (tab === 'set') await exercisesScreens.viewSetEditor(section, third === 'new' ? null : third);
      else await exercisesScreens.viewExercises(section);
    } else if (section === 'listen-repeat') await viewListenRepeat(tab === 'upload' ? 'upload' : 'clips');
    else if (section === 'system') await viewSystem();
    else if (section === 'audit') await viewAudit();
    else await viewHub();
  } catch (err) {
    if (me) { shell('', h('div', { class: 'card' }, h('h2', { text: 'Something went wrong' }), h('p', { text: err.message }))); }
  }
}
window.addEventListener('hashchange', route);

async function viewHub() {
  shell('features', h('p', { class: 'muted', text: 'Loading…' }));
  const features = await api('/features');
  shell('features',
    h('div', {}, h('h1', { text: 'Features' }), h('p', { class: 'muted', text: 'Choose a feature to see how it is doing and to manage its content.' })),
    h('div', { class: 'grid' }, features.map((f) =>
      h('a', { class: 'card link', href: '#/' + f.id },
        h('div', { class: 'row between' }, h('h2', { text: f.name }), h('span', { class: 'chip skill', text: f.skill })),
        h('p', { class: 'muted small', text: f.description }),
        h('div', { class: 'row' }, h('span', { class: 'chip ok', text: f.active + ' active' }),
          f.total > f.active ? h('span', { class: 'chip warn', text: (f.total - f.active) + ' hidden' }) : null)))));
}

const clipState = { q: '', accent: '', length: '', active: '', sort: 'ID', dir: 'asc', page: 1, pageSize: 25, selected: new Set() };
const player = new Audio();
let playingId = null;
player.addEventListener('ended', () => { playingId = null; document.querySelectorAll('[data-play]').forEach((b) => { b.textContent = 'Play'; }); });

async function viewListenRepeat(tab) {
  shell('features', h('p', { class: 'muted', text: 'Loading…' }));
  const [summary, accents] = await Promise.all([api('/listen-repeat/summary'), api('/listen-repeat/accents')]);
  const body = h('div', {});
  shell('features',
    h('div', { class: 'crumbs' }, h('a', { href: '#/', text: 'Features' }), ' / ', summary.name),
    h('div', { class: 'row between' },
      h('div', {}, h('h1', { text: summary.name }), h('p', { class: 'muted', text: summary.description })),
      h('button', { class: 'btn', text: 'Refresh catalog', onclick: async () => {
        try { const r = await api('/listen-repeat/refresh', { method: 'POST' }); toast('Catalog re-read: ' + r.clips + ' clips live'); route(); }
        catch (err) { toast(err.message, true); }
      } })),
    infoPanel(summary),
    h('div', { class: 'tabs', role: 'tablist' },
      h('a', { href: '#/listen-repeat', 'aria-current': tab === 'clips' ? 'page' : null, text: 'Clips' }),
      h('a', { href: '#/listen-repeat/upload', 'aria-current': tab === 'upload' ? 'page' : null, text: 'Upload' })),
    body);
  tab === 'upload' ? body.append(uploadTab(accents)) : body.append(await clipsTab(accents));
}

function infoPanel(s) {
  const tile = (value, label) => h('div', { class: 'tile' }, h('b', { text: value }), h('span', { text: label }));
  const bars = (title, list) => {
    const max = Math.max(1, ...list.map((x) => x.count));
    return h('div', {}, h('h3', { text: title }), h('div', { class: 'bars' }, list.length ? list.slice(0, 8).map((x) => {
      const fill = h('i', {});
      fill.style.setProperty('--w', Math.round((x.count / max) * 100));
      return h('div', { class: 'bar' }, h('span', { text: cap(x.name), title: x.name }), h('div', { class: 'track' }, fill), h('span', { text: x.count }));
    }) : h('span', { class: 'muted small', text: 'No data yet' })));
  };
  return h('section', { class: 'card', 'aria-label': 'Feature information' },
    h('div', { class: 'tiles' },
      tile(s.total, 'Clips in total'), tile(s.active, 'Live in the apps'), tile(s.inactive, 'Hidden'),
      tile(fmtSeconds(s.avgDurationMs), 'Average length'), tile(s.storageBytes == null ? 'n/a' : fmtBytes(s.storageBytes), s.storageObjects == null ? 'Storage unavailable' : s.storageObjects + ' files in the bucket'),
      tile(s.byAccent.length, 'Accents')),
    h('div', { class: 'cols' }, bars('By accent', s.byAccent), bars('By sentence length', s.byLength), bars('By license', s.byLicense)),
    h('div', { class: 'cols' },
      h('div', {}, h('h3', { text: 'Rules of this feature' }), h('ul', { class: 'rules' }, s.rules.map((r) => h('li', { text: r })))),
      h('div', { class: 'small muted' },
        h('p', {}, 'Catalog read: ', fmtDate(s.catalogLoadedAt), ' (', s.catalogClips, ' clips)'),
        h('p', {}, 'Last change to a clip: ', fmtDate(s.lastUpdated)),
        h('p', {}, 'Audio is served from ', h('span', { class: 'mono', text: s.publicBaseUrl })))));
}

async function clipsTab(accents) {
  const s = clipState;
  const search = h('input', { type: 'search', placeholder: 'Search sentence or id', value: s.q, 'aria-label': 'Search' });
  const accent = select('Accent', [['', 'All accents'], ...accents.map((a) => [a, a])], s.accent);
  const length = select('Length', [['', 'Any length'], ['short', 'Short'], ['medium', 'Medium'], ['long', 'Long']], s.length);
  const active = select('Status', [['', 'Any status'], ['true', 'Live'], ['false', 'Hidden']], s.active);
  const sort = select('Sort', [['ID', 'Sort by id'], ['TEXT', 'Sentence'], ['ACCENT', 'Accent'], ['DURATION', 'Duration'], ['WORDS', 'Words'], ['UPDATED', 'Last change']], s.sort);
  const results = h('div', {});
  const bulk = h('div', { class: 'row' });

  const reload = async (resetPage = true) => {
    s.q = search.value; s.accent = accent.value; s.length = length.value; s.active = active.value; s.sort = sort.value;
    if (resetPage) s.page = 1;
    const qs = new URLSearchParams({ q: s.q, accent: s.accent, length: s.length, active: s.active, sort: s.sort, dir: s.dir, page: s.page, pageSize: s.pageSize });
    try { renderClips(results, bulk, await api('/listen-repeat/clips?' + qs), accents, reload); }
    catch (err) { toast(err.message, true); }
  };
  let timer;
  search.addEventListener('input', () => { clearTimeout(timer); timer = setTimeout(reload, 250); });
  [accent, length, active, sort].forEach((el) => el.addEventListener('change', () => reload()));
  const dir = h('button', { class: 'btn', text: s.dir === 'asc' ? 'Ascending' : 'Descending', onclick: (e) => { s.dir = s.dir === 'asc' ? 'desc' : 'asc'; e.target.textContent = s.dir === 'asc' ? 'Ascending' : 'Descending'; reload(); } });
  const wrap = h('section', { class: 'card' }, h('div', { class: 'filters' }, search, accent, length, active, h('div', { class: 'row' }, sort, dir)), bulk, results);
  await reload(false);
  return wrap;
}

function select(label, options, value) {
  return h('select', { 'aria-label': label }, options.map(([v, text]) => h('option', { value: v, selected: v === value, text })));
}

function renderClips(box, bulk, data, accents, reload) {
  const s = clipState;
  const ids = data.items.map((c) => c.id);
  const all = h('input', { type: 'checkbox', 'aria-label': 'Select all on this page', checked: ids.length > 0 && ids.every((i) => s.selected.has(i)),
    onchange: (e) => { ids.forEach((i) => (e.target.checked ? s.selected.add(i) : s.selected.delete(i))); reload(false); } });

  bulk.replaceChildren(h('span', { class: 'muted small', text: s.selected.size ? s.selected.size + ' selected' : data.total + ' clips match' }),
    ...(s.selected.size ? [
      h('button', { class: 'btn small', text: 'Make live', onclick: () => bulkActive(true, reload) }),
      h('button', { class: 'btn small', text: 'Hide from apps', onclick: () => bulkActive(false, reload) }),
      h('button', { class: 'btn small', text: 'Clear selection', onclick: () => { s.selected.clear(); reload(false); } }),
    ] : []));

  const rows = data.items.map((c) => h('tr', { class: c.active ? '' : 'off' },
    h('td', {}, h('input', { type: 'checkbox', 'aria-label': 'Select ' + c.id, checked: s.selected.has(c.id),
      onchange: (e) => { e.target.checked ? s.selected.add(c.id) : s.selected.delete(c.id); reload(false); } })),
    h('td', { class: 'mono', text: c.id }),
    h('td', { class: 'sentence', text: c.text }),
    h('td', { text: c.accent }),
    h('td', {}, h('span', { class: c.voice === 'synthetic' ? 'chip' : 'chip ok', text: c.voice === 'synthetic' ? 'Generated' : 'Real' })),
    h('td', {}, h('span', { class: 'chip', text: cap(c.length) }), ' ', h('span', { class: 'small muted', text: c.wordCount + ' words' })),
    h('td', { text: fmtSeconds(c.durationMs) }),
    h('td', {}, h('span', { class: 'chip ' + (c.active ? 'ok' : 'warn'), text: c.active ? 'Live' : 'Hidden' })),
    h('td', { class: 'small muted', text: fmtDate(c.updatedAt), title: c.updatedBy ? 'by ' + c.updatedBy : '' }),
    h('td', { class: 'actions' },
      h('button', { class: 'btn small', 'data-play': c.id, text: playingId === c.id ? 'Stop' : 'Play', onclick: (e) => togglePlay(c, e.target) }),
      h('button', { class: 'btn small', text: 'Edit', onclick: () => editDialog(c, accents, reload) }),
      h('button', { class: 'btn small', text: 'Audio', title: 'Replace the audio file', onclick: () => replaceAudio(c, reload) }),
      h('button', { class: 'btn small', text: c.active ? 'Hide' : 'Show', onclick: () => bulkActive(c.active ? false : true, reload, [c.id]) }),
      h('button', { class: 'btn small danger', text: 'Delete', onclick: () => deleteDialog(c, reload) }))));

  const pages = Math.max(1, Math.ceil(data.total / data.pageSize));
  box.replaceChildren(
    h('div', { class: 'scroll' }, h('table', {},
      h('thead', {}, h('tr', {}, h('th', {}, all), ['Id', 'Sentence', 'Accent', 'Voice', 'Length', 'Duration', 'Status', 'Changed', ''].map((t) => h('th', { text: t })))),
      h('tbody', {}, rows.length ? rows : h('tr', {}, h('td', { colspan: '9', class: 'muted', text: 'No clips match these filters.' }))))),
    h('div', { class: 'pager' },
      h('span', { class: 'small muted', text: 'Page ' + data.page + ' of ' + pages }),
      h('button', { class: 'btn small', text: 'Previous', disabled: data.page <= 1, onclick: () => { s.page--; reload(false); } }),
      h('button', { class: 'btn small', text: 'Next', disabled: data.page >= pages, onclick: () => { s.page++; reload(false); } })));
}

function togglePlay(clip, button) {
  if (playingId === clip.id) { player.pause(); playingId = null; button.textContent = 'Play'; return; }
  document.querySelectorAll('[data-play]').forEach((b) => { b.textContent = 'Play'; });
  player.src = clip.audioUrl; player.play().catch(() => toast('The browser could not play this file', true));
  playingId = clip.id; button.textContent = 'Stop';
}

async function bulkActive(active, reload, ids) {
  const list = ids || [...clipState.selected];
  try {
    const r = await api('/listen-repeat/clips/active', { method: 'POST', json: { ids: list, active } });
    toast(r.changed + (active ? ' clip(s) are live' : ' clip(s) hidden from the apps'));
    clipState.selected.clear();
    await reload(false);
  } catch (err) { toast(err.message, true); }
}

function dialog(title, ...content) {
  const d = h('dialog', {}, h('form', { method: 'dialog' }, h('h2', { text: title }), content));
  d.addEventListener('close', () => d.remove());
  document.body.append(d);
  d.showModal();
  return d;
}

/**
 * Runs a long job in small batches and shows it: a progress bar, "125 of 1,014", a Stop button. `send(batchIds)` does one
 * batch. Stopping (or Esc) finishes the current batch and keeps what is done; a failed batch stops the job and says so.
 */
async function runWithProgress(title, ids, send, size = 25) {
  const bar = h('progress', { max: String(ids.length), value: '0', 'aria-label': title });
  const text = h('p', { role: 'status', text: 'Starting…' });
  const stop = h('button', { class: 'btn', type: 'button', text: 'Stop' });
  const close = h('button', { class: 'btn primary', type: 'submit', text: 'Close', hidden: true });
  const d = dialog(title, bar, text, h('div', { class: 'row' }, stop, close));
  let stopped = false;
  stop.addEventListener('click', () => { stopped = true; stop.disabled = true; text.textContent += ' Stopping after this batch…'; });
  let closed = false;
  d.addEventListener('cancel', () => { stopped = true; });
  d.addEventListener('close', () => { closed = true; stopped = true; });
  let done = 0; let failure = null;
  for (let i = 0; i < ids.length && !stopped; i += size) {
    try { await send(ids.slice(i, i + size)); } catch (err) { failure = err.message; break; }
    done = Math.min(i + size, ids.length);
    bar.value = done;
    text.textContent = done.toLocaleString() + ' of ' + ids.length.toLocaleString() + ' done';
  }
  bar.value = done;
  text.textContent = failure ? 'Stopped at ' + done.toLocaleString() + ' of ' + ids.length.toLocaleString() + ': ' + failure
    : stopped ? 'Stopped. ' + done.toLocaleString() + ' of ' + ids.length.toLocaleString() + ' done.' : 'All ' + ids.length.toLocaleString() + ' done.';
  stop.hidden = true; close.hidden = false; close.focus();
  if (!closed) await new Promise((resolve) => d.addEventListener('close', resolve));
  return { done, failure };
}

/** Real recording or text-to-speech: the placement test uses half of each. */
function voiceSelect(value) {
  return h('select', {}, [['human', 'Real person (recording)'], ['synthetic', 'Generated (text-to-speech)']].map(([v, t]) => h('option', { value: v, text: t, selected: v === value })));
}

function editDialog(clip, accents, reload) {
  const text = h('textarea', { maxlength: '300', required: true, value: clip.text });
  const accent = h('input', { list: 'accent-options', maxlength: '64', required: true, value: clip.accent });
  const license = h('input', { maxlength: '32', required: true, value: clip.license });
  const source = h('input', { maxlength: '64', required: true, value: clip.source });
  const voice = voiceSelect(clip.voice);
  const error = h('div', { class: 'error', role: 'alert', hidden: true });
  const save = h('button', { class: 'btn primary', type: 'submit', text: 'Save' });
  const d = dialog('Edit ' + clip.id,
    h('datalist', { id: 'accent-options' }, accents.map((a) => h('option', { value: a }))),
    h('label', {}, 'Transcript (exactly what is said)', text), h('label', {}, 'Accent', accent),
    h('div', { class: 'upfields' }, h('label', {}, 'License', license), h('label', {}, 'Source', source), h('label', {}, 'Voice', voice)),
    h('p', { class: 'small muted', text: 'The length (short, medium, long) follows the word count.' }), error,
    h('div', { class: 'row' }, save, h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
  d.querySelector('form').addEventListener('submit', async (e) => {
    e.preventDefault(); save.disabled = true; error.hidden = true;
    try {
      await api('/listen-repeat/clips/' + clip.id, { method: 'PATCH', json: { text: text.value, accent: accent.value, license: license.value, source: source.value, voice: voice.value } });
      d.close(); toast(clip.id + ' saved'); await reload(false);
    } catch (err) { error.textContent = err.message; error.hidden = false; save.disabled = false; }
  });
}

function deleteDialog(clip, reload) {
  const confirmBox = h('input', { autocomplete: 'off', placeholder: clip.id, 'aria-label': 'Type the clip id to confirm' });
  const go = h('button', { class: 'btn danger', type: 'submit', text: 'Delete for good', disabled: true });
  const error = h('div', { class: 'error', role: 'alert', hidden: true });
  confirmBox.addEventListener('input', () => { go.disabled = confirmBox.value !== clip.id; });
  const d = dialog('Delete ' + clip.id + '?',
    h('p', {}, 'This removes the clip from the database ', h('b', { text: 'and' }), ' deletes its audio file from the CDN. It cannot be undone.'),
    h('blockquote', { class: 'muted', text: clip.text }),
    h('label', {}, 'Type ' + clip.id + ' to confirm', confirmBox), error,
    h('div', { class: 'row' }, go, h('button', { class: 'btn', type: 'button', text: 'Cancel', onclick: () => d.close() })));
  d.querySelector('form').addEventListener('submit', async (e) => {
    e.preventDefault(); go.disabled = true;
    try {
      const r = await api('/listen-repeat/clips/' + clip.id, { method: 'DELETE', headers: { 'X-Confirm-Delete': clip.id } });
      d.close(); clipState.selected.delete(clip.id);
      toast(r.objectDeleted ? clip.id + ' deleted' : clip.id + ' removed, but its audio file could not be deleted. Check the audit log', !r.objectDeleted);
      await reload(false);
    } catch (err) { error.textContent = err.message; error.hidden = false; go.disabled = false; }
  });
}

function replaceAudio(clip, reload) {
  const input = h('input', { type: 'file', accept: 'audio/mpeg,.mp3', hidden: true });
  input.addEventListener('change', async () => {
    const file = input.files[0];
    if (!file) return;
    if (!confirm('Replace the audio of ' + clip.id + ' with ' + file.name + '? The old file is deleted.')) return;
    const form = new FormData(); form.append('file', file);
    try { await api('/listen-repeat/clips/' + clip.id + '/audio', { method: 'PUT', form }); toast('Audio of ' + clip.id + ' replaced'); await reload(false); }
    catch (err) { toast(err.message, true); }
  });
  document.body.append(input); input.click(); input.addEventListener('cancel', () => input.remove()); setTimeout(() => input.remove(), 120000);
}

function uploadTab(accents) {
  const cards = [];
  const list = h('div', { class: 'grid' });
  const picker = h('input', { type: 'file', accept: 'audio/mpeg,.mp3', multiple: true, hidden: true, onchange: () => { addFiles(picker.files); picker.value = ''; } });
  const drop = h('div', { class: 'drop' },
    h('b', { text: 'Drop MP3 files here' }), h('span', { class: 'muted small', text: 'MP3 only, up to 2 MB and 15 seconds each. You fill in the transcript and accent for every file.' }),
    h('button', { class: 'btn', type: 'button', text: 'Choose files', onclick: () => picker.click() }), picker);
  ['dragenter', 'dragover'].forEach((t) => drop.addEventListener(t, (e) => { e.preventDefault(); drop.classList.add('over'); }));
  ['dragleave', 'drop'].forEach((t) => drop.addEventListener(t, (e) => { e.preventDefault(); drop.classList.remove('over'); }));
  drop.addEventListener('drop', (e) => addFiles(e.dataTransfer.files));

  const uploadAll = h('button', { class: 'btn primary', text: 'Upload all', hidden: true, onclick: async () => {
    uploadAll.disabled = true;
    for (const c of cards) if (!c.done) await c.submit();
    uploadAll.disabled = false;
  } });

  function addFiles(files) {
    for (const file of files) {
      if (!/\.mp3$/i.test(file.name) && file.type !== 'audio/mpeg') { toast(file.name + ' is not an MP3', true); continue; }
      if (file.size > 2 * 1024 * 1024) { toast(file.name + ' is larger than 2 MB', true); continue; }
      const card = uploadCard(file, accents);
      cards.push(card); list.append(card.el);
    }
    uploadAll.hidden = cards.length < 2;
  }
  return h('section', { class: 'card' }, drop, h('datalist', { id: 'accent-options' }, accents.map((a) => h('option', { value: a }))), list, h('div', { class: 'row' }, uploadAll));
}

function uploadCard(file, accents) {
  const url = URL.createObjectURL(file);
  const text = h('textarea', { maxlength: '300', placeholder: 'Exactly what is said in the recording' });
  const accent = h('input', { list: 'accent-options', maxlength: '64', placeholder: 'e.g. Scotland' });
  const license = h('input', { maxlength: '32', value: 'CC0-1.0' });
  const source = h('input', { maxlength: '64', value: 'manual' });
  const voice = voiceSelect('human');
  const dup = h('input', { type: 'checkbox' });
  const status = h('div', { class: 'small', role: 'status' });
  const button = h('button', { class: 'btn primary', type: 'button', text: 'Upload' });
  const el = h('div', { class: 'card' },
    h('div', { class: 'row between' }, h('b', { class: 'mono', text: file.name }), h('span', { class: 'small muted', text: fmtBytes(file.size) })),
    h('audio', { controls: true, src: url, preload: 'metadata' }),
    h('div', { class: 'upfields' },
      h('label', { class: 'wide' }, 'Transcript', text), h('label', {}, 'Accent', accent), h('label', {}, 'License', license), h('label', {}, 'Source', source), h('label', {}, 'Voice', voice),
      h('label', { class: 'check' }, dup, 'Allow a sentence that already exists')),
    status, h('div', { class: 'row' }, button));
  const card = { el, done: false, submit };
  async function submit() {
    if (card.done) return;
    if (!text.value.trim() || !accent.value.trim()) { status.className = 'small error'; status.textContent = 'Fill in the transcript and the accent first.'; return; }
    button.disabled = true; status.className = 'small muted'; status.textContent = 'Uploading…';
    const form = new FormData();
    form.append('file', file); form.append('text', text.value); form.append('accent', accent.value);
    form.append('license', license.value); form.append('source', source.value); form.append('voice', voice.value); form.append('allowDuplicateText', dup.checked ? 'true' : 'false');
    try {
      const c = await api('/listen-repeat/clips', { method: 'POST', form });
      card.done = true;
      status.className = 'small'; status.replaceChildren(h('span', { class: 'chip ok', text: 'Created ' + c.id }), ' ', fmtSeconds(c.durationMs), ' · ', cap(c.length), ' · live in the apps');
      [text, accent, license, source, voice, dup].forEach((x) => { x.disabled = true; });
      button.remove(); URL.revokeObjectURL(url);
    } catch (err) { status.className = 'small error'; status.textContent = err.message; button.disabled = false; }
  }
  button.addEventListener('click', submit);
  return card;
}

async function viewSystem() {
  shell('system', h('p', { class: 'muted', text: 'Loading…' }));
  const s = await api('/system');
  const check = (name, c) => h('tr', {}, h('td', { text: name }), h('td', {}, h('span', { class: 'chip ' + (c.ok ? 'ok' : 'bad'), text: c.ok ? 'OK' : 'Problem' })), h('td', { class: 'muted', text: c.detail || '' }));
  const hours = Math.floor(s.uptimeSeconds / 3600), mins = Math.floor((s.uptimeSeconds % 3600) / 60);
  shell('system',
    h('div', { class: 'row between' }, h('div', {}, h('h1', { text: 'System' }), h('p', { class: 'muted', text: 'Is everything the apps depend on working?' })),
      h('button', { class: 'btn', text: 'Refresh', onclick: route })),
    h('section', { class: 'card' }, h('div', { class: 'scroll' }, h('table', {}, h('tbody', {},
      check('Database', s.database), check('File storage (R2)', s.storage), check('Speech recognition (Whisper)', s.whisper), check('Clip catalog', s.catalog))))),
    h('section', { class: 'card' }, h('div', { class: 'tiles' },
      tileOf(s.version, 'Version (commit)'), tileOf(hours + ' h ' + mins + ' min', 'Server up for'), tileOf(s.heapUsedMb + ' / ' + s.heapMaxMb + ' MB', 'Memory used'),
      tileOf(s.admins, 'Administrators'), tileOf(s.activeSessions, 'Dashboard sessions'), tileOf(s.mfaRequired ? 'Required' : 'Off', 'Two-step sign in')),
    h('p', { class: 'small muted', text: 'Sessions end after 30 minutes without use or 12 hours in total. Server started ' + fmtDate(s.startedAt) + '.' })));
}

const tileOf = (value, label) => h('div', { class: 'tile' }, h('b', { text: value }), h('span', { text: label }));

const auditState = { page: 1, action: '' };

async function viewAudit() {
  shell('audit', h('p', { class: 'muted', text: 'Loading…' }));
  const qs = new URLSearchParams({ page: auditState.page, pageSize: 50, action: auditState.action });
  const data = await api('/audit?' + qs);
  const actions = ['', 'login', 'login.denied', 'login.mfa_failed', 'logout', 'clip.create', 'clip.edit', 'clip.replace_audio', 'clip.activate', 'clip.deactivate', 'clip.delete', 'catalog.refresh', 'listening.import', 'listening.passage.create', 'listening.passage.edit', 'listening.passage.delete', 'listening.passage.status', 'listening.test.create', 'listening.test.edit', 'listening.test.delete', 'listening.test.status', 'speaking.import', 'speaking.prompt.create', 'speaking.prompt.edit', 'speaking.prompt.delete', 'speaking.prompt.status', 'speaking.prompt.status_bulk', 'exercises.import', 'exercises.set.create', 'exercises.set.edit', 'exercises.set.delete', 'exercises.set.status', 'exercises.set.status_bulk', 'plan.grant', 'plan.revoke', 'plan.limits', 'user.view', 'user.suspend', 'user.unsuspend', 'user.delete'];
  const filter = h('select', { 'aria-label': 'Filter by action', onchange: (e) => { auditState.action = e.target.value; auditState.page = 1; route(); } },
    actions.map((a) => h('option', { value: a, selected: a === auditState.action, text: a || 'All actions' })));
  const pages = Math.max(1, Math.ceil(data.total / data.pageSize));
  shell('audit',
    h('div', {}, h('h1', { text: 'Audit log' }), h('p', { class: 'muted', text: 'Everything an administrator did. Entries cannot be edited or deleted.' })),
    h('section', { class: 'card' }, h('div', { class: 'row' }, filter, h('span', { class: 'muted small', text: data.total + ' entries' })),
      h('div', { class: 'scroll' }, h('table', {},
        h('thead', {}, h('tr', {}, ['When', 'Who', 'Action', 'Target', 'Details', 'IP'].map((t) => h('th', { text: t })))),
        h('tbody', {}, data.items.length ? data.items.map((e) => h('tr', {},
          h('td', { class: 'small', text: fmtDate(e.at) }), h('td', { text: e.actor }), h('td', {}, h('span', { class: 'chip', text: e.action })),
          h('td', { class: 'mono', text: e.target || '' }), h('td', { class: 'small muted', text: (e.detail || '').slice(0, 140), title: e.detail || '' }), h('td', { class: 'mono', text: e.ip || '' })))
          : h('tr', {}, h('td', { colspan: '6', class: 'muted', text: 'Nothing here yet.' }))))),
      h('div', { class: 'pager' }, h('span', { class: 'small muted', text: 'Page ' + data.page + ' of ' + pages }),
        h('button', { class: 'btn small', text: 'Previous', disabled: data.page <= 1, onclick: () => { auditState.page--; route(); } }),
        h('button', { class: 'btn small', text: 'Next', disabled: data.page >= pages, onclick: () => { auditState.page++; route(); } }))));
}

// A visit with an expired access token but a live refresh cookie signs back in without asking again.
(async () => {
  try {
    let res = await raw('/session');
    if (res.status === 401 && (await refreshSession())) res = await raw('/session');
    if (!res.ok) return renderLogin();
    me = await res.json();
    route();
  } catch { renderLogin(); }
})();

'use strict';
const $ = id => document.getElementById(id);
const text = $('text'), paint = $('paint');
let open = null, seen = null, saved = '', schemes = [], scheme = 0, busy = false, known = new Map(), rows = [], away = false;

async function call(what, body, raw) {
  let r;
  try { r = await fetch(what, { method: body === undefined ? 'GET' : 'POST', headers: { 'X-Drizzle': '1' }, body: body === undefined ? undefined : raw ? body : JSON.stringify(body), cache: 'no-store' }); }
  catch (e) { away = true; state('The phone doesn’t answer. Is it still on there?'); throw e; }
  if (away) { away = false; state(''); }
  if (r.status === 401) { $('app').hidden = true; $('login').hidden = false; $('code').focus(); throw new Error('login'); }
  const o = await r.json();
  if (!r.ok) { const e = new Error(o.error || 'That didn’t work'); e.status = r.status; throw e; }
  return o;
}
function state(s) { $('state').textContent = s; }
function where(f) { return 'd=' + f.d + '&p=' + encodeURIComponent(f.p); }
const problem = e => { if (e.message !== 'login' && !away) state(e.message); };

$('login').onsubmit = async e => {
  e.preventDefault();
  try { await call('login', { code: $('code').value.replace(/\D/g, '') }); begin(); }
  catch (x) { $('wrong').textContent = x.status ? x.message : 'The phone doesn’t answer. Is it still on there?'; $('code').select(); }
};

async function begin() {
  const o = await call('list');
  $('login').hidden = true; $('app').hidden = false;
  schemes = o.schemes; scheme = o.scheme;
  look(); tree(o.folders);
}

// ---- the files

function tree(folders) {
  const nav = $('tree'), was = new Set([...nav.querySelectorAll('details[open]')].map(d => d.dataset.at));
  nav.textContent = '';
  folders.forEach((f, d) => {
    if (folders.length > 1) { const h = document.createElement('h2'); h.textContent = f.name; nav.append(h); }
    branch(nav, f.files, d, '', was);
  });
  mark();
}
function branch(to, files, d, at, was) {
  const dirs = new Map(), here = [];
  for (const p of files) { const i = p.indexOf('/'); if (i < 0) here.push(p); else { const n = p.slice(0, i); if (!dirs.has(n)) dirs.set(n, []); dirs.get(n).push(p.slice(i + 1)); } }
  for (const [n, l] of dirs) {
    const x = document.createElement('details'), s = document.createElement('summary');
    x.dataset.at = d + '/' + at + n; x.open = was.has(x.dataset.at) || !!open && open.d === d && open.p.startsWith(at + n + '/');
    s.textContent = n; x.append(s); branch(x, l, d, at + n + '/', was); to.append(x);
  }
  for (const n of here) {
    const b = document.createElement('button');
    b.textContent = n; b.dataset.at = d + '/' + at + n; b.onclick = () => pick({ d, p: at + n }); to.append(b);
  }
}
function mark() { for (const b of document.querySelectorAll('nav button')) b.classList.toggle('now', !!open && b.dataset.at === open.d + '/' + open.p); }

async function pick(f) {
  if (changed() && !confirm('Leave ' + open.p + ' without saving?')) return;
  try {
    const o = await call('file?' + where(f));
    open = { d: f.d, p: f.p, stamp: o.stamp }; saved = o.text;
    text.value = o.text; text.disabled = false; text.scrollTop = text.scrollLeft = 0; text.setSelectionRange(0, 0);
    $('name').textContent = f.p; state(''); rows = []; paint.textContent = ''; show(); mark(); sync();
    // a file that skins include: the skin seen last stays, to see what a change does to it
    if (/\.ini$/i.test(f.p)) seen = open; else if (seen && (seen.d !== f.d || seen.p.split('/')[0] !== f.p.split('/')[0])) seen = null;
    if (seen === open || !seen) { $('picture').hidden = true; $('none').hidden = false; $('none').textContent = seen ? 'One moment' : 'Only .ini files are skins'; $('size').textContent = ''; $('log').textContent = ''; }
    picture();
  } catch (e) { problem(e); }
}
const changed = () => !!open && text.value !== saved;

async function save(force) {
  if (!open || busy || !changed() && !force) return;
  busy = true;
  const now = text.value;
  try {
    const o = await call('save', { d: open.d, p: open.p, text: now, stamp: open.stamp, force: !!force });
    open.stamp = o.stamp; saved = now; state('Saved at ' + new Date().toLocaleTimeString());
  } catch (e) {
    busy = false;
    if (e.status === 409) { if (confirm('The file was changed on the phone. Save yours over it?')) return save(true); } else problem(e);
  }
  busy = false; sync(); picture();
}
$('save').onclick = () => save();
addEventListener('keydown', e => { if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 's') { e.preventDefault(); save(); } });
addEventListener('beforeunload', e => { if (changed()) e.preventDefault(); });

const beside = () => open ? open.p.slice(0, open.p.lastIndexOf('/') + 1) : '';
$('fresh').onclick = async () => {
  const p = prompt('Folder and name of the new file. A skin is an .ini file in a folder of its own.', beside() || 'Mine/Skin/Skin.ini');
  if (!p) return;
  try { const f = { d: open ? open.d : 0, p: p.trim().replace(/\\/g, '/') }; await call('new', f); tree((await call('list')).folders); await pick(f); } catch (e) { problem(e); }
};
$('add').onclick = () => $('file').click();
$('file').onchange = async () => {
  const f = $('file').files[0];
  $('file').value = '';
  if (!f) return;
  const p = prompt('Where on the phone?', (open ? open.p.split('/')[0] + '/@Resources/' : 'Mine/@Resources/') + f.name);
  if (!p) return;
  const at = { d: open ? open.d : 0, p: p.trim().replace(/\\/g, '/') };
  try { await call('add?' + where(at), f, true); }
  catch (e) { if (e.status !== 409 || !confirm(e.message + ' Replace it?')) { problem(e); return; } try { await call('add?force=1&' + where(at), f, true); } catch (x) { problem(x); return; } }
  state('Added ' + f.name); tree((await call('list')).folders); picture();
};

// ---- the text and its colors: the phone colors each line, and equal lines only once

function show() {
  const lines = text.value.split('\n');
  let a = 0, b = 0;
  while (a < lines.length && a < rows.length && lines[a] === rows[a]) a++;
  while (b < lines.length - a && b < rows.length - a && lines[lines.length - 1 - b] === rows[rows.length - 1 - b]) b++;
  for (let i = a; i < rows.length - b; i++) paint.children[a].remove();
  const f = document.createDocumentFragment();
  for (let i = a; i < lines.length - b; i++) { const d = document.createElement('div'); fill(d, lines[i]); f.append(d); }
  paint.insertBefore(f, paint.children[a] || null);
  if (lines.length !== rows.length) { let n = ''; for (let i = 1; i <= lines.length; i++) n += i + '\n'; $('lines').textContent = n; }
  rows = lines; move(); ask();
}
function fill(d, line) {
  d.textContent = '';
  const s = known.get(line), c = schemes[scheme];
  if (!s || !line) { d.textContent = line || '\u200b'; d.style.color = c.color[0]; return; }
  for (let i = 0; i < line.length;) {
    let k = i; while (k < line.length && s[k] === s[i]) k++;
    const n = s.charCodeAt(i) - 97, x = document.createElement('span');
    x.textContent = line.slice(i, k); x.style.color = c.color[n]; if (c.bold[n]) x.style.fontWeight = 'bold'; if (c.italic[n]) x.style.fontStyle = 'italic';
    d.append(x); i = k;
  }
}
let asking = null;
function ask() {
  clearTimeout(asking);
  asking = setTimeout(async () => {
    const need = [...new Set(rows.filter(l => l && !known.has(l)))].slice(0, 4000);
    if (!need.length) return;
    try { const o = await call('colors', { lines: need }); if (known.size > 40000) known.clear(); need.forEach((l, i) => known.set(l, o.styles[i])); } catch (e) { return; }
    const fresh = new Set(need);
    rows.forEach((l, i) => { if (fresh.has(l) && paint.children[i]) fill(paint.children[i], l); });
    ask();
  }, 120);
}
function look() { const c = schemes[scheme]; $('edit').style.background = c.back; text.style.caretColor = c.color[0]; $('lines').style.background = c.back; for (let i = 0; i < rows.length; i++) fill(paint.children[i], rows[i]); }
$('colors').onclick = () => { scheme = (scheme + 1) % schemes.length; look(); };
function move() { paint.style.transform = 'translate(' + -text.scrollLeft + 'px,' + -text.scrollTop + 'px)'; $('lines').scrollTop = text.scrollTop; }
function sync() { $('save').disabled = !changed(); document.title = (changed() ? '• ' : '') + (open ? open.p.split('/').pop() : 'Drizzle'); }
text.addEventListener('scroll', move);
text.addEventListener('input', () => { show(); sync(); });

// ---- the skin, once a second while this page is in front

let waiting = null, turn = 0;
async function picture() {
  clearTimeout(waiting);
  const f = seen, my = ++turn;
  if (!f) return;
  if (!document.hidden) try {
    const o = await call('look?' + where(f));
    if (my !== turn) return;
    if (o.png) { $('picture').src = 'data:image/png;base64,' + o.png; $('picture').style.width = o.w + 'px'; $('picture').hidden = false; $('none').hidden = true; $('size').textContent = (f.p === open.p ? '' : f.p.split('/').pop() + ', ') + o.w + ' × ' + o.h + ' pixels' + (o.on ? ', also on ' + o.on : ''); }
    else { $('picture').hidden = true; $('none').hidden = false; $('none').textContent = o.error || 'There is nothing to draw in it'; $('size').textContent = ''; }
    log(o.log);
  } catch (e) { problem(e); }
  if (my === turn) waiting = setTimeout(picture, away ? 4000 : 1000);
}
document.addEventListener('visibilitychange', () => { if (!document.hidden) picture(); });
let logged = '';
function log(l) {
  const key = JSON.stringify(l);
  if (key === logged && $('log').children.length) return;
  logged = key; $('log').textContent = '';
  if (!l.length) { const x = document.createElement('li'); x.textContent = 'Nothing is wrong'; $('log').append(x); }
  for (const e of l) {
    const x = document.createElement('li'), b = document.createElement('b');
    b.textContent = e.level + ' '; x.append(b, (e.section ? '[' + e.section + '] ' : '') + e.message); x.className = e.level;
    if (e.section) { x.tabIndex = 0; x.title = 'Go to it'; x.onclick = () => go(e.section); x.onkeydown = k => { if (k.key === 'Enter') go(e.section); }; }
    $('log').append(x);
  }
}
function go(section) {
  const i = rows.findIndex(r => r.trim().toLowerCase() === '[' + section.toLowerCase() + ']');
  if (i < 0) { state('[' + section + '] is in another file'); return; }
  let at = 0; for (let k = 0; k < i; k++) at += rows[k].length + 1;
  text.focus(); text.setSelectionRange(at, at + rows[i].length); text.scrollTop = Math.max(0, i * 20 - 80);
}

begin().catch(() => { });

'use strict';
const $ = id => document.getElementById(id);
let panes = [], active = null, seen = null, includes = [], schemes = [], scheme = 0, folders = [], known = new Map(), away = false;

async function call(what, body, raw) {
  let r;
  try { r = await fetch(what, { method: body === undefined ? 'GET' : 'POST', headers: { 'X-Drizzle': '1' }, body: body === undefined ? undefined : raw ? body : JSON.stringify(body), cache: 'no-store' }); }
  catch (e) { away = true; state('The phone doesn’t answer. Is it still on there?'); throw e; }
  if (away) { away = false; state(''); }
  if (r.status === 401) { $('app').hidden = true; $('login').hidden = false; $('code').focus(); throw new Error('login'); }
  if (r.ok && r.headers.get('Content-Type') === 'application/octet-stream') return r.blob();
  const o = await r.json();
  if (!r.ok) { const e = new Error(o.error || 'That didn’t work'); e.status = r.status; throw e; }
  return o;
}
function state(s) { $('state').textContent = s; }
const where = f => 'd=' + f.d + '&p=' + encodeURIComponent(f.p);
const problem = e => { if (e.message !== 'login' && !away) state(e.message); };
// a card doesn't tell Look.inc from look.inc, and skins write it as they like
const low = s => s.toLowerCase(), same = (a, b) => !!a && !!b && a.d === b.d && low(a.p) === low(b.p);
const included = f => !!seen && seen.d === f.d && includes.some(p => low(p) === low(f.p));
const last = p => p.slice(p.lastIndexOf('/') + 1), suite = p => p.split('/')[0], skin = p => /\.ini$/i.test(p);
function make(tag, words, kind) { const x = document.createElement(tag); if (words) x.textContent = words; if (kind) x.className = kind; return x; }

$('login').onsubmit = async e => {
  e.preventDefault();
  try { await call('login', { code: $('code').value.replace(/\D/g, '') }); begin(); }
  catch (x) { $('wrong').textContent = x.status ? x.message : 'The phone doesn’t answer. Is it still on there?'; $('code').select(); }
};

async function begin() {
  const o = await call('list');
  $('login').hidden = true; $('app').hidden = false;
  schemes = o.schemes; scheme = o.scheme;
  if (!panes.length) new Pane();
  panes.forEach(p => p.look()); tree(o.folders); use(o.active); blank(); picture();
}
async function again() { const o = await call('list'); tree(o.folders); use(o.active); }

/** A question in the middle of the page. fill puts more into it; the answer is the pressed button's, or null. */
function ask(title, fill, ...buttons) {
  return new Promise(done => {
    const d = make('dialog'), f = make('form'), row = make('div', '', 'row');
    f.method = 'dialog'; f.append(make('h2', title));
    fill(f);
    const no = make('button', 'Cancel'); no.type = 'button'; no.onclick = () => d.close(''); row.append(no);
    for (const [words, answer, main] of buttons) { const b = make('button', words, main ? 'main' : ''); b.value = answer; row.append(b); }
    f.append(row); d.append(f); document.body.append(d);
    d.onclose = () => { d.remove(); done(d.returnValue || null); };
    d.showModal(); row.lastChild.focus();
  });
}

// ---- the files

function tree(all) {
  folders = all; using = null;
  const nav = $('tree'), was = left || opened();
  nav.textContent = '';
  folders.forEach((f, d) => { if (folders.length > 1) nav.append(make('h2', f.name)); branch(nav, f.files, d, '', was); });
  mark();
}
const opened = () => new Set([...$('tree').querySelectorAll('details[open]')].map(d => d.dataset.at));

/** The skins in use, by file, and where each one is. using: what is marked now. left: what was open before only those showed, or null. */
let using = null, left = null;
function use(o) {
  const key = JSON.stringify(o);
  if (key === using) return;
  using = key;
  const at = new Map(Object.entries(o).map(([k, v]) => [low(k), v])), nav = $('tree');
  for (const r of nav.querySelectorAll('.row')) {
    const s = at.get(low(r.dataset.at)), b = r.firstChild;
    r.classList.toggle('on', !!s);
    if (s) { b.dataset.on = b.title = s; } else { delete b.dataset.on; b.title = ''; }
  }
  for (const d of nav.querySelectorAll('details')) {
    const n = d.querySelectorAll('.on').length;
    d.classList.toggle('has', n > 0); d.firstChild.title = n ? n + ' active' : '';
    if (left && n) d.open = true;
  }
  only();
}
function only() {
  const nav = $('tree'), on = !!left;
  nav.classList.toggle('only', on); $('active').setAttribute('aria-pressed', on);
  // the name of a skins folder goes with what is in it
  for (const h of nav.querySelectorAll('h2')) { let any = false; for (let x = h.nextElementSibling; x && x.tagName !== 'H2'; x = x.nextElementSibling) any = any || x.classList.contains('has'); h.hidden = on && !any; }
  $('idle').hidden = !on || !!nav.querySelector('.on');
}
$('active').onclick = () => {
  const nav = $('tree');
  if (left) { for (const d of nav.querySelectorAll('details')) d.open = left.has(d.dataset.at); left = null; }
  else { left = opened(); for (const d of nav.querySelectorAll('.has')) d.open = true; }
  only();
};

function branch(to, files, d, at, was) {
  const dirs = new Map(), here = [];
  for (const p of files) { const i = p.indexOf('/'); if (i < 0) here.push(p); else { const n = p.slice(0, i); if (!dirs.has(n)) dirs.set(n, []); dirs.get(n).push(p.slice(i + 1)); } }
  for (const [n, l] of dirs) {
    const x = make('details');
    x.dataset.at = d + '/' + at + n; x.open = was.has(x.dataset.at) || panes.some(p => p.file && p.file.d === d && p.file.p.startsWith(at + n + '/'));
    x.append(make('summary', n)); branch(x, l, d, at + n + '/', was); to.append(x);
  }
  for (const n of here) {
    const r = make('div', '', 'row'), b = make('button', n, 'open'), k = make('button', '', 'next'), f = { d, p: at + n };
    r.dataset.at = d + '/' + at + n; k.title = 'Open next to the other file'; k.setAttribute('aria-label', 'Open ' + n + ' next to the other file');
    b.onclick = e => pick(f, e.ctrlKey || e.metaKey ? beside() : active); b.onauxclick = e => { if (e.button === 1) pick(f, beside()); }; k.onclick = () => pick(f, beside());
    r.append(b, k); to.append(r);
  }
}
function mark() { for (const r of document.querySelectorAll('nav .row')) r.classList.toggle('now', panes.some(p => p.file && low(r.dataset.at) === low(p.file.d + '/' + p.file.p))); }

/** The pane that isn't in use, a new one if there is only one with a file. */
const beside = () => !active || !active.file ? active : panes.find(p => p !== active) || new Pane();

async function pick(f, to) {
  const there = panes.find(p => same(p.file, f));
  if (there) { there.text.focus(); return there; }
  if (to.changed() && !confirm('Leave ' + to.file.p + ' without saving?')) return null;
  try { const o = await call('file?' + where(f)); to.open(f, o); } catch (e) { if (!to.file && panes.length > 1) to.close(); problem(e); return null; }
  state(''); mark();
  for (let x = document.querySelector('nav .now[data-at="' + CSS.escape(f.d + '/' + f.p) + '"]'); x; x = x.parentElement) if (x.tagName === 'DETAILS') x.open = true;
  if (skin(f.p) && !included(f)) see(f);
  else {
    // a file that skins include: the skin seen last stays, to see what a change does to it
    try { to.users = (await call('users?' + where(f))).files; } catch (e) { to.users = []; }
    to.link();
    if (seen && (seen.d !== f.d || low(suite(seen.p)) !== low(suite(f.p)))) see(null);
    if (!seen && to.users.length && same(to.file, f)) see({ d: f.d, p: to.users[0] });
  }
  return to;
}
function see(f) {
  if (same(f, seen)) { picture(); return; }
  seen = f; includes = []; blank(); picture();
}
function blank() {
  $('download').disabled = !seen; $('picture').hidden = true; $('none').hidden = false; $('size').textContent = ''; $('log').textContent = '';
  $('none').textContent = seen ? 'One moment' : active && active.file ? 'No skin uses this file' : 'Pick a skin on the left, or drop skins here: .rmskin, .zip, files or folders';
}

class Pane {
  constructor() {
    const x = $('pane').content.cloneNode(true).firstElementChild, q = n => x.querySelector('.' + n);
    this.box = x; this.file = null; this.saved = ''; this.busy = false; this.rows = []; this.users = null; this.asking = null;
    for (const n of ['name', 'font', 'save', 'close', 'links', 'edit', 'lines', 'paint', 'text']) this[n + (n === 'save' || n === 'close' || n === 'font' ? 'Button' : '')] = q(n);
    this.text.addEventListener('scroll', () => this.move());
    this.text.addEventListener('input', () => { this.show(); this.sync(); });
    this.text.addEventListener('focus', () => this.enter());
    this.fontButton.onclick = () => this.font(); this.saveButton.onclick = () => this.save(); this.closeButton.onclick = () => this.close();
    $('panes').append(x); panes.push(this); if (!active) active = this;
    this.sync(); this.look(); sides();
  }
  enter() {
    active = this; sides();
    if (this.file && skin(this.file.p) && !same(this.file, seen) && !included(this.file)) see(this.file);
  }
  open(f, o) {
    this.file = { d: f.d, p: f.p, stamp: o.stamp }; this.saved = o.text; this.users = null;
    const t = this.text;
    t.value = o.text; t.disabled = false; t.scrollTop = t.scrollLeft = 0; t.setSelectionRange(0, 0);
    this.name.textContent = ''; this.name.title = f.p; this.name.append(make('b', last(f.p)), make('span', f.p.slice(0, f.p.lastIndexOf('/')))); this.rows = []; this.paint.textContent = ''; this.show(); this.link(); this.sync(); active = this; sides();
  }
  close() {
    if (this.changed() && !confirm('Close ' + this.file.p + ' without saving?')) return;
    if (panes.length > 1) { this.box.remove(); panes = panes.filter(p => p !== this); active = panes[0]; }
    else { this.file = null; this.saved = this.text.value = ''; this.text.disabled = true; this.name.textContent = ''; this.rows = []; this.paint.textContent = this.lines.textContent = ''; this.users = null; this.link(); }
    active.sync(); sides(); mark();
    if (active.file && skin(active.file.p)) see(active.file); else if (!active.file) see(null);
  }
  changed() { return !!this.file && this.text.value !== this.saved; }
  sync() {
    const c = this.changed();
    this.fontButton.disabled = !this.file; this.saveButton.disabled = !c; this.box.classList.toggle('changed', c);
    document.title = (panes.some(p => p.changed()) ? '• ' : '') + (active && active.file ? last(active.file.p) : 'Drizzle');
  }
  /** What the skin includes, or which skins include the file. Each opens next to it. */
  link() {
    const f = this.file, own = f && same(f, seen), l = own ? includes : f && this.users || [], box = this.links;
    const key = f ? own + f.p + l.join('|') : '';
    if (box.dataset.key === key) return;
    box.dataset.key = key; box.textContent = ''; box.hidden = !l.length;
    if (!l.length) return;
    box.append(make('span', own ? 'Includes' : 'Used by'));
    for (const p of l) { const b = make('button', suite(p) === suite(f.p) ? p.slice(suite(p).length + 1) : p); b.title = 'Open it next to this file'; b.onclick = () => { active = this; pick({ d: f.d, p }, beside()); }; box.append(b); }
  }
  async save(force) {
    if (!this.file || this.busy || !this.changed() && !force) return;
    this.busy = true;
    const now = this.text.value, f = this.file;
    try { f.stamp = (await call('save', { d: f.d, p: f.p, text: now, stamp: f.stamp, force: !!force })).stamp; if (this.file === f) this.saved = now; state('Saved ' + last(f.p) + ' at ' + new Date().toLocaleTimeString()); }
    catch (e) {
      this.busy = false;
      if (e.status === 409) { if (confirm(last(f.p) + ' was changed on the phone. Save yours over it?')) return this.save(true); } else problem(e);
    }
    this.busy = false; this.sync(); picture();
  }

  /** Puts a font's name where the caret is: in place of the one in this line, or as a new line below. */
  async font() {
    const t = this.text, s = t.value, caret = t.selectionStart, from = s.lastIndexOf('\n', caret - 1) + 1;
    let to = s.indexOf('\n', caret); if (to < 0) to = s.length;
    const line = s.slice(from, to), m = /^(\s*(?:FontFace\d*\s*=|InlineSetting\d*\s*=\s*Face\s*\|)\s*)(.*?)\s*$/i.exec(line) || /^(\s*(?!Font(?:Size|Color|Weight|Effect)|LocalFont)[^=;[\]]*(?:font|face)[^=;]*=\s*)((?!\d)[^[(]*?)\s*$/i.exec(line);
    let a = to, b = to, now = '', put = (from === to ? '' : '\n') + 'FontFace=';
    if (m) {
      a = from + m[1].length; now = m[2]; b = a + now.length; put = '';
      // FontFace=#Font# gets it where the variable is set, if that is in this file
      const v = /^#([^#]+)#$/.exec(now), w = v && new RegExp('^[ \\t]*' + v[1].replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '[ \\t]*=[ \\t]*(.*?)[ \\t]*$', 'im').exec(s);
      if (w) { now = w[1]; b = w.index + w[0].trimEnd().length; a = b - now.length; }
    }
    const name = await chooseFont(this.file, now);
    if (!name || t.value !== s) return;
    t.focus(); t.setSelectionRange(a, b);
    // this way Ctrl+Z takes it back
    if (!document.execCommand('insertText', false, put + name)) { t.setRangeText(put + name, a, b, 'end'); t.dispatchEvent(new Event('input')); }
  }

  // the text and its colors: the phone colors each line, and equal lines only once
  show() {
    const rows = this.rows, paint = this.paint, lines = this.text.value.split('\n');
    let a = 0, b = 0;
    while (a < lines.length && a < rows.length && lines[a] === rows[a]) a++;
    while (b < lines.length - a && b < rows.length - a && lines[lines.length - 1 - b] === rows[rows.length - 1 - b]) b++;
    for (let i = a; i < rows.length - b; i++) paint.children[a].remove();
    const f = document.createDocumentFragment();
    for (let i = a; i < lines.length - b; i++) { const d = document.createElement('div'); fill(d, lines[i]); f.append(d); }
    paint.insertBefore(f, paint.children[a] || null);
    if (lines.length !== rows.length) { let n = ''; for (let i = 1; i <= lines.length; i++) n += i + '\n'; this.lines.textContent = n; }
    this.rows = lines; this.move(); this.color();
  }
  color() {
    clearTimeout(this.asking);
    this.asking = setTimeout(async () => {
      const need = [...new Set(this.rows.filter(l => l && !known.has(l)))].slice(0, 4000);
      if (!need.length) return;
      try { const o = await call('colors', { lines: need }); if (known.size > 40000) known.clear(); need.forEach((l, i) => known.set(l, o.styles[i])); } catch (e) { return; }
      const fresh = new Set(need);
      this.rows.forEach((l, i) => { if (fresh.has(l) && this.paint.children[i]) fill(this.paint.children[i], l); });
      this.color();
    }, 120);
  }
  look() {
    const c = schemes[scheme];
    if (!c) return;
    this.edit.style.background = this.lines.style.background = c.back; this.text.style.caretColor = c.color[0];
    this.rows.forEach((l, i) => fill(this.paint.children[i], l));
  }
  move() { this.paint.style.transform = 'translate(' + -this.text.scrollLeft + 'px,' + -this.text.scrollTop + 'px)'; this.lines.scrollTop = this.text.scrollTop; }
  go(i) {
    let at = 0; for (let k = 0; k < i; k++) at += this.rows[k].length + 1;
    this.text.focus(); this.text.setSelectionRange(at, at + this.rows[i].length); this.text.scrollTop = Math.max(0, i * 20 - 80);
  }
}
function sides() { $('panes').classList.toggle('two', panes.length > 1); for (const p of panes) { p.box.classList.toggle('active', p === active); p.closeButton.hidden = !p.file && panes.length < 2; } }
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
$('colors').onclick = () => { scheme = (scheme + 1) % schemes.length; panes.forEach(p => p.look()); };
addEventListener('keydown', e => { if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 's') { e.preventDefault(); if (active) active.save(); } });
addEventListener('beforeunload', e => { if (panes.some(p => p.changed())) e.preventDefault(); });

const here = () => active && active.file || seen, folder = () => here() ? here().p.slice(0, here().p.lastIndexOf('/') + 1) : '';
$('fresh').onclick = async () => {
  const p = prompt('Folder and name of the new file. A skin is an .ini file in a folder of its own.', folder() || 'Mine/Skin/Skin.ini');
  if (!p) return;
  try { const f = { d: here() ? here().d : 0, p: p.trim().replace(/\\/g, '/') }; await call('new', f); await again(); await pick(f, active); } catch (e) { problem(e); }
};

// ---- fonts: the phone draws their names, as this PC doesn't have them

const letters = new Map();
async function chooseFont(f, now) {
  let all, name = null;
  try { all = (await call('fonts?' + where(f))).fonts; } catch (e) { problem(e); return null; }
  await ask('Choose a font', x => {
    const find = make('input'), list = make('div', '', 'fonts'), rows = [], need = new Set();
    find.placeholder = 'Find a font'; find.setAttribute('aria-label', 'Find a font'); x.classList.add('tall'); x.append(find, list);
    let head = null, busy = false; const heads = [];
    const key = n => f.d + '/' + suite(f.p) + '/' + n;
    const draw = async () => {
      if (busy) return;
      busy = true;
      while (need.size) {
        const some = [...need].slice(0, 12); some.forEach(r => need.delete(r));
        try { const o = await call('letters', { d: f.d, p: f.p, names: some.map(r => r.font.name) }); some.forEach((r, i) => { letters.set(key(r.font.name), o.letters[i]); show(r); }); } catch (e) { break; }
      }
      busy = false;
    };
    const show = r => { const l = letters.get(key(r.font.name)); if (l) { const i = make('img'); i.alt = ''; i.src = 'data:image/png;base64,' + l; r.firstChild.replaceWith(i); } };
    const seen = new IntersectionObserver(l => { for (const e of l) if (e.isIntersecting) { seen.unobserve(e.target); if (letters.has(key(e.target.font.name))) show(e.target); else if (e.target.font.latin) need.add(e.target); } draw(); }, { root: list, rootMargin: '200px' });
    for (const o of all) {
      if (!head || head.where !== o.where) {
        const h = head = make('button', '', 'part'); h.type = 'button'; h.where = o.where; h.count = 0;
        // Android's own are many and much alike, so they start folded
        const k = 'fonts ' + o.where; h.open = o.where !== 'On the phone';
        try { h.open = (localStorage.getItem(k) || (h.open ? 'open' : 'folded')) === 'open'; } catch (e) { /* as at first */ }
        h.onclick = () => { if (find.value.trim()) return; h.open = !h.open; try { localStorage.setItem(k, h.open ? 'open' : 'folded'); } catch (e) { /* for now only */ } fill(); };
        heads.push(h); list.append(h);
      }
      const r = make('button', '', o.name.toLowerCase() === now.toLowerCase() ? 'now' : ''); r.type = 'button'; r.font = o;
      r.append(make('b', o.latin ? '' : o.name), make('small', o.name + (o.latin ? '' : ', has no Latin letters')));
      r.onclick = () => { name = o.name; x.closest('dialog').close('yes'); };
      rows.push(r); list.append(r); seen.observe(r);
    }
    const none = make('p', 'No font has this in its name', 'soft'); none.hidden = true; list.append(none);
    const fill = () => {
      const w = find.value.trim().toLowerCase();
      for (const h of heads) {
        const mine = rows.filter(r => r.font.where === h.where), found = mine.filter(r => r.font.name.toLowerCase().includes(w)), open = w !== '' || h.open, on = found.find(r => r.className === 'now');
        for (const r of mine) r.hidden = !open || !found.includes(r);
        h.hidden = !found.length; h.count = found.length; h.setAttribute('aria-expanded', open);
        h.replaceChildren(make('span', h.where), make('small', (on && !open ? on.font.name + ', chosen now \u2003' : '') + found.length));
      }
      none.hidden = heads.some(h => h.count);
    };
    find.oninput = fill; fill();
    find.onkeydown = e => { if (e.key === 'Enter') { e.preventDefault(); const r = rows.find(r => !r.hidden); if (r) r.click(); } };
    setTimeout(() => { const r = list.querySelector('.now'); if (r && !r.hidden) r.scrollIntoView({ block: 'center' }); find.focus(); });
  });
  return name;
}

// ---- skins to the PC

$('download').onclick = async () => {
  const f = seen, own = f.p.slice(0, f.p.lastIndexOf('/')), s = suite(f.p);
  const alone = own === s || !folders[f.d].files.some(p => skin(p) && p.startsWith(s + '/') && !p.startsWith(own + '/'));
  const what = await ask('Download ' + (alone ? s : last(own)), x => {
    x.append(make('p', 'A .rmskin package for Drizzle and Rainmeter, with the skin’s folder, its suite’s @Resources and what else it includes.'));
    x.append(make('p', 'Skins can hold private things, like your city or a key. Look before you share it.', 'soft'));
    if (panes.some(p => p.changed())) x.append(make('p', 'What you haven’t saved isn’t in it.', 'warn'));
  }, ...alone ? [['Download', 'all', true]] : [['All of ' + s, 'all'], ['Only ' + last(own), 'one', true]]);
  if (!what) return;
  state('One moment');
  try {
    const b = await call('download?' + (what === 'all' ? 'all=1&' : '') + where(f)), a = make('a'), name = (what === 'all' ? s : last(own)) + '.rmskin';
    a.href = URL.createObjectURL(b); a.download = name; document.body.append(a); a.click(); a.remove(); setTimeout(() => URL.revokeObjectURL(a.href), 60000);
    state('Downloaded ' + name);
  } catch (e) { problem(e); }
};

// ---- skins from the PC: packages are installed, other files go into a folder

$('upload').onclick = () => $('file').click();
$('file').onchange = () => { const l = [...$('file').files].map(f => ({ p: f.name, f })); $('file').value = ''; take(l, here() ? here().d : 0, null); };

async function take(all, d, to) {
  const packed = f => /\.(rmskin|zip)$/i.test(f.p) && !f.p.includes('/'), rest = all.filter(f => !packed(f));
  try { for (const f of all.filter(packed)) await unpack(f.f); if (rest.length) await add(rest, d, to); } catch (e) { problem(e); }
}

async function unpack(f) {
  state('Sending ' + f.name);
  const o = await call('upload?name=' + encodeURIComponent(f.name), f, true), boxes = [];
  state('');
  const yes = await ask('Install ' + (o.name || f.name) + '?', x => {
    const about = (o.author ? 'By ' + o.author : '') + (o.version ? (o.author ? ', version ' : 'Version ') + o.version : '');
    if (about) x.append(make('p', about, 'soft'));
    for (const p of o.parts) {
      const l = make('label'), b = make('input'); b.type = 'checkbox'; b.checked = true; boxes.push([b, p]);
      l.append(b, (p.layout ? 'Layout: ' : '') + p.name); if (p.note) l.append(make('small', p.note)); x.append(l);
    }
    if (o.plugins.length) x.append(make('p', 'Plugins are Windows programs and stay out: ' + o.plugins.join(', '), 'warn'));
  }, ['Install', 'yes', true]);
  const some = layout => yes ? boxes.filter(([b, p]) => b.checked && !!p.layout === layout).map(([, p]) => p.name) : [];
  if (yes) state('Installing');
  const r = await call('install', { id: o.id, skins: some(false), layouts: some(true) });
  if (!r.skins) { state(''); return; }
  await again(); await reread();
  state('Installed ' + [...r.skins, ...some(true).map(n => 'the layout ' + n)].join(', '));
  const at = r.open && folders[r.d].files.find(p => p.toLowerCase() === r.open.toLowerCase()) || folders[r.d].files.find(p => skin(p) && r.skins.some(s => suite(p).toLowerCase() === s.toLowerCase()));
  if (at && !active.changed()) { const s = $('state').textContent; await pick({ d: r.d, p: at }, active); state(s); }
}

async function add(files, d, to) {
  // a folder with skins is most likely a suite, single files belong to what is open
  if (files.every(f => /^skins\//i.test(f.p))) files.forEach(f => f.p = f.p.slice(6));
  if (to === null) to = files.some(f => f.p.includes('/')) ? '' : folder() || 'Mine/@Resources/';
  let target = to, found = [];
  const paths = () => files.map(f => target + f.p);
  const yes = await ask(files.length === 1 ? 'Add ' + last(files[0].p) + '?' : 'Add ' + files.length + ' files?', x => {
    const l = make('label', 'Into the folder'), i = make('input'), out = make('div', '', 'soft');
    let wait = null, turn = 0;
    i.value = to; i.placeholder = 'The skins folder itself'; l.className = 'field'; l.append(i); x.append(l, out);
    const check = async () => {
      const my = ++turn; found = [];
      target = i.value.trim().replace(/\\/g, '/').replace(/^\/+|\/+$/g, ''); if (target) target += '/';
      let o; try { o = await call('there', { d, files: paths() }); } catch (e) { out.textContent = e.message; return; }
      if (my !== turn) return;
      found = o.files; out.textContent = '';
      const over = files.filter((f, k) => found[k] && found[k].there), no = files.filter((f, k) => !found[k] || found[k].no);
      const say = (n, words, kind) => { if (n.length) out.append(make('p', words + ': ' + n.slice(0, 8).map(f => f.p).join(', ') + (n.length > 8 ? ' and ' + (n.length - 8) + ' more' : ''), kind)); };
      say(over, 'Takes the place of yours', 'warn'); say(no, 'Stays out, ' + (found[files.indexOf(no[0])] || { no: 'too many files' }).no.replace(/^./, c => c.toLowerCase()), 'warn');
      if (!over.length && !no.length) out.append(make('p', 'Nothing there has the same name.'));
    };
    i.oninput = () => { clearTimeout(wait); wait = setTimeout(check, 300); }; check();
  }, ['Add', 'yes', true]);
  if (!yes) return;
  if (!found.length) found = (await call('there', { d, files: paths() })).files;
  const go = files.filter((f, k) => found[k] && !found[k].no);
  let n = 0;
  try { for (const f of go) { state('Adding ' + ++n + ' of ' + go.length); await call('add?force=1&more=1&' + where({ d, p: target + f.p }), f.f, true); } }
  finally { await call('refresh', {}); await again(); await reread(); }
  state(go.length ? 'Added ' + (go.length === 1 ? last(go[0].p) : go.length + ' files') : 'Nothing was added');
  const s = go.map(f => target + f.p).find(skin);
  if (s && (!active.file || files.some(f => f.p.includes('/'))) && !active.changed()) { const was = $('state').textContent; await pick({ d, p: s }, active); state(was); } else picture();
}
/** Open files that something else took the place of. */
async function reread() {
  for (const p of panes) if (p.file && !p.changed()) try { const o = await call('file?' + where(p.file)); if (o.stamp !== p.file.stamp) { const a = active; p.open(p.file, o); active = a; } } catch (e) { /* it is gone, and saving brings it back */ }
}

let over = null;
function aim(e) { const x = e.target.closest ? e.target.closest('nav details') : null; if (over !== x) { if (over) over.classList.remove('aim'); over = x; if (x) x.classList.add('aim'); } }
function leave() { document.body.classList.remove('drop'); if (over) over.classList.remove('aim'); over = null; }
const files = e => !$('app').hidden && !document.querySelector('dialog') && [...e.dataTransfer.types].includes('Files');
addEventListener('dragover', e => { if (files(e)) { e.preventDefault(); e.dataTransfer.dropEffect = 'copy'; document.body.classList.add('drop'); aim(e); } });
addEventListener('dragleave', e => { if (!e.relatedTarget) leave(); });
addEventListener('drop', async e => {
  if (!files(e)) return;
  e.preventDefault();
  const at = over ? over.dataset.at : null, entries = [...e.dataTransfer.items].map(i => i.webkitGetAsEntry && i.webkitGetAsEntry()).filter(Boolean), l = [];
  leave();
  try { for (const x of entries) await inside(x, '', l); } catch (x) { state('The browser can’t read these files'); return; }
  const cut = at ? at.indexOf('/') : 0;
  take(l, at ? +at.slice(0, cut) : here() ? here().d : 0, at ? at.slice(cut + 1) + '/' : null);
});
async function inside(x, at, to) {
  if (to.length >= 5000 || x.name.startsWith('.')) return;
  if (x.isFile) { to.push({ p: at + x.name, f: await new Promise((ok, no) => x.file(ok, no)) }); return; }
  const r = x.createReader();
  // it gives them in parts
  for (let l; (l = await new Promise((ok, no) => r.readEntries(ok, no))).length;) for (const y of l) await inside(y, at + x.name + '/', to);
}

// ---- the skin, once a second while this page is in front

let waiting = null, turn = 0;
async function picture() {
  clearTimeout(waiting);
  const f = seen, my = ++turn;
  if (!f) {
    // nothing to draw yet, but what is in use may change on the phone
    if (!document.hidden && !$('app').hidden) try { const o = await call('active'); if (my === turn) use(o.active); } catch (e) { problem(e); }
    if (my === turn) waiting = setTimeout(picture, away ? 4000 : 2000);
    return;
  }
  if (!document.hidden) try {
    const o = await call('look?' + where(f));
    if (my !== turn) return;
    use(o.active);
    if (o.png) { $('picture').src = 'data:image/png;base64,' + o.png; $('picture').style.width = o.w + 'px'; $('picture').hidden = false; $('none').hidden = true; $('size').textContent = last(f.p) + ', ' + o.w + ' × ' + o.h + ' pixels' + (o.on ? ', also on ' + o.on : ''); }
    else { $('picture').hidden = true; $('none').hidden = false; $('none').textContent = o.error || 'There is nothing to draw in it'; $('size').textContent = ''; }
    includes = o.includes; panes.forEach(p => p.link());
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
async function go(section) {
  const at = rows => rows.findIndex(r => r.trim().toLowerCase() === '[' + section.toLowerCase() + ']'), f = seen;
  for (const p of [...panes].sort((a, b) => same(b.file, f) - same(a.file, f))) { const i = at(p.rows); if (i >= 0) { p.go(i); return; } }
  // in the skin itself or in a file it includes
  for (const p of [f.p, ...includes]) try {
    if (at((await call('file?' + where({ d: f.d, p }))).text.split('\n')) < 0) continue;
    const x = await pick({ d: f.d, p }, beside()); if (x) x.go(at(x.rows));
    return;
  } catch (e) { problem(e); return; }
  state('There is no [' + section + ']');
}

begin().catch(() => { });

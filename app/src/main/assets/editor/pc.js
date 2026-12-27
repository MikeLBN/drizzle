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
  if (!manual) call('manual.json').then(i => { manual = new Manual(i); }).catch(() => { });
  $('login').hidden = true; $('app').hidden = false;
  schemes = o.schemes; scheme = o.scheme;
  if (!panes.length) new Pane();
  panes.forEach(p => p.look()); tree(o.folders); use(o.active); blank(); browse(0, ''); picture();
}
async function again() { const o = await call('list'); tree(o.folders); use(o.active); listing(); }

/** A question in the middle of the page. fill puts more into it; the answer is the pressed button's, or null. */
function ask(title, fill, ...buttons) {
  return new Promise(done => {
    const d = make('dialog'), f = make('form'), row = make('div', '', 'row');
    f.method = 'dialog'; f.append(make('h2', title));
    fill(f);
    const no = make('button', buttons.length ? 'Cancel' : 'Close'); no.type = 'button'; no.onclick = () => d.close(''); row.append(no);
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
function mark() { for (const r of document.querySelectorAll('.row[data-at]')) r.classList.toggle('now', panes.some(p => p.file && low(r.dataset.at) === low(p.file.d + '/' + p.file.p))); }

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
  seen = f; includes = []; view = null; blank(); picture();
  if (f) browse(f.d, up(f.p));
}
const up = p => p.includes('/') ? p.slice(0, p.lastIndexOf('/')) : '';
/** Without a picture there is nothing to zoom, but the skin can still start anew. */
function drawn(yes) { $('picture').hidden = $('less').hidden = $('fit').hidden = $('more').hidden = !yes; $('none').hidden = yes; }
function blank() {
  $('download').disabled = !seen; $('zoom').hidden = !seen; drawn(false); $('size').textContent = ''; $('log').textContent = '';
  $('none').textContent = seen ? 'One moment' : active && active.file ? 'No skin uses this file' : 'Pick a skin on the left, or drop skins here: .rmskin, .zip, files or folders';
}

/** What is folded, by file, as long as the page is open. */
const shut = new Map(), findable = 'onbeforematch' in document.body;
class Pane {
  constructor() {
    const x = $('pane').content.cloneNode(true).firstElementChild, q = n => x.querySelector('.' + n);
    this.box = x; this.file = null; this.saved = ''; this.busy = false; this.rows = []; this.users = null; this.asking = null; this.code = new Folds(''); this.was = null; this.shown = []; this.about = null; this.resting = null; this.frame = 0; this.refs = null;
    for (const n of ['name', 'all', 'font', 'save', 'close', 'links', 'edit', 'lines', 'paint', 'text', 'ask', 'color', 'spots']) this[n + (/save|close|font|all|color/.test(n) ? 'Button' : '')] = q(n);
    this.text.addEventListener('scroll', () => { this.move(); this.ask.hidden = true; });
    // a rest of the mouse on a word that the manual knows shows the button for it, above the line
    this.text.addEventListener('mousemove', e => {
      const r = this.text.getBoundingClientRect(), x = e.clientX - r.left, y = e.clientY - r.top;
      clearTimeout(this.resting);
      if (e.buttons) { this.ask.hidden = true; return; }
      this.resting = setTimeout(() => this.offer(this.under(x, y)), this.ask.hidden ? 160 : 280);
    });
    this.text.addEventListener('mouseleave', () => { clearTimeout(this.resting); this.resting = setTimeout(() => this.offer(null), 400); });
    this.text.addEventListener('mousedown', () => { clearTimeout(this.resting); this.ask.hidden = true; });
    this.ask.onmouseenter = () => clearTimeout(this.resting);
    this.ask.onmouseleave = () => { this.resting = setTimeout(() => this.offer(null), 280); };
    this.ask.onclick = () => { const a = this.about; this.ask.hidden = true; if (a) explain(a, this); };
    this.text.addEventListener('beforeinput', e => {
      if (/^history/.test(e.inputType)) { e.preventDefault(); this.step(e.inputType === 'historyUndo'); return; }
      this.was = [this.text.selectionStart, this.text.selectionEnd];
    });
    this.text.addEventListener('input', e => {
      const [s, end] = this.was || [null, null], to = this.code.typed(this.text.value, s, end, e.inputType);
      this.was = null;
      // while letters are being composed the box is left alone
      this.show(to, to, e.isComposing); this.sync();
    });
    this.text.addEventListener('compositionend', () => { if (this.text.value !== this.code.view()) this.show(...this.selection()); });
    this.text.addEventListener('keydown', e => this.key(e));
    for (const n of ['copy', 'cut']) this.text.addEventListener(n, e => {
      const t = this.text, [x, y] = this.code.range(t.selectionStart, t.selectionEnd);
      if (y - x === t.selectionEnd - t.selectionStart) return;
      // with the lines that are folded in it
      e.preventDefault(); e.clipboardData.setData('text/plain', this.code.full.slice(x, y));
      if (n === 'cut') this.put(x, y, '');
    });
    this.text.addEventListener('dragstart', e => { const t = this.text, [x, y] = this.code.range(t.selectionStart, t.selectionEnd); if (y - x !== t.selectionEnd - t.selectionStart) e.preventDefault(); });
    this.lines.onclick = e => { const i = [...this.lines.children].indexOf(e.target), s = this.code.sections().find(k => k.line === i); if (s) this.fold(() => this.code.toggle(s)); };
    this.colorButton.onclick = () => this.at('color');
    new ResizeObserver(() => this.dots()).observe(this.text);
    this.spots.addEventListener('wheel', e => { this.text.scrollTop += e.deltaY * (e.deltaMode ? 20 : 1); });
    this.allButton.onclick = () => this.fold(() => { const c = this.code; if (c.folded().length) c.set(true, c.sections()); else c.set(false, c.sections()); }, true);
    // the browser's search found something in a folded section
    this.paint.addEventListener('beforematch', e => { const i = [...this.paint.children].indexOf(e.target.closest('.paint>div')); if (i >= 0) this.fold(() => { const at = this.start(i); this.code.reveal(at, at + 1); }); });
    const box = this.paint.parentElement; box.addEventListener('scroll', () => { const y = box.scrollTop, x = box.scrollLeft; if (y || x) { box.scrollTop = box.scrollLeft = 0; this.text.scrollTop += y; this.text.scrollLeft += x; } });
    this.text.addEventListener('focus', () => this.enter());
    this.fontButton.onclick = () => this.at('font'); this.saveButton.onclick = () => this.save(); this.closeButton.onclick = () => this.close();
    $('panes').append(x); panes.push(this); if (!active) active = this;
    this.sync(); this.look(); sides();
  }
  enter() {
    active = this; sides();
    if (this.file && skin(this.file.p) && !same(this.file, seen) && !included(this.file)) see(this.file);
  }
  open(f, o) {
    this.file = { d: f.d, p: f.p, stamp: o.stamp }; this.saved = o.text.replace(/\r\n?/g, '\n'); this.users = null;
    const t = this.text;
    this.code = new Folds(this.saved); this.code.fold(shut.get(this.key0()) || []);
    t.value = this.code.view(); t.disabled = false; t.scrollTop = t.scrollLeft = 0; t.setSelectionRange(0, 0);
    this.name.textContent = ''; this.name.title = f.p; this.name.append(make('b', last(f.p)), make('span', f.p.slice(0, f.p.lastIndexOf('/')))); this.rows = []; this.paint.textContent = ''; this.show(); this.link(); this.sync(); active = this; sides();
  }
  close() {
    if (this.changed() && !confirm('Close ' + this.file.p + ' without saving?')) return;
    if (panes.length > 1) { this.box.remove(); panes = panes.filter(p => p !== this); active = panes[0]; }
    else { this.file = null; this.saved = this.text.value = ''; this.code = new Folds(''); this.text.disabled = true; this.name.textContent = ''; this.rows = []; this.paint.textContent = this.lines.textContent = ''; this.allButton.disabled = true; this.users = null; this.link(); }
    active.sync(); sides(); mark();
    if (active.file && skin(active.file.p)) see(active.file); else if (!active.file) see(null);
  }
  changed() { return !!this.file && this.code.full !== this.saved; }
  sync() {
    const c = this.changed();
    this.fontButton.disabled = this.colorButton.disabled = !this.file; this.saveButton.disabled = !c; this.box.classList.toggle('changed', c);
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
    const now = this.code.full, f = this.file;
    try { f.stamp = (await call('save', { d: f.d, p: f.p, text: now, stamp: f.stamp, force: !!force })).stamp; if (this.file === f) this.saved = now; state('Saved ' + last(f.p) + ' at ' + new Date().toLocaleTimeString()); }
    catch (e) {
      this.busy = false;
      if (e.status === 409) { if (confirm(last(f.p) + ' was changed on the phone. Save yours over it?')) return this.save(true); } else problem(e);
    }
    this.busy = false; this.sync(); picture(); gather();
  }

  /** The font or color at the caret, or what it can change where there is none. */
  async at(kind) {
    shutCard();
    if (seen) await gather();
    if (!this.file) return;
    const [x, y] = this.selection(), before = this.code.full.slice(0, x), i = before.split('\n').length - 1, col = x - before.lastIndexOf('\n') - 1, l = this.skinRefs().at(kind, this.skinRefs().files[0], i, col, Math.min(this.rows[i].length, col + y - x));
    if (kind === 'font') { const got = await chooseFont(this.file, l); if (got) change(got.choice.apply(got.name), this); return; }
    this.near(x); pickColor(l, { line: i, row: this.shown.indexOf(i), from: col }, this);
  }
  /** The fonts and colors of the skin that this file belongs to, with what the open files say now. */
  skinRefs() {
    const f = this.file, part = !!told && told.d === f.d && told.files.some(x => low(x.p) === low(f.p)), open = panes.filter(p => p.file && p.file.d === f.d);
    const files = part ? told.files.map(x => ({ p: x.p, rows: (open.find(p => low(p.file.p) === low(x.p)) || x).rows })) : open.map(p => ({ p: p.file.p, rows: p.rows }));
    files.sort((a, b) => (low(b.p) === low(f.p)) - (low(a.p) === low(f.p)));
    const key = [part && told.from, named, ...files.map(x => x.rows)];
    if (!this.refs || key.length !== this.refs.key.length || key.some((k, i) => k !== this.refs.key[i])) { this.refs = new Refs(files, part ? told.from : {}, named); this.refs.key = key; }
    return this.refs;
  }

  // folding: the box holds what shows, this.code the whole file
  key0() { return low(this.file.d + '/' + this.file.p); }
  selection() { const t = this.text; return [this.code.toFull(t.selectionStart), this.code.toFull(t.selectionEnd)]; }
  /** Taken back, what was there is selected, wherever the caret was before. */
  put(x, y, s) { const to = this.code.edit(x, y, s, [x, y]); this.show(to, to); this.sync(); this.near(to); }
  /** Changes, [line, from, to, text] each, that go back in one step. */
  puts(l) { const starts = this.starts(this.code.full), was = l.map(([i, a, b, t]) => [starts[i] + a, starts[i] + b, t]), to = this.code.edits(was, [was[0][0], was[0][1]]); this.show(to, to); this.sync(); this.near(to); this.text.focus(); }
  step(back) { const w = back ? this.code.undo() : this.code.redo(); if (w) { this.show(...w); this.sync(); this.near(w[1]); } }
  /** All of them at once keeps the line at the top there, or its section's header. */
  fold(change, all) {
    const w = this.selection(), t = this.text, top = this.code.toFull(this.starts(this.code.view())[Math.floor(t.scrollTop / 20)] || 0);
    change(); this.show(...w);
    if (all) t.scrollTop = this.row(top) * 20;
  }
  starts(s) { const l = [0]; for (let i = s.indexOf('\n'); i >= 0; i = s.indexOf('\n', i + 1)) l.push(i + 1); return l; }
  start(i) { return this.starts(this.code.full)[i]; }
  row(at) { return this.code.view().slice(0, this.code.toView(at)).split('\n').length - 1; }
  /** Scrolls only as far as it has to. */
  near(at) { const t = this.text, y = this.row(at) * 20; if (y < t.scrollTop) t.scrollTop = Math.max(0, y - 80); else if (y + 40 > t.scrollTop + t.clientHeight) t.scrollTop = y + 120 - t.clientHeight; }
  // the colors: a line under each one, and at the end of the row a patch to click, so that no letter moves
  dots() { cancelAnimationFrame(this.frame); this.frame = requestAnimationFrame(() => this.patches()); }
  patches() {
    this.spots.textContent = '';
    if (!this.file) return;
    const first = Math.max(0, Math.floor(this.text.scrollTop / 20) - 1), end = Math.min(this.shown.length, first + Math.ceil(this.text.clientHeight / 20) + 3);
    for (let r = first; r < end; r++) {
      const i = this.shown[r], line = this.rows[i];
      const q = this.skinRefs(), l = q.slots('color', q.files[0], i).map(f => [f, q.now('color', f)]).filter(([f, c]) => c || !f.text);
      // at the end of a line that goes on out of sight they stay at the edge
      let x = Math.max(0, Math.min(across(line, line.length) + 14, this.text.scrollLeft + this.text.clientWidth - 8 - 21 * l.length)) - 21;
      for (const [f, c] of l) {
        x += 21;
        const d = make('button', '', 'dot' + (c ? ' see' : ' empty') + (f.expr && f.expr.ref ? ' name' : ''));
        d.style.left = x + 'px'; d.style.top = r * 20 + 3 + 'px'; d.tabIndex = -1;
        d.title = c ? 'Change this color' + (f.expr && f.expr.ref ? ', from ' + f.expr.ref : '') : 'Choose a color'; d.setAttribute('aria-label', d.title);
        d.onclick = async () => { const line = this.rows[i]; if (seen) await gather(); if (this.rows[i] !== line) return; const q = this.skinRefs(), s = q.slots('color', q.files[0], i).find(s => s.from === f.from && s.to === f.to); if (s) pickColor(q.choices('color', s), { line: i, row: r, from: f.from }, this); };
        if (c) { const u = make('i'), a = across(line, f.from); d.style.setProperty('--c', Colors.css(c)); u.style.background = Colors.css({ ...c, a: 255 }); u.style.left = a + 'px'; u.style.width = across(line, f.to) - a + 'px'; u.style.top = r * 20 + 17 + 'px'; this.spots.append(u); }
        this.spots.append(d);
      }
    }
  }
  /** The word at a place of the box that the manual knows, with its line. */
  under(x, y) {
    const row = Math.floor((y - 10 + this.text.scrollTop) / 20), i = this.shown[row], line = this.rows[i];
    if (!manual || line === undefined) return null;
    x += this.text.scrollLeft - 8;
    let col = 0; while (col < line.length && across(line, col + 1) <= x) col++;
    if (x < 0 || x > across(line, line.length)) return null;
    const f = manual.at(this.rows, i, col);
    return f && col < f.to ? { ...f, line: i, row } : null;
  }
  offer(f) {
    this.about = f; this.ask.hidden = !f;
    if (!f) return;
    const top = 10 + f.row * 20 - this.text.scrollTop, left = 8 + across(this.rows[f.line], f.to) - this.text.scrollLeft;
    this.ask.style.top = (top < 18 ? top + 20 : top - 17) + 'px'; this.ask.style.left = Math.max(0, Math.min(this.text.clientWidth - 22, left - 4)) + 'px';
  }
  key(e) {
    clearTimeout(this.resting); this.ask.hidden = true;
    if (e.key === 'F1') {
      e.preventDefault();
      if (!manual || !this.file) return;
      const at = this.selection()[0], before = this.code.full.slice(0, at), i = before.split('\n').length - 1, f = manual.at(this.rows, i, before.length - before.lastIndexOf('\n') - 1);
      if (f) explain({ ...f, line: i, row: this.shown.indexOf(i) }, this); else state('The manual has nothing sure about this word');
      return;
    }
    const t = this.text, k = e.key.toLowerCase(), c = this.code, x = this.selection()[0];
    if ((e.ctrlKey || e.metaKey) && !e.altKey && (k === 'z' || k === 'y' && !e.shiftKey)) { e.preventDefault(); this.step(k === 'z' && !e.shiftKey); }
    else if (e.ctrlKey && e.shiftKey && !e.altKey && (e.code === 'BracketLeft' || e.code === 'BracketRight')) {
      const s = c.sections().filter(s => s.from <= x && x <= s.stop).pop();
      e.preventDefault(); if (s) this.fold(() => c.set(e.code === 'BracketRight', [s]));
    }
    // a whole word at the edge of a fold may be in it, so it opens first
    else if ((k === 'backspace' || k === 'delete') && (e.ctrlKey || e.altKey || e.metaKey) && t.selectionStart === t.selectionEnd) {
      const v = c.view(), at = t.selectionStart, from = v.lastIndexOf('\n', at - 1), end = v.indexOf('\n', at), l = c.folded().filter(s => [from, end < 0 ? v.length : end].includes(c.toView(s.end)));
      if (l.length) this.fold(() => c.set(true, l));
    }
  }

  // the text and its colors: the phone colors each line, and equal lines only once
  show(s, e, composing) {
    const t = this.text, v = this.code.view();
    if (!composing && t.value !== v) {
      const x = t.scrollLeft, y = t.scrollTop;
      t.value = v; t.scrollTop = y; t.scrollLeft = x;
    }
    if (!composing && s !== undefined && s !== null) { const a = this.code.toView(s), b = this.code.toView(e); if (t.selectionStart !== a || t.selectionEnd !== b) t.setSelectionRange(a, b); }
    const rows = this.rows, paint = this.paint, lines = this.code.full.split('\n');
    let a = 0, b = 0;
    while (a < lines.length && a < rows.length && lines[a] === rows[a]) a++;
    while (b < lines.length - a && b < rows.length - a && lines[lines.length - 1 - b] === rows[rows.length - 1 - b]) b++;
    for (let i = a; i < rows.length - b; i++) paint.children[a].remove();
    const f = document.createDocumentFragment();
    for (let i = a; i < lines.length - b; i++) { const d = document.createElement('div'); fill(d, lines[i]); f.append(d); }
    paint.insertBefore(f, paint.children[a] || null);
    const side = this.lines;
    while (side.children.length > lines.length) side.lastChild.remove();
    if (side.children.length < lines.length) { const g = document.createDocumentFragment(); for (let i = side.children.length; i < lines.length; i++) g.append(make('div', String(i + 1))); side.append(g); }
    this.rows = lines; this.marks(); this.move(); this.color();
    // a variable set here may be a color there
    for (const p of panes) if (p !== this) p.dots();
  }
  /** Which lines are folded, and the arrows at the headers. */
  marks() {
    const l = this.code.sections(), closed = new Set(this.code.folded()), kind = [];
    for (const s of l) { kind[s.line] = closed.has(s) ? s.lines + (s.lines === 1 ? ' line' : ' lines') : 'open'; if (closed.has(s)) for (let i = 1; i <= s.lines; i++) kind[s.line + i] = 'hide'; }
    const row = this.paint.firstElementChild, side = this.lines.firstElementChild;
    for (let i = 0, d = row, g = side; d && g; i++, d = d.nextElementSibling, g = g.nextElementSibling) {
      const k = kind[i] || '', shut = /line/.test(k);
      if (d.kind !== k) { d.kind = k; if (k === 'hide') d.setAttribute('hidden', findable ? 'until-found' : ''); else d.removeAttribute('hidden'); d.className = shut ? 'shut' : ''; if (shut) d.dataset.n = k; }
      if (g.kind !== k) { g.kind = k; g.className = k === 'hide' ? 'hide' : shut ? 'can shut' : k ? 'can' : ''; g.title = shut ? 'Unfold' : k === 'open' ? 'Fold' : ''; }
    }
    this.shown = []; for (let i = 0; i < this.rows.length; i++) if (kind[i] !== 'hide') this.shown.push(i);
    this.allButton.disabled = !l.length; this.allButton.textContent = closed.size ? 'Unfold all' : 'Fold all';
    if (this.file) shut.set(this.key0(), this.code.names());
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
    this.edit.style.background = c.back; this.text.style.caretColor = c.color[0];
    this.rows.forEach((l, i) => fill(this.paint.children[i], l));
  }
  move() { this.paint.style.transform = 'translate(' + -this.text.scrollLeft + 'px,' + -this.text.scrollTop + 'px)'; this.lines.scrollTop = this.text.scrollTop; this.spots.style.transform = this.paint.style.transform; this.dots(); }
  go(i) {
    const at = this.start(i), end = at + this.rows[i].length;
    this.code.reveal(at, end + 1); this.show(at, end);
    this.text.focus(); this.text.scrollTop = Math.max(0, this.row(at) * 20 - 80);
  }
}
/** How far a line reaches up to a letter of it, in the editor's own font. */
let pen = null;
function across(line, col) {
  if (!pen) { pen = document.createElement('canvas').getContext('2d'); pen.font = getComputedStyle(document.querySelector('.text')).font; pen.one = pen.measureText('0'.repeat(100)).width / 100; }
  let x = 0, plain = '';
  for (let i = 0; i < col; i++) {
    const c = line.charCodeAt(i);
    if (c === 9) { if (plain) { x += pen.measureText(plain).width; plain = ''; } x = (Math.floor(x / (4 * pen.one) + .001) + 1) * 4 * pen.one; }
    else if (c < 127) { if (plain) { x += pen.measureText(plain).width; plain = ''; } x += pen.one; }
    else plain += line[i];
  }
  return x + (plain ? pen.measureText(plain).width : 0);
}

// ---- the manual: the phone loads the part about a word when it is asked for

let manual = null, card = null, named = {};
const OWN = { bang: ['Drizzle’s own: what an app can do on a phone, like opening another app or turning on the light. Rainmeter on Windows doesn’t know it.', 'Phone-data'], plugin: ['Drizzle’s own: what only a phone knows, like its sensors or the next alarm. Rainmeter on Windows doesn’t have it.', 'Phone-data'], ignore: ['Drizzle’s own: sections that Drizzle leaves out and Rainmeter on Windows runs.', 'For-skin-authors'] };
const KEPT = new Set('p b strong i em code pre br ul ol li dl dt dd small h2 h3 h4 table tbody thead tr td th blockquote a sub sup kbd div'.split(' '));
/** Elements out of [name, inside...] and words. Nothing of it is read as HTML. */
function put(to, nodes) {
  for (const n of nodes) {
    if (typeof n === 'string') { to.append(n); continue; }
    if (!Array.isArray(n) || !KEPT.has(n[0])) continue;
    const x = make(n[0]);
    if (n[0] === 'a' && /^https?:\/\//.test(n[1])) link(x, n[1]);
    put(x, n.slice(n[0] === 'a' ? 2 : 1)); to.append(x);
  }
}
function link(x, to) { x.href = to; x.target = '_blank'; x.rel = 'noopener noreferrer'; return x; }
function shutCard(back) { if (!card) return; const p = card.pane; card.remove(); card = null; if (back) p.text.focus(); }
/** A card at a word: under it, or over it where there is more room. */
function atWord(x, f, pane) {
  document.body.append(x);
  const r = pane.text.getBoundingClientRect(), top = r.top + 10 + f.row * 20 - pane.text.scrollTop, left = r.left + 8 + across(pane.rows[f.line], f.from) - pane.text.scrollLeft, below = innerHeight - top - 32, up = below < Math.max(260, x.offsetHeight + 14) && top > below;
  x.style.left = Math.max(12, Math.min(innerWidth - x.offsetWidth - 12, left)) + 'px'; x.style.maxHeight = Math.min(440, (up ? top : below) - 14) + 'px';
  if (up) x.style.bottom = innerHeight - top + 4 + 'px'; else x.style.top = top + 24 + 'px';
  x.focus();
}

/** The texts of the skin in the preview and of what it includes, as they are saved. */
let told = null;
async function gather() {
  const f = seen;
  if (!f) { told = null; return; }
  try {
    const o = await call('texts?' + where(f));
    if (!same(f, seen)) return;
    const key = JSON.stringify(o);
    if (told && told.key === key) return;
    told = { d: f.d, key, from: o.from, files: o.files.map(x => ({ p: x.p, rows: x.text.replace(/\r\n?/g, '\n').split('\n') })) };
    panes.forEach(p => p.dots());
  } catch (e) { /* with what the open files say */ }
}
/** Writes what was chosen, also into another file, which opens next to this one and stays unsaved. */
async function change({ edits }, pane) {
  const by = new Map(), f = pane.file; let first = null;
  for (const e of edits) { if (!by.has(e.f.p)) by.set(e.f.p, []); by.get(e.f.p).push(e); }
  for (const [p, l] of by) {
    let to = panes.find(x => same(x.file, { d: f.d, p }));
    if (!to) { active = pane; to = await pick({ d: f.d, p }, beside()); }
    if (!to) { state('Nothing was changed'); return; }
    if (l.some(e => to.rows[e.i] !== e.f.rows[e.i])) { state(last(p) + ' has changed meanwhile, so nothing was written'); return; }
    if (!first) first = to;
  }
  for (const [p, l] of [...by].reverse()) panes.find(x => same(x.file, { d: f.d, p })).puts(l.map(e => [e.i, e.from, e.to, e.text]));
  if (first !== pane) state('Changed ' + last(first.file.p) + ', which isn’t saved yet');
}
/** What the choice changes: one line about it, or several to choose from. */
function aims(l, on) {
  const x = make('div', '', 'aims'), one = (c, to) => { to.append(make('span', c.label)); if (c.about) to.append(make('small', c.about)); return to; };
  if (l.length === 1) x.append(one(l[0], make('div')));
  else l.forEach((c, i) => { const r = make('input'); r.type = 'radio'; r.name = 'aim'; r.checked = !i; r.onchange = () => on(c); const b = make('label'); b.append(r); one(c, b); x.append(b); });
  const lost = l.find(c => c.lost); if (lost) x.append(make('p', lost.lost));
  return x;
}

/** Nothing changes in the text before Use. */
function pickColor(l, f, pane) {
  shutCard();
  let aim = l[0], was = aim.now, own = false;
  const now = { ...Colors.hsv(was || { r: 255, g: 255, b: 255 }), a: was ? was.a : 255 };
  const x = card = make('div', '', 'manual picker'), head = make('header'), no = make('button', '×'), body = make('div', '', 'body'), foot = make('footer');
  x.pane = pane; x.tabIndex = -1; x.setAttribute('role', 'dialog'); x.setAttribute('aria-label', 'Color'); no.setAttribute('aria-label', 'Close'); no.onclick = () => shutCard(true);
  head.append(make('b', 'Color'), no);
  const shade = make('div', '', 'shade'), spot = make('i'), slide = (kind, most, about) => { const i = make('input', '', kind); i.type = 'range'; i.max = most; i.step = 1; i.setAttribute('aria-label', about); return i; };
  const hue = slide('hue', 360, 'Hue'), alpha = slide('alpha', 255, 'Transparency'), values = make('div', '', 'values');
  shade.append(spot); shade.tabIndex = 0; shade.setAttribute('role', 'application'); shade.setAttribute('aria-label', 'Shade, with the arrow keys');
  const field = about => { const l = make('label', about), i = make('input'); i.spellcheck = false; i.autocomplete = 'off'; l.prepend(i); values.append(l); return i; };
  const [r, g, b, a, hex] = ['R', 'G', 'B', 'A', 'Hex'].map(field);
  for (const i of [r, g, b, a]) { i.type = 'number'; i.min = 0; i.max = 255; }
  const pair = make('div', '', 'pair'), old = make('button', 'Before', 'see'), fresh = make('button', 'Now', 'see'), chips = make('div', '', 'chips'), written = make('small'), use = make('button', 'Use', 'main');
  pair.append(old, fresh); fresh.tabIndex = -1;
  const color = () => ({ ...Colors.rgb(now.h % 360, now.s, now.v), a: now.a }), ink = c => (c.r * .3 + c.g * .59 + c.b * .11) * c.a / 255 + 190 * (1 - c.a / 255) > 140 ? '#0e1a28' : '#fff';
  const got = () => { const c = color(); return aim.apply(c, c.a !== (was ? was.a : 255)); };
  const show = skip => {
    const c = color();
    shade.style.background = `linear-gradient(transparent,#000),linear-gradient(90deg,#fff,transparent),hsl(${now.h} 100% 50%)`;
    spot.style.left = now.s * 100 + '%'; spot.style.top = (1 - now.v) * 100 + '%';
    hue.value = now.h; alpha.value = now.a; alpha.style.setProperty('--c', Colors.css({ ...c, a: 255 }));
    [[r, c.r], [g, c.g], [b, c.b], [a, c.a]].forEach(([i, n]) => { if (i !== skip) i.value = n; });
    if (hex !== skip) hex.value = Colors.write(c, { hex: true, alpha: false });
    fresh.style.setProperty('--c', Colors.css(c)); fresh.style.color = ink(c); const o = got(); written.textContent = o.note || ''; written.hidden = !o.note;
  };
  const before = () => { old.disabled = !was; old.textContent = was ? 'Before' : 'None before'; old.style.setProperty('--c', was ? Colors.css(was) : 'transparent'); old.style.color = was ? ink(was) : ''; };
  const take = (c, skip) => { own = true; const h = Colors.hsv(c); if (h.s && h.v) now.h = h.h; if (h.v) now.s = h.s; now.v = h.v; now.a = c.a; show(skip); };
  old.title = 'Back to it'; old.onclick = () => take(was); before();
  hue.oninput = () => { own = true; now.h = +hue.value; show(); }; alpha.oninput = () => { own = true; now.a = +alpha.value; show(); };
  for (const i of [r, g, b, a]) i.oninput = () => { const n = [r, g, b, a].map(e => e.value === '' ? 0 : Math.max(0, Math.min(255, Math.round(+e.value)))); take({ r: n[0], g: n[1], b: n[2], a: n[3] }, i); };
  hex.oninput = () => { const c = Colors.parse(hex.value.replace(/^\s*#/, '')); if (c) take(c.hex && !c.alpha ? { ...c, a: now.a } : c, hex); };
  const point = e => { own = true; const q = shade.getBoundingClientRect(); now.s = Math.max(0, Math.min(1, (e.clientX - q.left) / q.width)); now.v = 1 - Math.max(0, Math.min(1, (e.clientY - q.top) / q.height)); show(); };
  shade.onpointerdown = e => { shade.setPointerCapture(e.pointerId); point(e); shade.onpointermove = point; }; shade.onpointerup = shade.onpointercancel = () => { shade.onpointermove = null; };
  shade.onkeydown = e => { const d = { ArrowLeft: [-1, 0], ArrowRight: [1, 0], ArrowUp: [0, 1], ArrowDown: [0, -1] }[e.key]; if (!d) return; e.preventDefault(); const n = e.shiftKey ? .1 : .01; own = true; now.s = Math.max(0, Math.min(1, now.s + d[0] * n)); now.v = Math.max(0, Math.min(1, now.v + d[1] * n)); show(); };
  // what the open files and the skin's variables have already
  const all = new Map();
  { const r = pane.skinRefs(); for (const f of r.files) f.rows.forEach((l, i) => { if (l.includes('=')) for (const k of r.slots('color', f, i)) if (k.expr && k.expr.color) all.set(Colors.css(k.expr.color), k.expr.color); }); }
  for (const v of Object.values(named)) { const c = Colors.parse(v); if (c) all.set(Colors.css(c), c); }
  for (const [css, c] of [...all].slice(0, 60)) { const d = make('button', '', 'dot see'); d.style.setProperty('--c', css); d.title = Colors.write(c, c); d.setAttribute('aria-label', d.title); d.onclick = () => take(c); chips.append(d); }
  use.onclick = () => { const o = got(); shutCard(true); change(o, pane); };
  // another place has another color, unless one was chosen already
  const where = aims(l, c => { aim = c; was = c.now; if (!own && was) { take(was); own = false; } before(); show(); }), go = l.find(c => c.at && (low(c.at.f.p) !== low(pane.file.p) || c.at.i !== f.line));
  x.addEventListener('keydown', e => { if (e.key === 'Enter' && e.target.tagName !== 'BUTTON') { e.preventDefault(); use.onclick(); } });
  body.append(shade, hue, alpha, values, pair); if (all.size) body.append(chips);
  if (go) { const b = make('button', 'Go to ' + go.at.key); b.onclick = async () => { shutCard(); active = pane; const to = await pick({ d: pane.file.d, p: go.at.f.p }, beside()); if (to && to.rows[go.at.i] === go.at.f.rows[go.at.i]) to.go(go.at.i); }; foot.append(b); }
  foot.append(use); where.append(written); x.append(head, body, where, foot); show(); atWord(x, f, pane); x.style.maxHeight = 'calc(100vh - 16px)';
  // all of it in sight, and next to the line where it would lie on it
  let q = x.getBoundingClientRect(); if (q.top < 8) { x.style.bottom = ''; x.style.top = '8px'; } else if (q.bottom > innerHeight - 8) { x.style.top = Math.max(8, innerHeight - 8 - q.height) + 'px'; x.style.bottom = ''; }
  q = x.getBoundingClientRect();
  const t = pane.text.getBoundingClientRect(), y = t.top + 10 + f.row * 20 - pane.text.scrollTop, end = Math.min(t.right, t.left + 8 + across(pane.rows[f.line], pane.rows[f.line].length) - pane.text.scrollLeft + 48);
  if (q.top < y + 20 && q.bottom > y && q.left < end) x.style.left = Math.min(innerWidth - q.width - 8, end) + 'px';
}

async function explain(f, pane) {
  shutCard();
  const x = card = make('div', '', 'manual'), head = make('header'), no = make('button', '×'), body = make('div', f.own ? '' : 'One moment', 'body'), foot = make('footer'), page = link(make('a', f.own ? 'Drizzle’s wiki' : 'Full page'), f.own ? 'https://github.com/MikeLBN/drizzle/wiki/' + OWN[f.own][1] : manual.address(f));
  x.pane = pane; x.tabIndex = -1; x.setAttribute('role', 'dialog'); x.setAttribute('aria-label', f.name); no.setAttribute('aria-label', 'Close'); no.onclick = () => shutCard(true);
  head.append(make('b', f.name), no); foot.append(page); x.append(head, body, foot);
  if (f.own) body.append(make('p', OWN[f.own][0]));
  else { const s = make('small', 'Rainmeter’s documentation, '); s.append(link(make('a', 'CC BY-NC-SA 3.0'), 'https://creativecommons.org/licenses/by-nc-sa/3.0/')); foot.append(s); }
  atWord(x, f, pane);
  if (f.own) return;
  let o = null, why = '';
  try { o = await call('manual?page=' + f.page + '&id=' + encodeURIComponent(f.id)); } catch (e) { why = away ? 'The phone doesn’t answer.' : e.message; }
  if (card !== x) return;
  body.textContent = '';
  if (o) put(body, o.nodes); else body.append(make('p', why));
}
addEventListener('pointerdown', e => { if (card && !card.contains(e.target)) shutCard(); }, true);
addEventListener('keydown', e => { if (card && e.key === 'Escape') { e.preventDefault(); shutCard(true); } });

function sides() { document.title = active && active.file ? 'Drizzle - ' + last(active.file.p) : 'Drizzle'; $('panes').classList.toggle('two', panes.length > 1); for (const p of panes) { p.box.classList.toggle('active', p === active); p.closeButton.hidden = !p.file && panes.length < 2; } }
function fill(d, line) {
  d.textContent = '';
  const s = known.get(line), c = schemes[scheme];
  d.style.color = c.color[0];
  if (!s || !line) { d.textContent = line || '\u200b'; return; }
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
/** choices: what it can change. Gives {name, choice}, or null. */
async function chooseFont(f, choices) {
  let all, got = null, choice = choices[0], now = choice.now || '';
  try { all = (await call('fonts?' + where(f))).fonts; } catch (e) { problem(e); return null; }
  await ask('Choose a font', x => {
    const find = make('input'), list = make('div', '', 'fonts'), rows = [], need = new Set();
    find.placeholder = 'Find a font'; find.setAttribute('aria-label', 'Find a font'); x.classList.add('tall');
    x.append(aims(choices, c => { choice = c; now = c.now || ''; for (const r of rows) r.className = r.font.name.toLowerCase() === now.toLowerCase() ? 'now' : ''; fill(); }), find, list);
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
      r.onclick = () => { got = { name: o.name, choice }; x.closest('dialog').close('yes'); };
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
  return got;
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
  for (const p of panes) if (p.file && !p.changed()) try { const o = await call('file?' + where(p.file)); if (o.stamp !== p.file.stamp) { const a = active; p.open(p.file, o); active = a; sides(); } } catch (e) { /* it is gone, and saving brings it back */ }
}

let over = null;
function aim(e) { const x = e.target.closest ? e.target.closest('nav details, #files') : null; if (over !== x) { if (over) over.classList.remove('aim'); over = x; if (x) x.classList.add('aim'); } }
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
  take(l, at ? +at.slice(0, cut) : here() ? here().d : 0, at ? at.slice(cut + 1) && at.slice(cut + 1) + '/' : null);
});
async function inside(x, at, to) {
  if (to.length >= 5000 || x.name.startsWith('.')) return;
  if (x.isFile) { to.push({ p: at + x.name, f: await new Promise((ok, no) => x.file(ok, no)) }); return; }
  const r = x.createReader();
  // it gives them in parts
  for (let l; (l = await new Promise((ok, no) => r.readEntries(ok, no))).length;) for (const y of l) await inside(y, at + x.name + '/', to);
}

// ---- the skin, once a second while this page is in front

let waiting = null, turn = 0, beat = 0;
async function picture(anew) {
  clearTimeout(waiting);
  const f = seen, my = ++turn;
  // files come and go on the phone too
  if (++beat % 5 === 0 && !document.hidden && !$('app').hidden) listing();
  if (!f) {
    // nothing to draw yet, but what is in use may change on the phone
    if (!document.hidden && !$('app').hidden) try { const o = await call('active'); if (my === turn) use(o.active); } catch (e) { problem(e); }
    if (my === turn) waiting = setTimeout(picture, away ? 4000 : 2000);
    return;
  }
  if (!document.hidden) try {
    const o = await call('look?' + (anew === true ? 'anew=1&' : '') + (view ? 'k=' + (view.z * devicePixelRatio).toFixed(2) + '&' : '') + where(f));
    if (my !== turn) return;
    use(o.active);
    if (JSON.stringify(o.colors || {}) !== JSON.stringify(named)) { named = o.colors || {}; panes.forEach(p => p.dots()); }
    if (anew === true) { logged = ''; state('Refreshed ' + last(f.p) + ' at ' + new Date().toLocaleTimeString()); const p = $('picture').classList; p.remove('fresh'); void $('picture').offsetWidth; p.add('fresh'); }
    if (o.png) { $('picture').src = 'data:image/png;base64,' + o.png; wide = o.w; high = o.h; drawn(true); place(); $('size').textContent = last(f.p) + ', ' + o.w + ' × ' + o.h + ' pixels' + (o.on ? ', also on ' + o.on : ''); }
    else { drawn(false); $('none').textContent = o.error || 'There is nothing to draw in it'; $('size').textContent = ''; }
    if (!told || told.d !== f.d || includes.join('|') !== o.includes.join('|') || low(told.files[0].p) !== low(f.p)) gather();
    includes = o.includes; panes.forEach(p => p.link());
    log(o.log);
  } catch (e) { problem(e); }
  if (my === turn) waiting = setTimeout(picture, away ? 4000 : 1000);
}
$('afresh').onclick = () => picture(true);
document.addEventListener('visibilitychange', () => { if (!document.hidden) picture(); });

// ---- closer to it. view: how many times bigger and where its corner is, or null while all of it shows

let view = null, wide = 0, high = 0, soon = null;
const stage = $('stage');
const whole = () => { const z = Math.max(.02, Math.min(1, (stage.clientWidth - 24) / wide, (stage.clientHeight - 24) / high)); return { z, x: (stage.clientWidth - wide * z) / 2, y: (stage.clientHeight - high * z) / 2 }; };
function place() {
  if (!wide || !high) return;
  const v = view || whole(), s = $('picture').style;
  // a part of it always stays in sight
  if (view) { v.x = Math.max(40 - wide * v.z, Math.min(stage.clientWidth - 40, v.x)); v.y = Math.max(40 - high * v.z, Math.min(stage.clientHeight - 40, v.y)); }
  s.width = wide * v.z + 'px'; s.height = high * v.z + 'px'; s.transform = 'translate(' + v.x + 'px,' + v.y + 'px)';
  stage.classList.toggle('big', !!view); $('fit').disabled = $('less').disabled = !view; $('more').disabled = v.z >= 16;
}
/** By that many times, around a point of the stage, its middle if none is given. */
function closer(by, x = stage.clientWidth / 2, y = stage.clientHeight / 2) {
  if ($('picture').hidden) return;
  const fit = whole(), v = view || fit, z = Math.min(16, v.z * by);
  view = z <= fit.z * 1.001 ? null : { z, x: x - (x - v.x) * z / v.z, y: y - (y - v.y) * z / v.z };
  place();
  // the phone draws it bigger, once the wheel rests
  clearTimeout(soon); soon = setTimeout(picture, 200);
}
$('more').onclick = () => closer(1.5); $('less').onclick = () => closer(1 / 1.5); $('fit').onclick = () => { view = null; place(); };
stage.addEventListener('wheel', e => {
  if ($('picture').hidden) return;
  e.preventDefault();
  const r = stage.getBoundingClientRect();
  closer(Math.exp(-e.deltaY * (e.deltaMode ? 33 : 1) * (e.ctrlKey ? .01 : .002)), e.clientX - r.left, e.clientY - r.top);
}, { passive: false });
stage.addEventListener('dblclick', e => { if (!e.target.closest('button')) { view = null; place(); } });
stage.addEventListener('pointerdown', e => {
  if (!view || e.button || e.target.closest('button')) return;
  e.preventDefault(); stage.setPointerCapture(e.pointerId);
  let x = e.clientX, y = e.clientY;
  stage.onpointermove = m => { if (view) { view.x += m.clientX - x; view.y += m.clientY - y; x = m.clientX; y = m.clientY; place(); } };
  stage.onpointerup = stage.onpointercancel = () => { stage.onpointermove = null; };
});
new ResizeObserver(place).observe(stage);

// ---- the files next to the skin. spot: the folder that shows

let spot = null, listed = '', queue = [], drawing = false;
const thumbs = new Map();
function browse(d, p) { if (spot && spot.d === d && spot.p === p) return listing(); spot = { d, p }; return listing(); }
async function listing() {
  const at = spot;
  if (!at || !folders[at.d]) return;
  let o;
  try { o = await call('folder?' + where(at)); } catch (e) { if (e.status === 404 && at.p && at === spot) return browse(at.d, up(at.p)); if (at === spot) problem(e); return; }
  const key = JSON.stringify([at, o]);
  if (at !== spot || key === listed) return;
  const moved = $('files').dataset.at !== at.d + '/' + at.p, mine = moved && $('files').contains(document.activeElement), items = $('items'), top = items.scrollTop;
  listed = key; $('files').dataset.at = at.d + '/' + at.p; queue = [];
  const path = $('path'), names = at.p ? at.p.split('/') : [];
  path.textContent = '';
  [folders[at.d].name || 'Skins', ...names].forEach((n, i) => {
    if (i) path.append('/');
    if (i === names.length) { path.append(make('b', n)); return; }
    const b = make('button', n); b.onclick = () => browse(at.d, names.slice(0, i).join('/')); path.append(b);
  });
  items.textContent = '';
  const row = (n, kind, word) => { const r = make(kind ? 'button' : 'div', '', 'row' + (kind && ' is-' + kind)), i = make('span', word, 'pic'), w = make('span', n, 'what'); r.title = n; r.append(i, w); items.append(r); return r; };
  for (const n of o.dirs) row(n, 'dir', '').onclick = () => browse(at.d, (at.p ? at.p + '/' : '') + n);
  for (const x of o.files) {
    const f = { d: at.d, p: (at.p ? at.p + '/' : '') + x.name }, r = row(x.name, x.kind, x.name.includes('.') ? x.name.slice(x.name.lastIndexOf('.') + 1, x.name.length).slice(0, 4).toUpperCase() : '');
    r.append(make('small', x.size < 1000 ? x.size + ' B' : x.size < 1e6 ? Math.round(x.size / 1000) + ' KB' : (x.size / 1e6).toFixed(1) + ' MB'));
    if (x.kind === 'text') { r.dataset.at = f.d + '/' + f.p; r.onclick = e => pick(f, e.ctrlKey || e.metaKey ? beside() : active); }
    else if (x.kind) { r.dataset.draw = 'picture?t=' + x.time + '&' + where(f); peek.observe(r); r.onclick = () => enlarge(f); }
  }
  if (!items.children.length) items.append(make('p', 'Nothing is in it', 'soft'));
  mark(); items.scrollTop = moved ? 0 : top;
  if (mine && items.querySelector('button')) items.querySelector('button').focus();
}
/** Only what is in sight gets its small picture, one after the other. */
const peek = new IntersectionObserver(l => { for (const e of l) if (e.isIntersecting) { peek.unobserve(e.target); queue.push(e.target); } draw(); }, { root: $('items') });
async function draw() {
  if (drawing) return;
  drawing = true;
  while (queue.length) {
    const r = queue.shift(), what = r.dataset.draw;
    if (!r.isConnected) continue;
    try { if (!thumbs.has(what)) { const o = await call(what); if (thumbs.size > 400) thumbs.clear(); thumbs.set(what, o); } } catch (e) { if (away || e.message === 'login') break; continue; }
    const o = thumbs.get(what), i = make('img'); i.alt = o.name || ''; i.src = 'data:image/png;base64,' + o.png;
    if (o.name) r.querySelector('.what').append(i); else r.firstChild.replaceChildren(i);
  }
  drawing = false;
}
async function enlarge(f) {
  let o; try { o = await call('picture?most=1600&' + where(f)); } catch (e) { problem(e); return; }
  ask(last(f.p), x => {
    const i = make('img'); i.alt = o.name || last(f.p); i.src = 'data:image/png;base64,' + o.png; x.append(i, make('p', o.name || o.w + ' × ' + o.h + ' pixels', 'soft'));
    queueMicrotask(() => x.closest('dialog').classList.add('wide'));
  });
}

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

'use strict';
/**
 * Where the fonts and the colors of a skin stand, also behind variables, in inline settings and in bangs, and what
 * choosing another one can change. files: the skin's own file and what it includes, {p, rows} each, the one in the
 * editor first. from: which file each option counts from, by "section\nkey", as the phone reads them. kind: 'font' or 'color'.
 */
class Refs {
  constructor(files, from, named) {
    this.files = files; this.from = from || {}; this.named = named || {}; this.used = { font: new Set(), color: new Set() }; this.own = new Set(); this.set = new Set();
    for (const f of files) { Refs.index(f); f.rows.forEach(l => { if (/!(?:Rainmeter)?SetVariable/i.test(l)) this.bangs(l, 0, (n, args) => { if (/^setvariable/i.test(n) && args[0]) this.set.add(Refs.low(args[0].text)); }); }); }
    // a variable that is used as a color makes one of what a bang sets it to, so it goes around until nothing is new
    for (let n = -1, k = 0; n !== this.used.font.size + this.used.color.size && k < 6; k++) {
      n = this.used.font.size + this.used.color.size;
      for (const kind of ['font', 'color']) for (const f of files) for (let i = 0; i < f.rows.length; i++) if (f.rows[i].includes('#')) for (const s of this.slots(kind, f, i)) {
        const e = s.expr;
        if (!e || !e.ref) continue;
        const name = Refs.low(this.name(e.ref) || '');
        if (!name) continue;
        this.used[kind].add(name); if (e.alpha) this.own.add(name);
      }
    }
  }
  static low(s) { return s.toLowerCase(); }
  /** Its sections by name. Of two equal ones the first counts, and of two equal options in one too. */
  static index(f) {
    if (f.of === f.rows) return;
    f.of = f.rows; f.sections = new Map(); f.at = [];
    let s = null;
    f.rows.forEach((l, i) => {
      const m = /^\s*\[([^\]]+)\]?/.exec(l);
      if (m) { const n = Refs.low(m[1].trim()); s = { name: m[1].trim(), line: i, keys: new Map(), last: i }; if (!f.sections.has(n)) f.sections.set(n, s); }
      else if (s && l.trim()) {
        s.last = i;
        const k = /^\s*([^;=\s][^=]*?)\s*=/.exec(l);
        if (k && !s.keys.has(Refs.low(k[1]))) s.keys.set(Refs.low(k[1]), i);
      }
      f.at[i] = s;
    });
  }

  // ---- what a value is

  /** The variable at a place: #Name# or [#Name], with others in its name or not. */
  static ref(s, i) {
    const old = s[i] === '#';
    if (!old && !s.startsWith('[#', i)) return null;
    for (let k = i + (old ? 1 : 2), deep = old ? 0 : 1; k < s.length; k++) {
      if (s[k] === '[') deep++; else if (s[k] === ']') deep--;
      if (old ? s[k] === '#' && !deep : !deep) { const name = s.slice(i + (old ? 1 : 2), k); return !name || name[0] === '*' || /[|"\n]/.test(name) ? null : { from: i, to: k + 1, name }; }
    }
    return null;
  }
  /** {color}, or {ref} for a variable, each maybe with an alpha of its own from place at on; or {font}. Null for anything else, like a formula. */
  static expr(kind, t) {
    const r = Refs.ref(t, 0);
    if (r && r.to === t.length) return { ref: r.name, end: r.to };
    if (kind === 'font') return /[#[(]/.test(t) || !t ? null : { font: t };
    const c = Colors.parse(t);
    if (c) return { color: c, end: t.length };
    const m = r ? /^\s*,\s*/.exec(t.slice(r.to)) : /^(\d{1,3}(?:\s*,\s*\d{1,3}){2})(\s*,\s*)/.exec(t);
    if (!m) return null;
    const at = r ? r.to + m[0].length : m[0].length, rest = t.slice(at), a = Refs.ref(rest, 0), one = r ? null : Colors.parse(m[1]);
    // a transparency is a number, a variable or a formula
    if (!(/^\d{1,3}$|^\(.*\)$|^\[.*\]$/.test(rest) || a && a.to === rest.length) || !r && !one) return null;
    return { ...(r ? { ref: r.name, end: r.to } : { color: one, end: m[1].length }), alpha: { at, text: rest, plain: /^\d+$/.test(rest) } };
  }

  /** The place of an option, {f, i, from, to, text, key, section}, or null. */
  find(section, key) {
    const n = Refs.low(section), k = Refs.low(key), first = this.from[n + '\n' + k];
    for (const f of first ? [...this.files.filter(f => Refs.low(f.p) === Refs.low(first)), ...this.files] : this.files) {
      const s = f.sections.get(n);
      if (!s || !s.keys.has(k)) continue;
      const i = s.keys.get(k), l = f.rows[i], eq = l.indexOf('='), [a, b] = Refs.trim(l, eq + 1, l.length);
      return { f, i, from: a, to: b, text: l.slice(a, b), key: l.slice(0, eq).trim(), section: s.name };
    }
    return null;
  }
  static trim(l, a, b) {
    while (b > a && /\s/.test(l[b - 1])) b--;
    while (a < b && /\s/.test(l[a])) a++;
    return b - a > 1 && l[a] === '"' && l[b - 1] === '"' ? [a + 1, b - 1] : [a, b];
  }
  value(name) { const d = this.find('Variables', name); return d ? d.text : this.named[Refs.low(name)]; }
  /** A variable's name, with the variables in it, or null if nobody knows them. */
  name(s) { const n = s.includes('[') ? this.expand(s) : s; return /[[\]#]/.test(n) ? null : n; }
  expand(s, deep = 0) {
    if (deep > 9) return s;
    let out = '';
    for (let i = 0; i < s.length;) {
      const r = s[i] === '#' || s[i] === '[' ? Refs.ref(s, i) : null, n = r && this.name(r.name), v = n ? this.value(n) : undefined;
      if (v === undefined) out += s[i++]; else { out += this.expand(v, deep + 1); i = r.to; }
    }
    return out;
  }
  /** What stands there comes to: a color or a font's name, or null. */
  now(kind, s) {
    const t = this.expand(s.text).trim();
    if (kind === 'font') return /[#[]/.test(t) ? null : t;
    // four numbers count, whatever comes after them
    const m = /^(\d{1,3}(?:\s*,\s*\d{1,3}){2,3})(?:\s*,.*)?$/.exec(t);
    return Colors.parse(m ? m[1] : t);
  }
  /** Where a variable is really set: by the first one on the way that isn't just another. passed: those with an alpha of their own. */
  follow(kind, name) {
    const passed = [], seen = new Set();
    for (;;) {
      const n = this.name(name), d = n && !seen.has(Refs.low(n)) ? this.find('Variables', n) : null;
      if (!d) return null;
      seen.add(Refs.low(n));
      const e = Refs.expr(kind, d.text);
      if (!e || !e.ref) return { ...d, expr: e, passed, names: seen };
      if (e.alpha) passed.push({ ...d, expr: e });
      name = e.ref;
    }
  }

  // ---- where they stand in a line

  /** {f, i, from, to, text, expr, key, section} of each one in line i, with the bang if one sets it. */
  slots(kind, f, i) {
    const l = f.rows[i], eq = l.indexOf('='), s = f.at[i], out = [];
    if (eq < 0 || !s || /^\s*[;[]/.test(l)) return out;
    const key = l.slice(0, eq).trim(), put = (a, b, more) => { const text = l.slice(a, b); out.push({ f, i, from: a, to: b, text, expr: Refs.expr(kind, text), key, section: s.name, ...more }); };
    if (l.includes('!')) this.bangs(l, eq + 1, (name, args) => {
      const low = Refs.low(name), v = args[/^setvariable/.test(low) ? 1 : 2], section = /^setvariable/.test(low) ? 'Variables' : low === 'writekeyvalue' ? args[0] && args[0].text || '' : '', k = args[/^setvariable/.test(low) ? 0 : 1];
      if (v) this.parts(kind, section, k.text, l, v.from, v.to, (a, b, more) => put(a, b, { ...more, bang: name, option: k.text, bare: v.bare && a === v.from && b === v.to }));
    });
    if (!/^[^!]*\[?!\w/.test(l.slice(eq + 1)) && !/action|command/i.test(key)) this.parts(kind, s.name, key, l, ...Refs.trim(l, eq + 1, l.length), put);
    return out.sort((a, b) => a.from - b.from);
  }
  /** Calls to(name, arguments) for each bang that sets something. */
  bangs(l, at, to) {
    const r = /!(?:Rainmeter)?((?:Set(?:Option|Variable)(?:Group)?)|WriteKeyValue)(?=\s)/gi; r.lastIndex = at;
    for (let m; (m = r.exec(l));) {
      const args = [];
      for (let i = r.lastIndex; args.length < 4;) {
        while (i < l.length && /\s/.test(l[i])) i++;
        if (i >= l.length || l[i] === ']') break;
        const q = l.startsWith('"""', i) ? '"""' : l[i] === '"' ? '"' : '';
        let a = i + q.length, b = a;
        if (q) { b = l.indexOf(q, a); if (b < 0) break; i = b + q.length; }
        else { for (let deep = 0; b < l.length && !(/\s/.test(l[b]) && !deep); b++) { if (l[b] === '[') deep++; else if (l[b] === ']' && !deep--) break; } i = b; }
        args.push({ from: a, to: b, text: l.slice(a, b), bare: !q });
      }
      to(m[1], args);
    }
  }
  /** The places in the value of an option, from a to b, that take a font or a color. */
  parts(kind, section, key, l, a, b, put) {
    const s = l.slice(a, b), k = Refs.low(key), cut = c => { const p = []; let x = a; for (const w of s.split(c)) { p.push(Refs.trim(l, x, x + w.length)); x += w.length + 1; } return p; };
    if (Refs.low(section) === 'variables') { if (this.takes(kind, key, s)) { put(a, b); return; } }
    else if (kind === 'font' ? /^fontface\d*$/.test(k) : /(?:color|tint)\d*$/.test(k)) { put(a, b); return; }
    if (/^inlinesetting\d*$/.test(k)) {
      const p = cut('|'), what = Refs.low(l.slice(...p[0])), n = what === (kind === 'font' ? 'face' : 'color') ? 1 : kind === 'color' && what === 'shadow' ? 4 : 0;
      // Face or Color alone gets the line and the value
      if (n && p[n]) { if (n === 4 || p[n][0] < p[n][1]) put(...p[n]); else { const e = l.lastIndexOf('|', b) + 1, gap = l[e] === ' ' ? '' : ' '; put(b, b, { lead: gap }); } }
      else if (n === 1) put(b, b, { lead: ' | ' });
      if (kind === 'color' && /^gradientcolor/.test(what)) p.slice(2).forEach(([x, y]) => { const e = l.indexOf(';', x); if (e > x && e < y) put(...Refs.trim(l, x, e)); });
      return;
    }
    if (kind === 'font') return;
    for (const [x, y] of cut('|')) {
      const m = /^(?:Fill|Stroke)\s+Color(?:\s+|$)/i.exec(l.slice(x, y));
      if (m) put(x + m[0].length, y);
    }
    // a gradient: an angle or a place, then colors, each with where it is
    if (/^[^|;]*\|/.test(s)) for (const [x, y] of cut('|').slice(1)) { const m = /^(.*?)\s*;\s*[\d.]+$/.exec(l.slice(x, y)); if (m && Refs.expr(kind, m[1])) put(x, x + m[1].length); }
  }
  /** Whether a variable is one for a font or a color. */
  takes(kind, name, s) {
    const n = Refs.low(name), t = s.trim();
    if (this.used[kind].has(n)) return true;
    const e = Refs.expr(kind, t);
    if (e && e.ref) { const d = this.follow(kind, e.ref); return !!d && (kind === 'color' ? !!d.expr : this.takes(kind, d.key, d.text)); }
    if (kind === 'font') return /font|typeface|^face/.test(n) && !/size|colou?r|weight|effect|style|folder|path|file|width|height|count|num|scale|case|spac/.test(n) && !/^[\d.(\\[-]/.test(t);
    if (!t) return /colou?r$|tint$/.test(n);
    const c = e && e.color;
    if (!c) return false;
    return /colou?r|tint/.test(n) || !!e.alpha || (c.hex ? /[a-f]/i.test(t) : Math.max(c.r, c.g, c.b, c.alpha ? c.a : 0) > 31 && !/pad|marg|pos|size|crop|rect|offset|matrix|area|scale|edge|border|width|height/.test(n));
  }

  // ---- what choosing one can change. A choice: {label, about, now, apply(value, moved)}, which gives {edits, note}.
  // edits: {f, i, from, to, text}. moved: whether the transparency is another one.

  of(s) { return s.f === this.files[0] ? '' : ' of ' + s.f.p.slice(s.f.p.lastIndexOf('/') + 1); }
  label(s) { return s.bang ? s.option + ' in !' + s.bang + ', ' + s.key + ' of [' + s.section + ']' + this.of(s) : s.key + ' in [' + s.section + ']' + this.of(s); }
  static text(s, t) { return (s.lead || '') + (s.bare && /\s/.test(t) ? '"' + t + '"' : t); }
  static edit(s, t, a = s.from, b = s.to) { return { f: s.f, i: s.i, from: a, to: b, text: a === s.from && b === s.to ? Refs.text(s, t) : t }; }

  /** For what stands at a place: the variable, wherever it is set, or only this place. */
  choices(kind, s, about = '') {
    const e = s.expr, d = e && e.ref ? this.follow(kind, e.ref) : null, now = this.now(kind, s), out = [], variable = Refs.low(s.section) === 'variables' && !s.bang;
    if (d) out.push({ label: this.label(d), about: this.everywhereOf(d), now, at: d, apply: (v, moved) => kind === 'font' ? { edits: [Refs.edit(d, v)] } : this.everywhere(s, d, v, moved) });
    out.push({
      label: this.label(s), about: e && e.ref ? 'only here, in place of ' + s.text : about || (variable ? this.everywhereOf(s) : !e && s.text ? 'in place of ' + s.text : ''), now, at: s,
      lost: e && e.ref && !d ? this.set.has(Refs.low(this.name(e.ref) || '')) ? 'Bangs set ' + s.text.slice(0, e.end) + ' while the skin runs, each to its own' : 'Nothing here sets ' + s.text.slice(0, e.end) : '',
      apply: (v, moved) => kind === 'font' ? { edits: [Refs.edit(s, v)] } : this.here(s, d, v, moved),
    });
    return out;
  }
  everywhereOf(d) { return 'everywhere it’s used' + (this.set.has(Refs.low(d.key)) ? ', until a bang sets it' : ''); }
  here(s, d, c, moved) {
    const e = s.expr, inner = d && d.expr && (d.expr.color && d.expr.color.alpha || d.expr.alpha || d.passed.length), was = e && e.color || d && d.expr && d.expr.color || null, rest = e && e.alpha ? s.text.slice(e.end) : '';
    if (e && e.alpha && !moved && !inner) return { edits: [Refs.edit(s, Colors.write({ ...c, a: 255 }, { ...was, hex: false, alpha: false }) + rest)] };
    return { edits: [Refs.edit(s, Colors.write(c, was && { ...was, alpha: was.alpha || !!rest }))], note: moved && e && e.alpha && !e.alpha.plain ? e.alpha.text + ' is replaced too' : '' };
  }
  everywhere(s, d, c, moved) {
    const e = d.expr, was = e && e.color, plain = { ...c, a: 255 };
    if (!was || was.alpha) return { edits: [Refs.edit(d, Colors.write(c, was || null))] };
    // the innermost alpha is the one that counts
    const by = e.alpha ? d : d.passed.length ? d.passed[d.passed.length - 1] : s.expr.alpha ? s : null;
    if (!by) {
      if (!moved || ![...d.names].some(n => this.own.has(n))) return { edits: [Refs.edit(d, Colors.write(c, was))] };
      // elsewhere it has a transparency after it, which one of its own would push out
      return { edits: [Refs.edit(d, Colors.write(plain, was)), Refs.edit(s, s.text + ',' + c.a)], note: 'The transparency goes only into ' + this.label(s) + ', since others have their own' };
    }
    const rest = by === d ? d.text.slice(e.end) : '', first = Refs.edit(d, Colors.write(plain, was) + rest);
    if (!moved) return { edits: [first] };
    if (by === d) return { edits: [Refs.edit(d, Colors.write(plain, was) + d.text.slice(e.end, e.alpha.at) + c.a)], note: !e.alpha.plain ? 'The transparency ' + e.alpha.text + ' is replaced too' : '' };
    const a = by.expr.alpha;
    return { edits: [first, Refs.edit(by, String(c.a), by.from + a.at, by.to)], note: 'The transparency ' + a.text + ' is replaced in ' + this.label(by) };
  }

  /** An option of a section, or the one it gets from its styles, the last of them first. */
  inherited(f, section, key) {
    const own = this.find(section, key);
    if (own) return own;
    const by = this.find(section, '@Inherit') || this.find(section, 'MeterStyle');
    if (by) for (const n of this.expand(by.text).split('|').map(x => x.trim()).filter(Boolean).reverse()) { const d = this.find(n, key); if (d) return d; }
    return null;
  }
  /** The slot at the place of an option. */
  slotOf(kind, d) { return this.slots(kind, d.f, d.i).filter(x => !x.bang); }

  /** For line i, which has no font or color of its own, with the caret or a selection from a to b. */
  offer(kind, f, i, a, b) {
    const l = f.rows[i], s = f.at[i], out = [], main = kind === 'font' ? 'FontFace' : 'FontColor', word = kind === 'font' ? 'Face' : 'Color', write = v => kind === 'font' ? v : Colors.write(v, null);
    const add = more => { for (const c of more) if (!out.some(o => o.label === c.label && o.about === c.about)) out.push(c); };
    const fresh = (label, about, edits) => out.push({ label, about, now: null, apply: v => ({ edits: edits(write(v)) }) });
    // a new line under this one, or in its place if it is empty
    const line = (t, at = i) => f.rows[at].trim() ? { f, i: at, from: f.rows[at].length, to: f.rows[at].length, text: '\n' + t } : { f, i: at, from: 0, to: f.rows[at].length, text: t };
    const section = s ? s.name : '', n = Refs.low(section), key = /^\s*([^;=[\s][^=]*?)\s*=/.exec(l), of = '[' + section + ']';
    if (n === 'variables') {
      if (key) { const [x, y] = Refs.trim(l, l.indexOf('=') + 1, l.length), t = l.slice(x, y); fresh(key[1] + ' in ' + of, t ? 'in place of ' + t : '', v => [{ f, i, from: x, to: y, text: v }]); }
    } else if (s && !['rainmeter', 'metadata'].includes(n)) {
      const get = k => this.inherited(f, section, k), m = get('Meter'), meter = m ? Refs.low(m.text) : '', style = d => Refs.low(d.section) === n ? '' : 'the style that ' + of + ' has';
      const text = meter ? meter === 'string' : !get('Measure') && [...s.keys.keys()].some(k => /^(?:font|string|inline)|^(?:text|antialias|accuratetext)$/.test(k));
      if (text) {
        const inline = /^\s*InlineSetting(\d*)\s*=\s*(.*?)\s*$/i.exec(l), all = d => { const p = get('InlinePattern' + d); return !p || !p.text || p.text === '.*'; };
        let free = 1, whole = null;
        for (let d; (d = get('InlineSetting' + (free === 1 ? '' : free))) && d.text; free++) if (all(free === 1 ? '' : free)) { const x = this.slotOf(kind, d)[0]; if (x && Refs.low(d.text).startsWith(Refs.low(word))) whole = x; }
        const open = inline && /^(?:none)?$/i.test(inline[2]);
        if (open) { const [x, y] = Refs.trim(l, l.indexOf('=') + 1, l.length); fresh('InlineSetting' + inline[1] + ' in ' + of, inline[2] ? 'in place of ' + inline[2] : '', v => [{ f, i, from: x, to: y, text: word + ' | ' + v }]); }
        // one for all of the text wins over the meter's own option
        if (whole) add(this.choices(kind, whole, style(whole)));
        if (inline) {
          const num = free === 1 ? '' : free, p = get('InlinePattern' + num), last = Math.max(i, ...[...s.keys].filter(([k]) => /^inline(?:setting|pattern)\d*$/.test(k)).map(([, x]) => x));
          if (!open || String(num) !== inline[1]) fresh('A new InlineSetting' + num + ' in ' + of, 'for all of its text', v => [line('InlineSetting' + num + '=' + word + ' | ' + v + (p && p.text && p.text !== '.*' ? '\nInlinePattern' + num + '=.*' : ''), last)]);
        }
        const d = get(main);
        if (d) for (const x of this.slotOf(kind, d)) add(this.choices(kind, x, style(d)));
        if (!whole && (!d || Refs.low(d.section) !== n)) fresh('A new ' + main + ' in ' + of, '', v => [line(main + '=' + v)]);
      } else if (kind === 'color' && meter) {
        for (const [k, at] of s.keys) if (out.length < 5 && !/action/.test(k)) for (const x of this.slots(kind, f, at)) if (!x.bang) add(this.choices(kind, x));
        const k = { bar: 'BarColor', line: 'LineColor', histogram: 'PrimaryColor', roundline: 'LineColor', image: 'SolidColor' }[meter], d = k && get(k);
        if (d && Refs.low(d.section) !== n) for (const x of this.slotOf(kind, d)) add(this.choices(kind, x, style(d)));
        if (k && !(d && Refs.low(d.section) === n)) fresh('A new ' + k + ' in ' + of, '', v => [line(k + '=' + v)]);
      }
    }
    out.push(this.caret(kind, f, i, a, b));
    return out;
  }
  caret(kind, f, i, a, b) { const t = f.rows[i].slice(a, b); return { label: 'Only the ' + (kind === 'font' ? 'name' : 'color') + ', ' + (a < b ? 'in place of what is selected' : 'at the caret'), about: '', now: kind === 'font' ? t || null : Colors.parse(t), apply: v => ({ edits: [{ f, i, from: a, to: b, text: kind === 'font' ? v : Colors.write(v, Colors.parse(t)) }] }) }; }

  /** Everything the caret or a selection in line i can mean. The first is the likeliest. */
  at(kind, f, i, a, b = a) {
    const l = this.slots(kind, f, i), far = s => a < s.from ? s.from - a : a > s.to ? a - s.to : 0;
    if (!l.length) return this.offer(kind, f, i, a, b);
    const s = l.reduce((x, y) => far(y) < far(x) ? y : x), out = this.choices(kind, s);
    if (!s.expr && s.text) out.push(this.caret(kind, f, i, a, b));
    return out;
  }
}
if (typeof module !== 'undefined') { module.exports = Refs; if (typeof Colors === 'undefined') globalThis.Colors = require('./color.js'); }

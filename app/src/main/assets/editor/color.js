'use strict';
/** The colors in a skin's text: where they are, what they are, and how they are written. */
const Colors = {
  ONE: '\\d{1,3}(?:\\s*,\\s*\\d{1,3}){2,3}|[0-9A-Fa-f]{8}|[0-9A-Fa-f]{6}',

  /** {r, g, b, a} and how it is written, or null: 255,0,0 or 255,0,0,128 or FF0000 or FF000080. */
  parse(s) {
    const t = s.trim();
    if (/^(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$/.test(t)) {
      const n = i => parseInt(t.slice(i, i + 2), 16);
      return { r: n(0), g: n(2), b: n(4), a: t.length === 8 ? n(6) : 255, hex: true, alpha: t.length === 8, small: /[a-f]/.test(t) && !/[A-F]/.test(t) };
    }
    if (!/^\d{1,3}(?:\s*,\s*\d{1,3}){2,3}$/.test(t)) return null;
    const l = t.split(',').map(Number);
    return l.some(n => n > 255) ? null : { r: l[0], g: l[1], b: l[2], a: l.length > 3 ? l[3] : 255, hex: false, alpha: l.length > 3, gap: /,(\s*)/.exec(t)[1] };
  },
  /** c written the way w was. The transparency only if it was there or there is some. */
  write(c, w) {
    const l = [c.r, c.g, c.b]; if (w && w.alpha || c.a < 255) l.push(c.a);
    if (!w || !w.hex) return l.join(',' + (w && w.gap || ''));
    const s = l.map(n => n.toString(16).padStart(2, '0')).join(''); return w.small ? s : s.toUpperCase();
  },

  /** The variables that some option uses as a color. */
  used(lines) {
    const u = new Set();
    let s = '';
    lines.forEach((l, i) => { const m = /^\s*\[([^\]]+)\]/.exec(l); if (m) s = m[1].trim().toLowerCase(); else if (l.includes('#') && s !== 'variables') for (const x of Colors.at(lines, i, null, s)) if (x.name) u.add(x.name.toLowerCase()); });
    return u;
  },

  /** The colors of line i: {from, to, color} or {from, to, name, alpha} for a variable, maybe with a transparency of its own, or {from, to, empty}. used: for what stands in [Variables], or null for none of that. */
  at(lines, i, used, section) {
    const line = lines[i], eq = line.indexOf('='), out = [];
    if (eq < 0 || /^\s*[;[]/.test(line)) return out;
    const key = line.slice(0, eq).trim(), off = eq + 1, value = line.slice(off), one = `(${Colors.ONE})(?![\\w,.])|#([^#\\s]+)#(?:\\s*,\\s*\\d{1,3})?(?![\\w,.])`;
    const add = (from, m) => { const c = m[0] && Colors.parse(m[0]); if (m[0] && m[0][0] === '#') { const e = m[0].indexOf('#', 1), a = m[0].slice(e + 1).replace(/[\s,]/g, ''); out.push({ from, to: from + m[0].length, name: m[0].slice(1, e), alpha: a ? Math.min(255, +a) : null }); } else if (c) out.push({ from, to: from + m[0].length, color: c }); };
    // before what comes in m stands the color, or a variable for it
    const all = r => { for (const m of value.matchAll(new RegExp(r + `(${one})`, 'gi'))) { const w = m[m.length - 3]; add(off + m.index + m[0].length - w.length, [w]); } };
    if ((section === undefined ? Colors.section(lines, i) : section) === 'variables') {
      if (!used) return out;
      const t = value.trim(), c = Colors.parse(t), n = key.toLowerCase();
      if (c && (used.has(n) || /colou?r|tint/.test(n) || (c.hex ? /[a-f]/i.test(t) : Math.max(c.r, c.g, c.b, c.alpha ? c.a : 0) > 31 && !/pad|marg|pos|size|crop|rect|offset|matrix|area|scale|edge|border|width|height/.test(n)))) add(off + value.indexOf(t), [t]);
      return out;
    }
    if (/(?:color|tint)\d*$/i.test(key)) {
      const lead = value.length - value.trimStart().length, t = value.trim();
      if (!t) out.push({ from: off + lead, to: off + lead, empty: true }); else if (new RegExp(`^(?:${one})$`, 'i').test(t)) add(off + lead, [t]);
      return out;
    }
    if (/^inlinesetting\d*$/i.test(key)) { all('^\\s*Color\\s*\\|\\s*'); all('^\\s*Shadow\\s*(?:\\|[^|]*){3}\\|\\s*'); }
    if (!/action|command/i.test(key)) {
      all('(?:^|\\|)\\s*(?:Fill|Stroke)\\s+Color\\s+');
      // a gradient: an angle or a place, then colors, each with where it is
      if (/^[^|;]*\|/.test(value)) for (const m of value.matchAll(new RegExp(`(\\|\\s*)(${one})\\s*;\\s*[\\d.]+\\s*(?=\\||$)`, 'gi'))) add(off + m.index + m[1].length, [m[2]]);
    }
    for (const m of value.matchAll(new RegExp(`(!SetOption(?:Group)?\\s+(?:"[^"]*"|[^\\s"\\]]+)\\s+"?\\w*(?:Color|Tint)\\d*"?\\s+"?)(${one})`, 'gi'))) add(off + m.index + m[1].length, [m[2]]);
    return out.sort((a, b) => a.from - b.from);
  },
  section(lines, i) { for (; i >= 0; i--) { const m = /^\s*\[([^\]]+)\]/.exec(lines[i]); if (m) return m[1].trim().toLowerCase(); } return ''; },

  hsv(c) {
    const r = c.r / 255, g = c.g / 255, b = c.b / 255, v = Math.max(r, g, b), d = v - Math.min(r, g, b);
    const h = !d ? 0 : v === r ? ((g - b) / d + 6) % 6 : v === g ? (b - r) / d + 2 : (r - g) / d + 4;
    return { h: h * 60, s: v ? d / v : 0, v };
  },
  rgb(h, s, v) { const f = n => { const k = (n + h / 60) % 6; return Math.round(255 * (v - v * s * Math.max(0, Math.min(k, 4 - k, 1)))); }; return { r: f(5), g: f(3), b: f(1) }; },
  css: c => `rgba(${c.r},${c.g},${c.b},${c.a / 255})`,
};
if (typeof module !== 'undefined') module.exports = Colors;

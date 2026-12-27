'use strict';
/** Colors as skins write them. Where they stand is for refs.js to say. */
const Colors = {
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

  hsv(c) {
    const r = c.r / 255, g = c.g / 255, b = c.b / 255, v = Math.max(r, g, b), d = v - Math.min(r, g, b);
    const h = !d ? 0 : v === r ? ((g - b) / d + 6) % 6 : v === g ? (b - r) / d + 2 : (r - g) / d + 4;
    return { h: h * 60, s: v ? d / v : 0, v };
  },
  rgb(h, s, v) { const f = n => { const k = (n + h / 60) % 6; return Math.round(255 * (v - v * s * Math.max(0, Math.min(k, 4 - k, 1)))); }; return { r: f(5), g: f(3), b: f(1) }; },
  css: c => `rgba(${c.r},${c.g},${c.b},${c.a / 255})`,
};
if (typeof module !== 'undefined') module.exports = Colors;

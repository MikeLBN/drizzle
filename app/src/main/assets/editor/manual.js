'use strict';
/** Where Rainmeter's manual explains a word of a skin. index is manual.json; without a sure match there is none, rather than a wrong one. */
class Manual {
  constructor(index) { this.pages = index.pages; this.groups = index.groups; }

  group(name) { const g = this.groups[name]; return typeof g === 'string' ? this.groups[g] : g || null; }
  /** A name of a group, MeasureName7 by what is said of MeasureNameN. */
  get(group, name) {
    const g = this.group(group), n = name.toLowerCase(), own = k => g && Object.prototype.hasOwnProperty.call(g, k) && Array.isArray(g[k]) ? g[k] : null;
    return own(n) || (/\d$/.test(n) ? own(n.replace(/\d+$/, '#')) : null);
  }

  /** What stands at col of line i: {name, from, to, page, id}, or {name, from, to, own} for what only Drizzle has. */
  at(lines, i, col) {
    const line = lines[i] || '', word = (from, to, found) => found && { name: line.slice(from, to), from, to, ...Array.isArray(found) ? { page: found[0], id: found[1] } : found };
    if (/^\s*;/.test(line) || col < 0 || col > line.length) return null;
    const over = (r, l = line, off = 0) => { for (const m of l.matchAll(r)) { const a = m.index + off; if (a <= col && col <= a + m[0].length) return m; } return null; };
    const head = /^\s*\[([^\]]+)\]/.exec(line);
    if (head) { const a = line.indexOf('['); return col >= a && col <= a + head[1].length + 2 ? word(a, a + head[1].length + 2, this.get('section', head[1].trim())) : null; }
    const eq = line.indexOf('=');
    if (eq < 0) return null;
    const key = line.slice(0, eq).trim(), start = line.indexOf(key), s = this.section(lines, i);
    if (col <= eq) return key && col >= start && col <= start + key.length ? word(start, start + key.length, this.option(key, s)) : null;

    const value = line.slice(eq + 1), off = eq + 1, trimmed = value.trim(), v = off + value.indexOf(trimmed), k = key.toLowerCase();
    let m = over(/!\w+/g);
    if (m) return word(m.index, m.index + m[0].length, m[0].toLowerCase() === '!android' ? { own: 'bang' } : this.get('bang', m[0]) || this.get('bang', m[0].replace(/^!rainmeter/i, '!')));
    m = over(/\b(?:Play|PlayLoop|PlayStop)\b/gi);
    if (m && /\[\s*$/.test(line.slice(0, m.index))) return word(m.index, m.index + m[0].length, this.get('bang', m[0]));
    m = over(/#[^#\s[\]]+#|\$Mouse[XY](?::%)?\$|\[[$#][^\[\]]+\]/gi);
    if (m) {
      // [#Name] is the same variable as #Name#
      const n = m[0].replace(/^\[#(.*)\]$/, '#$1#').replace(/@\d+(?=[#\]]$)/, ''), f = this.get('variable', n);
      if (f) return word(m.index, m.index + m[0].length, f);
    }
    if (k === 'measure' || k === 'meter' || k === 'plugin') {
      if (!trimmed || col < v) return null;
      if (k === 'plugin' && plugin(trimmed) === 'android') return word(v, v + trimmed.length, { own: 'plugin' });
      return word(v, v + trimmed.length, this.get((k === 'plugin' ? 'measure' : k) + ' ' + plugin(trimmed), ''));
    }
    if (s.kind === 'meter' && s.type === 'shape' && /^shape\d*$/.test(k)) {
      m = over(/(^|\|)(\s*)([A-Za-z]+\d?)/g, value, off);
      if (m) { const a = m.index + off + m[1].length + m[2].length; if (col >= a) return word(a, a + m[3].length, this.get('shape', m[3])); }
    }
    return null;
  }

  /** The section a line is in: its name, and whether it is a measure or a meter and of which type. */
  section(lines, i) {
    let a = i; while (a >= 0 && !/^\s*\[[^\]]+\]/.test(lines[a])) a--;
    if (a < 0) return { name: '', kind: '', type: '' };
    const s = { name: /\[([^\]]+)\]/.exec(lines[a])[1].trim().toLowerCase(), kind: '', type: '' };
    let of = '';
    for (let k = a + 1; k < lines.length && !/^\s*\[[^\]]+\]/.test(lines[k]); k++) {
      const m = /^\s*(measure|meter|plugin)\s*=\s*(.*?)\s*$/i.exec(lines[k]);
      if (!m) continue;
      const n = m[1].toLowerCase();
      if (n === 'plugin') of = of || plugin(m[2]); else if (!s.kind) { s.kind = n; s.type = plugin(m[2]); }
    }
    if (s.kind === 'measure' && s.type === 'plugin' && of) s.type = of;
    return s;
  }

  option(key, s) {
    if (/^drizzleignore$/i.test(key)) return s.name === 'rainmeter' ? { own: 'ignore' } : null;
    const any = this.get('any', key);
    if (any) return any;
    if (s.name === 'variables' || !s.name) return null;
    if (s.name === 'metadata') return this.get('metadata', key);
    if (s.name === 'rainmeter') return this.get('rainmeter', key) || this.get('mouse', key);
    if (s.kind) {
      if (s.type === 'android' && s.kind === 'measure' && !this.get('measure', key) && !/^plugin$/i.test(key)) return { own: 'plugin' };
      if (/^plugin$/i.test(key)) return s.kind === 'measure' ? this.get('measure plugin', 'Plugin') : null;
      const own = s.kind + ' ' + s.type, g = this.group(own);
      return this.get(own, key) || this.get(s.kind, key) || (g && g['*'] ? this.get(g['*'], key) : null) || (s.kind === 'meter' ? this.get('mouse', key) : null);
    }
    // a style for other sections doesn't say for which: only what means the same in every meter that has it
    const all = this.get('meter', key);
    if (all) return all;
    const f = new Map();
    for (const g of Object.keys(this.groups)) if (g.startsWith('meter ')) { const x = this.get(g, key); if (x) f.set(x.join('#'), x); }
    if (f.size > 1) return null;
    return [...f.values()][0] || this.get('image', key) || this.get('mouse', key);
  }

  address(f) { return 'https://docs.rainmeter.net/' + this.pages[f.page] + (f.id && f.id[0] !== '=' ? '#' + encodeURIComponent(f.id) : ''); }
}
/** Plugins\WebParser.dll, "WebParser" and PowerPlugin are the measures WebParser and Power. */
function plugin(v) { return v.replace(/^"|"$/g, '').replace(/^.*[\\/]/, '').replace(/\.dll$/i, '').toLowerCase().replace(/(.)plugin$/, '$1'); }
if (typeof module !== 'undefined') module.exports = Manual;

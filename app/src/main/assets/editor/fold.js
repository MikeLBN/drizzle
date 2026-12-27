'use strict';
/**
 * A file with some of its sections folded. full is always the whole file; view() is what the text box holds, the same without the
 * lines after each folded header. Every edit in the box becomes one of full, and its history is kept here too,
 * because the box forgets its own when a fold changes its text. All places are in full unless it says view.
 */
class Folds {
  constructor(text) { this.full = text; this.shut = []; this.past = []; this.next = []; this.made = null; }

  /** The sections with lines to fold: from its header's end to the line break before the next header, or the file's end. */
  sections() {
    if (this.made && this.made.of === this.full) return this.made;
    const l = this.full.split('\n'), out = [], nth = new Map();
    let at = 0, s = null;
    const close = (i, stop) => { if (s && i > s.line + 1) { s.stop = stop; s.lines = i - s.line - 1; out.push(s); } };
    l.forEach((x, i) => {
      const m = /^\s*\[([^\]]+)\]/.exec(x);
      if (m) {
        close(i, at - 1);
        const n = m[1].trim().toLowerCase(), k = nth.get(n) || 0; nth.set(n, k + 1);
        s = { name: n + '#' + k, line: i, from: at, end: at + x.length };
      }
      at += x.length + 1;
    });
    close(l.length, this.full.length);
    out.of = this.full;
    return this.made = out;
  }
  folded() { const shut = new Set(this.shut); return this.sections().filter(s => shut.has(s.end)); }
  view() { let v = '', at = 0; for (const s of this.folded()) { v += this.full.slice(at, s.end); at = s.stop; } return v + this.full.slice(at); }
  /** A place in the view. The end of a folded header is before its hidden lines. */
  toFull(v) { for (const s of this.folded()) { if (v <= s.end) break; v += s.stop - s.end; } return v; }
  toView(p) { let less = 0; for (const s of this.folded()) { if (p <= s.end) break; less += Math.min(p, s.stop) - s.end; } return p - less; }
  /** What a selection in the view stands for: also the hidden lines between its ends, or after its end if it goes on to the end of the file. */
  range(s, e) {
    const x = this.toFull(s), l = this.folded().pop();
    let y = this.toFull(e);
    if (l && s < e && y === l.end && l.stop === this.full.length && (s === 0 || x < l.from)) y = l.stop;
    return [x, y];
  }

  set(open, sections) { const l = new Set(this.shut); for (const s of sections) if (open) l.delete(s.end); else l.add(s.end); this.shut = [...l].sort((a, b) => a - b); }
  toggle(s) { this.set(this.shut.includes(s.end), [s]); }
  /** Shows the lines from x to y. */
  reveal(x, y) { this.set(true, this.folded().filter(s => s.end < y && x <= s.stop)); }
  names() { return this.folded().map(s => s.name); }
  fold(names) { this.set(false, this.sections().filter(s => names.includes(s.name))); }

  put(x, y, s) {
    const more = s.length - (y - x);
    this.full = this.full.slice(0, x) + s + this.full.slice(y);
    const ends = new Set(this.sections().map(k => k.end));
    this.shut = this.shut.filter(h => h < x || h >= y).map(h => h < x ? h : h + more).filter(h => ends.has(h));
    // what was changed is never out of sight
    this.reveal(x, x + s.length);
  }
  /** Puts s in the place of what is from x to y. was: the selection before, for the history. Gives back where the caret goes. */
  edit(x, y, s, was) {
    const out = this.full.slice(x, y), e = this.past[this.past.length - 1], now = Date.now();
    if (!out && !s) return x;
    // typing goes back a word at a time
    if (e && !this.next.length && now - e.time < 1500 && !out && !e.out && s.length === 1 && x === e.x + e.in.length && !(/\s/.test(s) && !/\s$/.test(e.in)) && !/\n/.test(s + e.in)) { e.in += s; e.time = now; }
    else if (e && !this.next.length && now - e.time < 1500 && !s && !e.in && out.length === 1 && y === e.x && !/\n/.test(out + e.out)) { e.out = out + e.out; e.x = x; e.time = now; }
    else { this.past.push({ x, out, in: s, was: was || [x, y], time: now }); if (this.past.length > 3000) this.past.shift(); }
    this.next = [];
    this.put(x, y, s);
    return x + s.length;
  }
  /** The selection after it, or null if there is nothing to take back. */
  undo() { let e = this.past.pop(); if (!e) return null; for (;; e = this.past.pop()) { this.next.push(e); this.put(e.x, e.x + e.in.length, e.out); if (!e.tied) return e.was; } }
  redo() { let e = this.next.pop(); if (!e) return null; for (;; e = this.next.pop()) { e.time = 0; this.past.push(e); this.put(e.x, e.x + e.out.length, e.in); if (!(this.next.length && this.next[this.next.length - 1].tied)) return [e.x + e.in.length, e.x + e.in.length]; } }
  /** Several edits, [x, y, s] each, that go back in one step. Gives back where the first of them ends. */
  edits(l, was) {
    let last = this.past[this.past.length - 1]; if (last) last.time = 0;
    let to = 0, tied = false;
    for (const [x, y, s] of [...l].sort((a, b) => b[0] - a[0])) {
      this.edit(x, y, s, was);
      const e = last; last = this.past[this.past.length - 1];
      if (last !== e) { last.time = 0; if (tied) last.tied = true; tied = true; }
      to = l[0][0] === x ? x + s.length : l[0][0] > x ? to + s.length - (y - x) : to;
    }
    return to;
  }

  /** The box holds now after an edit of its view. s and e: its selection before, null if nobody knows. how: the browser's word for it. */
  typed(now, s, e, how) {
    const v = this.view(), more = now.length - v.length;
    if (now === v) return null;
    const known = s !== null && !/history|Drop/.test(how || ''), was = s === null ? null : [this.toFull(s), this.toFull(e)];
    if (known && e + more >= s && now.startsWith(v.slice(0, s)) && now.endsWith(v.slice(e))) {
      const [x, y] = this.range(s, e);
      return this.edit(x, y, now.slice(s, e + more), was);
    }
    // Delete at the end of a folded header takes the first line break after it
    if (known && s === e && more === -1 && /Forward/.test(how) && now === v.slice(0, s) + v.slice(s + 1)) { const x = this.toFull(s); return this.edit(x, x + 1, '', was); }
    let a = 0, b = 0;
    while (a < now.length && a < v.length && now[a] === v[a]) a++;
    while (b < now.length - a && b < v.length - a && now[now.length - 1 - b] === v[v.length - 1 - b]) b++;
    // nobody chose to delete hidden lines here, so they stay
    const x = this.toFull(a), y = this.toFull(v.length - b), hidden = this.folded().filter(k => k.end >= x && k.stop <= y && x < y).map(k => this.full.slice(k.end, k.stop)).join('');
    return this.edit(x, y, now.slice(a, now.length - b) + hidden, was);
  }
}
if (typeof module !== 'undefined') module.exports = Folds;

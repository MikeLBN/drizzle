'use strict';
// node --test tools/fold.test.js: whatever is done in the box, the hidden lines stay in the file
const test = require('node:test'), is = require('node:assert').strictEqual, same = require('node:assert').deepStrictEqual, Folds = require('../app/src/main/assets/editor/fold.js');
const file = '; top\n[Rainmeter]\nUpdate=1000\n\n[Empty]\n[A]\nMeter=String\nText=Hi\n\n[B]\nX=1\nY=2';
const all = () => { const f = new Folds(file); f.set(false, f.sections()); return f; };
/** As a browser does it: the selection s to e of the view becomes w. */
const type = (f, s, e, w, how) => { const v = f.view(); return f.typed(v.slice(0, s) + w + v.slice(e), s, e, how); };
const at = (f, w) => f.view().indexOf(w), folded = '; top\n[Rainmeter]\n[Empty]\n[A]\n[B]';

test('what shows', () => {
  const f = all();
  is(f.view(), folded); is(f.full, file);
  same(f.folded().map(s => [s.name, s.lines]), [['rainmeter#0', 2], ['a#0', 3], ['b#0', 2]]);
  for (let i = 0; i <= folded.length; i++) is(f.toView(f.toFull(i)), i);
  is(f.toView(file.indexOf('Hi')), at(f, '[A]') + 3);
  f.toggle(f.sections()[1]); is(f.view(), folded.replace('[A]', '[A]\nMeter=String\nText=Hi\n'));
});
test('typing in what shows', () => {
  const f = all();
  type(f, 0, 0, 'x'); is(f.full, 'x' + file); is(f.view(), 'x' + folded);
  const f2 = all(), p = at(f2, '[A]') + 2;
  type(f2, p, p, 'b'); is(f2.full, file.replace('[A]', '[Ab]')); is(f2.view(), folded.replace('[A]', '[Ab]'));
});
test('at the edges of a fold', () => {
  let f = all(), p = at(f, '[A]') + 3;
  is(type(f, p, p, '\n'), f.full.indexOf('[A]') + 4); is(f.full, file.replace('[A]', '[A]\n')); is(f.view().includes('Text=Hi'), true); same(f.names(), ['rainmeter#0', 'b#0']);
  f = all(); type(f, p, p, 'x'); is(f.full, file.replace('[A]', '[A]x')); is(f.view(), folded.replace('[A]', '[A]x'));
  f = all(); type(f, p, p + 1, '', 'x'); is(f.full.includes('Text=Hi'), false, 'a selection over it takes it along');
  f = all(); f.typed(folded.replace('[A]\n', '[A]'), p, p, 'deleteContentForward'); is(f.full, file.replace('[A]\n', '[A]')); is(f.view().includes('Text=Hi'), true);
  f = all(); f.typed(folded.replace('[A]\n', '[A]'), p + 1, p + 1, 'deleteContentBackward'); is(f.full, file.replace('\n[B]', '[B]')); is(f.view().includes('Text=Hi'), true);
  f = all(); f.typed(folded.replace('[A]', '[A'), p, p, 'deleteContentBackward'); is(f.full, file.replace('[A]', '[A')); is(f.view().includes('Text=Hi'), true);
  f = all(); const b = at(f, '[B]'); type(f, b, b, '\n'); is(f.full, file.replace('[B]', '\n[B]')); is(f.view(), folded.replace('[A]', '[A]\nMeter=String\nText=Hi\n').replace('[B]', '\n[B]'));
});
test('selections over folds', () => {
  const f = all();
  same(f.range(0, folded.length), [0, file.length]);
  let [x, y] = f.range(at(f, '[A]'), at(f, '[B]')); is(file.slice(x, y), '[A]\nMeter=String\nText=Hi\n\n');
  [x, y] = f.range(at(f, '[A]'), at(f, '[A]') + 3); is(file.slice(x, y), '[A]');
  [x, y] = f.range(at(f, '[B]'), folded.length); is(file.slice(x, y), '[B]');
  type(f, 0, folded.length, 'new'); is(f.full, 'new'); f.undo(); is(f.full, file);
  // when nobody knows the selection, only what showed goes
  const g = all(); g.typed('; top\n[B]', null, null); is(g.full.includes('Text=Hi') && g.full.includes('Update=1000') && !g.full.includes('[A]'), true);
});
test('back and forth', () => {
  const f = all(); let p = at(f, '[Empty]') + 6;
  for (const c of 'xy') { type(f, p, p, c); p++; }
  is(f.full, file.replace('[Empty]', '[Emptyxy]')); f.undo(); is(f.full, file); is(f.view(), folded); is(f.undo(), null);
  f.redo(); is(f.full, file.replace('[Empty]', '[Emptyxy]'));
  f.edit(f.full.indexOf('Hi'), f.full.indexOf('Hi') + 2, 'Ho'); f.set(false, f.sections()); f.undo();
  is(f.view().includes('Text=Hi'), true, 'what goes back shows');
});
test('names stay with their file', () => {
  const f = new Folds(file + '\n[a]\nZ=1'); f.fold(['a#1']); is(f.view(), file + '\n[a]'); same(f.names(), ['a#1']);
});
test('a lot of anything', () => {
  let r = 7; const n = k => (r = r * 48271 % 2147483647) % k;
  for (let round = 0; round < 400; round++) {
    const f = new Folds(file + '\n' + file), was = [];
    for (let i = 0; i < 25; i++) {
      for (const s of f.sections()) if (n(3) === 0) f.toggle(s);
      const v = f.view(), hidden = f.folded().map(s => f.full.slice(s.end, s.stop)), caret = n(v.length + 1), kind = n(6);
      was.push(f.full);
      if (kind < 3) { const w = ['a', '\n', '[C]\nQ=1\n', ']', '['][n(5)]; f.typed(v.slice(0, caret) + w + v.slice(caret), caret, caret, 'insertText'); is(f.full.length, was[i].length + w.length); }
      else if (kind === 3 && caret) f.typed(v.slice(0, caret - 1) + v.slice(caret), caret, caret, 'deleteContentBackward');
      else if (kind === 4 && caret < v.length) f.typed(v.slice(0, caret) + v.slice(caret + 1), caret, caret, 'deleteContentForward');
      else if (kind === 5) f.typed(v.slice(0, caret) + v.slice(caret + 4), null, null);
      if (f.full === was[i]) { was.pop(); i--; continue; }
      for (const h of hidden) if (kind !== 4) is(f.full.includes(h), true); else is(f.full.includes(h.slice(1)), true);
      is(f.view().length <= f.full.length, true);
    }
    while (f.undo()) if (n(4) === 0) f.set(false, f.sections());
    is(f.full, file + '\n' + file);
  }
});
test('several edits, one step', () => {
  const f = all(), x = file.indexOf('1000'), y = file.indexOf('Hi');
  is(f.edits([[y, y + 2, 'Hello'], [x, x + 4, '5']], [y, y]), y + 2);
  const now = file.replace('1000', '5').replace('Hi', 'Hello');
  is(f.full, now); same(f.undo(), [y, y]); is(f.full, file); is(f.undo(), null);
  f.redo(); is(f.full, now); is(f.redo(), null); f.undo(); is(f.full, file);
});

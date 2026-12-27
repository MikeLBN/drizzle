'use strict';
const test = require('node:test'), is = require('node:assert').strictEqual, same = require('node:assert').deepStrictEqual, C = require('../app/src/main/assets/editor/color.js');
test('written as it was', () => {
  const to = (was, c) => C.write(c, C.parse(was)), red = { r: 255, g: 0, b: 10, a: 255 }, half = { ...red, a: 128 };
  is(to('1,2,3', red), '255,0,10'); is(to('1, 2, 3', red), '255, 0, 10'); is(to('1,2,3', half), '255,0,10,128'); is(to('1,2,3,4', red), '255,0,10,255');
  is(to('ABCDEF', red), 'FF000A'); is(to('abcdef', half), 'ff000a80'); is(to('ABCDEF00', red), 'FF000AFF'); is(C.write(half, null), '255,0,10,128');
  is(C.parse('256,0,0'), null); is(C.parse('1,2'), null); is(C.parse('ABCDE'), null);
});
test('hue and back', () => { for (let i = 0; i < 4096; i++) { const c = { r: i % 16 * 17, g: (i >> 4) % 16 * 17, b: (i >> 8) * 17 }, h = C.hsv(c); same(C.rgb(h.h, h.s, h.v), c); } });

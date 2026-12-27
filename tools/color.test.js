'use strict';
const test = require('node:test'), is = require('node:assert').strictEqual, same = require('node:assert').deepStrictEqual, C = require('../app/src/main/assets/editor/color.js');
const skin = `[Variables]
Sky=161,198,234
Back=14,19,29,190
Pad=5,10,5,10
Padding=40,10,50,10
Every=150000
Night=0a0b0c
Dark=1,2,3
Text=255,255,255
MyColor=1,2,3
Formula=(2+1),2,3
[A]
Padding=50,60,70,80
SolidColor=(200+55),0,0
FontColor=#Dark#
FontColor2= 255, 0, 0
ImageTint=FF000080
BarColor=
LineColor3=#Sky#,20
SolidColor2=300,0,0
; FontColor=1,2,3
Shape=Rectangle 0,0,100,100 | Fill Color 1,2,3,4 | StrokeWidth 2 | Stroke Color #Sky# | Fill LinearGradient G
G=180 | 255,0,0,255 ; 0.0 | 00FF00 ; 0.5 | #Sky# ; 1
InlineSetting=Color | 9,8,7
InlineSetting2=Shadow | 2 | 2 | 3.5 | 150,150,150,200
InlineSetting3=Size | 12
Crop=1 | 5,6,7
LeftMouseUpAction=[!SetOption A FontColor "255,1,2,3"][!SetOption A X 200,200,200]
ColorMatrix1=1; 0; 0; 0; 0
W=100,100,100`.split('\n');
const used = C.used(skin), at = i => C.at(skin, i, used).map(x => x.name ? '#' + x.name : x.empty ? 'empty' : skin[i].slice(x.from, x.to));
test('where colors are', () => {
  same([...used].sort(), ['dark', 'sky']);
  const want = { 1: ['161,198,234'], 2: ['14,19,29,190'], 6: ['0a0b0c'], 7: ['1,2,3'], 8: ['255,255,255'], 9: ['1,2,3'], 14: ['#Dark'], 15: ['255, 0, 0'], 16: ['FF000080'], 17: ['empty'], 18: ['#Sky'], 21: ['1,2,3,4', '#Sky'], 22: ['255,0,0,255', '00FF00', '#Sky'], 23: ['9,8,7'], 24: ['150,150,150,200'], 27: ['255,1,2,3'] };
  skin.forEach((l, i) => same(at(i), want[i] || [], l));
});
test('written as it was', () => {
  const to = (was, c) => C.write(c, C.parse(was)), red = { r: 255, g: 0, b: 10, a: 255 }, half = { ...red, a: 128 };
  is(to('1,2,3', red), '255,0,10'); is(to('1, 2, 3', red), '255, 0, 10'); is(to('1,2,3', half), '255,0,10,128'); is(to('1,2,3,4', red), '255,0,10,255');
  is(to('ABCDEF', red), 'FF000A'); is(to('abcdef', half), 'ff000a80'); is(to('ABCDEF00', red), 'FF000AFF'); is(C.write(half, null), '255,0,10,128');
  is(C.parse('256,0,0'), null); is(C.parse('1,2'), null); is(C.parse('ABCDE'), null);
});
test('hue and back', () => { for (let i = 0; i < 4096; i++) { const c = { r: i % 16 * 17, g: (i >> 4) % 16 * 17, b: (i >> 8) * 17 }, h = C.hsv(c); same(C.rgb(h.h, h.s, h.v), c); } });

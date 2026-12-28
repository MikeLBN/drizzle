'use strict';
// node --test tools/refs.test.js: every font and color of the suite that ships and of another, and how skins write them elsewhere
const test = require('node:test'), assert = require('node:assert'), is = assert.strictEqual, same = assert.deepStrictEqual, fs = require('fs'), path = require('path');
const Refs = require('../app/src/main/assets/editor/refs.js'), C = require('../app/src/main/assets/editor/color.js'), low = s => s.toLowerCase();
const all = path.join(__dirname, '../app/src/main/assets/Defaults'), unzip = (...a) => require('child_process').execFileSync('unzip', a), zip = path.join(__dirname, '../app/src/test/resources/HistogramW11.zip');
const skins = p => /\.(ini|inc)$/i.test(p), text = b => (b[0] === 0xff && b[1] === 0xfe ? b.toString('utf16le') : b.toString()).replace(/^\ufeff/, '').replace(/\r\n?/g, '\n');
const texts = new Map([
  ...unzip('-Z1', zip).toString().split('\n').filter(skins).map(p => [p, text(unzip('-p', zip, p))]),
  ...fs.readdirSync(path.join(all, 'Drizzle'), { recursive: true }).filter(skins).map(p => ['Drizzle/' + p, text(fs.readFileSync(path.join(all, 'Drizzle', p)))]),
]);
/** A skin's files and which one each option counts from, as the phone does it. */
function load(ini, texts) {
  const files = [], from = {}, up = p => p.slice(0, p.lastIndexOf('/') + 1);
  (function read(p) {
    p = [...texts.keys()].find(k => low(k) === low(p));
    assert(p, 'an include that is not there in ' + ini);
    files.push({ p, rows: texts.get(p).split('\n') });
    let s = '';
    for (const l of texts.get(p).split('\n')) {
      const h = /^\s*\[([^\]]+)\]/.exec(l), m = /^\s*([^;=\s][^=]*?)\s*=\s*(.*?)\s*$/.exec(l);
      if (h) s = low(h[1]);
      else if (m && /^@include/i.test(m[1])) read((/^#(@|CURRENTPATH)#/i.test(m[2]) ? '' : up(p)) + m[2].replace(/^#@#/, ini.split('/')[0] + '/@Resources/').replace(/^#CURRENTPATH#/i, up(ini)).replace(/\\/g, '/'));
      else if (m) from[s + '\n' + low(m[1])] = p;
    }
  })(ini);
  return { files, from };
}
/** The files after a change. */
function change(files, edits) {
  const out = files.map(f => ({ p: f.p, rows: [...f.rows] }));
  for (const e of [...edits].sort((a, b) => b.from - a.from)) { const r = out.find(f => f.p === e.f.p).rows; r[e.i] = r[e.i].slice(0, e.from) + e.text + r[e.i].slice(e.to); }
  return out.map(f => ({ p: f.p, rows: f.rows.join('\n').split('\n') }));
}
const NEW = { color: { r: 201, g: 102, b: 3, a: 77 }, font: 'Some Font' }, eq = (kind, a, b) => kind === 'font' ? is(a, b) : same(a && [a.r, a.g, a.b, a.a], [b.r, b.g, b.b, b.a]);

test('every font and color of two suites can be changed, and only it', () => {
  const seen = new Set(); let n = 0;
  for (const ini of texts.keys()) if (/\.ini$/i.test(ini)) {
    const { files, from } = load(ini, texts);
    for (const f of files) {
      const mine = [f, ...files.filter(x => x !== f)], r = new Refs(mine, from);
      f.rows.forEach((l, i) => {
        for (const kind of ['font', 'color']) {
          const slots = r.slots(kind, f, i);
          if (!/^\s*;/.test(l) && !seen.has(kind + l)) { seen.add(kind + l); if (kind === 'color' ? /^\s*\w*(colou?r|tint)\d*\s*=|color\s*\||(fill|stroke) color|^\w+\s*=\s*\d+(\s*,\s*\d+){2,3}\s*$|"\d+(\s*,\s*\d+){2,3}"/i.test(l) && !/^\s*padding/i.test(l) : /fontface|face\s*\|/i.test(l)) assert(slots.length, ini + ' ' + f.p + ': ' + l); if (process.env.LIST) console.log((slots.length ? kind + ' ' + slots.map(s => '<' + s.text + '>').join(' ') : 'none') + ' in ' + l.slice(0, 200)); }
          slots.forEach((s, at) => {
            const now = r.now(kind, s), choices = r.choices(kind, s);
            assert(now || !s.text || /[[(]/.test(s.text) || s.expr && s.expr.ref, f.p + ': ' + l);
            for (const c of choices) {
              n++;
              const v = NEW[kind], { edits } = c.apply(v, true), after = change(mine, edits), q = new Refs(after, from), k = q.slots(kind, q.files[0], i)[at];
              assert(k, 'gone: ' + l + ' > ' + q.files[0].rows[i]); eq(kind, q.now(kind, k), v);
              after.forEach((x, j) => { is(x.rows.length, mine[j].rows.length); x.rows.forEach((y, z) => is(y.split('=')[0], mine[j].rows[z].split('=')[0])); });
              // the same transparency: what gives it stays as it is
              if (kind === 'color' && now) {
                const { edits } = c.apply({ ...v, a: now.a }, false), q = new Refs(change(mine, edits), from), k = q.slots(kind, q.files[0], i)[at];
                eq(kind, q.now(kind, k), { ...v, a: now.a }); is(edits.length, 1);
                if (s.expr && s.expr.alpha) assert(k.text.endsWith(s.expr.alpha.text), k.text);
              }
            }
          });
          // where there is none, whatever is offered can be read again
          if (!slots.length) for (const c of r.offer(kind, f, i, l.length, l.length)) {
            const v = NEW[kind], { edits } = c.apply(v, true), after = change(mine, edits);
            assert(edits.length); if (/^A new|InlineSetting/.test(c.label)) { const q = new Refs(after, from); assert(edits.some(e => { const x = q.files.find(y => y.p === e.f.p); return [e.i, e.i + 1].some(z => x.rows[z] !== undefined && q.slots(kind, x, z).some(s => { const w = q.now(kind, s); return kind === 'font' ? w === v : w && w.b === 3; })); }), c.label + ' at ' + l); }
          }
        }
      });
    }
  }
  console.log('# ' + n + ' choices tried');
});

const ini = `[Rainmeter]
@Include=Look.inc
[Variables]
Accent=#Sky#
Soft=#Text#,160
N=2
Empty=
Width=120
[Style]
FontFace=#Font#
FontColor=#Text#
InlineSetting=Face | Old
InlineSetting2=Size | 12
InlineSetting3=None
InlinePattern4=x.*
[M]
Measure=Calc
IfTrueAction=[!SetVariable Color "231, 81, 76"][!SetOption Label FontFace "Some One"][!SetOption Label FontColor #Sky#][!UpdateMeter *][!Redraw]
IfFalseAction=[!WriteKeyValue Variables Sky "1,2,3" "#@#Look.inc"][!SetOption Label FontFace Arial][!SetVariable Width 100]
[Label]
Meter=String
MeterStyle=Style

Text=Hi
FontColor=[#Accent]
SolidColor=[#Tone[#N]]
[Bar]
Meter=Bar
W=100
BarColor=#Color#,#Opacity#
SolidColor=#Text#,20
[Plain]
Meter=String
FontFace=#Lost#
InlineSetting=Color |
InlineSetting2=GradientColor | 90 | #Sky# ; 0 | 255,0,0 ; 1
InlineSetting3=Shadow | 1 | 1 | 2 | 0,0,0,150
Shape=Rectangle 0,0,1,1 | Fill Color #Soft# | Stroke Color FF000080
StringEffect=1
[Bare]
Meter=String
X=0`, look = `[Variables]
Sky=161, 198, 234
Tone2=0A0B0C
Text=236,240,246
Font=Segoe UI
Color=5,60,70
Opacity=50
Faint=#Text#,#Opacity#`;
const open = p => { const t = new Map([['S/A/A.ini', ini], ['S/A/Look.inc', look]]), { files, from } = load('S/A/A.ini', t); return new Refs(p ? [...files].reverse() : files, from); };
/** What the editor says about the caret after w, and what comes out: the lines that change. */
function say(kind, w, v, moved, p) {
  const r = open(p), f = r.files[0], i = f.rows.findIndex(l => l.includes(w)), a = f.rows[i].indexOf(w) + w.length;
  return r.at(kind, f, i, a).map(c => { const o = c.apply(v || NEW[kind], !!moved); return [c.label + (c.about ? ', ' + c.about : ''), ...o.edits.map(e => { const l = e.f.rows[e.i]; return (l.slice(0, e.from) + e.text + l.slice(e.to)); }), ...(o.note ? ['(' + o.note + ')'] : [])]; });
}
const red = { r: 255, g: 0, b: 0, a: 255 };
test('variables', () => {
  same(say('font', 'FontFace=#Fo'), [['Font in [Variables] of Look.inc, everywhere it’s used', 'Font=Some Font'], ['FontFace in [Style], only here, in place of #Font#', 'FontFace=Some Font']]);
  same(say('color', 'FontColor=[#Acc', red), [['Sky in [Variables] of Look.inc, everywhere it’s used', 'Sky=255, 0, 0'], ['FontColor in [Label], only here, in place of [#Accent]', 'FontColor=255, 0, 0']]);
  same(say('color', 'SolidColor=[#Tone[', red), [['Tone2 in [Variables] of Look.inc, everywhere it’s used', 'Tone2=FF0000'], ['SolidColor in [Label], only here, in place of [#Tone[#N]]', 'SolidColor=FF0000']]);
  same(say('font', 'FontFace=#Lost'), [['FontFace in [Plain], only here, in place of #Lost#', 'FontFace=Some Font']]);
  same(say('color', 'Sky=161', red, false, true), [['Sky in [Variables], everywhere it’s used', 'Sky=255, 0, 0']]);
});
test('a transparency that is a variable, or a number', () => {
  const same1 = { ...red, a: 50 };
  same(say('color', 'BarColor=#Co', same1), [['Color in [Variables] of Look.inc, everywhere it’s used, until a bang sets it', 'Color=255,0,0'], ['BarColor in [Bar], only here, in place of #Color#,#Opacity#', 'BarColor=255,0,0,#Opacity#']]);
  same(say('color', 'BarColor=#Co', { ...red, a: 9 }, true), [['Color in [Variables] of Look.inc, everywhere it’s used, until a bang sets it', 'Color=255,0,0', 'BarColor=#Color#,9', '(The transparency #Opacity# is replaced in BarColor in [Bar])'], ['BarColor in [Bar], only here, in place of #Color#,#Opacity#', 'BarColor=255,0,0,9', '(#Opacity# is replaced too)']]);
  same(say('color', 'Soft', { ...red, a: 9 }, true)[0], ['Text in [Variables] of Look.inc, everywhere it’s used', 'Text=255,0,0', 'Soft=#Text#,9', '(The transparency 160 is replaced in Soft in [Variables])']);
  same(say('color', 'FontColor=#Te', { ...red, a: 9 }, true)[0], ['Text in [Variables] of Look.inc, everywhere it’s used', 'Text=255,0,0', 'FontColor=#Text#,9', '(The transparency goes only into FontColor in [Style], since others have their own)']);
  same(say('color', 'Fill Color #So', { ...red, a: 160 })[1], ['Shape in [Plain], only here, in place of #Soft#', 'Shape=Rectangle 0,0,1,1 | Fill Color 255,0,0,160 | Stroke Color FF000080']);
  same(say('color', 'Faint=', { ...red, a: 50 }, false, true), [['Text in [Variables], everywhere it’s used', 'Text=255,0,0'], ['Faint in [Variables], only here, in place of #Text#,#Opacity#', 'Faint=255,0,0,#Opacity#']]);
});
test('a transparency that is a formula', () => {
  const rows = '[Variables]\nSky=1,2,200\n[A]\nShape=Rectangle 0,0,1,1 | Fill Color #Sky#,([M:] * 255) | StrokeWidth 0'.split('\n'), r = new Refs([{ p: 'x', rows }]), s = r.slots('color', r.files[0], 3)[0], [all, one] = r.choices('color', s);
  same(r.now('color', s), C.parse('1,2,200'));
  is(all.apply(red, false).edits[0].text, '255,0,0'); is(one.apply(red, false).edits[0].text, '255,0,0,([M:] * 255)'); is(one.apply({ ...red, a: 9 }, true).edits[0].text, '255,0,0,9'); is(one.apply({ ...red, a: 9 }, true).note, '([M:] * 255) is replaced too');
});
test('bangs keep their quotes', () => {
  const l = ini.split('\n').find(x => x.startsWith('IfTrue')), m = ini.split('\n').find(x => x.startsWith('IfFalse'));
  same(say('color', '"231', red), [['Color in !SetVariable, IfTrueAction of [M]', l.replace('231, 81, 76', '255, 0, 0')]]);
  same(say('font', '"Some'), [['FontFace in !SetOption, IfTrueAction of [M]', l.replace('Some One', 'Some Font')]]);
  same(say('color', 'FontColor #S', red)[1], ['FontColor in !SetOption, IfTrueAction of [M], only here, in place of #Sky#', l.replace('#Sky#', '"255, 0, 0"')]);
  same(say('color', '"1,2', red), [['Sky in !WriteKeyValue, IfFalseAction of [M]', m.replace('1,2,3', '255,0,0')]]);
  same(say('font', 'FontFace A'), [['FontFace in !SetOption, IfFalseAction of [M]', m.replace('Arial', '"Some Font"')]]);
});
test('inline settings', () => {
  same(say('font', 'Face | O'), [['InlineSetting in [Style]', 'InlineSetting=Face | Some Font']]);
  same(say('color', 'InlineSetting=Color |', red), [['InlineSetting in [Plain]', 'InlineSetting=Color | 255,0,0']]);
  same(say('color', '90 | #S', red).map(x => x[0]), ['Sky in [Variables] of Look.inc, everywhere it’s used', 'InlineSetting2 in [Plain], only here, in place of #Sky#']);
  same(say('color', '0,0,0,1', red), [['InlineSetting3 in [Plain]', 'InlineSetting3=Shadow | 1 | 1 | 2 | 255,0,0,255']]);
  same(say('color', '=Size', red), [['A new InlineSetting4 in [Style], for all of its text', 'InlinePattern4=x.*\nInlineSetting4=Color | 255,0,0\nInlinePattern4=.*'], ['Text in [Variables] of Look.inc, everywhere it’s used', 'Text=255,0,0'], ['FontColor in [Style], only here, in place of #Text#', 'FontColor=255,0,0'], ['Only the color, at the caret', 'InlineSetting2=Size255,0,0 | 12']]);
  same(say('color', '=None', red)[0], ['InlineSetting3 in [Style], in place of None', 'InlineSetting3=Color | 255,0,0']);
  same(say('font', '=None').map(x => x[0]).slice(0, 3), ['InlineSetting3 in [Style], in place of None', 'InlineSetting in [Style]', 'A new InlineSetting4 in [Style], for all of its text']);
});
test('lines without one', () => {
  same(say('font', 'Text=Hi').map(x => x[0]), ['InlineSetting in [Style], the style that [Label] has', 'Font in [Variables] of Look.inc, everywhere it’s used', 'FontFace in [Style], only here, in place of #Font#', 'Only the name, at the caret']);
  same(say('color', 'Text=Hi', red).map(x => x[0]), ['Sky in [Variables] of Look.inc, everywhere it’s used', 'FontColor in [Label], only here, in place of [#Accent]', 'Only the color, at the caret']);
  same(say('color', 'StringEffect=1', red)[0], ['InlineSetting in [Plain]', 'InlineSetting=Color | 255,0,0']);
  same(say('font', 'StringEffect=1'), [['FontFace in [Plain], only here, in place of #Lost#', 'FontFace=Some Font'], ['Only the name, at the caret', 'StringEffect=1Some Font']]);
  same(say('font', 'W=100'), [['Only the name, at the caret', 'W=100Some Font']]);
  same(say('font', 'Calc'), [['Only the name, at the caret', 'Measure=CalcSome Font']]);
  same(say('color', 'W=100', red).map(x => x[0]), ['Color in [Variables] of Look.inc, everywhere it’s used, until a bang sets it', 'BarColor in [Bar], only here, in place of #Color#,#Opacity#', 'Text in [Variables] of Look.inc, everywhere it’s used', 'SolidColor in [Bar], only here, in place of #Text#,20', 'Only the color, at the caret']);
  same(say('color', 'Empty=', red), [['Empty in [Variables]', 'Empty=255,0,0'], ['Only the color, at the caret', 'Empty=255,0,0']]);
  same(say('font', 'Width=1')[0], ['Width in [Variables], in place of 120', 'Width=Some Font']);
  same(say('font', '[Rain'), [['Only the name, at the caret', '[RainSome Fontmeter]']]);
});
test('a new option', () => {
  same(say('font', 'X=0'), [['A new FontFace in [Bare]', 'X=0\nFontFace=Some Font'], ['Only the name, at the caret', 'X=0Some Font']]);
  same(say('color', 'X=0', red)[0], ['A new FontColor in [Bare]', 'X=0\nFontColor=255,0,0']);
});
test('no color where none is', () => {
  const rows = '[Variables]\nPad=5,10,5,10\nPadding=40,10,50,10\nEvery=150000\nNight=0a0b0c\nBack=14,19,29,190\nFormula=(2+1),2,3\n[A]\nPadding=50,60,70,80\nSolidColor=(200+55),0,0\nImageTint=FF000080\nSolidColor2=300,0,0\n; FontColor=1,2,3\nCrop=1 | 5,6,7\nLeftMouseUpAction=[!SetOption A X 200,200,200]\nW=100,100,100'.split('\n'), r = new Refs([{ p: 'x', rows }]);
  same(rows.filter((l, i) => r.slots('color', r.files[0], i).some(s => r.now('color', s))), ['Night=0a0b0c', 'Back=14,19,29,190', 'ImageTint=FF000080']);
});

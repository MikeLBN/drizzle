'use strict';
const test = require('node:test'), is = require('node:assert').strictEqual, Manual = require('../app/src/main/assets/editor/manual.js');
const m = new Manual(require('../app/src/main/assets/editor/manual.json'));
const skin = `[Rainmeter]
Update=1000
OnRefreshAction=[!SetOption M X 5][PlayLoop #@#a.wav][!Android Flashlight][!RainmeterRefresh]
LeftMouseUpAction=!Nothing
DrizzleIgnore=M
[Metadata]
Name=Update
[Variables]
FontSize=#CURRENTPATH#[#ROOTCONFIG]#Mine#
@Include2=x.inc
[Style]
FontFace=Segoe UI
W=5
StartAngle=1
; X=5
[Calc]
Measure=Calc
Formula=1
IfCondition12=1
FontSize=1
[Web]
Measure=Plugin
Plugin=Plugins\\WebParser.dll
StringIndex2=1
Substitute="a":"b"
[Net]
Measure=NetIn
Interface=1
[Phone]
Measure=Plugin
Plugin=Android
What=Alarm
[Text]
Meter=String
MeasureName7=Calc
MeterStyle=Style
X=$MouseX$
ImageTint=1
LeftMouseUpAction=[!CommandMeasure Web "Update"]
[Shape]
Meter=Shape
Shape3=Rectangle 0,0,5,5 | Fill Color 1,2,3 | StrokeWidth 0
[Pic]
Meter=Image
ImageTint=1
[Odd]
Measure=Nonsense
Formula=5`.split('\n');
const at = (line, w, nth = 0) => { const i = skin.indexOf(line); is(i >= 0, true, line); const f = m.at(skin, i, line.indexOf(w) + 1); return f && (f.own ? 'own ' + f.own : m.address(f).replace('https://docs.rainmeter.net/manual/', '')); };

test('each word finds its place', () => {
  const l = (line, w, to) => is(at(line, w), to, line + ' at ' + w);
  l('[Rainmeter]', 'Rain', 'skins/rainmeter-section/'); l('Update=1000', 'Update', 'skins/rainmeter-section/#Update'); l('Update=1000', '100', null);
  l(skin[2], 'OnRefresh', 'skins/rainmeter-section/#OnRefreshAction'); l(skin[2], '!SetOption', 'bangs/#SetOption'); l(skin[2], 'PlayLoop', 'bangs/#PlayLoop'); l(skin[2], '#@#', 'variables/built-in-variables/#%40');
  l(skin[2], '!Android', 'own bang'); l(skin[2], '!RainmeterRefresh', 'bangs/#Refresh'); l(skin[3], '!Nothing', null); l(skin[3], 'Left', 'mouse-actions/#LeftMouseUpAction'); l('DrizzleIgnore=M', 'Dr', 'own ignore');
  l('Name=Update', 'Name', 'skins/metadata-section/#Name'); l('Name=Update', 'Update', null);
  l(skin[8], 'FontSize', null); l(skin[8], '#CURRENTPATH#', 'variables/built-in-variables/#CURRENTPATH'); l(skin[8], '[#ROOTCONFIG]', 'variables/built-in-variables/#ROOTCONFIG'); l(skin[8], '#Mine', null); l(skin[9], '@Inc', 'skins/include-option/#Include');
  l('FontFace=Segoe UI', 'Font', 'meters/string/#FontFace'); l('W=5', 'W', 'meters/general-options/#WH'); l('StartAngle=1', 'Start', null); l('; X=5', 'X', null);
  l('Measure=Calc', 'Measure', 'measures/general-options/#Measure'); l('Measure=Calc', 'Calc', 'measures/calc/'); l('Formula=1', 'Form', 'measures/calc/#Formula'); l('IfCondition12=1', 'If', 'measures/general-options/ifconditions/#IfCondition'); l('FontSize=1', 'Font', null);
  l('Plugin=Plugins\\WebParser.dll', 'Web', 'measures/webparser/'); l('Plugin=Plugins\\WebParser.dll', 'Plugin', 'measures/plugin/#Plugin'); l('StringIndex2=1', 'String', 'measures/webparser/#StringIndex2'); l('Substitute="a":"b"', 'Sub', 'measures/general-options/substitute/#Substitute');
  l('Measure=NetIn', 'NetIn', 'measures/net/'); l('Interface=1', 'Inter', 'measures/net/#Interface'); l('Plugin=Android', 'Android', 'own plugin'); l('What=Alarm', 'What', 'own plugin');
  l('Meter=String', 'String', 'meters/string/'); l('MeasureName7=Calc', 'Meas', 'meters/string/#MeasureName'); l('MeterStyle=Style', 'Meter', 'meters/general-options/#MeterStyle'); l('X=$MouseX$', '$Mouse', 'variables/mouse-variables/#MouseX');
  l(skin.find(x => /!CommandM/.test(x)), '!Command', 'bangs/#CommandMeasure'); l(skin.find(x => /^Shape3/.test(x)), '3', 'meters/shape/#Shape'); l(skin.find(x => /^Shape3/.test(x)), 'Rect', 'meters/shape/#Rectangle'); l(skin.find(x => /^Shape3/.test(x)), 'Fill', 'meters/shape/#Fill'); l(skin.find(x => /^Shape3/.test(x)), 'Color', null); l(skin.find(x => /^Shape3/.test(x)), 'StrokeW', 'meters/shape/#StrokeWidth');
  is(m.address(m.at(skin, skin.lastIndexOf('ImageTint=1'), 2)).endsWith('image-options/#ImageTint'), true); is(m.at(skin, skin.indexOf('ImageTint=1'), 2), null);
  l('Formula=5', 'Form', null); l('Measure=Nonsense', 'Non', null);
});
test('the whole index leads somewhere', () => {
  for (const [n, g] of Object.entries(m.groups)) if (typeof g === 'string') is(typeof m.groups[g], 'object', n); else for (const [k, x] of Object.entries(g)) if (k !== '*') is(/^manual\/[a-z\/-]+\/$/.test(m.pages[x[0]]) && typeof x[1] === 'string', true, n + ' ' + k);
});

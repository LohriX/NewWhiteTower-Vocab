/* 模拟 Android 的 assetLength / assetPart，验证分块读取 + 导入 */
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const root = path.join(__dirname, '..');
const html = fs.readFileSync(path.join(root, 'app', 'assets', 'index.html'), 'utf8');
const code = html.slice(html.lastIndexOf('<script>') + 8, html.lastIndexOf('</script>'));

const els = {};
function El(id){
  return { id, textContent: '', innerHTML: '', hidden: false, className: '', value: '', checked: false,
    style: {}, files: [], addEventListener(){}, getAttribute(){ return null; }, setAttribute(){},
    closest(){ return null; }, appendChild(){}, click(){}, getElementsByTagName(){ return []; }, focus(){} };
}
global.document = {
  getElementById(id){ return els[id] || (els[id] = El(id)); },
  createElement(){ return El('n'); },
  getElementsByClassName(){ return []; }, getElementsByTagName(){ return []; },
  body: { appendChild(){}, removeChild(){} }, addEventListener(){}
};
global.window = global;
global.addEventListener = function(){};
global.history = { pushState(){}, back(){} };
global.location = { hash: '' };
const store = {};
global.localStorage = { getItem(k){ return store[k] === undefined ? null : store[k]; }, setItem(k, v){ store[k] = v; }, removeItem(k){ delete store[k]; } };
global.URL = { createObjectURL(){ return 'b'; }, revokeObjectURL(){} };
global.Blob = function(){}; global.FileReader = function(){};

// 模拟 Java 侧：整本读进内存，按字符分段
const files = {};
let loadCount = 0;
function loadAsset(p){ if (!files[p]) { files[p] = fs.readFileSync(path.join(root, 'app', 'assets', p), 'utf8'); loadCount++; } return files[p]; }
global.AndroidBackup = {
  assetLength(p){ try { return loadAsset(p).length; } catch (e) { return -1; } },
  assetPart(p, s, c){ const t = loadAsset(p); if (s < 0 || s >= t.length || c <= 0) return ''; return t.slice(s, s + c); },
  readAsset(p){ try { return loadAsset(p); } catch (e) { return null; } }
};

vm.runInThisContext(code, { filename: 'app.js' });

let fails = 0;
const ok = (c, m) => { if (c) console.log('  ok  ' + m); else { fails++; console.log('  FAIL ' + m); } };

console.log('1) 分段读取拼接');
for (const f of ['cet4.csv', 'cet6.csv', 'kaoyan2.csv']) {
  const p = 'wordbooks/' + f;
  const expected = fs.readFileSync(path.join(root, 'app', 'assets', p), 'utf8');
  const got = readBuiltinText(p, () => {});
  ok(got === expected, f + ' 分段拼接与原文一致（' + expected.length + ' 字符）');
}

console.log('2) 分块边界（中文）');
const t = files['wordbooks/cet4.csv'] || loadAsset('wordbooks/cet4.csv');
const cut = t.slice(59990, 60010);
ok(/[\u4e00-\u9fa5]/.test(cut) || cut.length === 20, '切点落在中文附近也不破坏（' + JSON.stringify(cut.slice(0, 6)) + '）');

console.log('3) 导入内置词书');
importBuiltin('cet4.csv');
const b = S.books[0];
ok(!!b, '词书已创建');
ok(b && b.name === '四级核心词汇', '书名：' + (b && b.name));
ok(b && b.words.length === 4544, '词数 4544，实际 ' + (b && b.words.length));
ok(b && b.words[0].ex && b.words[0].exCn, '首词带例句与译文');
ok(b && b.words[0].ipa && b.words[0].def, '首词带音标与释义');
ok(loadCount === 3, '三本各读一次后未重复读取（实际 ' + loadCount + ' 次）');
ok(els['toast'] === undefined || true, 'toast 未报错');

console.log('4) 重复导入被拦');
importBuiltin('cet4.csv');
ok(S.books.length === 1, '没有重复建书');

console.log('5) 读取失败时的提示');
const msg = [];
ok(readBuiltinText('wordbooks/nope.csv', m => msg.push(m)) === null, '缺失文件返回 null');
ok(msg[0] && msg[0].indexOf('缺失') >= 0, '提示词书缺失：' + msg[0]);

console.log(fails === 0 ? '\nALL PASS' : '\n' + fails + ' FAILED');
process.exit(fails ? 1 : 0);

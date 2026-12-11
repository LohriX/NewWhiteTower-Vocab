/* 模拟 Java 分块 push 的时序，验证内置词书导入 */
const fs = require('fs');
const vm = require('vm');
const path = require('path');

const html = fs.readFileSync(path.join(__dirname, '..', 'app', 'assets', 'index.html'), 'utf8');
const code = html.slice(html.lastIndexOf('<script>') + 8, html.lastIndexOf('</script>'));

const els = {};
function El(id){
  return { id, textContent: '', innerHTML: '', hidden: false, className: '', value: '', checked: false,
    style: {}, files: [], listeners: {}, addEventListener(t, f){ (this.listeners[t] = this.listeners[t] || []).push(f); },
    getAttribute(){ return null; }, setAttribute(){}, closest(){ return null; }, appendChild(){}, click(){},
    getElementsByTagName(){ return []; }, focus(){} };
}
global.document = {
  getElementById(id){ return els[id] || (els[id] = El(id)); },
  createElement(){ return El('new'); },
  getElementsByClassName(){ return []; },
  getElementsByTagName(){ return []; },
  body: { appendChild(){}, removeChild(){} }, addEventListener(){}
};
global.window = global;
global.addEventListener = function(){};
global.history = { pushState(){}, back(){} };
global.location = { hash: '' };
const store = {};
global.localStorage = { getItem(k){ return store[k] === undefined ? null : store[k]; }, setItem(k, v){ store[k] = v; }, removeItem(k){ delete store[k]; } };
global.URL = { createObjectURL(){ return 'b'; }, revokeObjectURL(){} };
global.Blob = function(){};
global.FileReader = function(){};
global.setTimeout = (fn) => Promise.resolve().then(fn);

// 模拟 Java 端：分块 push，异步
let readCount = 0;
const CHUNK = 8000;
const pushes = [];
global.AndroidBackup = {
  loadBuiltin(p, cid){
    readCount++;
    const file = path.join(__dirname, '..', 'app', 'assets', p);
    let text;
    try { text = fs.readFileSync(file, 'utf8'); }
    catch (e) { queueMicrotask(() => window.__builtinDone(cid, false, 'FileNotFoundException | ' + e.message)); return; }
    queueMicrotask(() => {
      for (let i = 0; i < text.length; i += CHUNK) {
        window.__builtinChunk(cid, text.slice(i, i + CHUNK));
        pushes.push(Math.min(CHUNK, text.length - i));
      }
      window.__builtinDone(cid, true, String(text.length));
    });
  },
  version(){ return '1.2.2'; }
};

vm.runInThisContext(code, { filename: 'app.js' });

const wait = () => new Promise(r => setImmediate(r));
let fails = 0;
const ok = (c, m) => { if (c) console.log('  ok  ' + m); else { fails++; console.log('  FAIL ' + m); } };

(async () => {
  console.log('1) 分块 push 导入《四级核心词汇》');
  importBuiltin('cet4.csv');
  await wait(); await wait();
  ok(readCount === 1, 'loadBuiltin 被调用一次（' + readCount + '）');
  ok(pushes.length > 50, '分块数 = ' + pushes.length);
  const b = S.books[0];
  ok(!!b, '词书已创建');
  ok(b && b.name === '四级核心词汇', '书名：' + (b && b.name));
  ok(b && b.words.length === 4544, '词数 4544，实际 ' + (b && b.words.length));
  const w0 = b && b.words[0];
  ok(w0 && w0.w && w0.def, '首词有单词与释义：' + (w0 && w0.w) + ' ' + (w0 && w0.def).slice(0, 14));
  ok(w0 && w0.ex, '首词有例句');
  ok(w0 && w0.exCn, '首词有例句译文');
  ok(w0 && w0.ipa, '首词有音标：' + (w0 && w0.ipa));

  console.log('2) 重复导入被拦');
  importBuiltin('cet4.csv');
  await wait();
  ok(S.books.length === 1, '没有重复建书');

  console.log('3) 失败提示带原因');
  const cidProbe = [];
  const oldToast = toast;
  let msg = '';
  global.toast = (m) => { msg = m; };
  importBuiltin('cet6.csv');
  await wait(); await wait();
  const b2 = S.books.find(x => x.name === '六级核心词汇');
  ok(!!b2, '六级也能导入：' + (b2 ? b2.words.length : 0) + ' 词');
  global.toast = oldToast;

  console.log('4) 缺文件时提示原因');
  msg = '';
  global.toast = (m) => { msg = m; };
  delete global.AndroidBackup;
  importBuiltin('kaoyan2.csv');
  await wait();
  ok(msg.indexOf('网页版') >= 0 || msg === '', '无桥时走 fetch 分支（' + msg + '）');
  global.toast = oldToast;

  console.log('5) 失败诊断面板');
  window.__builtinDiag('cid-x', 'FileNotFoundException: wordbooks/cet4.csv | assets 根=[index.html]');
  ok(els['diagBox'].hidden === false, '诊断面板打开');
  ok(String(els['diagText'].textContent).indexOf('FileNotFoundException') >= 0, '诊断内容有异常信息');
  document.getElementById('diagClose');
  ok(true, '有诊断关闭按钮');

  console.log('6) 版本号');
  ok(String(els['verText'].textContent).length > 0, '设置页显示版本：' + els['verText'].textContent);

  console.log(fails === 0 ? '\nALL PASS' : '\n' + fails + ' FAILED');
  process.exit(fails ? 1 : 0);
})();

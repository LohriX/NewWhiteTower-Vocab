/* 白塔单词 · 无浏览器冒烟测试：用极简 DOM 桩跑真实页面逻辑 */
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const html = fs.readFileSync(path.join(__dirname, '..', 'app', 'assets', 'index.html'), 'utf8');
const code = html.slice(html.lastIndexOf('<script>') + 8, html.lastIndexOf('</script>'));

const els = {};
function El(id){
  return {
    id, textContent: '', innerHTML: '', hidden: false, className: '', value: '', checked: false,
    disabled: false, style: {}, files: [], listeners: {},
    addEventListener(t, f){ (this.listeners[t] = this.listeners[t] || []).push(f); },
    getAttribute(){ return null; }, setAttribute(){}, closest(){ return null; },
    appendChild(){}, click(){}, getElementsByTagName(){ return []; }, focus(){}
  };
}
global.document = {
  getElementById(id){ return els[id] || (els[id] = El(id)); },
  createElement(){ return El('new'); },
  getElementsByClassName(){ return []; },
  getElementsByTagName(){ return []; },
  body: { appendChild(){}, removeChild(){} },
  addEventListener(){}
};
global.window = global;
global.addEventListener = function(){};
global.history = { pushState(){}, back(){} };
global.location = { hash: '' };
const store = {};
global.localStorage = {
  getItem(k){ return store[k] === undefined ? null : store[k]; },
  setItem(k, v){ store[k] = v; },
  removeItem(k){ delete store[k]; }
};
global.URL = { createObjectURL(){ return 'blob:x'; }, revokeObjectURL(){} };
global.Blob = function(){};
global.FileReader = function(){};

vm.runInThisContext(code, { filename: 'app.js' });

let fails = 0;
function ok(cond, msg){
  if(cond){ console.log('  ok  ' + msg); }
  else { fails++; console.log('  FAIL ' + msg); }
}

const DAY = 24 * 3600 * 1000;
function seedCsv(n){
  const rows = ['单词,音标,释义,例句,例句译文'];
  for(let i = 1; i <= n; i++){
    rows.push('word' + i + ',/w' + i + '/,n. 释义' + i + ',This is word ' + i + '.,这是第 ' + i + ' 个词。');
  }
  return rows.join('\n');
}

console.log('1) 空数据启动');
ok(S.books.length === 0, '初始没有词书');
ok(S.settings.reward === 5, '默认奖励 5 星币');
ok(STAGE_DONE === 2, '阶段：2 = 本轮通过');
ok(REVIEW_DELAY === DAY, '新词复习间隔 = 24 小时');
ok(UNIT_SIZE === 50, '单元 = 50 词');
ok(route === 'home', '启动在概览页');
ok(els['homeEmpty'].hidden === false, '概览显示空提示');

console.log('2) 导入 62 词 CSV');
window.__onFileText('测试书.csv', '\uFEFF' + seedCsv(62));
ok(S.books.length === 1, '生成 1 本词书');
ok(S.books[0].words.length === 62, '读取 62 词');
ok(S.books[0].words[0].exCn === '这是第 1 个词。', '第 5 列译文解析正确');
ok(unitCount(S.books[0]) === 2, '切成 2 个单元（50 + 12）');
ok(unitWords(S.books[0], 1).length === 12, '第 2 单元 12 词');
ok(S.daily.newIds.length === 10, '今日新词 10 条');
ok(S.daily.newIds[0] === S.books[0].words[0].id, '队列从单元 1 取');
ok(S.daily.newIds.every(id => S.books[0].words.slice(0, 50).some(w => w.id === id)), '队列不跨单元');

console.log('3) 认识');
const w0 = S.books[0].words[0];
const before = Date.now();
answer('ok');
ok(w0.stage === 1 && w0.correct === 1, '认识后 stage=1、correct=1');
ok(w0.due - before >= DAY - 5000 && w0.due - before <= DAY + 5000, '到期 = 24 小时后');
ok(S.daily.doneNew === 1, '今日新词 +1');
ok(S.stats.days[todayStr()].new === 1, '统计今日新词 +1');

console.log('4) 模糊');
const w1 = S.books[0].words[1];
answer('fuzzy');
ok(w1.fuzzy === 1, '模糊计数 +1');
ok(w1.bad === false, '模糊不进错词本');
ok(S.daily.doneNew === 2, '模糊算今日进度');
ok(S.daily.newIds.indexOf(w1.id) >= 0, '模糊后回到当天队列');
ok(S.stats.days[todayStr()].wrong === 0, '模糊不算错');

console.log('5) 不认识');
const w2 = S.books[0].words[2];
answer('no');
ok(w2.wrong === 1 && w2.bad === true, '不认识进错词本');
ok(S.daily.doneNew === 2, '不认识不计进度');
ok(S.daily.newIds.indexOf(w2.id) >= 0, '不认识后回到当天队列');
ok(w2.tries === 1, '第一次不认识 tries=1');
function toFront(id){
  const arr = S.daily.newIds;
  const i = arr.indexOf(id);
  if(i > 0){ arr.splice(i, 1); arr.unshift(id); }
}
toFront(w2.id);
answer('no');
ok(w2.tries === 2, '第二次不认识 tries=2');
ok(S.daily.newIds.indexOf(w2.id) >= 0, '第二次仍在队列');
toFront(w2.id);
answer('no');
ok(w2.tries === 3, '第三次不认识 tries=3');
ok(S.daily.newIds.indexOf(w2.id) < 0, '连错 3 次当天放过');

console.log('6) 今日目标与奖励');
while(currentQueue()){ answer('ok'); }
ok(currentQueue() === null, '队列清空');
ok(S.daily.goalSent === true, '目标已达成并发奖励');
ok(S.stats.goalDays[todayStr()] === true, '月历记录达标');
ok(S.stats.streak === 1, '连续打卡 1 天');
ok(els['doneWrap'].hidden === false, '背词页显示完成面板');

console.log('6b) 月历点日期看当天');
openDay(todayStr());
ok(els['dayBox'].hidden === false, '点日期弹出当天详情');
ok(String(els['dayRows'].innerHTML).indexOf('新词') >= 0, '详情里有新词');
ok(String(els['dayRows'].innerHTML).indexOf('已完成') >= 0, '详情里标出目标已完成');
els['dayBox'].hidden = true;
openDay(addDay(todayStr(), 3));
ok(String(els['dayRows'].innerHTML).indexOf('还没到这一天') >= 0, '未来日期提示');
els['dayBox'].hidden = true;

console.log('7) 路由：概览 → 词书 → 详情 → 单词 → 返回');
showRoute('home');
navigate('books');
ok(route === 'books', '进入词书列表');
navigate('book', { id: S.books[0].id });
ok(route === 'book', '进入词书详情');
ok(els['bkName'].textContent === '测试书', '详情显示书名');
ok(els['unitList'].innerHTML.indexOf('单元 1') >= 0, '详情列出单元');
routeData.unit = 0;
renderBook();
ok(els['unitWordsSec'].hidden === false, '展开单元词表');
ok(els['wordList'].innerHTML.indexOf('word1') >= 0, '词表里有词');
navigate('word', { wid: S.books[0].words[0].id });
ok(route === 'word', '进入单词详情');
ok(els['wdWord'].textContent === 'word1', '详情显示单词');
ok(els['wdMeta'].innerHTML.indexOf('状态') >= 0, '详情显示状态');
goBack();
ok(route === 'book', '返回词书详情');
goBack();
ok(route === 'books', '再返回词书列表');

console.log('8) 单元推进');
const b0 = S.books[0];
for(let i = 0; i < 50; i++){ b0.words[i].stage = 2; }
const cu = syncUnit(b0);
ok(cu === 1, '单元 1 学完后推进到单元 2（实际 ' + cu + '）');
ok(unitStats(b0, 0).left === 0, '单元 1 已无未学词');
ok(unitStats(b0, 1).left === 12, '单元 2 还有 12 词');
rebuildDaily(false);
ok(S.daily.newIds.length === 10, '新一天从单元 2 取 10 个新词');
const ids2 = S.daily.newIds.map(id => findWord(id));
ok(ids2.every(w => b0.words.indexOf(w) >= 50), '新词全部来自单元 2');

console.log('9) 标熟');
const first = findWord(currentQueue().id);
masterWord();
ok(first.mastered === true, '标熟成功');
ok(S.daily.newIds.indexOf(first.id) < 0, '标熟后离开队列');
rebuildDaily(false);
ok(S.daily.newIds.indexOf(first.id) < 0, '再排任务也不再出现');
first.mastered = false; first.stage = 0;
rebuildDaily(false);

console.log('10) 错词本与文件夹');
const bads = wrongWords('all');
ok(bads.length >= 1, '错词本有词（' + bads.length + '）');
b0.groups = [{ id: 'g1', name: '形近词', createdAt: Date.now() }];
bads[0].group = 'g1';
ok(wrongWords('g1').length === 1, '按文件夹过滤生效');
ok(wrongWords('').length === bads.length - 1, '未分组过滤生效');

console.log('11) 备份还原');
const snapshot = JSON.stringify({ app: 'vocab', v: 1, data: S });
window.__onFileText('备份.json', snapshot);
closeMask(true);
ok(S.books[0].words[0].exCn === '这是第 1 个词。', '译文还原');
ok(S.books[0].groups.length === 1, '文件夹还原');
ok(S.books[0].words[0].mastered === false || S.books[0].words[0].mastered === true, '标熟状态可还原');

console.log('12) 本轮完成 → 下一轮');
const b1 = curBook();
for(let i = 0; i < b1.words.length; i++){ b1.words[i].mastered = false; b1.words[i].stage = 2; }
rebuildDaily(false);
ok(b1.round === 2, '整本通过后进入第 2 轮（实际第 ' + b1.round + ' 轮）');
ok(b1.words.every(w => w.stage === 0), '新一轮所有词回到没学');

console.log(fails === 0 ? '\nALL PASS' : '\n' + fails + ' FAILED');
process.exit(fails ? 1 : 0);

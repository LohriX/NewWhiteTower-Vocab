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
ok(S.settings.intervals === undefined, '不再有复习间隔数组');
ok(typeof STAGE_DONE === 'number' && STAGE_DONE === 2, '阶段：2 = 本轮通过');
ok(REVIEW_DELAY === DAY, '新词复习间隔 = 24 小时');

console.log('2) 导入 CSV（含例句译文）');
window.__onFileText('测试词书.csv', '\uFEFF' + seedCsv(12));
ok(S.books.length === 1, '生成 1 本词书');
ok(S.books[0].words.length === 12, '读取 12 词');
ok(S.books[0].words[0].exCn === '这是第 1 个词。', '第 5 列译文解析正确');
ok(S.books[0].words[0].mastered === false, '新词默认未标熟');
ok(S.books[0].round === 1, '词书从第 1 轮开始');
ok(S.daily.newIds.length === 10, '今日新词队列 10 条');
ok(els['word'].textContent === 'word1', '卡片显示第一个词');
ok(els['todayRound'].textContent.indexOf('第 1 轮') >= 0, '顶部显示轮次：' + els['todayRound'].textContent);

console.log('3) 固定复习规则：新词答对 → 次日复习');
const w1 = S.books[0].words[0];
const t0 = Date.now();
answer(true);
ok(w1.stage === 1, '答对后 stage=1（待复习）');
ok(Math.abs(w1.due - (t0 + DAY)) < 5000, '到期时间 = 24 小时后');
ok(S.daily.newIds.length === 9, '新词队列 -1');

console.log('4) 答错 → 留在当天队列，隔几个词再考');
const w2 = S.books[0].words[1];
const doneNewBefore = S.daily.doneNew;
answer(false);
ok(w2.stage === 1 && w2.bad === true, '答错：stage=1、进错词本');
ok(w2.due - Date.now() <= 10 * 60 * 1000 + 2000, '10 分钟后再来');
ok(S.daily.newIds.indexOf(w2.id) >= 0, '答错的词仍排在今天的队列里');
ok(S.daily.newIds[0] !== w2.id, '不是立刻重复，而是往后排');
ok(S.daily.doneNew === doneNewBefore, '答错不计入今日完成');

console.log('5) 再考答对 → 本轮通过');
S.daily.newIds = [w2.id];
S.daily.reviewIds = [];
answer(true);
ok(w2.stage === STAGE_DONE && w2.bad === false, '再考答对：stage=2、移出错词本');
ok(w2.due === 0, '本轮完成不再排期');
ok(S.daily.newIds.length === 0, '队列清空');

console.log('6) 标熟：不再出现');
const w3 = S.books[0].words[2];
const id3 = w3.id;
// 让它成为当前卡片：清空其它队列，只留它
S.daily.newIds = [id3];
S.daily.reviewIds = [];
renderToday();
masterWord();
ok(w3.mastered === true && w3.stage === STAGE_DONE, '标熟：mastered=true、stage=2');
ok(S.daily.newIds.length === 0, '从今日队列移除');
ok(S.books[0].words.filter(x => x.mastered).length === 1, '词书里 1 个熟词');
rebuildDaily(false);
ok(S.daily.newIds.indexOf(id3) < 0, '重建队列后不再作为新词出现');
ok(els['stMastered'].innerHTML.indexOf('1') >= 0, '统计显示已标熟 1 词');

console.log('7) 一轮结束 → 自动开始下一轮');
const b0 = S.books[0];
b0.words.forEach(w => { if(!w.mastered){ w.stage = STAGE_DONE; w.due = 0; } });
ok(roundPending(b0) === false, '没有待学词 = 本轮完成');
rebuildDaily(false);
ok(b0.round === 2, '自动进入第 2 轮');
ok(b0.words[0].stage === 0, '非熟词回到未学');
ok(b0.words[2].stage === STAGE_DONE, '熟词不重置（仍是 stage=2）');
ok(S.daily.newIds.length === 10 && S.daily.newIds.indexOf(id3) < 0, '新一轮队列跳过熟词');

console.log('8) 完成今日目标与奖励金额');
S.settings.reward = 8;
S.daily.newIds = [S.books[0].words[0].id];
S.daily.reviewIds = [];
S.daily.doneNew = 0;
S.daily.doneReview = 0;
S.daily.goalSent = false;
answer(true);
ok(S.daily.goalSent === true, 'goalSent 已置位（防重复）');
ok(S.stats.goalDays[todayStr()] === true, '月历记录当日达标');
ok(S.stats.streak === 1, '连续打卡 = 1');
ok(els['doneSub'].textContent.indexOf('+8') >= 0, '完成面板显示自定义奖励 +8');
answer(true);
console.log('   （队列空时再点答案：未崩溃）');

console.log('9) 错词本文件夹');
const b = S.books[0];
b.groups = [{ id: 'g1', name: '形近词', createdAt: Date.now() }];
b.words[3].bad = true;
b.words[3].group = 'g1';
b.words[4].bad = true;
wrongFilter = 'all';
renderWrong();
ok(els['wrongChips'].innerHTML.indexOf('形近词') >= 0, 'chips 里有文件夹');
ok(wrongWords('all').length === 2, '错词本 2 词');
ok(wrongWords('g1').length === 1, '按文件夹过滤生效');
ok(wrongWords('').length === 1, '未分组过滤生效');
wrongFilter = 'g1';
renderWrong();
ok(els['chipTools'].hidden === false, '选中文件夹时显示改名/删除');

console.log('10) 月历');
calInit();
renderCal();
ok(els['calGrid'].innerHTML.indexOf('today') >= 0, '今天的格子有标记');
ok(els['calGrid'].innerHTML.indexOf('done') >= 0, '达标日有标记');
const title0 = els['calTitle'].textContent;
calShift(-1);
ok(els['calTitle'].textContent !== title0, '翻页生效：' + els['calTitle'].textContent);
const prev = els['calTitle'].textContent;
renderStats();
ok(els['calTitle'].textContent === prev, '重渲染不跳回当月');

console.log('11) 目标页与内置词书');
openGoal();
ok(String(els['goalReward'].value) === '8', '奖励输入框回填 8');
ok(els['goalRound'].textContent.indexOf('第 2 轮') >= 0, '目标页显示轮次');
closeGoal();
ok(BUILTIN_BOOKS.length === 3, '内置三本词书');
ok(BUILTIN_BOOKS.map(x => x.name).join(',') === '四级核心词汇,六级核心词汇,考研英语二', '词书名正确');

console.log('12) 备份导出 / 导入还原');
const snap = JSON.stringify({ app: 'vocab', v: 1, data: S });
window.__onFileText('背单词备份-2026-12-11.json', snap);
ok(els['mask'].hidden === false, '导入备份弹出确认层');
closeMask(true);
ok(S.settings.reward === 8, '备份里的奖励还原');
ok(S.books[0].words.filter(x => x.mastered).length === 1, '备份里的标熟状态还原');
ok(S.books[0].round === 2, '备份里的轮次还原');

console.log('13) 释义排版：词性 + 常用义粗体');
const dh = defHtml('v. 放弃；抛弃；遗弃');
ok(dh.indexOf('<span class="pos">v.</span>') >= 0, '词性标出来');
ok(dh.indexOf('<b>放弃</b>') >= 0, '第一义项加粗');
ok(dh.indexOf('<b>抛弃</b>') < 0, '其余义项不加粗');
const dh2 = defHtml('v. 获取；n. 接近，入口');
ok(dh2.split('class="pos"').length - 1 === 2, '多词性拆成两块');

console.log('14) 卡片方向 / 拼写');
const w6 = S.books[0].words[6];
w6.mastered = false; w6.stage = 0; w6.bad = false; w6.tries = 0;
S.daily.newIds = [w6.id]; S.daily.reviewIds = [];
S.settings.dirMode = 'cn';
shownId = '';
renderToday();
ok(els['faceCn'].hidden === false, '中→英：显示中文面');
ok(els['faceEn'].hidden === true, '中→英：英文先藏起来');
ok(String(els['btnReveal'].textContent).replace(/\s/g, '').indexOf('显示英文') >= 0, '按钮变「显示英文」');
toggleReveal();
ok(els['faceEn'].hidden === false, '点开后露出英文');
S.settings.spell = true;
shownId = '';
renderToday();
ok(els['spellWrap'].hidden === false, '拼写模式出现输入框');
els['spellInput'].value = 'zzz';
checkSpell();
ok(els['spellRes'].className.indexOf('bad') >= 0, '拼错有提示');
els['spellInput'].value = w6.w;
checkSpell();
ok(els['spellRes'].className.indexOf('ok') >= 0, '拼对有勾');
S.settings.spell = false;
S.settings.dirMode = 'en';
shownId = '';
renderToday();
ok(els['faceEn'].hidden === false && els['faceCn'].hidden === true, '英→中：只显示英文面');

console.log('15) 连错 3 次，今天先放过');
const w7 = S.books[0].words[7];
w7.mastered = false; w7.stage = 0; w7.bad = false; w7.tries = 0;
S.daily.newIds = [w7.id]; S.daily.reviewIds = [];
answer(false);
ok(S.daily.newIds.indexOf(w7.id) >= 0, '第 1 次错：仍留在队列');
answer(false);
ok(S.daily.newIds.indexOf(w7.id) >= 0, '第 2 次错：仍在队列');
answer(false);
ok(S.daily.newIds.indexOf(w7.id) < 0, '第 3 次错：今天先放过');
ok(w7.bad === true, '仍然记在错词本');

console.log(fails === 0 ? '\nALL PASS' : '\n' + fails + ' FAILED');
process.exit(fails ? 1 : 0);

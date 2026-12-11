/* 白塔单词 · 无浏览器冒烟测试：用极简 DOM 桩跑真实页面逻辑 */
const fs = require('fs');
const vm = require('vm');

const path = require('path');
const html = fs.readFileSync(path.join(__dirname, '..', 'app', 'assets', 'index.html'), 'utf8');
const code = html.slice(html.lastIndexOf('<script>') + 8, html.lastIndexOf('</script>'));

const els = {};
function El(id){
  return {
    id, textContent: '', innerHTML: '', hidden: false, className: '', value: '', checked: false,
    style: {}, files: [], listeners: {},
    addEventListener(t, f){ (this.listeners[t] = this.listeners[t] || []).push(f); },
    getAttribute(){ return null; }, setAttribute(){}, closest(){ return null; },
    appendChild(){}, click(){}, getElementsByTagName(){ return []; }, focus(){}
  };
}
global.document = {
  getElementById(id){ return els[id] || (els[id] = El(id)); },
  createElement(){ return El('new'); },
  getElementsByClassName(n){ return n === 'presets' ? [els['presets'] || (els['presets'] = El('presets'))] : []; },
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

const CSV = [
  '单词,音标,释义,例句,例句译文',
  'abandon,/əˈbændən/,v. 放弃；抛弃,He abandoned the plan.,他放弃了这个计划。',
  'ability,/əˈbɪləti/,n. 能力,She has the ability to lead.,她有领导的能力。',
  'abstract,/ˈæbstrækt/,adj. 抽象的,Abstract art is hard.,抽象艺术很难。',
  'account,/əˈkaʊnt/,n. 账户,Open a bank account.,开一个银行账户。',
  'accurate,/ˈækjərət/,adj. 准确的,An accurate answer.,一个准确的答案。',
  'achieve,/əˈtʃiːv/,v. 实现,You can achieve it.,你能做到。',
  'across,/əˈkrɒs/,prep. 横过,Walk across the street.,穿过街道。',
  'act,/ækt/,v. 行动,Act now.,现在就行动。',
  'active,/ˈæktɪv/,adj. 活跃的,An active child.,一个活泼的孩子。',
  'actual,/ˈæktʃuəl/,adj. 实际的,The actual cost.,实际的花费。',
  'adapt,/əˈdæpt/,v. 适应,Adapt to change.,适应变化。',
  'addition,/əˈdɪʃn/,n. 增加,In addition to that.,除此之外。',
  'address,/əˈdres/,n. 地址,Write your address.,写下你的地址。',
  '"Hey, there",/heɪ/,带逗号与引号的字段,"He said ""hi"".","他说""你好""。"'
].join('\n');

console.log('1) 空数据启动');
ok(S.books.length === 0, '初始没有词书');
ok(els['todayEmpty'].hidden === false, '今日页显示空提示');
ok(S.settings.reward === 5, '默认奖励 5 星币');
ok(S.settings.intervals.length === 11, '默认 11 档复习间隔');
ok(S.settings.intervals[0] === 5 && S.settings.intervals[10] === 172800, '默认间隔：5 分钟 … 120 天');
ok(S.stats.goalDays !== undefined, 'goalDays 已初始化');

console.log('2) 导入 CSV（含例句译文）');
window.__onFileText('四级核心.csv', '\uFEFF' + CSV);
ok(S.books.length === 1, '生成 1 本词书');
ok(S.books[0].name === '四级核心', '书名取文件名：' + S.books[0].name);
ok(S.books[0].words.length === 14, '读取 14 词，实际 ' + S.books[0].words.length);
ok(S.books[0].words[13].def === '带逗号与引号的字段', '引号内逗号解析正确');
ok(S.books[0].words[13].exCn === '他说"你好"。', '第 5 列译文解析正确：' + S.books[0].words[13].exCn);
ok(S.books[0].words[0].exCn === '他放弃了这个计划。', '普通词译文正确');
ok(S.daily.newIds.length === 10, '今日新词队列 10 条');
ok(els['word'].textContent === 'abandon', '卡片显示第一个词 abandon');

console.log('3) 例句译文开关');
const w0 = S.books[0].words[0];
ok(els['btnExCn'].hidden === false, '有译文时出现「轻点看译文」');
ok(els['exCn'].hidden === true, '默认收起译文');
toggleExCn();
ok(els['exCn'].hidden === false && els['exCn'].textContent === w0.exCn, '点开后显示译文');
toggleExCn();
ok(els['exCn'].hidden === true, '再点收起');
const w1 = S.books[0].words[1];
S.books[0].words[1].exCn = '';
S.daily.newIds = [w1.id];
renderToday();
ok(els['btnExCn'].hidden === true, '没有译文时不显示提示');
S.daily.newIds = S.books[0].words.slice(0, 10).map(x => x.id);
S.books[0].words[1].exCn = '她有领导的能力。';

console.log('4) 认识 / 不认识（默认间隔）');
const before = Date.now();
answer(true);
ok(w0.stage === 1 && w0.correct === 1, '认识后 stage=1 且 correct=1');
ok(w0.due - before >= 5 * 60000 - 1000 && w0.due - before <= 5 * 60000 + 5000, '第 1 档 = 5 分钟');
ok(S.daily.newIds.length === 9, '新词队列减少到 9');
ok(S.stats.days[todayStr()].new === 1, '今日新词计数 +1');

const w2 = S.books[0].words[1];
answer(false);
ok(w2.wrong === 1 && w2.bad === true && w2.stage === 1, '不认识：wrong=1、bad=true、stage=1');
ok(w2.due - Date.now() <= 5 * 60 * 1000, '不认识：5 分钟后重来');
ok(S.stats.days[todayStr()].wrong === 1, '今日错答 +1');

console.log('5) 自定义复习计划生效');
S.settings.intervals = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11];
const w3 = S.books[0].words[2];
S.daily.newIds = [w3.id];
answer(true);
ok(w3.due - Date.now() < 2 * 60000, '改成 1 分钟后，第一次答对即 1 分钟后到期');
ok(stageMax() === 11, 'stageMax 跟随档数');
ok(fmtIv(90).u === '分钟' && fmtIv(120).u === '小时' && fmtIv(2880).u === '天', '间隔单位自动换算');
ok(toMin(2, '天') === 2880 && toMin(3, '小时') === 180, 'toMin 换算正确');
S.settings.intervals = IV_DEFAULT.slice();

console.log('6) 完成今日目标与奖励金额');
S.settings.reward = 8;
S.daily.newIds = [S.books[0].words[4].id];
S.daily.reviewIds = [];
S.daily.doneNew = 0;
S.daily.doneReview = 0;
S.daily.goalSent = false;
answer(true);
const t = todayStr();
ok(S.daily.goalSent === true, 'goalSent 已置位（防重复）');
ok(S.stats.goalDays[t] === true, '月历记录当日达标');
ok(S.stats.streak === 1, '连续打卡 = 1');
ok(S.stats.lastGoalDay === t, 'lastGoalDay 记录今天');
ok(els['doneWrap'].hidden === false, '今日页切到完成面板');
ok(els['doneSub'].textContent.indexOf('+8') >= 0, '完成面板显示自定义奖励 +8：' + els['doneSub'].textContent);
answer(true);
console.log('   （队列空时再点答案：未崩溃）');

console.log('7) 错词本文件夹');
const b0 = S.books[0];
b0.groups = [{ id: 'g1', name: '形近词', createdAt: Date.now() }];
S.books[0].words[1].group = 'g1';
wrongFilter = 'all';
renderWrong();
ok(els['wrongChips'].innerHTML.indexOf('形近词') >= 0, 'chips 里有文件夹名');
ok(els['wrongChips'].innerHTML.indexOf('全部') >= 0, 'chips 里有全部');
const allWrong = wrongWords('all');
const inG = wrongWords('g1');
ok(allWrong.length >= 1 && inG.length === 1, '按文件夹过滤生效（1 / ' + allWrong.length + '）');
ok(wrongWords('').length === allWrong.length - 1, '未分组过滤生效');
wrongFilter = 'g1';
renderWrong();
ok(els['chipTools'].hidden === false, '选中文件夹时显示改名/删除');
wrongFilter = 'all';
renderWrong();
ok(els['chipTools'].hidden === true, '全部时不显示文件夹工具');
// 删除文件夹后词回到未分组
const before2 = S.books[0].words[1].group;
ok(before2 === 'g1', '词已在文件夹里');

console.log('8) 月历');
calInit();
var nowD = new Date();
ok(calMonth === nowD.getFullYear() + '-' + (nowD.getMonth() + 1 < 10 ? '0' : '') + (nowD.getMonth() + 1), '默认当月：' + calMonth);
renderCal();
ok(els['calGrid'].innerHTML.indexOf('today') >= 0, '今天的格子有 today 标记');
ok(els['calGrid'].innerHTML.indexOf('done') >= 0, '达标日有 done 标记');
ok(els['calGrid'].innerHTML.indexOf('cd blank') >= 0 || new Date(nowD.getFullYear(), nowD.getMonth(), 1).getDay() === 0, '月初补齐空白格');
const sumText = els['calSum'].textContent;
ok(sumText.indexOf('达标 1 天') >= 0, '本月汇总：' + sumText);
calShift(-1);
const prevTitle = els['calTitle'].textContent;
ok(prevTitle.length > 0, '翻到上个月：' + prevTitle);
renderStats();
ok(els['calTitle'].textContent === prevTitle, '重渲染不跳回当月：' + els['calTitle'].textContent);
calShift(1);

console.log('9) 目标页渲染');
openGoal();
ok(els['goalPage'].hidden === false, '打开目标页');
ok(String(els['goalReward'].value) === '8', '奖励输入框回填 8');
ok(els['ivRows'].innerHTML.split('iv-row').length - 1 === 11, '渲染 11 行间隔');
ok(els['goalState'].textContent.indexOf('已完成') >= 0, '今日状态显示已完成');
closeGoal();
ok(els['goalPage'].hidden === true, '关闭目标页');

console.log('10) 同书重复导入去重');
const n1 = S.books[0].words.length;
window.__onFileText('四级核心.csv', CSV);
ok(S.books.length === 1, '同名书合并，不新增词书');
ok(S.books[0].words.length === n1, '重复词未重复加入');

console.log('11) 备份导出 / 导入还原');
const snapshot = JSON.stringify({ app: 'vocab', v: 1, data: S });
window.__onFileText('背单词备份-2026-12-11.json', snapshot);
ok(els['mask'].hidden === false, '导入备份弹出确认层');
closeMask(true);
ok(S.settings.reward === 8, '备份里的奖励金额还原');
ok(S.stats.goalDays[todayStr()] === true, '备份里的达标记录还原');
ok(S.books[0].words[0].exCn === '他放弃了这个计划。', '备份里的例句译文还原');
ok(S.books[0].groups.length === 1 && S.books[0].words[1].group === 'g1', '备份里的文件夹还原');

console.log('12) TSV 自动识别');
window.__onFileText('tsv书.tsv', 'word\tipa\tdef\tex\nzebra\t/ˈziːbrə/\tn. 斑马\tA zebra.');
const tb = S.books[S.books.length - 1];
ok(S.books.length === 2, '新增第二本词书');
ok(tb.words.length === 1 && tb.words[0].w === 'zebra', 'TSV 解析出 1 词');

console.log(fails === 0 ? '\nALL PASS' : '\n' + fails + ' FAILED');
process.exit(fails ? 1 : 0);

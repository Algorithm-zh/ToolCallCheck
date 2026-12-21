'use strict';
const $ = s => document.querySelector(s);
const data = JSON.parse($('#dataset').textContent);
const repo = 'https://github.com/Algorithm-zh/ToolCallCheck';
const esc = x => String(x).replace(/[&<>"']/g, c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const t = (zh,en) => english ? en : zh;
const paths = {
  compare:'M6 7h14l-4-4M18 17H4l4 4M20 7l-4 4M4 17l4-4',
  chart:'M4 3v17h17M9 15v-5m5 5V4m5 11V8',
  upload:'M12 16V3m-5 5 5-5 5 5M4 15v5h16v-5',
  download:'M12 3v13m-5-5 5 5 5-5M4 15v5h16v-5',
  copy:'M9 9h11v12H9zM15 6V3H4v12h2',
  left:'m14 6-6 6 6 6',right:'m10 6 6 6-6 6',
  chevron:'m6 9 6 6 6-6',arrow:'M4 12h16m-6-6 6 6-6 6',
  code:'m7 7-5 5 5 5m10-10 5 5-5 5M14 4l-4 16',
  ok:'m4 12 5 5L20 6',cross:'M6 6l12 12M6 18 18 6',
  external:'M7 17 18 6M8 6h10v10',
  search:'M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0Zm-2 5 6 6',
  branch:'M6 8v8m12-8v1a3 3 0 0 1-3 3H9a3 3 0 0 0-3 3v1M9 5a3 3 0 1 0-6 0 3 3 0 0 0 6 0Zm0 14a3 3 0 1 0-6 0 3 3 0 0 0 6 0ZM21 5a3 3 0 1 0-6 0 3 3 0 0 0 6 0Z',
  reset:'M4 10a8 8 0 1 1 1 7M4 4v6h6'
};
const icon = name=>`<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round"><path d="${paths[name]}"/></svg>`;
const params = new URLSearchParams(location.search);
let english = params.has('en') || (!params.has('zh') && !navigator.language.startsWith('zh'));
let report=data.report, imported=false, tools=[], tool, index=0, only=false, timer, sort='methods', query='';
const home = () => data.demo && !['#audit','#diff'].includes(location.hash);
const kinds = {
  UNCHANGED:['未变化','Unchanged','ok'],
  BINDING_FAILED:['绑定失败','Binding failed','bad'],
  SCHEMA_REJECTED:['约束拒绝','Schema rejected','bad'],
  TOOL_REMOVED:['工具移除','Removed','gone'],
  VALUE_CHANGED:['实参变化','Value changed','warn']
};
const label=s=>t(...kinds[s]);
const tone=s=>kinds[s][2];
const changed=c=>c.status!=='UNCHANGED';
const total=(xs,fn)=>xs.reduce((n,x)=>n+fn(x),0);
const tag=(s)=>`<span class="tag ${tone(s)}">${label(s)}</span>`;
const external=(url,text)=>`<a href="${esc(url)}" target="_blank" rel="noopener noreferrer">${esc(text)}${icon('external')}</a>`;
function toast(message){
  const box=$('#toast');
  box.textContent=message;box.hidden=false;
  clearTimeout(timer);timer=setTimeout(()=>box.hidden=true,3500);
}
function prepare(value){
  const entries=Object.entries(value?.traces||{});
  if(!entries.length || entries.length>2000)throw Error();
  function scalars(map){
    return map && typeof map==='object' && !Array.isArray(map) && Object.values(map).every(v=>typeof v==='string');
  }
  const rows=entries.map(([name,trace])=>{
    if(!name || !Array.isArray(trace.calls) || !trace.calls.length ||
       ![trace.before,trace.after,trace.beforeSchema,trace.afterSchema].every(x=>typeof x==='string'))throw Error();
    for(const c of trace.calls){
      if(!Object.hasOwn(kinds,c.status)||typeof c.status!=='string'||typeof c.detail!=='string'||
          typeof c.input!=='string'||!scalars(c.before)||!scalars(c.after))throw Error();
    }
    const calls=[...trace.calls].sort((a,b)=>Number(changed(b))-Number(changed(a)));
    return {name,trace,calls,count:calls.filter(changed).length,status:calls[0].status};
  });
  if(total(rows,r=>r.calls.filter(c=>c.status!=='TOOL_REMOVED').length)!==value.replayed)throw Error();
  return rows.sort((a,b)=>b.count-a.count || a.name.localeCompare(b.name));
}
function load(value,local){
  const next=prepare(value);
  tools=next;report=value;imported=local;only=false;index=0;
  tool=(!local && data.demo && tools.find(r=>r.name==='track'))||tools[0];
}
function shell(){
  document.documentElement.lang=english?'en':'zh-CN';
  const audit=location.hash==='#audit';
  const start=data.demo?`<a href="#start" aria-current="${home()}">${t('快速上手','Start')}</a>`:'';
  $('nav').innerHTML=`${start}<a href="#diff" aria-current="${!home()&&!audit}">${icon('compare')}${t('契约对比','Contract diff')}</a>
      <a href="#audit" aria-current="${audit}">${icon('chart')}${t('开源评测','Source audit')}</a>`;
  $('.actions').innerHTML=`<button class="lang" id="lang">${t('EN','中文')}</button>${external(repo,'GitHub')}
    <button class="primary" id="open">${icon('upload')}${t('导入报告','Open report')}</button>`;
  $('#open').onclick=()=>$('#file').click();
  $('#lang').onclick=()=>{english=!english;render()};
  $('footer').innerHTML=`<span>ToolCallCheck &nbsp; v0.8.1</span><span>${t('文件仅在本机解析','Local file processing only')}</span>
    ${external(repo+'/blob/main/docs/contract-diff.md',t('使用文档','Docs'))}`;
}
function metric(name,value,extra=''){
  return `<div class="metric"><span>${name}</span><strong>${value}</strong><small>${extra}</small></div>`;
}
function render(){
  shell();
  if(home()) return renderStart();
  if(location.hash==='#audit') return renderAudit();
  const all=tools.flatMap((r,i)=>r.calls.map((c,j)=>({i,j,s:c.status})));
  const good=all.filter(c=>c.s==='UNCHANGED').length;
  const removed=all.length-report.replayed;
  const affected=tools.filter(r=>r.count).length;
  const source=imported?t('本地报告','Imported'):data.demo?t('升级示例','Demo'):t('本地报告','Local report');
  const pill=`<span class="source">${source}</span>`;
  $('#app').innerHTML=`<div class="title"><h1>${t('工具契约对比','Tool contract diff')}${pill}</h1>
    <div class="tools">${imported?`<button id="reset">${icon('reset')}${t('还原','Reset')}</button>`:''}
    <button class="outline" id="save">${icon('download')}${t('导出 JSON','Export JSON')}</button></div></div>
    <section class="panel metrics">
      ${metric(t('受影响工具','Affected tools'),affected,` / ${tools.length}`)}
      ${metric(t('基准请求','Baseline calls'),all.length)}
      ${metric(t('已重放','Replayed'),report.replayed)}
      <div class="bars"><div class="legend">
        ${[['ok',t('未变化','Unchanged'),good],['bad',t('有变化','Changed'),report.replayed-good],['gone',t('工具移除','Removed'),removed]]
          .map(([k,n,v])=>`<span><i class="dot ${k}"></i>${n} <b>${v}</b></span>`).join('')}</div>
        <div class="strip">${all.length<=96?all.map(({i,j,s})=>{
          const name=esc(tools[i].name)+' · '+(j+1)+' · '+label(s);
          return `<button class="${s==='UNCHANGED'?'ok':s==='TOOL_REMOVED'?'gone':'bad'}" data-i="${i}" data-j="${j}" aria-label="${name}" title="${name}"></button>`;
        }).join(''):[['ok',good],['bad',report.replayed-good],['gone',removed]].filter(p=>p[1]).map(([k,n])=>`<i class="${k}" style="flex:${n}"></i>`).join('')}</div>
      </div>
    </section>
    <div class="layout"><aside class="panel" id="list"></aside><section class="panel" id="detail"></section></div>`;
  $('#save').onclick=()=>{
    const a=document.createElement('a');
    a.href=URL.createObjectURL(new Blob([JSON.stringify(report,null,2)],{type:'application/json'}));
    a.download='diff.json';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1000);
  };
  if(imported)$('#reset').onclick=()=>{load(data.report,false);render()};
  document.querySelectorAll('.strip button').forEach(b=>b.onclick=()=>{only=false;select(+b.dataset.i,+b.dataset.j)});
  detail();
}
function select(i,j=0){
  tool=tools[i];index=j;detail();
}
function detail(){
  const c=tool.calls[index], n=tool.calls.length;
  $('#list').innerHTML=`<div class="listhead"><h2>${t('工具列表','Tools')}<small>${tools.length}</small></h2>
    <label><input type="checkbox" id="filter" ${only?'checked':''}>${t('仅回归','Affected')}</label></div>
    <div class="items">${tools.map((r,i)=>{
      if(only&&!r.count)return '';
      return `<button data-index="${i}" aria-pressed="${r===tool}"><span class="method"><i class="dot ${tone(r.status)}"></i>${esc(r.name)}</span>
         <span class="itemstate">${label(r.status)}</span>${icon('right')}</button>`;
    }).join('')}</div>`;
  $('#filter').disabled=!tools.some(r=>r.count);
  $('#filter').onchange=e=>{only=e.target.checked;if(only&&!tool.count){tool=tools.find(r=>r.count);index=0}detail()};
  document.querySelectorAll('.items button').forEach(b=>b.onclick=()=>select(+b.dataset.index));
  document.querySelectorAll('.strip button').forEach(b=>b.setAttribute('aria-pressed',tools[+b.dataset.i]===tool&&+b.dataset.j===index));
  const prev=t('上一个请求','Previous request'),next=t('下一个请求','Next request');
  $('#detail').innerHTML=`<div class="detailhead"><div class="toolname">${icon('code')}<h2>${esc(tool.name)}</h2>${tag(c.status)}</div>
    <div class="pager"><button id="prev" aria-label="${prev}" title="${prev}" ${index===0?'disabled':''}>${icon('left')}</button>
    <span>${t('请求','Call')} <b>${index+1}</b> / ${n}</span><button id="next" aria-label="${next}" title="${next}" ${index===n-1?'disabled':''}>${icon('right')}</button></div></div>
    <section class="payload"><div class="line"><small>${t('请求 JSON','Request JSON')}</small>
    <button id="copy">${icon('copy')}${t('复制','Copy')}</button></div><pre>${highlight(c.input)}</pre></section>
    <div class="split">${side(c,false)}${side(c,true)}</div>
    <details><summary>${icon('branch')}${t('签名与 JSON Schema','Signatures & JSON Schema')}${icon('chevron')}</summary>
      <div class="split schema">${['before','after'].map(k=>`<div><pre>${esc(tool.trace[k])}</pre><pre>${esc(tool.trace[k+'Schema']||'—')}</pre></div>`).join('')}</div></details>
    ${c.detail?`<details><summary>${icon('code')}${t('原始诊断','Raw diagnostic')}${icon('chevron')}</summary><pre class="raw">${esc(c.detail)}</pre></details>`:''}`;
  $('#prev').onclick=()=>select(tools.indexOf(tool),Math.max(0,index-1));
  $('#next').onclick=()=>select(tools.indexOf(tool),Math.min(n-1,index+1));
  $('#copy').onclick=async()=>{
    try{await navigator.clipboard.writeText(c.input);toast(t('已复制原始请求','Copied the exact request'))}
    catch{const range=document.createRange();range.selectNodeContents($('.payload pre'));const sel=getSelection();sel.removeAllRanges();sel.addRange(range);toast(t('已选中，请手动复制','Selected for manual copying'))}
  };
}
function highlight(input){
  return input.split(/("(?:\\.|[^"\\])*"|-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?|true|false|null)/g).map((x,i)=>
    i%2?`<span class="${x.startsWith('"')?'str':'num'}">${esc(x)}</span>`:esc(x)).join('');
}
function signature(text){
  if(!text)return '—';
  const simple=text.replace(/^.*?\s[\w.$]+\.([\w$]+\()/,'$1').replace(/(?:[a-z_][\w$]*\.)+/g,'');
  return esc(simple);
}
function side(c,candidate){
  const key=candidate?'after':'before';
  const state=candidate?c.status:'UNCHANGED';
  const color=tone(state);
  const bound=state==='UNCHANGED'||state==='VALUE_CHANGED';
  const sign=tool.trace[key];
  const fields=Object.entries(c[key]);
  let body='';
  if(bound){
    body=fields.map(([name,val])=>{
      const other=c[candidate?'before':'after'][name];
      let content=esc(val);
      if(typeof other==='string'&&val!==other){
        let start=0;
        while(start<val.length && val[start]===other[start])start++;
        content=esc(val.slice(0,start))+'<mark>'+esc(val.slice(start))+'</mark>';
      }
      return `<div class="field"><small>${esc(name)}</small><code>${content}</code></div>`;
    }).join('')||`<p>${t('无顶层标量实参','No top-level scalars')}</p>`;
  }else{
    let msg=c.detail;
    if(state==='TOOL_REMOVED')msg=t('候选版中找不到同名工具。','No matching exposed tool in the candidate.');
    if(state==='BINDING_FAILED' && /out of range of .int./.test(c.detail))msg=t('数值超出 int 范围，上限为 2147483647，下限为 -2147483648。','Outside the int range of −2147483648 to 2147483647.');
    body=`<p>${esc(msg.slice(0,240))}${msg.length>240?'…':''}</p>`;
  }
  return `<div class="side ${color}"><div class="line"><h3>${candidate?t('候选版','Candidate'):t('基准版','Baseline')}</h3>
    <span class="state">${icon(bound?'ok':'cross')}${bound?t('已绑定','Bound'):label(state)}</span></div>
    <code class="signature">${signature(sign)}</code>${body}</div>`;
}
function renderAudit(){
  const sum=k=>total(data.audit,x=>+x[k]);
  const flags=data.flags.map(f=>{
    const kind=({lyrics:'ok',imageUrl:'ok',model:'warn'})[f.parameter]||'gone';
    const status=kind==='ok'?t('已复现','Reproduced'):kind==='warn'?t('待确认','Ambiguous'):t('误报','False positive');
    return `<div class="flag"><span class="tag ${kind}">${status}</span>${external(f.source,f.parameter)}<small>${esc(f.method)}</small></div>`;
  }).join('');
  $('#app').innerHTML=`<div class="title"><h1>${t('开源项目评测','Source audit')}<span class="source">2026-12-16</span></h1>
    ${external(repo+'/tree/v0.8.1/benchmark',t('数据与方法','Data & methods'))}</div>
    <section class="panel metrics auditmetrics">${metric(t('仓库','Repositories'),data.audit.length)}
      ${metric(t('工具方法','Tool methods'),sum('methods'))}${metric(t('直接参数','Parameters'),sum('parameters'))}
      ${metric(t('待复核线索总数','Review candidates'),sum('flags'))}</section>
    <div class="auditlayout"><section class="panel ranking">
    <div class="listhead"><h2>${t('仓库分布','Repositories')}</h2><select id="sort" aria-label="${t('排序','Sort')}">
    <option value="methods">${t('按工具方法','By methods')}</option><option value="parameters">${t('按直接参数','By parameters')}</option></select></div>
    <label class="search">${icon('search')}<input id="query" aria-label="${t('搜索仓库','Search repositories')}" placeholder="${t('搜索仓库','Search repositories')}"></label>
    <div id="repos"></div></section>
    <aside class="panel flags"><h2>${t('可选参数复核','Optionality review')}</h2>
    <p>${t('5 条线索均来自 MateClaw。点击参数名查看固定提交中的声明。','All five candidates are from MateClaw. Open a field to see its declaration.')}</p>${flags}
    <p>${t('误报中的“可选”指嵌套键和文档前言。model 允许留空，能否省略仍有歧义。','False positives refer to a nested key and document front matter. Blank and missing may differ for model.')}</p>
    ${external('https://github.com/mateaix/mateclaw/pull/710','MateClaw #710')}
    <hr><p>${t('样本包含教程和测试模块。MateClaw 占 812 个参数中的 418 个，不能从这里推断行业缺陷率。','The sample includes tutorials and fixtures. MateClaw contributes 418 of 812 parameters. The sample cannot establish a population defect rate.')}</p></aside></div>`;
  $('#query').value=query;
  $('#query').oninput=e=>{query=e.target.value;rank()};
  $('#sort').value=sort;
  $('#sort').onchange=e=>{sort=e.target.value;rank()};
  rank();
}
function rank(){
  const sorted=[...data.audit].sort((a,b)=>b[sort]-a[sort]);
  $('#repos').innerHTML=sorted.filter(r=>r.repository.toLowerCase().includes(query.toLowerCase().trim())).map(r=>
    `<div class="repo">${external('https://github.com/'+r.repository+'/tree/'+r.commit,r.repository)}
      <div class="track"><i style="width:${100*r[sort]/sorted[0][sort]}%"></i></div><b>${esc(r[sort])}</b></div>`
  ).join('')||`<p>${t('没有匹配的仓库','No matching repositories')}</p>`;
}
$('#file').onchange=async e=>{
  const file=e.target.files[0];e.target.value='';
  if(!file)return;
  try{
    if(file.size>16*1024*1024)throw Error();
    load(JSON.parse(await file.text()),true);
    location.hash='diff';render();
    toast(t('已在本地读取报告','Report opened locally'));
  }catch{
    toast(t('请选择 v0.8+ 的 diff.json，最大 16 MB','Choose a v0.8+ diff.json up to 16 MB'));
  }
};
window.addEventListener('hashchange',()=>{render();window.scrollTo(0,0)});
load(data.report,false);
window.addEventListener('DOMContentLoaded',render);

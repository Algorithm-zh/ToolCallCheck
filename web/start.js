// This page replays the bundled CI fixture, independent of any report opened locally.
const ids = ['9007199254740992', '9007199254740993', '9223372036854775807'];
let selectedId = 1, snippet = 'JUnit';
const snippets = {
  JUnit: `ToolCallCheck.inspect(Orders.class, "track")
    .probe("{\\"id\\":9007199254740993}")
    .requireExactInteger("id");`,
  Maven: `<dependency>
  <groupId>io.github.algorithm-zh</groupId>
  <artifactId>toolcallcheck</artifactId>
  <version>0.8.1</version>
  <scope>test</scope>
</dependency>`,
  Gradle: 'testImplementation("io.github.algorithm-zh:toolcallcheck:0.8.1")'
};

function renderStart() {
  const trace = data.report.traces.track;
  const calls = ids.map(id => trace?.calls.find(c => c.input === `{"id":${id}}`));
  if (!calls.every(c => c?.before.id && c.after.id)) {
    location.hash = 'diff';
    return;
  }
  const guide = english ? '#use-in-a-spring-ai-or-langchain4j-project' :
    '/blob/main/README.zh-CN.md#在自己的项目中测试';
  $('#app').innerHTML = `<section class="intro">
    <div class="pitch">
      <div class="kicker">Spring AI &nbsp; / &nbsp; LangChain4j</div>
      <h1>${t('调用成功了。<br>订单号<span>还对吗？</span>',
        'The call passed.<br>Did the <span>ID change?</span>')}</h1>
      <p>${t('用 ToolCallCheck 在 JUnit 里检查 Java 工具实际收到的参数。无需接入模型，也不会执行工具方法体。',
        'Test the arguments your Java tools actually receive with ToolCallCheck and JUnit. No model calls or tool body execution.')}</p>
      <div class="cta">
        <a class="primary" id="starter" download="toolcallcheck-starter.zip"
           href="data:application/zip;base64,${data.starter}">${icon('download')}${t('下载 Maven 示例','Download starter')}</a>
        <a href="#diff">${t('查看完整报告','Explore report')}${icon('arrow')}</a>
      </div>
      <small>${t('解压后在项目目录运行','Unzip and run')} <code>mvn test</code> · JDK 21 · Maven 3.9</small>
    </div>
    <div class="lab">
      <div class="line"><strong>${icon('code')} track(id)</strong><small>Spring AI · 2.1.0</small></div>
      <div class="switches" role="group" aria-label="${t('选择订单号','Choose an order ID')}">
        ${['2⁵³','2⁵³ + 1','Long.MAX_VALUE'].map((s,i) => `<button data-id="${i}">${s}</button>`).join('')}
      </div>
      <div id="capture" aria-live="polite"></div>
      <div class="labfoot">${icon('branch')}${t('回放 Java 实测记录','Recorded Java calls')}
        <a id="inspect" href="#diff">${imported?t('返回本地报告','Back to local report'):t('查看这次调用','Inspect call')}${icon('arrow')}</a></div>
    </div>
  </section>
  <section class="setup">
    <div>
      <h2>${t('给自己的工具加一道检查','Test your own tool')}</h2>
      <p>${t('在已有框架依赖的项目中添加测试依赖，编译时启用 <code>-parameters</code>。将示例里的类名、方法名和请求换成你的。','Add the test dependency alongside your framework. Compile with <code>-parameters</code> and replace the class, method and input in the example.')}</p>
      ${external(repo+guide,t('接入指南','Integration guide'))}
    </div>
    <div class="snippet">
      <div class="line"><div class="formats">${Object.keys(snippets).map(s => `<button data-format="${s}">${s}</button>`).join('')}</div>
        <button id="copy-code">${icon('copy')}${t('复制','Copy')}</button></div>
      <pre></pre>
    </div>
  </section>
  <div class="star">${t('这个测试帮你发现了问题？欢迎给项目点个 Star。','Caught a regression? Give ToolCallCheck a star on GitHub.')}
  ${external(repo,'GitHub')}</div>`;

  function replay() {
    const c = calls[selectedId];
    const delta = BigInt(c.after.id) - BigInt(c.before.id);
    const outcome = delta === 0n ? t('ID 保持不变','ID preserved') :
      t('ID 发生变化','ID changed') + ' (' + (delta > 0n ? '+' : '−') + (delta > 0n ? delta : -delta) + ')';
    document.querySelectorAll('[data-id]').forEach(b => b.setAttribute('aria-pressed', +b.dataset.id === selectedId));
    $('#capture').innerHTML = `<small>${t('请求 JSON','Request JSON')}</small>
      <pre>${highlight(c.input)}</pre>
      ${['before','after'].map((key,i) => {
        const value = c[key].id;
        const last = delta ? `<mark>${esc(value.slice(-1))}</mark>` : esc(value.slice(-1));
        return `<div class="capture-row"><span>${i?'double':'long'}</span><code>${esc(value.slice(0,-1))}${last}</code></div>`;
      }).join('')}
      <div class="verdict ${delta?'loss':''}">${icon(delta?'compare':'ok')}${outcome}</div>`;
    $('#inspect').onclick = () => {
      if (imported) return;
      only = false;
      tool = tools.find(r => r.name === 'track');
      index = tool.calls.indexOf(c);
    };
  }
  document.querySelectorAll('[data-id]').forEach(b => b.onclick = () => {
    selectedId = +b.dataset.id;
    replay();
    showCode();
  });
  replay();

  function showCode() {
    document.querySelectorAll('[data-format]').forEach(b => b.setAttribute('aria-pressed', b.dataset.format === snippet));
    $('.snippet pre').textContent = snippets[snippet].replace(ids[1], ids[selectedId]);
  }
  document.querySelectorAll('[data-format]').forEach(b => b.onclick = () => {
    snippet = b.dataset.format;
    showCode();
  });
  showCode();
  $('#copy-code').onclick = async () => {
    try {
      await navigator.clipboard.writeText($('.snippet pre').textContent);
      toast(t('已复制代码','Code copied'));
    } catch {
      getSelection().selectAllChildren($('.snippet pre'));
      toast(t('已选中，请手动复制','Selected for manual copying'));
    }
  };
}

# ToolCallCheck

[English](README.md) · 简体中文 · [从 Maven Central 安装](#在自己的项目中测试)

**在 JUnit 中检查 Spring AI 和 LangChain4j 工具实际收到的 Java 参数。** 无需模型、API Key 或运行中的应用。

把订单工具的 `long id` 改为 `double id`。同一条 JSON 仍然能通过校验，绑定也成功了，订单号却从 `9007199254740993` 变成了 `9007199254740992`。

[**切换三个 ID 看实测值**](https://algorithm-zh.github.io/ToolCallCheck/?zh) · [下载 Maven 示例](https://algorithm-zh.github.io/ToolCallCheck/toolcallcheck-starter.zip) · [接入自己的项目](#在自己的项目中测试) · [接入 GitHub Actions](#在-github-上自动检查)

[![切换相邻 ID，比较 Java 的 long 和 double 实参](docs/quickstart-zh.png)](https://algorithm-zh.github.io/ToolCallCheck/?zh)

## 让测试抓住这次变化

1. [下载示例 ZIP](https://algorithm-zh.github.io/ToolCallCheck/toolcallcheck-starter.zip)，解压后在 `pom.xml` 所在目录运行 `mvn test`。使用 JDK 21 和 Maven 3.9。首次运行会从 Maven Central 下载依赖。
2. 预期 3 个测试全部通过。第三个测试专门验证了两个框架都能把不同的 ID 绑定成同一个 `double`。
3. 把 [OrderIdTest.java](web/starter/src/test/java/example/OrderIdTest.java) 中第一个 `track(long id)` 改成 `track(double id)`，再跑一次。第一项测试会在下面的断言处失败。

```java
ToolCallCheck.inspect(Orders.class, "track")
    .probe("{\"id\":9007199254740993}")
    .requireExactInteger("id");
```

网页回放 CI 记录的实参。本地测试通过框架原生绑定器捕获参数，跳过工具方法体。[查看 48 条基准请求](https://algorithm-zh.github.io/ToolCallCheck/?zh#diff) · [查看 19 个仓库的评测](https://algorithm-zh.github.io/ToolCallCheck/?zh#audit) · [下载离线报告](https://github.com/Algorithm-zh/ToolCallCheck/releases/latest/download/viewer.html)

<details>
<summary>更多可复现实例 · Spring AI 嵌套 Schema、LangChain4j 小数精度，以及工具升级</summary>

**[Spring AI 修复 PR #7656](https://github.com/spring-projects/spring-ai/pull/7656)** · 同一个过滤器，单独使用时能收到 `code="GB"`。增加另一个参数后，2.1.0 生成的 Schema 拒绝了 `code`，却接受了错误的 `label`，Java 收到的 `code` 变成了 `null`。运行 `mvn -Dtest=SpringSchemaReplayTest test` 可[复现并对照补丁结果](docs/spring-schema-replay.md)。

**v0.8.1 实测** · LangChain4j 1.18.0 把 `0.10000000000000001` 和 `0.1` 都传成了 `BigDecimal("0.1")`。运行 `mvn -Dtest=DecimalBindingTest test` 可对照原生执行器复现。已提交 [上游 Issue #7612](https://github.com/langchain4j/langchain4j/issues/7612)。

**交互式报告** · 打开 `track` 查看两个版本的 Java 实参，点击上方色条切换请求。选择 `lookup` 可复现超出 Integer 上限的输入。展开下方的签名与 JSON Schema 查看两个版本的工具定义。支持在浏览器本地导入 v0.8 生成的 `diff.json`，文件不会上传。双目录 Action 完成对比后会提供可离线打开的 `viewer.html`。

**契约变更检测** · [比较两个版本的 Agent 工具](docs/contract-diff.md)。在刻意设计的升级示例中，两版各自的 6 个方法都通过了省略检查。把旧版能接收的请求交给新版后，发现 5 个工具的行为发生变化。

| 旧请求 | 代码变化 | 新版结果 |
| --- | --- | --- |
| `lookup({"id":2147483648})` | Long 改为 Integer | Schema 接受，Java 绑定失败 |
| `search({"query":"sample"})` | detail 改为必填 | Schema 拒绝 |
| `page({})` | 默认值从 10 改为 20 | 两次调用都成功，实参不同 |
| `track({"id":9007199254740993})` | long 改为 double | 接收到的 ID 减少了 1 |
| `ping({})` | 删除工具 | 找不到旧工具名 |

**v0.6.0 源码评测** · [19 个固定版本仓库](benchmark/README.md)中，15 个仓库识别出 419 个工具方法、812 个直接参数。5 条可选性线索经复核，2 条在真实工具类上复现，2 条属于误报，1 条语义仍有歧义。[仓库统计](benchmark/coverage.csv) · [参数索引与源码行号](benchmark/parameters.csv)

**自动检查** · [GitHub Action](docs/github-action.md) 可在每次提交时自动检查 Maven 模块，无需向业务项目添加测试依赖。省略字段导致绑定失败时，报告会保留复现输入。另有 [MateClaw PR #710](https://github.com/mateaix/mateclaw/pull/710)，修复两个描述为可选、实际却必填的参数。

**跨框架实测** · 同一个 `long` 参数，输入 `9007199254740993` 能保留原值。只在末尾加上 `.0`，两个框架都收到了 `9007199254740992`。[查看迁移对照](docs/framework-comparison.md)，或在离线报告里选择第 6 个案例。

**上游实测** · [取自三个开源仓库的 6 个工具方法](docs/upstream-replay.md)全部通过顶层字段省略检查。深入测试后，发现其中 3 个方法的 Schema 接受了超出 Java `int` 表示范围的整数。报告包含原始输入和边界对照。

[下载六案例教程](https://github.com/Algorithm-zh/ToolCallCheck/releases/latest/download/toolcallcheck.html) · [核心实现](src/main/java/dev/toolcallcheck/ToolCallCheck.java) · [可执行案例](src/test/java/dev/toolcallcheck/IntentTest.java) · [版本记录](CHANGELOG.md)

</details>

## 复跑演示

使用 JDK 21、Maven 3.9，编译目标为 Java 17。首次构建需要下载依赖。

```sh
mvn clean verify
```

在浏览器中打开 `target/toolcallcheck.html`，可切换 6 个案例和 14 组对照记录。页面读取本次 JUnit 测试生成的数据。仓库中的 [demo.html](docs/demo.html) 是 Spring AI 2.1.0 的固定快照，下载后直接打开即可。报告目前只展示内置案例。

## 无需构建目标项目的源码检查

在本仓库根目录使用 JDK 21 运行以下命令，替换目标源码目录即可。解析器只读取 Java 语法树，无需安装目标项目的依赖。

```sh
java src/main/java/dev/toolcallcheck/SourceAudit.java path/to/src/main/java target/audit.csv
```

`OPTIONAL_TEXT` 表示参数描述提到可选，但注解没有明确允许省略。`OPTIONAL_PRIMITIVE` 提示可选基本类型可能绑定失败。两种标记都需要复核。比如 Markdown 的 YAML 头部可选，正文依然可能必填。确认业务语义后，可以用 Action 的 `expect-optional` 验证。

使用 `python benchmark/replay.py --check` 可从 19 个固定提交重建并比对两份 CSV。首次运行需要下载各仓库的 Git 快照。样本包含示例和测试模块，MateClaw 贡献了 418 个参数，数据不代表行业缺陷率。

## 在 GitHub 上自动检查

在独立 Maven 模块的仓库根目录新增 `.github/workflows/tool-contracts.yml`。

```yaml
name: Check tool contracts
on: [push, pull_request]
permissions:
  contents: read
jobs:
  tools:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with:
          distribution: temurin
          java-version: '21'
          cache: maven
      - uses: Algorithm-zh/ToolCallCheck@v0.8.1
```

Action 执行 `clean compile` 后扫描 `target/classes` 中的工具，逐个省略顶层参数。找不到工具、无法检查某个方法、绑定失败或可选字段声明不匹配时，检查都会失败。查看任务摘要和 `toolcallcheck` 附件即可拿到诊断及复现输入。

如果业务允许省略歌词，可以在最后一个步骤下添加 `with` 配置。请替换成项目中的完整类名、Java 方法名和 JSON 字段名。

```yaml
        with:
          expect-optional: |
            com.example.MusicTools#play.lyrics
```

[完整配置与限制](docs/github-action.md) · [通过和失败的示例](integration/action) · [自动验证流程](.github/workflows/action.yml)

### 在 PR 上检查向后兼容性

使用[双目录工作流](docs/contract-diff.md#run-on-a-pull-request)分别检出 PR 的基准提交和待合并代码。将两个 Maven 模块的路径传入 `base-directory` 和 `working-directory`。Action 在两个 JVM 中运行，按模型看到的工具名配对。它会报告工具删除、约束拒绝、绑定失败和顶层标量实参变化。

GitHub 摘要会给出复现输入。附件中的 `baseline.json` 保存旧版接受的请求，`diff.json` 记录变化。只保留真实绑定成功的旧输入，避免把原有失败算作新增回归。每个工具默认最多探索 128 组试验，超过预算会让检查失败。没有发现回归只说明已测样本通过。

## 在自己的项目中测试

从 Maven Central 添加 [ToolCallCheck 0.8.1](https://central.sonatype.com/artifact/io.github.algorithm-zh/toolcallcheck/0.8.1) 测试依赖。保留项目已有的 `spring-ai-model` 或 `dev.langchain4j:langchain4j` 依赖，并使用 `-parameters` 编译工具类。仅在跨框架对照时需要同时引入两个框架。

```xml
<dependency>
  <groupId>io.github.algorithm-zh</groupId>
  <artifactId>toolcallcheck</artifactId>
  <version>0.8.1</version>
  <scope>test</scope>
</dependency>
```

[验证签名或从 GitHub 手动安装](docs/central.md)。

### 检查迁移前后的同一份请求

```java
var original = ToolCallCheck.inspect(Original.class, "orders");
var migrated = ToolCallCheck.inspect(Migrated.class, "orders");
original.compareWith(migrated, "{\"id\":7,\"limit\":5}").requireSameArguments();
migrated.probe("{\"id\":9007199254740993}").requireExactInteger("id");
```

[完整示例](src/test/java/dev/toolcallcheck/MigrationTest.java)会生成 `target/framework-comparison.json`。第一条断言要求两边均绑定成功且实参相同。第二条独立核对顶层整数与 JSON 原值，能发现两边都发生的精度损失。LangChain4j 使用 `@P` 声明的对外参数名，自动排除 `@ToolMemoryId` 和 `InvocationContext`。

### 自动扫描一个工具类

```java
@Test
void checkAllOrdersTools() {
    ToolCallCheck.scan(Orders.class).verify();
}
```

下方示例中的 `Orders` 故意保留了一个可选基本类型参数。无需手写 JSON，扫描器就能识别方法、生成完整请求，再逐个省略顶层字段，验证 Spring AI 能否把参数传到 Java 方法入口。

如果需要在 CI 中保留诊断信息，可以在断言前导出 JSON。

```java
var report = ToolCallCheck.scan(Orders.class);
java.nio.file.Files.writeString(java.nio.file.Path.of("scan.json"), report.toJson());
report.verify();
```

[下载样例报告](https://github.com/Algorithm-zh/ToolCallCheck/releases/download/v0.2.0/toolcallcheck-scan.json)。报告对应故意设置的两个失败参数。扫描器删掉了无关的备注字段，保留另一个会独立引起失败的参数。每次缩减都要满足两个条件，原错误仍然出现，且只补回目标字段就能成功绑定。每处失败最多尝试删除 32 个其他字段，结果不保证全局最小。

| 状态 | 如何理解 |
| --- | --- |
| PASSED | 完整样例和 Schema 允许的单字段省略请求均能绑定。缺失必填字段时被拒绝属于预期行为。 |
| FAILED | 省略字段后绑定失败时，查看 `failures` 中的复现输入。对外参数名重复时，查看 `detail` 中的冲突信息。 |
| SKIPPED | 方法签名不支持，或自动样例无法绑定。可根据场景改用 `inspect(...).verify(...)` 提供样例。 |

`verify()` 遇到失败或跳过都会抛出断言错误。没有任何工具的类会抛出异常。自动生成支持常见标量、枚举、对象和数组，嵌套深度上限为 12。暂不展开递归引用或求解任意约束。

### 检查 LangChain4j 参数重名

在 `plan(@P(name = "to") String from, String to)` 中，起点和终点都对应 JSON 字段 `to`。模型传入 `{"to":"Paris"}`，两个实参就可能都变成 Paris。删除别名即可分别暴露 `from` 和 `to`。这个案例源于 [LangChain4j #7644](https://github.com/langchain4j/langchain4j/issues/7644)。

`main` 分支已加入检测，v0.8.1 尚未包含。遇到重名时，`inspect` 会抛出异常，类扫描会将该方法标记为 `FAILED`，列出两个 Java 形参名，继续检查其他方法并阻止生成不完整的基线。检测会排除 `@ToolMemoryId`、`InvocationContext`、`InvocationParameters` 和 `LangChain4jManaged`。运行 `mvn -Dtest=LangChainTest test` 可验证[回归用例](src/test/java/dev/toolcallcheck/LangChainTest.java)。

### 深入检查嵌套字段和数值边界

```java
var check = ToolCallCheck.inspect(Orders.class, "find");
var report = check.explore();
java.nio.file.Files.writeString(java.nio.file.Path.of("replay.json"), report.toJson());
report.verify();
```

`explore()` 从自动生成的请求出发，也可调用 `explore(seed, 128)` 传入完整 JSON 和试验上限。它沿着输入遍历嵌套对象和数组，测试显式 null、清空数组、单独省略字段，以及两个分别省略仍能绑定的同级字段同时缺失的情况。数值检查对比 Java 整数类型的上下限和浮点精度转折处的相邻整数。

默认最多 128 组，每组数值对照包含两条请求。初始样例无法绑定会直接抛出异常。预算耗尽且还有待测项，或校验通过但参数绑定失败时，`verify()` 会报错。通过 `collisions()` 单独查看实参相同的数值对，是否需要保留差别由业务决定。报告含原始请求，请用合成输入。

### 找到模型可以合法省略、Java 却接不住的参数

```java
import dev.toolcallcheck.ToolCallCheck;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

class OrderContractTest {
    public static class Orders {
        @Tool(description = "查询订单")
        public String find(String id, @ToolParam(required = false) boolean detail) {
            throw new AssertionError("业务方法不应被执行");
        }
    }

    @Test
    void detailMayBeOmitted() {
        ToolCallCheck.inspect(Orders.class, "find")
            .verify("{\"id\":\"7\",\"detail\":false}", "detail");
    }
}
```

此用例应当失败。完整请求可以绑定。删掉 `detail` 后，Schema 仍接受请求，Java 无法将空值传给基本类型。将形参改为 `Boolean` 后重跑，通过绑定检查。业务代码仍需处理缺省值。

`verify(seed)` 每次从完整示例移除一个顶层字段，检查 Schema 接受的变体能否成功绑定。传入额外字段名，例如 `verify(seed, "lyrics")`，表示业务明确要求它可省略。即使框架把它标成必填，测试仍会提示冲突。示例必须包含这些字段。

### 验证两个输入代表不同业务意图

```java
ToolCallCheck.inspect(Examples.class, "lossy")
    .distinguish("{\"id\":9007199254740992}", "{\"id\":9007199254740993}")
    .requireDistinct();
```

这里引用仓库的 [Examples](src/test/java/dev/toolcallcheck/Examples.java) 测试类。上例使用 `double` 接收 ID，两条请求都会通过 Schema 校验，却得到相同的值。改用 `String` 并传入 JSON 字符串可以保留两个标识符。是否应该区分由测试作者决定。

| 检查 | 结果 |
| --- | --- |
| `probe(json)` | 返回原始输入、状态、可见实参和诊断详情 |
| `omissions(seed)` | 返回每个被移除的字段及对应结果，包含应被拒绝的必填字段 |
| `distinguish(a, b)` | 两次都绑定成功后比较实参。相同为 COLLISION，不同为 DISTINCT。任一请求失败为 UNCOMPARABLE |
| `allowExplicitNull(field)` | 创建新的测试定义，显式允许该字段为 null。原定义保持不变 |

## 验证范围

| 来源 | 实测观察 |
| --- | --- |
| [Spring AI #6723](https://github.com/spring-projects/spring-ai/issues/6723) | 省略可选 boolean 时复现反射调用异常。保留了绕开本库直接调用框架的对照测试 |
| [Spring AI #6046](https://github.com/spring-projects/spring-ai/issues/6046) | 按问题构造的更新工具默认拒绝显式 null。测试中手动放宽 Schema 后，缺失和显式 null 都绑定为 null。使用 KEEP 和 CLEAR 枚举可保留差异 |
| [MateClaw 音乐](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/music/MusicGenerateTool.java#L24-L30) 与 [3D 工具](https://github.com/mateaix/mateclaw/blob/28f94e069c0cd4063abba0862622d842a2574953/mateclaw-server/src/main/java/vip/mate/tool/model3d/Model3dGenerateTool.java#L28-L34) | [单独编译上游服务模块](docs/mateclaw.md)，验证省略 lyrics 或 imageUrl 的结果。离线演示仍使用重建签名 |
| [微软 TravelTools](https://github.com/microsoft/Spring-AI-for-Beginners/blob/26dfb7623f0ec19d96869bae923f40152aac0016/06-agents/src/main/java/com/example/springai/agents/showcase/TravelTools.java) | 单独编译未修改的上游示例文件，3 个方法都正确接收中文城市，6 次省略必填字段都被拒绝 |

使用 Windows、JDK 21 验证 Spring AI 1.1.5、2.0.0、2.1.0，搭配 LangChain4j 1.18.0，每个版本运行 46 个内置测试及 3 个独立源码集成测试。通过表示观察值符合预期，包含故意触发的失败样例。CI 默认只跑内置测试，手动触发工作流时加入独立源码验证。

[LangChain4j 上游示例](src/test/java/dev/toolcallcheck/LangChainExamplesIT.java)的 4 个方法均通过顶层省略测试。深入探索的 28 组试验共生成 44 条请求，其中 20 条在两个方法上触发同类整数越界问题。工具体没有执行。

### 复跑独立源码验证

以下命令在 PowerShell 中执行。源文件不纳入仓库。集成测试先核对 SHA-256，再用本机 JDK 关闭注解处理器并编译。

```powershell
New-Item -ItemType Directory -Force .local | Out-Null
Get-Content src/test/resources/upstream.txt | ForEach-Object {
    $hash, $url = $_.Split(' ')
    $path = Join-Path '.local' $url.Split('/')[-1]
    curl.exe -fsSL --retry 3 $url -o $path
    if ($LASTEXITCODE -ne 0 -or (Get-FileHash $path).Hash -ne $hash) { throw "下载或校验失败 $path" }
}
foreach ($v in '1.1.5','2.0.0','2.1.0') {
    mvn "-Dspring-ai.version=$v" '-Dtest=*Test,*IT' clean verify
    if ($LASTEXITCODE -ne 0) { throw "验证失败 $v" }
}
```

## 实现边界

- 读取 Spring AI 或 LangChain4j 的工具定义，用 networknt 校验 JSON Schema。合法请求进入框架的 `MethodToolCallback` 或 `DefaultToolExecutor`，Mockito 记录实参。检查范围止于方法入口。
- 支持当前类直接声明、公开、可覆盖且同名唯一的 `@Tool` 实例方法。查找时使用 Java 方法名。上下文采用固定测试值，不参与实参比较。仅在信任的测试代码上运行，类初始化和 DTO 反序列化仍可能执行用户代码。
- 实参按字段使用 `Objects.deepEquals` 比较。自定义对象需要合适的值相等语义。`scan()` 只覆盖单个顶层字段的省略，`explore()` 从具体请求中探索同级字段两两省略的组合。
- 报告展示合成数据。断言可能包含输入和实参，建议用虚构样本。未覆盖模型供应商的二次 Schema 转换、业务逻辑和线上调用成功率。

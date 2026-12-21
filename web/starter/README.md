# Test an order ID with ToolCallCheck

Run `mvn test` here with JDK 21 and Maven 3.9. The first run downloads dependencies from Maven Central. No application, model or API key is needed.

1. All three tests should pass. The third checks that both frameworks bind two different IDs to the same `double`.
2. In [OrderIdTest.java](src/test/java/example/OrderIdTest.java), change the first `track(long id)` to `track(double id)`. Run `mvn test` again. The first test should fail for `9007199254740993`.
3. Restore `long`. To check your own tool, keep your framework, add the test dependency and use your tool class and Java method name in `inspect`. Compile with `-parameters`.

This isolated example uses Mockito's subclass mock maker so it can run with dynamic agent loading disabled. It needs non-final classes and methods. Keep your project's Mockito configuration when adopting the assertion.

[ToolCallCheck](https://github.com/Algorithm-zh/ToolCallCheck) · [Recorded calls](https://algorithm-zh.github.io/ToolCallCheck/#diff)

## 中文

使用 JDK 21 和 Maven 3.9，在本目录运行 `mvn test`。首次运行会下载依赖，无需启动应用或配置模型密钥。

三个测试应全部通过。第三个测试验证两个框架都把相邻的 ID 绑定成了同一个 `double`。把测试文件里第一个 `track(long id)` 改成 `track(double id)`，再运行一次。第一个测试会在 ID 为 `9007199254740993` 时失败。恢复为 `long` 后，把同样的断言用到自己的工具类和 Java 方法上。编译工具时请启用 `-parameters`。

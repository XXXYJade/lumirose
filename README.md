# LumiRose

一个学习导向、面向生产接入的 Java Agent 框架。把「模型调用 → 工具循环 → 流式输出 → 上下文压缩 → 会话持久化」收敛成一条能读完的链路。

- 单一 SSE 传输：`run` 与 `streamRun` 共用同一套请求、工具循环与提交逻辑。
- 单一结果类型：`LumiRoseResult`；流式增量通过 `deltas()` 消费，不需要实现 Listener。
- 原子提交：成功结束才写仓储；失败、取消、压缩失败都不写。
- 可替换持久化：只依赖 `ConversationRepository` SPI，内置内存实现。
- Java 17、OkHttp、Jackson、SLF4J；`mvn -o test` 离线运行。

当前版本：**1.0.0**。

## 文档

| 文档 | 内容 |
|---|---|
| [开发者文档](docs/index.md) | 接入方式、配置项、典型用法、行为承诺、错误码、SPI 契约 |

需求文档属内部资料，放在 `internal/`，不随站点发布。

## 构建

```bash
mvn test        # 首次：需要联网取依赖
mvn -o test     # 依赖已缓存：离线跑
mvn -DskipTests install
```

装到本地仓库后坐标是 `io.github.xxxyjade:lumirose:1.0.0`。

机器上没有 Maven 3.9 时，用仓库自带的 wrapper，首次会自动下载：`./mvnw test`（Windows 用 `mvnw.cmd test`）。

## 最小示例

```java
import io.github.xxxyjade.lumirose.agent.LumiRoseAgent;
import io.github.xxxyjade.lumirose.client.LumiRoseClient;
import io.github.xxxyjade.lumirose.common.result.LumiRoseResult;
import io.github.xxxyjade.lumirose.repository.InMemoryConversationRepository;
import io.github.xxxyjade.lumirose.tool.ToolContext;
import io.github.xxxyjade.lumirose.tool.impl.TimeTool;

public class Main {
    public static void main(String[] args) {
        LumiRoseClient client = LumiRoseClient.builder()
                .baseUrl("https://api.deepseek.com")
                .apiKey(System.getenv("DEEPSEEK_API_KEY"))
                .model("deepseek-chat")
                .build();

        ToolContext tools = ToolContext.builder()
                .register(new TimeTool())
                .build();

        LumiRoseAgent agent = LumiRoseAgent.builder()
                .client(client)
                .toolContext(tools)
                .repository(new InMemoryConversationRepository())
                .systemMessage("你是一个简洁的助手")
                .maxTurns(10)
                .contextWindowTokens(128_000)
                .build();

        LumiRoseResult result = agent.streamRun(1L, "现在几点了？请用时间工具查一下再回答我。");

        for (String delta : result.deltas()) {
            System.out.print(delta);
        }

        System.out.println();
        System.out.println(result.content());
    }
}
```

`deltas()` 只产出正文增量，且只能消费一次；需要提前停止时调用 `result.cancel()`。`LumiRoseResult` 不是资源，没有 `close()`。同步用法把 `streamRun` 换成 `run`。

## 许可

Apache License 2.0，见 [LICENSE](LICENSE)。

---
hide:
  - navigation
---

# 开发者文档

<span class="lr-badge">v1.0.0</span><span class="lr-badge">JDK 17+</span><span class="lr-badge">Apache-2.0</span>

!!! abstract "概览"

    - **运行环境**：JDK 17 及以上，构建工具为 Maven 或 Gradle。
    - **依赖**：单一坐标 `io.github.xxxyjade:lumirose:1.0.0`，传递 OkHttp、Jackson、SLF4J。
    - **调用入口**：`LumiRoseClient` → `LumiRoseAgent` → `run()` 或 `streamRun()`。
    - **接入前必读**：[行为约定与限制](#traps)。该节列出的约束在集成阶段均会遇到。

## 1. 安装与依赖 {: #install }

要求 JDK 17 及以上。运行期传递依赖三个：OkHttp 4.12、Jackson 2.18、SLF4J 2.0（仅包含 API，日志实现由使用方提供）。

1.0.0 尚未发布至 Maven Central，需先从源码安装到本地仓库：

```bash
git clone git@github.com:XXXYJade/lumirose.git
cd lumirose
mvn -DskipTests install
```

然后按坐标引用（未安装 Maven 3.9 时，可改用仓库内置的 wrapper：`./mvnw`，Windows 下为 `mvnw.cmd`，首次运行自动下载）：

=== "Maven"

    ```xml
    <dependency>
      <groupId>io.github.xxxyjade</groupId>
      <artifactId>lumirose</artifactId>
      <version>1.0.0</version>
    </dependency>
    ```

=== "Gradle"

    ```groovy
    implementation 'io.github.xxxyjade:lumirose:1.0.0'
    ```

最小可运行示例：

```java title="Main.java"
LumiRoseClient client = LumiRoseClient.builder()
        .baseUrl("https://api.deepseek.com")
        .apiKey(System.getenv("DEEPSEEK_API_KEY"))
        .model("deepseek-chat")
        .build();

LumiRoseAgent agent = LumiRoseAgent.builder()
        .client(client)
        .toolContext(ToolContext.builder().build())
        .repository(new InMemoryConversationRepository())
        .build();

System.out.println(agent.run(1L, "你好").content());
```

任何 OpenAI 兼容的 `/chat/completions` 端点均可接入；更换供应商只需替换 `baseUrl` 与 `model`。框架不提供 provider 适配层，此为有意取舍：供应商差异由使用方承担。

## 2. 配置 {: #config }

### LumiRoseClient.builder()

| 参数 | 必填 | 默认 | 说明 |
|---|---|---|---|
| `baseUrl` | 是 | — | 必须以 `http://` 或 `https://` 开头；末尾斜杠自动去掉 |
| `apiKey` | 是 | — | 只用于 `Authorization: Bearer` |
| `model` | 是 | — | 请求体的 `model` 字段，如 `deepseek-chat` |
| `maxTokens` | 否 | 不发送 | 默认输出上限，请求级设置优先 |

!!! note "超时不可配置"

    连接 10 秒、写 30 秒、读 120 秒，不提供配置项。流式响应按整段读取计，长回答不会因 120 秒被截断；供应商无响应时，需等待读超时后才会收到 `CLIENT_IO_ERROR(2003)`。

四个参数都在 `build()` 时校验，不合法抛 `CONFIG_INVALID(1001)`。

### LumiRoseAgent.builder()

| 参数 | 必填 | 默认 | 说明 |
|---|---|---|---|
| `client` | 是 | — | 模型客户端 |
| `toolContext` | 是 | — | 不注册工具也要传空表 `ToolContext.builder().build()` |
| `repository` | 是 | — | 会话持久化实现 |
| `systemMessage` | 否 | `You are a helpful assistant!` | 传 `null` 或空白表示不发送系统消息 |
| `maxTurns` | 否 | `10` | 单次运行最大模型轮次，工具轮也计数 |
| `maxRetries` | 否 | `0` | 可重试错误的重试次数，**默认不重试** |
| `retryBaseDelayMillis` | 否 | `500` | 退避基数，指数增长 |
| `retryMaxDelayMillis` | 否 | `8000` | 退避上限，不能小于基数 |
| `contextWindowTokens` | 否 | `null` | 配了才启用压缩，`null` 表示永不压缩 |
| `contextCompressionThreshold` | 否 | `0.65` | 触发压缩的窗口占比，必须严格在 (0,1) 内 |

校验失败一律 `CONFIG_INVALID(1001)`，且在 `build()` 抛，不会拖到第一次运行。

## 3. 使用示例 {: #usage }

### 3.1 同步调用与流式调用

两种调用返回同一结果类型，区别仅在于正文是否逐段交付。

=== "同步 run"

    ```java
    LumiRoseResult result = agent.run(42L, "帮我读一下 pom.xml 里的版本号");

    System.out.println(result.content());
    System.out.println("prompt=" + result.promptTokens()
            + " completion=" + result.completionTokens());
    ```

    阻塞至整次运行结束（含全部工具轮次），返回后正文与用量均可读。

=== "流式 streamRun"

    ```java
    LumiRoseResult result = agent.streamRun(42L, "帮我读一下 pom.xml 里的版本号");

    for (String delta : result.deltas()) {
        System.out.print(delta);
    }

    System.out.println();
    System.out.println(result.content());
    ```

    返回时尚未发起请求，直到首次调用 `hasNext()` 才开始执行。

### 3.2 取消运行

```java title="StreamingDemo.java" hl_lines="6"
LumiRoseResult result = agent.streamRun(42L, "讲一个长一点的故事");

try {
    for (String delta : result.deltas()) {
        System.out.print(delta);
        if (userPressedStop()) {
            result.cancel();
        }
    }
} catch (LumiRoseException e) {
    if (e.getErrorCode() == LumiRoseErrorCode.AGENT_CANCELLED) {
        System.out.println("\n已取消");
    } else {
        throw e;
    }
}
```

`cancel()` 可在任意线程、任意时刻调用。取消后不再产生增量，且不写入仓储。

### 3.3 注册自定义工具

参数类就是工具的契约，schema 由字段生成，不用手写 JSON。

```java title="WeatherTool.java"
public class WeatherArgs implements ToolParameters {
    @JsonProperty(required = true)
    @JsonPropertyDescription("城市名，例如 杭州")
    public String city;
}

Tool weather = Tool.of("weather", "查询指定城市的当前天气", new WeatherArgs(), args -> {
    WeatherArgs a = (WeatherArgs) args;
    return a.city + "：晴，26℃";
});

ToolContext tools = ToolContext.builder()
        .register(weather)
        .build();
```

字段必须声明为 `public` 并标注 `@JsonProperty`，否则既不会进入 schema，也无法反序列化。`required` 只认 `@JsonProperty(required = true)`，字段说明来自 `@JsonPropertyDescription`。

支持的类型：字符串、整数、浮点、布尔、枚举、标量数组、`List<标量>`、嵌套参数对象。`Map`、`Set`、`Optional`、裸 `Object`、对象数组、日期时间、自引用类型会在构造 schema 时直接拒绝，避免到运行期才发现参数无法生成。

### 3.4 内置工具

`TimeTool` 无需参数；`ReadTool`、`WriteTool`、`EditTool`、`DeleteTool` 需传入工作区根目录：

```java
Path ws = Path.of("/srv/agent-workspace");

ToolContext tools = ToolContext.builder()
        .register(new TimeTool())
        .register(new ReadTool(ws))
        .register(new WriteTool(ws))
        .register(new EditTool(ws))
        .register(new DeleteTool(ws))
        .build();
```

所有路径先规范化再判断越界，越界抛 `TOOL_PATH_INVALID(4004)`；写入采用临时文件加原子替换，不会产生不完整的目标文件。

### 3.5 多轮与持久化

对同一 `conversationId` 的连续调用构成多轮对话，历史由 repository 拼装。`InMemoryConversationRepository` 仅在进程内有效，进程结束后数据丢失；需要持久化时请实现[第 7 节的 SPI](#spi)。

## 4. 行为约定与限制 {: #traps }

一次运行里，谁在什么时候动了你的数据：

<div class="lr-flow">
  <div class="lr-step">
    <span class="lr-n">1</span>
    <div class="lr-body"><b>load</b><span>读仓储，拿 active 历史；会话不存在就是空的，不会建行</span></div>
  </div>
  <div class="lr-step">
    <span class="lr-n">2</span>
    <div class="lr-body"><b>compress</b><span>仅在配了 <code>contextWindowTokens</code> 且超过阈值时发生，多花一次模型调用</span></div>
  </div>
  <div class="lr-step">
    <span class="lr-n">3</span>
    <div class="lr-body"><b>request</b><span>发 SSE 请求，正文增量逐段返回；断流按是否已交付决定重试</span></div>
  </div>
  <div class="lr-step">
    <span class="lr-n">4</span>
    <div class="lr-body"><b>deliver</b><span>仅 <code>streamRun</code> 把增量交给你；<code>run</code> 在内部自行消费</span></div>
  </div>
  <div class="lr-step">
    <span class="lr-n">5</span>
    <div class="lr-body"><b>tools</b><span>模型要求调工具时就地执行，结果回填，进入下一轮，直到 stop 或轮次用尽</span></div>
  </div>
  <div class="lr-step lr-step--commit">
    <span class="lr-n">6</span>
    <div class="lr-body"><b>commit</b><span>成功才 <code>append</code> 或 <code>compact</code>；失败、取消、压缩失败都不写</span></div>
  </div>
</div>

<p class="lr-caption">六个步骤中仅第 6 步写入调用方数据；前五步无论以何种方式失败，仓储都不会留下不完整的运行记录。以下依次为必须满足的保证、需要留意的限制，以及会导致数据丢失的情形。</p>

!!! success "成功才写仓储"

    一次运行的消息先在内存攒齐，成功结束才提交一次 `append` 或 `compact`。失败、取消、压缩失败都不写，仓储里不会出现半次运行。

!!! danger "`deltas()` 只能消费一次"

    第二次调用直接抛 `IllegalStateException`。增量只含 assistant 正文，不含 reasoning、工具调用和轮次事件。`content()` 是各轮正文的拼接，工具调用轮的前言也在里面。

!!! warning "未消费增量时后台仍继续执行"

    增量写入无界队列，后台守护线程不会因调用方未读取而停止，代价是数据驻留内存。若未迭代至结尾就调用 `content()`、`promptTokens()`、`completionTokens()`，将抛出 `IllegalStateException`：读取正文前必须将流消费至结束。

!!! warning "异常由迭代器抛出"

    错误发生在 `hasNext()` 或 `next()`，因此 try-catch 需覆盖整个迭代过程；仅包裹 `streamRun` 调用无法捕获。

!!! danger "已交付的增量不重试"

    正文一旦交给你就无法撤回，重发只会让你看到重复内容，所以交付后断流一律 `CLIENT_STREAM_INTERRUPTED(2004)` 并停止。`run` 从不交付增量，断流可以安全重试。可重试的只有网络错误、429 和 5xx，而且 `maxRetries` 默认是 0——要重试得自己打开。

!!! warning "工具报错会中断整次运行"

    工具未注册 `4001`、参数解析失败 `4002`、工具内部异常 `4003`，都会让 `run` 以异常结束，**不会**回填给模型让它自我纠正。如需由模型自行处理错误，应在工具实现中捕获异常并返回可读的错误说明。

!!! note "取消不中断执行线程"

    `cancel()` 只置标志并唤醒消费者，后台线程在下一个检查点退出——可能是这次请求返回时，也可能是两个工具调用之间。

!!! note "压缩会增加一次模型调用"

    仅在配置 `contextWindowTokens` 时启用。上下文超过 `window × threshold` 时，会先发起一次摘要请求（额外耗时并计费），摘要以 `【摘要】` 开头并替换 active 历史；旧消息仅逻辑停用，物理记录保留，存储只增不减。摘要请求拿不到 usage 时，整次运行以 `AGENT_COMPRESSION_FAILED(3005)` 结束。

!!! note "并发"

    `LumiRoseAgent` 不可变，可以全局共用一个实例。同一 `conversationId` 的并发运行不加锁，按 last-write-wins 处理，后写覆盖先写——需要串行就在自己那层加锁。`deltas()` 为单消费者模型，不得在多线程中迭代同一结果；工具实现需自行保证线程安全。

## 5. 错误码与处置 {: #errors }

所有失败均抛出 `LumiRoseException` 的子类，通过 `getErrorCode()` 判定错误类型。message 不属于契约，可能随时变更，**不应解析**。「框架重试」列表示 `maxRetries > 0` 时框架是否自动重发；其余情况需由业务层处理。

| 码 | 常量 | 常见原因 | 处理建议 | 框架重试 |
|---|---|---|---|---|
| <a id="e1001"></a>1001 | `CONFIG_INVALID` | 必填缺失、URL 无协议、阈值越界 | 启动期就该暴露，改配置 | 否 |
| <a id="e1002"></a>1002 | `PARAM_INVALID` | 输入内容为空、contextTokens 为负 | 检查调用方 | 否 |
| <a id="e2001"></a>2001 | `CLIENT_HTTP_ERROR` | 401 / 403 / 404 / 400 | 看 `httpStatus()`：key、baseUrl、model 名 | 仅 429、5xx |
| <a id="e2002"></a>2002 | `CLIENT_RESPONSE_INVALID` | SSE 结构不符、响应体为空 | 端点不兼容，换供应商或换模型 | 否 |
| <a id="e2003"></a>2003 | `CLIENT_IO_ERROR` | DNS、连接失败、读超时 | 网络问题，可重试 | 是 |
| <a id="e2004"></a>2004 | `CLIENT_STREAM_INTERRUPTED` | 已交付增量后断流 | 不要重试，让用户重发 | 否 |
| <a id="e3001"></a>3001 | `AGENT_TURN_LIMIT` | 轮次用尽 | 调大 `maxTurns`，或查工具是否死循环 | 否 |
| <a id="e3002"></a>3002 | `AGENT_OUTPUT_TRUNCATED` | `finish_reason=length` | 调大 `maxTokens`，或让模型分段输出 | 否 |
| <a id="e3003"></a>3003 | `AGENT_RESPONSE_INVALID` | 响应缺 choices/message、工具调用残缺 | 供应商兼容性问题 | 否 |
| <a id="e3004"></a>3004 | `AGENT_CANCELLED` | 调了 `cancel()`，或线程被中断 | 正常路径，不算故障 | 否 |
| <a id="e3005"></a>3005 | `AGENT_COMPRESSION_FAILED` | 摘要请求失败、摘要返回空 | 关掉压缩，或换一个更稳的模型 | 否 |
| <a id="e4001"></a>4001 | `TOOL_NOT_FOUND` | 模型调了没注册的工具 | 注册它，或在 description 里写清边界 | 否 |
| <a id="e4002"></a>4002 | `TOOL_ARGS_INVALID` | 参数不是合法 JSON、解析为 null | 检查参数类字段 | 否 |
| <a id="e4003"></a>4003 | `TOOL_EXECUTION_FAILED` | 工具抛了非 LumiRose 异常 | 看 `getCause()` | 否 |
| <a id="e4004"></a>4004 | `TOOL_PATH_INVALID` | 路径越出工作区 | 检查 workspace 根目录 | 否 |
| <a id="e4005"></a>4005 | `TOOL_FILE_NOT_FOUND` | 读/改的文件不存在 | 工具语义错，可回填给模型 | 否 |
| <a id="e4006"></a>4006 | `TOOL_FILE_EXISTS` | 写文件时目标已存在 | 同上 | 否 |
| <a id="e4007"></a>4007 | `TOOL_EDIT_NO_MATCH` | 编辑目标文本没找到 | 模型给的旧文本不准 | 否 |
| <a id="e4008"></a>4008 | `TOOL_EDIT_NOT_UNIQUE` | 编辑目标文本出现多次 | 让模型给更长上下文 | 否 |
| <a id="e5001"></a>5001 | `STORAGE_FAILED` | 仓储实现失败 | 你自己的实现，查库 | 否 |
| <a id="e9001"></a>9001 | `INTERNAL_ERROR` | 未预期异常 | 提 issue，带上码和栈 | 否 |

异常层次：`LumiRoseException` → `ConfigurationException` / `ClientException` / `AgentException` / `ToolException` / `StorageException`。`ClientException` 额外有 `httpStatus()` 和 `retriable()`，`ToolException` 有 `toolName()`，排障时比 message 更具参考价值。

## 6. 故障排查 {: #troubleshooting }

按以下顺序排查，可覆盖多数场景：

1. **看错误码**：捕获 `LumiRoseException` 后取 `getErrorCode().code()`，对照上一节。
2. **看 HTTP 状态**：异常为 `ClientException` 时取 `httpStatus()`；401、404、429 的处理方式完全不同。
3. **看日志**：框架日志包含 `conversationId=`、`turn=`、`code=`，仅记录错误码，不记录消息内容，不会将供应商响应或 API Key 写入日志。

??? question "返回 2001，但 API Key 与 baseUrl 已确认无误"

    查看 `httpStatus()`。401/403 属鉴权问题（密钥失效或额度用尽）；404 通常是 `baseUrl` 缺少路径，客户端只会在其后拼接 `/chat/completions`；400 多为 `model` 名称错误，或该模型不支持 tools。

??? question "工具已注册，模型调用仍返回 4001"

    模型可见的名称是 `Tool.name()`，既非类名也非变量名。另外，重复注册同名工具会在 `build()` 阶段以 1001 拒绝，重复注册不会覆盖先前的定义。

??? question "流式输出中途断开"

    若已向调用方交付过正文，抛出的一定是 `CLIENT_STREAM_INTERRUPTED(2004)`，框架不会重发，以免产生重复内容。应由业务层提示用户重新发起，或记录已输出长度后去重。

??? question "调用 content() 抛出 IllegalStateException"

    两种可能：`streamRun` 的结果未进行迭代；迭代中途 `break`，未执行到 `hasNext()` 返回 `false`。`content()` 仅在流读取完成后可读。

??? question "长对话响应变慢、成本上升"

    压缩默认关闭。配置 `contextWindowTokens` 后才会在超过 `window × 0.65` 时触发，但压缩本身会增加一次模型调用，短对话得不偿失。应先将窗口配置为模型的实际上限。

??? question "同一会话并发调用后消息缺失"

    框架对同一 `conversationId` 不做互斥，按 last-write-wins 处理。应在业务层按会话加锁，或为每个会话分配独立实例并串行调用。

??? question "工具参数解析失败并返回 4002"

    检查三项：字段是否为 `public`、是否标注 `@JsonProperty`、类型是否在支持列表内。`Map`、`Set`、`Optional` 与对象数组均不支持，schema 生成阶段即会失败。

## 7. SPI 契约 {: #spi }

### ConversationRepository

```java
Conversation load(long conversationId);
void append(long conversationId, List<Message> pending, int contextTokens);
void compact(long conversationId, Message summary, List<Message> pending, int contextTokens);
```

实现方需满足以下约束：

- `load` 只返回 active 消息、按消息 id 升序；会话不存在时返回 `Conversation.empty(id)`，**不能因为一次 load 就建行**。
- `append` 只插入 pending，不动已有消息；`pending` 为空直接返回，同样不能建行。
- `compact` 先把该会话所有 active 消息置为非 active，再插入 `summary` 与 `pending`，两者都是 active。旧记录物理保留，消息 id 不回退。
- `contextTokens` 不能为负。Agent 传的是本次请求的 `usage.totalTokens`；供应商没给 usage 时沿用上一次的值。
- 线程安全由实现负责。框架没有版本号字段，同一会话并发写就是 last-write-wins。
- 失败请抛 `StorageException(5001)`。抛裸 `RuntimeException` 会被包成 `INTERNAL_ERROR(9001)`，排障时丢掉真实原因。

### Tool

五个方法必须相互自洽；任一方法与其余方法不一致，模型看到的参数结构与实际解析结果就会不符：

- `name()` 与注册名、模型调用里的 `function.name` 三者一致。
- `description()` 供模型读取，应明确说明适用与不适用的场景。
- `parameters()` 返回默认值实例，`parametersClass()` 必须返回同一个类型。
- `execute()` 收到的是已反序列化的参数，返回的字符串原样作为工具消息回填给模型，返回 `null` 会被当成空串。
- `execute()` 里抛 `LumiRoseException` 会原样透传，保留你自己的错误码；抛其它异常一律包成 `4003`。

## 8. 版本与兼容性 {: #version }

- 语义化版本：1.x 内不删公开方法、不改方法签名；新增能力通过 Builder 加可选参数。
- 错误码是契约，只增不改、不复用废弃码；异常 message 和日志格式不是契约。
- 最低 JDK 17。用 JDK 21 编译接入方代码时，`maven.compiler.release` 设为 17 即可。

---

最后更新：2026-12-03　｜　版本 1.0.0　｜　JDK 17

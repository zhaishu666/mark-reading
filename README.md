# 马克阅读（Mark Reading）

个人阅读与书摘管理应用——记录书籍、摘抄书摘、查询与统计。

当前为 **v0.1.0 命令行版 + v0.2 进行中**：命令行交互（CLI）与 4 个 HTTP 接口并存，数据仍用文本文件保存；v0.2 在其上接入 Spring Boot 4、AI 摘要与语义检索。

## 快速开始

```bash
# 编译
mvn -B compile

# 运行测试（交付前必须全绿）
# 当前 152 条：150 条常驻执行 + 2 条集成测试（未设 SILICONFLOW_API_KEY 时自动跳过）
mvn -B test

# 直接运行（开发期）
mvn -B exec:java

# 打包后运行
mvn -B package
java -jar target/mark-reader-0.1.0.jar
```

启动后容器同时以 Tomcat（默认 8080）提供 `/api/*` 接口，终端进入 CLI 菜单。
未设置 `SILICONFLOW_API_KEY` / `DEEPSEEK_API_KEY` 也能启动：向量化或摘要不可用，其余功能正常。

程序启动后进入交互式菜单：

```
1. 添加书籍
2. 记录书摘
3. 按书查询书摘
4. 阅读统计
0. 退出
```
阅读统计的查询结果演示

```
========== 阅读统计 ==========
书籍总数：3 本
书摘总数：2 条
活跃天数：1 天
最近摘录：2026-09-29 14:03

各书明细（按书摘数从多到少）：
《三体》  书摘 1 条  覆盖 —  活跃 1 天  最近 2026-09-29 10:46
《乌合之众》  书摘 1 条  覆盖 1 页（总页数未知）  活跃 1 天  最近 2026-09-29 14:03
《乡土中国》  书摘 0 条  覆盖 —  活跃 0 天  最近 —
```

## 技术栈

- v0.1.0：Java 17 + Maven + JUnit 5 + TSV 文件持久化，**运行时零第三方依赖**
- v0.2（进行中）：Spring Boot 4.0.8 + Spring Web MVC 7.0.9（REST 接口）+ Spring AI 2.0.3（DeepSeek 摘要）+ 硅基流动 BGE-M3（`RestClient` 直连）
  - 已接入：容器装配（业务层零改动）、摘要超时降级 / 本地兜底 / 线程池关闭 / 8000 字符截断、语义检索（12 条评测）、4 个 REST 接口 + 全局异常映射（404 / 400）
  - 未完成：Redis 缓存、前端页面、多用户数据隔离、Web 层自动化测试、部署与压测
- 依赖边界：`model` / `repository` / `service` 里没有 Spring 代码；`web`、`config` 与 `ai` 适配器（`AiSummaryGenerator`、`SiliconFlowEmbeddingClient`）是仅有的框架耦合处，装配集中在 `config/AppConfig`（`CommandLineApp` 只引用 Spring AI 的异常类型做错误提示）

## 功能

已实现（v0.1.0）：

- [x] 添加书籍（书名 / 作者 / 总页数，带重复与合法性校验）
- [x] 记录书摘（正文 / 页码 / 标签，同书内容自动去重）
- [x] 按书查询书摘（支持书名关键字筛选，展示页码、标签、摘录时间）
- [x] 阅读统计（全局汇总 + 各书明细排行）

已实现（v0.2）：

- [x] 书摘智能摘要：把一本书的全部书摘交给模型，生成 3–5 句归纳（CLI 菜单第 5 项 / `POST /api/summaries`）
- [x] 超时降级：主调用限时 3 秒，超时或服务不可用自动回退到本地摘要，用户侧不被阻塞
- [x] 语义检索：问题描述 → BGE-M3 向量 → 与每本书一个向量算余弦，返回 Top-K（CLI 菜单第 6 项 / `GET /api/search`）
- [x] HTTP 接口（4 个）：书籍列表、某书书摘、书摘摘要、语义检索；`BookNotFound` → 404、`ValidationException` → 400
- [x] 语义检索评测：12 条（10 正 + 2 负），Top-5 10/10、Top-1 9/10（见下方「语义检索评测」）
- [x] 向量化服务不可用映射为 503（`EmbeddingUnavailableException` → 503 + 统一 `ErrorBody`）

规划中：

- [ ] Redis 缓存（Cache Aside）、前端页面
- [ ] 多用户数据隔离（索引为进程内全局共享，检索后按用户过滤）、鉴权
- [ ] Web 层自动化测试、部署与压测数字
- [ ] 删除与编辑书籍、删除书摘
- [ ] 书摘导出（Markdown / CSV）
- [ ] 关键词全文检索与标签筛选（语义检索已有，关键词路未做）
- [ ] 存储层新增 MySQL 实现（`Repository` 接口已预留，业务代码无需改动）

## HTTP 接口（v0.2 初版）

| 方法 | 路径 | 参数 | 返回 |
| --- | --- | --- | --- |
| GET | `/api/books` | — | 全部书籍（JSON 数组） |
| GET | `/api/books/{bookId}/excerpts` | 路径 `bookId` | 该书书摘列表；书不存在 → 404 |
| POST | `/api/summaries` | 请求体 `{"bookId": 1}` | `{"summary": "..."}` |
| GET | `/api/search` | `q`（必填）、`topK`（默认 5） | `[{"title":"...","score":0.61}]`，按相似度降序 |

异常映射在 `web/GlobalExceptionHandler`：`BookNotFoundException` → 404，`ValidationException` → 400；
`EmbeddingUnavailableException` → 503（向量化不可用：缺 key / 服务不可达 / 返回为空）。

## 环境要求

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| JDK | 17 及以上 | 本机已验证 JDK 25；源码按 Java 17 语法编写 |
| Maven | 3.9 及以上 | 解压到任意目录（如 `<你的 Maven 目录>`），并把其 `bin` 加入 PATH |
| JAVA_HOME | 指向 JDK 根目录 | 如 `<你的 JDK 目录>`，`mvn` 依赖它定位 JDK |


## 中文编码处理

程序**不靠猜环境来决定编码**。Windows 中文环境下 JDK 会把 `stdin.encoding` 报成 GBK，
但 IDE 运行窗口、Git Bash、管道重定向送来的往往是 UTF-8 字节，
一旦按 GBK 去解，中文就会变成「涓変綋」这种东西并被写进数据文件。

因此输入侧改为**看字节判定**，优先级如下：

| 顺序 | 条件 | 采用编码 |
| --- | --- | --- |
| 1 | 启动参数指定了 `-Dmark.reader.encoding=xxx` | 用户指定的编码，不做任何猜测 |
| 2 | 整行字节是合法 UTF-8 | UTF-8（IDE 运行窗口、Git Bash、管道重定向都属于这种情况） |
| 3 | 以上都不满足 | 控制台本地编码 `stdin.encoding`，取不到则用 JVM 默认 |

输出侧不做自动判定——自己的输出无法自我校验——优先用显式覆盖，否则跟随 `stdout.encoding`。

**结论：正常情况下不需要任何额外配置。** 只有环境确实特殊时才需要显式指定：

```bash
# 例如在 GBK 控制台里重定向 GBK 文本
java -Dmark.reader.encoding=GBK -jar target/mark-reader-0.1.0.jar

# 或者先切换代码页为 UTF-8 再启动
chcp 65001
```

> 数据文件本身始终以 UTF-8 写入，与终端编码无关。用编辑器打开 `data/*.tsv` 时请选择 UTF-8。

### 看到乱码时怎么判断

「涓変綋」是「三体」的 UTF-8 字节被当作 GBK 解读的结果，这类形态可以直接认出问题所在：

| 现象 | 含义 | 处理 |
| --- | --- | --- |
| 存进去的中文变成「涓変綋」这类怪字，但字形本身正常 | 输入解码用错了编码 | 升级到已修复版本；旧数据需要手工订正 |
| 中文中间夹着 `�`（Unicode 替换字符） | 该行字节被错误编码截断，通常伴随上一种情况 | 同上 |
| 打开 `data/*.tsv` 看到乱码，但程序里显示正常 | 编辑器没用 UTF-8 打开 | 把编辑器编码切成 UTF-8 |

## 目录结构

```
src/main/java/com/mark/reader/
├─ Main.java                    程序入口：启动容器、取出 CommandLineApp 并运行（同时启动 Tomcat）
├─ config/                      装配层（全项目与框架耦合的集中处，others 只在这里出现）
│  ├─ AppConfig.java            @EnableAutoConfiguration + @Import + 全部 @Bean（含 4 个控制器）
│  ├─ RestClientConfig.java     自定义 RestClient.Builder：connect 3s / read 10s
│  └─ EmbeddingConfig.java      向量化客户端；缺 key 时给 UnavailableEmbeddingClient（启动不抛异常）
├─ cli/                         交互层：菜单、输入输出
│  ├─ ConsoleIO.java            输入输出接口（便于测试替换）
│  ├─ ConsoleIOImpl.java        控制台实现，含输入编码自动判定
│  ├─ Utf8.java                 UTF-8 字节序列校验（编码判定的依据）
│  └─ CommandLineApp.java       菜单主循环与功能分发
├─ web/                         HTTP 接口层（v0.2 初版）
│  ├─ BookController.java       GET /api/books、GET /api/books/{bookId}/excerpts
│  ├─ SummaryController.java    POST /api/summaries
│  ├─ SearchController.java     GET /api/search?q=&topK=
│  └─ GlobalExceptionHandler.java  404 / 400 / 503 映射
├─ service/                     业务层：校验与业务规则
│  ├─ BookService.java
│  ├─ ExcerptService.java
│  ├─ StatisticsService.java
│  ├─ SummaryService.java       取书摘 → 拼文本 → 交给摘要生成器
│  └─ SemanticSearchService.java 懒建索引（每本书一个向量）→ 余弦相似度 → Top-K
├─ ai/                          适配层：摘要生成 + 向量化（不含业务规则）
│  ├─ SummaryGenerator.java     接口：String summarize(String)
│  ├─ AiSummaryGenerator.java   模型适配器，失败时抛 SummaryUnavailableException
│  ├─ LocalSummaryGenerator.java 本地兜底：截断原文，永不抛异常
│  ├─ FallbackSummaryGenerator.java 装饰器：限时调 primary，失败/超时降级
│  ├─ EmbeddingClient.java      接口：embed / embedBatch
│  └─ SiliconFlowEmbeddingClient.java  RestClient 直连硅基流动（BGE-M3，1024 维，16 条/批）
├─ repository/                  存储层
│  ├─ BookRepository.java       接口
│  ├─ ExcerptRepository.java    接口
│  └─ file/                     文本文件实现
│     ├─ FileBookRepository.java
│     ├─ FileExcerptRepository.java
│     └─ TextCodec.java         TSV 转义编解码
├─ model/                       实体与值对象
│  ├─ Book.java  Excerpt.java
│  └─ ReadingStats.java  OverallStats.java
└─ exception/                   业务异常
   ├─ ValidationException.java
   ├─ BookNotFoundException.java
   ├─ SummaryUnavailableException.java  标记「模型不可用，可以降级」
   └─ EmbeddingUnavailableException.java 标记「向量化不可用」

adr/                            架构决策记录（0001–0003 + README，进版本库）
docs/                           个人笔记与排查记录（被 .gitignore 排除，不进版本库）
```

## 架构约定

- **依赖方向单向**：`cli` → `service` → `repository` → 文件。上层只依赖下层的接口，不反向依赖。
- **存储可替换**：`repository` 先定义接口，`file` 包提供文件实现。将来迁移 MySQL 时新增一个实现类，只需改 `config/AppConfig` 里的一个 `@Bean`，业务代码零改动。
- **业务逻辑与界面解耦**：菜单类只做「画界面、读输入、调服务、打结果」，任何校验规则都写在服务层，因此图形界面可以随时替换。
- **时间可注入**：服务层通过构造参数接收 `java.time.Clock`，测试中使用固定时钟，断言不依赖真实系统时间。

## 模块架构图

```mermaid
flowchart TD
    CLI["cli 交互层<br/>菜单 · 输入输出 · 编码判定"]
    WEB["web 接口层<br/>4 个 REST 接口 · 404/400 映射"]
    SVC["service 业务层<br/>校验规则 · 统计口径 · 摘要/检索编排"]
    AI["ai 适配层<br/>摘要生成（DeepSeek）· 向量化（BGE-M3）"]
    REPO["repository 接口<br/>只定契约，不含实现"]
    FILE["file 实现（当前）<br/>TSV 文本持久化"]
    DB[("MySQL 实现（未做）<br/>新增类即可，业务零改动")]

    CLI --> SVC
    WEB --> SVC
    SVC --> REPO
    SVC --> AI
    REPO --> FILE
    REPO -.-> DB
```

## 为什么先做命令行版

v0.1.0 是在系统学习 Spring 之前完成的，因此选择了零第三方依赖的实现。事后看，这个约束带来三个好处：

1. **依赖关系是显式的**：没有容器，每个类的依赖都写在构造器上，谁依赖谁一眼可见。用 `@Autowired` 时反而容易「注入了一堆，说不清用了哪些」。
2. **存储边界先立住**：`repository` 先定接口再实现，现在换存储只需新增一个实现类、改 `AppConfig` 里的一个 `@Bean`。
3. **业务逻辑没有被框架绑架**：`service` 层不依赖任何 Web 或 ORM 类型；v0.2 接 `web` 包时已验证，Controller 只是「多一层调用」。

代价同样明确：v0.1 没有 Web 界面、没有并发处理、单机单用户。v0.2 已在上面补了 `web` 层与 4 个 REST 接口（`service` 零改动，只是多一层调用），但**缓存、前端页面、多用户隔离仍未做**——这是当前边界，不是设计缺陷。

**Web 层的接入时机**：原计划等 AI 摘要跑通后再整体接入；实际是在摘要治理与语义检索都落地之后才加的 `web` 包（`BookController` / `SummaryController` / `SearchController` + `GlobalExceptionHandler`），一次完成，不是两次半成品。

## 已知边界（v0.2 进行中）

这一节记录**主动不做的**和**已知做不好的**，全部来自实际运行，不是设想。

## 已验证的行为

| 项 | 验证方式 | 结果 |
| --- | --- | --- |
| HTTP 读超时 10 秒生效 | 临时改成 1 秒，调一次摘要 | 1 秒内抛超时，日志出现「摘要主调用超时」 |
| 外层降级 3 秒生效 | 同上 | 3 秒返回本地摘要 |
| 线程池关闭后拒绝新任务 | `summarize_afterShutdown_shouldReject` | 通过 |
| 截断 8000 字生效 | `summarize_long_text_is_truncated` | 通过 |


### 1. HTTP 层设超时

原来Spring AI 2.0.3的配置元数据里没有timeout属性,客户端用默认值,网络异常时线程会挂到TCP自身超时.
现在自定义RestClient.Builder Bean解决---自动配置用
restClientBuilderProvider.getIfAvailable(...)取值,容器里有就用我们的.
连接超时3秒,读超时10秒,见config/RestClientConfig

### 2. 客户端线程不由容器关闭(已修复)

Spring AI 内部会创建 Reactor Netty 客户端，`DeepSeekApi` 没有实现 `AutoCloseable`，容器关闭时不会释放它。
用 `mvn exec:java` 启动时，`main` 返回后 Maven 还要等这些线程退出，表现为「程序已经显示退出，却卡十几秒」。

开发期规避（参数已核实存在）：

```bash
mvn compile exec:java -Dexec.cleanupDaemonThreads=false
```

`FallbackSummaryGenerator` 加了 `@PreDestroy shutdown()`：先 `shutdown()` 温和等待 5 秒，超时再 shutdownNow()。
`mvn exec:java` 仍需 `-Dexec.cleanupDaemonThreads=false`，因为卡住的是 Spring AI 内部的 Netty 线程，不归我们管。

### 3. 降级是静默的（已修复）

原本降级发生时只有返回值带 `【本地摘要】` 前缀，**日志里没有任何记录**。

现: 三个降级分支各加一条 WARN：超时（带阈值毫秒数）、服务不可用（带 cause message）、被中断。

### 4. 没有外部缓存（Redis）

同一本书连续请求摘要会重复调用模型（重复计费）；语义检索的向量索引只在**进程内存**里懒构建，重启后重建。
计划按「书摘内容指纹」缓存摘要，并在书摘增删时失效（Cache Aside，尚未实现）。

### 5. 摘要评测集已有，尚未跑分（语义检索评测已跑分，见下节）

`src/test/resources/summary-eval.tsv` 共 10 条，覆盖叙事、论述、技术、情感、中英混排五种类型，每条标注 3–5 个“读过原文才知道”的关键词。
尚未实际运行，因为会消耗 API 额度。

### 6. 只支持单轮、非流式

一次调用一次响应，没有多轮上下文、没有流式输出。已接入的 `POST /api/summaries` 同样是一次返回全文。

### 7. 摘要输入受模型上下文长度限制(已修复)

`SummaryService.truncate` 在拼接后截断到 8000 字符，末尾追加截断说明。
截断位置会检查 `Character.isHighSurrogate`，避免把 emoji 劈成两半。
按 token 预算分块摘要再合并的方案留到 v0.3。

### 8. Web 层测试只有映射契约单测

`web` 包下只有 `GlobalExceptionHandlerTest`（断言异常类型 → 状态码 + `ErrorBody`）；4 个接口本身没有 MockMvc / 容器级测试，只做过手动 curl 验证。
另外没有「启动容器」的冒烟测试：曾出现 `EmbeddingConfig` 漏 `@Import` 时 150 条测试全部通过、启动才失败的情况。

### 9. Embedding 不可用已映射为 503（已修复）

原先 `EmbeddingUnavailableException` 未映射，缺 `SILICONFLOW_API_KEY` 调用 `/api/search` 落到默认 500。
现已精确映射为 503 + `{"code":503,"message":"..."}`（如「向量化未启用：缺少 SILICONFLOW_API_KEY」）。
不加 `@ExceptionHandler(Exception.class)` 兜底：那会吞掉 Spring 自带的 400（实测空 `q` 仍返回 400「查询描述不能为空」）。

### 10. 单用户、无鉴权

没有用户体系与登录，数据只有一份 `data/` 目录；语义检索索引全局共享，多用户场景需要按 userId 过滤（Top-K 相应放大）。


## 摘要质量评测

评测集：`src/test/resources/summary-eval.tsv`，10 条，tab 分隔，三列 `book / content / keywords`。

### 怎么跑

mvn compile exec:java -Dexec.cleanupDaemonThreads=false
菜单选摘要，逐条粘贴 content 列。

### 怎么打分

| 指标 | 算法 |
| --- | --- |
| 关键词命中率 | 摘要中出现的关键词数 / 该条关键词总数 |
| 可用性 | 人工 1–5 分：说人话、无编造、保留关键实体 |

关键词选取标准：**读过原文才知道的词**。“一个关于外星人的故事”这种营销号也能写的词不算。

### 当前结果

| 版本 | 命中率 | 平均可用性 | 备注 |
| --- | --- | --- | --- |
| v0.2 | 待跑 | 待跑 | 等 API 额度允许时补 |


## 语义检索评测

评测集：`src/test/resources/search-eval.tsv`，12 条（10 正样本 + 2 负样本），tab 分隔两列 `query / expectedTitle`。

### 怎么跑

```powershell
$env:SILICONFLOW_API_KEY = "pk-..."
mvn -B test -Dtest=SemanticSearchEvalTest
```

未设 `SILICONFLOW_API_KEY` 时该测试与 `EmbeddingSmokeTest` 自动跳过（`@EnabledIfEnvironmentVariable`）。

### 指标

| 指标 | 定义 |
| --- | --- |
| Top-5 命中率 | 期望书名出现在前 5 名 |
| Top-1 准确率 | 期望书名排第一 |
| 负样本 Top-1 | 书库里没有对应书时的最高分，用来判断能否设阈值 |

### 当前结果（2026-12-12）

| 指标 | 结果 |
| --- | --- |
| Top-5 命中率 | 10/10 = 100% |
| Top-1 准确率 | 9/10 = 90% |
| 正样本相似度范围 | 0.560 – 0.729 |
| 负样本 Top-1 | 0.446 / 0.451 |

### 已知失败案例

「外星文明要来了，有人提出黑暗森林理论」→ 期望《三体》，实际第 2，第一是《基地》0.560。
两本书的画像都涉及「文明存亡 + 预测」，纯向量检索无法用专有名词区分。

### 为什么没有设分数阈值

正样本最低 0.560、负样本最高 0.451，只差 0.109。设 0.5 会在换个查询时误杀。
所以只做 Top-K 排序，不设门槛。


## 数据文件

数据保存在工作目录下的 `data/` 中，**不纳入版本控制**（已在 `.gitignore` 中排除）。

`data/books.tsv`：

```
id	title	author	totalPages	currentPage	createdAt
1	活着	余华	191	0	2026-09-20T15:36:01.488678100
```

`data/excerpts.tsv`：

```
id	bookId	content	page	tags	createdAt
1	1	人是为活着本身而活着	12	文学\p人生	2026-09-20T15:36:01.503793700
```

字段以制表符分隔。字段内部的制表符、换行、回车、反斜杠、竖线由 `TextCodec` 转义：

| 原始字符 | 转义后 |
| --- | --- |
| `\` | `\\` |
| 制表符 | `\t` |
| 换行 | `\n` |
| 回车 | `\r` |
| `\|`（竖线） | `\p` |

竖线需要转义，是因为标签字段内部用竖线分隔多个标签。

## 统计口径

| 指标 | 口径 |
| --- | --- |
| 书摘数 | 该书摘录条数 |
| 覆盖篇幅 | 出现过书摘的**不同页码**数量；未标注页码的书摘不计入 |
| 覆盖率 | 覆盖页码数 ÷ 总页数；总页数未知（填 0）时不显示百分比 |
| 活跃天数 | 摘录创建日期去重后的天数 |
| 最近摘录 | 该书最新一条摘录的创建时间 |
| 全局汇总 | 书籍总数、书摘总数、全局活跃天数（跨书同日合并计一天） |

## 迭代记录

见 commit 历史。每个提交对应一次可独立回滚的改动，且提交时测试全部通过。

v0.2 的推进顺序（每一步都以「测试全绿 + 可手动验证」为完成标准）：

1. 引入 Spring Boot 容器接管装配 —— 验收：`service` / `repository` 的 `git diff` 为空，测试全绿（当前 152 条：150 执行 + 2 跳过）
2. 摘要降级骨架（`SummaryGenerator` + 本地实现 + 装饰器）—— 验收：5 条纯 JUnit 用例，改坏实现能精确变红
3. ChatModel 适配器 + `SummaryService` 拼装 —— 验收：错 key 走降级、真 key 出摘要
4. CLI 入口（菜单第 5 项）—— 验收：能从菜单触发并看到结果
5. 摘要治理补齐：两层超时（HTTP connect 3s / read 10s + 外层 3s `Future.get`）、降级 WARN 日志、线程池 `@PreDestroy` 关闭、8000 字符截断
6. 语义检索：`EmbeddingClient` + 硅基流动 BGE-M3（`RestClient` 直连）+ 余弦 Top-K + 12 条评测（Top-5 10/10、Top-1 9/10）
7. Web 化初版：4 个 REST 接口 + `GlobalExceptionHandler`（404 / 400）；`AppConfig` 逐一手工注册控制器
8. 异常映射补齐：`EmbeddingUnavailableException` → 503 + 统一 `ErrorBody`；缺 key 检索返回 503，空 `q` 仍返回 400

当前待办见上方「功能 → 规划中」与「已知边界」。

## Troubleshooting

### 一、中文乱码

- **现象**：向程序中添加「三体」却显示成「涓変綋」。
- **实测**：查看 JVM 的编码相关属性，发现 `stdin.encoding = GBK`。
- **原因**：`stdin.encoding` 描述的是「控制台声称的编码」，而不是实际送来的字节；程序把 UTF-8 字节按 GBK 解读，于是输出乱码。
- **解决方案**：不写死 UTF-8 或 GBK，而是改为「看字节」判断——按 RFC 3629 校验字节序列是否为合法 UTF-8，合法则按 UTF-8 解码，否则回退到控制台本地编码。

### 二、中文用户名

- **现象**：
  - 在 IDEA 中执行 Maven 编译，报 `Could not create local repository`；
  - IDEA 覆盖率报 `Failed to parse agent arguments`，路径显示成 `µÔÊï`；
  - 接入 JaCoCo 后，`-javaagent` 挂载阶段报 FATAL ERROR。
- **实测**：普通 Java 文件 I/O 以及 JVM 的 `-D` 参数传中文都**完全正常**。
- **原因**：中文路径本身不是问题——普通文件读写和 `-D` 参数都能正确处理中文；真正出问题的是 **native 层与第三方二进制组件的参数解析**。IDEA 覆盖率那次则是 JetBrains 读取参数文件时解码错误导致的 bug，属于工具自身的缺陷。
- **解决方案**：把对路径敏感的产物挪到纯 ASCII 路径下——Maven 本地仓库改到 `E:\maven-repo`（由 `~/.m2/settings.xml` 的 `<localRepository>` 指定），JaCoCo 覆盖率数据文件改到 `E:/jacoco-data`（由插件的 `<destFile>` 指定）。项目路径本身仍在中文目录下，未做迁移。

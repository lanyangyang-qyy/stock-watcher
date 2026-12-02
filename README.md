<div align="center">

# 📈 stock-watcher

**A股智能盯盘 · 三阶段量化选股 · 自学习评分机器人**

基于 Spring Boot 3 + `@Scheduled`，数据源全部为公开接口，无需任何账号与密钥。

![Java](https://img.shields.io/badge/Java-17-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.5-6DB33F?logo=springboot&logoColor=white)
![Build Tool](https://img.shields.io/badge/Maven-C71A36?logo=apachemaven&logoColor=white)
[![CI](https://github.com/lanyangyang-qyy/stock-watcher/actions/workflows/ci.yml/badge.svg)](https://github.com/lanyangyang-qyy/stock-watcher/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)


</div>

---

## ✨ 功能特性

- **盘中快报**：交易时段每 5 分钟推送四大指数 + 自选个股行情，跌破关键位自动预警
- **收盘复盘**：每日 15:05 输出全天定调与次日观察点
- **三阶段智能选股**：每日 15:20 自动运行
  - ① 量价初筛：东财接口拉取深证主板**全量**（约 1600+ 只），价格/涨跌幅/换手/量比/主力资金过滤
  - ② 板块共振：个股所属行业板块须「板块上涨」或「板块主力净流入为正」
  - ③ 技术确认：腾讯 K 线计算 **KDJ(9,3,3)** 与 **MA5/10/20**，`KDJ多头 + 站上MA5` 方为 ✅
- **多因子评分 + 在线自学习**：四因子加权评分，每日用昨日预测 vs 实际涨跌**自动修正因子权重**
- **消息推送**：企业微信 / 飞书群机器人，全部报告自动送达
- **MySQL 持久化**：观察池与行情历史存 MySQL（自动建库建表），换浏览器/设备不丢
- **手动触发**：REST 接口随时运行选股

## 🏗️ 选股流水线

```
选股市场全量 (sz=深证主板 / sh=上证主板 / all=全市场A股, 配置切换)
        │
        ▼
┌──────────────────────────┐
│ ① 量价初筛                │  价格 3~30元 / 涨跌 −3%~+7% / 换手 1%~15%
│    (东财接口, 净流入降序)   │  量比 ≥0.8 / 主力净流入>100万 / 剔除ST
└──────────────────────────┘
        │ 约 40~80 只
        ▼
┌──────────────────────────┐
│ ② 板块共振                │  所属行业板块须满足：
│    (东财行业板块接口)       │  板块涨跌幅 ≥ 0% 或 板块主力净流入 > 0
└──────────────────────────┘
        │
        ▼
┌──────────────────────────┐
│ ③ 技术信号确认            │  KDJ(9,3,3) 多头(K>D) 且 收盘站上MA5
│    (腾讯K线, 前复权60日)   │  通过者排名置前 + 评分加成 5 分
└──────────────────────────┘
        │
        ▼
   多因子评分 (fund 0.40 / trend 0.25 / volume 0.15 / market 0.20)
        │
        ▼
   飞书推送：板块资金TOP参考 + 个股全量名单(✅/❌标注) + 模型自学习状态
```

## 🧠 自学习评分模型

> **定位说明**：这是可解释的多因子评分 + 在线权重自适应，刻意**不是**神经网络——
> 小样本场景下深度学习只会过拟合出幻觉，而本方案每天自我修正、全程可追溯。

| 因子 | 默认权重 | 评分逻辑 |
|---|---|---|
| `fund` 资金面 | 0.40 | 主力净流入 +2000万=100 分，0 元=50 分，流出递减 |
| `trend` 走势面 | 0.25 | 温和上涨 0~5% 最优；≥7% 扣分（追高）；≤−3% 重扣（接飞刀） |
| `volume` 量能面 | 0.15 | 量比 1.0~2.5 + 换手 2~10% 为健康区间 |
| `market` 大盘面 | 0.20 | 沪指 ≥3600 基准 85 分；跌停 ≥30 只再扣 25 |

**每日学习循环**：收盘把评分样本写入 MySQL `learn_sample` 表 → 次日回看昨日样本的实际涨跌（结果回写同表）→ 按「命中样本与未命中样本的因子均分差」修正权重（学习率 0.05，钳制 0.10~0.60）→ 权重持久化 `data/model_state.json`。命中率与当前权重随每份报告推送，全程透明。

评级：**A ≥80 可小仓试探｜B ≥65 观察｜C ≥50 一般｜D <50 回避**

### 🐳 Docker 部署（推荐生产/长期挂机）

```bash
# 方式一：docker compose（推荐，自动持久化+健康检查+日志轮转）
docker compose up -d

# 方式二：纯 docker
docker build -t stock-watcher:latest .
docker run -d --name stock-watcher \
  -p 8806:8806 \
  -e TZ=Asia/Shanghai \
  -v ./data:/app/data \
  --restart unless-stopped \
  stock-watcher:latest

# 查看日志 / 健康状态
docker logs -f stock-watcher
docker inspect --format='{{.State.Health.Status}}' stock-watcher
```

镜像特性：多阶段构建（最终镜像仅含 JRE 运行层）、非 root 运行、`Asia/Shanghai` 时区锁定（cron 依赖）、`/app/data` 卷持久化自学习模型、内置 actuator 健康检查、compose 编排含日志轮转（20m×3）与资源上限（1核/768M）。

> ⚠️ 注意：容器内对东财接口的请求建议保持日频节奏，频繁全量选股可能触发数据源限流。

## 🚀 快速开始

```bash
git clone https://github.com/lanyangyang-qyy/stock-watcher.git
cd stock-watcher
mvn spring-boot:run        # 需要 JDK 17+
```

| 入口 | 地址 |
|---|---|
| 手动选股 | `GET http://localhost:8806/api/screener/run` |
| 实时行情 API | `GET http://localhost:8806/api/quotes` |
| 选股+评分 API | `GET http://localhost:8806/api/analysis` |
| **Web 展示端** | `http://localhost:5173`（前端 dev server） |

## 🖥️ Web 前端（Vue3 + Vant4，独立构建）

`frontend/` 是独立的 npm 工程，与后端 Maven 构建**完全分离**：

```bash
cd frontend
npm install      # 首次安装依赖
npm run dev      # 开发模式：http://localhost:5173 （/api 自动代理到后端 8806）
npm run build    # 独立构建：产物在 frontend/dist，可部署到 nginx 任意静态托管
```

三个页面：**行情**（指数+观察池实时报价，红涨绿跌）、**选股**（一键触发三阶段筛选，评分/信号/板块一目了然）、**关于**。

```
frontend/
├── vite.config.js            # /api 代理 → localhost:8806
└── src/
    ├── App.vue               # Tabbar 三页切换
    ├── api.js                # 后端 API 封装
    └── views/
        ├── QuotesView.vue    # 行情页
        ├── ScreenerView.vue  # 选股页（评分/信号/板块）
        └── AboutView.vue     # 关于页
```

后端对应接口：`/api/quotes`（实时行情）、`/api/analysis`（选股+评分，已开 CORS）。

## 📦 打包成应用

### iPhone / 安卓手机（PWA，免签名免账号）

手机与电脑同一 WiFi，浏览器访问 `http://电脑IP:5173`：

- **iPhone Safari**：分享 → 添加到主屏幕 → 得到全屏 App（图标/启动屏齐全）
- **Android Chrome**：菜单 → 添加到主屏幕 / 安装应用

已内置 PWA（`vite-plugin-pwa`）：Service Worker 离线缓存、自动更新、自定义 K 线图标。

### Windows 桌面（Electron → exe 安装包）

```bash
cd frontend
npm install        # 首次需下载 electron（约200MB，耐心等待）
npm run electron:dev    # 开发预览：弹出桌面窗口
npm run electron:build  # 打包：生成 dist_electron/*.exe 安装包
```

Electron 壳默认连接本机后端 `http://localhost:8806`（见 `electron/preload.cjs`），后端部署到云服务器后改成服务器地址即可。

> ⚠️ 注意：App 只是壳，后端必须在线才能出数据。局域网模式要求电脑开机；想随时随地访问请把后端部署到云服务器（`docker-compose.yml` 一键）。

### iOS 真原生 .ipa？

需要 Mac + Xcode + 苹果开发者账号（$99/年）。没有 Mac 的替代方案就是上述 PWA，体验接近原生。
| 盘中快报 | 自动（交易时段每 5 分钟） |
| 智能选股 | 自动（交易日 15:20） |

### 📨 消息推送配置

支持**企业微信**与**飞书**两种群机器人，可同时启用。为避免敏感信息进入仓库，webhook 一律通过**环境变量**注入：

```bash
# Windows (PowerShell)
$env:WATCH_WEBHOOK = "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxx"   # 企业微信
$env:WATCH_FEISHU_WEBHOOK = "https://open.feishu.cn/open-apis/bot/v2/hook/xxx"    # 飞书
mvn spring-boot:run

# Linux / Docker
export WATCH_WEBHOOK="https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=xxx"
export WATCH_FEISHU_WEBHOOK="https://open.feishu.cn/open-apis/bot/v2/hook/xxx"
docker compose up -d   # compose 会自动透传这两个变量
```

| 渠道 | 配置变量 | 获取方式 | 消息格式 |
|---|---|---|---|
| 企业微信 | `WATCH_WEBHOOK` | 群右键 → 添加群机器人 → 复制 Key | markdown |
| 飞书 | `WATCH_FEISHU_WEBHOOK` | 群设置 → 群机器人 → 自定义机器人（安全设置选「自定义关键词」，填 `盯盘`） | text |

两个变量都留空 = 仅控制台输出。

## ⚙️ 配置速查

**所有配置均支持环境变量覆盖**（`${ENV:默认值}` 模式，不设环境变量即用默认值），命名规则 `WATCH_` 前缀 + 大写下划线：

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `WATCH_CODES` | 四大指数+观察池 | 监控标的，逗号分隔腾讯代码 |
| `WATCH_INDEX_ALERT_PRICE` | 3600 | 沪指预警位 |
| `WATCH_PCT_ALERT` | 3.0 | 指数涨跌幅预警阈值(%) |
| `WATCH_LIMIT_UP_ALERT` / `WATCH_LIMIT_DOWN_ALERT` | 80 / 30 | 涨停回暖 / 跌停恐慌阈值 |
| `WATCH_WEBHOOK` | 空 | 企业微信机器人 |
| `WATCH_FEISHU_WEBHOOK` | 空 | 飞书机器人 |
| `DB_URL` | `jdbc:mysql://localhost:3306/stock_watcher?...` | MySQL 连接（自动建库） |
| `DB_USERNAME` / `DB_PASSWORD` | root / 123456 | MySQL 账号密码 |
| `WATCH_CRON_INTRADAY` | `0 0/5 * * * MON-FRI` | 盘中快报 |
| `WATCH_CRON_CLOSE` | `0 5 15 * * MON-FRI` | 收盘复盘 |
| `WATCH_CRON_SCREENER` | `0 20 15 * * MON-FRI` | 智能选股 |
| `WATCH_SCREENER_MARKET` | sz | 选股市场：sz / sh / all |
| `WATCH_SCREENER_MIN_PRICE` / `MAX_PRICE` | 3.0 / 30.0 | 价格区间(元) |
| `WATCH_SCREENER_PCT_MIN` / `PCT_MAX` | -3.0 / 7.0 | 当日涨跌幅区间(%) |
| `WATCH_SCREENER_MIN_MAIN_FLOW` | 1000000 | 主力净流入下限(元) |
| `WATCH_SCREENER_MIN_TURNOVER` / `MAX_TURNOVER` | 1.0 / 15.0 | 换手率区间(%) |
| `WATCH_SCREENER_MIN_VOLUME_RATIO` | 0.8 | 量比下限 |
| `WATCH_SCREENER_SECTOR_PCT_MIN` | 0.0 | 板块共振涨幅下限(%) |
| `SERVER_PORT` | 8806 | 服务端口 |
| `LOG_LEVEL` | info | 日志级别 |

优先级：**环境变量 > application-local.yml > application.yml 默认值**。敏感信息（webhook）推荐放 `application-local.yml`（已 gitignore），Docker 场景用 `-e` 或 compose `environment:` 注入。

<details>
<summary>application.yml 原文示例（全部为 ${ENV:默认值} 模式，点击展开）</summary>

```yaml
watch:
  codes: "${WATCH_CODES:sh000001,sz399001,sz399006,sh000688}"
  index-alert-price: ${WATCH_INDEX_ALERT_PRICE:3600}
  pct-alert: ${WATCH_PCT_ALERT:3.0}
  webhook: "${WATCH_WEBHOOK:}"
  feishu-webhook: "${WATCH_FEISHU_WEBHOOK:}"
  cron-intraday: "${WATCH_CRON_INTRADAY:0 0/5 * * * MON-FRI}"
  cron-close: "${WATCH_CRON_CLOSE:0 5 15 * * MON-FRI}"
  cron-screener: "${WATCH_CRON_SCREENER:0 20 15 * * MON-FRI}"
  screener-market: "${WATCH_SCREENER_MARKET:sz}"
  screener-min-price: ${WATCH_SCREENER_MIN_PRICE:3.0}
  # ... 全部配置同模式，见仓库文件
```
</details>

## 📁 工程结构

```
com.stock.watcher
├── StockWatcherApplication          # 启动类 @EnableScheduling
├── config/WatchProperties           # 全部配置绑定
├── model/                           # Quote / ScreenerStock / StockScore
├── service/
│   ├── TencentMarketService         # 腾讯实时行情 (GBK)
│   ├── EastmoneyScreenerService     # 东财选股：全量翻页 + 板块共振
│   ├── TechnicalSignalService       # KDJ/均线二阶段确认 (ifzq K线)
│   ├── ScoreEngineService           # 四因子评分引擎
│   ├── ModelLearningService         # 在线自学习 (history.csv + 权重自适应)
│   └── NotifyService                # 飞书/企业微信/控制台推送
├── scheduler/
│   ├── MarketWatchScheduler         # 盘中快报 + 收盘复盘
│   └── DailyScreenerScheduler       # 智能选股主流程
├── controller/
│   ├── ScreenerController    # GET /api/screener/run
│   └── MarketController      # GET /api/quotes + /api/analysis（前端数据源）
├── config/WebCorsConfig      # CORS（前端跨域）
└── ../frontend               # Vue3+Vant4 展示端（独立 npm 构建）
```

## ❓ 常见问题

<details>
<summary><b>选股结果为 0？</b></summary>

三个常见原因：① 东财接口对高频请求限流（单机每天建议 ≤ 数十次完整选股，报告日频足够）；② 请求被服务器断连（代码已带浏览器 UA + Referer，仍失败时稍后重试）；③ 收盘后板块/行情数据刷新延迟。
</details>

<details>
<summary><b>编译失败？</b></summary>

确认 JDK ≥ 17 且 Maven 使用同一 JDK：`JAVA_HOME=<jdk17路径> mvn compile`
</details>

<details>
<summary><b>想换上证主板或全市场？</b></summary>

改 `application.yml` 的 `watch.screener-market` 即可，无需动代码：
- `sz` = 深证主板（默认）
- `sh` = 上证主板
- `all` = 全市场A股（沪深主板 + 创业板 + 科创板）

腾讯代码前缀（sh/sz）程序会按 6 开头自动适配，K线/行情接口无需额外修改。
</details>

<details>
<summary><b>数据库相关（MySQL）</b></summary>

应用启动时**自动创建** `stock_watcher` 库与 `watch_pool` / `quote_history` 表（幂等脚本），无需手动初始化。

- 连接失败时应用**照常运行**（观察池回落到本地缓存），仅持久化接口报错
- 账号密码通过 `DB_USERNAME` / `DB_PASSWORD` 环境变量覆盖
- Docker 部署时可在 `docker-compose.yml` 中加一个 `mysql:8` 服务（示例已注释在内）

```sql
-- 核心表结构（自动生成）
watch_pool     观察池：code(唯一) / name / created_at
quote_history  行情快照：code / price / change_pct / score / snap_date
```
</details>

<details>
<summary><b>想重置学习模型？</b></summary>

删除 `data/model_state.json`（权重文件），并执行 `TRUNCATE TABLE learn_sample` 清空样本表，重启后回到默认权重。
</details>

## 🗺️ Roadmap

- [x] 多市场支持（`screener-market`: sz / sh / all 一键切换）
- [ ] 评分样本回测报告（胜率曲线）
- [ ] 概念板块（`m:90+t:3`）共振支持
- [ ] Web 控制台（历史报告与调参界面）

## ⚠️ 免责声明

本项目仅基于公开数据进行**客观条件计算与推送**，输出内容（评分/信号/名单）均为规则化数据结果，**不构成任何投资建议**。历史信号不代表未来表现，市场有风险，决策需独立判断。

## License

[MIT](LICENSE)

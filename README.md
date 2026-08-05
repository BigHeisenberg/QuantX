<div align="center">

# QuantX — A 股多因子量化交易系统

![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2-6DB33F?logo=springboot&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?logo=mysql&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-green)

**从数据采集到实盘交易的全链路量化平台** — 覆盖因子工程、多策略回测、风控合规、跨市场接入、智能投顾的完整解决方案。

[快速开始](#快速开始) · [架构设计](#系统架构) · [功能特性](#功能特性) · [数据规范](#数据规范) · [API 文档](#api-文档) · [部署指南](#部署指南)

</div>

---

## 目录

- [项目简介](#项目简介)
- [系统架构](#系统架构)
- [功能特性](#功能特性)
- [技术栈](#技术栈)
- [模块说明](#模块说明)
- [数据规范](#数据规范)
- [快速开始](#快速开始)
- [部署指南](#部署指南)
- [测试用例](#测试用例)
- [API 文档](#api-文档)
- [策略配置](#策略配置)
- [风控体系](#风控体系)
- [开发计划](#开发计划)
- [贡献指南](#贡献指南)
- [许可证](#许可证)

---

## 项目简介

QuantX 是一套面向 A 股市场的全链路量化交易系统，采用 Java 17 + Spring Boot 3 构建，提供从**数据采集 → 因子计算 → 策略回测 → 风控合规 → 实盘交易**的完整闭环。

### 核心定位

- **多因子选股**：18 个经典技术因子 + XGBoost ML 因子 + 新闻情感因子
- **科学回测**：事件驱动引擎 + C++ JNI 加速 + Walk-Forward 过拟合检验
- **实盘对接**：miniQMT / 掘金量化 / 模拟盘三通道，一键切换
- **企业级能力**：多账户管理 / 监管报送 / 智能投顾 / 跨市场接入

### 适用场景

| 用户 | 用途 |
|---|---|
| 量化研究员 | 因子挖掘、策略回测、过拟合检验 |
| 个人投资者 | 多因子选股、智能投顾、模拟盘验证 |
| 机构交易员 | 多账户管理、合规审计、跨市场套利 |

---

## 系统架构

```
┌─────────────────────────────────────────────────────────────────────┐
│                        quant-server (REST API)                       │
│  数据 / 回测 / 风控 / 实盘 / 因子 / 账户 / 监管 / 移动 / 投顾       │
├─────────────────────────────────────────────────────────────────────┤
│                          Service Layer                               │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐  │
│  │ 数据采集 │ │ 因子工程 │ │ 策略引擎 │ │ 风控引擎 │ │ 组合优化 │  │
│  └────┬─────┘ └────┬─────┘ └────┬─────┘ └────┬─────┘ └────┬─────┘  │
├───────┼────────────┼────────────┼────────────┼────────────┼─────────┤
│       │            │   Domain / DAO Layer            │         │
│  ┌────┴─────┐ ┌────┴─────┐ ┌────┴─────┐ ┌────┴─────┐ ┌────┴─────┐│
│  │ Tushare  │ │  TA-Lib  │ │ 策略配置 │ │ 订单持仓 │ │ 因子注册表││
│  │ 行情接入 │ │ 指标计算 │ │ 信号生成 │ │ 账户管理 │ │ 健康评估 ││
│  └──────────┘ └──────────┘ └──────────┘ └──────────┘ └──────────┘│
├─────────────────────────────────────────────────────────────────────┤
│                          Data Layer                                  │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐ ┌──────────┐               │
│  │  MySQL   │ │  Redis   │ │ 文件系统 │ │ Python桥 │               │
│  │ 行情/因子│ │ 实时缓存 │ │ 报告/日志│ │ ML/NLP   │               │
│  └──────────┘ └──────────┘ └──────────┘ └──────────┘               │
└─────────────────────────────────────────────────────────────────────┘
```

### 数据流

```
Tushare / AKShare
      │
      ▼
┌─────────────┐    ┌─────────────┐    ┌─────────────┐    ┌─────────────┐
│  原始行情    │ →  │  因子计算    │ →  │  策略打分    │ →  │  信号生成    │
│  t_daily_bar│    │  t_factor   │    │  FactorRow  │    │  t_signal   │
└─────────────┘    └─────────────┘    └─────────────┘    └─────────────┘
                                                               │
                         ┌─────────────────────────────────────┤
                         ▼                                     ▼
                   ┌───────────┐                         ┌───────────┐
                   │  回测引擎  │                         │  实盘下单  │
                   │ Backtest  │                         │ QMT / JM  │
                   └───────────┘                         └───────────┘
```

---

## 功能特性

### 1. 数据采集与治理

| 能力 | 说明 |
|---|---|
| 行情接入 | Tushare Pro 日线 / 复权因子 / 指数成分股，自动限流 |
| 跨市场 | 港股 / 美股标的，汇率转换与对冲 |
| 实时行情 | Level-2 Tick 盘口特征（VWAP / OFI / 买卖压力）|
| 舆情分析 | 新闻情感打分（BERT + 关键词双通道）|

### 2. 因子工程

| 类别 | 因子 |
|---|---|
| 趋势 | MA5/10/20/60/120/250、EMA12/50、MACD |
| 动量 | RSI6/12/24、ROC12、CCI20、W%R14 |
| 波动 | BOLL(20,2)、ATR14、KDJ(9,3,3) |
| 量价 | 量比、OBV、MFI14 |
| 另类 | XGBoost ML 合成、新闻情感、盘口微观结构 |

- **中性化**：行业去均值 + 市值回归残差（Barra 风格）
- **评估**：IC / IR / t 统计量 / IC 半衰期 / 因子健康评分
- **去重**：高相关组内只保留 IC 更高的因子

### 3. 策略与回测

| 能力 | 说明 |
|---|---|
| 打分制 | 6 类因子加权，阈值触发买卖 |
| 事件驱动 | Bar → Signal → Order → Fill 完整链路 |
| 过拟合检验 | Walk-Forward 滚动窗口 + 蒙特卡洛 + 参数稳健性 |
| 加速 | C++ JNI 核心循环（5-10x 加速）+ Java 自动回退 |
| 报告 | HTML 交互式报告（Chart.js）+ Dashboard |

### 4. 风控合规

| 能力 | 说明 |
|---|---|
| 熔断器 | 回撤 / 单日亏损 / 波动率熔断 |
| 异常检测 | 价格跳空 / 成交量突变 / 尾盘异常 |
| 仓位限制 | 单股 / 行业 / 总仓位 |
| 合规审计 | 内幕交易 / 操纵市场 / 超限检测 |
| 监管报送 | 日/周/月/季/年报 |

### 5. 交易执行

| 通道 | 说明 |
|---|---|
| miniQMT | 券商实盘（Python 子进程桥接）|
| 掘金量化 | MyMiner / 掘金 SDK |
| 模拟盘 | 内存撮合，含佣金 / 印花税 / 滑点 |

### 6. 业务扩展

| 能力 | 说明 |
|---|---|
| 多账户 | 账户 CRUD / 资金分配 / 隔离 / 汇总 |
| 策略商店 | 版本管理 / 回测对比 / 部署上线 |
| 智能投顾 | 风险测评 / 资产配置 / 再平衡 / 定投 |
| 移动端 | APP 推送 / 实时告警 / 静默 |
| 因子数据库 | 注册表 / IC 衰减 / 健康评分 / 推荐 |

---

## 技术栈

| 层 | 技术 |
|---|---|
| 语言 | Java 17、Python 3.10+、C++ 17 |
| 框架 | Spring Boot 3.2、MyBatis-Plus 3.5 |
| 数据库 | MySQL 8.0（InnoDB、utf8mb4）|
| 指标 | TA-Lib 0.4.0（MACD / RSI / BOLL / KDJ / ATR）|
| HTTP | OkHttp 4.12 + Retrofit 2.11 |
| 可视化 | Chart.js 4.5 |
| 机器学习 | XGBoost、BERT（transformers）|
| 构建 | Maven 多模块 |

---

## 模块说明

```
quant-parent/                    # 父 pom（依赖管理）
├── quant-common/                # 公共：事件总线、枚举、工具、券商接口
├── quant-domain/                # 领域模型（Stock / DailyBar / Signal / Order / Nav）
├── quant-dao/                   # MyBatis-Plus Mapper + XML
├── quant-data/                  # 数据采集：Tushare、实时行情、跨市场
├── quant-factor/                # 因子：TA-Lib 封装、ML 因子、情感因子、注册表
├── quant-strategy/              # 策略：多因子打分、信号、智能投顾、策略商店
├── quant-portfolio/             # 组合：账户、持仓、多账户管理
├── quant-risk/                  # 风控：止损、熔断、异常检测、实时风控
├── quant-backtest/              # 回测：事件引擎、C++ 加速、Walk-Forward
├── quant-report/                # 报告：指标、HTML 报告、Dashboard、风险模型
└── quant-server/                # 启动入口：REST API + 定时任务
```

---

## 数据规范

### 1. 数据源

| 来源 | 用途 | 接口 |
|---|---|---|
| Tushare Pro | A 股日线 / 复权因子 / 成分股 | `daily` / `daily_basic` / `index_weight` |
| AKShare | 备用行情源 | — |
| miniQMT | 实盘行情 + 交易 | Python xtquant |
| 掘金 SDK | 实盘行情 + 交易 | Python gm |

### 2. 数据字段

#### 行情数据（t_daily_bar）

| 字段 | 类型 | 说明 |
|---|---|---|
| symbol | VARCHAR(20) | 股票代码（600519）|
| trade_date | DATE | 交易日 |
| open / high / low / close | DECIMAL(12,4) | OHLC（后复权）|
| volume | BIGIT | 成交量（股）|
| amount | DECIMAL(18,2) | 成交额（元）|
| pct_chg | DECIMAL(8,4) | 涨跌幅 |
| adj_factor | DECIMAL(12,6) | 复权因子 |

#### 因子数据（t_factor，宽表）

| 字段 | 类型 | 说明 |
|---|---|---|
| symbol | VARCHAR(20) | 股票代码 |
| trade_date | DATE | 交易日 |
| factor_name | VARCHAR(50) | 因子名（rsi6 / macdDiff / ...）|
| factor_value | DECIMAL(18,6) | 因子值 |

#### 信号数据（t_signal）

| 字段 | 类型 | 说明 |
|---|---|---|
| symbol | VARCHAR(20) | 股票代码 |
| trade_date | DATE | 交易日 |
| signal_type | TINYINT | 1=买 / -1=卖 / 0=持有 |
| score | DECIMAL(8,4) | 综合打分 |
| reason | VARCHAR(500) | 信号原因 |

### 3. 数据周期

| 周期 | 用途 |
|---|---|
| 日频（daily）| 信号生成、因子计算、回测 |
| 周频（weekly）| 趋势确认、过滤 |
| Tick（Level-2）| 盘口特征、实盘入场优化 |

### 4. 复权处理

- **后复权**（默认）：`adj_price = raw_price × (adj_factor / latest_adj_factor)`
- **前复权**：`adj_price = raw_price × (adj_factor / first_adj_factor)`
- **不复权**：原始价格

---

## 快速开始

### 环境要求

- JDK 17+
- Maven 3.8+
- MySQL 8.0+
- Python 3.10+（可选，用于 ML / NLP / 实盘桥接）

### 1. 克隆项目

```bash
git clone https://github.com/your-org/quantx.git
cd quantx
```

### 2. 初始化数据库

```bash
mysql -uroot -p < sql/schema.sql
```

### 3. 安装 TA-Lib jar

TA-Lib 未发布到 Maven Central，需手动安装：

```bash
# 下载 ta-lib-0.4.0.jar 后执行
mvn install:install-file -Dfile=ta-lib-0.4.0.jar \
  -DgroupId=com.tictactec -DartifactId=ta-lib -Dversion=0.4.0 -Dpackaging=jar
```

### 4. 配置

编辑 `quant-server/src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/quant?serverTimezone=Asia/Shanghai
    username: root
    password: your_password

tushare:
  token: your_tushare_token    # https://tushare.pro 注册获取
```

### 5. 构建与启动

```bash
mvn clean package -DskipTests
java -jar quant-server/target/quant-server.jar
```

### 6. 验证

```bash
curl http://localhost:8080/api/data/ping
# 返回：quant-data alive 2026-08-05
```

### 7. 首次使用工作流

```bash
# 1. 同步股票基础信息
curl -X POST http://localhost:8080/api/data/sync-stock-basic

# 2. 拉取沪深 300 日线（2020-2024）
curl -X POST "http://localhost:8080/api/data/batch?indexCode=hs300&start=2020-01-01&end=2024-12-31"

# 3. 同步复权因子
curl -X POST "http://localhost:8080/api/data/sync-adj?symbol=600519"

# 4. 跑因子 + 信号
curl -X POST "http://localhost:8080/api/data/factor-signal?indexCode=hs300"

# 5. 回测
curl -X POST "http://localhost:8080/api/backtest?start=2020-01-01&end=2024-12-31&universe=hs300"

# 6. 生成 HTML 报告
curl -X POST "http://localhost:8080/api/backtest/report?start=2020-01-01&end=2024-12-31&universe=hs300"
```

---

## 部署指南

### 开发环境

```bash
# 启动 MySQL
docker run -d --name quant-mysql -e MYSQL_ROOT_PASSWORD=root -p 3306:3306 mysql:8.0

# 初始化
mysql -h127.0.0.1 -uroot -proot < sql/schema.sql

# 启动应用
mvn spring-boot:run -pl quant-server
```

### 生产环境

```bash
# 1. 构建
mvn clean package -DskipTests

# 2. 启动（指定库路径）
java -Djava.library.path=./quant-backtest/src/main/java/com/heisenberg/quant/backtest/accelerator \
     -jar quant-server/target/quant-server.jar \
     --spring.profiles.active=prod
```

### Docker 部署

```dockerfile
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY quant-server/target/quant-server.jar .
COPY application-prod.yml .
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "quant-server.jar", "--spring.config.location=application-prod.yml"]
```

### docker-compose

```yaml
version: '3.8'
services:
  mysql:
    image: mysql:8.0
    environment:
      MYSQL_ROOT_PASSWORD: root
      MYSQL_DATABASE: quant
    ports: ["3306:3306"]
    volumes: ["mysql_data:/var/lib/mysql"]

  quant:
    build: .
    ports: ["8080:8080"]
    depends_on: [mysql]
    environment:
      SPRING_DATASOURCE_URL: jdbc:mysql://mysql:3306/quant
      TUSHARE_TOKEN: ${TUSHARE_TOKEN}

volumes:
  mysql_data:
```

### Python 依赖（可选）

```bash
pip install xgboost pandas numpy transformers
```

---

## 测试用例

### 运行测试

```bash
# 运行全部测试
mvn test

# 运行指定模块测试
mvn test -pl quant-factor
mvn test -pl quant-risk
mvn test -pl quant-backtest

# 英文输出（避免乱码）
mvn test -Duser-language=en
```

### 测试覆盖总览

| 指标 | 数量 |
|---|---|
| 测试文件 | 11 个 |
| 测试方法 | 105 个 |
| 覆盖模块 | 6 个（factor / strategy / backtest / risk / report / portfolio）|

### 各模块测试详情

#### quant-factor（因子工程）

| 测试文件 | 测试数 | 覆盖内容 |
|---|---|---|
| `FactorEngineTest` | 12 | MA/MACD/RSI/BOLL/KDJ 计算正确性、输出长度一致性、空输入、公式验证（带宽/量比/MACD/KDJ）|
| `FactorRegistryTest` | 14 | 注册/查询/列出、IC 统计更新、IC 衰减分析（半衰期）、因子去重、推荐排序、健康评分（A/B/C/D）、`isUsable()` |
| `FactorNeutralizerTest` | — | 行业中性、市值中性、双中性（BOTH 模式）|

#### quant-strategy（策略引擎）

| 测试文件 | 测试数 | 覆盖内容 |
|---|---|---|
| `FactorScorerTest` | — | 多因子打分逻辑、阈值触发 |
| `MultiFactorStrategyTest` | — | 信号生成（BUY/SELL/HOLD）、候选排序 |

#### quant-backtest（回测引擎）

| 测试文件 | 测试数 | 覆盖内容 |
|---|---|---|
| `BacktestEngineTest` | 6 | 净值序列生成、引擎正常运行、MonteCarlo p 值/置信区间、Walk-Forward OOS 指标 |

#### quant-risk（风控）

| 测试文件 | 测试数 | 覆盖内容 |
|---|---|---|
| `RiskManagerTest` | 11 | 固定止损（-8%）、移动止盈（浮盈 20% 后回撤 10%）、时间止损（20 日）、单股/行业仓位限制、整手 |
| `RealtimeRiskEngineTest` | 10 | 回撤熔断（5%）、单日亏损熔断（3%）、价格跳空（10%）、成交量异常（5 倍）、仓位限制、监听器 |

#### quant-report（报告与组合）

| 测试文件 | 测试数 | 覆盖内容 |
|---|---|---|
| `PortfolioReportTest` | 10 | 最小方差/风险平价/风险预算/最大分散化组合优化、Barra 风险分解（因子风险+特异性风险）、线性方程组求解 |
| `ReportMetricsTest` | 7 | 夏普比率（正/负/零）、卡尔玛比率、胜率公式、空输入保护 |

#### quant-portfolio（账户）

| 测试文件 | 测试数 | 覆盖内容 |
|---|---|---|
| `AccountTest` | 7 | 买入/卖出/清仓、equity 计算、多次买入均价、positions 默认非 null |

### 测试数据构造

测试使用**固定种子（seed=42）**的随机游走生成模拟日线，保证可重复：

```java
// 生成 n 个交易日模拟数据（随机游走）
private List<DailyBar> generateBars(int n) {
    Random rng = new Random(42L);  // 固定种子
    double close = 100.0;
    // ... 每日收益率 ~ N(0, 0.02)
}

// 带趋势的模拟数据
private List<DailyBar> generateTrendingBars(int n, double drift) {
    // 每日收益率 ~ N(drift, 0.02)
}
```

### 关键断言示例

```java
// 因子计算正确性
assertThat(last.getMacdHist().doubleValue())
    .isCloseTo(diff - dea, within(0.0001));

// 风控触发条件
assertThat(riskManager.shouldForceSell(pos, BigDecimal.valueOf(91), 5))
    .isTrue();  // 亏损 9% > 8% 止损线

// 组合优化权重和为 1
double sum = Arrays.stream(weights).sum();
assertThat(sum).isCloseTo(1.0, within(0.0001));
```

---

## API 文档

### 数据与标的池

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/data/ping` | 健康检查 |
| POST | `/api/data/sync-stock-basic` | 同步 A 股基础信息 |
| POST | `/api/data/sync-index?indexCode=hs300&tsCode=399300.SZ` | 同步指数成分股 |
| POST | `/api/data/batch?indexCode=hs300&start=...&end=...` | 批量拉日线 |
| POST | `/api/data/batch-recent?indexCode=hs300&recentDays=60` | 拉最近 N 日 |
| POST | `/api/data/factor-signal?indexCode=hs300&end=...` | 跑因子 + 信号 |
| POST | `/api/data/sync-adj?symbol=600519` | 同步复权因子 |

### 回测与报告

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/backtest?start=...&end=...&universe=hs300` | 回测 |
| POST | `/api/backtest/report?start=...&end=...&universe=hs300` | 回测 + HTML 报告 |

### 过拟合检验

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/validate/walk-forward?symbol=...&start=...&end=...` | Walk-Forward |
| POST | `/api/validate/monte-carlo?symbol=...&start=...&end=...` | 蒙特卡洛 |

### 因子工程

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/factor/ic?indexCode=hs300&factor=rsi6&forwardDays=5` | IC / IR 分析 |
| POST | `/api/factor/neutralize?tradeDate=...&mode=BOTH` | 中性化 |
| GET | `/api/system/factors` | 因子注册表 |
| GET | `/api/system/factors/recommend?topN=10` | 推荐因子 |
| POST | `/api/system/factors/deduplicate?threshold=0.7` | 因子去重 |

### 实盘交易

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/broker/order?symbol=...&action=BUY&volume=100` | 下单 |
| GET | `/api/broker/account` | 查询账户 |
| GET | `/api/broker/position?symbol=...` | 查询持仓 |

### 高级能力

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/advanced/ml-factor?indexCode=hs300&trainStart=...` | XGBoost ML 因子 |
| POST | `/api/advanced/risk?symbol=600519&weight=0.3` | Barra 风险分解 |
| GET | `/api/advanced/realtime/features?symbol=600519` | 盘口特征 |
| POST | `/api/system/portfolio/optimize?model=risk_parity` | 组合优化 |
| POST | `/api/system/backtest/accelerate` | C++ 加速回测 |

### 风控与合规

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/manage/risk/init?equity=1000000` | 初始化风控 |
| POST | `/api/manage/risk/price?symbol=600519&price=100` | 价格推送 |
| POST | `/api/manage/risk/check?symbol=600519&weight=0.08` | 仓位检查 |
| GET | `/api/manage/risk/status` | 熔断状态 |
| POST | `/api/compliance/report?period=DAILY` | 交易报告 |
| POST | `/api/compliance/audit` | 合规审计 |

### 业务扩展

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/manage/dashboard/generate` | Dashboard |
| POST | `/api/manage/accounts/create?name=模拟盘1&type=MOCK` | 创建账户 |
| GET | `/api/manage/accounts/summary` | 账户汇总 |
| POST | `/api/strategies/create?name=多因子&version=1.0` | 创建策略 |
| POST | `/api/strategies/compare` | 策略对比 |
| POST | `/api/mobile/alert?channel=PUSH&priority=HIGH` | 告警 |
| POST | `/api/extension/advisor/assess?score=55` | 风险测评 |
| POST | `/api/extension/sentiment/analyze?symbol=600519&title=...` | 情感分析 |
| POST | `/api/extension/fx/convert?amount=1000&from=USD&to=CNY` | 汇率转换 |

---

## 策略配置

### 多因子打分

```
score = Σ(factor_i × weight_i)
```

| 因子类 | 权重 | 包含指标 |
|---|---|---|
| 趋势 | 0.25 | MA5/10/20/60/120/250、EMA12/50、MACD |
| 动量 | 0.20 | RSI6/12/24、ROC12、CCI20、W%R14 |
| 波动 | 0.15 | BOLL(20,2)、ATR14、KDJ(9,3,3) |
| 量价 | 0.20 | 量比、OBV、MFI14 |
| 形态 | 0.15 | 平台突破、布林带触及 |
| 基本面 | 0.10 | PE/PB/ROE（可选）|

### 交易规则

- **买入**：score > 0.6 且周线趋势共振
- **卖出**：score < 0.2 或固定止损 -8% 或时间止损 20 日
- **仓位**：单股 ≤ 10%，同时持仓 ≤ 8 只
- **费用**：佣金万 2.5，卖出印花税千 1，滑点 0.1%

---

## 风控体系

### 熔断器

| 类型 | 阈值 | 动作 |
|---|---|---|
| 回撤熔断 | 日回撤 > 5% | 暂停 30 分钟 |
| 单日亏损 | 日亏损 > 3% | 暂停 30 分钟 |
| 波动率熔断 | 波动率异常 | 警告 |

### 仓位限制

| 维度 | 上限 |
|---|---|
| 单股 | 10% |
| 行业 | 30% |
| 同时持仓 | 8 只 |

### 异常检测

| 类型 | 阈值 |
|---|---|
| 价格跳空 | > 10% |
| 成交量放大 | > 5 倍 |
| 尾盘大单 | 14:55 后 > 50 万 |

---

## 开发计划

### 已完成

- [x] Tushare 真实 HTTP 接入
- [x] 全市场批量拉取（限流 + 进度日志）
- [x] 因子 / 信号持久化
- [x] HTML 回测报告 + Dashboard
- [x] 复权因子接入（前复权 / 后复权）
- [x] Walk-Forward 过拟合检验
- [x] 蒙特卡洛 + 参数稳健性
- [x] QMT / 掘金实盘接口
- [x] IC / IR 因子分析
- [x] 行业 / 市值中性化
- [x] XGBoost ML 因子
- [x] Barra 风险模型
- [x] 实时 Level-2 行情
- [x] 因子数据库
- [x] 组合优化（风险平价 / 最大分散化）
- [x] C++ JNI 回测加速
- [x] 实时风控（熔断器 / 异常检测）
- [x] 多账户管理
- [x] 监管报送（交易报告 / 合规审计）
- [x] 策略商店
- [x] 移动端监控
- [x] 智能投顾
- [x] 舆情分析
- [x] 跨市场接入（港股 / 美股 / 汇率对冲）

### 待开发

- [ ] 机构级功能（PB 托管 / 清算 / 多租户）
- [ ] ESG 因子
- [ ] 区块链资产接入

---

## 贡献指南

欢迎提交 Issue 和 Pull Request。

1. Fork 本仓库
2. 创建特性分支 (`git checkout -b feature/amazing`)
3. 提交更改 (`git commit -m 'Add amazing feature'`)
4. 推送分支 (`git push origin feature/amazing`)
5. 提交 Pull Request

### 代码规范

- Java：遵循 Google Java Style，方法 ≤ 50 行
- 提交信息：`type(scope): description`（如 `feat(factor): add ML factor`）
- 测试：核心模块覆盖率 ≥ 80%

---

## 许可证

[MIT](LICENSE) © 2026 QuantX

---

<div align="center">

**⭐ 如果这个项目对你有帮助，请给一个 Star**

量化有风险，回测不代表未来收益。本项目仅供学习研究，不构成投资建议。

</div>

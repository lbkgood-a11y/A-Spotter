# A-Spotter

A 股股票技术分析与决策支持系统。基于 Spring Boot + Vanilla JS 构建，提供全市场实时行情、技术指标分析、多维度评分排名、大盘情绪监测与复盘日志功能。

## 功能

- **实时行情** — 覆盖 472 只 A 股，涵盖白酒、金融、新能源、半导体、医药、消费、制造等 32 个板块
- **大盘概览** — 四大指数行情（上证/深证/创业板/沪深300）、涨跌比、大盘温度（0-100）、板块热点排行、热门个股
- **技术分析** — MA5/10/20/60、EMA12/26、RSI(6/14)、MACD、布林带、KDJ、SuperTrend、Williams %R、CCI(20)、OBV 趋势、均线排列识别
- **三套排名系统**
  - **趋势排名** — 均线排列、价格位置、MACD、RSI、KDJ 综合评分
  - **短线买入排名** — 涨幅、量比、K线站上均线、MACD/KDJ/RSI 综合评分
  - **隔日交易排名** — 今日涨幅区间、连续上涨动量、量能确认、振幅等评分
- **每日荐股** — 技术面 + 基本面 + 资金面综合评分，含风控惩罚（超买/顶背离/短期涨幅过大）
- **决策看板** — 综合买入/卖出信号、入场区间、止损止盈、仓位建议、信心评分（0-100）、四维打分（趋势/动能/量能/空间）、关键支撑阻力位、历史回测统计
- **信号汇总** — 多技术指标信号汇总，买入/卖出信号计数，综合操作建议
- **复盘日志** — 记录推荐结果与后续表现，支持止盈/止损标记，统计历史胜率与均收益

## 快速开始

```bash
# 构建
mvn clean package

# 运行
mvn spring-boot:run
```

启动后访问 `http://localhost:8081`

### API 示例

```
GET /api/stock/market/overview          # 大盘概览（指数、温度、板块、热门）
GET /api/stock/quote?code=sh600519      # 个股实时行情
GET /api/stock/quote/multi?codes=...    # 批量行情
GET /api/stock/analysis?code=sh600519   # 技术分析与信号
GET /api/stock/decision-board?code=...  # 决策看板
GET /api/stock/ranking                  # 趋势排名
GET /api/stock/ranking/short-term-buy   # 短线买入排名
GET /api/stock/ranking/day-trade        # 隔日交易排名
GET /api/stock/recommendation           # 今日荐股
```

## 大盘温度算法

| 维度 | 权重 | 数据范围 | 说明 |
|---|---|---|---|
| 涨跌比 | 40% | 0.2~3.0 | 上涨家数 / 下跌家数 |
| 指数平均涨幅 | 30% | -3%~+3% | 四大指数涨跌幅均值 |
| 强势股占比 | 30% | 0%~15% | 涨幅 >3% 的股票比例 |

温度标签：冰点(0-20) → 低温(20-40) → 常温(40-60) → 温热(60-80) → 高温(80-90) → 沸点(90-100)

## 技术栈

- **后端**: Java 11 + Spring Boot 2.x + Jackson
- **前端**: Vanilla JS + Chart.js, 暗色主题 SPA
- **数据源**: 腾讯/Sina 财经公开 API
- **构建**: Maven

## 项目结构

```
src/main/java/com/example/stock/
├── config/           # RestTemplate 配置
├── controller/       # REST API 接口
├── model/            # 数据模型（行情、指标、排名、大盘概览等）
├── service/          # 业务逻辑
│   ├── QuoteFetcherService.java        # 实时行情（腾讯+新浪双源）
│   ├── HistoryFetcherService.java      # K 线历史
│   ├── TechnicalIndicatorService.java  # 技术指标计算
│   ├── MarketService.java              # 大盘概览（指数、温度、板块）
│   ├── StockRankingService.java        # 三套排名系统
│   ├── DailyRecommendationService.java # 每日荐股
│   ├── DecisionBoardService.java       # 决策看板
│   ├── StockAnalysisService.java       # 综合分析
│   ├── StockSearchService.java         # 股票搜索
│   ├── ReviewLogService.java           # 复盘日志
│   └── StockPool.java                  # 股票池（472只，32板块）
└── StockApplication.java               # 入口
```

```
src/main/resources/static/
├── index.html
├── css/style.css
└── js/app.js
```

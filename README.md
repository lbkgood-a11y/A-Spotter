# A-Spotter

A-share 股票技术分析与决策支持系统。基于 Spring Boot 构建，提供实时行情、技术指标计算、交易信号生成与复盘日志功能。

## 功能

- **实时行情** — 获取 A 股实时报价（腾讯/新浪数据源）
- **技术分析** — MA/EMA、RSI、MACD、布林带、KDJ、SuperTrend、Williams %R、CCI、OBV 等
- **决策看板** — 综合买入/卖出信号、入场区间、止损止盈、仓位建议、信心评分
- **多维度评分** — 趋势、动量、成交量、价格空间四个维度独立打分
- **复盘日志** — 记录推荐结果与后续表现，统计历史胜率
- **覆盖标的** — 约 60 只 A 股，涵盖白酒、金融、新能源、科技、医药、消费、制造等板块

## 快速开始

```bash
# 构建
mvn clean package

# 运行
mvn spring-boot:run
```

启动后访问 `http://localhost:8080`

### API 示例

```
GET /api/stock/decision-board
GET /api/stock/quote?code=sh600519
GET /api/stock/analysis?code=sh600519
```

## 技术栈

- Java + Spring Boot
- Maven
- 腾讯/Sina 财经公开 API

## 项目结构

```
src/main/java/com/example/stock/
├── config/          # 应用配置
├── controller/      # REST API 接口
├── model/           # 数据模型
└── service/         # 业务逻辑（行情获取、指标计算、排名、复盘等）
```

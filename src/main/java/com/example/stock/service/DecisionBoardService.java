package com.example.stock.service;

import com.example.stock.model.*;
import com.example.stock.model.DecisionBoard.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class DecisionBoardService {

    @Autowired
    private QuoteFetcherService quoteFetcher;

    @Autowired
    private HistoryFetcherService historyFetcher;

    @Autowired
    private TechnicalIndicatorService indicatorService;

    @Autowired
    private StockAnalysisService analysisService;

    @Autowired
    private ReviewLogService reviewLogService;

    public DecisionBoard compute(String code) {
        RealTimeQuote quote = quoteFetcher.fetchQuote(code);
        List<KLinePoint> fullHistory = historyFetcher.fetchKLines(code, 120);
        List<KLinePoint> recent60 = fullHistory.size() > 60
                ? fullHistory.subList(fullHistory.size() - 60, fullHistory.size())
                : fullHistory;
        TechnicalIndicators ti = indicatorService.compute(recent60);
        StockAnalysis analysis = analysisService.analyze(code);

        DecisionBoard board = new DecisionBoard();
        board.setSuggestion(analysis.getSuggestion());
        board.setTags(buildTags(ti, quote, analysis));
        board.setConfidenceScore(computeConfidence(analysis.getSignals(), ti));
        board.setSummary(buildSummary(ti, quote, analysis));
        board.setDimensions(computeDimensions(ti, quote));
        board.setDimensionDetails(buildDimensionDetails(ti, quote));
        board.setTradeScript(buildTradeScript(ti, quote, fullHistory));
        board.setHistory(computeHistoricalPerformance(code, ti));
        return board;
    }

    // ===== Confidence Score =====

    private int computeConfidence(List<StockAnalysis.Signal> signals, TechnicalIndicators ti) {
        int score = 50;
        for (StockAnalysis.Signal s : signals) {
            if ("BUY".equals(s.getType())) {
                score += s.getStrength() >= 4 ? 5 : 3;
            } else if ("SELL".equals(s.getType())) {
                score -= s.getStrength() >= 4 ? 5 : 3;
            }
        }
        // Risk adjustments
        if (ti.isRsiBearishDivergence()) score -= 10;
        if (ti.getRecentRunUp20() != null && ti.getRecentRunUp20() > 20) score -= 5;
        if (ti.getRsi6() != null && ti.getRsi6() >= 75) score -= 5;
        return Math.max(0, Math.min(100, score));
    }

    // ===== Signal Tags =====

    private List<Tag> buildTags(TechnicalIndicators ti, RealTimeQuote quote, StockAnalysis analysis) {
        List<Tag> tags = new ArrayList<>();

        if ("多头排列".equals(ti.getMaArrangement())) tags.add(new Tag("均线多头", "bullish"));
        else if ("空头排列".equals(ti.getMaArrangement())) tags.add(new Tag("均线空头", "bearish"));

        if (ti.getEma12() != null && ti.getEma26() != null && ti.getEma12() > ti.getEma26())
            tags.add(new Tag("EMA多头", "bullish"));
        else if (ti.getEma12() != null && ti.getEma26() != null)
            tags.add(new Tag("EMA空头", "bearish"));

        if (ti.isEmaGoldenCross()) tags.add(new Tag("EMA金叉", "bullish"));
        if (ti.isEmaDeathCross()) tags.add(new Tag("EMA死叉", "bearish"));
        if (ti.isMaGoldenCross()) tags.add(new Tag("均线金叉", "bullish"));
        if (ti.isMaDeathCross()) tags.add(new Tag("均线死叉", "bearish"));

        if ("up".equals(ti.getSuperTrend())) tags.add(new Tag("趋势向上", "bullish"));
        else if ("down".equals(ti.getSuperTrend())) tags.add(new Tag("趋势向下", "bearish"));

        if (ti.isPriceAboveMa60()) tags.add(new Tag("多头趋势", "bullish"));
        else tags.add(new Tag("空头趋势", "bearish"));

        // MACD
        if (ti.getMacd() != null) {
            if (ti.getMacd().getHistogram() > 0 && ti.getMacd().getDif() > ti.getMacd().getDea())
                tags.add(new Tag("MACD金叉", "bullish"));
            else if (ti.getMacd().getHistogram() < 0 && ti.getMacd().getDif() < ti.getMacd().getDea())
                tags.add(new Tag("MACD死叉", "bearish"));
            if (ti.getMacd().getHistogram() > 0) tags.add(new Tag("红柱放大", "bullish"));
            else tags.add(new Tag("绿柱放大", "bearish"));
        }

        // RSI
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() < 25) tags.add(new Tag("RSI超卖", "bullish"));
            else if (ti.getRsi6() < 30) tags.add(new Tag("RSI低位", "bullish"));
            else if (ti.getRsi6() > 75) tags.add(new Tag("RSI超买", "bearish"));
            else if (ti.getRsi6() > 70) tags.add(new Tag("RSI偏高风险", "bearish"));
        }

        // CCI
        if (ti.getCci20() != null) {
            if (ti.getCci20() < -100) tags.add(new Tag("CCI超卖", "bullish"));
            else if (ti.getCci20() > 100) tags.add(new Tag("CCI超买", "bearish"));
            else if (ti.getCci20() > 0) tags.add(new Tag("CCI偏强", "bullish"));
        }

        // WR
        if (ti.getWr10() != null) {
            if (ti.getWr10() > 80) tags.add(new Tag("WR超卖", "bullish"));
            else if (ti.getWr10() < 20) tags.add(new Tag("WR超买", "bearish"));
        }

        // KDJ
        if (ti.getKdj() != null) {
            if (ti.getKdj().getK() > ti.getKdj().getD()) tags.add(new Tag("KDJ金叉", "bullish"));
            if (ti.getKdj().getJ() < 0) tags.add(new Tag("KDJ超卖", "bullish"));
            else if (ti.getKdj().getJ() > 100) tags.add(new Tag("KDJ超买", "bearish"));
        }

        // RSI bearish divergence
        if (ti.isRsiBearishDivergence()) tags.add(new Tag("RSI顶背离", "bearish"));
        // Recent run-up warning
        if (ti.getRecentRunUp20() != null && ti.getRecentRunUp20() > 15) {
            tags.add(new Tag("短期涨幅偏大", "bearish"));
        }

        // Volume
        if (ti.getVolumeMa5() != null && ti.getVolumeMa5() > 0) {
            double vr = quote.getVolume() / ti.getVolumeMa5();
            if (vr > 2.0) tags.add(new Tag("倍量突破", "bullish"));
            else if (vr > 1.5) tags.add(new Tag("放量上攻", "bullish"));
            else if (vr < 0.5) tags.add(new Tag("缩量整理", "neutral"));
        }

        if ("rising".equals(ti.getObvTrend())) tags.add(new Tag("量能支持", "bullish"));
        else if ("falling".equals(ti.getObvTrend())) tags.add(new Tag("量能背离", "bearish"));

        return tags;
    }

    // ===== Summary =====

    private String buildSummary(TechnicalIndicators ti, RealTimeQuote quote, StockAnalysis analysis) {
        int buy = analysis.getBuySignalCount();
        StringBuilder sb = new StringBuilder();

        if (buy >= 6) sb.append("多指标共振看多，确定性较高");
        else if (buy >= 4) sb.append("多数指标看多，具备参与价值");
        else if (buy >= 2) sb.append("部分指标看多，需进一步确认");
        else sb.append("指标偏谨慎，建议观望等待");

        // Trend context
        if ("多头排列".equals(ti.getMaArrangement()) && ti.isPriceAboveMa60()) {
            sb.append("；均线多头+价格站上MA60，上升趋势明确");
        } else if ("空头排列".equals(ti.getMaArrangement()) && !ti.isPriceAboveMa60()) {
            sb.append("；均线空头+价格在MA60之下，下降趋势需警惕");
        } else if (ti.isPriceAboveMa60()) {
            sb.append("；中期趋势偏多");
        }

        // Volume
        if (ti.getVolumeMa5() != null && ti.getVolumeMa5() > 0) {
            double vr = quote.getVolume() / ti.getVolumeMa5();
            if (vr > 1.8) sb.append("，成交量显著放大");
            else if (vr > 1.3) sb.append("，量能配合良好");
            else if (vr < 0.5) sb.append("，缩量整理需等待变盘");
        }

        return sb.toString();
    }

    // ===== Dimension Scores =====

    private Map<String, Integer> computeDimensions(TechnicalIndicators ti, RealTimeQuote quote) {
        Map<String, Integer> dims = new LinkedHashMap<>();

        int trend = 50;
        if ("多头排列".equals(ti.getMaArrangement())) trend += 20;
        else if ("空头排列".equals(ti.getMaArrangement())) trend -= 20;
        else if ("均线粘合".equals(ti.getMaArrangement())) trend += 5;
        if (ti.isPriceAboveMa60()) trend += 15; else trend -= 15;
        if (ti.getEma12() != null && ti.getEma26() != null && ti.getEma12() > ti.getEma26()) trend += 10;
        else if (ti.getEma12() != null && ti.getEma26() != null) trend -= 10;
        if ("up".equals(ti.getSuperTrend())) trend += 15;
        else if ("down".equals(ti.getSuperTrend())) trend -= 15;
        dims.put("趋势", clamp(trend));

        int momentum = 50;
        if (ti.getMacd() != null) {
            if (ti.getMacd().getHistogram() > 0) momentum += 10; else momentum -= 10;
        }
        if (ti.isMacdGoldenCross()) momentum += 10;
        if (ti.isMacdDeathCross()) momentum -= 10;
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() < 30) momentum += 15;
            else if (ti.getRsi6() > 75) momentum -= 15;
            else if (ti.getRsi6() > 70) momentum -= 10;
            else if (ti.getRsi6() > 50) momentum += 5;
        }
        if (ti.getCci20() != null) {
            if (ti.getCci20() < -100) momentum += 10;
            else if (ti.getCci20() > 100) momentum -= 5;
            else if (ti.getCci20() > 0) momentum += 5;
        }
        if (ti.getKdj() != null) {
            if (ti.getKdj().getK() > ti.getKdj().getD()) momentum += 5;
            if (ti.getKdj().getJ() > 100) momentum -= 8; // KDJ超买惩罚
        }
        if (ti.getWr10() != null && ti.getWr10() > 80) momentum += 5;
        if (ti.isRsiBearishDivergence()) momentum -= 12; // RSI顶背离惩罚
        dims.put("动能", clamp(momentum));

        int volume = 50;
        if (ti.getVolumeMa5() != null && ti.getVolumeMa5() > 0) {
            double vr = quote.getVolume() / ti.getVolumeMa5();
            if (vr > 2.0) volume += 20;
            else if (vr > 1.5) volume += 15;
            else if (vr > 1.2) volume += 8;
            else if (vr < 0.5) volume -= 15;
        }
        if ("rising".equals(ti.getObvTrend())) volume += 15;
        else if ("falling".equals(ti.getObvTrend())) volume -= 10;
        if (quote.getTurnoverRate() > 5) volume += 10;
        else if (quote.getTurnoverRate() > 3) volume += 5;
        dims.put("量能", clamp(volume));

        int space = 50;
        double price = quote.getCurrentPrice();
        if (ti.getBollinger() != null) {
            double bbUpper = ti.getBollinger().getUpper();
            double bbLower = ti.getBollinger().getLower();
            if (bbUpper > 0 && price < bbUpper) {
                double distToUpper = (bbUpper / price - 1) * 100;
                if (distToUpper > 8) space += 15;
                else if (distToUpper > 5) space += 10;
                else if (distToUpper > 3) space += 5;
            }
            if (price <= bbLower * 1.02) space += 10;
        }
        // Recent run-up penalty: stock that has run too far has limited upside space
        if (ti.getRecentRunUp20() != null) {
            double runUp = ti.getRecentRunUp20();
            if (runUp > 30) space -= 20;
            else if (runUp > 20) space -= 12;
            else if (runUp > 15) space -= 6;
        }
        dims.put("空间", clamp(space));

        return dims;
    }

    private Map<String, String> buildDimensionDetails(TechnicalIndicators ti, RealTimeQuote quote) {
        Map<String, String> details = new LinkedHashMap<>();

        List<String> trendItems = new ArrayList<>();
        if (ti.getMaArrangement() != null) trendItems.add("均线" + ti.getMaArrangement());
        if (ti.getEma12() != null && ti.getEma26() != null)
            trendItems.add("EMA12(" + fmt1(ti.getEma12()) + ")/EMA26(" + fmt1(ti.getEma26()) + ")");
        if ("up".equals(ti.getSuperTrend())) trendItems.add("SuperTrend向上");
        else if ("down".equals(ti.getSuperTrend())) trendItems.add("SuperTrend向下");
        details.put("趋势", String.join(" | ", trendItems));

        List<String> momItems = new ArrayList<>();
        if (ti.getMacd() != null) {
            String m = ti.getMacd().getHistogram() >= 0 ? "红柱" : "绿柱";
            momItems.add("MACD" + m + "(" + fmt2(ti.getMacd().getHistogram()) + ")");
        }
        if (ti.getRsi6() != null) momItems.add("RSI(6)=" + fmt1(ti.getRsi6()));
        if (ti.getCci20() != null) momItems.add("CCI(20)=" + fmt1(ti.getCci20()));
        if (ti.getKdj() != null) momItems.add("KDJ(K=" + fmt1(ti.getKdj().getK()) + ")");
        details.put("动能", String.join(" | ", momItems));

        List<String> volItems = new ArrayList<>();
        if (ti.getVolumeMa5() != null && ti.getVolumeMa5() > 0) {
            double vr = quote.getVolume() / ti.getVolumeMa5();
            volItems.add("量比" + fmt2(vr));
        }
        if (ti.getObvTrend() != null)
            volItems.add("OBV" + ("rising".equals(ti.getObvTrend()) ? "向上" : "向下"));
        volItems.add("换手" + quote.getTurnoverRate() + "%");
        details.put("量能", String.join(" | ", volItems));

        List<String> spaceItems = new ArrayList<>();
        if (ti.getBollinger() != null) {
            double distUp = (ti.getBollinger().getUpper() / quote.getCurrentPrice() - 1) * 100;
            spaceItems.add("距上轨" + fmt2(distUp) + "%");
        }
        if (ti.getMa60() != null) {
            double dist60 = (quote.getCurrentPrice() / ti.getMa60() - 1) * 100;
            spaceItems.add("距MA60" + (dist60 >= 0 ? "+" : "") + fmt2(dist60) + "%");
        }
        details.put("空间", String.join(" | ", spaceItems));

        return details;
    }

    // ===== Trade Script =====

    private TradeScript buildTradeScript(TechnicalIndicators ti, RealTimeQuote quote, List<KLinePoint> fullHistory) {
        TradeScript ts = new TradeScript();
        double price = quote.getCurrentPrice();

        ts.setEntryType(determineEntryType(ti, quote));

        double entryLow, entryHigh;
        if (ti.getMa20() != null && price > ti.getMa20()) {
            entryLow = ti.getMa20();
            entryHigh = price * 1.01;
        } else if (ti.getMa10() != null && price > ti.getMa10()) {
            entryLow = ti.getMa10();
            entryHigh = price * 1.01;
        } else if (ti.getMa5() != null) {
            entryLow = ti.getMa5() * 0.98;
            entryHigh = ti.getMa5();
        } else if (ti.getBollinger() != null) {
            entryLow = ti.getBollinger().getLower();
            entryHigh = price;
        } else {
            entryLow = price * 0.97;
            entryHigh = price;
        }
        ts.setEntryRangeLow(entryLow);
        ts.setEntryRangeHigh(entryHigh);

        ts.setPositionAggressive("现价建仓50%，回踩¥" + fmt(entryLow) + "加仓30%，突破¥" + fmt(entryHigh) + "确认加仓20%");
        ts.setPositionConservative("现价建仓30%，回踩¥" + fmt(entryLow) + "加仓30%，等待MACD/均线多头确认后加仓40%");

        // Stop loss - cascading, each option validated to be below current price
        double sl = 0;
        String slReason = "";
        if ("up".equals(ti.getSuperTrend()) && ti.getSuperTrendValue() != null
                && ti.getSuperTrendValue() > 0 && ti.getSuperTrendValue() < price * 0.99) {
            sl = ti.getSuperTrendValue();
            slReason = "SuperTrend跟踪止损";
        }
        if (sl <= 0 && ti.getMa20() != null && ti.getMa20() * 0.98 < price * 0.99) {
            sl = ti.getMa20() * 0.98;
            slReason = "MA20下方2%";
        }
        if (sl <= 0 && ti.getMa10() != null && ti.getMa10() * 0.97 < price * 0.99) {
            sl = ti.getMa10() * 0.97;
            slReason = "MA10下方3%";
        }
        if (sl <= 0 && ti.getMa5() != null && ti.getMa5() * 0.95 < price * 0.99) {
            sl = ti.getMa5() * 0.95;
            slReason = "MA5下方5%";
        }
        if (sl <= 0) {
            sl = price * 0.95;
            slReason = "固定5%止损";
        }
        ts.setStopLoss(sl);
        ts.setStopLossReason(slReason);
        ts.setStopLossPercent(Math.round((sl / price - 1) * 1000.0) / 10.0);

        // Take profit - always above current price
        double tp1, tp2;
        String tp1Reason, tp2Reason;
        if (ti.getBollinger() != null && ti.getBollinger().getUpper() > price) {
            tp1 = Math.min(price * 1.08, ti.getBollinger().getUpper());
            tp1Reason = price * 1.08 < ti.getBollinger().getUpper() ? "目标+8%" : "布林上轨压力";
        } else {
            tp1 = price * 1.08;
            tp1Reason = "目标+8%";
        }
        tp2 = price * 1.15;
        tp2Reason = "目标+15%";
        ts.setTakeProfitFirst(tp1);
        ts.setTakeProfitFirstReason(tp1Reason);
        ts.setTakeProfitSecond(tp2);
        ts.setTakeProfitSecondReason(tp2Reason);

        // Dynamic stop
        if ("up".equals(ti.getSuperTrend())) {
            ts.setDynamicStop("SuperTrend上移止损");
            ts.setDynamicStopDetail("止损价随SuperTrend逐日上移，保护浮动盈利。价格每上涨5%，止损上移3%。触及止损价立即离场");
        } else {
            ts.setDynamicStop("固定止损");
            ts.setDynamicStopDetail("严格执行止损价，触及即离场。若盈利超过8%，将止损移至成本价锁定保本");
        }

        ts.setKeyLevels(buildKeyLevels(ti, fullHistory));
        return ts;
    }

    private String determineEntryType(TechnicalIndicators ti, RealTimeQuote quote) {
        double price = quote.getCurrentPrice();
        if (ti.getBollinger() != null && price <= ti.getBollinger().getLower())
            return "下轨支撑买入";
        if (ti.getMa20() != null && price > ti.getMa20()) {
            if (ti.isMaGoldenCross() || ti.isEmaGoldenCross())
                return "突破买入";
            return "趋势跟随买入";
        }
        if (ti.getMa20() != null && price >= ti.getMa20() * 0.99 && price <= ti.getMa20() * 1.01)
            return "回踩确认买入";
        if (ti.getRsi6() != null && ti.getRsi6() < 25)
            return "超跌反弹买入";
        if (ti.getCci20() != null && ti.getCci20() < -100)
            return "超跌反弹买入";
        return "分批低吸";
    }

    private List<KeyLevel> buildKeyLevels(TechnicalIndicators ti, List<KLinePoint> history) {
        List<KeyLevel> levels = new ArrayList<>();

        if (ti.getMa5() != null) levels.add(new KeyLevel("MA5", ti.getMa5(), "support"));
        if (ti.getMa10() != null) levels.add(new KeyLevel("MA10", ti.getMa10(), "support"));
        if (ti.getMa20() != null) levels.add(new KeyLevel("MA20", ti.getMa20(), "support"));
        if (ti.getMa60() != null) levels.add(new KeyLevel("MA60(生命线)", ti.getMa60(), "support"));
        if (ti.getBollinger() != null)
            levels.add(new KeyLevel("布林下轨", ti.getBollinger().getLower(), "support"));

        if (ti.getBollinger() != null)
            levels.add(new KeyLevel("布林上轨", ti.getBollinger().getUpper(), "resistance"));
        if (history != null && !history.isEmpty()) {
            double recentHigh = history.stream().mapToDouble(KLinePoint::getHigh).max().orElse(0);
            if (recentHigh > 0) levels.add(new KeyLevel("近期高点", recentHigh, "resistance"));
        }

        List<KeyLevel> supports = levels.stream().filter(l -> "support".equals(l.getType()))
                .sorted((a, b) -> Double.compare(b.getPrice(), a.getPrice()))
                .collect(Collectors.toList());
        List<KeyLevel> resistances = levels.stream().filter(l -> "resistance".equals(l.getType()))
                .sorted((a, b) -> Double.compare(a.getPrice(), b.getPrice()))
                .collect(Collectors.toList());

        List<KeyLevel> result = new ArrayList<>();
        result.addAll(supports);
        result.addAll(resistances);
        return result;
    }

    // ===== Historical Performance =====

    private HistoricalPerformance computeHistoricalPerformance(String code, TechnicalIndicators ti) {
        HistoricalPerformance hp = new HistoricalPerformance();
        List<ReviewLogEntry> entries = reviewLogService.getEntries(code, 100);
        List<ReviewLogEntry> closed = entries.stream()
                .filter(e -> e.getResult() != null
                        && ("止盈".equals(e.getResult()) || "止损".equals(e.getResult())))
                .collect(Collectors.toList());

        int total = closed.size();
        int wins = (int) closed.stream().filter(e -> "止盈".equals(e.getResult())).count();
        double winRate = total > 0 ? (double) wins / total * 100 : 0;
        double avgReturn = closed.stream()
                .filter(e -> e.getPnlPercent() != null)
                .mapToDouble(ReviewLogEntry::getPnlPercent)
                .average().orElse(0);

        hp.setTotalSignals(total);
        hp.setWinningSignals(wins);
        hp.setWinRate(Math.round(winRate * 10.0) / 10.0);
        hp.setAvgReturn(Math.round(avgReturn * 100.0) / 100.0);

        if (total > 0) {
            hp.setSampleText("该标的近" + total + "次交易，" + wins + "次盈利，胜率"
                    + String.format("%.1f", winRate) + "%，平均收益率"
                    + String.format("%.2f", avgReturn) + "%");
        } else {
            hp.setSampleText("暂无历史复盘数据，建议首次轻仓试仓，做好风控");
        }
        return hp;
    }

    // ===== Utilities =====

    private int clamp(int v) { return Math.max(0, Math.min(100, v)); }
    private String fmt1(double v) { return String.format("%.1f", v); }
    private String fmt2(double v) { return String.format("%.2f", v); }
    private String fmt(double v) { return String.format("%.2f", v); }
}

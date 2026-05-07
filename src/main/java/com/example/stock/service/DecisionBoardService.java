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

    @Autowired
    private MarketService marketService;

    public DecisionBoard compute(String code) {
        RealTimeQuote quote = quoteFetcher.fetchQuote(code);
        List<KLinePoint> fullHistory = historyFetcher.fetchKLines(code, 120);
        List<KLinePoint> recent60 = fullHistory.size() > 60
                ? fullHistory.subList(fullHistory.size() - 60, fullHistory.size())
                : fullHistory;
        TechnicalIndicators ti = indicatorService.compute(recent60);
        StockAnalysis analysis = analysisService.analyze(code);

        int marketTemp = 50;
        try {
            marketTemp = marketService.getMarketOverview().getMarketTemperature();
        } catch (Exception e) { /* use default */ }

        DecisionBoard board = new DecisionBoard();
        int confidence = computeConfidence(analysis.getSignals(), ti, marketTemp);
        board.setSuggestion(deriveSuggestion(confidence));
        board.setConfidenceScore(confidence);
        board.setTags(buildTags(ti, quote, analysis));
        board.setSummary(buildSummary(ti, quote, analysis, confidence, marketTemp));
        board.setDimensions(computeDimensions(ti, quote));
        board.setDimensionDetails(buildDimensionDetails(ti, quote));
        TradeScript ts = buildTradeScript(ti, quote, fullHistory, confidence, marketTemp);
        board.setTradeScript(ts);
        // Extract support/resistance as top-level fields
        if (ts.getKeyLevels() != null) {
            board.setSupportLevels(ts.getKeyLevels().stream()
                    .filter(l -> "support".equals(l.getType()))
                    .sorted((a, b) -> Double.compare(b.getPrice(), a.getPrice()))
                    .collect(Collectors.toList()));
            board.setResistanceLevels(ts.getKeyLevels().stream()
                    .filter(l -> "resistance".equals(l.getType()))
                    .sorted((a, b) -> Double.compare(a.getPrice(), b.getPrice()))
                    .collect(Collectors.toList()));
        }
        board.setHistory(computeHistoricalPerformance(code, ti));
        return board;
    }

    // ===== Confidence Score =====

    private int computeConfidence(List<StockAnalysis.Signal> signals, TechnicalIndicators ti, int marketTemp) {
        // Step 1: Net signal contribution (raw strength scores, capped)
        int buyScore = 0, sellScore = 0;
        for (StockAnalysis.Signal s : signals) {
            if ("BUY".equals(s.getType())) buyScore += s.getStrength();
            else if ("SELL".equals(s.getType())) sellScore += s.getStrength();
        }
        int netSignal = Math.max(-40, Math.min(40, buyScore - sellScore));
        int score = 50 + netSignal;

        // Step 2: Risk penalties
        int penalty = 0;

        if (ti.isRsiBearishDivergence()) penalty += 15;

        if (ti.getRecentRunUp20() != null) {
            double r = ti.getRecentRunUp20();
            if (r > 30) penalty += 15;
            else if (r > 20) penalty += 10;
            else if (r > 15) penalty += 5;
        }

        if (ti.getRsi6() != null) {
            double r = ti.getRsi6();
            if (r >= 80) penalty += 15;
            else if (r >= 75) penalty += 10;
            else if (r >= 70) penalty += 5;
        }

        if (ti.getKdj() != null && ti.getKdj().getJ() > 100) penalty += 8;
        if (ti.getCci20() != null && ti.getCci20() > 150) penalty += 8;

        if (ti.getCci20() != null && ti.getCci20() < -100
                && ti.getWr10() != null && ti.getWr10() < 20) {
            penalty += 10;
        }

        if ("down".equals(ti.getSuperTrend())
                && ti.getMa5() != null && ti.getMa20() != null
                && ti.getMa5() < ti.getMa20()) {
            penalty += 8;
        }

        // Step 3: Market temperature adjustment
        int marketAdj;
        if (marketTemp <= 20) marketAdj = -8;
        else if (marketTemp <= 40) marketAdj = -4;
        else if (marketTemp <= 55) marketAdj = 0;
        else if (marketTemp <= 70) marketAdj = 3;
        else if (marketTemp <= 89) marketAdj = 6;
        else marketAdj = -5;

        return Math.max(0, Math.min(100, score - penalty + marketAdj));
    }

    private String deriveSuggestion(int confidence) {
        if (confidence >= 75) return "推荐买入";
        if (confidence >= 60) return "可考虑买入";
        if (confidence >= 40) return "建议观望";
        if (confidence >= 25) return "可考虑卖出";
        return "建议卖出";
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

    private String buildSummary(TechnicalIndicators ti, RealTimeQuote quote, StockAnalysis analysis,
                                 int confidence, int marketTemp) {
        StringBuilder sb = new StringBuilder();

        if (confidence >= 70) sb.append("多指标共振看多，确定性较高");
        else if (confidence >= 55) sb.append("多数指标看多，具备参与价值");
        else if (confidence >= 40) sb.append("部分指标看多，需进一步确认");
        else if (confidence >= 25) sb.append("谨慎观望，风险信号较多");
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

        // Market temperature addendum
        if (marketTemp <= 20) sb.append("。大盘处于冰点，系统性风险较高");
        else if (marketTemp <= 40) sb.append("。大盘偏冷，注意控制仓位");
        else if (marketTemp >= 90) sb.append("。大盘过热，注意回调风险");
        else if (marketTemp >= 70) sb.append("。大盘环境较好");

        // Nearest support/resistance from indicators
        double price = quote.getCurrentPrice();
        double nearestSup = 0, nearestRes = 0;
        double[] supportCandidates = {ti.getMa5() != null ? ti.getMa5() : 0,
                ti.getMa10() != null ? ti.getMa10() : 0,
                ti.getMa20() != null ? ti.getMa20() : 0,
                ti.getMa60() != null ? ti.getMa60() : 0,
                ti.getBollinger() != null ? ti.getBollinger().getLower() : 0,
                ti.getBollinger() != null ? ti.getBollinger().getMiddle() : 0};
        for (double s : supportCandidates) {
            if (s > 0 && s < price && s > nearestSup) nearestSup = s;
        }
        double[] resCandidates = {ti.getBollinger() != null ? ti.getBollinger().getUpper() : 0,
                ti.getMa60() != null && ti.getMa60() > price ? ti.getMa60() : 0,
                ti.getMa20() != null && ti.getMa20() > price ? ti.getMa20() : 0};
        for (double r : resCandidates) {
            if (r > 0 && r > price && (nearestRes == 0 || r < nearestRes)) nearestRes = r;
        }
        if (nearestSup > 0 && nearestRes > 0) {
            sb.append(" 支撑¥").append(fmt(nearestSup)).append(" 压力¥").append(fmt(nearestRes));
        } else if (nearestSup > 0) {
            sb.append(" 支撑¥").append(fmt(nearestSup));
        } else if (nearestRes > 0) {
            sb.append(" 压力¥").append(fmt(nearestRes));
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
        // RSI顶背离惩罚已集中于confidence计算，此处不再重复扣分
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
            // 轻度保留（重惩罚已集中至confidence）
            if (runUp > 30) space -= 8;
            else if (runUp > 20) space -= 4;
            else if (runUp > 15) space -= 2;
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
        if (ti.getAtr14() != null) momItems.add("ATR(14)=" + fmt2(ti.getAtr14()));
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

    private TradeScript buildTradeScript(TechnicalIndicators ti, RealTimeQuote quote,
                                          List<KLinePoint> fullHistory, int confidence, int marketTemp) {
        TradeScript ts = new TradeScript();
        double price = quote.getCurrentPrice();
        double atr = ti.getAtr14() != null ? ti.getAtr14() : price * 0.025;

        ts.setEntryType(determineEntryType(ti, quote));

        // === Entry range (confidence-adaptive spread) ===
        double entrySpreadFactor;
        if (confidence >= 75) entrySpreadFactor = 0.005;
        else if (confidence >= 60) entrySpreadFactor = 0.01;
        else if (confidence >= 40) entrySpreadFactor = 0.015;
        else entrySpreadFactor = 0.02;

        double entryLow, entryHigh;
        if (ti.getMa20() != null && price > ti.getMa20()) {
            entryLow = Math.max(ti.getMa20(), price * (1 - entrySpreadFactor * 2));
            entryHigh = price;
        } else if (ti.getMa10() != null && price > ti.getMa10()) {
            entryLow = Math.max(ti.getMa10(), price * (1 - entrySpreadFactor * 2));
            entryHigh = price;
        } else if (ti.getMa5() != null) {
            entryLow = ti.getMa5() * (1 - entrySpreadFactor);
            entryHigh = ti.getMa5();
        } else if (ti.getBollinger() != null) {
            entryLow = ti.getBollinger().getLower();
            entryHigh = price;
        } else {
            entryLow = price * (1 - entrySpreadFactor);
            entryHigh = price;
        }
        // Ensure minimum spread of 0.5 ATR
        double minSpread = atr * 0.5;
        if (entryHigh - entryLow < minSpread) {
            entryLow = Math.max(entryLow, entryHigh - minSpread);
            entryHigh = Math.min(entryHigh, entryLow + minSpread);
        }
        ts.setEntryRangeLow(entryLow);
        ts.setEntryRangeHigh(entryHigh);

        // === Position sizing (dynamic, temperature-adjusted) ===
        double tempFactor;
        if (marketTemp <= 20) tempFactor = 0.5;
        else if (marketTemp <= 40) tempFactor = 0.8;
        else if (marketTemp >= 90) tempFactor = 0.6;
        else tempFactor = 1.0;

        int aggrMain, aggrPullback, aggrBreakout, consMain, consPullback;
        if (confidence >= 80) {
            aggrMain = 60; aggrPullback = 25; aggrBreakout = 15;
            consMain = 40; consPullback = 30;
        } else if (confidence >= 65) {
            aggrMain = 50; aggrPullback = 30; aggrBreakout = 20;
            consMain = 30; consPullback = 30;
        } else if (confidence >= 50) {
            aggrMain = 40; aggrPullback = 30; aggrBreakout = 30;
            consMain = 25; consPullback = 25;
        } else if (confidence >= 35) {
            aggrMain = 30; aggrPullback = 30; aggrBreakout = 40;
            consMain = 20; consPullback = 20;
        } else {
            aggrMain = 20; aggrPullback = 30; aggrBreakout = 50;
            consMain = 15; consPullback = 20;
        }

        int fAggrM = (int) Math.round(aggrMain * tempFactor);
        int fConsM = (int) Math.round(consMain * tempFactor);
        int aggrPullbackAdj = (int) (aggrPullback * tempFactor);
        int consPullbackAdj = (int) (consPullback * tempFactor);
        ts.setPositionAggressive("现价建仓" + fAggrM + "%，回踩¥" + fmt(entryLow)
                + "加仓" + aggrPullbackAdj + "%，突破¥" + fmt(entryHigh) + "确认加仓" + aggrBreakout + "%");
        ts.setPositionConservative("现价建仓" + fConsM + "%，回踩¥" + fmt(entryLow)
                + "加仓" + consPullbackAdj + "%，等待MACD/均线多头确认后加仓"
                + Math.max(0, 100 - fConsM - consPullbackAdj) + "%");

        // === Stop loss (ATR-based, confidence-adaptive) ===
        double atrMult;
        if (confidence >= 70) atrMult = 2.0;
        else if (confidence >= 50) atrMult = 2.5;
        else if (confidence >= 30) atrMult = 3.0;
        else atrMult = 3.5;

        double sl = 0;
        String slReason = "";
        double maxSl = price - atr * 1.5; // hard floor: at least 1.5 ATR below

        if ("up".equals(ti.getSuperTrend()) && ti.getSuperTrendValue() != null
                && ti.getSuperTrendValue() > 0 && ti.getSuperTrendValue() < price * 0.99) {
            sl = Math.max(ti.getSuperTrendValue(), price - atr * atrMult);
            slReason = "SuperTrend(ATR" + fmt1(atrMult) + "倍)";
        }
        if (sl <= 0 && ti.getMa20() != null && price > ti.getMa20()) {
            sl = Math.max(ti.getMa20(), price - atr * atrMult);
            slReason = "MA20+ATR" + fmt1(atrMult) + "倍";
        }
        if (sl <= 0 && ti.getMa10() != null && price > ti.getMa10()) {
            sl = Math.max(ti.getMa10(), price - atr * atrMult);
            slReason = "MA10+ATR" + fmt1(atrMult) + "倍";
        }
        if (sl <= 0) {
            sl = price - atr * atrMult;
            slReason = "ATR" + fmt1(atrMult) + "倍止损(" + fmt2(atr) + "×" + fmt1(atrMult) + ")";
        }
        if (sl > maxSl) {
            sl = maxSl;
            slReason += "(保底下限)";
        }
        ts.setStopLoss(sl);
        ts.setStopLossReason(slReason);
        ts.setStopLossPercent(Math.round((sl / price - 1) * 1000.0) / 10.0);

        // === Take profit (R:R based) ===
        double stopDist = price - sl;
        double tp1 = price + stopDist * 2;
        String tp1Reason = "R:R=1:2";
        double tp2 = price + stopDist * 3;
        String tp2Reason = "R:R=1:3";

        if (ti.getBollinger() != null && ti.getBollinger().getUpper() > price
                && ti.getBollinger().getUpper() < tp1 * 0.95) {
            tp1 = ti.getBollinger().getUpper();
            tp1Reason = "布林上轨压力";
        }
        if (ti.getBollinger() != null && ti.getBollinger().getUpper() > price
                && ti.getBollinger().getUpper() < tp2 * 0.95) {
            tp2 = Math.max(tp2, ti.getBollinger().getUpper() + atr * 0.5);
            tp2Reason = "突破布林上轨";
        }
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

        // === Technical indicator levels ===
        if (ti.getMa5() != null) levels.add(new KeyLevel("MA5", ti.getMa5(), "support"));
        if (ti.getMa10() != null) levels.add(new KeyLevel("MA10", ti.getMa10(), "support"));
        if (ti.getMa20() != null) levels.add(new KeyLevel("MA20", ti.getMa20(), "support"));
        if (ti.getMa60() != null) levels.add(new KeyLevel("MA60(生命线)", ti.getMa60(), "support"));
        if (ti.getBollinger() != null) {
            levels.add(new KeyLevel("布林下轨", ti.getBollinger().getLower(), "support"));
            levels.add(new KeyLevel("布林中轨", ti.getBollinger().getMiddle(), "support"));
            levels.add(new KeyLevel("布林上轨", ti.getBollinger().getUpper(), "resistance"));
        }

        if (history != null && history.size() >= 10) {
            double price = history.get(history.size() - 1).getClosePrice();
            int lookback = Math.min(60, history.size());

            // Swing highs (local tops) as resistance
            List<Double> swingHighs = new ArrayList<>();
            for (int i = 3; i < lookback - 3; i++) {
                KLinePoint p = history.get(history.size() - 1 - i);
                double h = p.getHigh();
                // Price must be higher than 2 neighbors on each side
                if (h > history.get(history.size() - 1 - i - 1).getHigh()
                        && h > history.get(history.size() - 1 - i + 1).getHigh()
                        && h > history.get(history.size() - 1 - i - 2).getHigh()
                        && h > history.get(history.size() - 1 - i + 2).getHigh()
                        && h > price * 0.95) {
                    swingHighs.add(h);
                }
            }
            // Take top 3 distinct swing highs above current price
            swingHighs.sort(Collections.reverseOrder());
            int count = 0;
            for (double sh : swingHighs) {
                if (sh > price && count < 3) {
                    if (levels.stream().noneMatch(l -> Math.abs(l.getPrice() - sh) / price < 0.005)) {
                        levels.add(new KeyLevel("压力位", sh, "resistance"));
                        count++;
                    }
                }
            }

            // Swing lows (local bottoms) as support
            List<Double> swingLows = new ArrayList<>();
            for (int i = 3; i < lookback - 3; i++) {
                KLinePoint p = history.get(history.size() - 1 - i);
                double l = p.getLow();
                if (l < history.get(history.size() - 1 - i - 1).getLow()
                        && l < history.get(history.size() - 1 - i + 1).getLow()
                        && l < history.get(history.size() - 1 - i - 2).getLow()
                        && l < history.get(history.size() - 1 - i + 2).getLow()
                        && l < price * 1.05) {
                    swingLows.add(l);
                }
            }
            swingLows.sort(Double::compareTo);
            count = 0;
            for (double sl : swingLows) {
                if (sl < price && count < 3) {
                    if (levels.stream().noneMatch(l -> Math.abs(l.getPrice() - sl) / price < 0.005)) {
                        levels.add(new KeyLevel("支撑位", sl, "support"));
                        count++;
                    }
                }
            }

            // Psychological round numbers near current price
            for (double round : new double[]{100, 500, 1000, 1500, 2000, 2500, 3000, 3500, 4000, 5000, 10000}) {
                if (round < price * 0.95 || round > price * 1.05) continue;
                if (levels.stream().anyMatch(l -> Math.abs(l.getPrice() - round) / price < 0.005)) continue;
                String label = "整数关口";
                if (round <= round) { /* all round numbers are psychological */ }
                levels.add(new KeyLevel(label, round, round <= price ? "support" : "resistance"));
            }
        }

        // Recent 20-day high/low (short-term reference)
        if (history != null && history.size() >= 20) {
            List<KLinePoint> recent = history.subList(history.size() - 20, history.size());
            double high20 = recent.stream().mapToDouble(KLinePoint::getHigh).max().orElse(0);
            double low20 = recent.stream().mapToDouble(KLinePoint::getLow).min().orElse(0);
            if (levels.stream().noneMatch(l -> Math.abs(l.getPrice() - high20) < 0.5))
                levels.add(new KeyLevel("20日高点", high20, "resistance"));
            if (levels.stream().noneMatch(l -> Math.abs(l.getPrice() - low20) < 0.5))
                levels.add(new KeyLevel("20日低点", low20, "support"));
        }

        List<KeyLevel> supports = levels.stream()
                .filter(l -> "support".equals(l.getType()))
                .sorted((a, b) -> Double.compare(b.getPrice(), a.getPrice()))
                .collect(Collectors.toList());
        List<KeyLevel> resistances = levels.stream()
                .filter(l -> "resistance".equals(l.getType()))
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

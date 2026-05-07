package com.example.stock.service;

import com.example.stock.model.DailyRecommendation;
import com.example.stock.model.DailyRecommendation.IndicatorsSummary;
import com.example.stock.model.DailyRecommendation.ReasonDetail;
import com.example.stock.model.DailyRecommendation.TradeLogic;
import com.example.stock.model.KLinePoint;
import com.example.stock.model.RealTimeQuote;
import com.example.stock.model.TechnicalIndicators;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Service
public class DailyRecommendationService {

    private static final Logger log = LoggerFactory.getLogger(DailyRecommendationService.class);

    @Autowired
    private HistoryFetcherService historyFetcher;

    @Autowired
    private TechnicalIndicatorService indicatorService;

    @Autowired
    private QuoteFetcherService quoteFetcher;

    private final ExecutorService executor = Executors.newFixedThreadPool(6);

    private volatile List<DailyRecommendation> cached = null;
    private volatile long cacheTime = 0;
    private static final long CACHE_TTL_MS = 180_000; // 3 min

    public List<DailyRecommendation> getDailyRecommendation() {
        if (cached != null && System.currentTimeMillis() - cacheTime < CACHE_TTL_MS) {
            return cached;
        }

        try {
            List<DailyRecommendation> result = computeTop(StockPool.CANDIDATES, 3);
            if (!result.isEmpty()) {
                cached = result;
                cacheTime = System.currentTimeMillis();
                return result;
            }
            if (cached != null) return cached;
            return List.of();
        } catch (Exception e) {
            log.warn("Daily recommendation failed: {}", e.getMessage());
            if (cached != null) return cached;
            return List.of();
        }
    }

    private List<DailyRecommendation> computeTop(List<StockPool.StockInfo> candidates, int n) {
        List<CompletableFuture<ScoredStock>> futures = candidates.stream()
                .map(c -> CompletableFuture.supplyAsync(() -> scoreStock(c), executor))
                .collect(Collectors.toList());

        List<ScoredStock> scored = futures.stream()
                .map(f -> {
                    try { return f.get(10, TimeUnit.SECONDS); }
                    catch (Exception e) { return null; }
                })
                .filter(Objects::nonNull)
                .filter(s -> s.score >= 40) // minimum threshold
                .sorted((a, b) -> Integer.compare(b.score, a.score))
                .collect(Collectors.toList());

        if (scored.isEmpty()) return List.of();

        return scored.stream()
                .limit(n)
                .map(this::buildRecommendation)
                .collect(Collectors.toList());
    }

    private ScoredStock scoreStock(StockPool.StockInfo info) {
        try {
            String fullCode = resolveCode(info.code);

            RealTimeQuote quote;
            double currentPrice = 0, changePercent = 0;
            try {
                quote = quoteFetcher.fetchQuote(fullCode);
                currentPrice = quote.getCurrentPrice();
                changePercent = quote.getChangePercent();
            } catch (Exception e) {
                return null;
            }

            List<KLinePoint> history = historyFetcher.fetchKLines(fullCode, 60);
            TechnicalIndicators ti = indicatorService.compute(history);

            if (currentPrice <= 0) return null;

            int score = computeComprehensiveScore(currentPrice, quote, ti, history);
            if (score < 40) return null;

            ScoredStock s = new ScoredStock();
            s.code = fullCode;
            s.name = info.name;
            s.currentPrice = currentPrice;
            s.changePercent = changePercent;
            s.score = score;
            s.quote = quote;
            s.ti = ti;
            s.history = history;
            s.scoreBreakdown = computeBreakdown(currentPrice, quote, ti);
            return s;
        } catch (Exception e) {
            return null;
        }
    }

    private int computeComprehensiveScore(double price, RealTimeQuote quote,
                                          TechnicalIndicators ti, List<KLinePoint> history) {
        int score = 0;

        // === Trend (30pts - lowered from 35) ===
        String arr = ti.getMaArrangement();
        if ("多头排列".equals(arr)) score += 18;
        else if ("均线粘合".equals(arr)) score += 8;

        if (ti.getMa20() != null && price > ti.getMa20()) score += 5;
        if (ti.getMa60() != null && price > ti.getMa60()) score += 5;
        if (ti.getMa5() != null && ti.getMa10() != null && ti.getMa5() > ti.getMa10()) score += 3;

        // === Momentum (22pts - reduced from ~30 to avoid duplicate EMA/MACD scoring) ===
        if (ti.getMacd() != null) {
            if (ti.getMacd().getDif() > ti.getMacd().getDea()) score += 8;
            if (ti.getMacd().getHistogram() > 0) score += 4;
            if (history.size() >= 27 && ti.getMacd().getHistogram() > 0) {
                score += 3;
            }
        }
        if (ti.getEma12() != null && ti.getEma26() != null) {
            if (ti.getEma12() > ti.getEma26()) score += 4; // was 8 - reduced to avoid duplication with MACD
            if (ti.isEmaGoldenCross()) score += 4; // was 7 - reduced
        }

        // === Signal (16pts) ===
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() >= 30 && ti.getRsi6() < 60) score += 5;
            else if (ti.getRsi6() >= 60 && ti.getRsi6() < 70) score += 3; // tightened upper bound
        }
        if (ti.getKdj() != null) {
            double k = ti.getKdj().getK();
            double d = ti.getKdj().getD();
            double j = ti.getKdj().getJ();
            if (k > d) score += 4;
            if (j > 0 && j < 80) score += 3;
        }
        if (ti.getCci20() != null && ti.getCci20() > -100 && ti.getCci20() < 100) {
            if (ti.getCci20() > 0) score += 4;
        }

        // === Volume (15pts) ===
        double volRatio = quote.getVolumeRatio();
        if (volRatio >= 1.5) score += 6;
        else if (volRatio >= 1.0) score += 3;
        if (ti.getObvTrend() != null && "rising".equals(ti.getObvTrend())) {
            score += 5;
        }
        if (ti.getVolumeMa5() != null && ti.getVolumeMa5() > 0) {
            double vr = quote.getVolume() / ti.getVolumeMa5();
            if (vr > 1.2) score += 4;
        }

        // === SuperTrend + WR (10pts) ===
        if ("up".equals(ti.getSuperTrend())) score += 6;
        if (ti.getWr10() != null && ti.getWr10() > 50 && ti.getWr10() <= 90) score += 4;

        // === Risk Adjustments (penalties) ===

        // 1. Overbought penalties
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() >= 75) score -= 10;
            else if (ti.getRsi6() >= 70) score -= 6;
        }
        if (ti.getKdj() != null && ti.getKdj().getJ() > 100) score -= 8;
        if (ti.getCci20() != null && ti.getCci20() > 100) score -= 5;
        if (ti.getWr10() != null && ti.getWr10() < 20) score -= 4;

        // 2. RSI bearish divergence: price higher high but RSI lower high → weakening momentum
        if (ti.isRsiBearishDivergence()) score -= 10;

        // 3. Recent run-up penalty: stock has run too far too fast
        if (ti.getRecentRunUp20() != null) {
            double runUp = ti.getRecentRunUp20();
            if (runUp > 30) score -= 12;
            else if (runUp > 20) score -= 7;
            else if (runUp > 15) score -= 4;
        }

        return Math.max(score, 0); // floor at 0 for safety
    }

    private Map<String, Integer> computeBreakdown(double price, RealTimeQuote quote,
                                                  TechnicalIndicators ti) {
        Map<String, Integer> bd = new LinkedHashMap<>();
        int trend = 0, momentum = 0, signal = 0, volume = 0, other = 0, riskPenalty = 0;

        String arr = ti.getMaArrangement();
        if ("多头排列".equals(arr)) trend += 18;
        else if ("均线粘合".equals(arr)) trend += 8;
        if (ti.getMa20() != null && price > ti.getMa20()) trend += 5;
        if (ti.getMa60() != null && price > ti.getMa60()) trend += 5;
        if (ti.getMa5() != null && ti.getMa10() != null && ti.getMa5() > ti.getMa10()) trend += 3;

        if (ti.getMacd() != null) {
            if (ti.getMacd().getDif() > ti.getMacd().getDea()) momentum += 8;
            if (ti.getMacd().getHistogram() > 0) momentum += 7;
        }
        if (ti.getEma12() != null && ti.getEma26() != null) {
            if (ti.getEma12() > ti.getEma26()) momentum += 4;
            if (ti.isEmaGoldenCross()) momentum += 4;
        }

        if (ti.getRsi6() != null) {
            if (ti.getRsi6() >= 30 && ti.getRsi6() < 60) signal += 5;
            else if (ti.getRsi6() >= 60 && ti.getRsi6() < 70) signal += 3;
        }
        if (ti.getKdj() != null) {
            if (ti.getKdj().getK() > ti.getKdj().getD()) signal += 4;
            if (ti.getKdj().getJ() > 0 && ti.getKdj().getJ() < 80) signal += 3;
        }
        if (ti.getCci20() != null && ti.getCci20() > 0) signal += 4;

        double volRatio = quote.getVolumeRatio();
        if (volRatio >= 1.5) volume += 6;
        else if (volRatio >= 1.0) volume += 3;
        if ("rising".equals(ti.getObvTrend())) volume += 5;

        if ("up".equals(ti.getSuperTrend())) other += 6;
        if (ti.getWr10() != null && ti.getWr10() > 50 && ti.getWr10() <= 90) other += 4;

        // Risk penalties
        int totalPenalty = 0;
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() >= 75) totalPenalty += 10;
            else if (ti.getRsi6() >= 70) totalPenalty += 6;
        }
        if (ti.getKdj() != null && ti.getKdj().getJ() > 100) totalPenalty += 8;
        if (ti.getCci20() != null && ti.getCci20() > 100) totalPenalty += 5;
        if (ti.getWr10() != null && ti.getWr10() < 20) totalPenalty += 4;
        if (ti.isRsiBearishDivergence()) totalPenalty += 10;
        if (ti.getRecentRunUp20() != null) {
            double runUp = ti.getRecentRunUp20();
            if (runUp > 30) totalPenalty += 12;
            else if (runUp > 20) totalPenalty += 7;
            else if (runUp > 15) totalPenalty += 4;
        }
        riskPenalty = totalPenalty;

        bd.put("趋势", trend);
        bd.put("动量", momentum);
        bd.put("信号", signal);
        bd.put("量能", volume);
        bd.put("其他", other);
        bd.put("风控", -riskPenalty);
        return bd;
    }

    private DailyRecommendation buildRecommendation(ScoredStock s) {
        DailyRecommendation rec = new DailyRecommendation();
        rec.setCode(s.code);
        rec.setName(s.name);
        rec.setCurrentPrice(s.currentPrice);
        rec.setChangePercent(s.changePercent);
        rec.setTotalScore(s.score);

        // Rating
        if (s.score >= 80) rec.setRating("强烈推荐");
        else if (s.score >= 65) rec.setRating("推荐");
        else if (s.score >= 50) rec.setRating("关注");
        else rec.setRating("观望");

        // Risk level
        rec.setRiskLevel(determineRiskLevel(s.quote, s.ti));

        // Trend assessment
        rec.setTrendAssessment(determineTrendAssessment(s.ti));

        // Reasons
        rec.setReasons(generateReasons(s));

        // Trade logic
        rec.setTradeLogic(generateTradeLogic(s));

        // Indicators summary
        rec.setIndicatorsSummary(buildSummary(s));

        return rec;
    }

    private String determineRiskLevel(RealTimeQuote quote, TechnicalIndicators ti) {
        double ampl = quote.getAmplitude();
        double turnover = quote.getTurnoverRate();
        if (ampl > 8 || turnover > 15) return "高";
        if (ampl > 5 || turnover > 8) return "中";
        return "低";
    }

    private String determineTrendAssessment(TechnicalIndicators ti) {
        String arr = ti.getMaArrangement();
        if ("多头排列".equals(arr)) {
            if (ti.getMa60() != null && ti.getMa20() != null && ti.getMa20() > ti.getMa60()) {
                return "中长期多头趋势，均线多头排列，上升通道完好";
            }
            return "短期多头趋势，均线初步多头排列";
        }
        if ("均线粘合".equals(arr)) {
            return "均线粘合，处于变盘节点，方向选择中";
        }
        if (ti.getEma12() != null && ti.getEma26() != null && ti.getEma12() > ti.getEma26()) {
            return "短期偏多，EMA12在EMA26之上，但中长期均线尚未走好";
        }
        if (ti.isPriceAboveMa60()) {
            return "价格在MA60之上，中期趋势偏多，MA排列有待改善";
        }
        return "趋势尚不明朗，需等待进一步确认";
    }

    private List<ReasonDetail> generateReasons(ScoredStock s) {
        List<ReasonDetail> reasons = new ArrayList<>();
        TechnicalIndicators ti = s.ti;
        double price = s.currentPrice;
        RealTimeQuote quote = s.quote;

        // Trend category
        String arr = ti.getMaArrangement();
        if ("多头排列".equals(arr)) {
            reasons.add(new ReasonDetail("趋势", "MA排列",
                    "均线多头排列（MA5>MA10>MA20），上升趋势确认", 5));
        } else if ("均线粘合".equals(arr)) {
            reasons.add(new ReasonDetail("趋势", "MA排列",
                    "均线粘合，变盘信号向上突破概率较大", 3));
        }
        if (ti.getMa20() != null && price > ti.getMa20()) {
            double pct = (price / ti.getMa20() - 1) * 100;
            reasons.add(new ReasonDetail("趋势", "MA20",
                    "价格在MA20之上（+" + String.format("%.1f", pct) + "%），中期趋势偏多", 4));
        }
        if (ti.getMa60() != null && price > ti.getMa60()) {
            reasons.add(new ReasonDetail("趋势", "MA60",
                    "价格在MA60(生命线)之上，中期安全边际较高", 5));
        }
        if (ti.getMa5() != null && ti.getMa10() != null && ti.getMa5() > ti.getMa10()) {
            reasons.add(new ReasonDetail("趋势", "MA交叉",
                    "MA5在MA10之上，短期均线多头排列", 3));
        }

        // Momentum category
        if (ti.getMacd() != null) {
            double dif = ti.getMacd().getDif();
            double dea = ti.getMacd().getDea();
            double hist = ti.getMacd().getHistogram();
            if (dif > dea && hist > 0) {
                reasons.add(new ReasonDetail("动量", "MACD",
                        "MACD金叉状态，DIF(" + fmt2(dif) + ")>DEA(" + fmt2(dea) + ")，红柱放大", 5));
            } else if (dif > dea) {
                reasons.add(new ReasonDetail("动量", "MACD",
                        "MACD DIF在DEA之上，偏多运行", 3));
            }
        }
        if (ti.isEmaGoldenCross()) {
            reasons.add(new ReasonDetail("动量", "EMA",
                    "EMA12上穿EMA26形成金叉，中期做多信号", 5));
        } else if (ti.getEma12() != null && ti.getEma26() != null && ti.getEma12() > ti.getEma26()) {
            double diff = ti.getEma12() - ti.getEma26();
            reasons.add(new ReasonDetail("动量", "EMA",
                    "EMA12(" + fmt2(ti.getEma12()) + ")>EMA26(" + fmt2(ti.getEma26()) + ")，差值" + fmt2(diff) + "，动能偏多", 4));
        }

        // Signal category
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() >= 30 && ti.getRsi6() < 60) {
                reasons.add(new ReasonDetail("超买超卖", "RSI",
                        "RSI(6)=" + fmt2(ti.getRsi6()) + "，中性偏强，既未超买也未超卖", 3));
            } else if (ti.getRsi6() < 30) {
                reasons.add(new ReasonDetail("超买超卖", "RSI",
                        "RSI(6)=" + fmt2(ti.getRsi6()) + "<30，超卖区，反弹概率较大", 4));
            }
        }
        if (ti.getWr10() != null && ti.getRsi6() != null) {
            if (ti.getRsi6() < 20 && ti.getWr10() > 80) {
                reasons.add(new ReasonDetail("超买超卖", "WR+RSI",
                        "RSI(" + fmt2(ti.getRsi6()) + ")<20 且 WR(" + fmt2(ti.getWr10()) + ")>80，极度超卖共振", 5));
            }
        }
        if (ti.getCci20() != null && ti.getCci20() < -100) {
            reasons.add(new ReasonDetail("超买超卖", "CCI",
                    "CCI(" + fmt2(ti.getCci20()) + ")<-100，超卖区，关注反弹机会", 4));
        } else if (ti.getCci20() != null && ti.getCci20() > 0 && ti.getCci20() < 100) {
            reasons.add(new ReasonDetail("超买超卖", "CCI",
                    "CCI(" + fmt2(ti.getCci20()) + ")>0，偏强运行", 2));
        }
        if (ti.getKdj() != null) {
            double k = ti.getKdj().getK();
            double d = ti.getKdj().getD();
            if (k > d) {
                reasons.add(new ReasonDetail("信号", "KDJ",
                        "KDJ金叉，K(" + fmt2(k) + ")>D(" + fmt2(d) + ")，短线偏多", 3));
            }
        }

        // SuperTrend
        if ("up".equals(ti.getSuperTrend())) {
            reasons.add(new ReasonDetail("信号", "SuperTrend",
                    "SuperTrend趋势向上，自动跟踪止损保护", 4));
        }

        // Volume category
        double volRatio = quote.getVolumeRatio();
        if (volRatio >= 1.5) {
            reasons.add(new ReasonDetail("量能", "量比",
                    "量比" + String.format("%.2f", volRatio) + "，放量明显，资金活跃", 4));
        } else if (volRatio >= 1.0) {
            reasons.add(new ReasonDetail("量能", "量比",
                    "量比" + String.format("%.2f", volRatio) + "，量能配合正常", 2));
        }
        if ("rising".equals(ti.getObvTrend())) {
            reasons.add(new ReasonDetail("量能", "OBV",
                    "OBV趋势向上，量能支持上涨", 3));
        }

        // Buy signal
        if (ti.isMaGoldenCross()) {
            reasons.add(new ReasonDetail("信号", "MA金叉",
                    "MA5上穿MA20，中期金叉信号", 5));
        }
        if (s.isPriceAboveMa60AndEmaBullish()) {
            reasons.add(new ReasonDetail("环境", "做多环境",
                    "价格在MA60之上 + EMA多头，符合做多环境", 5));
        }

        return reasons;
    }

    private TradeLogic generateTradeLogic(ScoredStock s) {
        TechnicalIndicators ti = s.ti;
        double price = s.currentPrice;
        RealTimeQuote quote = s.quote;

        TradeLogic logic = new TradeLogic();

        // Entry conditions
        List<String> entries = new ArrayList<>();
        if (ti.getMa5() != null && price > ti.getMa5()) {
            entries.add("当前价格在MA5(" + fmt2(ti.getMa5()) + ")之上，回踩MA5不破可介入");
        } else if (ti.getMa5() != null) {
            entries.add("等待价格站上MA5(" + fmt2(ti.getMa5()) + ")后再介入");
        }
        if (ti.getMa20() != null) {
            entries.add("MA20(" + fmt2(ti.getMa20()) + ")为中期支撑，回踩确认后加仓");
        }
        if (ti.getBollinger() != null) {
            entries.add("布林中轨(" + fmt2(ti.getBollinger().getMiddle()) + ")附近为理想入场点");
        }
        if (ti.getVolumeMa5() != null) {
            entries.add("当日成交量高于量MA5(" + String.format("%.0f", ti.getVolumeMa5()) + "手)时确认放量");
        }
        logic.setEntryConditions(entries);

        // Stop loss
        double stopPrice = 0;
        String stopReason;
        if ("up".equals(ti.getSuperTrend()) && ti.getSuperTrendValue() != null && ti.getSuperTrendValue() > 0) {
            // SuperTrend upper band as trailing stop
            stopPrice = ti.getSuperTrendValue();
            stopReason = "SuperTrend跟踪止损位 " + fmt2(stopPrice);
        } else if (ti.getMa20() != null) {
            // MA20 as stop
            stopPrice = ti.getMa20() * 0.98; // 2% below MA20
            stopReason = "MA20(" + fmt2(ti.getMa20()) + ") 下方2%，约 " + fmt2(stopPrice);
        } else if (ti.getMa5() != null) {
            stopPrice = ti.getMa5() * 0.95;
            stopReason = "MA5(" + fmt2(ti.getMa5()) + ") 下方5%，约 " + fmt2(stopPrice);
        } else {
            stopPrice = price * 0.95;
            stopReason = "入场价下方5%，约 " + fmt2(stopPrice);
        }
        logic.setStopLoss(stopReason);
        logic.setStopLossPrice(Math.round(stopPrice * 100.0) / 100.0);

        // Take profit
        double tp1Price = price * 1.08;
        double tp2Price = price * 1.15;
        logic.setTakeProfitFirst("第一目标位：+8%，约 " + fmt2(tp1Price));
        logic.setTakeProfitFirstPrice(Math.round(tp1Price * 100.0) / 100.0);
        logic.setTakeProfitSecond("第二目标位：+15%，约 " + fmt2(tp2Price));
        logic.setTakeProfitSecondPrice(Math.round(tp2Price * 100.0) / 100.0);

        // Exit conditions
        List<String> exits = new ArrayList<>();
        exits.add("MACD死叉或DIF跌破DEA，趋势转弱");
        exits.add("价格跌破MA20(" + fmt2(ti.getMa20()) + ")，中期趋势破坏");
        exits.add("SuperTrend转向下跌，趋势结束");
        if (ti.getRsi6() != null) {
            exits.add("RSI(6)>80 超买区，减仓锁定利润");
        }
        if (ti.getKdj() != null) {
            exits.add("KDJ死叉（K跌破D）且J>80，短线见顶信号");
        }
        logic.setExitConditions(exits);

        return logic;
    }

    private IndicatorsSummary buildSummary(ScoredStock s) {
        TechnicalIndicators ti = s.ti;
        RealTimeQuote quote = s.quote;

        IndicatorsSummary summary = new IndicatorsSummary();
        summary.setMaArrangement(ti.getMaArrangement());
        summary.setRsi6(ti.getRsi6());
        summary.setVolumeRatio(quote.getVolumeRatio());
        summary.setTurnoverRate(quote.getTurnoverRate());
        summary.setAmplitude(quote.getAmplitude());
        summary.setSuperTrend(ti.getSuperTrend());

        if (ti.getMacd() != null) {
            double hist = ti.getMacd().getHistogram();
            boolean bull = ti.getMacd().getDif() > ti.getMacd().getDea();
            if (hist > 0 && bull) summary.setMacdStatus("金叉");
            else if (hist < 0 && !bull) summary.setMacdStatus("死叉");
            else if (hist > 0) summary.setMacdStatus("红柱");
            else summary.setMacdStatus("绿柱");
        }
        return summary;
    }

    private String resolveCode(String rawCode) {
        if (rawCode.startsWith("6")) return "sh" + rawCode;
        return "sz" + rawCode;
    }

    private String fmt2(double v) {
        return String.format("%.2f", v);
    }

    // --- Internal classes ---

    private static class ScoredStock {
        String code;
        String name;
        double currentPrice;
        double changePercent;
        int score;
        RealTimeQuote quote;
        TechnicalIndicators ti;
        List<KLinePoint> history;
        Map<String, Integer> scoreBreakdown;

        boolean isPriceAboveMa60AndEmaBullish() {
            return ti.isPriceAboveMa60()
                    && ti.getEma12() != null && ti.getEma26() != null
                    && ti.getEma12() > ti.getEma26();
        }
    }

}

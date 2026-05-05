package com.example.stock.service;

import com.example.stock.model.KLinePoint;
import com.example.stock.model.RealTimeQuote;
import com.example.stock.model.TechnicalIndicators;
import com.example.stock.model.TrendRankingItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Service
public class StockRankingService {

    private static final Logger log = LoggerFactory.getLogger(StockRankingService.class);

    @Autowired
    private HistoryFetcherService historyFetcher;

    @Autowired
    private TechnicalIndicatorService indicatorService;

    @Autowired
    private QuoteFetcherService quoteFetcher;

    private final ExecutorService executor = Executors.newFixedThreadPool(6);

    private volatile List<TrendRankingItem> cachedRanking = null;
    private volatile long cacheTime = 0;
    private static final long CACHE_TTL_MS = 120_000; // 2 min

    public List<TrendRankingItem> getTrendRanking(int limit) {
        if (cachedRanking != null && System.currentTimeMillis() - cacheTime < CACHE_TTL_MS) {
            return cachedRanking;
        }

        try {
            List<TrendRankingItem> results = scoreInParallel(CANDIDATE_STOCKS);
            if (!results.isEmpty()) {
                // Return top results
                List<TrendRankingItem> top = results.size() > limit ? results.subList(0, limit) : results;
                cachedRanking = top;
                cacheTime = System.currentTimeMillis();
                return top;
            }
            if (cachedRanking != null) return cachedRanking;
            return List.of();
        } catch (Exception e) {
            log.warn("Ranking failed: {}", e.getMessage());
            if (cachedRanking != null) return cachedRanking;
            return List.of();
        }
    }

    private List<TrendRankingItem> scoreInParallel(List<StockInfo> candidates) {
        List<CompletableFuture<TrendRankingItem>> futures = candidates.stream()
                .map(c -> CompletableFuture.supplyAsync(() -> scoreStock(c), executor))
                .collect(Collectors.toList());

        return futures.stream()
                .map(f -> {
                    try { return f.get(10, TimeUnit.SECONDS); }
                    catch (Exception e) { return null; }
                })
                .filter(Objects::nonNull)
                .filter(item -> item.getScore() > 0)
                .sorted((a, b) -> Integer.compare(b.getScore(), a.getScore()))
                .collect(Collectors.toList());
    }

    private TrendRankingItem scoreStock(StockInfo info) {
        try {
            String fullCode = resolveCode(info.code);

            double currentPrice = 0, changePercent = 0;
            try {
                RealTimeQuote quote = quoteFetcher.fetchQuote(fullCode);
                currentPrice = quote.getCurrentPrice();
                changePercent = quote.getChangePercent();
            } catch (Exception ignored) {}

            List<KLinePoint> history = historyFetcher.fetchKLines(fullCode, 60);
            TechnicalIndicators ti = indicatorService.compute(history);

            int score = computeTrendScore(currentPrice, ti);

            TrendRankingItem item = new TrendRankingItem();
            item.setCode(fullCode);
            item.setName(info.name);
            item.setScore(score);
            item.setCurrentPrice(currentPrice);
            item.setChangePercent(changePercent);
            item.setMaArrangement(ti.getMaArrangement());
            item.setRsi6(ti.getRsi6());

            if (ti.getMacd() != null) {
                double hist = ti.getMacd().getHistogram();
                boolean bull = ti.getMacd().getDif() > ti.getMacd().getDea();
                if (hist > 0 && bull) item.setMacdStatus("金叉");
                else if (hist < 0 && !bull) item.setMacdStatus("死叉");
                else if (hist > 0) item.setMacdStatus("红柱");
                else item.setMacdStatus("绿柱");
            }
            return item;
        } catch (Exception e) {
            return null;
        }
    }

    private int computeTrendScore(double price, TechnicalIndicators ti) {
        int score = 0;
        if ("多头排列".equals(ti.getMaArrangement())) score += 25;
        else if ("均线粘合".equals(ti.getMaArrangement())) score += 5;

        if (price > 0) {
            if (ti.getMa5() != null && price > ti.getMa5()) score += 5;
            if (ti.getMa10() != null && price > ti.getMa10()) score += 5;
            if (ti.getMa20() != null && price > ti.getMa20()) score += 10;
        }
        if (ti.getMacd() != null) {
            if (ti.getMacd().getHistogram() > 0) score += 10;
            if (ti.getMacd().getDif() > ti.getMacd().getDea()) score += 10;
        }
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() > 50 && ti.getRsi6() < 70) score += 10;
            else if (ti.getRsi6() >= 70) score += 5;
        }
        if (ti.getKdj() != null && ti.getKdj().getK() > ti.getKdj().getD()) score += 5;
        if (ti.isMaGoldenCross()) score += 5;
        return score;
    }

    // ===== Short-term Buy Ranking =====
    private volatile List<TrendRankingItem> cachedBuyRanking = null;
    private volatile long buyCacheTime = 0;
    private static final long BUY_CACHE_TTL_MS = 60_000; // 1 min

    public List<TrendRankingItem> getShortTermBuyRanking(int limit) {
        if (cachedBuyRanking != null && System.currentTimeMillis() - buyCacheTime < BUY_CACHE_TTL_MS) {
            return cachedBuyRanking;
        }

        try {
            List<TrendRankingItem> results = scoreBuyInParallel(CANDIDATE_STOCKS);
            if (!results.isEmpty()) {
                List<TrendRankingItem> top = results.size() > limit ? results.subList(0, limit) : results;
                cachedBuyRanking = top;
                buyCacheTime = System.currentTimeMillis();
                return top;
            }
            if (cachedBuyRanking != null) return cachedBuyRanking;
            return List.of();
        } catch (Exception e) {
            log.warn("Short-term buy ranking failed: {}", e.getMessage());
            if (cachedBuyRanking != null) return cachedBuyRanking;
            return List.of();
        }
    }

    private List<TrendRankingItem> scoreBuyInParallel(List<StockInfo> candidates) {
        List<CompletableFuture<TrendRankingItem>> futures = candidates.stream()
                .map(c -> CompletableFuture.supplyAsync(() -> scoreStockShortTerm(c), executor))
                .collect(Collectors.toList());

        return futures.stream()
                .map(f -> {
                    try { return f.get(10, TimeUnit.SECONDS); }
                    catch (Exception e) { return null; }
                })
                .filter(Objects::nonNull)
                .filter(item -> item.getScore() > 0)
                .sorted((a, b) -> Integer.compare(b.getScore(), a.getScore()))
                .collect(Collectors.toList());
    }

    private TrendRankingItem scoreStockShortTerm(StockInfo info) {
        try {
            String fullCode = resolveCode(info.code);

            RealTimeQuote quote = quoteFetcher.fetchQuote(fullCode);
            double currentPrice = quote.getCurrentPrice();
            double changePercent = quote.getChangePercent();

            List<KLinePoint> history = historyFetcher.fetchKLines(fullCode, 60);
            TechnicalIndicators ti = indicatorService.compute(history);

            int score = computeShortTermBuyScore(currentPrice, quote, ti);

            TrendRankingItem item = new TrendRankingItem();
            item.setCode(fullCode);
            item.setName(info.name);
            item.setScore(score);
            item.setCurrentPrice(currentPrice);
            item.setChangePercent(changePercent);
            item.setMaArrangement(ti.getMaArrangement());
            item.setRsi6(ti.getRsi6());
            item.setVolumeRatio(quote.getVolumeRatio());
            item.setTurnoverRate(quote.getTurnoverRate());
            item.setAmplitude(quote.getAmplitude());

            // MACD status
            if (ti.getMacd() != null) {
                double hist = ti.getMacd().getHistogram();
                boolean bull = ti.getMacd().getDif() > ti.getMacd().getDea();
                if (hist > 0 && bull) item.setMacdStatus("金叉");
                else if (hist < 0 && !bull) item.setMacdStatus("死叉");
                else if (hist > 0) item.setMacdStatus("红柱");
                else item.setMacdStatus("绿柱");
            }

            // KDJ status
            if (ti.getKdj() != null) {
                double k = ti.getKdj().getK();
                double d = ti.getKdj().getD();
                double j = ti.getKdj().getJ();
                if (k > d && j > 0) item.setKdjStatus("金叉");
                else if (k < d && j < 100) item.setKdjStatus("死叉");
                else item.setKdjStatus("--");
            }

            return item;
        } catch (Exception e) {
            return null;
        }
    }

    private int computeShortTermBuyScore(double price, RealTimeQuote quote, TechnicalIndicators ti) {
        int score = 0;
        double changePct = quote.getChangePercent();

        // 1. Daily gain
        if (changePct >= 9.8) score += 40;
        else if (changePct >= 5) score += 30;
        else if (changePct >= 3) score += 20;
        else if (changePct >= 1) score += 10;

        // 2. Volume ratio (放量)
        double volRatio = quote.getVolumeRatio();
        if (volRatio >= 3) score += 25;
        else if (volRatio >= 2) score += 20;
        else if (volRatio >= 1.5) score += 10;
        else if (volRatio >= 1) score += 5;

        // 3. Price above MA5
        if (ti.getMa5() != null && price > ti.getMa5()) {
            score += 15;
            double pctAboveMa5 = (price / ti.getMa5() - 1) * 100;
            if (pctAboveMa5 > 2) score += 10;
        }

        // 4. MA5 > MA10 short-term bullish
        if (ti.getMa5() != null && ti.getMa10() != null && ti.getMa5() > ti.getMa10()) {
            score += 10;
        }

        // 5. MACD
        if (ti.getMacd() != null) {
            if (ti.getMacd().getDif() > ti.getMacd().getDea()) {
                score += 15;
                if (ti.getMacd().getHistogram() > 0) score += 5;
            }
        }

        // 6. KDJ
        if (ti.getKdj() != null) {
            if (ti.getKdj().getK() > ti.getKdj().getD()) score += 10;
            if (ti.getKdj().getJ() < 20) score += 10;
            if (ti.getKdj().getJ() > 100) score -= 10;
        }

        // 7. RSI
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() >= 30 && ti.getRsi6() < 60) score += 10;
            else if (ti.getRsi6() >= 60 && ti.getRsi6() < 75) score += 5;
            else if (ti.getRsi6() >= 75) score -= 5;
            else if (ti.getRsi6() < 20) score += 5;
        }

        // 8. Turnover rate (换手率)
        double turnover = quote.getTurnoverRate();
        if (turnover >= 5) score += 15;
        else if (turnover >= 3) score += 10;
        else if (turnover >= 1) score += 5;

        // 9. Amplitude (振幅)
        double ampl = quote.getAmplitude();
        if (ampl >= 5) score += 10;
        else if (ampl >= 3) score += 5;

        return score;
    }

    // ===== Day Trade (Buy Today, Sell Tomorrow) Ranking =====
    private volatile List<TrendRankingItem> cachedDayTradeRanking = null;
    private volatile long dayTradeCacheTime = 0;
    private static final long DAY_TRADE_CACHE_TTL_MS = 60_000;

    public List<TrendRankingItem> getDayTradeRanking(int limit) {
        if (cachedDayTradeRanking != null && System.currentTimeMillis() - dayTradeCacheTime < DAY_TRADE_CACHE_TTL_MS) {
            return cachedDayTradeRanking;
        }
        try {
            List<TrendRankingItem> results = scoreDayTradeInParallel(CANDIDATE_STOCKS);
            if (!results.isEmpty()) {
                List<TrendRankingItem> top = results.size() > limit ? results.subList(0, limit) : results;
                cachedDayTradeRanking = top;
                dayTradeCacheTime = System.currentTimeMillis();
                return top;
            }
            if (cachedDayTradeRanking != null) return cachedDayTradeRanking;
            return List.of();
        } catch (Exception e) {
            log.warn("Day trade ranking failed: {}", e.getMessage());
            if (cachedDayTradeRanking != null) return cachedDayTradeRanking;
            return List.of();
        }
    }

    private List<TrendRankingItem> scoreDayTradeInParallel(List<StockInfo> candidates) {
        List<CompletableFuture<TrendRankingItem>> futures = candidates.stream()
                .map(c -> CompletableFuture.supplyAsync(() -> scoreStockDayTrade(c), executor))
                .collect(Collectors.toList());

        return futures.stream()
                .map(f -> {
                    try { return f.get(10, TimeUnit.SECONDS); }
                    catch (Exception e) { return null; }
                })
                .filter(Objects::nonNull)
                .filter(item -> item.getScore() > 0)
                .sorted((a, b) -> Integer.compare(b.getScore(), a.getScore()))
                .collect(Collectors.toList());
    }

    private TrendRankingItem scoreStockDayTrade(StockInfo info) {
        try {
            String fullCode = resolveCode(info.code);

            RealTimeQuote quote = quoteFetcher.fetchQuote(fullCode);
            double currentPrice = quote.getCurrentPrice();
            double changePercent = quote.getChangePercent();

            List<KLinePoint> history = historyFetcher.fetchKLines(fullCode, 60);
            TechnicalIndicators ti = indicatorService.compute(history);

            int score = computeDayTradeScore(currentPrice, quote, ti, history);

            TrendRankingItem item = new TrendRankingItem();
            item.setCode(fullCode);
            item.setName(info.name);
            item.setScore(score);
            item.setCurrentPrice(currentPrice);
            item.setChangePercent(changePercent);
            item.setMaArrangement(ti.getMaArrangement());
            item.setRsi6(ti.getRsi6());
            item.setVolumeRatio(quote.getVolumeRatio());
            item.setTurnoverRate(quote.getTurnoverRate());
            item.setAmplitude(quote.getAmplitude());

            // Yesterday's change
            if (history.size() >= 2) {
                item.setYesterdayChange(history.get(history.size() - 2).getChangePercent());
            }

            // MACD status
            if (ti.getMacd() != null) {
                double hist = ti.getMacd().getHistogram();
                boolean bull = ti.getMacd().getDif() > ti.getMacd().getDea();
                if (hist > 0 && bull) item.setMacdStatus("金叉");
                else if (hist < 0 && !bull) item.setMacdStatus("死叉");
                else if (hist > 0) item.setMacdStatus("红柱");
                else item.setMacdStatus("绿柱");
            }

            // KDJ status
            if (ti.getKdj() != null) {
                double k = ti.getKdj().getK();
                double d = ti.getKdj().getD();
                if (k > d) item.setKdjStatus("金叉");
                else if (k < d) item.setKdjStatus("死叉");
                else item.setKdjStatus("--");
            }

            return item;
        } catch (Exception e) {
            return null;
        }
    }

    private int computeDayTradeScore(double price, RealTimeQuote quote, TechnicalIndicators ti, List<KLinePoint> history) {
        int score = 0;
        double changePct = quote.getChangePercent();

        // 1. Today's gain sweet spot: 2-5%
        if (changePct >= 2 && changePct < 5) score += 25;
        else if (changePct >= 5 && changePct < 7) score += 20;
        else if (changePct >= 1 && changePct < 2) score += 15;
        else if (changePct >= 7) score += 10;

        // 2. Consecutive gains (momentum)
        if (history.size() >= 2) {
            double yesterdayChange = history.get(history.size() - 2).getChangePercent();
            if (yesterdayChange > 0 && changePct > 0) score += 15;
            else if (yesterdayChange > 0) score += 5;
        }

        // 3. Volume confirmation
        double volRatio = quote.getVolumeRatio();
        if (volRatio >= 2) score += 20;
        else if (volRatio >= 1.5) score += 15;
        else if (volRatio >= 1.2) score += 8;

        // 4. Price above MA5 in ideal range
        if (ti.getMa5() != null && price > ti.getMa5()) {
            score += 10;
            double pctAboveMa5 = (price / ti.getMa5() - 1) * 100;
            if (pctAboveMa5 >= 1 && pctAboveMa5 <= 5) score += 10;
            else if (pctAboveMa5 < 1) score += 5;
        }

        // 5. MACD golden cross
        if (ti.getMacd() != null) {
            if (ti.getMacd().getDif() > ti.getMacd().getDea()) {
                score += 15;
                if (ti.getMacd().getHistogram() > 0) score += 5;
            }
        }

        // 6. KDJ
        if (ti.getKdj() != null) {
            if (ti.getKdj().getK() > ti.getKdj().getD()) score += 10;
            if (ti.getKdj().getJ() > 0 && ti.getKdj().getJ() < 80) score += 10;
            if (ti.getKdj().getJ() > 100) score -= 10;
        }

        // 7. RSI not overbought
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() >= 40 && ti.getRsi6() < 65) score += 15;
            else if (ti.getRsi6() >= 65 && ti.getRsi6() < 75) score += 5;
            else if (ti.getRsi6() >= 75) score -= 10;
            else if (ti.getRsi6() < 30) score += 5;
        }

        // 8. Turnover rate (liquidity)
        double turnover = quote.getTurnoverRate();
        if (turnover >= 3 && turnover < 10) score += 10;
        else if (turnover >= 10) score += 5;
        else if (turnover >= 1) score += 5;

        // 9. Amplitude (volatility)
        double ampl = quote.getAmplitude();
        if (ampl >= 3 && ampl < 7) score += 10;
        else if (ampl >= 7) score += 5;

        return score;
    }

    private String resolveCode(String rawCode) {
        if (rawCode.startsWith("6")) return "sh" + rawCode;
        return "sz" + rawCode;
    }

    private static class StockInfo {
        final String code;
        final String name;
        StockInfo(String code, String name) { this.code = code; this.name = name; }
    }

    // Curated pool of actively traded A-share stocks across sectors
    private static final List<StockInfo> CANDIDATE_STOCKS = List.of(
        // 白酒
        new StockInfo("600519", "贵州茅台"), new StockInfo("000858", "五粮液"),
        new StockInfo("000568", "泸州老窖"), new StockInfo("600809", "山西汾酒"),
        // 金融
        new StockInfo("600036", "招商银行"), new StockInfo("601318", "中国平安"),
        new StockInfo("600030", "中信证券"), new StockInfo("601166", "兴业银行"),
        new StockInfo("600919", "江苏银行"), new StockInfo("601398", "工商银行"),
        new StockInfo("601899", "紫金矿业"),
        // 新能源
        new StockInfo("300750", "宁德时代"), new StockInfo("002594", "比亚迪"),
        new StockInfo("002709", "天赐材料"), new StockInfo("300274", "阳光电源"),
        new StockInfo("601012", "隆基绿能"), new StockInfo("600438", "通威股份"),
        new StockInfo("300763", "锦浪科技"),
        // 科技
        new StockInfo("300308", "中际旭创"), new StockInfo("002371", "北方华创"),
        new StockInfo("300782", "卓胜微"), new StockInfo("688981", "中芯国际"),
        new StockInfo("002415", "海康威视"), new StockInfo("300124", "汇川技术"),
        new StockInfo("002230", "科大讯飞"), new StockInfo("000977", "浪潮信息"),
        // 医药
        new StockInfo("600276", "恒瑞医药"), new StockInfo("300760", "迈瑞医疗"),
        new StockInfo("000661", "长春高新"), new StockInfo("603259", "药明康德"),
        new StockInfo("300122", "智飞生物"),
        // 消费
        new StockInfo("600887", "伊利股份"), new StockInfo("002714", "牧原股份"),
        new StockInfo("000333", "美的集团"), new StockInfo("000651", "格力电器"),
        new StockInfo("002352", "顺丰控股"), new StockInfo("601888", "中国中免"),
        new StockInfo("603288", "海天味业"),
        // 制造
        new StockInfo("601138", "工业富联"), new StockInfo("002384", "东山精密"),
        new StockInfo("300476", "胜宏科技"), new StockInfo("002475", "立讯精密"),
        new StockInfo("000063", "中兴通讯"), new StockInfo("600585", "海螺水泥"),
        new StockInfo("601766", "中国中车"),
        // 汽车
        new StockInfo("600104", "上汽集团"), new StockInfo("601633", "长城汽车"),
        new StockInfo("000625", "长安汽车"), new StockInfo("002920", "德赛西威"),
        // 能源
        new StockInfo("600900", "长江电力"), new StockInfo("601985", "中国核电"),
        new StockInfo("600028", "中国石化"), new StockInfo("601857", "中国石油"),
        new StockInfo("600938", "中国海油"),
        // 地产基建
        new StockInfo("600048", "保利发展"), new StockInfo("001979", "招商蛇口"),
        new StockInfo("601668", "中国建筑"), new StockInfo("601390", "中国中铁"),
        // 互联网
        new StockInfo("300059", "东方财富"), new StockInfo("688111", "金山办公"),
        new StockInfo("300033", "同花顺"), new StockInfo("002555", "三七互娱"),
        // 近期热门
        new StockInfo("600171", "上海贝岭"), new StockInfo("300502", "新易盛"),
        new StockInfo("002463", "沪电股份"), new StockInfo("601689", "拓普集团")
    );
}

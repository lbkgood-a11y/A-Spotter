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
            List<TrendRankingItem> results = scoreInParallel(StockPool.CANDIDATES);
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

    private List<TrendRankingItem> scoreInParallel(List<StockPool.StockInfo> candidates) {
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

    private TrendRankingItem scoreStock(StockPool.StockInfo info) {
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
            List<TrendRankingItem> results = scoreBuyInParallel(StockPool.CANDIDATES);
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

    private List<TrendRankingItem> scoreBuyInParallel(List<StockPool.StockInfo> candidates) {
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

    private TrendRankingItem scoreStockShortTerm(StockPool.StockInfo info) {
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
            List<TrendRankingItem> results = scoreDayTradeInParallel(StockPool.CANDIDATES);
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

    private List<TrendRankingItem> scoreDayTradeInParallel(List<StockPool.StockInfo> candidates) {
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

    private TrendRankingItem scoreStockDayTrade(StockPool.StockInfo info) {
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

}

package com.example.stock.service;

import com.example.stock.model.MarketOverview;
import com.example.stock.model.MarketOverview.HotStock;
import com.example.stock.model.MarketOverview.IndexQuote;
import com.example.stock.model.MarketOverview.SectorHotspot;
import com.example.stock.model.RealTimeQuote;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.Charset;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MarketService {

    private static final Logger log = LoggerFactory.getLogger(MarketService.class);
    private static final String TENCENT_URL = "https://qt.gtimg.cn/q=%s";

    private static final String[] INDEX_CODES = {"sh000001", "sz399001", "sz399006", "sh000300"};

    @Autowired
    private RestTemplate restTemplate;

    private volatile MarketOverview cachedOverview = null;
    private volatile long cacheTime = 0;
    private static final long CACHE_TTL_MS = 60_000;

    public MarketOverview getMarketOverview() {
        if (cachedOverview != null && System.currentTimeMillis() - cacheTime < CACHE_TTL_MS) {
            return cachedOverview;
        }

        try {
            MarketOverview overview = new MarketOverview();

            // 1. Fetch 4 major indices
            overview.setIndices(fetchIndices());

            // 2. Fetch all stock quotes
            List<RealTimeQuote> allQuotes = fetchAllStockQuotes();

            // 3. Advance/decline
            int advance = (int) allQuotes.stream().filter(q -> q.getChangePercent() > 0).count();
            int decline = (int) allQuotes.stream().filter(q -> q.getChangePercent() < 0).count();
            overview.setAdvanceCount(advance);
            overview.setDeclineCount(decline);

            double adRatio;
            if (decline > 0) {
                adRatio = Math.round((double) advance / decline * 100.0) / 100.0;
            } else if (advance > 0) {
                adRatio = 10.0;
            } else {
                adRatio = 1.0;
            }
            overview.setAdvanceDeclineRatio(adRatio);

            // 4. Sector hotspots
            overview.setSectorHotspots(computeSectorHotspots(allQuotes));

            // 5. Hot stocks
            overview.setHotStocks(computeHotStocks(allQuotes));

            // 6. Market temperature
            double avgIndexChange = overview.getIndices().stream()
                    .mapToDouble(IndexQuote::getChangePercent)
                    .average().orElse(0);
            double strongRatio = allQuotes.isEmpty() ? 0 :
                    (double) allQuotes.stream().filter(q -> q.getChangePercent() > 3).count() / allQuotes.size();

            int temp = computeTemperature(adRatio, avgIndexChange, strongRatio);
            overview.setMarketTemperature(temp);
            overview.setTemperatureLabel(temperatureLabel(temp));

            cachedOverview = overview;
            cacheTime = System.currentTimeMillis();
            return overview;
        } catch (Exception e) {
            log.warn("Market overview failed: {}", e.getMessage());
            if (cachedOverview != null) return cachedOverview;
            return new MarketOverview();
        }
    }

    // ===== Indices =====

    private List<IndexQuote> fetchIndices() {
        List<IndexQuote> result = new ArrayList<>();
        try {
            String url = String.format(TENCENT_URL, String.join(",", INDEX_CODES));
            byte[] rawBytes = restTemplate.getForObject(url, byte[].class);
            String raw = new String(rawBytes, Charset.forName("GBK"));

            String[] lines = raw.split("\n");
            for (String line : lines) {
                if (!line.contains("=")) continue;
                try {
                    String valuePart = line.substring(line.indexOf('"') + 1, line.lastIndexOf('"'));
                    String[] fields = valuePart.split("~");
                    if (fields.length < 33) continue;

                    IndexQuote iq = new IndexQuote();
                    iq.setCode(fields.length > 2 ? fields[2] : "");
                    iq.setName(fields.length > 1 ? fields[1] : "");
                    iq.setCurrentPrice(parseDouble(fields, 3));
                    iq.setChangePercent(parseDouble(fields, 32));
                    result.add(iq);
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            log.warn("Failed to fetch indices: {}", e.getMessage());
        }
        return result;
    }

    // ===== Stock Quotes (batched from pool) =====

    private List<RealTimeQuote> fetchAllStockQuotes() {
        List<RealTimeQuote> result = new ArrayList<>();
        List<String> resolvedCodes = StockPool.CANDIDATES.stream()
                .map(si -> resolveCode(si.code))
                .collect(Collectors.toList());

        // Batch in groups of 100 to avoid overly long URLs
        for (int i = 0; i < resolvedCodes.size(); i += 100) {
            List<String> batch = resolvedCodes.subList(i, Math.min(i + 100, resolvedCodes.size()));
            result.addAll(fetchQuoteBatch(batch));
        }
        return result;
    }

    private List<RealTimeQuote> fetchQuoteBatch(List<String> codes) {
        List<RealTimeQuote> result = new ArrayList<>();
        try {
            String url = String.format(TENCENT_URL, String.join(",", codes));
            byte[] rawBytes = restTemplate.getForObject(url, byte[].class);
            String raw = new String(rawBytes, Charset.forName("GBK"));

            String[] lines = raw.split("\n");
            for (String line : lines) {
                if (!line.contains("=")) continue;
                try {
                    String valuePart = line.substring(line.indexOf('"') + 1, line.lastIndexOf('"'));
                    String[] fields = valuePart.split("~");
                    if (fields.length < 50) continue;

                    RealTimeQuote quote = new RealTimeQuote();
                    quote.setCode(fields.length > 2 ? fields[2] : "");
                    quote.setName(fields.length > 1 ? fields[1] : "");
                    quote.setCurrentPrice(parseDouble(fields, 3));
                    quote.setYesterdayClose(parseDouble(fields, 4));
                    quote.setOpenPrice(parseDouble(fields, 5));
                    quote.setVolume(parseLong(fields, 6));
                    quote.setAmount(parseDouble(fields, 7));
                    quote.setHigh(parseDouble(fields, 33));
                    quote.setLow(parseDouble(fields, 34));
                    quote.setPriceChange(parseDouble(fields, 31));
                    quote.setChangePercent(parseDouble(fields, 32));
                    quote.setTurnoverRate(parseDouble(fields, 38));
                    quote.setAmplitude(parseDouble(fields, 43));
                    quote.setVolumeRatio(parseDouble(fields, 49));
                    result.add(quote);
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            log.warn("Batch quote fetch failed: {}", e.getMessage());
        }
        return result;
    }

    // ===== Sector Hotspots =====

    private List<SectorHotspot> computeSectorHotspots(List<RealTimeQuote> quotes) {
        Map<String, String> codeToSector = StockPool.CANDIDATES.stream()
                .collect(Collectors.toMap(si -> si.code, si -> si.sector));

        Map<String, List<RealTimeQuote>> sectorMap = new HashMap<>();
        for (RealTimeQuote q : quotes) {
            if (q.getCurrentPrice() <= 0) continue;
            String sector = codeToSector.getOrDefault(q.getCode(), "其他");
            sectorMap.computeIfAbsent(sector, k -> new ArrayList<>()).add(q);
        }

        List<SectorHotspot> hotspots = new ArrayList<>();
        for (Map.Entry<String, List<RealTimeQuote>> entry : sectorMap.entrySet()) {
            List<RealTimeQuote> sq = entry.getValue();
            double avgChange = sq.stream().mapToDouble(RealTimeQuote::getChangePercent).average().orElse(0);
            long adv = sq.stream().filter(q -> q.getChangePercent() > 0).count();
            long dec = sq.stream().filter(q -> q.getChangePercent() < 0).count();

            String hottest = sq.stream()
                    .max(Comparator.comparingDouble(RealTimeQuote::getChangePercent))
                    .map(RealTimeQuote::getName)
                    .orElse("");

            SectorHotspot sh = new SectorHotspot();
            sh.setSectorName(entry.getKey());
            sh.setAvgChangePercent(Math.round(avgChange * 100.0) / 100.0);
            sh.setAdvanceCount((int) adv);
            sh.setDeclineCount((int) dec);
            sh.setTotalCount(sq.size());
            sh.setHottestStock(hottest);
            sh.setScore(0);
            hotspots.add(sh);
        }

        int maxCount = hotspots.stream().mapToInt(SectorHotspot::getTotalCount).max().orElse(1);
        for (SectorHotspot sh : hotspots) {
            double advanceRate = sh.getTotalCount() > 0 ? (double) sh.getAdvanceCount() / sh.getTotalCount() : 0;
            double countFactor = (double) sh.getTotalCount() / maxCount;
            double score = sh.getAvgChangePercent() * 0.5 + advanceRate * 30 + countFactor * 20;
            if (sh.getAvgChangePercent() < 0) {
                score = Math.max(score + sh.getAvgChangePercent() * 0.3, 0);
            }
            sh.setScore(Math.round(score * 10.0) / 10.0);
        }

        hotspots.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        return hotspots.stream().limit(10).collect(Collectors.toList());
    }

    // ===== Hot Stocks =====

    private List<HotStock> computeHotStocks(List<RealTimeQuote> quotes) {
        Map<String, String> codeToSector = StockPool.CANDIDATES.stream()
                .collect(Collectors.toMap(si -> si.code, si -> si.sector));

        return quotes.stream()
                .filter(q -> q.getCurrentPrice() > 0 && q.getChangePercent() > 0)
                .sorted((a, b) -> Double.compare(b.getChangePercent(), a.getChangePercent()))
                .limit(10)
                .map(q -> {
                    HotStock hs = new HotStock();
                    hs.setCode(q.getCode());
                    hs.setName(q.getName());
                    hs.setChangePercent(Math.round(q.getChangePercent() * 100.0) / 100.0);
                    hs.setCurrentPrice(Math.round(q.getCurrentPrice() * 100.0) / 100.0);
                    hs.setVolume(q.getVolume());
                    hs.setVolumeRatio(Math.round(q.getVolumeRatio() * 100.0) / 100.0);
                    hs.setSector(codeToSector.getOrDefault(q.getCode(), "其他"));
                    return hs;
                })
                .collect(Collectors.toList());
    }

    // ===== Market Temperature =====

    private int computeTemperature(double adRatio, double avgIndexChange, double strongRatio) {
        // 40%: advance/decline ratio (0.2~3.0 mapped to 0~40)
        double adScore = clamp((adRatio - 0.2) / (3.0 - 0.2) * 40, 0, 40);

        // 30%: avg index change (-3%~+3% mapped to 0~30)
        double indexScore = clamp((avgIndexChange + 3) / 6.0 * 30, 0, 30);

        // 30%: strong stock ratio (0%~15% mapped to 0~30)
        double strongScore = clamp(strongRatio / 0.15 * 30, 0, 30);

        return (int) Math.round(adScore + indexScore + strongScore);
    }

    private String temperatureLabel(int temp) {
        if (temp <= 20) return "冰点";
        if (temp <= 40) return "低温";
        if (temp <= 60) return "常温";
        if (temp <= 80) return "温热";
        if (temp <= 90) return "高温";
        return "沸点";
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    // ===== Helpers =====

    private String resolveCode(String rawCode) {
        if (rawCode.startsWith("6")) return "sh" + rawCode;
        return "sz" + rawCode;
    }

    private double parseDouble(String[] fields, int index) {
        if (index >= fields.length) return 0.0;
        try { return Double.parseDouble(fields[index].trim()); }
        catch (NumberFormatException e) { return 0.0; }
    }

    private long parseLong(String[] fields, int index) {
        if (index >= fields.length) return 0;
        try { return Long.parseLong(fields[index].trim()); }
        catch (NumberFormatException e) { return 0; }
    }
}

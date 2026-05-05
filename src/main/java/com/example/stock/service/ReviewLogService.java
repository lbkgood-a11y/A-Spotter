package com.example.stock.service;

import com.example.stock.model.KLinePoint;
import com.example.stock.model.RealTimeQuote;
import com.example.stock.model.ReviewLogEntry;
import com.example.stock.model.TechnicalIndicators;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

@Service
public class ReviewLogService {

    private static final Logger log = LoggerFactory.getLogger(ReviewLogService.class);
    private static final File DATA_FILE = new File(System.getProperty("java.io.tmpdir"), "stock_review_log.json");

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private QuoteFetcherService quoteFetcher;

    @Autowired
    private TechnicalIndicatorService indicatorService;

    @Autowired
    private HistoryFetcherService historyFetcher;

    private final List<ReviewLogEntry> entries = new CopyOnWriteArrayList<>();

    @PostConstruct
    public void init() {
        loadFromFile();
    }

    public ReviewLogEntry createEntry(String code, String notes) {
        try {
            String fullCode = code;
            if (!code.startsWith("sh") && !code.startsWith("sz")) {
                fullCode = code.startsWith("6") ? "sh" + code : "sz" + code;
            }

            RealTimeQuote quote = quoteFetcher.fetchQuote(fullCode);
            java.util.List<KLinePoint> history = historyFetcher.fetchKLines(fullCode, 60);
            TechnicalIndicators indicators = indicatorService.compute(history);

            ReviewLogEntry entry = new ReviewLogEntry();
            entry.setId(UUID.randomUUID().toString().substring(0, 8));
            entry.setCode(fullCode);
            entry.setName(quote.getName());
            entry.setTimestamp(System.currentTimeMillis());
            entry.setDate(new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date()));
            entry.setNotes(notes != null && !notes.isBlank() ? notes : "");
            entry.setEntryPrice(quote.getCurrentPrice());
            entry.setDirection("做多");
            entry.setResult("待记录");

            // Snapshot key indicators
            Map<String, Object> snap = new LinkedHashMap<>();
            snap.put("price", quote.getCurrentPrice());
            snap.put("change_percent", quote.getChangePercent());
            if (indicators.getMa5() != null) snap.put("ma5", indicators.getMa5());
            if (indicators.getMa10() != null) snap.put("ma10", indicators.getMa10());
            if (indicators.getMa20() != null) snap.put("ma20", indicators.getMa20());
            if (indicators.getMa60() != null) snap.put("ma60", indicators.getMa60());
            if (indicators.getRsi6() != null) snap.put("rsi6", indicators.getRsi6());
            if (indicators.getRsi12() != null) snap.put("rsi12", indicators.getRsi12());
            if (indicators.getMacd() != null) {
                snap.put("macd_dif", indicators.getMacd().getDif());
                snap.put("macd_dea", indicators.getMacd().getDea());
                snap.put("macd_hist", indicators.getMacd().getHistogram());
            }
            if (indicators.getKdj() != null) {
                snap.put("kdj_k", indicators.getKdj().getK());
                snap.put("kdj_d", indicators.getKdj().getD());
                snap.put("kdj_j", indicators.getKdj().getJ());
            }
            if (indicators.getBollinger() != null) {
                snap.put("bb_upper", indicators.getBollinger().getUpper());
                snap.put("bb_middle", indicators.getBollinger().getMiddle());
                snap.put("bb_lower", indicators.getBollinger().getLower());
            }
            snap.put("ma_arrangement", indicators.getMaArrangement());
            if (indicators.getEma12() != null) snap.put("ema12", indicators.getEma12());
            if (indicators.getEma26() != null) snap.put("ema26", indicators.getEma26());
            snap.put("super_trend", indicators.getSuperTrend());
            if (indicators.getWr10() != null) snap.put("wr10", indicators.getWr10());
            if (indicators.getCci20() != null) snap.put("cci20", indicators.getCci20());
            if (indicators.getObv() != null) snap.put("obv", indicators.getObv());
            snap.put("obv_trend", indicators.getObvTrend());
            if (indicators.getVolumeMa5() != null) snap.put("volume_ma5", indicators.getVolumeMa5());
            snap.put("price_above_ma60", indicators.isPriceAboveMa60());

            entry.setIndicators(snap);

            entries.add(0, entry); // newest first
            saveToFile();
            return entry;
        } catch (Exception e) {
            log.warn("Failed to create review log entry for {}: {}", code, e.getMessage());
            return null;
        }
    }

    public ReviewLogEntry updateResult(String id, String result, Double exitPrice) {
        for (ReviewLogEntry entry : entries) {
            if (entry.getId().equals(id)) {
                entry.setResult(result);
                if (exitPrice != null) {
                    entry.setExitPrice(exitPrice);
                    if (entry.getEntryPrice() != null && entry.getEntryPrice() > 0) {
                        double pnl = (exitPrice / entry.getEntryPrice() - 1) * 100;
                        entry.setPnlPercent(Math.round(pnl * 100.0) / 100.0);
                    }
                }
                saveToFile();
                return entry;
            }
        }
        return null;
    }

    public boolean deleteEntry(String id) {
        boolean removed = entries.removeIf(e -> e.getId().equals(id));
        if (removed) saveToFile();
        return removed;
    }

    public List<ReviewLogEntry> getEntries(String code, int limit) {
        return entries.stream()
                .filter(e -> code == null || code.isBlank() || e.getCode().equals(code))
                .limit(limit > 0 ? limit : 50)
                .collect(Collectors.toList());
    }

    public ReviewLogEntry getEntry(String id) {
        return entries.stream().filter(e -> e.getId().equals(id)).findFirst().orElse(null);
    }

    private synchronized void saveToFile() {
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(DATA_FILE, entries);
        } catch (Exception e) {
            log.warn("Failed to save review log: {}", e.getMessage());
        }
    }

    private synchronized void loadFromFile() {
        if (!DATA_FILE.exists()) return;
        try {
            List<ReviewLogEntry> loaded = objectMapper.readValue(DATA_FILE,
                    new TypeReference<List<ReviewLogEntry>>() {});
            entries.clear();
            entries.addAll(loaded);
        } catch (Exception e) {
            log.warn("Failed to load review log: {}", e.getMessage());
        }
    }
}

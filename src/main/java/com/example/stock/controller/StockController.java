package com.example.stock.controller;

import com.example.stock.model.DailyRecommendation;
import com.example.stock.model.DecisionBoard;
import com.example.stock.model.KLinePoint;
import com.example.stock.model.MarketOverview;
import com.example.stock.model.RealTimeQuote;
import com.example.stock.model.ReviewLogEntry;
import com.example.stock.model.StockAnalysis;
import com.example.stock.model.TechnicalIndicators;
import com.example.stock.service.DailyRecommendationService;
import com.example.stock.service.DecisionBoardService;
import com.example.stock.service.HistoryFetcherService;
import com.example.stock.service.MarketService;
import com.example.stock.service.QuoteFetcherService;
import com.example.stock.service.ReviewLogService;
import com.example.stock.service.StockAnalysisService;
import com.example.stock.service.StockRankingService;
import com.example.stock.service.StockSearchService;
import com.example.stock.service.StockSearchService.StockSuggestion;
import com.example.stock.service.TechnicalIndicatorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/stock")
public class StockController {

    @Autowired
    private QuoteFetcherService quoteFetcherService;

    @Autowired
    private HistoryFetcherService historyFetcherService;

    @Autowired
    private TechnicalIndicatorService technicalIndicatorService;

    @Autowired
    private StockAnalysisService stockAnalysisService;

    @Autowired
    private StockSearchService stockSearchService;

    @Autowired
    private StockRankingService stockRankingService;

    @Autowired
    private DailyRecommendationService dailyRecommendationService;

    @Autowired
    private ReviewLogService reviewLogService;

    @Autowired
    private DecisionBoardService decisionBoardService;

    @Autowired
    private MarketService marketService;

    @GetMapping("/quote")
    public RealTimeQuote getQuote(@RequestParam String code) {
        return quoteFetcherService.fetchQuote(code);
    }

    @GetMapping("/quote/multi")
    public List<RealTimeQuote> getMultiQuotes(@RequestParam String codes) {
        return quoteFetcherService.fetchQuotes(Arrays.asList(codes.split(",")));
    }

    @GetMapping("/history")
    public List<KLinePoint> getHistory(@RequestParam String code,
                                        @RequestParam(defaultValue = "60") int days) {
        return historyFetcherService.fetchKLines(code, days);
    }

    @GetMapping("/indicators")
    public TechnicalIndicators getIndicators(@RequestParam String code,
                                              @RequestParam(defaultValue = "60") int days) {
        List<KLinePoint> history = historyFetcherService.fetchKLines(code, days);
        return technicalIndicatorService.compute(history);
    }

    @GetMapping("/analysis")
    public StockAnalysis getAnalysis(@RequestParam String code) {
        return stockAnalysisService.analyze(code);
    }

    @GetMapping("/search")
    public List<StockSuggestion> search(@RequestParam String q) {
        return stockSearchService.search(q);
    }

    @GetMapping("/ranking")
    public List<com.example.stock.model.TrendRankingItem> getRanking(
            @RequestParam(defaultValue = "20") int limit) {
        return stockRankingService.getTrendRanking(limit);
    }

    @GetMapping("/ranking/short-term-buy")
    public List<com.example.stock.model.TrendRankingItem> getShortTermBuyRanking(
            @RequestParam(defaultValue = "20") int limit) {
        return stockRankingService.getShortTermBuyRanking(limit);
    }

    @GetMapping("/ranking/day-trade")
    public List<com.example.stock.model.TrendRankingItem> getDayTradeRanking(
            @RequestParam(defaultValue = "20") int limit) {
        return stockRankingService.getDayTradeRanking(limit);
    }

    @GetMapping("/market/overview")
    public MarketOverview getMarketOverview() {
        return marketService.getMarketOverview();
    }

    @GetMapping("/recommendation")
    public List<DailyRecommendation> getDailyRecommendation() {
        return dailyRecommendationService.getDailyRecommendation();
    }

    @GetMapping("/decision-board")
    public DecisionBoard getDecisionBoard(@RequestParam String code) {
        return decisionBoardService.compute(code);
    }

    // ===== Review Log endpoints =====

    @GetMapping("/review-log")
    public List<ReviewLogEntry> getReviewLog(
            @RequestParam(required = false) String code,
            @RequestParam(defaultValue = "50") int limit) {
        return reviewLogService.getEntries(code, limit);
    }

    @PostMapping("/review-log")
    public ReviewLogEntry createReviewLog(@RequestParam String code,
                                           @RequestParam(defaultValue = "") String notes) {
        return reviewLogService.createEntry(code, notes);
    }

    @PutMapping("/review-log/{id}")
    public ReviewLogEntry updateReviewLog(@PathVariable String id,
                                           @RequestParam String result,
                                           @RequestParam(required = false) Double exitPrice) {
        return reviewLogService.updateResult(id, result, exitPrice);
    }

    @DeleteMapping("/review-log/{id}")
    public String deleteReviewLog(@PathVariable String id) {
        return "{\"deleted\":" + reviewLogService.deleteEntry(id) + "}";
    }
}

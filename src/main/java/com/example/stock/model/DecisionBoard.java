package com.example.stock.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

public class DecisionBoard {

    @JsonProperty("suggestion")
    private String suggestion;
    @JsonProperty("confidence_score")
    private int confidenceScore;
    @JsonProperty("summary")
    private String summary;
    @JsonProperty("tags")
    private List<Tag> tags;
    @JsonProperty("dimensions")
    private Map<String, Integer> dimensions;
    @JsonProperty("dimension_details")
    private Map<String, String> dimensionDetails;
    @JsonProperty("support_levels")
    private List<KeyLevel> supportLevels;
    @JsonProperty("resistance_levels")
    private List<KeyLevel> resistanceLevels;
    @JsonProperty("trade_script")
    private TradeScript tradeScript;
    @JsonProperty("history")
    private HistoricalPerformance history;

    public String getSuggestion() { return suggestion; }
    public void setSuggestion(String suggestion) { this.suggestion = suggestion; }
    public int getConfidenceScore() { return confidenceScore; }
    public void setConfidenceScore(int confidenceScore) { this.confidenceScore = confidenceScore; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public List<Tag> getTags() { return tags; }
    public void setTags(List<Tag> tags) { this.tags = tags; }
    public Map<String, Integer> getDimensions() { return dimensions; }
    public void setDimensions(Map<String, Integer> dimensions) { this.dimensions = dimensions; }
    public Map<String, String> getDimensionDetails() { return dimensionDetails; }
    public void setDimensionDetails(Map<String, String> dimensionDetails) { this.dimensionDetails = dimensionDetails; }
    public List<KeyLevel> getSupportLevels() { return supportLevels; }
    public void setSupportLevels(List<KeyLevel> supportLevels) { this.supportLevels = supportLevels; }
    public List<KeyLevel> getResistanceLevels() { return resistanceLevels; }
    public void setResistanceLevels(List<KeyLevel> resistanceLevels) { this.resistanceLevels = resistanceLevels; }
    public TradeScript getTradeScript() { return tradeScript; }
    public void setTradeScript(TradeScript tradeScript) { this.tradeScript = tradeScript; }
    public HistoricalPerformance getHistory() { return history; }
    public void setHistory(HistoricalPerformance history) { this.history = history; }

    // === Inner classes ===

    public static class Tag {
        @JsonProperty("text")
        private String text;
        @JsonProperty("category")
        private String category; // bullish / bearish / neutral

        public Tag() {}
        public Tag(String text, String category) { this.text = text; this.category = category; }

        public String getText() { return text; }
        public void setText(String text) { this.text = text; }
        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
    }

    public static class TradeScript {
        @JsonProperty("entry_type")
        private String entryType;
        @JsonProperty("entry_range_low")
        private Double entryRangeLow;
        @JsonProperty("entry_range_high")
        private Double entryRangeHigh;
        @JsonProperty("position_aggressive")
        private String positionAggressive;
        @JsonProperty("position_conservative")
        private String positionConservative;
        @JsonProperty("stop_loss")
        private Double stopLoss;
        @JsonProperty("stop_loss_reason")
        private String stopLossReason;
        @JsonProperty("stop_loss_percent")
        private Double stopLossPercent;
        @JsonProperty("take_profit_first")
        private Double takeProfitFirst;
        @JsonProperty("take_profit_first_reason")
        private String takeProfitFirstReason;
        @JsonProperty("take_profit_second")
        private Double takeProfitSecond;
        @JsonProperty("take_profit_second_reason")
        private String takeProfitSecondReason;
        @JsonProperty("dynamic_stop")
        private String dynamicStop;
        @JsonProperty("dynamic_stop_detail")
        private String dynamicStopDetail;
        @JsonProperty("key_levels")
        private List<KeyLevel> keyLevels;

        public String getEntryType() { return entryType; }
        public void setEntryType(String entryType) { this.entryType = entryType; }
        public Double getEntryRangeLow() { return entryRangeLow; }
        public void setEntryRangeLow(Double entryRangeLow) { this.entryRangeLow = entryRangeLow; }
        public Double getEntryRangeHigh() { return entryRangeHigh; }
        public void setEntryRangeHigh(Double entryRangeHigh) { this.entryRangeHigh = entryRangeHigh; }
        public String getPositionAggressive() { return positionAggressive; }
        public void setPositionAggressive(String positionAggressive) { this.positionAggressive = positionAggressive; }
        public String getPositionConservative() { return positionConservative; }
        public void setPositionConservative(String positionConservative) { this.positionConservative = positionConservative; }
        public Double getStopLoss() { return stopLoss; }
        public void setStopLoss(Double stopLoss) { this.stopLoss = stopLoss; }
        public String getStopLossReason() { return stopLossReason; }
        public void setStopLossReason(String stopLossReason) { this.stopLossReason = stopLossReason; }
        public Double getStopLossPercent() { return stopLossPercent; }
        public void setStopLossPercent(Double stopLossPercent) { this.stopLossPercent = stopLossPercent; }
        public Double getTakeProfitFirst() { return takeProfitFirst; }
        public void setTakeProfitFirst(Double takeProfitFirst) { this.takeProfitFirst = takeProfitFirst; }
        public String getTakeProfitFirstReason() { return takeProfitFirstReason; }
        public void setTakeProfitFirstReason(String takeProfitFirstReason) { this.takeProfitFirstReason = takeProfitFirstReason; }
        public Double getTakeProfitSecond() { return takeProfitSecond; }
        public void setTakeProfitSecond(Double takeProfitSecond) { this.takeProfitSecond = takeProfitSecond; }
        public String getTakeProfitSecondReason() { return takeProfitSecondReason; }
        public void setTakeProfitSecondReason(String takeProfitSecondReason) { this.takeProfitSecondReason = takeProfitSecondReason; }
        public String getDynamicStop() { return dynamicStop; }
        public void setDynamicStop(String dynamicStop) { this.dynamicStop = dynamicStop; }
        public String getDynamicStopDetail() { return dynamicStopDetail; }
        public void setDynamicStopDetail(String dynamicStopDetail) { this.dynamicStopDetail = dynamicStopDetail; }
        public List<KeyLevel> getKeyLevels() { return keyLevels; }
        public void setKeyLevels(List<KeyLevel> keyLevels) { this.keyLevels = keyLevels; }
    }

    public static class KeyLevel {
        @JsonProperty("label")
        private String label;
        @JsonProperty("price")
        private Double price;
        @JsonProperty("type")
        private String type; // support / resistance

        public KeyLevel() {}
        public KeyLevel(String label, Double price, String type) { this.label = label; this.price = price; this.type = type; }

        public String getLabel() { return label; }
        public void setLabel(String label) { this.label = label; }
        public Double getPrice() { return price; }
        public void setPrice(Double price) { this.price = price; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
    }

    public static class HistoricalPerformance {
        @JsonProperty("total_signals")
        private int totalSignals;
        @JsonProperty("winning_signals")
        private int winningSignals;
        @JsonProperty("win_rate")
        private double winRate;
        @JsonProperty("avg_return")
        private double avgReturn;
        @JsonProperty("sample_text")
        private String sampleText;

        public int getTotalSignals() { return totalSignals; }
        public void setTotalSignals(int totalSignals) { this.totalSignals = totalSignals; }
        public int getWinningSignals() { return winningSignals; }
        public void setWinningSignals(int winningSignals) { this.winningSignals = winningSignals; }
        public double getWinRate() { return winRate; }
        public void setWinRate(double winRate) { this.winRate = winRate; }
        public double getAvgReturn() { return avgReturn; }
        public void setAvgReturn(double avgReturn) { this.avgReturn = avgReturn; }
        public String getSampleText() { return sampleText; }
        public void setSampleText(String sampleText) { this.sampleText = sampleText; }
    }
}

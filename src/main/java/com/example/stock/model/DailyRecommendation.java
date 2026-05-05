package com.example.stock.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public class DailyRecommendation {

    @JsonProperty("code")
    private String code;
    @JsonProperty("name")
    private String name;
    @JsonProperty("current_price")
    private double currentPrice;
    @JsonProperty("change_percent")
    private double changePercent;
    @JsonProperty("total_score")
    private int totalScore;
    @JsonProperty("rating")
    private String rating;       // 强烈推荐 / 推荐 / 关注 / 观望
    @JsonProperty("risk_level")
    private String riskLevel;    // 低 / 中 / 高
    @JsonProperty("trend_assessment")
    private String trendAssessment; // 中长期趋势判断
    @JsonProperty("reasons")
    private List<ReasonDetail> reasons;
    @JsonProperty("trade_logic")
    private TradeLogic tradeLogic;
    @JsonProperty("indicators_summary")
    private IndicatorsSummary indicatorsSummary;

    // --- getters / setters ---

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public double getCurrentPrice() { return currentPrice; }
    public void setCurrentPrice(double currentPrice) { this.currentPrice = currentPrice; }
    public double getChangePercent() { return changePercent; }
    public void setChangePercent(double changePercent) { this.changePercent = changePercent; }
    public int getTotalScore() { return totalScore; }
    public void setTotalScore(int totalScore) { this.totalScore = totalScore; }
    public String getRating() { return rating; }
    public void setRating(String rating) { this.rating = rating; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public String getTrendAssessment() { return trendAssessment; }
    public void setTrendAssessment(String trendAssessment) { this.trendAssessment = trendAssessment; }
    public List<ReasonDetail> getReasons() { return reasons; }
    public void setReasons(List<ReasonDetail> reasons) { this.reasons = reasons; }
    public TradeLogic getTradeLogic() { return tradeLogic; }
    public void setTradeLogic(TradeLogic tradeLogic) { this.tradeLogic = tradeLogic; }
    public IndicatorsSummary getIndicatorsSummary() { return indicatorsSummary; }
    public void setIndicatorsSummary(IndicatorsSummary indicatorsSummary) { this.indicatorsSummary = indicatorsSummary; }

    // === Inner classes ===

    public static class ReasonDetail {
        @JsonProperty("category")
        private String category;   // 趋势 / 动量 / 超买超卖 / 量能 / 信号
        @JsonProperty("indicator")
        private String indicator;  // MA / MACD / RSI / etc.
        @JsonProperty("message")
        private String message;    // 中文描述
        @JsonProperty("weight")
        private int weight;        // 重要性 1-5

        public ReasonDetail() {}

        public ReasonDetail(String category, String indicator, String message, int weight) {
            this.category = category;
            this.indicator = indicator;
            this.message = message;
            this.weight = weight;
        }

        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
        public String getIndicator() { return indicator; }
        public void setIndicator(String indicator) { this.indicator = indicator; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public int getWeight() { return weight; }
        public void setWeight(int weight) { this.weight = weight; }
    }

    public static class TradeLogic {
        @JsonProperty("entry_conditions")
        private List<String> entryConditions;
        @JsonProperty("stop_loss")
        private String stopLoss;
        @JsonProperty("stop_loss_price")
        private Double stopLossPrice;
        @JsonProperty("take_profit_first")
        private String takeProfitFirst;
        @JsonProperty("take_profit_first_price")
        private Double takeProfitFirstPrice;
        @JsonProperty("take_profit_second")
        private String takeProfitSecond;
        @JsonProperty("take_profit_second_price")
        private Double takeProfitSecondPrice;
        @JsonProperty("exit_conditions")
        private List<String> exitConditions;

        public List<String> getEntryConditions() { return entryConditions; }
        public void setEntryConditions(List<String> entryConditions) { this.entryConditions = entryConditions; }
        public String getStopLoss() { return stopLoss; }
        public void setStopLoss(String stopLoss) { this.stopLoss = stopLoss; }
        public Double getStopLossPrice() { return stopLossPrice; }
        public void setStopLossPrice(Double stopLossPrice) { this.stopLossPrice = stopLossPrice; }
        public String getTakeProfitFirst() { return takeProfitFirst; }
        public void setTakeProfitFirst(String takeProfitFirst) { this.takeProfitFirst = takeProfitFirst; }
        public Double getTakeProfitFirstPrice() { return takeProfitFirstPrice; }
        public void setTakeProfitFirstPrice(Double takeProfitFirstPrice) { this.takeProfitFirstPrice = takeProfitFirstPrice; }
        public String getTakeProfitSecond() { return takeProfitSecond; }
        public void setTakeProfitSecond(String takeProfitSecond) { this.takeProfitSecond = takeProfitSecond; }
        public Double getTakeProfitSecondPrice() { return takeProfitSecondPrice; }
        public void setTakeProfitSecondPrice(Double takeProfitSecondPrice) { this.takeProfitSecondPrice = takeProfitSecondPrice; }
        public List<String> getExitConditions() { return exitConditions; }
        public void setExitConditions(List<String> exitConditions) { this.exitConditions = exitConditions; }
    }

    public static class IndicatorsSummary {
        @JsonProperty("ma_arrangement")
        private String maArrangement;
        @JsonProperty("macd_status")
        private String macdStatus;
        @JsonProperty("super_trend")
        private String superTrend;
        @JsonProperty("rsi6")
        private Double rsi6;
        @JsonProperty("volume_ratio")
        private Double volumeRatio;
        @JsonProperty("turnover_rate")
        private Double turnoverRate;
        @JsonProperty("amplitude")
        private Double amplitude;

        public String getMaArrangement() { return maArrangement; }
        public void setMaArrangement(String maArrangement) { this.maArrangement = maArrangement; }
        public String getMacdStatus() { return macdStatus; }
        public void setMacdStatus(String macdStatus) { this.macdStatus = macdStatus; }
        public String getSuperTrend() { return superTrend; }
        public void setSuperTrend(String superTrend) { this.superTrend = superTrend; }
        public Double getRsi6() { return rsi6; }
        public void setRsi6(Double rsi6) { this.rsi6 = rsi6; }
        public Double getVolumeRatio() { return volumeRatio; }
        public void setVolumeRatio(Double volumeRatio) { this.volumeRatio = volumeRatio; }
        public Double getTurnoverRate() { return turnoverRate; }
        public void setTurnoverRate(Double turnoverRate) { this.turnoverRate = turnoverRate; }
        public Double getAmplitude() { return amplitude; }
        public void setAmplitude(Double amplitude) { this.amplitude = amplitude; }
    }
}

package com.example.stock.model;

import java.util.List;

public class StockAnalysis {
    private RealTimeQuote quote;
    private TechnicalIndicators indicators;
    private List<Signal> signals;
    private int buySignalCount;
    private int sellSignalCount;
    private String suggestion;

    public RealTimeQuote getQuote() { return quote; }
    public void setQuote(RealTimeQuote quote) { this.quote = quote; }
    public TechnicalIndicators getIndicators() { return indicators; }
    public void setIndicators(TechnicalIndicators indicators) { this.indicators = indicators; }
    public List<Signal> getSignals() { return signals; }
    public void setSignals(List<Signal> signals) { this.signals = signals; }
    public int getBuySignalCount() { return buySignalCount; }
    public void setBuySignalCount(int buySignalCount) { this.buySignalCount = buySignalCount; }
    public int getSellSignalCount() { return sellSignalCount; }
    public void setSellSignalCount(int sellSignalCount) { this.sellSignalCount = sellSignalCount; }
    public String getSuggestion() { return suggestion; }
    public void setSuggestion(String suggestion) { this.suggestion = suggestion; }

    public static class Signal {
        private String type;
        private String description;
        private int strength;

        public Signal() {}

        public Signal(String type, String description, int strength) {
            this.type = type;
            this.description = description;
            this.strength = strength;
        }

        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public int getStrength() { return strength; }
        public void setStrength(int strength) { this.strength = strength; }
    }
}

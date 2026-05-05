package com.example.stock.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class TrendRankingItem {
    @JsonProperty("code")
    private String code;
    @JsonProperty("name")
    private String name;
    @JsonProperty("score")
    private int score;
    @JsonProperty("current_price")
    private double currentPrice;
    @JsonProperty("change_percent")
    private double changePercent;
    @JsonProperty("ma_arrangement")
    private String maArrangement;
    @JsonProperty("macd_status")
    private String macdStatus;
    @JsonProperty("rsi6")
    private Double rsi6;
    @JsonProperty("volume_ratio")
    private Double volumeRatio;
    @JsonProperty("turnover_rate")
    private Double turnoverRate;
    @JsonProperty("amplitude")
    private Double amplitude;
    @JsonProperty("kdj_status")
    private String kdjStatus;
    @JsonProperty("yesterday_change")
    private Double yesterdayChange;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public double getCurrentPrice() { return currentPrice; }
    public void setCurrentPrice(double currentPrice) { this.currentPrice = currentPrice; }
    public double getChangePercent() { return changePercent; }
    public void setChangePercent(double changePercent) { this.changePercent = changePercent; }
    public String getMaArrangement() { return maArrangement; }
    public void setMaArrangement(String maArrangement) { this.maArrangement = maArrangement; }
    public String getMacdStatus() { return macdStatus; }
    public void setMacdStatus(String macdStatus) { this.macdStatus = macdStatus; }
    public Double getRsi6() { return rsi6; }
    public void setRsi6(Double rsi6) { this.rsi6 = rsi6; }
    public Double getVolumeRatio() { return volumeRatio; }
    public void setVolumeRatio(Double volumeRatio) { this.volumeRatio = volumeRatio; }
    public Double getTurnoverRate() { return turnoverRate; }
    public void setTurnoverRate(Double turnoverRate) { this.turnoverRate = turnoverRate; }
    public Double getAmplitude() { return amplitude; }
    public void setAmplitude(Double amplitude) { this.amplitude = amplitude; }
    public String getKdjStatus() { return kdjStatus; }
    public void setKdjStatus(String kdjStatus) { this.kdjStatus = kdjStatus; }
    public Double getYesterdayChange() { return yesterdayChange; }
    public void setYesterdayChange(Double yesterdayChange) { this.yesterdayChange = yesterdayChange; }
}

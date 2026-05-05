package com.example.stock.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class RealTimeQuote {
    private String code;
    private String name;
    @JsonProperty("current_price")
    private double currentPrice;
    @JsonProperty("yesterday_close")
    private double yesterdayClose;
    @JsonProperty("open_price")
    private double openPrice;
    private double high;
    private double low;
    private long volume;
    private double amount;
    @JsonProperty("change")
    private double priceChange;
    @JsonProperty("change_percent")
    private double changePercent;
    @JsonProperty("turnover_rate")
    private double turnoverRate;
    @JsonProperty("pe_ratio")
    private double peRatio;
    @JsonProperty("pb_ratio")
    private double pbRatio;
    @JsonProperty("market_cap")
    private double totalMarketCap;
    @JsonProperty("amplitude")
    private double amplitude;
    @JsonProperty("volume_ratio")
    private double volumeRatio;
    private String market;
    private String timestamp;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public double getCurrentPrice() { return currentPrice; }
    public void setCurrentPrice(double currentPrice) { this.currentPrice = currentPrice; }
    public double getYesterdayClose() { return yesterdayClose; }
    public void setYesterdayClose(double yesterdayClose) { this.yesterdayClose = yesterdayClose; }
    public double getOpenPrice() { return openPrice; }
    public void setOpenPrice(double openPrice) { this.openPrice = openPrice; }
    public double getHigh() { return high; }
    public void setHigh(double high) { this.high = high; }
    public double getLow() { return low; }
    public void setLow(double low) { this.low = low; }
    public long getVolume() { return volume; }
    public void setVolume(long volume) { this.volume = volume; }
    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }
    public double getPriceChange() { return priceChange; }
    public void setPriceChange(double priceChange) { this.priceChange = priceChange; }
    public double getChangePercent() { return changePercent; }
    public void setChangePercent(double changePercent) { this.changePercent = changePercent; }
    public double getTurnoverRate() { return turnoverRate; }
    public void setTurnoverRate(double turnoverRate) { this.turnoverRate = turnoverRate; }
    public double getPeRatio() { return peRatio; }
    public void setPeRatio(double peRatio) { this.peRatio = peRatio; }
    public double getPbRatio() { return pbRatio; }
    public void setPbRatio(double pbRatio) { this.pbRatio = pbRatio; }
    public double getTotalMarketCap() { return totalMarketCap; }
    public void setTotalMarketCap(double totalMarketCap) { this.totalMarketCap = totalMarketCap; }
    public double getAmplitude() { return amplitude; }
    public void setAmplitude(double amplitude) { this.amplitude = amplitude; }
    public double getVolumeRatio() { return volumeRatio; }
    public void setVolumeRatio(double volumeRatio) { this.volumeRatio = volumeRatio; }
    public String getMarket() { return market; }
    public void setMarket(String market) { this.market = market; }
    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
}

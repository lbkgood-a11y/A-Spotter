package com.example.stock.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class KLinePoint {
    private String date;
    private double open;
    @JsonProperty("close")
    private double closePrice;
    private double high;
    private double low;
    private long volume;
    private double amount;
    private double amplitude;
    @JsonProperty("change_percent")
    private double changePercent;
    @JsonProperty("change")
    private double priceChange;
    @JsonProperty("turnover_rate")
    private double turnoverRate;

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public double getOpen() { return open; }
    public void setOpen(double open) { this.open = open; }
    public double getClosePrice() { return closePrice; }
    public void setClosePrice(double closePrice) { this.closePrice = closePrice; }
    public double getHigh() { return high; }
    public void setHigh(double high) { this.high = high; }
    public double getLow() { return low; }
    public void setLow(double low) { this.low = low; }
    public long getVolume() { return volume; }
    public void setVolume(long volume) { this.volume = volume; }
    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }
    public double getAmplitude() { return amplitude; }
    public void setAmplitude(double amplitude) { this.amplitude = amplitude; }
    public double getChangePercent() { return changePercent; }
    public void setChangePercent(double changePercent) { this.changePercent = changePercent; }
    public double getPriceChange() { return priceChange; }
    public void setPriceChange(double priceChange) { this.priceChange = priceChange; }
    public double getTurnoverRate() { return turnoverRate; }
    public void setTurnoverRate(double turnoverRate) { this.turnoverRate = turnoverRate; }
}

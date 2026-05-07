package com.example.stock.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public class MarketOverview {

    @JsonProperty("indices")
    private List<IndexQuote> indices;

    @JsonProperty("advance_count")
    private int advanceCount;

    @JsonProperty("decline_count")
    private int declineCount;

    @JsonProperty("advance_decline_ratio")
    private double advanceDeclineRatio;

    @JsonProperty("market_temperature")
    private int marketTemperature;

    @JsonProperty("temperature_label")
    private String temperatureLabel;

    @JsonProperty("sector_hotspots")
    private List<SectorHotspot> sectorHotspots;

    @JsonProperty("hot_stocks")
    private List<HotStock> hotStocks;

    // Getters & setters
    public List<IndexQuote> getIndices() { return indices; }
    public void setIndices(List<IndexQuote> indices) { this.indices = indices; }
    public int getAdvanceCount() { return advanceCount; }
    public void setAdvanceCount(int advanceCount) { this.advanceCount = advanceCount; }
    public int getDeclineCount() { return declineCount; }
    public void setDeclineCount(int declineCount) { this.declineCount = declineCount; }
    public double getAdvanceDeclineRatio() { return advanceDeclineRatio; }
    public void setAdvanceDeclineRatio(double advanceDeclineRatio) { this.advanceDeclineRatio = advanceDeclineRatio; }
    public int getMarketTemperature() { return marketTemperature; }
    public void setMarketTemperature(int marketTemperature) { this.marketTemperature = marketTemperature; }
    public String getTemperatureLabel() { return temperatureLabel; }
    public void setTemperatureLabel(String temperatureLabel) { this.temperatureLabel = temperatureLabel; }
    public List<SectorHotspot> getSectorHotspots() { return sectorHotspots; }
    public void setSectorHotspots(List<SectorHotspot> sectorHotspots) { this.sectorHotspots = sectorHotspots; }
    public List<HotStock> getHotStocks() { return hotStocks; }
    public void setHotStocks(List<HotStock> hotStocks) { this.hotStocks = hotStocks; }

    public static class IndexQuote {
        @JsonProperty("code") private String code;
        @JsonProperty("name") private String name;
        @JsonProperty("current_price") private double currentPrice;
        @JsonProperty("change_percent") private double changePercent;
        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public double getCurrentPrice() { return currentPrice; }
        public void setCurrentPrice(double currentPrice) { this.currentPrice = currentPrice; }
        public double getChangePercent() { return changePercent; }
        public void setChangePercent(double changePercent) { this.changePercent = changePercent; }
    }

    public static class SectorHotspot {
        @JsonProperty("sector_name") private String sectorName;
        @JsonProperty("avg_change_percent") private double avgChangePercent;
        @JsonProperty("advance_count") private int advanceCount;
        @JsonProperty("decline_count") private int declineCount;
        @JsonProperty("total_count") private int totalCount;
        @JsonProperty("score") private double score;
        @JsonProperty("hottest_stock") private String hottestStock;
        public String getSectorName() { return sectorName; }
        public void setSectorName(String sectorName) { this.sectorName = sectorName; }
        public double getAvgChangePercent() { return avgChangePercent; }
        public void setAvgChangePercent(double avgChangePercent) { this.avgChangePercent = avgChangePercent; }
        public int getAdvanceCount() { return advanceCount; }
        public void setAdvanceCount(int advanceCount) { this.advanceCount = advanceCount; }
        public int getDeclineCount() { return declineCount; }
        public void setDeclineCount(int declineCount) { this.declineCount = declineCount; }
        public int getTotalCount() { return totalCount; }
        public void setTotalCount(int totalCount) { this.totalCount = totalCount; }
        public double getScore() { return score; }
        public void setScore(double score) { this.score = score; }
        public String getHottestStock() { return hottestStock; }
        public void setHottestStock(String hottestStock) { this.hottestStock = hottestStock; }
    }

    public static class HotStock {
        @JsonProperty("code") private String code;
        @JsonProperty("name") private String name;
        @JsonProperty("change_percent") private double changePercent;
        @JsonProperty("current_price") private double currentPrice;
        @JsonProperty("volume") private long volume;
        @JsonProperty("volume_ratio") private double volumeRatio;
        @JsonProperty("sector") private String sector;
        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public double getChangePercent() { return changePercent; }
        public void setChangePercent(double changePercent) { this.changePercent = changePercent; }
        public double getCurrentPrice() { return currentPrice; }
        public void setCurrentPrice(double currentPrice) { this.currentPrice = currentPrice; }
        public long getVolume() { return volume; }
        public void setVolume(long volume) { this.volume = volume; }
        public double getVolumeRatio() { return volumeRatio; }
        public void setVolumeRatio(double volumeRatio) { this.volumeRatio = volumeRatio; }
        public String getSector() { return sector; }
        public void setSector(String sector) { this.sector = sector; }
    }
}

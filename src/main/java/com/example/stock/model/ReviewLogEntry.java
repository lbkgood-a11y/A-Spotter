package com.example.stock.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

public class ReviewLogEntry {

    @JsonProperty("id")
    private String id;
    @JsonProperty("code")
    private String code;
    @JsonProperty("name")
    private String name;
    @JsonProperty("timestamp")
    private long timestamp;
    @JsonProperty("date")
    private String date;
    @JsonProperty("notes")
    private String notes;
    @JsonProperty("entry_price")
    private Double entryPrice;
    @JsonProperty("direction")
    private String direction; // "做多" or "做空"
    @JsonProperty("result")
    private String result;    // "待记录" / "止盈" / "止损" / "持有中"
    @JsonProperty("exit_price")
    private Double exitPrice;
    @JsonProperty("pnl_percent")
    private Double pnlPercent;
    @JsonProperty("indicators")
    private Map<String, Object> indicators;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public Double getEntryPrice() { return entryPrice; }
    public void setEntryPrice(Double entryPrice) { this.entryPrice = entryPrice; }
    public String getDirection() { return direction; }
    public void setDirection(String direction) { this.direction = direction; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public Double getExitPrice() { return exitPrice; }
    public void setExitPrice(Double exitPrice) { this.exitPrice = exitPrice; }
    public Double getPnlPercent() { return pnlPercent; }
    public void setPnlPercent(Double pnlPercent) { this.pnlPercent = pnlPercent; }
    public Map<String, Object> getIndicators() { return indicators; }
    public void setIndicators(Map<String, Object> indicators) { this.indicators = indicators; }
}

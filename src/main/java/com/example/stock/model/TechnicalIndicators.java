package com.example.stock.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class TechnicalIndicators {

    // Moving Averages (latest values)
    @JsonProperty("ma5")
    private Double ma5;
    @JsonProperty("ma10")
    private Double ma10;
    @JsonProperty("ma20")
    private Double ma20;
    @JsonProperty("ma60")
    private Double ma60;

    // RSI
    @JsonProperty("rsi6")
    private Double rsi6;
    @JsonProperty("rsi12")
    private Double rsi12;
    @JsonProperty("rsi24")
    private Double rsi24;

    // MACD
    @JsonProperty("macd")
    private MacdResult macd;

    // Bollinger Bands
    @JsonProperty("bollinger")
    private BollingerResult bollinger;

    // MA Arrangement
    @JsonProperty("ma_arrangement")
    private String maArrangement;

    // KDJ
    @JsonProperty("kdj")
    private KdjResult kdj;

    // Volume
    @JsonProperty("volume_ma5")
    private Double volumeMa5;
    @JsonProperty("volume_ma10")
    private Double volumeMa10;

    // Signals
    @JsonProperty("ma_golden_cross")
    private boolean maGoldenCross;
    @JsonProperty("ma_death_cross")
    private boolean maDeathCross;
    @JsonProperty("rsi_overbought")
    private boolean rsiOverbought;
    @JsonProperty("rsi_oversold")
    private boolean rsiOversold;
    @JsonProperty("macd_golden_cross")
    private boolean macdGoldenCross;
    @JsonProperty("macd_death_cross")
    private boolean macdDeathCross;

    // == New indicators ==
    // EMA dual system
    @JsonProperty("ema12")
    private Double ema12;
    @JsonProperty("ema26")
    private Double ema26;
    @JsonProperty("ema_golden_cross")
    private boolean emaGoldenCross;
    @JsonProperty("ema_death_cross")
    private boolean emaDeathCross;

    // SuperTrend
    @JsonProperty("super_trend")
    private String superTrend; // "up" or "down"
    @JsonProperty("super_trend_value")
    private Double superTrendValue;

    // WR (Williams %R)
    @JsonProperty("wr_10")
    private Double wr10;

    // CCI
    @JsonProperty("cci_20")
    private Double cci20;

    // OBV
    @JsonProperty("obv")
    private Long obv;
    @JsonProperty("obv_trend")
    private String obvTrend; // "rising" or "falling"

    // Price above MA60
    @JsonProperty("price_above_ma60")
    private boolean priceAboveMa60;

    // === Risk/Divergence fields ===
    @JsonProperty("rsi_bearish_divergence")
    private boolean rsiBearishDivergence;
    @JsonProperty("recent_run_up_20")
    private Double recentRunUp20; // % gain in last 20 days

    // ATR
    @JsonProperty("atr_14")
    private Double atr14;

    // === Existing getters/setters ===
    public Double getMa5() { return ma5; }
    public void setMa5(Double ma5) { this.ma5 = ma5; }
    public Double getMa10() { return ma10; }
    public void setMa10(Double ma10) { this.ma10 = ma10; }
    public Double getMa20() { return ma20; }
    public void setMa20(Double ma20) { this.ma20 = ma20; }
    public Double getMa60() { return ma60; }
    public void setMa60(Double ma60) { this.ma60 = ma60; }
    public Double getRsi6() { return rsi6; }
    public void setRsi6(Double rsi6) { this.rsi6 = rsi6; }
    public Double getRsi12() { return rsi12; }
    public void setRsi12(Double rsi12) { this.rsi12 = rsi12; }
    public Double getRsi24() { return rsi24; }
    public void setRsi24(Double rsi24) { this.rsi24 = rsi24; }
    public MacdResult getMacd() { return macd; }
    public void setMacd(MacdResult macd) { this.macd = macd; }
    public BollingerResult getBollinger() { return bollinger; }
    public void setBollinger(BollingerResult bollinger) { this.bollinger = bollinger; }
    public String getMaArrangement() { return maArrangement; }
    public void setMaArrangement(String maArrangement) { this.maArrangement = maArrangement; }
    public KdjResult getKdj() { return kdj; }
    public void setKdj(KdjResult kdj) { this.kdj = kdj; }
    public Double getVolumeMa5() { return volumeMa5; }
    public void setVolumeMa5(Double volumeMa5) { this.volumeMa5 = volumeMa5; }
    public Double getVolumeMa10() { return volumeMa10; }
    public void setVolumeMa10(Double volumeMa10) { this.volumeMa10 = volumeMa10; }
    public boolean isMaGoldenCross() { return maGoldenCross; }
    public void setMaGoldenCross(boolean maGoldenCross) { this.maGoldenCross = maGoldenCross; }
    public boolean isMaDeathCross() { return maDeathCross; }
    public void setMaDeathCross(boolean maDeathCross) { this.maDeathCross = maDeathCross; }
    public boolean isRsiOverbought() { return rsiOverbought; }
    public void setRsiOverbought(boolean rsiOverbought) { this.rsiOverbought = rsiOverbought; }
    public boolean isRsiOversold() { return rsiOversold; }
    public void setRsiOversold(boolean rsiOversold) { this.rsiOversold = rsiOversold; }
    public boolean isMacdGoldenCross() { return macdGoldenCross; }
    public void setMacdGoldenCross(boolean macdGoldenCross) { this.macdGoldenCross = macdGoldenCross; }
    public boolean isMacdDeathCross() { return macdDeathCross; }
    public void setMacdDeathCross(boolean macdDeathCross) { this.macdDeathCross = macdDeathCross; }

    // === New getters/setters ===
    public Double getEma12() { return ema12; }
    public void setEma12(Double ema12) { this.ema12 = ema12; }
    public Double getEma26() { return ema26; }
    public void setEma26(Double ema26) { this.ema26 = ema26; }
    public boolean isEmaGoldenCross() { return emaGoldenCross; }
    public void setEmaGoldenCross(boolean emaGoldenCross) { this.emaGoldenCross = emaGoldenCross; }
    public boolean isEmaDeathCross() { return emaDeathCross; }
    public void setEmaDeathCross(boolean emaDeathCross) { this.emaDeathCross = emaDeathCross; }
    public String getSuperTrend() { return superTrend; }
    public void setSuperTrend(String superTrend) { this.superTrend = superTrend; }
    public Double getSuperTrendValue() { return superTrendValue; }
    public void setSuperTrendValue(Double superTrendValue) { this.superTrendValue = superTrendValue; }
    public Double getWr10() { return wr10; }
    public void setWr10(Double wr10) { this.wr10 = wr10; }
    public Double getCci20() { return cci20; }
    public void setCci20(Double cci20) { this.cci20 = cci20; }
    public Long getObv() { return obv; }
    public void setObv(Long obv) { this.obv = obv; }
    public String getObvTrend() { return obvTrend; }
    public void setObvTrend(String obvTrend) { this.obvTrend = obvTrend; }
    public boolean isPriceAboveMa60() { return priceAboveMa60; }
    public void setPriceAboveMa60(boolean priceAboveMa60) { this.priceAboveMa60 = priceAboveMa60; }

    public boolean isRsiBearishDivergence() { return rsiBearishDivergence; }
    public void setRsiBearishDivergence(boolean rsiBearishDivergence) { this.rsiBearishDivergence = rsiBearishDivergence; }
    public Double getRecentRunUp20() { return recentRunUp20; }
    public void setRecentRunUp20(Double recentRunUp20) { this.recentRunUp20 = recentRunUp20; }

    public Double getAtr14() { return atr14; }
    public void setAtr14(Double atr14) { this.atr14 = atr14; }

    // === Inner classes ===
    public static class MacdResult {
        @JsonProperty("dif") private double dif;
        @JsonProperty("dea") private double dea;
        @JsonProperty("histogram") private double histogram;
        public double getDif() { return dif; }
        public void setDif(double dif) { this.dif = dif; }
        public double getDea() { return dea; }
        public void setDea(double dea) { this.dea = dea; }
        public double getHistogram() { return histogram; }
        public void setHistogram(double histogram) { this.histogram = histogram; }
    }

    public static class BollingerResult {
        @JsonProperty("middle") private double middle;
        @JsonProperty("upper") private double upper;
        @JsonProperty("lower") private double lower;
        public double getMiddle() { return middle; }
        public void setMiddle(double middle) { this.middle = middle; }
        public double getUpper() { return upper; }
        public void setUpper(double upper) { this.upper = upper; }
        public double getLower() { return lower; }
        public void setLower(double lower) { this.lower = lower; }
    }

    public static class KdjResult {
        @JsonProperty("k") private double k;
        @JsonProperty("d") private double d;
        @JsonProperty("j") private double j;
        public double getK() { return k; }
        public void setK(double k) { this.k = k; }
        public double getD() { return d; }
        public void setD(double d) { this.d = d; }
        public double getJ() { return j; }
        public void setJ(double j) { this.j = j; }
    }
}

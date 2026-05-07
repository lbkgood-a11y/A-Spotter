package com.example.stock.service;

import com.example.stock.model.KLinePoint;
import com.example.stock.model.TechnicalIndicators;
import com.example.stock.model.TechnicalIndicators.MacdResult;
import com.example.stock.model.TechnicalIndicators.BollingerResult;
import com.example.stock.model.TechnicalIndicators.KdjResult;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TechnicalIndicatorService {

    public TechnicalIndicators compute(List<KLinePoint> history) {
        TechnicalIndicators ti = new TechnicalIndicators();

        if (history == null || history.size() < 5) return ti;

        int size = history.size();
        double[] close = history.stream().mapToDouble(KLinePoint::getClosePrice).toArray();
        double[] volume = history.stream().mapToDouble(KLinePoint::getVolume).toArray();
        double[] high = history.stream().mapToDouble(KLinePoint::getHigh).toArray();
        double[] low = history.stream().mapToDouble(KLinePoint::getLow).toArray();

        // Moving Averages
        if (size >= 5) ti.setMa5(sma(close, 5));
        if (size >= 10) ti.setMa10(sma(close, 10));
        if (size >= 20) ti.setMa20(sma(close, 20));
        if (size >= 60) ti.setMa60(sma(close, 60));

        // RSI
        if (size >= 7) ti.setRsi6(rsi(close, 6));
        if (size >= 13) ti.setRsi12(rsi(close, 12));
        if (size >= 25) ti.setRsi24(rsi(close, 24));

        // MACD
        if (size >= 26) ti.setMacd(macd(close));

        // Bollinger Bands
        if (size >= 20) ti.setBollinger(bollinger(close, 20));

        // KDJ
        if (size >= 9) ti.setKdj(kdj(close, high, low));

        // Volume
        if (size >= 5) ti.setVolumeMa5(sma(volume, 5));
        if (size >= 10) ti.setVolumeMa10(sma(volume, 10));

        // Signal detection
        ti.setMa5(ensure(ti.getMa5()));
        ti.setMa10(ensure(ti.getMa10()));
        ti.setMa20(ensure(ti.getMa20()));
        ti.setMa60(ensure(ti.getMa60()));

        // MA Arrangement
        ti.setMaArrangement(detectMaArrangement(ti));

        // Golden cross / Death cross: MA5 vs MA20
        if (ti.getMa5() != null && ti.getMa20() != null) {
            if (size >= 6) {
                double prevMa5 = sma(close, 5, size - 2);
                double prevMa20 = sma(close, 20, size - 2);
                ti.setMaGoldenCross(prevMa5 <= prevMa20 && ti.getMa5() > ti.getMa20());
                ti.setMaDeathCross(prevMa5 >= prevMa20 && ti.getMa5() < ti.getMa20());
            }
        }

        // RSI overbought/oversold
        ti.setRsiOverbought(ti.getRsi6() != null && (ti.getRsi6() > 70));
        ti.setRsiOversold(ti.getRsi6() != null && (ti.getRsi6() < 30));

        // MACD cross
        // Need at least 2 MACD values for crossover detection — skip for now,
        // the analysis service can derive from trend

        // === New indicators ===
        // EMA 12/26
        if (size >= 26) {
            double[] ema12Arr = ema(close, 12);
            double[] ema26Arr = ema(close, 26);
            ti.setEma12(Math.round(ema12Arr[size - 1] * 100.0) / 100.0);
            ti.setEma26(Math.round(ema26Arr[size - 1] * 100.0) / 100.0);
            // EMA crossover detection
            if (size >= 27) {
                double prevEma12 = ema12Arr[size - 2];
                double prevEma26 = ema26Arr[size - 2];
                ti.setEmaGoldenCross(prevEma12 <= prevEma26 && ti.getEma12() > ti.getEma26());
                ti.setEmaDeathCross(prevEma12 >= prevEma26 && ti.getEma12() < ti.getEma26());
            }
        }

        // SuperTrend (ATR 14, multiplier 3)
        if (size >= 15) {
            double[] superTrend = superTrend(high, low, close, 14, 3.0);
            String stStatus = superTrend[size - 1] > 0 ? "up" : "down";
            ti.setSuperTrend(stStatus);
            ti.setSuperTrendValue(superTrend[size - 1]);
        }

        // ATR(14)
        if (size >= 15) {
            double[] atrArr = atr(high, low, close, 14);
            ti.setAtr14(Math.round(atrArr[size - 1] * 100.0) / 100.0);
        }

        // Price above MA60
        if (ti.getMa60() != null && close[size - 1] > ti.getMa60()) {
            ti.setPriceAboveMa60(true);
        }

        // WR (Williams %R, 10-day)
        if (size >= 10) {
            ti.setWr10(Math.round(wr(high, low, close, 10, size - 1) * 100.0) / 100.0);
        }

        // CCI (20-day)
        if (size >= 21) {
            ti.setCci20(Math.round(cci(high, low, close, 20) * 100.0) / 100.0);
        }

        // OBV
        if (size >= 2) {
            long obvVal = obv(close, volume);
            ti.setObv(obvVal);
            // OBV trend: compare first half vs second half
            int half = size / 2;
            long obvFirst = obvRange(close, volume, 0, half);
            long obvSecond = obvRange(close, volume, half, size - 1);
            ti.setObvTrend(obvSecond > obvFirst ? "rising" : "falling");
        }

        // === Bearish divergence & risk ===
        // Recent run-up: max % gain from trough to peak in last 20 days
        if (size >= 20) {
            double min20 = Double.MAX_VALUE, max20 = Double.MIN_VALUE;
            for (int i = size - 20; i < size; i++) {
                if (close[i] < min20) min20 = close[i];
                if (close[i] > max20) max20 = close[i];
            }
            ti.setRecentRunUp20((max20 / min20 - 1) * 100);
        }

        // RSI bearish divergence: price made higher high but RSI made lower high
        if (size >= 20 && ti.getRsi6() != null) {
            int lookback = Math.min(14, size - 7);
            int startIdx = size - lookback;
            int highestIdx = size - 1;
            for (int i = startIdx; i < size; i++) {
                if (close[i] > close[highestIdx]) {
                    highestIdx = i;
                }
            }
            if (highestIdx < size - 1 && highestIdx >= 6) {
                double rsiAtHigh = rsiAtIndex(close, 6, highestIdx);
                if (rsiAtHigh > ti.getRsi6() + 5) {
                    ti.setRsiBearishDivergence(true);
                }
            }
        }

        return ti;
    }

    // Simple Moving Average for the full series: latest N days
    private double sma(double[] values, int period) {
        return sma(values, period, values.length - 1);
    }

    private double sma(double[] values, int period, int endIdx) {
        if (endIdx < period - 1) return 0;
        double sum = 0;
        for (int i = endIdx - period + 1; i <= endIdx; i++) {
            sum += values[i];
        }
        return sum / period;
    }

    // RSI at a specific index
    private double rsiAtIndex(double[] close, int period, int endIdx) {
        if (endIdx < period) return 50;
        int startIdx = endIdx - period;
        double gain = 0, loss = 0;
        for (int i = startIdx + 1; i <= endIdx; i++) {
            double diff = close[i] - close[i - 1];
            if (diff > 0) gain += diff;
            else loss -= diff;
        }
        double avgGain = gain / period;
        double avgLoss = loss / period;
        if (avgLoss == 0) return 100;
        return 100 - 100 / (1 + avgGain / avgLoss);
    }

    // RSI: RSI = 100 - 100 / (1 + avgGain / avgLoss)
    private double rsi(double[] close, int period) {
        int endIdx = close.length - 1;
        int startIdx = endIdx - period;
        if (startIdx < 0) return 50;

        double gain = 0, loss = 0;
        for (int i = startIdx + 1; i <= endIdx; i++) {
            double diff = close[i] - close[i - 1];
            if (diff > 0) gain += diff;
            else loss -= diff;
        }

        double avgGain = gain / period;
        double avgLoss = loss / period;

        if (avgLoss == 0) return 100;
        double rs = avgGain / avgLoss;
        return 100 - 100 / (1 + rs);
    }

    // MACD: EMA(12) - EMA(26), Signal = EMA(9) of MACD
    private MacdResult macd(double[] close) {
        double[] ema12 = ema(close, 12);
        double[] ema26 = ema(close, 26);

        int size = close.length;
        double[] macdLine = new double[size];
        for (int i = 0; i < size; i++) {
            macdLine[i] = ema12[i] - ema26[i];
        }

        double[] signal = ema(macdLine, 9);
        int last = size - 1;

        MacdResult result = new MacdResult();
        result.setDif(Math.round(macdLine[last] * 100.0) / 100.0);
        result.setDea(Math.round(signal[last] * 100.0) / 100.0);
        result.setHistogram(Math.round((macdLine[last] - signal[last]) * 100.0) / 100.0);
        return result;
    }

    // Exponential Moving Average (full series)
    private double[] ema(double[] values, int period) {
        int size = values.length;
        double[] result = new double[size];
        double multiplier = 2.0 / (period + 1);

        result[0] = values[0];
        for (int i = 1; i < size; i++) {
            result[i] = (values[i] - result[i - 1]) * multiplier + result[i - 1];
        }
        return result;
    }

    // Bollinger Bands: MA(20) ± 2 * StdDev(20)
    private BollingerResult bollinger(double[] close, int period) {
        int endIdx = close.length - 1;
        int startIdx = endIdx - period + 1;

        double ma = sma(close, period);
        double sumSq = 0;
        for (int i = startIdx; i <= endIdx; i++) {
            sumSq += Math.pow(close[i] - ma, 2);
        }
        double stdDev = Math.sqrt(sumSq / period);

        BollingerResult result = new BollingerResult();
        result.setMiddle(Math.round(ma * 100.0) / 100.0);
        result.setUpper(Math.round((ma + 2 * stdDev) * 100.0) / 100.0);
        result.setLower(Math.round((ma - 2 * stdDev) * 100.0) / 100.0);
        return result;
    }

    // KDJ: K=2/3*prevK+1/3*RSV, D=2/3*prevD+1/3*K, J=3K-2D
    private KdjResult kdj(double[] close, double[] high, double[] low) {
        int size = close.length;
        int period = 9;

        // First RSV uses the first 9 days
        double firstHigh = max(high, 0, period - 1);
        double firstLow = min(low, 0, period - 1);
        double firstRsv = (firstHigh == firstLow) ? 50 :
                (close[period - 1] - firstLow) / (firstHigh - firstLow) * 100;

        double k = firstRsv;
        double d = firstRsv;

        for (int i = period; i < size; i++) {
            double h = max(high, i - period + 1, i);
            double l = min(low, i - period + 1, i);
            double rsv = (h == l) ? 50 : (close[i] - l) / (h - l) * 100;

            k = 2.0 / 3 * k + 1.0 / 3 * rsv;
            d = 2.0 / 3 * d + 1.0 / 3 * k;
        }

        double j = 3 * k - 2 * d;

        KdjResult result = new KdjResult();
        result.setK(Math.round(k * 100.0) / 100.0);
        result.setD(Math.round(d * 100.0) / 100.0);
        result.setJ(Math.round(j * 100.0) / 100.0);
        return result;
    }

    // MA Arrangement: detect bull/bear/flat pattern
    private String detectMaArrangement(TechnicalIndicators ti) {
        Double ma5 = ti.getMa5();
        Double ma10 = ti.getMa10();
        Double ma20 = ti.getMa20();
        Double ma60 = ti.getMa60();

        if (ma5 == null || ma10 == null || ma20 == null) return null;

        // 多头排列
        if (ma5 > ma10 && ma10 > ma20 && (ma60 == null || ma20 > ma60)) {
            return "多头排列";
        }
        // 空头排列
        if (ma5 < ma10 && ma10 < ma20 && (ma60 == null || ma20 < ma60)) {
            return "空头排列";
        }
        // 均线粘合 — all close to each other (< 1.5% apart)
        double avg = (ma5 + ma10 + ma20) / 3;
        double maxDev = Math.max(Math.abs(ma5 - avg), Math.abs(ma10 - avg));
        maxDev = Math.max(maxDev, Math.abs(ma20 - avg));
        if (ma60 != null) maxDev = Math.max(maxDev, Math.abs(ma60 - avg));

        if (maxDev / avg < 0.015) {
            return "均线粘合";
        }
        return null;
    }

    private double max(double[] values, int start, int end) {
        double m = values[start];
        for (int i = start + 1; i <= end; i++) {
            if (values[i] > m) m = values[i];
        }
        return m;
    }

    private double min(double[] values, int start, int end) {
        double m = values[start];
        for (int i = start + 1; i <= end; i++) {
            if (values[i] < m) m = values[i];
        }
        return m;
    }

    private Double ensure(Double v) {
        return (v == null || v == 0.0) ? null : v;
    }

    // ===== New indicator methods =====

    // Williams %R: (highestHigh - close) / (highestHigh - lowestLow) * -100
    private double wr(double[] high, double[] low, double[] close, int period, int endIdx) {
        int startIdx = endIdx - period + 1;
        double hh = max(high, startIdx, endIdx);
        double ll = min(low, startIdx, endIdx);
        if (hh == ll) return -50;
        return (hh - close[endIdx]) / (hh - ll) * -100;
    }

    // CCI: (TP - SMA(TP)) / (0.015 * MeanDeviation)
    private double cci(double[] high, double[] low, double[] close, int period) {
        int size = close.length;
        int endIdx = size - 1;
        int startIdx = endIdx - period + 1;

        double[] tp = new double[size];
        for (int i = 0; i < size; i++) {
            tp[i] = (high[i] + low[i] + close[i]) / 3.0;
        }

        double smaTp = sma(tp, period);
        double meanDev = 0;
        for (int i = startIdx; i <= endIdx; i++) {
            meanDev += Math.abs(tp[i] - smaTp);
        }
        meanDev /= period;

        if (meanDev == 0) return 0;
        return (tp[endIdx] - smaTp) / (0.015 * meanDev);
    }

    // SuperTrend: returns array where value > 0 = up trend, < 0 = down trend (abs = band)
    private double[] superTrend(double[] high, double[] low, double[] close, int period, double multiplier) {
        int size = close.length;
        double[] atr = atr(high, low, close, period);

        double[] upper = new double[size];
        double[] lower = new double[size];
        double[] result = new double[size];

        for (int i = 0; i < size; i++) {
            double hl2 = (high[i] + low[i]) / 2.0;
            upper[i] = hl2 + multiplier * atr[i];
            lower[i] = hl2 - multiplier * atr[i];
        }

        // Determine trend direction
        boolean uptrend = true;
        for (int i = period; i < size; i++) {
            if (uptrend) {
                if (close[i] < lower[i]) {
                    uptrend = false;
                } else {
                    lower[i] = Math.max(lower[i], lower[i - 1]);
                }
            } else {
                if (close[i] > upper[i]) {
                    uptrend = true;
                } else {
                    upper[i] = Math.min(upper[i], upper[i - 1]);
                }
            }
            result[i] = uptrend ? upper[i] : -lower[i];
        }

        // Fill initial values
        for (int i = 0; i < period; i++) {
            result[i] = 0;
        }

        return result;
    }

    // ATR: Average True Range using EMA smoothing
    private double[] atr(double[] high, double[] low, double[] close, int period) {
        int size = close.length;
        double[] tr = new double[size];
        tr[0] = high[0] - low[0];

        for (int i = 1; i < size; i++) {
            double hl = high[i] - low[i];
            double hc = Math.abs(high[i] - close[i - 1]);
            double lc = Math.abs(low[i] - close[i - 1]);
            tr[i] = Math.max(hl, Math.max(hc, lc));
        }

        // EMA of TR
        double[] atrValues = new double[size];
        atrValues[0] = tr[0];
        double multiplier = 2.0 / (period + 1);
        for (int i = 1; i < size; i++) {
            atrValues[i] = (tr[i] - atrValues[i - 1]) * multiplier + atrValues[i - 1];
        }
        return atrValues;
    }

    // OBV: On-Balance Volume
    private long obv(double[] close, double[] volume) {
        int size = close.length;
        long obvVal = 0;
        for (int i = 1; i < size; i++) {
            if (close[i] > close[i - 1]) {
                obvVal += (long) volume[i];
            } else if (close[i] < close[i - 1]) {
                obvVal -= (long) volume[i];
            }
        }
        return obvVal;
    }

    // OBV over a range (for trend comparison)
    private long obvRange(double[] close, double[] volume, int start, int end) {
        long obvVal = 0;
        for (int i = Math.max(1, start); i <= end; i++) {
            if (close[i] > close[i - 1]) {
                obvVal += (long) volume[i];
            } else if (close[i] < close[i - 1]) {
                obvVal -= (long) volume[i];
            }
        }
        return obvVal;
    }
}

package com.example.stock.service;

import com.example.stock.model.*;
import com.example.stock.model.StockAnalysis.Signal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class StockAnalysisService {

    @Autowired
    private QuoteFetcherService quoteFetcher;

    @Autowired
    private HistoryFetcherService historyFetcher;

    @Autowired
    private TechnicalIndicatorService indicatorService;

    public StockAnalysis analyze(String code) {
        RealTimeQuote quote = quoteFetcher.fetchQuote(code);
        List<KLinePoint> history = historyFetcher.fetchKLines(code, 60);
        TechnicalIndicators indicators = indicatorService.compute(history);

        StockAnalysis analysis = new StockAnalysis();
        analysis.setQuote(quote);
        analysis.setIndicators(indicators);
        analysis.setSignals(generateSignals(quote, indicators));
        analysis.setSuggestion(determineSuggestion(analysis.getSignals()));

        int buyCount = (int) analysis.getSignals().stream().filter(s -> "BUY".equals(s.getType())).count();
        int sellCount = (int) analysis.getSignals().stream().filter(s -> "SELL".equals(s.getType())).count();
        analysis.setBuySignalCount(buyCount);
        analysis.setSellSignalCount(sellCount);

        return analysis;
    }

    private List<Signal> generateSignals(RealTimeQuote quote, TechnicalIndicators ti) {
        List<Signal> signals = new ArrayList<>();
        double price = quote.getCurrentPrice();

        // Price vs MA
        if (ti.getMa5() != null) {
            if (price > ti.getMa5()) signals.add(new Signal("BUY", "价格在MA5之上，短期趋势偏多", 3));
            else signals.add(new Signal("SELL", "价格在MA5之下，短期趋势偏空", 3));
        }
        if (ti.getMa20() != null) {
            if (price > ti.getMa20()) signals.add(new Signal("BUY", "价格在MA20之上，中期趋势偏多", 3));
            else signals.add(new Signal("SELL", "价格在MA20之下，中期趋势偏空", 3));
        }

        // RSI
        if (ti.getRsi6() != null) {
            if (ti.getRsi6() < 30) signals.add(new Signal("BUY", "RSI(6)=" + String.format("%.1f", ti.getRsi6()) + " 超卖区，可能反弹", 4));
            else if (ti.getRsi6() > 70) signals.add(new Signal("SELL", "RSI(6)=" + String.format("%.1f", ti.getRsi6()) + " 超买区，可能回调", 4));
            else signals.add(new Signal("NEUTRAL", "RSI(6)=" + String.format("%.1f", ti.getRsi6()) + " 中性区间", 1));
        }

        // MACD
        if (ti.getMacd() != null) {
            if (ti.getMacd().getHistogram() > 0 && ti.getMacd().getDif() > ti.getMacd().getDea()) {
                signals.add(new Signal("BUY", "MACD金叉，DIF在DEA之上", 5));
            } else if (ti.getMacd().getHistogram() < 0 && ti.getMacd().getDif() < ti.getMacd().getDea()) {
                signals.add(new Signal("SELL", "MACD死叉，DIF在DEA之下", 5));
            } else if (ti.getMacd().getHistogram() > 0) {
                signals.add(new Signal("NEUTRAL", "MACD红柱，空头减弱", 2));
            } else {
                signals.add(new Signal("NEUTRAL", "MACD绿柱，多头减弱", 2));
            }
        }

        // MA crossover
        if (ti.isMaGoldenCross()) signals.add(new Signal("BUY", "MA5上穿MA20，金叉信号", 5));
        if (ti.isMaDeathCross()) signals.add(new Signal("SELL", "MA5下穿MA20，死叉信号", 5));

        // Bollinger Bands
        if (ti.getBollinger() != null) {
            if (price < ti.getBollinger().getLower()) {
                signals.add(new Signal("BUY", "价格触及布林下轨，超卖", 3));
            } else if (price > ti.getBollinger().getUpper()) {
                signals.add(new Signal("SELL", "价格触及布林上轨，超买", 3));
            }
        }

        // KDJ
        if (ti.getKdj() != null) {
            double k = ti.getKdj().getK();
            double d = ti.getKdj().getD();
            double j = ti.getKdj().getJ();
            if (k > d && k < 50) signals.add(new Signal("BUY", "KDJ金叉，K=" + fmt2(k) + " D=" + fmt2(d), 4));
            else if (k < d && k > 50) signals.add(new Signal("SELL", "KDJ死叉，K=" + fmt2(k) + " D=" + fmt2(d), 4));
            if (j < 0) signals.add(new Signal("BUY", "KDJ的J值=" + fmt2(j) + " <0，超卖", 4));
            else if (j > 100) signals.add(new Signal("SELL", "KDJ的J值=" + fmt2(j) + " >100，超买", 4));
        }

        // MA Arrangement
        String arr = ti.getMaArrangement();
        if ("多头排列".equals(arr)) signals.add(new Signal("BUY", "均线多头排列：MA5>MA10>MA20，上升趋势", 5));
        else if ("空头排列".equals(arr)) signals.add(new Signal("SELL", "均线空头排列：MA5<MA10<MA20，下降趋势", 5));
        else if ("均线粘合".equals(arr)) signals.add(new Signal("NEUTRAL", "均线粘合，变盘信号", 3));

        // === New indicator signals ===

        // EMA 12/26 system
        if (ti.getEma12() != null && ti.getEma26() != null) {
            if (ti.isEmaGoldenCross()) {
                signals.add(new Signal("BUY", "EMA12上穿EMA26，金叉信号", 5));
            } else if (ti.isEmaDeathCross()) {
                signals.add(new Signal("SELL", "EMA12下穿EMA26，死叉信号", 5));
            }
            if (ti.getEma12() > ti.getEma26()) {
                signals.add(new Signal("BUY", "EMA12(" + fmt2(ti.getEma12()) + ") > EMA26(" + fmt2(ti.getEma26()) + ")，短期强势", 3));
            } else {
                signals.add(new Signal("SELL", "EMA12(" + fmt2(ti.getEma12()) + ") < EMA26(" + fmt2(ti.getEma26()) + ")，短期弱势", 3));
            }
        }

        // EMA + MA60 combo (做多环境判断)
        if (ti.isPriceAboveMa60() && ti.getEma12() != null && ti.getEma26() != null && ti.getEma12() > ti.getEma26()) {
            signals.add(new Signal("BUY", "价格在MA60之上 + EMA金叉，做多环境", 5));
        } else if (!ti.isPriceAboveMa60()) {
            signals.add(new Signal("SELL", "价格在MA60(生命线)之下，规避", 4));
        }

        // SuperTrend
        if (ti.getSuperTrend() != null) {
            if ("up".equals(ti.getSuperTrend())) {
                signals.add(new Signal("BUY", "SuperTrend趋势向上，自动跟踪止损位", 4));
            } else {
                signals.add(new Signal("SELL", "SuperTrend趋势向下，建议空仓观望", 4));
            }
        }

        // WR + RSI combo for overbought/oversold
        if (ti.getWr10() != null) {
            if (ti.getRsi6() != null && ti.getRsi6() < 20 && ti.getWr10() > 80) {
                signals.add(new Signal("BUY", "RSI(" + fmt2(ti.getRsi6()) + ")<20 且 WR(" + fmt2(ti.getWr10()) + ")>80，极度超卖", 5));
            } else if (ti.getRsi6() != null && ti.getRsi6() > 80 && ti.getWr10() < 20) {
                signals.add(new Signal("SELL", "RSI(" + fmt2(ti.getRsi6()) + ")>80 且 WR(" + fmt2(ti.getWr10()) + ")<20，极度超买", 5));
            }
            // Standalone WR
            if (ti.getWr10() > 80) {
                signals.add(new Signal("BUY", "WR(" + fmt2(ti.getWr10()) + ")>80，超卖区", 3));
            } else if (ti.getWr10() < 20) {
                signals.add(new Signal("SELL", "WR(" + fmt2(ti.getWr10()) + ")<20，超买区", 3));
            }
        }

        // CCI
        if (ti.getCci20() != null) {
            if (ti.getCci20() < -100) {
                signals.add(new Signal("BUY", "CCI(" + fmt2(ti.getCci20()) + ")<-100，超卖，关注反弹", 4));
            } else if (ti.getCci20() > 100) {
                signals.add(new Signal("SELL", "CCI(" + fmt2(ti.getCci20()) + ")>100，超买，警惕回调", 4));
            } else if (ti.getCci20() > 0) {
                signals.add(new Signal("NEUTRAL", "CCI(" + fmt2(ti.getCci20()) + ")>0，偏强", 2));
            } else {
                signals.add(new Signal("NEUTRAL", "CCI(" + fmt2(ti.getCci20()) + ")<0，偏弱", 2));
            }
        }

        // OBV divergence
        if (ti.getObv() != null && ti.getObvTrend() != null) {
            if ("rising".equals(ti.getObvTrend())) {
                signals.add(new Signal("BUY", "OBV趋势向上，量能支持上涨", 3));
            } else {
                signals.add(new Signal("SELL", "OBV趋势向下，量能不支持上涨", 3));
            }
        }

        // Volume
        if (ti.getVolumeMa5() != null && ti.getVolumeMa5() > 0) {
            double volumeRatio = quote.getVolume() / ti.getVolumeMa5();
            if (volumeRatio > 1.5 && price > quote.getYesterdayClose()) {
                signals.add(new Signal("BUY", "放量上涨，量比=" + String.format("%.2f", volumeRatio), 3));
            } else if (volumeRatio > 1.5 && price < quote.getYesterdayClose()) {
                signals.add(new Signal("SELL", "放量下跌，量比=" + String.format("%.2f", volumeRatio), 3));
            }
        }

        return signals;
    }

    private String determineSuggestion(List<Signal> signals) {
        int score = 0;
        for (Signal s : signals) {
            if ("BUY".equals(s.getType())) score += s.getStrength();
            else if ("SELL".equals(s.getType())) score -= s.getStrength();
        }

        if (score >= 10) return "推荐买入";
        if (score >= 5) return "可考虑买入";
        if (score > -5) return "建议观望";
        if (score > -10) return "可考虑卖出";
        return "建议卖出";
    }

    private String fmt2(double v) {
        return String.format("%.1f", v);
    }
}

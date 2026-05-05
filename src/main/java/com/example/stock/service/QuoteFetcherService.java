package com.example.stock.service;

import com.example.stock.model.RealTimeQuote;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

@Service
public class QuoteFetcherService {

    private static final Logger log = LoggerFactory.getLogger(QuoteFetcherService.class);
    private static final String TENCENT_URL = "https://qt.gtimg.cn/q=%s";
    private static final String SINA_URL = "https://hq.sinajs.cn/list=%s";

    @Autowired
    private RestTemplate restTemplate;

    public RealTimeQuote fetchQuote(String code) {
        try {
            return fetchFromTencent(code);
        } catch (Exception e) {
            log.warn("Tencent API failed for {}, falling back to Sina: {}", code, e.getMessage());
            return fetchFromSina(code);
        }
    }

    public List<RealTimeQuote> fetchQuotes(List<String> codes) {
        List<RealTimeQuote> result = new ArrayList<>();
        for (String code : codes) {
            try {
                result.add(fetchQuote(code));
            } catch (Exception e) {
                log.error("Failed to fetch quote for {}: {}", code, e.getMessage());
            }
        }
        return result;
    }

    private RealTimeQuote fetchFromTencent(String code) {
        String url = String.format(TENCENT_URL, code);
        byte[] rawBytes = restTemplate.getForObject(url, byte[].class);
        String raw = new String(rawBytes, Charset.forName("GBK"));

        // Parse: v_sh600519="field1~field2~...";
        String valuePart = raw.substring(raw.indexOf('"') + 1, raw.lastIndexOf('"'));
        String[] fields = valuePart.split("~");

        RealTimeQuote quote = new RealTimeQuote();
        quote.setCode(fields.length > 2 ? fields[2] : code);
        quote.setName(fields.length > 1 ? fields[1] : "");
        quote.setMarket(fields.length > 0 ? ("0".equals(fields[0]) ? "SZ" : "SH") : "");
        quote.setCurrentPrice(parseDouble(fields, 3));
        quote.setYesterdayClose(parseDouble(fields, 4));
        quote.setOpenPrice(parseDouble(fields, 5));
        quote.setVolume(parseLong(fields, 6));
        quote.setAmount(parseDouble(fields, 7));
        quote.setHigh(parseDouble(fields, 33));
        quote.setLow(parseDouble(fields, 34));
        quote.setPriceChange(parseDouble(fields, 31));
        quote.setChangePercent(parseDouble(fields, 32));
        quote.setTurnoverRate(parseDouble(fields, 38));
        quote.setPeRatio(parseDouble(fields, 39));
        quote.setAmplitude(parseDouble(fields, 43));
        quote.setTotalMarketCap(parseDouble(fields, 45));
        quote.setVolumeRatio(parseDouble(fields, 49));
        quote.setTimestamp(fields.length > 30 ? fields[30] : "");

        return quote;
    }

    private RealTimeQuote fetchFromSina(String code) {
        String url = String.format(SINA_URL, code);
        byte[] rawBytes = restTemplate.getForObject(url, byte[].class);
        String raw = new String(rawBytes, Charset.forName("GBK"));

        String valuePart = raw.substring(raw.indexOf('"') + 1, raw.lastIndexOf('"'));
        String[] fields = valuePart.split(",");

        RealTimeQuote quote = new RealTimeQuote();
        quote.setCode(code);
        quote.setName(fields.length > 0 ? fields[0] : "");
        quote.setOpenPrice(parseDouble(fields, 1));
        quote.setYesterdayClose(parseDouble(fields, 2));
        quote.setCurrentPrice(parseDouble(fields, 3));
        quote.setHigh(parseDouble(fields, 4));
        quote.setLow(parseDouble(fields, 5));
        quote.setVolume(parseLong(fields, 8));
        quote.setAmount(parseDouble(fields, 9));
        quote.setMarket(code.startsWith("sh") || code.startsWith("SH") ? "SH" : "SZ");

        if (quote.getYesterdayClose() > 0 && quote.getCurrentPrice() > 0) {
            quote.setPriceChange(quote.getCurrentPrice() - quote.getYesterdayClose());
            quote.setChangePercent(quote.getPriceChange() / quote.getYesterdayClose() * 100);
        }

        return quote;
    }

    private double parseDouble(String[] fields, int index) {
        if (index >= fields.length) return 0.0;
        try {
            return Double.parseDouble(fields[index].trim());
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private long parseLong(String[] fields, int index) {
        if (index >= fields.length) return 0;
        try {
            return Long.parseLong(fields[index].trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

package com.example.stock.service;

import com.example.stock.model.KLinePoint;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class HistoryFetcherService {

    private static final Logger log = LoggerFactory.getLogger(HistoryFetcherService.class);
    private static final String TENCENT_KLINE_URL =
            "https://web.ifzq.gtimg.cn/appstock/app/fqkline/get?param=%s,day,,,%d,qfq";

    @Autowired
    private RestTemplate restTemplate;

    @SuppressWarnings("unchecked")
    public List<KLinePoint> fetchKLines(String code, int days) {
        String url = String.format(TENCENT_KLINE_URL, code, Math.min(days, 120));

        try {
            // Fetch as String first since Tencent returns text/html content type
            String rawJson = restTemplate.getForObject(url, String.class);
            if (rawJson == null) return List.of();

            ObjectMapper mapper = new ObjectMapper();
            Map<String, Object> response = mapper.readValue(rawJson, Map.class);

            Map<String, Object> data = (Map<String, Object>) response.get("data");
            if (data == null) return List.of();

            Map<String, Object> stockData = (Map<String, Object>) data.get(code);
            if (stockData == null) return List.of();

            List<List<String>> klines = (List<List<String>>) stockData.get("qfqday");
            if (klines == null || klines.isEmpty()) return List.of();

            return parseKlines(klines);
        } catch (Exception e) {
            log.error("Failed to fetch K-line data for {}: {}", code, e.getMessage());
            return List.of();
        }
    }

    private List<KLinePoint> parseKlines(List<List<String>> klines) {
        List<KLinePoint> result = new ArrayList<>(klines.size());
        for (List<String> row : klines) {
            if (row.size() < 6) continue;
            KLinePoint point = new KLinePoint();
            point.setDate(row.get(0));
            point.setOpen(parseDouble(row.get(1)));
            point.setClosePrice(parseDouble(row.get(2)));
            point.setHigh(parseDouble(row.get(3)));
            point.setLow(parseDouble(row.get(4)));
            point.setVolume(parseLong(row.get(5)));
            result.add(point);
        }
        return result;
    }

    private double parseDouble(String s) {
        try { return Double.parseDouble(s.trim()); }
        catch (NumberFormatException e) { return 0.0; }
    }

    private long parseLong(String s) {
        try { return (long) Double.parseDouble(s.trim()); }
        catch (NumberFormatException e) { return 0; }
    }
}

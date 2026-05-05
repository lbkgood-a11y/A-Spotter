package com.example.stock.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

@Service
public class StockSearchService {

    private static final Logger log = LoggerFactory.getLogger(StockSearchService.class);
    private static final String SUGGEST_URL = "https://suggest3.sinajs.cn/suggest/type=11&key=%s";

    @Autowired
    private RestTemplate restTemplate;

    public List<StockSuggestion> search(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) return List.of();

        String url = String.format(SUGGEST_URL, keyword.trim());

        try {
            byte[] rawBytes = restTemplate.getForObject(url, byte[].class);
            String raw = new String(rawBytes, Charset.forName("GBK"));

            // Parse: var suggestvalue="entry1;entry2;...";
            int start = raw.indexOf('"') + 1;
            int end = raw.lastIndexOf('"');
            if (start < 0 || end <= start) return List.of();

            String valuePart = raw.substring(start, end);
            String[] entries = valuePart.split(";");

            List<StockSuggestion> results = new ArrayList<>();
            for (String entry : entries) {
                String[] fields = entry.split(",");
                if (fields.length < 4) continue;
                StockSuggestion s = new StockSuggestion();
                s.setName(fields[0]);
                s.setCode(fields[3]);
                s.setShortCode(fields[2]);
                results.add(s);
            }
            return results;
        } catch (Exception e) {
            log.warn("Search failed for keyword '{}': {}", keyword, e.getMessage());
            return List.of();
        }
    }

    public static class StockSuggestion {
        private String name;
        private String code;      // e.g. "sh600519"
        private String shortCode; // e.g. "600519"

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
        public String getShortCode() { return shortCode; }
        public void setShortCode(String shortCode) { this.shortCode = shortCode; }
    }
}

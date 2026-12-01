package com.stock.watcher.controller;

import com.stock.watcher.model.ScreenerStock;
import com.stock.watcher.service.EastmoneyScreenerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 选股接口：手动触发
 * GET http://localhost:8806/api/screener/run
 */
@RestController
@RequestMapping("/api/screener")
public class ScreenerController {

    private final EastmoneyScreenerService screenerService;

    public ScreenerController(EastmoneyScreenerService screenerService) {
        this.screenerService = screenerService;
    }

    @GetMapping("/run")
    public Map<String, Object> run() {
        List<ScreenerStock> stocks = screenerService.screen();
        Map<String, Object> result = new HashMap<>();
        result.put("count", stocks.size());
        result.put("stocks", stocks);
        return result;
    }
}

package com.stockzen.marketdataservice.service;

import com.stockzen.marketdataservice.dto.StockPrice;
import com.stockzen.marketdataservice.entity.Stock;
import com.stockzen.marketdataservice.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
@RequiredArgsConstructor
public class MarketDataService {
    private final StockRepository stockRepository;
    private final Random random = new Random();
    private final RedisTemplate<String, Object> redisTemplate;
    private static final String PRICE_KEY_PREFIX = "stock:price:";
    private static final String PRICE_UPDATED_TOPIC = "stock:price:updated";
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final SimpMessagingTemplate simpMessagingTemplate;
    private final ObjectMapper objectMapper;
    private final Map<String, StockPrice> stockPrices =
            new ConcurrentHashMap<>();

    public void initializePrices() {
        log.info("Initializing prices for stocks");
        List<Stock> stocks = stockRepository.findByActiveTrue();
        if (stocks.isEmpty()) {
            log.info("No stocks found");
            return;
        }
        stocks.forEach(stock -> {
            StockPrice stockPrice = new StockPrice();
            stockPrice.setSymbol(stock.getSymbol());
            stockPrice.setCompanyName(stock.getCompanyName());
            stockPrice.setPrice(stock.getInitialPrice());
            stockPrice.setOpen(stock.getInitialPrice());
            stockPrice.setHigh(stock.getInitialPrice());
            stockPrice.setLow(stock.getInitialPrice());
            stockPrice.setChange(BigDecimal.ZERO);
            stockPrice.setChangePercent(BigDecimal.ZERO);
            stockPrice.setVolume(0L);
            stockPrice.setTimestamp(LocalDateTime.now());

            stockPrices.put(stock.getSymbol(), stockPrice);
            cachePrice(stock.getSymbol(), stockPrice);
            log.info("Added stock {} to price map", stock.getSymbol());
        });
        log.info("Initialized {} stocks", stockPrices.size());
    }

    @Scheduled(fixedRateString = "${market.price-update-interval}")
    public void updatePrices() {
        if (stockPrices.isEmpty()) {
            log.warn("No stocks found");
            return;
        }
        stockPrices.forEach((stockSymbol, currentPrice) -> {
            BigDecimal oldPrice = currentPrice.getPrice();
            double priceMovement = (random.nextDouble() - 0.5) * 0.5;
            BigDecimal priceChange = oldPrice.multiply(BigDecimal.valueOf(priceMovement / 100)).setScale(
                    2, RoundingMode.HALF_UP);

            BigDecimal newPrice = oldPrice.add(priceChange).setScale(2, RoundingMode.HALF_UP);

            if (newPrice.compareTo(BigDecimal.valueOf(1)) < 0) {
                newPrice = BigDecimal.valueOf(1);
            }
            BigDecimal changeAmount = newPrice.subtract(
                            currentPrice.getOpen())
                    .setScale(2, RoundingMode.HALF_UP);

            BigDecimal changePercent = BigDecimal.ZERO;
            if (currentPrice.getOpen().compareTo(BigDecimal.ZERO) != 0) {
                changePercent = changeAmount.divide(currentPrice.getOpen(), 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100))
                        .setScale(2, RoundingMode.HALF_UP);
            }

            BigDecimal newHigh = newPrice.compareTo(currentPrice.getHigh()) > 0 ? newPrice : currentPrice.getHigh();
            BigDecimal newLow = newPrice.compareTo(currentPrice.getLow()) < 0 ? newPrice : currentPrice.getLow();

            currentPrice.setPrice(newPrice);
            currentPrice.setChangePercent(changePercent);
            currentPrice.setChange(changeAmount);
            currentPrice.setHigh(newHigh);
            currentPrice.setLow(newLow);
            currentPrice.setVolume(currentPrice.getVolume() + random.nextInt(500) + 1);
            currentPrice.setTimestamp(LocalDateTime.now());

            cachePrice(stockSymbol, currentPrice);
            broadcastPrice(stockSymbol, currentPrice);
            publishPriceUpdated(stockSymbol, newPrice);
        });
        log.info("Updated {} stocks for price map", stockPrices.size());
    }

    public StockPrice getPrice(String stockSymbol) {
        String symbol = stockSymbol.toUpperCase();
        StockPrice cached = readCachedPrice(symbol);
        if (cached != null) {
            return cached;
        }
        StockPrice price = stockPrices.get(symbol);
        if (price == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Stock price not found: " + symbol);
        }
        return price;
    }

    public List<StockPrice> getAllPrices() {
        return stockPrices.values().stream().toList();
    }

    public List<Stock> getAllStocks() {
        return stockRepository.findByActiveTrue();
    }

    private void cachePrice(String stockSymbol, StockPrice stockPrice) {
        try {
            redisTemplate.opsForValue().set(PRICE_KEY_PREFIX + stockSymbol, stockPrice);
        } catch (Exception ex) {
            log.warn("Failed to cache price for {}: {}", stockSymbol, ex.getMessage());
        }
    }

    private StockPrice readCachedPrice(String stockSymbol) {
        try {
            Object cached = redisTemplate.opsForValue().get(PRICE_KEY_PREFIX + stockSymbol);
            if (cached == null) {
                return null;
            }
            if (cached instanceof StockPrice stockPrice) {
                return stockPrice;
            }
            return objectMapper.convertValue(cached, StockPrice.class);
        } catch (Exception ex) {
            log.warn("Failed to read cached price for {}: {}", stockSymbol, ex.getMessage());
            return null;
        }
    }

    private void broadcastPrice(String stockSymbol, StockPrice stockPrice) {
        try {
            simpMessagingTemplate.convertAndSend("/topic/prices/" + stockSymbol, stockPrice);
        } catch (Exception ex) {
            log.warn("Failed to broadcast price for {}: {}", stockSymbol, ex.getMessage());
        }
    }

    private void publishPriceUpdated(String stockSymbol, BigDecimal newPrice) {
        try {
            Map<String, Object> priceUpdatedEvent = new HashMap<>();
            priceUpdatedEvent.put("stockSymbol", stockSymbol);
            priceUpdatedEvent.put("price", newPrice);
            priceUpdatedEvent.put("timestamp", LocalDateTime.now().toString());
            kafkaTemplate.send(PRICE_UPDATED_TOPIC, stockSymbol, priceUpdatedEvent);
        } catch (Exception ex) {
            log.warn("Failed to publish price update for {}: {}", stockSymbol, ex.getMessage());
        }
    }
}

package com.stockzen.marketdataservice.config;

import com.stockzen.marketdataservice.entity.Stock;
import com.stockzen.marketdataservice.repository.StockRepository;
import com.stockzen.marketdataservice.service.MarketDataService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataInitializer implements ApplicationRunner {

    private final StockRepository stockRepository;
    private final MarketDataService marketDataService;

    @Override
    public void run(ApplicationArguments args) {
        if (stockRepository.count() == 0) {
            log.info("Seeding default stocks");
            stockRepository.saveAll(List.of(
                    stock("RELIANCE", "Reliance Industries", "2450.00"),
                    stock("TCS", "Tata Consultancy Services", "3850.00"),
                    stock("INFY", "Infosys", "1520.00"),
                    stock("HDFCBANK", "HDFC Bank", "1680.00"),
                    stock("ICICIBANK", "ICICI Bank", "1125.00"),
                    stock("SBIN", "State Bank of India", "780.00"),
                    stock("BHARTIARTL", "Bharti Airtel", "1540.00"),
                    stock("ITC", "ITC Limited", "465.00"),
                    stock("HINDUNILVR", "Hindustan Unilever", "2380.00"),
                    stock("LT", "Larsen & Toubro", "3620.00")
            ));
        }
        marketDataService.initializePrices();
    }

    private Stock stock(String symbol, String companyName, String initialPrice) {
        return new Stock(symbol, companyName, new BigDecimal(initialPrice), "NSE", "INR", true);
    }
}

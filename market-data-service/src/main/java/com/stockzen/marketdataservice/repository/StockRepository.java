package com.stockzen.marketdataservice.repository;

import com.stockzen.marketdataservice.entity.Stock;

import java.util.List;

public interface StockRepository {
    List<Stock> findByActiveTrue();

}

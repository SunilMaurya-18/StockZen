package com.stockzen.orderservice.dto;

import com.stockzen.orderservice.entity.OrderType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderRequest {
    private String userId;
    @NotBlank(message = "Stock Symbol is required")
    private String symbol;
    @NotBlank(message = "Order type is required- BUY or SELL")
    private OrderType orderType;
    @Min(value = 1,message = "Quantity at leas one")
    private int quantity;
}

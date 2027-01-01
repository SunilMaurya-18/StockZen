package com.stockzen.orderservice.service;

import com.stockzen.orderservice.client.MarketDataClient;
import com.stockzen.orderservice.client.UserServiceClient;
import com.stockzen.orderservice.dto.OrderRequest;
import com.stockzen.orderservice.entity.Order;
import com.stockzen.orderservice.entity.OrderStatus;
import com.stockzen.orderservice.entity.OrderType;
import com.stockzen.orderservice.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class OrderService {
    private final OrderRepository orderRepository;
    private final MarketDataClient marketDataClient;
    private final UserServiceClient userServiceClient;
    private static final String ORDER_EXECUTED_TOPIC = "order.executed";
    private static final String ORDER_FAILED_TOPIC = "order.failed";
    private final KafkaTemplate<String, Object> kafkaTemplate;

    /**
     * Place a BUY or SELL order
     * FLOW:
     * 1. Get Current price from market
     * 2. Calculate total amount
     * 3. Execute
     * 4. Publish Event to Kafka
     */

    public Order placeOrder(OrderRequest request) {
        log.info("Placing {} order: {} x {} for user: {}", request.getOrderType(),
                request.getQuantity(), request.getSymbol(), request.getUserId());
        //Step 1

        Map<String, Object> priceData = marketDataClient.getStockPrice(request.getSymbol());
        BigDecimal currentPrice = new BigDecimal(priceData.get("currentPrice").toString());
        BigDecimal totalAmount = currentPrice.multiply(
                BigDecimal.valueOf(request.getQuantity())
        );

        //Create order
        Order order = new Order();
        order.setUserId(request.getUserId());
        order.setSymbol(request.getSymbol());
        order.setType(request.getOrderType());
        order.setQuantity(request.getQuantity());
        order.setPrice(currentPrice);
        order.setTotalAmount(totalAmount);
        order.setStatus(OrderStatus.PENDING);

        Order savedOrder = orderRepository.save(order);
        log.info("Order Created: {}", savedOrder);

        try {
            if (request.getOrderType() == OrderType.BUY) {
                userServiceClient.deductFunds(
                        request.getUserId(), totalAmount
                );
            } else {
                userServiceClient.creditFunds(request.getUserId(), totalAmount);
            }
            savedOrder.setStatus(OrderStatus.EXECUTED);
            savedOrder.setExecutedAt(LocalDateTime.now());
            orderRepository.save(savedOrder);

            log.info("Order Placed: {} {} x {} at {}", request.getOrderType(),
                    request.getQuantity(), request.getSymbol(), currentPrice);

            publishOrderEvent(ORDER_EXECUTED_TOPIC, savedOrder, null);
        } catch (Exception e) {
            savedOrder.setStatus(OrderStatus.FAILED);
            savedOrder.setFailureReason(e.getMessage());
            orderRepository.save(savedOrder);

            log.error("Order FAILED: {} reason: {}", savedOrder.getId(), e.getMessage());
            publishOrderEvent(ORDER_FAILED_TOPIC, savedOrder, e.getMessage());

        }
        return savedOrder;
    }

    public Order getOrder(String orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Order not found: " + orderId));
    }

    public List<Order> getUserOrders(String userId) {
        return orderRepository
                .findByUserIdOrderByCreatedAtDesc(userId);
    }

    private void publishOrderEvent(String topic, Order order, String reason) {

        Map<String, Object> orderEvent = new HashMap<>();
        orderEvent.put("orderId", order.getId());
        orderEvent.put("userId", order.getUserId());
        orderEvent.put("symbol", order.getSymbol());
        orderEvent.put("type", order.getType());
        orderEvent.put("quantity", order.getQuantity());
        orderEvent.put("price", order.getPrice());
        orderEvent.put("totalAmount", order.getTotalAmount());
        orderEvent.put("status", order.getStatus().name());
        if (reason != null) orderEvent.put("reason", reason);

        kafkaTemplate.send(topic, order.getId(), orderEvent);
        log.info("Order Event Published: {} for order: {}", topic, order.getId());

    }

}

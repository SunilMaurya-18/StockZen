package com.stockzen.marketdataservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * How it works
 * 1. Client connect to /ws endpoint
 * 2. client subscribe to /topic/prices/{symbol}
 * 3. Server publishes price update to that topic
 * 4. Client receives updated in real time no polling needed
 * <p>
 * <p>
 * this is exactly how Zerodha /robinhood / grow stream real time prices
 */

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {

        //Topics prefixed with topic-> broadcast to all subscribers
        registry.enableSimpleBroker("/topic");

        //Application destination prefix
        //client message to /app/** are routed to @MessageMapping methods
        registry.setApplicationDestinationPrefixes("/app");

    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {

        registry.addEndpoint("/ws").setAllowedOrigins("*").withSockJS();

        //Websocket endpoint client connect here
    }
}

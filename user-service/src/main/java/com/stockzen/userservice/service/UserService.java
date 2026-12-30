package com.stockzen.userservice.service;

import com.stockzen.userservice.dto.AuthResponse;
import com.stockzen.userservice.dto.LoginRequest;
import com.stockzen.userservice.dto.RegisterRequest;
import com.stockzen.userservice.dto.UserResponse;
import com.stockzen.userservice.entity.User;
import com.stockzen.userservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;


@Service
@RequiredArgsConstructor
@Slf4j
public class UserService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    private static final String USER_REGISTERED_TOPIC = "user.registered";

    public AuthResponse register(RegisterRequest request) {
        log.info("registering user:{}", request.getEmail());
        if (userRepository.existByEmail(request.getEmail())) {
            throw new RuntimeException("user already exist" + request.getEmail());
        }
        User user = new User();
        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setWalletBalance(
                request.getInitialDeposit() != null
                        ? request.getInitialDeposit()
                        : BigDecimal.valueOf(10000));


        User savedUser = userRepository.save(user);
        log.info("User registered:{}", savedUser.getId());

        Map<String, Object> userRegisteredEvent = new HashMap<>();
        userRegisteredEvent.put("userId", savedUser.getId());
        userRegisteredEvent.put("email", savedUser.getEmail());
        userRegisteredEvent.put("firstName", savedUser.getFirstName());
        userRegisteredEvent.put("lastName", savedUser.getLastName());
        userRegisteredEvent.put("walletBalance", savedUser.getWalletBalance());

        kafkaTemplate.send(USER_REGISTERED_TOPIC, savedUser.getId(), userRegisteredEvent);
        String token = tokenService.generateAccessToken(savedUser.getId(), savedUser.getEmail());
        String refreshToken = tokenService.generatedRefreshToken(savedUser.getId());
        return buildAuthResponse(savedUser, token, refreshToken);
    }

    public AuthResponse login(LoginRequest request) {
        log.info("login attempt:{}", request.getEmail());
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("user not found:" + request.getEmail()));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new RuntimeException("Invalid Credentials");
        }
        log.info("Login Successfully:{}", user.getId());
        String token = tokenService.generateAccessToken(user.getId(), user.getEmail());
        String refreshToken = tokenService.generatedRefreshToken(user.getId());
        return buildAuthResponse(user, token, refreshToken);
    }

    public UserResponse getUserById(String userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("user not found:" + userId));
        return mapToResponse(user);
    }

    public UserResponse addFunds(String userId, BigDecimal amount) {
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("user not found:" + userId));
        user.setWalletBalance(user.getWalletBalance().add(amount));
        User savedUser = userRepository.save(user);
        log.info("funds added:{} to user:{}", amount, savedUser.getId());
        return mapToResponse(savedUser);
    }

    public UserResponse deductFunds(String userId, BigDecimal amount) {
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("user not found:" + userId));
        if (user.getWalletBalance().subtract(amount).compareTo(user.getWalletBalance()) == 0) {
            throw new RuntimeException("Insufficient Balance");

        }
        user.setWalletBalance(user.getWalletBalance().subtract(amount));
        User savedUser = userRepository.save(user);
        log.info("funds deducted:{} to user:{}", amount, savedUser.getId());
        return mapToResponse(savedUser);
    }

    public UserResponse creditFunds(String userId, BigDecimal amount) {
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("user not found:" + userId));
        user.setWalletBalance(user.getWalletBalance().add(amount));
        User savedUser = userRepository.save(user);
        log.info("credit funds added:{} to user:{}", amount, savedUser.getId());
        return mapToResponse(savedUser);
    }

    private AuthResponse buildAuthResponse(User user, String token, String refreshToken) {
        AuthResponse authResponse = new AuthResponse();
        authResponse.setUserId(user.getId());
        authResponse.setAccessToken(token);
        authResponse.setRefreshToken(refreshToken);
        return authResponse;

    }

    private UserResponse mapToResponse(User user) {
        UserResponse response = new UserResponse();
        response.setId(user.getId());
        response.setEmail(user.getEmail());
        response.setFirstName(user.getFirstName());
        response.setLastName(user.getLastName());
        response.setWalletBalance(user.getWalletBalance());
        response.setStatus(user.getStatus());
        response.setCreatedAt(user.getCreatedAt());
        return response;
    }
}

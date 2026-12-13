package com.shravan.loan.auth.controller;

import com.shravan.loan.auth.dto.*;
import com.shravan.loan.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")

public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @RequestHeader("Authorization") String authHeader,
            @Valid @RequestBody LogoutRequest request) {
        String message = authService.logout(authHeader, request);
        return ResponseEntity.ok(Map.of("message", message));
    }

    // =========================================================================
    // FUTURE REACT INTEGRATION (HttpOnly Cookie Controller Endpoints)
    // Jab React frontend connect karoge tab upar wale login, refresh, logout
    // ko comment karke neeche wale endpoints uncomment kar lena:
    // =========================================================================

    /*
    @PostMapping("/login")
    public ResponseEntity> loginWithCookie(@Valid @RequestBody LoginRequest request) {
        AuthResponse res = authService.login(request);

        // Refresh Token ko HttpOnly Cookie me pack karein
        ResponseCookie refreshCookie = buildRefreshCookie(res.getRefreshToken(), Duration.ofDays(7));

        // JSON body me sirf accessToken bhejein (refreshToken body me nahi jayega)
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie.toString())
                .body(Map.of(
                        "accessToken", res.getAccessToken(),
                        "username", res.getUsername(),
                        "role", res.getRole()
                ));
    }

    @PostMapping("/refresh")
    public ResponseEntity> refreshWithCookie(
            @CookieValue(name = "refreshToken") String refreshToken) {

        // Browser cookie se aaye token se naya token pair generate karein (Token Rotation)
        AuthResponse res = authService.refresh(refreshToken);

        // Naya rotated refresh token cookie me set karein
        ResponseCookie newCookie = buildRefreshCookie(res.getRefreshToken(), Duration.ofDays(7));

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, newCookie.toString())
                .body(Map.of(
                        "accessToken", res.getAccessToken(),
                        "username", res.getUsername(),
                        "role", res.getRole()
                ));
    }

    @PostMapping("/logout")
    public ResponseEntity> logoutWithCookie(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @CookieValue(name = "refreshToken", required = false) String refreshToken) {

        String message = authService.logout(authHeader, refreshToken);

        // Browser se cookie delete karne ke liye maxAge(Duration.ZERO) bhejein
        ResponseCookie cleanCookie = buildRefreshCookie("", Duration.ZERO);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cleanCookie.toString())
                .body(Map.of("message", message));
    }

    private ResponseCookie buildRefreshCookie(String tokenValue, Duration maxAge) {
        return ResponseCookie.from("refreshToken", tokenValue)
                .httpOnly(true)          // 1. JS (document.cookie) ise padh nahi sakta (XSS safe!)
                .secure(false)           // 2. Local HTTP par false; Production HTTPS par true!
                .sameSite("Strict")      // 3. Doosri website se CSRF attack rokta hai
                .path("/api/auth")       // 4. Browser sirf /api/auth/* par hi bhejega, har API par nahi
                .maxAge(maxAge)          // 5. 7 din expiry (ya logout par 0 second)
                .build();
    }
    */

}

package com.shravan.loan.auth.service;

import org.springframework.stereotype.Service;
import com.shravan.loan.auth.dto.*;
import com.shravan.loan.auth.entity.RefreshToken;
import com.shravan.loan.auth.entity.Role;
import com.shravan.loan.auth.entity.User;
import com.shravan.loan.auth.repository.RefreshTokenRepository;
import com.shravan.loan.auth.repository.UserRepository;
import com.shravan.loan.auth.security.JwtService;
import com.shravan.loan.auth.security.TokenBlacklistService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Date;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final TokenBlacklistService tokenBlacklistService;

    public AuthService(UserRepository userRepository, RefreshTokenRepository refreshTokenRepository, PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager, JwtService jwtService, TokenBlacklistService tokenBlacklistService) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.tokenBlacklistService = tokenBlacklistService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("Username already exists: " + request.getUsername());
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email already registered: " + request.getEmail());
        }

        Role assignedRole = (request.getRole() != null) ? request.getRole() : Role.ROLE_CORPORATE;

        User user = new User();
        user.setUsername(request.getUsername());
        user.setEmail(request.getEmail());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(assignedRole);
        userRepository.save(user);

        return new AuthResponse(
                null,
                null,
                user.getUsername(),
                user.getRole().name(),
                "User registered successfully. Please login"
        );
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword())
        );

        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        return issueTokensForUser(user, "Login successful");
    }

    @Transactional
    public AuthResponse refresh(RefreshRequest request) {
        String incomingToken = request.getRefreshToken();

        if (!jwtService.isTokenValid(incomingToken, "REFRESH")) {
            throw new IllegalStateException("Invalid or expired refresh token");
        }

        RefreshToken storedToken = refreshTokenRepository.findByToken(incomingToken)
                .orElseThrow(() -> new IllegalStateException("Refresh token not found in database"));

        if (storedToken.isRevoked() || storedToken.getExpiryDate().isBefore(Instant.now())) {
            throw new IllegalStateException("Refresh token is revoked or expired. Please login again.");
        }

        // Token Rotation: revoke old refresh token and issue a fresh pair
        storedToken.setRevoked(true);
        refreshTokenRepository.save(storedToken);

        return issueTokensForUser(storedToken.getUser(), "Tokens refreshed successfully");
    }

    @Transactional
    public String logout(String authHeader, LogoutRequest request) {
        RefreshToken storedToken = refreshTokenRepository.findByToken(request.getRefreshToken())
                .orElseThrow(() -> new IllegalArgumentException("Refresh token not found"));

        storedToken.setRevoked(true);
        refreshTokenRepository.save(storedToken);

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String accessToken = authHeader.substring(7);
            if (jwtService.isTokenValid(accessToken, "ACCESS")) {
                String tokenId = jwtService.extractTokenId(accessToken);
                Date expiry = jwtService.extractExpiration(accessToken);
                tokenBlacklistService.blacklistToken(tokenId, expiry.toInstant());
            }
        }

        return "Logged out successfully. Access & Refresh tokens invalidated.";
    }

    private AuthResponse issueTokensForUser(User user, String message) {
        String accessToken = jwtService.generateAccessToken(user.getUsername(), user.getRole().name());
        String refreshTokenValue = jwtService.generateRefreshToken(user.getUsername(), user.getRole().name());

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(refreshTokenValue);
        refreshToken.setUser(user);
        refreshToken.setExpiryDate(Instant.now().plusMillis(jwtService.getRefreshExpirationMs()));
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);

        return new AuthResponse(
                accessToken,
                refreshTokenValue,
                user.getUsername(),
                user.getRole().name(),
                message
        );
    }

    // =========================================================================
    // FUTURE REACT INTEGRATION (HttpOnly Cookie Mode)
    // Jab React frontend connect karoge aur refreshToken JSON body ke bajaye
    // @CookieValue se aayega, tab upar wale refresh() aur logout() ko comment
    // karke neeche wale methods ko uncomment kar lena:
    // =========================================================================

    /*
    // 1. Cookie se aane wale String refreshToken ko verify aur rotate karne ke liye
    @Transactional
    public AuthResponse refresh(String incomingToken) {
        if (incomingToken == null || !jwtService.isTokenValid(incomingToken, "REFRESH")) {
            throw new IllegalStateException("Invalid or expired refresh token");
        }

        RefreshToken storedToken = refreshTokenRepository.findByToken(incomingToken)
                .orElseThrow(() -> new IllegalStateException("Refresh token not found in database"));

        if (storedToken.isRevoked() || storedToken.getExpiryDate().isBefore(Instant.now())) {
            throw new IllegalStateException("Refresh token is revoked or expired. Please login again.");
        }

        // Token Rotation: purana refresh token revoke karke naya pair issue karein
        storedToken.setRevoked(true);
        refreshTokenRepository.save(storedToken);

        return issueTokensForUser(storedToken.getUser(), "Tokens refreshed successfully");
    }

    // 2. Cookie se aane wale refreshToken aur Header ke accessToken dono ko invalidate karne ke liye
    @Transactional
    public String logout(String authHeader, String refreshToken) {
        // MySQL me refresh token ko revoked mark karein (agar cookie present hai)
        if (refreshToken != null) {
            refreshTokenRepository.findByToken(refreshToken).ifPresent(storedToken -> {
                storedToken.setRevoked(true);
                refreshTokenRepository.save(storedToken);
            });
        }

        // RAM/Redis blacklist me active access token ki jti daalein taaki bache hue minutes me bhi block rahe
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            String accessToken = authHeader.substring(7);
            if (jwtService.isTokenValid(accessToken, "ACCESS")) {
                String tokenId = jwtService.extractTokenId(accessToken);
                Date expiry = jwtService.extractExpiration(accessToken);
                tokenBlacklistService.blacklistToken(tokenId, expiry.toInstant());
            }
        }

        return "Logged out successfully. Access & Refresh tokens invalidated.";
    }
    */


}

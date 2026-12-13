package com.shravan.loan.application.controller;

import com.shravan.loan.application.dto.LoanApplyRequest;
import com.shravan.loan.application.dto.LoanApplyResponse;
import com.shravan.loan.application.dto.LoanStatusResponse;
import com.shravan.loan.application.service.LoanApplicationService;
import com.shravan.loan.application.service.RateLimiterService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/loans")
public class LoanInternalController {

    private final LoanApplicationService service;
    private final RateLimiterService rateLimiterService;

    public LoanInternalController(LoanApplicationService service, RateLimiterService rateLimiterService) {
        this.service = service;
        this.rateLimiterService = rateLimiterService;
    }

    @PostMapping("/apply")
    public ResponseEntity<LoanApplyResponse> apply(
            @RequestBody LoanApplyRequest request,
            @RequestHeader(value = "X-User-Name", defaultValue = "anonymous") String username , HttpServletRequest httpRequest) {

        String clientIp = extractClientIp(httpRequest);

        // 1. Per-User Limit: 1 user -> max 3 requests / 60s
        rateLimiterService.checkRateLimit("user:" + username, 3, 60);

        // 2. Per-IP Limit: 1 IP -> max 10 requests / 60s (100 fake accounts se spam rokne ke liye)
        rateLimiterService.checkRateLimit("ip:" + clientIp, 10, 60);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(service.applyLoan(request, username));
    }

    @GetMapping("/{loanId}")
    public ResponseEntity<LoanStatusResponse> getStatus(@PathVariable String loanId) {
        return ResponseEntity.ok(service.getLoanStatus(loanId));
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
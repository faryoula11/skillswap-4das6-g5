package com.skillswap.credit.controller;

import com.skillswap.credit.config.SecurityConfig;
import com.skillswap.credit.dto.*;
import com.skillswap.credit.enums.HoldStatus;
import com.skillswap.credit.enums.WalletStatus;
import com.skillswap.credit.exception.GlobalExceptionHandler;
import com.skillswap.credit.exception.InsufficientCreditsException;
import com.skillswap.credit.service.CreditService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CreditController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class CreditControllerTest {

    @Autowired private MockMvc mvc;
    @MockBean private CreditService creditService;
    @MockBean private JwtDecoder jwtDecoder;

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        mvc.perform(get("/api/credits/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedUserGetsWallet() throws Exception {
        WalletResponse wallet = new WalletResponse(1L, "sub-user-1",
                new BigDecimal("3.00"), new BigDecimal("3.00"), BigDecimal.ZERO,
                WalletStatus.ACTIVE, LocalDateTime.now(), LocalDateTime.now());
        when(creditService.myWallet("sub-user-1")).thenReturn(wallet);

        mvc.perform(get("/api/credits/me")
                        .with(jwt().jwt(j -> j.subject("sub-user-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("sub-user-1"))
                .andExpect(jsonPath("$.balance").value(3.00));
    }

    @Test
    void userCannotAccessAdminEndpoints() throws Exception {
        mvc.perform(get("/api/credits/admin/wallets")
                        .with(jwt().jwt(j -> j.subject("sub-user-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminAndCreditAdminCanListWallets() throws Exception {
        when(creditService.listWallets(any(), any(), anyInt(), anyInt()))
                .thenReturn(new PageImpl<>(List.of()));

        mvc.perform(get("/api/credits/admin/wallets")
                        .with(jwt().jwt(j -> j.subject("admin-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/credits/admin/wallets")
                        .with(jwt().jwt(j -> j.subject("admin-2"))
                                .authorities(new SimpleGrantedAuthority("ROLE_credit_admin"))))
                .andExpect(status().isOk());
    }

    @Test
    void validationErrorReturnsProblemDetailsWithErrorsMap() throws Exception {
        mvc.perform(post("/api/credits/admin/wallets")
                        .with(jwt().jwt(j -> j.subject("admin-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"\",\"initialCredits\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Requête invalide"))
                .andExpect(jsonPath("$.errors.userId").exists())
                .andExpect(jsonPath("$.errors.initialCredits").exists());
    }

    @Test
    void insufficientCreditsReturns402ProblemDetails() throws Exception {
        when(creditService.reserve(any()))
                .thenThrow(new InsufficientCreditsException("Solde insuffisant : 1.00 disponible, 2.00 requis"));

        mvc.perform(post("/api/credits/internal/holds")
                        .with(jwt().jwt(j -> j.subject("teacher-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exchangeId": 42,
                                  "learnerUserId": "learner-1",
                                  "providerUserId": "teacher-1",
                                  "amount": 2.00,
                                  "eventId": "evt-42"
                                }
                                """))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_CREDITS"))
                .andExpect(jsonPath("$.status").value(402));
    }

    @Test
    void teacherCanReserveCreditsForExchange() throws Exception {
        HoldResponse hold = new HoldResponse(1L, 42L, "learner-1", "teacher-1",
                new BigDecimal("2.00"), HoldStatus.HELD, LocalDateTime.now(), null);
        when(creditService.reserve(any())).thenReturn(hold);

        mvc.perform(post("/api/credits/internal/holds")
                        .with(jwt().jwt(j -> j.subject("teacher-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "exchangeId": 42,
                                  "learnerUserId": "learner-1",
                                  "providerUserId": "teacher-1",
                                  "amount": 2.00,
                                  "eventId": "evt-42"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.exchangeId").value(42))
                .andExpect(jsonPath("$.status").value("HELD"));
    }

    @Test
    void onlyAdminCanReleaseHoldByHand() throws Exception {
        mvc.perform(post("/api/credits/holds/42/release")
                        .with(jwt().jwt(j -> j.subject("teacher-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventId\":\"evt-42\"}"))
                .andExpect(status().isForbidden());
    }
}

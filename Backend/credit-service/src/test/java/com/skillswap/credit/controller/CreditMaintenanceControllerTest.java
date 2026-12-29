package com.skillswap.credit.controller;

import com.skillswap.credit.config.CreditRules;
import com.skillswap.credit.config.SecurityConfig;
import com.skillswap.credit.exception.GlobalExceptionHandler;
import com.skillswap.credit.service.HoldExpiryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Endpoint d'expiration manuelle (ADMIN) et endpoint /welcome (règles du Config Server). */
@WebMvcTest({CreditMaintenanceController.class, CreditInfoController.class})
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class CreditMaintenanceControllerTest {

    @Autowired private MockMvc mvc;
    @MockBean private HoldExpiryService holdExpiryService;
    @MockBean private CreditRules rules;
    @MockBean private JwtDecoder jwtDecoder;

    @Test
    void adminCanExpireStaleHoldsNow() throws Exception {
        when(holdExpiryService.expireStaleHolds()).thenReturn(2);
        when(rules.holdExpiryHours()).thenReturn(168L);

        mvc.perform(post("/api/credits/admin/holds/expire")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundedHolds").value(2))
                .andExpect(jsonPath("$.holdExpiryHours").value(168));
    }

    @Test
    void simpleUserCannotExpireHolds() throws Exception {
        mvc.perform(post("/api/credits/admin/holds/expire")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(holdExpiryService);
    }

    @Test
    void expireRequiresToken() throws Exception {
        mvc.perform(post("/api/credits/admin/holds/expire"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void welcomeShowsCentralizedRules() throws Exception {
        when(rules.welcomeMessage()).thenReturn("Welcome (Config Server)");
        when(rules.welcomeBonus()).thenReturn(new BigDecimal("3.00"));
        when(rules.lowBalanceThreshold()).thenReturn(new BigDecimal("1.00"));
        when(rules.holdExpiryHours()).thenReturn(168L);

        mvc.perform(get("/api/credits/welcome")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Welcome (Config Server)"))
                .andExpect(jsonPath("$.welcomeBonus").value(3.00))
                .andExpect(jsonPath("$.holdExpiryHours").value(168));
    }
}

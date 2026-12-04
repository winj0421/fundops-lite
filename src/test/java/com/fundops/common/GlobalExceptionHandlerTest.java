package com.fundops.common;

import com.fundops.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GlobalExceptionHandler 验证：
 * 1. @Valid @RequestBody 校验失败 → HTTP 400 + code=400
 * 2. 幽灵用户 JWT → IllegalStateException → HTTP 500 + code=500
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    private String authToken;

    @BeforeEach
    void setUp() {
        authToken = jwtService.generateToken("winj", "USER");
    }

    // ---- MethodArgumentNotValidException → 400 ----

    @Test
    @DisplayName("缺少 fundId → HTTP 400, code=400")
    void missingFundId_returns400() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":100}"))
                .andExpect(status().isBadRequest())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertTrue(body.contains("\"code\":400"), "body should contain code=400, got: " + body);
    }

    @Test
    @DisplayName("amount=0 → HTTP 400")
    void amountZero_returns400() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fundId\":1,\"amount\":0,\"idempotencyKey\":\"k1\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("空 body → HTTP 400")
    void emptyBody_returns400() throws Exception {
        mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + authToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    // ---- IllegalStateException → 500 ----

    @Test
    @DisplayName("幽灵用户 JWT → IllegalStateException → HTTP 500, code=500")
    void ghostUserToken_returns500() throws Exception {
        String ghostToken = jwtService.generateToken("ghost-user-no-such-user", "USER");
        MvcResult result = mockMvc.perform(post("/api/orders")
                        .header("Authorization", "Bearer " + ghostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fundId\":1,\"amount\":100,\"idempotencyKey\":\"idem-ghost\"}"))
                .andExpect(status().isInternalServerError())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        assertTrue(body.contains("\"code\":500"), "body should contain code=500, got: " + body);
    }
}

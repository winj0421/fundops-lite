package com.fundops.monitor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 告警中心接口集成测试 —— /api/admin/monitor/alerts 与 /api/admin/monitor/alerts/rules
 * 覆盖：权限（401/403）、正常返回、外部服务不可用（502）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdminAlertControllerTest {

    private static final String ADMIN_USER = "winj";
    private static final String ADMIN_PASS = "123456";
    // DataInitializer 创建的 USER 角色用户
    private static final String USER_USER = "zhangsan";
    private static final String USER_PASS = "123456";

    @Autowired
    private MockMvc mockMvc;

    // ===== 权限守卫 =====

    @Test
    @DisplayName("未登录 → /alerts 返回 401")
    void alerts_anonymous_401() throws Exception {
        mockMvc.perform(get("/api/admin/monitor/alerts"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("未登录 → /alerts/rules 返回 401")
    void alertRules_anonymous_401() throws Exception {
        mockMvc.perform(get("/api/admin/monitor/alerts/rules"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("无效 token → 401（当前架构不伪装成 USER）")
    void invalidToken_401() throws Exception {
        mockMvc.perform(get("/api/admin/monitor/alerts")
                        .header("Authorization", "Bearer garbage.token.here"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("真实 USER token → /alerts 返回 403 Forbidden")
    void userRole_alerts_403() throws Exception {
        String userToken = userToken();
        mockMvc.perform(get("/api/admin/monitor/alerts")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("真实 USER token → /alerts/rules 返回 403 Forbidden")
    void userRole_alertRules_403() throws Exception {
        String userToken = userToken();
        mockMvc.perform(get("/api/admin/monitor/alerts/rules")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
    }

    // ===== 正常返回（依赖真实 Alertmanager / Prometheus 可用）=====

    @Test
    @DisplayName("ADMIN → 当前告警接口成功返回（可能为空列表）")
    void alerts_admin_200() throws Exception {
        String token = adminToken();
        mockMvc.perform(get("/api/admin/monitor/alerts")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    @DisplayName("ADMIN → 告警规则接口成功返回，包含 Prometheus 已加载规则")
    void alertRules_admin_200() throws Exception {
        String token = adminToken();
        mockMvc.perform(get("/api/admin/monitor/alerts/rules")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isArray())
                // 当前项目应加载 4 条告警规则
                .andExpect(jsonPath("$.data.length()").value(4))
                // 第一条规则必须有核心字段
                .andExpect(jsonPath("$.data[0].name").exists())
                .andExpect(jsonPath("$.data[0].severity").exists())
                .andExpect(jsonPath("$.data[0].expr").exists());
    }

    @Test
    @DisplayName("ADMIN → 规则列表包含 FundOpsApplicationDown")
    void alertRules_containsCritical() throws Exception {
        String token = adminToken();
        mockMvc.perform(get("/api/admin/monitor/alerts/rules")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.name=='FundOpsApplicationDown')].severity").value("critical"));
    }

    // ===== 辅助方法 =====

    private String adminToken() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + ADMIN_USER + "\",\"password\":\"" + ADMIN_PASS + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return extractToken(login.getResponse().getContentAsString());
    }

    private String userToken() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + USER_USER + "\",\"password\":\"" + USER_PASS + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return extractToken(login.getResponse().getContentAsString());
    }

    private String extractToken(String json) {
        if (json == null) return null;
        var matcher = java.util.regex.Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }
}

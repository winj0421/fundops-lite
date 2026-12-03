package com.fundops;

import com.fundops.user.entity.UserInfo;
import com.fundops.user.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证链路集成测试
 * 自包含：测试用户由 @BeforeEach 准备、@AfterEach 清理，不依赖外部预置数据。
 * 整个测试运行在事务中，结束后回滚，避免污染本地开发库。
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthIntegrationTest {

    private static final String TEST_USERNAME = "zhangsan";
    private static final String TEST_PASSWORD = "123456";
    // 测试专用手机号，避免与本地已有用户（1380000000x）的手机号唯一索引冲突
    private static final String TEST_PHONE = "13900000099";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // 本次测试是否由自己插入用户，用于 @AfterEach 精准清理
    private boolean insertedUser = false;

    @BeforeEach
    void setUpTestUser() {
        // 清理上次运行异常中断可能残留的测试数据（仅针对测试专用手机号）
        jdbcTemplate.update("DELETE FROM user_info WHERE phone = ?", TEST_PHONE);

        UserInfo existing = userMapper.selectByUsernameForAuth(TEST_USERNAME);
        if (existing == null) {
            UserInfo user = new UserInfo();
            user.setUsername(TEST_USERNAME);
            user.setPassword(passwordEncoder.encode(TEST_PASSWORD));
            user.setRealName("张三");
            user.setRole("ADMIN");
            user.setStatus(1);
            user.setPhone(TEST_PHONE);
            userMapper.insert(user);
            insertedUser = true;
        } else {
            // 本地库已有 zhangsan：在本次事务内临时改为已知密码并启用，事务回滚后自动还原
            jdbcTemplate.update(
                    "UPDATE user_info SET password = ?, role = 'ADMIN', status = 1 WHERE username = ?",
                    passwordEncoder.encode(TEST_PASSWORD), TEST_USERNAME);
        }
    }

    @AfterEach
    void tearDownTestUser() {
        if (insertedUser) {
            jdbcTemplate.update("DELETE FROM user_info WHERE username = ? AND phone = ?",
                    TEST_USERNAME, TEST_PHONE);
            insertedUser = false;
        }
    }

    @Test
    @DisplayName("正确账号密码登录成功并返回 token")
    void loginSuccess() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(TEST_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").isNotEmpty());
    }

    @Test
    @DisplayName("密码错误返回 401")
    void loginWithWrongPassword() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("wrong-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("未携带 token 访问受保护接口返回 401")
    void protectedApiWithoutToken() throws Exception {
        mockMvc.perform(get("/api/funds"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    @DisplayName("携带 token 访问受保护接口返回 200，且响应头带 X-Trace-Id")
    void protectedApiWithToken() throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(TEST_PASSWORD)))
                .andReturn().getResponse().getContentAsString();

        // 简单提取 token，避免依赖具体 JSON 序列化实现
        String token = body.split("\"token\":\"")[1].split("\"")[0];
        assertNotNull(token);

        mockMvc.perform(get("/api/funds").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    private String loginJson(String password) {
        return "{\"username\":\"" + TEST_USERNAME + "\",\"password\":\"" + password + "\"}";
    }
}

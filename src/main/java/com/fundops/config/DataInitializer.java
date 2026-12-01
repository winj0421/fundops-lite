package com.fundops.config;

import com.fundops.user.entity.UserInfo;
import com.fundops.user.mapper.UserMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

// 启动时初始化数据：给密码为空的用户设置默认密码，设置管理员角色
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        // 初始化用户密码（默认 123456）
        String defaultHash = passwordEncoder.encode("123456");
        String[] usernames = {"zhangsan", "lisi", "wangwu"};
        for (String name : usernames) {
            UserInfo user = userMapper.selectByUsernameForAuth(name);
            if (user != null && user.getPassword() == null) {
                userMapper.updatePassword(user.getId(), defaultHash);
                log.info("初始化用户密码: {}", name);
            }
        }

        // zhangsan 设为管理员
        userMapper.updateRole("zhangsan", "ADMIN");
        log.info("数据初始化完成");
    }
}

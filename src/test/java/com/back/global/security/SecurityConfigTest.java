package com.back.global.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * SecurityConfig의 CORS 설정과 꺼 둔 기본 기능을 확인한다.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class SecurityConfigTest {
    private static final String ALLOWED_ORIGIN = "http://localhost:3000";

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("CORS, 허용한 주소의 사전 요청(OPTIONS)은 로그인 없이도 통과한다")
    void t101() throws Exception {
        mvc.perform(
                        options("/api/v1/posts")
                                .header("Origin", ALLOWED_ORIGIN)
                                .header("Access-Control-Request-Method", "POST")
                                .header("Access-Control-Request-Headers", "authorization,content-type")
                )
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("POST")))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @Test
    @DisplayName("CORS, 허용하지 않은 주소의 사전 요청은 403")
    void t102() throws Exception {
        mvc.perform(
                        options("/api/v1/posts")
                                .header("Origin", "https://evil.example")
                                .header("Access-Control-Request-Method", "POST")
                )
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    @DisplayName("CORS, 보안 단계에서 막힌 401 응답에도 CORS 헤더가 있어 화면이 이유를 읽을 수 있다")
    void t103() throws Exception {
        // 로그인 안 함: SecurityConfig가 응답
        mvc.perform(get("/api/v1/members/me").header("Origin", ALLOWED_ORIGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN));

        // 틀린 키: 인증 필터가 응답
        mvc.perform(
                        get("/api/v1/members/me")
                                .header("Origin", ALLOWED_ORIGIN)
                                .header("Authorization", "Bearer wrong-api-key")
                )
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-3"))
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED_ORIGIN));
    }

    @Test
    @DisplayName("Spring Security의 기본 로그아웃 주소(/logout)는 꺼져 있다")
    void t104() throws Exception {
        mvc.perform(post("/logout")).andExpect(status().isNotFound());
    }
}

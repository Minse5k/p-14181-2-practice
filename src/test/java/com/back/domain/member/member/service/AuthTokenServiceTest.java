package com.back.domain.member.member.service;

import com.back.domain.member.member.entity.Member;
import com.back.standard.util.Ut;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class AuthTokenServiceTest {
    @Autowired
    private MemberService memberService;

    @Autowired
    private AuthTokenService authTokenService;

    @Value("${custom.accessToken.expirationSeconds}")
    private int expireSeconds;

    @Value("${custom.jwt.secretKey}")
    private String secret;

    @Test
    @DisplayName("authTokenService 서비스가 존재한다.")
    void t1() {
        assertThat(authTokenService).isNotNull();
    }

    @Test
    @DisplayName("jjwt 최신 방식으로 JWT 생성, {name=\"Paul\", age=23}, 그리고 payload 추출")
    void t2() {
        // 토큰 만료기간: 1년
        long expireMillis = 1000L * expireSeconds;

        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        SecretKey secretKey = Keys.hmacShaKeyFor(keyBytes);

        // 발행 시간과 만료 시간 설정
        Date issuedAt = new Date();
        Date expiration = new Date(issuedAt.getTime() + expireMillis);

        Map<String, Object> payload = Map.of(
                "name", "Paul",
                "age", 23
        );

        String jwt = Jwts.builder()
                .claims(payload) // 내용
                .issuedAt(issuedAt) // 생성날짜
                .expiration(expiration) // 만료날짜
                .signWith(secretKey) // 키 서명
                .compact();

        assertThat(jwt).isNotBlank();

        // 키가 유효한지 테스트
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(jwt)
                .getPayload();

        Map<String, Object> parsedPayload = new LinkedHashMap<>(claims);

        assertThat(parsedPayload)
                .containsAllEntriesOf(payload);
    }

    @Test
    @DisplayName("Ut.jwt.toString 를 통해서 JWT 생성, {name=\"Paul\", age=23}, 그리고 jwt 유효성 체크, 그리고 payload 추출")
    void t3() {
        Map<String, Object> payload = Map.of("name", "Paul", "age", 23);

        String jwt = Ut.jwt.toString(
                secret,
                expireSeconds,
                payload
        );

        assertThat(jwt).isNotBlank();

        assertThat(
                Ut.jwt.isValid(secret, jwt)
        )
                .isTrue();

        Map<String, Object> parsedPayload = Ut.jwt.payload(secret, jwt);

        assertThat(parsedPayload).containsAllEntriesOf(payload);
    }

    @Test
    @DisplayName("authTokenService.genAccessToken(member); authTokenService.payload(accessToken);")
    void t4() {
        Member memberUser1 = memberService.findByUsername("user1").get();

        String accessToken = authTokenService.genAccessToken(memberUser1);

        assertThat(accessToken).isNotBlank();

        System.out.println("accessToken = " + accessToken);

        Map<String, Object> parsedPayload = authTokenService.payload(accessToken);

        assertThat(parsedPayload)
                .containsAllEntriesOf(
                        Map.of(
                                "id", memberUser1.getId(),
                                "username", memberUser1.getUsername(),
                                "name", memberUser1.getName()
                        )
                );
    }

    // ===== 아래는 직접 추가한 테스트: 정상 토큰뿐 아니라 "거절해야 하는 토큰"도 확인한다 =====

    @Test
    @DisplayName("다른 비밀키로 만든 JWT는 유효하지 않다")
    void t101() {
        String otherSecret = "zyxwvutsrqponmlkjihgfedcba9876543210zyxwvutsrqponmlkjihgfedcba9876543210";
        String jwt = Ut.jwt.toString(otherSecret, expireSeconds, Map.of("id", 3, "username", "user1"));

        // 우리 서버의 비밀키로는 서명을 확인할 수 없다
        assertThat(Ut.jwt.isValid(secret, jwt)).isFalse();
        assertThat(Ut.jwt.payload(secret, jwt)).isNull();
        assertThat(authTokenService.payload(jwt)).isNull();
    }

    @Test
    @DisplayName("내용(payload)을 바꿔치기한 JWT는 유효하지 않다")
    void t102() {
        Member user1 = memberService.findByUsername("user1").get();
        String accessToken = authTokenService.genAccessToken(user1);

        // 가운데 부분(payload)을 user2의 것으로 바꾸고, 서명은 user1 토큰의 것을 그대로 둔다
        String[] bits = accessToken.split("\\.");
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"id\":4,\"username\":\"user2\"}".getBytes(StandardCharsets.UTF_8));
        String forged = bits[0] + "." + forgedPayload + "." + bits[2];

        assertThat(Ut.jwt.isValid(secret, accessToken)).isTrue();
        assertThat(Ut.jwt.isValid(secret, forged)).isFalse();
        assertThat(authTokenService.payload(forged)).isNull();
    }

    @Test
    @DisplayName("만료된 JWT는 유효하지 않다")
    void t103() {
        // 만료시간을 -1초로 주면 만들자마자 이미 만료된 토큰이 된다
        String expired = Ut.jwt.toString(secret, -1, Map.of("id", 3, "username", "user1"));

        assertThat(Ut.jwt.isValid(secret, expired)).isFalse();
        assertThat(authTokenService.payload(expired)).isNull();
    }
}

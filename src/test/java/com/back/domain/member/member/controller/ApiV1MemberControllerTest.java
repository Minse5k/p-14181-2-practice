package com.back.domain.member.member.controller;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import com.back.global.exception.ServiceException;
import jakarta.servlet.http.Cookie;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import com.back.standard.util.Ut;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class ApiV1MemberControllerTest {
    @Autowired
    private MemberService memberService;
    @Autowired
    private MockMvc mvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("회원가입")
    void t1() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "usernew",
                                            "password": "1234",
                                            "nickname": "무명"
                                        }
                                        """.stripIndent())
                )
                .andDo(print());

        Member member = memberService.findByUsername("usernew").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("join"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultCode").value("201-1"))
                .andExpect(jsonPath("$.msg").value("%s님 환영합니다. 회원가입이 완료되었습니다.".formatted(member.getName())))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.id").value(member.getId()))
                .andExpect(jsonPath("$.data.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.name").value(member.getName()));
    }

    @Test
    @DisplayName("로그인")
    void t2() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "1234"
                                        }
                                        """.stripIndent())
                )
                .andDo(print());

        Member member = memberService.findByUsername("user1").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("login"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("%s님 환영합니다.".formatted(member.getName())))
                .andExpect(jsonPath("$.data").exists())
                .andExpect(jsonPath("$.data.item").exists())
                .andExpect(jsonPath("$.data.item.id").value(member.getId()))
                .andExpect(jsonPath("$.data.item.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.item.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.data.item.name").value(member.getName()))
                .andExpect(jsonPath("$.data.apiKey").value(member.getApiKey()))
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(
                        result -> {
                            Cookie apiKeyCookie = result.getResponse().getCookie("apiKey");
                            assertThat(apiKeyCookie.getValue()).isEqualTo(member.getApiKey());
                            assertThat(apiKeyCookie.getPath()).isEqualTo("/");
                            assertThat(apiKeyCookie.isHttpOnly()).isTrue();

                            Cookie accessTokenCookie = result.getResponse().getCookie("accessToken");
                            assertThat(accessTokenCookie.getValue()).isNotBlank();
                            assertThat(accessTokenCookie.getPath()).isEqualTo("/");
                            assertThat(apiKeyCookie.isHttpOnly()).isTrue();
                        }
                );
    }

    @Test
    @DisplayName("내 정보")
    @WithUserDetails("user1")
    void t3() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                )
                .andDo(print());

        Member member = memberService.findByUsername("user1").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.getId()))
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.username").value(member.getUsername()))
                .andExpect(jsonPath("$.name").value(member.getName()));
    }

    @Test
    @DisplayName("내 정보, with apiKey Cookie")
    void t4() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .cookie(new Cookie("apiKey", actorApiKey))
                )
                .andDo(print());

        Member member = memberService.findByUsername("user1").get();

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(member.getId()))
                .andExpect(jsonPath("$.createDate").value(Matchers.startsWith(member.getCreateDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.modifyDate").value(Matchers.startsWith(member.getModifyDate().toString().substring(0, 20))))
                .andExpect(jsonPath("$.username").value(member.getUsername()))
                .andExpect(jsonPath("$.name").value(member.getName()));
    }

    @Test
    @DisplayName("로그아웃")
    void t6() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        delete("/api/v1/members/logout")
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("logout"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"))
                .andExpect(jsonPath("$.msg").value("로그아웃 되었습니다."))
                .andExpect(result -> {
                    Cookie apiKeyCookie = result.getResponse().getCookie("apiKey");
                    assertThat(apiKeyCookie.getValue()).isEmpty();
                    assertThat(apiKeyCookie.getMaxAge()).isEqualTo(0);
                    assertThat(apiKeyCookie.getPath()).isEqualTo("/");
                    assertThat(apiKeyCookie.isHttpOnly()).isTrue();

                    Cookie accessTokenCookie = result.getResponse().getCookie("accessToken");
                    assertThat(accessTokenCookie.getValue()).isEmpty();
                    assertThat(accessTokenCookie.getMaxAge()).isEqualTo(0);
                    assertThat(accessTokenCookie.getPath()).isEqualTo("/");
                    assertThat(accessTokenCookie.isHttpOnly()).isTrue();
                });
    }

    @Test
    @DisplayName("엑세스 토큰이 만료되었거나 유효하지 않다면 apiKey를 통해서 재발급")
    void t7() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorApiKey = actor.getApiKey();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer " + actorApiKey + " wrong-access-token")
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("me"))
                .andExpect(status().isOk())
                .andExpect(header().string("Authorization", not(blankOrNullString())))
                .andExpect(
                        result -> {
                            Cookie accessTokenCookie = result.getResponse().getCookie("accessToken");
                            assertThat(accessTokenCookie.getValue()).isNotBlank();
                            assertThat(accessTokenCookie.getPath()).isEqualTo("/");
                            assertThat(accessTokenCookie.isHttpOnly()).isTrue();

                            String headerAuthorization = result.getResponse().getHeader("Authorization");
                            assertThat(headerAuthorization).isNotBlank();

                            assertThat(headerAuthorization).isEqualTo(accessTokenCookie.getValue());
                        }
                );
    }

    @Test
    @DisplayName("Authorization 헤더가 Bearer 형식이 아닐 때 오류")
    void t8() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "key")
                )
                .andDo(print());

        resultActions
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-2"))
                .andExpect(jsonPath("$.msg").value("Authorization 헤더가 Bearer 형식이 아닙니다."));
    }

    @Test
    @DisplayName("회원가입, with duplicated username")
    void t101() throws Exception {
        long memberCountBefore = memberService.count();

        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "1234",
                                            "nickname": "가짜유저1"
                                        }
                                        """.stripIndent())
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("join"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.resultCode").value("409-1"))
                .andExpect(jsonPath("$.msg").value("이미 존재하는 아이디입니다."));

        // 중복 아이디로는 가입되면 안 된다: 회원 수가 그대로여야 한다
        assertThat(memberService.count()).isEqualTo(memberCountBefore);
        // 기존 user1의 닉네임도 바뀌면 안 된다
        assertThat(memberService.findByUsername("user1").get().getName()).isEqualTo("유저1");
    }

    @Test
    @DisplayName("로그인, with wrong username")
    void t102() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "nobody",
                                            "password": "1234"
                                        }
                                        """.stripIndent())
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("login"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("존재하지 않는 아이디입니다."))
                // 로그인에 실패하면 apiKey를 절대 주면 안 된다
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("로그인, with wrong password")
    void t103() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "wrong-password"
                                        }
                                        """.stripIndent())
                )
                .andDo(print());

        resultActions
                .andExpect(handler().handlerType(ApiV1MemberController.class))
                .andExpect(handler().methodName("login"))
                .andExpect(status().isUnauthorized())
                // 비밀번호 비교를 MemberService.checkPassword로 옮기면서 결과 코드가 401-1로 바뀌었다
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("비밀번호가 일치하지 않습니다."))
                // 로그인에 실패하면 apiKey를 절대 주면 안 된다
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("내 정보, without authorization header")
    void t104() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                )
                .andDo(print());

        resultActions
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("로그인 후 이용해주세요."))
                // 누구인지 모르니 회원 정보를 주면 안 된다
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("내 정보, Authorization 헤더와 apiKey 쿠키가 모두 있으면 헤더가 우선")
    void t105() throws Exception {
        Member headerOwner = memberService.findByUsername("user1").get();
        Member cookieOwner = memberService.findByUsername("user2").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer " + headerOwner.getApiKey())
                                .cookie(new Cookie("apiKey", cookieOwner.getApiKey()))
                )
                .andDo(print());

        // Rq.getActor()는 헤더를 먼저 보고, 헤더가 없을 때만 쿠키를 본다
        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(headerOwner.getId()))
                .andExpect(jsonPath("$.name").value("유저1"));
    }

    @Test
    @DisplayName("내 정보, with empty apiKey cookie")
    void t106() throws Exception {
        // 로그아웃 등으로 값이 빈 apiKey 쿠키만 남아 있으면 인증 정보가 없는 것과 같다
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .cookie(new Cookie("apiKey", ""))
                )
                .andDo(print());

        resultActions
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                .andExpect(jsonPath("$.msg").value("로그인 후 이용해주세요."));
    }

    @Test
    @DisplayName("샘플 회원은 개발·테스트 환경에서 username이 곧 apiKey다")
    void t107() throws Exception {
        // 040부터: 운영 환경이 아니면 샘플 회원의 apiKey를 username과 같게 만든다
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer user1")
                )
                .andDo(print());

        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("유저1"));

        assertThat(memberService.findByUsername("system").get().getApiKey()).isEqualTo("system");
    }

    @Test
    @DisplayName("로그인 → 내 정보 → 로그아웃 → 내 정보, 쿠키만으로 흐름 확인")
    void t108() throws Exception {
        // 1. 로그인하면 apiKey 쿠키를 받는다
        Cookie loginCookie = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user2",
                                            "password": "1234"
                                        }
                                        """)
                )
                .andReturn().getResponse().getCookie("apiKey");

        // 2. 그 쿠키로 내 정보를 볼 수 있다
        mvc.perform(get("/api/v1/members/me").cookie(loginCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("유저2"));

        // 3. 로그아웃하면 서버가 같은 이름의 빈 쿠키(maxAge=0)를 내려 준다
        Cookie logoutCookie = mvc
                .perform(delete("/api/v1/members/logout").cookie(loginCookie))
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie("apiKey");

        // 4. 브라우저는 쿠키를 빈 값으로 바꾸므로, 이제 내 정보를 볼 수 없다
        mvc.perform(get("/api/v1/members/me").cookie(logoutCookie))
                .andDo(print())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"));
    }

    @Test
    @DisplayName("내 정보, 유효한 accessToken이 있으면 apiKey보다 우선")
    void t109() throws Exception {
        Member user1 = memberService.findByUsername("user1").get();
        String user1AccessToken = memberService.genAccessToken(user1);

        // 헤더 형식: Bearer {apiKey} {accessToken}
        // apiKey 자리에 엉뚱한 값을 넣어도, accessToken이 유효하면 그 토큰의 주인으로 인증된다
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer wrong-api-key " + user1AccessToken)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("유저1"));
    }

    @Test
    @DisplayName("내 정보, accessToken이 위조되었으면 apiKey로 인증")
    void t110() throws Exception {
        // 다른 비밀키로 서명한 user1 토큰 = 우리 서버 입장에서는 위조된 토큰
        String forgedAccessToken = Ut.jwt.toString(
                "zyxwvutsrqponmlkjihgfedcba9876543210zyxwvutsrqponmlkjihgfedcba9876543210",
                60,
                Map.of("id", 3, "username", "user1")
        );

        // 토큰은 무시되고 apiKey(user3)로 인증된다
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer user3 " + forgedAccessToken)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("유저3"));
    }

    @Test
    @DisplayName("내 정보, accessToken이 위조되었고 apiKey도 틀리면 401-3")
    void t111() throws Exception {
        String forgedAccessToken = Ut.jwt.toString(
                "zyxwvutsrqponmlkjihgfedcba9876543210zyxwvutsrqponmlkjihgfedcba9876543210",
                60,
                Map.of("id", 3, "username", "user1")
        );

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer wrong-api-key " + forgedAccessToken)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-3"));
    }

    @Test
    @DisplayName("내 정보, with valid accessToken, 재발급하지 않는다")
    void t112() throws Exception {
        Member actor = memberService.findByUsername("user1").get();
        String actorAccessToken = memberService.genAccessToken(actor);

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer " + actor.getApiKey() + " " + actorAccessToken)
                )
                .andDo(print());

        // 토큰이 멀쩡하면 새 토큰을 만들 이유가 없다
        resultActions
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Authorization"))
                .andExpect(cookie().doesNotExist("accessToken"));
    }

    @Test
    @DisplayName("내 정보, 재발급받은 accessToken은 apiKey가 틀려도 통한다")
    void t113() throws Exception {
        Member actor = memberService.findByUsername("user1").get();

        // 1) 망가진 토큰 + 맞는 apiKey -> 새 토큰이 응답 헤더로 온다
        String reissuedAccessToken = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer " + actor.getApiKey() + " wrong-access-token")
                )
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getHeader("Authorization");

        assertThat(reissuedAccessToken).isNotBlank();

        // 2) 그 새 토큰만 있으면(apiKey는 틀려도) 인증된다 = 진짜로 쓸 수 있는 토큰
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer wrong-api-key " + reissuedAccessToken)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("유저1"));
    }

    @Test
    @DisplayName("내 정보, 토큰도 apiKey도 틀리면 401-3이고 토큰을 재발급하지 않는다")
    void t114() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer wrong-api-key wrong-access-token")
                )
                .andDo(print());

        resultActions
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-3"))
                .andExpect(header().doesNotExist("Authorization"))
                .andExpect(cookie().doesNotExist("accessToken"));
    }

    @Test
    @DisplayName("회원가입, 비밀번호는 평문이 아니라 BCrypt 해시로 저장된다")
    void t115() throws Exception {
        mvc
                .perform(
                        post("/api/v1/members")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "hashuser",
                                            "password": "my-secret-1",
                                            "nickname": "해시유저"
                                        }
                                        """)
                )
                .andExpect(status().isCreated());

        String storedPassword = memberService.findByUsername("hashuser").get().getPassword();

        // DB가 유출돼도 원래 비밀번호가 그대로 드러나지 않는다
        assertThat(storedPassword).isNotEqualTo("my-secret-1");
        assertThat(storedPassword).startsWith("$2");
        assertThat(passwordEncoder.matches("my-secret-1", storedPassword)).isTrue();
        assertThat(passwordEncoder.matches("my-secret-2", storedPassword)).isFalse();
    }

    @Test
    @DisplayName("같은 비밀번호라도 회원마다 저장값이 다르다(솔트)")
    void t116() {
        String user1Password = memberService.findByUsername("user1").get().getPassword();
        String user2Password = memberService.findByUsername("user2").get().getPassword();

        // 샘플 회원은 모두 "1234"지만 저장값은 서로 다르다
        assertThat(user1Password).isNotEqualTo("1234");
        assertThat(user1Password).isNotEqualTo(user2Password);
        assertThat(passwordEncoder.matches("1234", user1Password)).isTrue();
        assertThat(passwordEncoder.matches("1234", user2Password)).isTrue();
    }

    @Test
    @DisplayName("비밀번호 확인, 저장된 해시값 자체를 비밀번호로 쓰면 실패한다")
    void t117() {
        Member member = memberService.findByUsername("user1").get();
        String storedPassword = member.getPassword();

        // DB에서 해시값을 훔쳐도 그 값으로는 로그인할 수 없다
        // (API로 보내면 30자 제한에 먼저 걸려 400이 되므로, 비밀번호 확인 로직을 직접 검사한다)
        assertThatThrownBy(() -> memberService.checkPassword(member, storedPassword))
                .isInstanceOf(ServiceException.class)
                .hasMessageContaining("비밀번호가 일치하지 않습니다.");

        memberService.checkPassword(member, "1234");
    }

    @Test
    @DisplayName("인증 필터, 로그인은 예전(틀린) apiKey 쿠키가 남아 있어도 성공한다")
    void t118() throws Exception {
        // 로그인 주소는 인증 필터가 검사하지 않고 그냥 통과시킨다
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .cookie(new Cookie("apiKey", "old-wrong-api-key"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "1234"
                                        }
                                        """)
                )
                .andDo(print());

        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"));
    }

    @Test
    @DisplayName("인증 필터, 로그아웃은 Authorization 헤더 형식이 틀려도 성공한다")
    void t119() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        delete("/api/v1/members/logout")
                                .header("Authorization", "Token user1")
                )
                .andDo(print());

        resultActions
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode").value("200-1"));
    }

    @Test
    @DisplayName("인증 필터, API가 아닌 주소는 Authorization 헤더 형식이 틀려도 검사하지 않는다")
    void t120() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/")
                                .header("Authorization", "Token user1")
                )
                .andDo(print());

        resultActions
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("인증 필터, 필터에서 막힌 요청도 RsData 모양의 JSON으로 응답한다")
    void t121() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer wrong-api-key")
                )
                .andDo(print());

        // 컨트롤러까지 가지 못했다 = 필터가 응답을 만들었다
        resultActions
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.resultCode").value("401-3"))
                .andExpect(jsonPath("$.msg").exists());
    }

    @Test
    @DisplayName("재발급, accessToken이 틀리면 새 accessToken 쿠키는 한 번만 내려간다")
    void t122() throws Exception {
        Member actor = memberService.findByUsername("user1").get();

        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer " + actor.getApiKey() + " wrong-access-token")
                )
                .andDo(print());

        resultActions
                .andExpect(status().isOk())
                .andExpect(header().exists("Authorization"))
                .andExpect(result -> {
                    long accessTokenCookieCount = result.getResponse().getHeaders("Set-Cookie").stream()
                            .filter(cookie -> cookie.startsWith("accessToken="))
                            .count();

                    assertThat(accessTokenCookieCount).isEqualTo(1);
                });
    }

    @Test
    @DisplayName("인증 필터가 직접 만든 에러 응답(401-3)도 UTF-8이라 한글이 깨지지 않는다")
    void t123() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                                .header("Authorization", "Bearer wrong-api-key")
                )
                .andDo(print());

        resultActions
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-3"))
                // MockMvc는 응답 인코딩 기본값을 UTF-8로 채워 주므로, 서버가 Content-Type 헤더에 직접 적었는지를 본다
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsStringIgnoringCase("charset=UTF-8")))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains("API 키가 유효하지 않습니다."));
    }

    @Test
    @DisplayName("로그인이 필요한 주소를 인증 없이 부르면 Spring Security가 UTF-8 JSON으로 401-1을 준다")
    void t124() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        get("/api/v1/members/me")
                )
                .andDo(print());

        resultActions
                .andExpect(result -> assertThat(result.getHandler()).isNull())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.resultCode").value("401-1"))
                // MockMvc는 응답 인코딩 기본값을 UTF-8로 채워 주므로, 서버가 Content-Type 헤더에 직접 적었는지를 본다
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.containsStringIgnoringCase("charset=UTF-8")))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains("로그인 후 이용해주세요."));
    }

    @Test
    @DisplayName("로그인 쿠키에는 Secure, HttpOnly, SameSite=Strict와 유효기간 1년이 붙는다")
    void t125() throws Exception {
        ResultActions resultActions = mvc
                .perform(
                        post("/api/v1/members/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "username": "user1",
                                            "password": "1234"
                                        }
                                        """)
                )
                .andExpect(status().isOk());

        for (String name : new String[]{"apiKey", "accessToken"}) {
            resultActions
                    .andExpect(cookie().secure(name, true))
                    .andExpect(cookie().httpOnly(name, true))
                    .andExpect(cookie().attribute(name, "SameSite", "Strict"))
                    .andExpect(cookie().domain(name, "localhost"))
                    .andExpect(cookie().path(name, "/"))
                    .andExpect(cookie().maxAge(name, 60 * 60 * 24 * 365));
        }
    }

    @Test
    @DisplayName("로그아웃 쿠키는 로그인 쿠키와 같은 Domain·Path로 만료시켜야 브라우저에서 지워진다")
    void t126() throws Exception {
        ResultActions resultActions = mvc
                .perform(delete("/api/v1/members/logout"))
                .andExpect(status().isOk());

        for (String name : new String[]{"apiKey", "accessToken"}) {
            resultActions
                    .andExpect(cookie().maxAge(name, 0))
                    .andExpect(cookie().domain(name, "localhost"))
                    .andExpect(cookie().path(name, "/"));
        }
    }
}

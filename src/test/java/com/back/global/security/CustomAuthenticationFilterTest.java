package com.back.global.security;

import com.back.domain.member.member.entity.Member;
import com.back.domain.member.member.service.MemberService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * 인증 필터가 Spring Security에 "누가 인증됐는지"를 제대로 기록하는지 확인한다.
 * <p>
 * Spring Security는 요청이 끝나면 이 기록(SecurityContext)을 지운다.
 * 그래서 보안 필터 체인 바로 뒤에 "엿보기 필터"를 하나 붙여, 요청이 컨트롤러로 가는 순간의 기록을 붙잡아 둔다.
 */
@ActiveProfiles("test")
@SpringBootTest
@Transactional
public class CustomAuthenticationFilterTest {
    @Autowired
    private WebApplicationContext context;
    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter springSecurityFilterChain;
    @Autowired
    private MemberService memberService;

    private Authentication perform(MockHttpServletRequestBuilder request) throws Exception {
        AtomicReference<Authentication> seen = new AtomicReference<>();

        Filter peek = (req, resp, chain) -> {
            seen.set(SecurityContextHolder.getContext().getAuthentication());
            chain.doFilter(req, resp);
        };

        MockMvc mvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(springSecurityFilterChain, peek)
                .build();

        mvc.perform(request);

        return seen.get();
    }

    private List<String> authorities(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }

    @Test
    @DisplayName("인증되면 SecurityUser에 회원 번호·아이디·이름이 담긴다")
    void t101() throws Exception {
        Member user1 = memberService.findByUsername("user1").get();

        Authentication authentication = perform(
                get("/api/v1/members/me").header("Authorization", "Bearer " + user1.getApiKey())
        );

        assertThat(authentication.getPrincipal()).isInstanceOf(SecurityUser.class);

        SecurityUser securityUser = (SecurityUser) authentication.getPrincipal();
        assertThat(securityUser.getId()).isEqualTo(user1.getId());
        assertThat(securityUser.getUsername()).isEqualTo("user1");
        assertThat(securityUser.getName()).isEqualTo(user1.getName());
        // 비밀번호는 담지 않는다
        assertThat(securityUser.getPassword()).isEmpty();
    }

    @Test
    @DisplayName("일반 회원은 권한이 없고, admin·system은 ROLE_ADMIN 권한을 받는다")
    void t102() throws Exception {
        for (String username : List.of("user1", "admin", "system")) {
            Member member = memberService.findByUsername(username).get();

            Authentication authentication = perform(
                    get("/api/v1/members/me").header("Authorization", "Bearer " + member.getApiKey())
            );

            if (username.equals("user1"))
                assertThat(authorities(authentication)).as(username).isEmpty();
            else
                assertThat(authorities(authentication)).as(username).containsExactly("ROLE_ADMIN");
        }
    }

    @Test
    @DisplayName("apiKey가 틀려도 유효한 accessToken만으로 관리자 권한을 받는다(DB를 보지 않고 토큰 속 아이디로 판단)")
    void t103() throws Exception {
        Member admin = memberService.findByUsername("admin").get();
        String accessToken = memberService.genAccessToken(admin);

        Authentication authentication = perform(
                get("/api/v1/members/me").header("Authorization", "Bearer wrong-api-key " + accessToken)
        );

        assertThat(((SecurityUser) authentication.getPrincipal()).getUsername()).isEqualTo("admin");
        assertThat(authorities(authentication)).containsExactly("ROLE_ADMIN");
    }

    @Test
    @DisplayName("인증 정보가 없으면 Spring Security에는 익명 사용자로 남는다")
    void t104() throws Exception {
        Authentication authentication = perform(get("/api/v1/posts"));

        assertThat(authentication.getPrincipal()).isNotInstanceOf(SecurityUser.class);
        assertThat(authorities(authentication)).containsExactly("ROLE_ANONYMOUS");
    }
}

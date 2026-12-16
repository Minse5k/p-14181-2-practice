package com.back.global.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
@SpringBootTest
@Transactional
public class CustomUserDetailsServiceTest {
    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    @Test
    @DisplayName("아이디로 찾은 회원을 SecurityUser로 돌려준다(관리자만 ROLE_ADMIN)")
    void t101() {
        UserDetails admin = customUserDetailsService.loadUserByUsername("admin");
        UserDetails user1 = customUserDetailsService.loadUserByUsername("user1");

        assertThat(admin).isInstanceOf(SecurityUser.class);
        assertThat(admin.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList()).containsExactly("ROLE_ADMIN");

        assertThat(user1).isInstanceOf(SecurityUser.class);
        assertThat(((SecurityUser) user1).getName()).isEqualTo("유저1");
        assertThat(user1.getAuthorities().isEmpty()).isTrue();
    }

    @Test
    @DisplayName("없는 아이디면 UsernameNotFoundException")
    void t102() {
        assertThatThrownBy(() -> customUserDetailsService.loadUserByUsername("no-such-user"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}

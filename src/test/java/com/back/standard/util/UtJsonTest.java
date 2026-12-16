package com.back.standard.util;

import com.back.global.rsData.RsData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest
public class UtJsonTest {
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Ut.json은 스프링이 관리하는 ObjectMapper를 그대로 쓴다")
    void t101() {
        assertThat(Ut.json.objectMapper).isSameAs(objectMapper);
    }

    @Test
    @DisplayName("메시지에 따옴표·줄바꿈이 있어도 올바른 JSON이 되고, data는 있고 statusCode는 없다")
    void t102() {
        String msg = "\"따옴표\"와\n줄바꿈";

        JsonNode json = objectMapper.readTree(Ut.json.toString(new RsData<Void>("401-1", msg)));

        assertThat(json.get("msg").asString()).isEqualTo(msg);
        assertThat(json.has("data")).isTrue();
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(json.has("statusCode")).isFalse();
    }
}

package cn.iocoder.yudao.module.erp.architecture;

import cn.iocoder.yudao.framework.jackson.config.YudaoJacksonAutoConfiguration;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YudaoJacksonAutoConfigurationTest {

    @Test
    void localDateSerializesAsIsoStringEvenWhenWriteDatesAsTimestampsEnabled() throws Exception {
        YudaoJacksonAutoConfiguration config = new YudaoJacksonAutoConfiguration();
        Jackson2ObjectMapperBuilder builder = new Jackson2ObjectMapperBuilder()
                .featuresToEnable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .modules(new JavaTimeModule(), config.timestampSupportModuleBean());
        config.ldtEpochMillisCustomizer().customize(builder);
        ObjectMapper objectMapper = builder.build();

        LocalDate date = LocalDate.of(2026, 12, 22);
        String json = objectMapper.writeValueAsString(date);
        assertEquals("\"2026-12-22\"", json);
        assertEquals(date, objectMapper.readValue("\"2026-12-22\"", LocalDate.class));
        assertEquals(date, objectMapper.readValue("[2026,12,22]", LocalDate.class));

        LocalDateTime dateTime = LocalDateTime.of(2026, 12, 22, 10, 30, 0);
        String dtJson = objectMapper.writeValueAsString(dateTime);
        assertTrue(dtJson.matches("\\d+"), "LocalDateTime should remain epoch millis, got: " + dtJson);
    }

}

package cn.iocoder.yudao.module.erp.dal.redis.no;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.DateUtil;
import cn.iocoder.yudao.module.erp.dal.redis.RedisKeyConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErpNoRedisDAOTest {

    @InjectMocks
    private ErpNoRedisDAO erpNoRedisDAO;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        lenient().when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        ReflectionTestUtils.setField(erpNoRedisDAO, "jdbcTemplate", jdbcTemplate);
    }

    @Test
    void testGenerate_coldRedisSeedsFromDatabaseMaxNo() {
        String today = DateUtil.format(LocalDateTime.now(), DatePattern.PURE_DATE_PATTERN);
        String noPrefix = ErpNoRedisDAO.PAYMENT_NO_PREFIX + today;
        String key = RedisKeyConstants.NO + noPrefix;

        when(stringRedisTemplate.hasKey(key)).thenReturn(false);
        when(jdbcTemplate.queryForObject(
                eq("SELECT MAX(no) FROM erp_fin_payment WHERE no LIKE ?"),
                eq(String.class),
                eq(noPrefix + "%")))
                .thenReturn(noPrefix + "000001");
        when(valueOperations.increment(key)).thenReturn(2L);

        String result = erpNoRedisDAO.generate(ErpNoRedisDAO.PAYMENT_NO_PREFIX);

        assertEquals(noPrefix + "000002", result);
        verify(valueOperations).setIfAbsent(key, "1", Duration.ofDays(1L));
        verify(valueOperations).increment(key);
        verify(stringRedisTemplate).expire(key, Duration.ofDays(1L));
    }

    @Test
    void testGenerate_warmRedisSkipsDatabaseQuery() {
        String today = DateUtil.format(LocalDateTime.now(), DatePattern.PURE_DATE_PATTERN);
        String noPrefix = ErpNoRedisDAO.PAYMENT_NO_PREFIX + today;
        String key = RedisKeyConstants.NO + noPrefix;

        when(stringRedisTemplate.hasKey(key)).thenReturn(true);
        when(valueOperations.increment(key)).thenReturn(3L);

        String result = erpNoRedisDAO.generate(ErpNoRedisDAO.PAYMENT_NO_PREFIX);

        assertEquals(noPrefix + "000003", result);
        verify(jdbcTemplate, never()).queryForObject(anyString(), eq(String.class), any());
        verify(valueOperations, never()).setIfAbsent(anyString(), anyString(), any());
    }

    @Test
    void testGenerate_nullJdbcTemplateWorksWithRedisOnly() {
        ReflectionTestUtils.setField(erpNoRedisDAO, "jdbcTemplate", null);
        String today = DateUtil.format(LocalDateTime.now(), DatePattern.PURE_DATE_PATTERN);
        String noPrefix = ErpNoRedisDAO.PAYMENT_NO_PREFIX + today;
        String key = RedisKeyConstants.NO + noPrefix;

        when(valueOperations.increment(key)).thenReturn(1L);

        String result = erpNoRedisDAO.generate(ErpNoRedisDAO.PAYMENT_NO_PREFIX);

        assertEquals(noPrefix + "000001", result);
        verify(stringRedisTemplate, never()).hasKey(anyString());
    }
}

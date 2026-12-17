package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemProjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.PAYMENT_ALLOCATION_AMOUNT_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link PaymentAllocationWriter} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class PaymentAllocationWriterTest {

    @Mock
    private ErpFinPaymentItemProjectMapper paymentItemProjectMapper;

    private PaymentAllocationWriter writer;

    @BeforeEach
    void setUp() {
        writer = new PaymentAllocationWriter(paymentItemProjectMapper);
    }

    @Test
    void writeExactAllocation_withProject_replacesOldAndWritesExact() {
        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(800L).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(1L).amount(new BigDecimal("250.000000")).build();

        writer.writeExactAllocation(payment, item, 10L);

        verify(paymentItemProjectMapper).deleteByPaymentItemId(1L);
        ArgumentCaptor<ErpFinPaymentItemProjectDO> captor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper).insert(captor.capture());
        assertThat(captor.getValue().getProjectId()).isEqualTo(10L);
        assertThat(captor.getValue().getAmount()).isEqualByComparingTo("250.000000");
        assertThat(captor.getValue().getAllocationBasis()).isEqualTo(ErpFinPaymentItemProjectDO.BASIS_EXACT);
    }

    @Test
    void writeExactAllocation_nullProject_clearsOldWithoutInserting() {
        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(800L).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(1L).amount(new BigDecimal("250.000000")).build();

        writer.writeExactAllocation(payment, item, null);

        verify(paymentItemProjectMapper).deleteByPaymentItemId(1L);
        verify(paymentItemProjectMapper, never()).insert(any(ErpFinPaymentItemProjectDO.class));
    }

    @Test
    void writeWeightedAllocation_multipleProjects_residualDropsToFirstLargestByWeightAndProjectId() {
        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(800L).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(2L).amount(new BigDecimal("400.000000")).build();
        Map<Long, BigDecimal> weights = new LinkedHashMap<>();
        weights.put(13L, new BigDecimal("100.000000"));
        weights.put(11L, new BigDecimal("100.000000"));
        weights.put(12L, new BigDecimal("100.000000"));

        writer.writeWeightedAllocation(payment, item, weights, null, false);

        ArgumentCaptor<ErpFinPaymentItemProjectDO> captor =
                ArgumentCaptor.forClass(ErpFinPaymentItemProjectDO.class);
        verify(paymentItemProjectMapper, times(3)).insert(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(ErpFinPaymentItemProjectDO::getProjectId,
                        ErpFinPaymentItemProjectDO::getAmount,
                        ErpFinPaymentItemProjectDO::getAllocationBasis)
                .containsExactlyInAnyOrder(
                        tuple(11L, new BigDecimal("133.333334"), ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL),
                        tuple(12L, new BigDecimal("133.333333"), ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL),
                        tuple(13L, new BigDecimal("133.333333"), ErpFinPaymentItemProjectDO.BASIS_PROPORTIONAL));
    }

    @Test
    void writeWeightedAllocation_emptyWeightsAndRequireProject_throws() {
        ErpFinPaymentDO payment = ErpFinPaymentDO.builder().id(800L).build();
        ErpFinPaymentItemDO item = ErpFinPaymentItemDO.builder()
                .id(3L).amount(new BigDecimal("100.000000")).build();

        assertThatThrownBy(() -> writer.writeWeightedAllocation(payment, item, Map.of(), null, true))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", PAYMENT_ALLOCATION_AMOUNT_INVALID.getCode());
    }

}

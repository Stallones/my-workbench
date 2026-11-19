package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpProjectCostServiceImpl} 的单元测试
 *
 * 覆盖：按付款明细重新激活成本、按来源明细反冲成本。
 */
@ExtendWith(MockitoExtension.class)
class ErpProjectCostServiceImplTest {

    private static final Long PAYMENT_ID = 800L;
    private static final Long ITEM_ID = 9L;

    @Mock
    private ErpProjectCostMapper projectCostMapper;

    @InjectMocks
    private ErpProjectCostServiceImpl projectCostService;

    @Test
    void reactivateCost_logicallyDeletesReversalsBySourceItem() {
        projectCostService.reactivateCost(DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, ITEM_ID);

        verify(projectCostMapper).reactivateBySourceItem(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, ITEM_ID);
    }

    @Test
    void reverseCostBySourceItem_insertsReversalForMatchedCost() {
        ErpProjectCostDO original = ErpProjectCostDO.builder()
                .id(1L)
                .projectId(2L)
                .costType("TAX")
                .costCodeId(0L)
                .sourceType(DocumentBizTypeConstants.PAYMENT)
                .sourceId(PAYMENT_ID)
                .sourceItemId(ITEM_ID)
                .amount(new BigDecimal("50.000000"))
                .businessDate(LocalDate.of(2026, 11, 18))
                .direction(1)
                .build();
        when(projectCostMapper.selectListUnreversedBySourceItem(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, ITEM_ID))
                .thenReturn(List.of(original));

        projectCostService.reverseCostBySourceItem(
                DocumentBizTypeConstants.PAYMENT, PAYMENT_ID, ITEM_ID);

        ArgumentCaptor<ErpProjectCostDO> captor =
                ArgumentCaptor.forClass(ErpProjectCostDO.class);
        verify(projectCostMapper).insert(captor.capture());
        ErpProjectCostDO reversal = captor.getValue();
        assertThat(reversal.getDirection()).isEqualTo(-1);
        assertThat(reversal.getReversalOf()).isEqualTo(1L);
        assertThat(reversal.getAmount()).isEqualByComparingTo("-50.000000");
        assertThat(reversal.getSourceType()).isEqualTo(DocumentBizTypeConstants.PAYMENT);
        assertThat(reversal.getSourceId()).isEqualTo(PAYMENT_ID);
        assertThat(reversal.getSourceItemId()).isEqualTo(ITEM_ID);
        assertThat(reversal.getCostType()).isEqualTo("TAX");
    }

}

package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealSettlementDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealSettlementMapper;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;

/**
 * {@link DefaultCounterpartyResolver} 单元测试
 */
@ExtendWith(MockitoExtension.class)
class DefaultCounterpartyResolverTest {

    static {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, ErpFinPaymentItemDO.class);
    }

    @Mock
    private ErpArchiveLookupMapper archiveLookupMapper;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpMealRecordMapper mealRecordMapper;
    @Mock
    private ErpMealSettlementMapper mealSettlementMapper;

    private DefaultCounterpartyResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new DefaultCounterpartyResolver(
                archiveLookupMapper, erpAdapter,
                paymentItemMapper, reimburseMapper, mealRecordMapper, mealSettlementMapper);
    }

    @Test
    void resolveNames_resolvesAllSupportedTypesAndSubcontractorViaSupplier() {
        when(archiveLookupMapper.selectWorkersIncludingDeleted(Set.of(1L)))
                .thenReturn(List.of(archiveRow(1L, "张工人", 0)));
        when(archiveLookupMapper.selectTeamsIncludingDeleted(Set.of(2L)))
                .thenReturn(List.of(archiveRow(2L, "瓦工班组", 0)));
        when(archiveLookupMapper.selectSystemUsersIncludingDeleted(Set.of(3L)))
                .thenReturn(List.of(archiveRow(3L, "李员工", 0)));
        when(erpAdapter.getSupplierMap(Set.of(4L, 5L))).thenReturn(Map.of(
                4L, ErpSupplierDO.builder().id(4L).name("建材供应商").build(),
                5L, ErpSupplierDO.builder().id(5L).name("分包合作方").build()));
        when(erpAdapter.getCustomerMap(Set.of(6L)))
                .thenReturn(Map.of(6L, ErpCustomerDO.builder().id(6L).name("甲方客户").build()));
        when(erpAdapter.getAccountMap(Set.of(7L)))
                .thenReturn(Map.of(7L, ErpAccountDO.builder().id(7L).name("对公基本户").build()));

        Map<CounterpartyKey, String> result = resolver.resolveNames(List.of(
                new CounterpartyKey("WORKER", 1L),
                new CounterpartyKey("TEAM", 2L),
                new CounterpartyKey("EMPLOYEE", 3L),
                new CounterpartyKey("SUPPLIER", 4L),
                new CounterpartyKey("SUBCONTRACTOR", 5L),
                new CounterpartyKey("CUSTOMER", 6L),
                new CounterpartyKey("ACCOUNT", 7L),
                new CounterpartyKey("OTHER", null)));

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                new CounterpartyKey("WORKER", 1L), "张工人",
                new CounterpartyKey("TEAM", 2L), "瓦工班组",
                new CounterpartyKey("EMPLOYEE", 3L), "李员工",
                new CounterpartyKey("SUPPLIER", 4L), "建材供应商",
                new CounterpartyKey("SUBCONTRACTOR", 5L), "分包合作方",
                new CounterpartyKey("CUSTOMER", 6L), "甲方客户",
                new CounterpartyKey("ACCOUNT", 7L), "对公基本户"));
    }

    @Test
    void resolveNames_onlyQueriesTypesPresentInKeys() {
        when(archiveLookupMapper.selectWorkersIncludingDeleted(Set.of(10L)))
                .thenReturn(List.of(archiveRow(10L, "王工", 0)));

        Map<CounterpartyKey, String> result = resolver.resolveNames(
                List.of(new CounterpartyKey("WORKER", 10L)));

        assertThat(result).containsEntry(new CounterpartyKey("WORKER", 10L), "王工");
        verify(archiveLookupMapper, never()).selectTeamsIncludingDeleted(anyCollection());
        verify(archiveLookupMapper, never()).selectSystemUsersIncludingDeleted(anyCollection());
        verifyNoInteractions(erpAdapter);
    }

    @Test
    void resolveFallbackPaymentPayeeNames_handlesReimburseClaimantAndMealFallback() {
        when(paymentItemMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(
                List.of(ErpFinPaymentItemDO.builder().id(1L).paymentId(100L)
                        .bizType("REIMBURSE").bizId(501L).build()),
                List.of(ErpFinPaymentItemDO.builder().id(3L).paymentId(103L)
                        .bizType("MEAL_SETTLEMENT").bizId(701L).build()),
                List.of(ErpFinPaymentItemDO.builder().id(2L).paymentId(101L)
                        .bizType("MEAL_RECORD").bizId(601L).build()));
        when(reimburseMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpFinReimburseDO.builder().id(501L).claimantName(" 陈七 ").build()));
        when(mealSettlementMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpMealSettlementDO.builder().id(701L).payeeName(" 汇总食堂 ").build()));
        when(mealRecordMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpMealRecordDO.builder().id(601L).payeeName(" 食堂老王 ").build()));

        Map<Long, String> typesByPaymentId = new LinkedHashMap<>();
        typesByPaymentId.put(100L, "REIMBURSE");
        typesByPaymentId.put(101L, "MEAL");
        typesByPaymentId.put(102L, "MEAL");
        typesByPaymentId.put(103L, "MEAL");

        Map<Long, String> result = resolver.resolveFallbackPaymentPayeeNames(typesByPaymentId);

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                100L, "陈七",
                101L, "食堂老王",
                102L, "餐费",
                103L, "汇总食堂"));
    }

    @Test
    void resolveFallbackPaymentPayeeNames_prefersLatestDeletedEmployeeArchiveName() {
        when(paymentItemMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(
                List.of(ErpFinPaymentItemDO.builder().id(1L).paymentId(100L)
                        .bizType("REIMBURSE").bizId(501L).build()));
        when(reimburseMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpFinReimburseDO.builder().id(501L)
                        .claimantType("EMPLOYEE").claimantId(3L).claimantName("旧昵称")
                        .build()));
        when(archiveLookupMapper.selectSystemUsersIncludingDeleted(anyCollection()))
                .thenReturn(List.of(archiveRow(3L, "最新昵称", 1)));

        Map<Long, String> result = resolver.resolveFallbackPaymentPayeeNames(Map.of(100L, "REIMBURSE"));

        assertThat(result).containsEntry(100L, "最新昵称");
    }

    private static ErpArchiveLookupMapper.ArchiveNameRow archiveRow(Long id, String name, int deleted) {
        ErpArchiveLookupMapper.ArchiveNameRow row = new ErpArchiveLookupMapper.ArchiveNameRow();
        row.setId(id);
        row.setName(name);
        row.setDeleted(deleted);
        return row;
    }

}

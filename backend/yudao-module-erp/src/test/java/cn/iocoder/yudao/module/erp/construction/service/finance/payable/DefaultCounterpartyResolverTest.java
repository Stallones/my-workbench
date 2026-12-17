package cn.iocoder.yudao.module.erp.construction.service.finance.payable;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpMealRecordDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinPaymentItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpMealRecordMapper;
import cn.iocoder.yudao.module.erp.construction.framework.masterdata.ErpMasterDataAdapter;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.erp.dal.dataobject.customer.ErpCustomerDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.finance.ErpAccountDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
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
    private ErpWorkerService workerService;
    @Mock
    private ErpTeamService teamService;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private ErpMasterDataAdapter erpAdapter;
    @Mock
    private ErpFinPaymentItemMapper paymentItemMapper;
    @Mock
    private ErpFinReimburseMapper reimburseMapper;
    @Mock
    private ErpMealRecordMapper mealRecordMapper;

    private DefaultCounterpartyResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new DefaultCounterpartyResolver(
                workerService, teamService, adminUserService, erpAdapter,
                paymentItemMapper, reimburseMapper, mealRecordMapper);
    }

    @Test
    void resolveNames_resolvesAllSupportedTypesAndSubcontractorViaSupplier() {
        when(workerService.getWorkerList(Set.of(1L)))
                .thenReturn(List.of(ErpWorkerDO.builder().id(1L).name("张工人").build()));
        when(teamService.getTeamList(Set.of(2L)))
                .thenReturn(List.of(ErpTeamDO.builder().id(2L).name("瓦工班组").build()));
        AdminUserDO emp = new AdminUserDO();
        emp.setId(3L);
        emp.setNickname("李员工");
        when(adminUserService.getUserList(Set.of(3L))).thenReturn(List.of(emp));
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
        when(workerService.getWorkerList(Set.of(10L)))
                .thenReturn(List.of(ErpWorkerDO.builder().id(10L).name("王工").build()));

        Map<CounterpartyKey, String> result = resolver.resolveNames(
                List.of(new CounterpartyKey("WORKER", 10L)));

        assertThat(result).containsEntry(new CounterpartyKey("WORKER", 10L), "王工");
        verifyNoInteractions(teamService, adminUserService, erpAdapter);
    }

    @Test
    void resolveFallbackPaymentPayeeNames_handlesReimburseClaimantAndMealFallback() {
        when(paymentItemMapper.selectList(any(LambdaQueryWrapper.class))).thenReturn(
                List.of(ErpFinPaymentItemDO.builder().id(1L).paymentId(100L)
                        .bizType("REIMBURSE").bizId(501L).build()),
                List.of(ErpFinPaymentItemDO.builder().id(2L).paymentId(101L)
                        .bizType("MEAL_RECORD").bizId(601L).build()));
        when(reimburseMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpFinReimburseDO.builder().id(501L).claimantName(" 陈七 ").build()));
        when(mealRecordMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                ErpMealRecordDO.builder().id(601L).payeeName(" 食堂老王 ").build()));

        Map<Long, String> typesByPaymentId = new LinkedHashMap<>();
        typesByPaymentId.put(100L, "REIMBURSE");
        typesByPaymentId.put(101L, "MEAL");
        typesByPaymentId.put(102L, "MEAL");

        Map<Long, String> result = resolver.resolveFallbackPaymentPayeeNames(typesByPaymentId);

        assertThat(result).containsExactlyInAnyOrderEntriesOf(Map.of(
                100L, "陈七",
                101L, "食堂老王",
                102L, "餐费"));
    }

}

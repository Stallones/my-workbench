package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.cost.ProjectCostSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoicePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceProjectSummaryReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceProjectSummaryRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.invoice.FinInvoiceSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinInvoiceDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectCostDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinInvoiceMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.FinInvoiceStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpSupplierDO;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpPurchaseInMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.purchase.ErpSupplierMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_INVOICE_AMOUNT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_INVOICE_COST_FLAG_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_INVOICE_RECEIVER_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_INVOICE_SELF_TAX_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.FIN_INVOICE_SYNCED_CANNOT_VOID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpFinInvoiceServiceImpl} 的单元测试
 */
@ExtendWith(MockitoExtension.class)
class ErpFinInvoiceServiceImplTest {

    static {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ErpFinInvoiceDO.class);
    }

    private static final Long PROJECT_ID = 1L;
    private static final Long INVOICE_ID = 8L;
    private static final Long PURCHASE_IN_ID = 21L;
    private static final LocalDate INVOICE_DATE = LocalDate.of(2026, 11, 22);

    @Mock
    private ErpFinInvoiceMapper invoiceMapper;
    @Mock
    private ErpProjectService projectService;
    @Mock
    private ErpContractMapper contractMapper;
    @Mock
    private ErpPurchaseInMapper purchaseInMapper;
    @Mock
    private ErpSupplierMapper supplierMapper;
    @Mock
    private ErpProjectCostService projectCostService;
    @Mock
    private ErpProjectCostMapper projectCostMapper;
    @Mock
    private ErpDocumentEventService documentEventService;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpFinInvoiceServiceImpl invoiceService;

    // ========== create / update ==========

    @Test
    void createFinInvoice_qualToOwner_computesTaxFromPercent() {
        when(noRedisDAO.generate(ErpNoRedisDAO.FIN_INVOICE_NO_PREFIX))
                .thenReturn("FP20261122000001");

        invoiceService.createFinInvoice(saveReq("QUAL_TO_OWNER", "109000", "9"));

        ArgumentCaptor<ErpFinInvoiceDO> captor = ArgumentCaptor.forClass(ErpFinInvoiceDO.class);
        verify(invoiceMapper).insert(captor.capture());
        ErpFinInvoiceDO invoice = captor.getValue();
        assertThat(invoice.getNo()).isEqualTo("FP20261122000001");
        assertThat(invoice.getReceiverType()).isEqualTo("OWNER");
        assertThat(invoice.getAmountTaxExcl()).isEqualByComparingTo("100000.000000");
        assertThat(invoice.getTaxAmount()).isEqualByComparingTo("9000.000000");
        assertThat(invoice.getPeriodYm()).isEqualTo("2026-11");
        assertThat(invoice.getStatus()).isEqualTo(FinInvoiceStatusEnum.ACTIVE.getStatus());
        verify(projectCostService, never()).addCost(any());
    }

    @Test
    void createFinInvoice_selfToQualWithSelfTax_postsTaxCost() {
        when(noRedisDAO.generate(ErpNoRedisDAO.FIN_INVOICE_NO_PREFIX))
                .thenReturn("FP20261122000002");
        FinInvoiceSaveReqVO reqVO = saveReq("SELF_TO_QUAL", "100000", "1");
        reqVO.setSelfTaxPaid(new BigDecimal("1000"));
        reqVO.setIncludeInCost(true);

        invoiceService.createFinInvoice(reqVO);

        ArgumentCaptor<ProjectCostSaveReqVO> costCaptor =
                ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).addCost(costCaptor.capture());
        assertThat(costCaptor.getValue().getCostType()).isEqualTo("TAX");
        assertThat(costCaptor.getValue().getSourceType())
                .isEqualTo(DocumentBizTypeConstants.FIN_INVOICE);
        assertThat(costCaptor.getValue().getAmount()).isEqualByComparingTo("1000.000000");
        assertThat(costCaptor.getValue().getProjectId()).isEqualTo(PROJECT_ID);
    }

    @Test
    void createFinInvoice_selfTaxOnQualToOwner_throws() {
        FinInvoiceSaveReqVO reqVO = saveReq("QUAL_TO_OWNER", "100000", "9");
        reqVO.setSelfTaxPaid(new BigDecimal("100"));

        assertThatThrownBy(() -> invoiceService.createFinInvoice(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_INVOICE_SELF_TAX_INVALID.getCode());
        verify(invoiceMapper, never()).insert(any(ErpFinInvoiceDO.class));
    }

    @Test
    void createFinInvoice_includeWithoutSelfTax_throws() {
        FinInvoiceSaveReqVO reqVO = saveReq("SELF_TO_QUAL", "100000", "1");
        reqVO.setIncludeInCost(true);

        assertThatThrownBy(() -> invoiceService.createFinInvoice(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_INVOICE_COST_FLAG_INVALID.getCode());
    }

    @Test
    void createFinInvoice_wrongReceiverForDirection_throws() {
        FinInvoiceSaveReqVO reqVO = saveReq("QUAL_TO_OWNER", "100000", "9");
        reqVO.setReceiverType("QUAL_COMPANY");

        assertThatThrownBy(() -> invoiceService.createFinInvoice(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_INVOICE_RECEIVER_INVALID.getCode());
    }

    @Test
    void createFinInvoice_amountMismatch_throws() {
        FinInvoiceSaveReqVO reqVO = saveReq("QUAL_TO_OWNER", "100000", "9");
        reqVO.setAmountTaxExcl(new BigDecimal("100000"));
        reqVO.setTaxAmount(new BigDecimal("8000"));

        assertThatThrownBy(() -> invoiceService.createFinInvoice(reqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_INVOICE_AMOUNT_INVALID.getCode());
    }

    @Test
    void updateFinInvoice_manual_reversesOldCostAndPostsNewVersion() {
        ErpFinInvoiceDO existing = manualInvoice();
        when(invoiceMapper.selectByIdForUpdate(INVOICE_ID)).thenReturn(existing);
        when(projectCostMapper.selectList(any())).thenReturn(List.of(
                cost(0, "1000"), cost(1, "1200")));
        FinInvoiceSaveReqVO reqVO = saveReq("SELF_TO_QUAL", "100000", "1");
        reqVO.setId(INVOICE_ID);
        reqVO.setSelfTaxPaid(new BigDecimal("1500"));
        reqVO.setIncludeInCost(true);

        invoiceService.updateFinInvoice(reqVO);

        verify(projectCostService).reverseCost(DocumentBizTypeConstants.FIN_INVOICE, INVOICE_ID);
        ArgumentCaptor<ProjectCostSaveReqVO> captor =
                ArgumentCaptor.forClass(ProjectCostSaveReqVO.class);
        verify(projectCostService).addCost(captor.capture());
        assertThat(captor.getValue().getPostingVersion()).isEqualTo(2);
        assertThat(captor.getValue().getAmount()).isEqualByComparingTo("1500.000000");
    }

    @Test
    void voidFinInvoice_manual_reversesCostAndMarksVoid() {
        when(invoiceMapper.selectByIdForUpdate(INVOICE_ID)).thenReturn(manualInvoice());

        invoiceService.voidFinInvoice(INVOICE_ID);

        ArgumentCaptor<ErpFinInvoiceDO> captor = ArgumentCaptor.forClass(ErpFinInvoiceDO.class);
        verify(invoiceMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(FinInvoiceStatusEnum.VOID.getStatus());
        verify(projectCostService).reverseCost(DocumentBizTypeConstants.FIN_INVOICE, INVOICE_ID);
    }

    @Test
    void voidFinInvoice_purchaseInSynced_throws() {
        ErpFinInvoiceDO synced = manualInvoice();
        synced.setSourceBizType(DocumentBizTypeConstants.PURCHASE_IN);
        synced.setSourceBizId(PURCHASE_IN_ID);
        when(invoiceMapper.selectByIdForUpdate(INVOICE_ID)).thenReturn(synced);

        assertThatThrownBy(() -> invoiceService.voidFinInvoice(INVOICE_ID))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", FIN_INVOICE_SYNCED_CANNOT_VOID.getCode());
        verify(invoiceMapper, never()).updateById(any(ErpFinInvoiceDO.class));
    }

    // ========== 采购入库同步 ==========

    @Test
    void syncPurchaseInInvoice_received_createsSupplierInvoice() {
        ErpPurchaseInDO purchaseIn = purchaseIn("RECEIVED", "11300", "1300");
        when(invoiceMapper.selectBySource(DocumentBizTypeConstants.PURCHASE_IN, PURCHASE_IN_ID))
                .thenReturn(null);
        when(noRedisDAO.generate(ErpNoRedisDAO.FIN_INVOICE_NO_PREFIX))
                .thenReturn("FP20261122000003");
        when(supplierMapper.selectById(5L)).thenReturn(
                ErpSupplierDO.builder().id(5L).name("某某材料商").build());

        invoiceService.syncPurchaseInInvoice(purchaseIn);

        ArgumentCaptor<ErpFinInvoiceDO> captor = ArgumentCaptor.forClass(ErpFinInvoiceDO.class);
        verify(invoiceMapper).insert(captor.capture());
        ErpFinInvoiceDO invoice = captor.getValue();
        assertThat(invoice.getDirection()).isEqualTo("SUPPLIER_IN");
        assertThat(invoice.getReceiverType()).isEqualTo("QUAL_COMPANY");
        assertThat(invoice.getIssuerName()).isEqualTo("某某材料商");
        assertThat(invoice.getInvoiceType()).isEqualTo("SPECIAL");
        assertThat(invoice.getInvoiceNo()).isEqualTo("123456");
        assertThat(invoice.getAmountTaxIncl()).isEqualByComparingTo("11300.000000");
        assertThat(invoice.getAmountTaxExcl()).isEqualByComparingTo("10000.000000");
        assertThat(invoice.getTaxAmount()).isEqualByComparingTo("1300.000000");
        assertThat(invoice.getSourceBizType()).isEqualTo(DocumentBizTypeConstants.PURCHASE_IN);
        assertThat(invoice.getSourceBizId()).isEqualTo(PURCHASE_IN_ID);
        assertThat(invoice.getStatus()).isEqualTo(FinInvoiceStatusEnum.ACTIVE.getStatus());
    }

    @Test
    void syncPurchaseInInvoice_unreceived_voidsExisting() {
        ErpPurchaseInDO purchaseIn = purchaseIn("UNRECEIVED", "11300", "1300");
        ErpFinInvoiceDO existing = manualInvoice();
        existing.setSourceBizType(DocumentBizTypeConstants.PURCHASE_IN);
        existing.setSourceBizId(PURCHASE_IN_ID);
        when(invoiceMapper.selectBySource(DocumentBizTypeConstants.PURCHASE_IN, PURCHASE_IN_ID))
                .thenReturn(existing);

        invoiceService.syncPurchaseInInvoice(purchaseIn);

        ArgumentCaptor<ErpFinInvoiceDO> captor = ArgumentCaptor.forClass(ErpFinInvoiceDO.class);
        verify(invoiceMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(FinInvoiceStatusEnum.VOID.getStatus());
    }

    // ========== 项目开票与税费汇总 ==========

    @Test
    void getProjectSummary_computesUnbilledTaxAndQualGap() {
        when(invoiceMapper.selectProjectInvoiceSums(any(), any()))
                .thenReturn(List.of(
                        invoiceSum("QUAL_TO_OWNER", "OWNER", "SPECIAL", "800000", "66055.05", "0"),
                        invoiceSum("SELF_TO_QUAL", "QUAL_COMPANY", "NORMAL", "200000", "0", "1000"),
                        invoiceSum("SUPPLIER_IN", "QUAL_COMPANY", "SPECIAL", "300000", "34513.27", "0"),
                        invoiceSum("SUPPLIER_IN", "SELF", "NORMAL", "50000", "0", "0")));
        when(invoiceMapper.selectApprovedOutputAmounts(any(), any()))
                .thenReturn(List.of(amountRow(PROJECT_ID, "1000000")));
        when(invoiceMapper.selectReceiptQualSums(any(), any()))
                .thenReturn(List.of(receiptRow("30000", "20000")));
        when(invoiceMapper.selectTaxCostAmounts(any(), any()))
                .thenReturn(List.of(amountRow(PROJECT_ID, "51000")));
        when(projectService.getProjectList(anyCollection())).thenReturn(List.of(
                ErpProjectDO.builder().id(PROJECT_ID).name("某某工程").build()));

        List<FinInvoiceProjectSummaryRespVO> result =
                invoiceService.getProjectSummary(new FinInvoiceProjectSummaryReqVO());

        assertThat(result).hasSize(1);
        FinInvoiceProjectSummaryRespVO vo = result.get(0);
        assertThat(vo.getProjectName()).isEqualTo("某某工程");
        assertThat(vo.getApprovedOutputAmount()).isEqualByComparingTo("1000000");
        assertThat(vo.getQualToOwnerAmount()).isEqualByComparingTo("800000");
        assertThat(vo.getUnbilledOwnerAmount()).isEqualByComparingTo("200000");
        assertThat(vo.getQualToOwnerTaxAmount()).isEqualByComparingTo("66055.05");
        assertThat(vo.getSelfToQualAmount()).isEqualByComparingTo("200000");
        assertThat(vo.getSupplierToQualAmount()).isEqualByComparingTo("300000");
        assertThat(vo.getSupplierToSelfAmount()).isEqualByComparingTo("50000");
        assertThat(vo.getSupplierSpecialTaxAmount()).isEqualByComparingTo("34513.27");
        // 缺票只认抬头为资质公司的供应商票：800000 - 200000 - 300000 = 300000
        assertThat(vo.getQualInvoiceGapAmount()).isEqualByComparingTo("300000");
        assertThat(vo.getSelfTaxPaidAmount()).isEqualByComparingTo("1000");
        assertThat(vo.getQualTaxDeductAmount()).isEqualByComparingTo("30000");
        assertThat(vo.getQualMgmtFeeAmount()).isEqualByComparingTo("20000");
        assertThat(vo.getTotalTaxCostAmount()).isEqualByComparingTo("51000");
        assertThat(vo.getOtherTaxCostAmount()).isEqualByComparingTo("20000");
    }

    // ========== 构造辅助 ==========

    private static FinInvoiceSaveReqVO saveReq(String direction, String incl, String percent) {
        FinInvoiceSaveReqVO reqVO = new FinInvoiceSaveReqVO();
        reqVO.setProjectId(PROJECT_ID);
        reqVO.setDirection(direction);
        reqVO.setInvoiceType("SPECIAL");
        reqVO.setInvoiceDate(INVOICE_DATE);
        reqVO.setAmountTaxIncl(new BigDecimal(incl));
        reqVO.setTaxPercent(new BigDecimal(percent));
        return reqVO;
    }

    private static ErpFinInvoiceDO manualInvoice() {
        return ErpFinInvoiceDO.builder()
                .id(INVOICE_ID)
                .no("FP20261122000001")
                .projectId(PROJECT_ID)
                .direction("SELF_TO_QUAL")
                .receiverType("QUAL_COMPANY")
                .invoiceType("NORMAL")
                .invoiceDate(INVOICE_DATE)
                .periodYm("2026-11")
                .amountTaxIncl(new BigDecimal("100000"))
                .amountTaxExcl(new BigDecimal("99009.900990"))
                .taxAmount(new BigDecimal("990.099010"))
                .selfTaxPaid(new BigDecimal("1000"))
                .includeInCost(true)
                .status(FinInvoiceStatusEnum.ACTIVE.getStatus())
                .build();
    }

    private static ErpPurchaseInDO purchaseIn(String invoiceStatus, String totalPrice, String taxPrice) {
        return ErpPurchaseInDO.builder()
                .id(PURCHASE_IN_ID)
                .no("CGRK20261122000001")
                .status(20)
                .projectId(PROJECT_ID)
                .supplierId(5L)
                .invoiceType("SPECIAL")
                .invoiceStatus(invoiceStatus)
                .invoiceNo("123456")
                .invoiceDate(INVOICE_DATE)
                .totalPrice(new BigDecimal(totalPrice))
                .totalTaxPrice(new BigDecimal(taxPrice))
                .build();
    }

    private static ErpProjectCostDO cost(int version, String amount) {
        return ErpProjectCostDO.builder()
                .id((long) (100 + version))
                .postingVersion(version)
                .amount(new BigDecimal(amount))
                .build();
    }

    private static ErpFinInvoiceMapper.InvoiceSumRow invoiceSum(String direction, String receiver,
                                                               String invoiceType, String amount,
                                                               String taxAmount, String selfTax) {
        ErpFinInvoiceMapper.InvoiceSumRow row = new ErpFinInvoiceMapper.InvoiceSumRow();
        row.setProjectId(PROJECT_ID);
        row.setDirection(direction);
        row.setReceiverType(receiver);
        row.setInvoiceType(invoiceType);
        row.setAmount(new BigDecimal(amount));
        row.setTaxAmount(new BigDecimal(taxAmount));
        row.setSelfTaxPaidInCost(new BigDecimal(selfTax));
        return row;
    }

    private static ErpFinInvoiceMapper.ProjectAmountRow amountRow(Long projectId, String amount) {
        ErpFinInvoiceMapper.ProjectAmountRow row = new ErpFinInvoiceMapper.ProjectAmountRow();
        row.setProjectId(projectId);
        row.setAmount(new BigDecimal(amount));
        return row;
    }

    private static ErpFinInvoiceMapper.ReceiptQualSumRow receiptRow(String taxDeduct, String mgmtFee) {
        ErpFinInvoiceMapper.ReceiptQualSumRow row = new ErpFinInvoiceMapper.ReceiptQualSumRow();
        row.setProjectId(PROJECT_ID);
        row.setQualTaxDeductAmount(new BigDecimal(taxDeduct));
        row.setQualMgmtFeeAmount(new BigDecimal(mgmtFee));
        return row;
    }

}

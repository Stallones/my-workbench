package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodeSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpFinCostCodeMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpProjectCostMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpCostCodeServiceImpl} 的单元测试：科目编码由后端生成且更新时不改号
 */
@ExtendWith(MockitoExtension.class)
class ErpCostCodeServiceImplTest {

    private static final Long COST_CODE_ID = 5L;

    @Mock
    private ErpFinCostCodeMapper costCodeMapper;
    @Mock
    private ErpProjectCostMapper projectCostMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpCostCodeServiceImpl costCodeService;

    @Test
    void createCostCode_generatesCodeAndIgnoresRequestCode() {
        when(noRedisDAO.generate(ErpNoRedisDAO.COST_CODE_NO_PREFIX))
                .thenReturn("CB20261118000001");
        CostCodeSaveReqVO createReqVO = new CostCodeSaveReqVO();
        createReqVO.setCode("HANDMADE001");
        createReqVO.setName("人工费");
        createReqVO.setCostType(CostTypeEnum.LABOR.getCostType());

        costCodeService.createCostCode(createReqVO);

        ArgumentCaptor<ErpFinCostCodeDO> captor =
                ArgumentCaptor.forClass(ErpFinCostCodeDO.class);
        verify(costCodeMapper).insert(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("CB20261118000001");
    }

    @Test
    void updateCostCode_ignoresRequestCode() {
        when(costCodeMapper.selectById(COST_CODE_ID)).thenReturn(ErpFinCostCodeDO.builder()
                .id(COST_CODE_ID)
                .code("CB20261118000001")
                .name("人工费")
                .parentId(0L)
                .costType(CostTypeEnum.LABOR.getCostType())
                .status(0)
                .build());
        CostCodeSaveReqVO updateReqVO = new CostCodeSaveReqVO();
        updateReqVO.setId(COST_CODE_ID);
        updateReqVO.setCode("HANDMADE002");
        updateReqVO.setName("人工费");
        updateReqVO.setCostType(CostTypeEnum.LABOR.getCostType());

        costCodeService.updateCostCode(updateReqVO);

        ArgumentCaptor<ErpFinCostCodeDO> captor =
                ArgumentCaptor.forClass(ErpFinCostCodeDO.class);
        verify(costCodeMapper).updateById(captor.capture());
        assertThat(captor.getValue().getCode()).isNull();
    }

}

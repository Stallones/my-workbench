package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkTypeMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.WorkTypeStatusEnum;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.WORK_TYPE_DAILY_WAGE_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ErpWorkTypeServiceImpl} 的单元测试：编码生成、默认日工价保存与校验
 */
@ExtendWith(MockitoExtension.class)
class ErpWorkTypeServiceImplTest {

    private static final Long WORK_TYPE_ID = 4L;

    @Mock
    private ErpWorkTypeMapper workTypeMapper;
    @Mock
    private ErpNoRedisDAO noRedisDAO;

    @InjectMocks
    private ErpWorkTypeServiceImpl workTypeService;

    @Test
    void createWorkType_generatesCodeAndIgnoresRequestCode() {
        when(noRedisDAO.generate(ErpNoRedisDAO.WORK_TYPE_NO_PREFIX))
                .thenReturn("GZL20261118000001");
        WorkTypeSaveReqVO createReqVO = new WorkTypeSaveReqVO();
        createReqVO.setCode("HANDMADE001");
        createReqVO.setName("木工");

        workTypeService.createWorkType(createReqVO);

        ArgumentCaptor<ErpWorkTypeDO> captor =
                ArgumentCaptor.forClass(ErpWorkTypeDO.class);
        verify(workTypeMapper).insert(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("GZL20261118000001");
        // 未配置默认日工价时落 0
        assertThat(captor.getValue().getDefaultDailyWage()).isEqualByComparingTo("0");
    }

    @Test
    void createWorkType_persistsDefaultDailyWage() {
        when(noRedisDAO.generate(ErpNoRedisDAO.WORK_TYPE_NO_PREFIX))
                .thenReturn("GZL20261118000001");
        WorkTypeSaveReqVO createReqVO = new WorkTypeSaveReqVO();
        createReqVO.setName("木工");
        createReqVO.setDefaultDailyWage(new BigDecimal("350"));

        workTypeService.createWorkType(createReqVO);

        ArgumentCaptor<ErpWorkTypeDO> captor =
                ArgumentCaptor.forClass(ErpWorkTypeDO.class);
        verify(workTypeMapper).insert(captor.capture());
        assertThat(captor.getValue().getDefaultDailyWage()).isEqualByComparingTo("350.000000");
    }

    @Test
    void createWorkType_negativeDailyWage_throws() {
        WorkTypeSaveReqVO createReqVO = new WorkTypeSaveReqVO();
        createReqVO.setName("木工");
        createReqVO.setDefaultDailyWage(new BigDecimal("-1"));

        assertThatThrownBy(() -> workTypeService.createWorkType(createReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_TYPE_DAILY_WAGE_INVALID.getCode());
    }

    @Test
    void updateWorkType_ignoresRequestCode() {
        when(workTypeMapper.selectById(WORK_TYPE_ID)).thenReturn(ErpWorkTypeDO.builder()
                .id(WORK_TYPE_ID)
                .code("GZL20261118000001")
                .name("木工")
                .status(WorkTypeStatusEnum.NORMAL.getStatus())
                .build());
        WorkTypeSaveReqVO updateReqVO = new WorkTypeSaveReqVO();
        updateReqVO.setId(WORK_TYPE_ID);
        updateReqVO.setCode("HANDMADE002");
        updateReqVO.setName("木工");
        updateReqVO.setStatus(WorkTypeStatusEnum.NORMAL.getStatus());

        workTypeService.updateWorkType(updateReqVO);

        ArgumentCaptor<ErpWorkTypeDO> captor =
                ArgumentCaptor.forClass(ErpWorkTypeDO.class);
        verify(workTypeMapper).updateById(captor.capture());
        assertThat(captor.getValue().getCode()).isNull();
    }

    @Test
    void updateWorkType_negativeDailyWage_throws() {
        when(workTypeMapper.selectById(WORK_TYPE_ID)).thenReturn(ErpWorkTypeDO.builder()
                .id(WORK_TYPE_ID)
                .code("GZL20261118000001")
                .name("木工")
                .status(WorkTypeStatusEnum.NORMAL.getStatus())
                .build());
        WorkTypeSaveReqVO updateReqVO = new WorkTypeSaveReqVO();
        updateReqVO.setId(WORK_TYPE_ID);
        updateReqVO.setName("木工");
        updateReqVO.setDefaultDailyWage(new BigDecimal("-0.01"));

        assertThatThrownBy(() -> workTypeService.updateWorkType(updateReqVO))
                .isInstanceOf(ServiceException.class)
                .hasFieldOrPropertyWithValue("code", WORK_TYPE_DAILY_WAGE_INVALID.getCode());
    }

}

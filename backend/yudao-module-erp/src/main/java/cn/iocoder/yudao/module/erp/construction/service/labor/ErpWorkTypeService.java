package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worktype.WorkTypeSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * erp 工种 Service 接口
 */
public interface ErpWorkTypeService {

    /**
     * 创建工种
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createWorkType(@Valid WorkTypeSaveReqVO createReqVO);

    /**
     * 更新工种
     *
     * @param updateReqVO 更新信息
     */
    void updateWorkType(@Valid WorkTypeSaveReqVO updateReqVO);

    /**
     * 删除工种
     *
     * @param id 编号
     */
    void deleteWorkType(Long id);

    /**
     * 校验工种存在
     *
     * @param id 编号
     * @return 工种
     */
    ErpWorkTypeDO validateWorkTypeExists(Long id);

    /**
     * 获得工种
     *
     * @param id 编号
     * @return 工种
     */
    WorkTypeRespVO getWorkTypeVO(Long id);

    /**
     * 获得工种分页
     *
     * @param pageReqVO 分页查询
     * @return 工种分页
     */
    PageResult<WorkTypeRespVO> getWorkTypePage(WorkTypePageReqVO pageReqVO);

    /**
     * 获得工种精简列表
     *
     * @param status 状态，可为空
     * @return 工种列表
     */
    List<ErpWorkTypeDO> getWorkTypeSimpleList(Integer status);

    /**
     * 获得工种列表
     *
     * @param ids 编号数组
     * @return 工种列表
     */
    List<ErpWorkTypeDO> getWorkTypeList(Collection<Long> ids);

}

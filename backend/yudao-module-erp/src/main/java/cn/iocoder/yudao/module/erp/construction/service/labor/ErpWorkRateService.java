package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateListReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRatePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.workrate.WorkRateSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkRateDO;
import jakarta.validation.Valid;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 工价 Service 接口
 */
public interface ErpWorkRateService {

    /**
     * 创建工价
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createWorkRate(@Valid WorkRateSaveReqVO createReqVO);

    /**
     * 更新工价
     *
     * @param updateReqVO 更新信息
     */
    void updateWorkRate(@Valid WorkRateSaveReqVO updateReqVO);

    /**
     * 删除工价
     *
     * @param id 编号
     */
    void deleteWorkRate(Long id);

    /**
     * 校验工价存在
     *
     * @param id 编号
     * @return 工价
     */
    ErpWorkRateDO validateWorkRateExists(Long id);

    /**
     * 获得工价
     *
     * @param id 编号
     * @return 工价
     */
    WorkRateRespVO getWorkRateVO(Long id);

    /**
     * 获得工价分页
     *
     * @param pageReqVO 分页查询
     * @return 工价分页
     */
    PageResult<WorkRateRespVO> getWorkRatePage(WorkRatePageReqVO pageReqVO);

    /**
     * 获得工价列表
     *
     * @param reqVO 查询条件
     * @return 工价列表
     */
    List<WorkRateRespVO> getWorkRateList(WorkRateListReqVO reqVO);

    /**
     * 解析工价
     *
     * 优先级 WORKER > TEAM > WORK_TYPE > PROJECT；同优先级取生效日期最新、版本最大的一条。
     * 找不到有效工价时抛出 {@link cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants#WORK_RATE_NOT_FOUND}，
     * 调用方（记工保存）必须报错，禁止默认为 0。
     *
     * @param workerId   工人编号，可为空
     * @param teamId     班组编号，可为空
     * @param workTypeId 工种编号，可为空
     * @param projectId  项目编号，可为空
     * @param workDate   工作日期
     * @return 命中的工价
     */
    ErpWorkRateDO resolveRate(Long workerId, Long teamId, Long workTypeId, Long projectId,
                                    LocalDate workDate);

}

package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worker.WorkerSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import jakarta.validation.Valid;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * erp 工人 Service 接口
 */
public interface ErpWorkerService {

    /**
     * 创建工人
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createWorker(@Valid WorkerSaveReqVO createReqVO);

    /**
     * 更新工人
     *
     * @param updateReqVO 更新信息
     */
    void updateWorker(@Valid WorkerSaveReqVO updateReqVO);

    /**
     * 删除工人
     *
     * @param id 编号
     */
    void deleteWorker(Long id);

    /**
     * 校验工人存在
     *
     * @param id 编号
     * @return 工人
     */
    ErpWorkerDO validateWorkerExists(Long id);

    /**
     * 获得工人
     *
     * @param id 编号
     * @return 工人
     */
    WorkerRespVO getWorkerVO(Long id);

    /**
     * 获得工人分页
     *
     * @param pageReqVO 分页查询
     * @return 工人分页
     */
    PageResult<WorkerRespVO> getWorkerPage(WorkerPageReqVO pageReqVO);

    /**
     * 获得工人精简列表
     *
     * @param status 状态，可为空
     * @return 工人精简列表
     */
    List<WorkerSimpleRespVO> getWorkerSimpleList(Integer status);

    /**
     * 获得工人列表
     *
     * @param ids 编号数组
     * @return 工人列表
     */
    List<ErpWorkerDO> getWorkerList(Collection<Long> ids);

    /**
     * 获得指定日期可签到的在职工人列表
     *
     * 条件：状态在职，且入场/退场日期覆盖签到日期。
     *
     * @param workDate 签到日期
     * @return 在职工人列表
     */
    List<ErpWorkerDO> getCheckInWorkerList(LocalDate workDate);

    /**
     * 获得在职的固定月薪人员列表
     *
     * @return 在职固定月薪工人列表
     */
    List<ErpWorkerDO> getActiveMonthlyWorkerList();

}

package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import jakarta.validation.Valid;

import java.time.LocalDate;
import java.util.List;

/**
 * erp 记工 Service 接口
 */
public interface ErpWorkLogService {

    /**
     * 创建记工草稿
     *
     * @param createReqVO 创建信息
     * @return 记工单编号
     */
    Long createWorkLog(@Valid WorkLogSaveReqVO createReqVO);

    /**
     * 修改记工草稿（整体替换明细）
     *
     * @param updateReqVO 修改信息
     */
    void updateWorkLog(@Valid WorkLogSaveReqVO updateReqVO);

    /**
     * 删除记工草稿
     *
     * @param id 记工单编号
     */
    void deleteWorkLog(Long id);

    /**
     * 校验记工单存在
     *
     * @param id 记工单编号
     * @return 记工单
     */
    ErpWorkLogDO validateWorkLogExists(Long id);

    /**
     * 获得记工单（含明细）
     *
     * @param id 记工单编号
     * @return 记工单
     */
    WorkLogRespVO getWorkLog(Long id);

    /**
     * 按项目 + 日期查询当前有效记工单（含明细，不存在时返回 null）
     *
     * @param projectId 项目编号
     * @param workDate  记工日期
     * @return 记工单详情或 null
     */
    WorkLogRespVO getWorkLogByDate(Long projectId, LocalDate workDate);

    /**
     * 每日签到保存并锁定：新建或更新草稿记工单，状态直接置为待确认
     *
     * @param reqVO 记工单与明细
     * @return 记工单编号
     */
    Long saveAndLockWorkLog(@Valid WorkLogSaveReqVO reqVO);

    /**
     * 退回记工单：待确认 -> 草稿，退回后可在每日签到解锁修改
     *
     * @param id 记工单编号
     */
    void returnWorkLog(Long id);

    /**
     * 获得记工单分页
     *
     * @param pageReqVO 分页查询
     * @return 记工单分页
     */
    PageResult<WorkLogRespVO> getWorkLogPage(WorkLogPageReqVO pageReqVO);

    /**
     * 确认记工单：草稿 -> 已确认
     *
     * @param id 记工单编号
     */
    void confirmWorkLog(Long id);

    /**
     * 作废记工单：已确认 -> 已作废
     *
     * @param id 记工单编号
     */
    void voidWorkLog(Long id);

    /**
     * 获得每日签到候选工人列表
     *
     * @param projectId 项目编号
     * @param workDate  签到日期
     * @return 候选工人列表（已签到标记 + 当日记录）
     */
    List<WorkLogCheckInCandidateRespVO> getCheckInCandidates(Long projectId, LocalDate workDate);

    /**
     * 每日签到：找到或创建项目 + 日期草稿单，为勾选工人生成记工明细
     *
     * @param reqVO 签到信息
     * @return 签到结果
     */
    WorkLogCheckInRespVO checkIn(@Valid WorkLogCheckInReqVO reqVO);

    /**
     * 获得工人记工明细分页
     *
     * @param pageReqVO 分页查询
     * @return 明细分页
     */
    PageResult<WorkLogItemRespVO> getWorkLogItemPage(@Valid WorkLogItemPageReqVO pageReqVO);

    /**
     * 记录内改价：仅草稿单且未进工资单的明细可改，改后重算金额与单头合计
     *
     * @param updateReqVO 改价信息
     */
    void updateWorkLogItem(@Valid WorkLogItemUpdateReqVO updateReqVO);

    /**
     * 新增记工附件（仅草稿/待确认状态允许调整）
     *
     * @param createReqVO 附件信息
     * @return 附件编号
     */
    Long createWorkLogAttachment(@Valid WorkLogAttachmentSaveReqVO createReqVO);

    /**
     * 删除记工附件（仅草稿/待确认状态允许删除）
     *
     * @param id 附件编号
     */
    void deleteWorkLogAttachment(Long id);

    /**
     * 获得记工附件列表
     *
     * @param workLogId 记工单编号
     * @return 附件列表
     */
    List<WorkLogAttachmentRespVO> getWorkLogAttachmentList(Long workLogId);

}

package cn.iocoder.yudao.module.erp.construction.service.labor;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogAttachmentRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogAttachmentSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInCandidateRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogCheckInRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogItemUpdateReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.labor.vo.worklog.WorkLogSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinAttachmentDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkLogItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkTypeDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.service.finance.DocumentAttachmentCreateReq;
import cn.iocoder.yudao.module.erp.construction.service.finance.ErpDocumentAttachmentService;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.labor.ErpWorkLogMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.AttendanceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.WorkLogStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.WorkerStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 记工 Service 实现类
 *
 * 日工价制：小时单价 = 日工价 / 9（6 位小数 HALF_UP）；
 * 正常工资 = 日工价 × 正常工时 ÷ 9；加班费 = 日工价 × 加班时间 × 倍率 ÷ 9；
 * 合计 = 正常工资 + 加班费；请假全 0。
 * 工价来源：请求值 ?? 工人默认日工价 ?? 工种默认日工价，仍为空则报错。
 * 工价版本（WorkRate）保留历史数据，记工不再解析、不再写 rateId。
 */
@Service
@Validated
public class ErpWorkLogServiceImpl implements ErpWorkLogService {

    private static final int AMOUNT_SCALE = 6;
    private static final int HOURS_SCALE = 2;
    /**
     * 标准日出勤小时数：日工价 / 9 = 小时单价
     */
    private static final BigDecimal STANDARD_DAILY_HOURS = new BigDecimal("9");
    private static final BigDecimal ZERO_AMOUNT = BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);

    @Resource
    private ErpWorkLogMapper workLogMapper;
    @Resource
    private ErpWorkLogItemMapper workLogItemMapper;
    @Resource
    private ErpDocumentAttachmentService documentAttachmentService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpWorkTypeService workTypeService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    private ErpPayrollService payrollService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWorkLog(WorkLogSaveReqVO createReqVO) {
        // 1. 校验项目、同项目 × 日期（team 为空）唯一
        projectService.validateProjectExists(createReqVO.getProjectId());
        validateWorkLogUnique(null, createReqVO.getProjectId(), createReqVO.getWorkDate());
        // 2. 构建明细：默认工时、日工价回退、计算金额
        List<ErpWorkLogItemDO> items = buildWorkLogItems(createReqVO.getItems(), createReqVO.getWorkDate());
        // 3. 插入单头与明细；记工不再使用班组
        ErpWorkLogDO workLog = BeanUtils.toBean(createReqVO, ErpWorkLogDO.class);
        workLog.setTeamId(null);
        workLog.setNo(noRedisDAO.generate(ErpNoRedisDAO.WORK_LOG_NO_PREFIX));
        workLog.setStatus(WorkLogStatusEnum.DRAFT.getStatus());
        workLog.setTotalAmount(sumAmount(items));
        if (workLog.getRecorderUserId() == null) {
            workLog.setRecorderUserId(SecurityFrameworkUtils.getLoginUserId());
        }
        workLogMapper.insert(workLog);
        saveWorkLogItems(workLog.getId(), items);
        syncWorkLogAttachments(workLog.getId(), createReqVO.getAttachments(), false);
        return workLog.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWorkLog(WorkLogSaveReqVO updateReqVO) {
        // 1. 校验存在且为草稿
        ErpWorkLogDO oldWorkLog = validateWorkLogExists(updateReqVO.getId());
        if (!Objects.equals(oldWorkLog.getStatus(), WorkLogStatusEnum.DRAFT.getStatus())) {
            throw exception(WORK_LOG_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 2. 校验项目、唯一
        projectService.validateProjectExists(updateReqVO.getProjectId());
        validateWorkLogUnique(updateReqVO.getId(), updateReqVO.getProjectId(), updateReqVO.getWorkDate());
        // 3. 整体替换明细并重新计算金额
        List<ErpWorkLogItemDO> items = buildWorkLogItems(updateReqVO.getItems(), updateReqVO.getWorkDate());
        ErpWorkLogDO updateObj = new ErpWorkLogDO();
        updateObj.setId(updateReqVO.getId());
        updateObj.setProjectId(updateReqVO.getProjectId());
        updateObj.setWorkDate(updateReqVO.getWorkDate());
        updateObj.setWeather(updateReqVO.getWeather());
        updateObj.setRemark(updateReqVO.getRemark());
        updateObj.setTotalAmount(sumAmount(items));
        if (updateReqVO.getRecorderUserId() != null) {
            updateObj.setRecorderUserId(updateReqVO.getRecorderUserId());
        }
        // 4. 先按状态条件更新单头，抢占草稿；同时强制 team_id = null
        int updated = workLogMapper.update(updateObj, new LambdaUpdateWrapper<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getId, updateReqVO.getId())
                .eq(ErpWorkLogDO::getStatus, WorkLogStatusEnum.DRAFT.getStatus())
                .set(updateObj.getTeamId() == null, ErpWorkLogDO::getTeamId, null));
        if (updated == 0) {
            throw exception(WORK_LOG_UPDATE_FAIL_NOT_DRAFT, updateReqVO.getId());
        }
        // 5. 整体替换明细；显式传入 attachments 时整体替换附件，null 保持原附件不动
        workLogItemMapper.deleteByLogId(updateReqVO.getId());
        saveWorkLogItems(updateReqVO.getId(), items);
        syncWorkLogAttachments(updateReqVO.getId(), updateReqVO.getAttachments(), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteWorkLog(Long id) {
        // 1. 行锁校验存在且为草稿，避免并发确认后仍删除明细
        ErpWorkLogDO workLog = validateWorkLogExistsForUpdate(id);
        if (!Objects.equals(workLog.getStatus(), WorkLogStatusEnum.DRAFT.getStatus())) {
            throw exception(WORK_LOG_DELETE_FAIL_NOT_DRAFT, id);
        }
        // 2. 先逻辑删除明细与附件（满足 V74 复合外键 fk_wlog_item_hdr_live），再带状态条件删除单头；并发下 deleted == 0 触发事务回滚
        workLogItemMapper.deleteByLogId(id);
        documentAttachmentService.deleteByBiz(DocumentBizTypeConstants.WORK_LOG, id);
        int deleted = workLogMapper.delete(new LambdaQueryWrapper<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getId, id)
                .eq(ErpWorkLogDO::getStatus, WorkLogStatusEnum.DRAFT.getStatus()));
        if (deleted == 0) {
            throw exception(WORK_LOG_DELETE_FAIL_NOT_DRAFT, id);
        }
    }

    @Override
    public ErpWorkLogDO validateWorkLogExists(Long id) {
        ErpWorkLogDO workLog = workLogMapper.selectById(id);
        if (workLog == null) {
            throw exception(WORK_LOG_NOT_EXISTS);
        }
        return workLog;
    }

    private ErpWorkLogDO validateWorkLogExistsForUpdate(Long id) {
        ErpWorkLogDO workLog = workLogMapper.selectByIdForUpdate(id);
        if (workLog == null) {
            throw exception(WORK_LOG_NOT_EXISTS);
        }
        return workLog;
    }

    private void validateWorkLogUnique(Long id, Long projectId, LocalDate workDate) {
        ErpWorkLogDO workLog = workLogMapper.selectByUnique(projectId, workDate);
        if (workLog != null && !workLog.getId().equals(id)) {
            throw exception(WORK_LOG_EXISTS, projectId, workDate);
        }
    }

    @Override
    public WorkLogRespVO getWorkLog(Long id) {
        ErpWorkLogDO workLog = validateWorkLogExists(id);
        WorkLogRespVO respVO = buildWorkLogRespVOList(Collections.singletonList(workLog)).get(0);
        List<WorkLogItemRespVO> itemVOList = buildWorkLogItemRespVOList(
                workLogItemMapper.selectListByLogId(id));
        for (WorkLogItemRespVO itemVO : itemVOList) {
            itemVO.setLogNo(workLog.getNo());
            itemVO.setLogStatus(workLog.getStatus());
            itemVO.setProjectName(respVO.getProjectName());
        }
        respVO.setItems(itemVOList);
        respVO.setAttachments(BeanUtils.toBean(
                documentAttachmentService.listByBiz(DocumentBizTypeConstants.WORK_LOG, id),
                WorkLogAttachmentRespVO.class));
        return respVO;
    }

    @Override
    public WorkLogRespVO getWorkLogByDate(Long projectId, LocalDate workDate) {
        projectService.validateProjectExists(projectId);
        ErpWorkLogDO workLog = workLogMapper.selectByUnique(projectId, workDate);
        if (workLog == null) {
            return null;
        }
        return getWorkLog(workLog.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long saveAndLockWorkLog(WorkLogSaveReqVO reqVO) {
        // 1. 校验项目与明细（非空、工人不重复、工价与工时合法）
        projectService.validateProjectExists(reqVO.getProjectId());
        List<ErpWorkLogItemDO> items = buildWorkLogItems(reqVO.getItems(), reqVO.getWorkDate());
        BigDecimal totalAmount = sumAmount(items);
        // 2. 查询同项目 × 日期有效记工单；不存在则新建待确认单，存在草稿（如被退回）则更新并重新锁定
        ErpWorkLogDO existing = workLogMapper.selectByUnique(reqVO.getProjectId(), reqVO.getWorkDate());
        if (existing == null) {
            ErpWorkLogDO workLog = BeanUtils.toBean(reqVO, ErpWorkLogDO.class);
            workLog.setId(null);
            workLog.setTeamId(null);
            workLog.setNo(noRedisDAO.generate(ErpNoRedisDAO.WORK_LOG_NO_PREFIX));
            workLog.setStatus(WorkLogStatusEnum.SUBMITTED.getStatus());
            workLog.setTotalAmount(totalAmount);
            if (workLog.getRecorderUserId() == null) {
                workLog.setRecorderUserId(SecurityFrameworkUtils.getLoginUserId());
            }
            workLogMapper.insert(workLog);
            saveWorkLogItems(workLog.getId(), items);
            syncWorkLogAttachments(workLog.getId(), reqVO.getAttachments(), false);
            documentEventService.record(DocumentBizTypeConstants.WORK_LOG, workLog.getId(), "SUBMIT",
                    WorkLogStatusEnum.DRAFT.getStatus(), WorkLogStatusEnum.SUBMITTED.getStatus(),
                    null, null, null);
            return workLog.getId();
        }
        // 3. 加锁校验必须处于草稿状态，已提交锁定或已确认不允许重复提交
        ErpWorkLogDO locked = validateWorkLogExistsForUpdate(existing.getId());
        if (!Objects.equals(locked.getStatus(), WorkLogStatusEnum.DRAFT.getStatus())) {
            throw exception(WORK_LOG_UPDATE_FAIL_NOT_DRAFT, locked.getId());
        }
        LambdaUpdateWrapper<ErpWorkLogDO> updateWrapper = new LambdaUpdateWrapper<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getId, locked.getId())
                .eq(ErpWorkLogDO::getStatus, WorkLogStatusEnum.DRAFT.getStatus())
                .set(ErpWorkLogDO::getTeamId, null)
                .set(ErpWorkLogDO::getWeather, reqVO.getWeather())
                .set(ErpWorkLogDO::getRemark, reqVO.getRemark())
                .set(ErpWorkLogDO::getTotalAmount, totalAmount)
                .set(ErpWorkLogDO::getStatus, WorkLogStatusEnum.SUBMITTED.getStatus());
        if (reqVO.getRecorderUserId() != null) {
            updateWrapper.set(ErpWorkLogDO::getRecorderUserId, reqVO.getRecorderUserId());
        }
        int updated = workLogMapper.update(null, updateWrapper);
        if (updated == 0) {
            throw exception(WORK_LOG_UPDATE_FAIL_NOT_DRAFT, locked.getId());
        }
        workLogItemMapper.deleteByLogId(locked.getId());
        saveWorkLogItems(locked.getId(), items);
        syncWorkLogAttachments(locked.getId(), reqVO.getAttachments(), true);
        documentEventService.record(DocumentBizTypeConstants.WORK_LOG, locked.getId(), "SUBMIT",
                WorkLogStatusEnum.DRAFT.getStatus(), WorkLogStatusEnum.SUBMITTED.getStatus(),
                null, null, null);
        return locked.getId();
    }

    @Override
    public PageResult<WorkLogRespVO> getWorkLogPage(WorkLogPageReqVO pageReqVO) {
        PageResult<ErpWorkLogDO> pageResult = workLogMapper.selectPage(pageReqVO);
        return new PageResult<>(buildWorkLogRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmWorkLog(Long id) {
        // 1. 加锁校验存在且为草稿或待确认，避免与编辑/作废/退回并发
        ErpWorkLogDO workLog = validateWorkLogExistsForUpdate(id);
        Integer fromStatus = workLog.getStatus();
        if (!Objects.equals(fromStatus, WorkLogStatusEnum.DRAFT.getStatus())
                && !Objects.equals(fromStatus, WorkLogStatusEnum.SUBMITTED.getStatus())) {
            throw exception(WORK_LOG_CONFIRM_FAIL_STATUS, id);
        }
        if (workLog.getProjectId() == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        // 2. 汇总明细金额；带状态条件更新，受影响行数为 0 说明已被并发修改
        List<ErpWorkLogItemDO> items = workLogItemMapper.selectListByLogId(id);
        BigDecimal totalAmount = sumAmount(items);
        int updated = workLogMapper.update(null, new LambdaUpdateWrapper<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getId, id)
                .eq(ErpWorkLogDO::getStatus, fromStatus)
                .set(ErpWorkLogDO::getStatus, WorkLogStatusEnum.CONFIRMED.getStatus())
                .set(ErpWorkLogDO::getTotalAmount, totalAmount)
                .set(ErpWorkLogDO::getConfirmUserId, SecurityFrameworkUtils.getLoginUserId())
                .set(ErpWorkLogDO::getConfirmTime, LocalDateTime.now()));
        if (updated == 0) {
            throw exception(WORK_LOG_CONFIRM_FAIL_STATUS, id);
        }
        // 3. 确认即自动并入「月份 × 项目」草稿工资单（1A）
        payrollService.mergeConfirmedWorkLog(workLog, items);
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.WORK_LOG, id, "CONFIRM",
                fromStatus, WorkLogStatusEnum.CONFIRMED.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void returnWorkLog(Long id) {
        // 1. 加锁校验存在：待确认（5）或已确认（10）均可退回草稿继续改
        ErpWorkLogDO workLog = validateWorkLogExistsForUpdate(id);
        Integer fromStatus = workLog.getStatus();
        boolean fromSubmitted = Objects.equals(fromStatus, WorkLogStatusEnum.SUBMITTED.getStatus());
        boolean fromConfirmed = Objects.equals(fromStatus, WorkLogStatusEnum.CONFIRMED.getStatus());
        if (!fromSubmitted && !fromConfirmed) {
            throw exception(WORK_LOG_RETURN_FAIL_STATUS, id);
        }
        // 2. 已确认退回需先从工资单退出（草稿直扣；已确认未付款退回草稿并反冲；已付款则拒绝）
        if (fromConfirmed) {
            List<ErpWorkLogItemDO> items = workLogItemMapper.selectListByLogId(id);
            payrollService.withdrawConfirmedWorkLog(workLog, items);
        }
        // 3. 带状态条件回退为草稿，解锁每日签到继续修改
        int updated = workLogMapper.update(null, new LambdaUpdateWrapper<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getId, id)
                .eq(ErpWorkLogDO::getStatus, fromStatus)
                .set(ErpWorkLogDO::getStatus, WorkLogStatusEnum.DRAFT.getStatus())
                .set(fromConfirmed, ErpWorkLogDO::getConfirmUserId, null)
                .set(fromConfirmed, ErpWorkLogDO::getConfirmTime, null));
        if (updated == 0) {
            throw exception(WORK_LOG_RETURN_FAIL_STATUS, id);
        }
        // 4. 记录退回事件
        documentEventService.record(DocumentBizTypeConstants.WORK_LOG, id, "RETURN",
                fromStatus, WorkLogStatusEnum.DRAFT.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidWorkLog(Long id) {
        // 1. 加锁校验存在且为已确认，避免与工资生成并发
        ErpWorkLogDO workLog = validateWorkLogExistsForUpdate(id);
        if (!Objects.equals(workLog.getStatus(), WorkLogStatusEnum.CONFIRMED.getStatus())) {
            throw exception(WORK_LOG_VOID_FAIL_STATUS, id);
        }
        // 2. 从工资单退出：草稿直接扣减；已确认未付款退回草稿并反冲；已付款则拒绝
        List<ErpWorkLogItemDO> items = workLogItemMapper.selectListByLogId(id);
        payrollService.withdrawConfirmedWorkLog(workLog, items);
        // 3. 带状态条件更新
        int updated = workLogMapper.update(null, new LambdaUpdateWrapper<ErpWorkLogDO>()
                .eq(ErpWorkLogDO::getId, id)
                .eq(ErpWorkLogDO::getStatus, WorkLogStatusEnum.CONFIRMED.getStatus())
                .set(ErpWorkLogDO::getStatus, WorkLogStatusEnum.VOIDED.getStatus()));
        if (updated == 0) {
            throw exception(WORK_LOG_VOID_FAIL_STATUS, id);
        }
        // 4. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.WORK_LOG, id, "VOID",
                WorkLogStatusEnum.CONFIRMED.getStatus(), WorkLogStatusEnum.VOIDED.getStatus(),
                null, null, null);
    }

    // ========== 每日签到 ==========

    @Override
    public List<WorkLogCheckInCandidateRespVO> getCheckInCandidates(Long projectId, LocalDate workDate) {
        // 1. 校验项目、查询当日在职工人
        projectService.validateProjectExists(projectId);
        List<ErpWorkerDO> workers = workerService.getCheckInWorkerList(workDate);
        if (CollUtil.isEmpty(workers)) {
            return Collections.emptyList();
        }
        // 2. 批量加载工种默认日工价
        Map<Long, ErpWorkTypeDO> workTypeMap = convertMap(
                workTypeService.getWorkTypeList(convertSet(workers, ErpWorkerDO::getWorkTypeId)),
                ErpWorkTypeDO::getId);
        // 3. 查询当日已生成的记工明细（若有）
        ErpWorkLogDO workLog = workLogMapper.selectByUnique(projectId, workDate);
        Map<Long, ErpWorkLogItemDO> itemMap = workLog == null ? Collections.emptyMap()
                : convertMap(workLogItemMapper.selectListByLogId(workLog.getId()),
                        ErpWorkLogItemDO::getWorkerId);
        // 4. 组装候选：已签到工人在原有记录基础上展示
        List<WorkLogCheckInCandidateRespVO> result = new ArrayList<>(workers.size());
        for (ErpWorkerDO worker : workers) {
            ErpWorkTypeDO workType = workTypeMap.get(worker.getWorkTypeId());
            WorkLogCheckInCandidateRespVO vo = new WorkLogCheckInCandidateRespVO();
            vo.setWorkerId(worker.getId());
            vo.setWorkerNo(worker.getNo());
            vo.setWorkerName(worker.getName());
            vo.setWorkTypeId(worker.getWorkTypeId());
            if (workType != null) {
                vo.setWorkTypeName(workType.getName());
            }
            BigDecimal effectiveDailyWage = resolveEffectiveDailyWage(worker, workType);
            ErpWorkLogItemDO item = itemMap.get(worker.getId());
            vo.setChecked(item != null);
            if (item != null) {
                vo.setItemId(item.getId());
                vo.setDailyWage(item.getDailyWage() != null ? item.getDailyWage() : effectiveDailyWage);
                vo.setAttendanceType(item.getAttendanceType());
                vo.setNormalHours(item.getNormalHours());
                vo.setOvertimeHours(item.getOvertimeHours());
                vo.setOvertimePay(item.getOvertimePay());
                vo.setAmount(item.getAmount());
            } else {
                vo.setDailyWage(effectiveDailyWage);
            }
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WorkLogCheckInRespVO checkIn(WorkLogCheckInReqVO reqVO) {
        // 1. 校验项目、工人非空
        projectService.validateProjectExists(reqVO.getProjectId());
        if (CollUtil.isEmpty(reqVO.getWorkerIds())) {
            throw exception(WORK_LOG_CHECK_IN_WORKER_EMPTY);
        }
        Set<Long> workerIds = new LinkedHashSet<>(reqVO.getWorkerIds());
        workerIds.remove(null);
        if (CollUtil.isEmpty(workerIds)) {
            throw exception(WORK_LOG_CHECK_IN_WORKER_EMPTY);
        }
        // 2. 工人必须存在且在职
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        for (Long workerId : workerIds) {
            ErpWorkerDO worker = workerMap.get(workerId);
            if (worker == null) {
                throw exception(WORKER_NOT_EXISTS);
            }
            if (!WorkerStatusEnum.ACTIVE.getStatus().equals(worker.getStatus())) {
                throw exception(WORKER_STATUS_INVALID, worker.getStatus());
            }
        }
        // 3. 批量加载工种默认日工价
        Map<Long, ErpWorkTypeDO> workTypeMap = convertMap(
                workTypeService.getWorkTypeList(convertSet(workerMap.values(), ErpWorkerDO::getWorkTypeId)),
                ErpWorkTypeDO::getId);
        // 4. 找到或创建项目 + 日期（team 为空）草稿单；已确认不允许签到，已作废单不占用日期
        ErpWorkLogDO workLog = workLogMapper.selectByUnique(reqVO.getProjectId(), reqVO.getWorkDate());
        List<ErpWorkLogItemDO> existingItems = Collections.emptyList();
        if (workLog != null) {
            workLog = workLogMapper.selectByIdForUpdate(workLog.getId());
            if (workLog == null) {
                throw exception(WORK_LOG_NOT_EXISTS);
            }
            if (!Objects.equals(workLog.getStatus(), WorkLogStatusEnum.DRAFT.getStatus())) {
                throw exception(WORK_LOG_CHECK_IN_FAIL_STATUS, workLog.getId());
            }
            existingItems = workLogItemMapper.selectListByLogId(workLog.getId());
        } else {
            workLog = new ErpWorkLogDO();
            workLog.setNo(noRedisDAO.generate(ErpNoRedisDAO.WORK_LOG_NO_PREFIX));
            workLog.setProjectId(reqVO.getProjectId());
            workLog.setTeamId(null);
            workLog.setWorkDate(reqVO.getWorkDate());
            workLog.setWeather(reqVO.getWeather());
            workLog.setStatus(WorkLogStatusEnum.DRAFT.getStatus());
            workLog.setTotalAmount(ZERO_AMOUNT);
            workLog.setRecorderUserId(SecurityFrameworkUtils.getLoginUserId());
            workLogMapper.insert(workLog);
        }
        // 5. 已存在的工人跳过，只为新勾选的工人生成全天记录
        Set<Long> existingWorkerIds = convertSet(existingItems, ErpWorkLogItemDO::getWorkerId);
        List<ErpWorkLogItemDO> newItems = new ArrayList<>();
        int skippedCount = 0;
        for (Long workerId : workerIds) {
            if (existingWorkerIds.contains(workerId)) {
                skippedCount++;
                continue;
            }
            ErpWorkerDO worker = workerMap.get(workerId);
            ErpWorkTypeDO workType = worker.getWorkTypeId() != null
                    ? workTypeMap.get(worker.getWorkTypeId()) : null;
            BigDecimal dailyWage = resolveDailyWage(null, worker, workType);
            ErpWorkLogItemDO item = ErpWorkLogItemDO.builder()
                    .logId(workLog.getId())
                    .workerId(workerId)
                    .teamId(null)
                    .workTypeId(worker.getWorkTypeId())
                    .workDate(reqVO.getWorkDate())
                    .attendanceType(AttendanceTypeEnum.FULL.getType())
                    .normalHours(AttendanceTypeEnum.FULL.getDefaultNormalHours())
                    .overtimeHours(BigDecimal.ZERO)
                    .build();
            fillPayAmount(item, dailyWage, BigDecimal.ONE);
            newItems.add(item);
        }
        saveWorkLogItems(workLog.getId(), newItems);
        // 6. 回写单头合计（天气变化也一并更新）
        if (CollUtil.isNotEmpty(newItems) || StrUtil.isNotBlank(reqVO.getWeather())) {
            List<ErpWorkLogItemDO> allItems = new ArrayList<>(existingItems);
            allItems.addAll(newItems);
            ErpWorkLogDO updateObj = new ErpWorkLogDO();
            updateObj.setId(workLog.getId());
            updateObj.setTotalAmount(sumAmount(allItems));
            if (StrUtil.isNotBlank(reqVO.getWeather())) {
                updateObj.setWeather(reqVO.getWeather());
            }
            workLogMapper.updateById(updateObj);
        }
        // 7. 返回签到结果
        WorkLogCheckInRespVO respVO = new WorkLogCheckInRespVO();
        respVO.setLogId(workLog.getId());
        respVO.setCreatedCount(newItems.size());
        respVO.setSkippedCount(skippedCount);
        return respVO;
    }

    // ========== 工人记工明细 / 记录内改价 ==========

    @Override
    public PageResult<WorkLogItemRespVO> getWorkLogItemPage(WorkLogItemPageReqVO pageReqVO) {
        // 1. 工人必须存在
        if (pageReqVO.getWorkerId() == null) {
            throw exception(WORKER_NOT_EXISTS);
        }
        workerService.validateWorkerExists(pageReqVO.getWorkerId());
        // 2. 分页查询明细
        PageResult<ErpWorkLogItemDO> pageResult = workLogItemMapper.selectPageByWorkerId(pageReqVO);
        List<WorkLogItemRespVO> voList = buildWorkLogItemRespVOList(pageResult.getList());
        if (CollUtil.isNotEmpty(voList)) {
            // 3. 批量填充记工单号、状态、项目名称
            Map<Long, ErpWorkLogDO> workLogMap = convertMap(
                    workLogMapper.selectByIds(convertSet(pageResult.getList(), ErpWorkLogItemDO::getLogId)),
                    ErpWorkLogDO::getId);
            Map<Long, ErpProjectDO> projectMap = CollUtil.isEmpty(workLogMap)
                    ? Collections.emptyMap()
                    : convertMap(projectService.getProjectList(
                            convertSet(workLogMap.values(), ErpWorkLogDO::getProjectId)),
                            ErpProjectDO::getId);
            fillItemLogInfo(voList, workLogMap, projectMap);
        }
        return new PageResult<>(voList, pageResult.getTotal());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWorkLogItem(WorkLogItemUpdateReqVO updateReqVO) {
        // 1. 校验明细存在
        ErpWorkLogItemDO item = workLogItemMapper.selectById(updateReqVO.getId());
        if (item == null) {
            throw exception(WORK_LOG_ITEM_NOT_EXISTS);
        }
        // 2. 加锁校验单头为草稿；已进工资单不可改
        ErpWorkLogDO workLog = validateWorkLogExistsForUpdate(item.getLogId());
        if (!Objects.equals(workLog.getStatus(), WorkLogStatusEnum.DRAFT.getStatus())) {
            throw exception(WORK_LOG_UPDATE_FAIL_NOT_DRAFT, workLog.getId());
        }
        if (item.getPayrollId() != null) {
            throw exception(WORK_LOG_ITEM_UPDATE_FAIL_PAYROLL, item.getId());
        }
        // 3. 出勤类型与工时
        String attendanceType = StrUtil.blankToDefault(updateReqVO.getAttendanceType(), item.getAttendanceType());
        AttendanceTypeEnum attendance = validateAttendanceType(attendanceType);
        BigDecimal normalHours = updateReqVO.getNormalHours() != null
                ? updateReqVO.getNormalHours() : item.getNormalHours();
        BigDecimal overtimeHours = updateReqVO.getOvertimeHours() != null
                ? updateReqVO.getOvertimeHours() : item.getOvertimeHours();
        // 改为请假且未显式传工时：自动归零
        if (attendance == AttendanceTypeEnum.LEAVE
                && updateReqVO.getNormalHours() == null && updateReqVO.getOvertimeHours() == null) {
            normalHours = BigDecimal.ZERO;
            overtimeHours = BigDecimal.ZERO;
        }
        if (normalHours == null) {
            normalHours = attendance.getDefaultNormalHours();
        }
        if (overtimeHours == null) {
            overtimeHours = BigDecimal.ZERO;
        }
        normalHours = normalHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        overtimeHours = overtimeHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
        validateHours(attendance, normalHours, overtimeHours);
        // 4. 日工价：请假归 0；否则请求值 ?? 记录值 ?? 工人/工种默认
        BigDecimal dailyWage = resolveItemDailyWage(updateReqVO, item, attendance);
        BigDecimal overtimeMultiplier = updateReqVO.getOvertimeMultiplier() != null
                ? updateReqVO.getOvertimeMultiplier()
                : item.getOvertimeMultiplier() != null ? item.getOvertimeMultiplier() : BigDecimal.ONE;
        // 5. 更新明细并重算金额
        item.setAttendanceType(attendanceType);
        item.setNormalHours(normalHours);
        item.setOvertimeHours(overtimeHours);
        fillPayAmount(item, dailyWage, overtimeMultiplier);
        if (updateReqVO.getRemark() != null) {
            item.setRemark(updateReqVO.getRemark());
        }
        workLogItemMapper.updateById(item);
        // 6. 回写单头合计
        ErpWorkLogDO updateObj = new ErpWorkLogDO();
        updateObj.setId(workLog.getId());
        updateObj.setTotalAmount(sumAmount(workLogItemMapper.selectListByLogId(workLog.getId())));
        workLogMapper.updateById(updateObj);
    }

    // ========== 记工附件 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createWorkLogAttachment(WorkLogAttachmentSaveReqVO createReqVO) {
        if (createReqVO.getBizId() == null) {
            throw exception(WORK_LOG_ATTACHMENT_BIZ_REQUIRED);
        }
        ErpWorkLogDO workLog = validateWorkLogExistsForUpdate(createReqVO.getBizId());
        if (!isAttachmentEditableStatus(workLog.getStatus())) {
            throw exception(WORK_LOG_ATTACHMENT_STATUS_INVALID, workLog.getId());
        }
        return documentAttachmentService.create(DocumentBizTypeConstants.WORK_LOG,
                workLog.getId(), toAttachmentCreateReq(createReqVO));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteWorkLogAttachment(Long id) {
        ErpFinAttachmentDO attachment = documentAttachmentService.getOwnedAttachment(
                DocumentBizTypeConstants.WORK_LOG, id);
        if (attachment == null) {
            throw exception(WORK_LOG_ATTACHMENT_NOT_EXISTS);
        }
        ErpWorkLogDO workLog = validateWorkLogExistsForUpdate(attachment.getBizId());
        if (!isAttachmentEditableStatus(workLog.getStatus())) {
            throw exception(WORK_LOG_ATTACHMENT_STATUS_INVALID, workLog.getId());
        }
        documentAttachmentService.deleteById(id);
    }

    @Override
    public List<WorkLogAttachmentRespVO> getWorkLogAttachmentList(Long workLogId) {
        validateWorkLogExists(workLogId);
        return BeanUtils.toBean(
                documentAttachmentService.listByBiz(DocumentBizTypeConstants.WORK_LOG, workLogId),
                WorkLogAttachmentRespVO.class);
    }

    private static boolean isAttachmentEditableStatus(Integer status) {
        return Objects.equals(status, WorkLogStatusEnum.DRAFT.getStatus())
                || Objects.equals(status, WorkLogStatusEnum.SUBMITTED.getStatus());
    }

    private void syncWorkLogAttachments(Long logId, List<WorkLogAttachmentSaveReqVO> attachments,
                                        boolean replaceExisting) {
        if (attachments == null) {
            return;
        }
        List<DocumentAttachmentCreateReq> reqs = attachments.stream()
                .map(ErpWorkLogServiceImpl::toAttachmentCreateReq)
                .toList();
        if (replaceExisting) {
            documentAttachmentService.replaceAll(DocumentBizTypeConstants.WORK_LOG, logId, reqs);
        } else {
            documentAttachmentService.appendAll(DocumentBizTypeConstants.WORK_LOG, logId, reqs);
        }
    }

    private static DocumentAttachmentCreateReq toAttachmentCreateReq(WorkLogAttachmentSaveReqVO reqVO) {
        return DocumentAttachmentCreateReq.from(reqVO.getFileId(), reqVO.getFileUrl(),
                reqVO.getFileName(), reqVO.getFileSize(), reqVO.getRemark());
    }

    // ========== 金额计算 ==========

    private void fillPayAmount(ErpWorkLogItemDO item, BigDecimal dailyWage, BigDecimal overtimeMultiplier) {
        if (overtimeMultiplier == null || overtimeMultiplier.signum() <= 0) {
            throw exception(WORK_LOG_ITEM_OVERTIME_MULTIPLIER_INVALID, overtimeMultiplier);
        }
        BigDecimal wage = dailyWage.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal multiplier = overtimeMultiplier.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 小时单价快照 = 日工价 / 9（6 位 HALF_UP）
        BigDecimal unitPrice = wage.divide(STANDARD_DAILY_HOURS, AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 正常工资 / 加班费按日工价直接换算，避免先舍入小时单价再相乘的精度损失
        BigDecimal normalSalary = wage.multiply(item.getNormalHours())
                .divide(STANDARD_DAILY_HOURS, AMOUNT_SCALE, RoundingMode.HALF_UP);
        BigDecimal overtimePay = wage.multiply(item.getOvertimeHours()).multiply(multiplier)
                .divide(STANDARD_DAILY_HOURS, AMOUNT_SCALE, RoundingMode.HALF_UP);
        item.setDailyWage(wage);
        item.setUnitPrice(unitPrice);
        item.setOvertimeMultiplier(multiplier);
        item.setOvertimePay(overtimePay);
        item.setAmount(normalSalary.add(overtimePay).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
    }

    /**
     * 解析有效日工价：请求值 ?? 工人默认 ?? 工种默认；仍为空则报错
     */
    private static BigDecimal resolveDailyWage(BigDecimal requestedDailyWage, ErpWorkerDO worker,
                                               ErpWorkTypeDO workType) {
        // 请求值显式传入时必须大于 0
        if (requestedDailyWage != null) {
            if (requestedDailyWage.signum() <= 0) {
                throw exception(WORK_LOG_ITEM_DAILY_WAGE_INVALID, requestedDailyWage);
            }
            return requestedDailyWage;
        }
        // 工人默认 > 工种默认；0 视为未配置，继续回退
        BigDecimal dailyWage = positiveWageOrNull(worker.getDefaultDailyWage());
        if (dailyWage == null && workType != null) {
            dailyWage = positiveWageOrNull(workType.getDefaultDailyWage());
        }
        if (dailyWage == null) {
            throw exception(WORK_LOG_ITEM_DAILY_WAGE_INVALID, worker.getId());
        }
        return dailyWage;
    }

    private static BigDecimal resolveEffectiveDailyWage(ErpWorkerDO worker, ErpWorkTypeDO workType) {
        BigDecimal dailyWage = positiveWageOrNull(worker.getDefaultDailyWage());
        if (dailyWage == null && workType != null) {
            dailyWage = positiveWageOrNull(workType.getDefaultDailyWage());
        }
        return dailyWage;
    }

    /** 0 表示未配置日工价 */
    private static BigDecimal positiveWageOrNull(BigDecimal dailyWage) {
        return dailyWage != null && dailyWage.signum() > 0 ? dailyWage : null;
    }

    /**
     * 改价时的日工价：请假归 0；否则请求值 ?? 记录值 ?? 工人/工种默认
     */
    private BigDecimal resolveItemDailyWage(WorkLogItemUpdateReqVO updateReqVO, ErpWorkLogItemDO item,
                                            AttendanceTypeEnum attendance) {
        if (attendance == AttendanceTypeEnum.LEAVE) {
            return BigDecimal.ZERO;
        }
        if (updateReqVO.getDailyWage() != null) {
            if (updateReqVO.getDailyWage().signum() <= 0) {
                throw exception(WORK_LOG_ITEM_DAILY_WAGE_INVALID, updateReqVO.getDailyWage());
            }
            return updateReqVO.getDailyWage();
        }
        BigDecimal dailyWage = positiveWageOrNull(item.getDailyWage());
        if (dailyWage != null) {
            return dailyWage;
        }
        ErpWorkerDO worker = workerService.validateWorkerExists(item.getWorkerId());
        Long workTypeId = item.getWorkTypeId();
        ErpWorkTypeDO workType = workTypeId != null && workTypeId > 0
                ? workTypeService.validateWorkTypeExists(workTypeId) : null;
        return resolveDailyWage(null, worker, workType);
    }

    // ========== 明细构建 ==========

    /**
     * 构建记工明细：默认工时、校验工人、解析日工价、计算金额
     */
    private List<ErpWorkLogItemDO> buildWorkLogItems(List<WorkLogItemSaveReqVO> reqItems, LocalDate workDate) {
        // 1. 明细非空、工人不重复
        if (CollUtil.isEmpty(reqItems)) {
            throw exception(WORK_LOG_ITEM_EMPTY);
        }
        Set<Long> workerIds = new HashSet<>();
        for (WorkLogItemSaveReqVO reqItem : reqItems) {
            if (!workerIds.add(reqItem.getWorkerId())) {
                throw exception(WORK_LOG_ITEM_WORKER_DUPLICATE, reqItem.getWorkerId());
            }
        }
        // 2. 工人必须存在
        Map<Long, ErpWorkerDO> workerMap = convertMap(workerService.getWorkerList(workerIds),
                ErpWorkerDO::getId);
        // 3. 逐条构建
        return reqItems.stream().map(reqItem -> {
            ErpWorkerDO worker = workerMap.get(reqItem.getWorkerId());
            if (worker == null) {
                throw exception(WORKER_NOT_EXISTS);
            }
            // 3.1 出勤类型：默认 FULL
            String attendanceType = StrUtil.blankToDefault(reqItem.getAttendanceType(),
                    AttendanceTypeEnum.FULL.getType());
            AttendanceTypeEnum attendance = validateAttendanceType(attendanceType);
            // 3.2 工时：默认 FULL=9.00 / HALF=4.50 / LEAVE=0.00，加班默认 0
            BigDecimal normalHours = reqItem.getNormalHours() != null
                    ? reqItem.getNormalHours() : attendance.getDefaultNormalHours();
            BigDecimal overtimeHours = reqItem.getOvertimeHours() != null
                    ? reqItem.getOvertimeHours() : BigDecimal.ZERO;
            normalHours = normalHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
            overtimeHours = overtimeHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
            validateHours(attendance, normalHours, overtimeHours);
            // 3.3 工种：为空时取工人档案默认工种；非 0 的工种必须存在
            Long workTypeId = reqItem.getWorkTypeId() != null ? reqItem.getWorkTypeId() : worker.getWorkTypeId();
            ErpWorkTypeDO workType = workTypeId != null && workTypeId > 0
                    ? workTypeService.validateWorkTypeExists(workTypeId) : null;
            ErpWorkLogItemDO item = ErpWorkLogItemDO.builder()
                    .workerId(reqItem.getWorkerId())
                    .teamId(null)
                    .workTypeId(workTypeId)
                    .workDate(workDate)
                    .attendanceType(attendanceType)
                    .normalHours(normalHours)
                    .overtimeHours(overtimeHours)
                    .remark(reqItem.getRemark())
                    .build();
            // 3.4 请假不解析工价，工价/加班费/合计固定 0
            if (attendance == AttendanceTypeEnum.LEAVE) {
                item.setDailyWage(ZERO_AMOUNT);
                item.setUnitPrice(ZERO_AMOUNT);
                item.setOvertimeMultiplier(BigDecimal.ONE.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
                item.setOvertimePay(ZERO_AMOUNT);
                item.setAmount(ZERO_AMOUNT);
                return item;
            }
            // 3.5 非请假必须解析到日工价，找不到直接报错
            BigDecimal dailyWage = resolveDailyWage(reqItem.getDailyWage(), worker, workType);
            BigDecimal overtimeMultiplier = reqItem.getOvertimeMultiplier() != null
                    ? reqItem.getOvertimeMultiplier() : BigDecimal.ONE;
            fillPayAmount(item, dailyWage, overtimeMultiplier);
            return item;
        }).toList();
    }

    private static AttendanceTypeEnum validateAttendanceType(String attendanceType) {
        if (!AttendanceTypeEnum.isValid(attendanceType)) {
            throw exception(WORK_LOG_ATTENDANCE_TYPE_INVALID, attendanceType);
        }
        return AttendanceTypeEnum.getByType(attendanceType);
    }

    private static void validateHours(AttendanceTypeEnum attendance, BigDecimal normalHours,
                                      BigDecimal overtimeHours) {
        if (normalHours.signum() < 0 || overtimeHours.signum() < 0
                || (attendance == AttendanceTypeEnum.LEAVE
                    && (normalHours.signum() != 0 || overtimeHours.signum() != 0))
                || (attendance != AttendanceTypeEnum.LEAVE
                    && normalHours.add(overtimeHours).signum() <= 0)) {
            throw exception(WORK_LOG_ITEM_HOURS_INVALID);
        }
    }

    private void saveWorkLogItems(Long logId, List<ErpWorkLogItemDO> items) {
        for (ErpWorkLogItemDO item : items) {
            item.setLogId(logId);
            workLogItemMapper.insert(item);
        }
    }

    private BigDecimal sumAmount(List<ErpWorkLogItemDO> items) {
        return items.stream()
                .map(ErpWorkLogItemDO::getAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 将记工单 DO 列表转换为 VO，并批量填充项目、记工员名称
     */
    private List<WorkLogRespVO> buildWorkLogRespVOList(List<ErpWorkLogDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpWorkLogDO::getProjectId)),
                ErpProjectDO::getId);
        Set<Long> recorderUserIds = convertSet(list, ErpWorkLogDO::getRecorderUserId);
        Map<Long, AdminUserDO> userMap = CollUtil.isEmpty(recorderUserIds)
                ? Collections.emptyMap()
                : convertMap(adminUserService.getUserList(recorderUserIds), AdminUserDO::getId);
        return BeanUtils.toBean(list, WorkLogRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            AdminUserDO recorderUser = userMap.get(vo.getRecorderUserId());
            if (recorderUser != null) {
                vo.setRecorderUserName(recorderUser.getNickname());
            }
        });
    }

    /**
     * 将记工明细 DO 列表转换为 VO，并批量填充工人、工种名称
     */
    private List<WorkLogItemRespVO> buildWorkLogItemRespVOList(List<ErpWorkLogItemDO> items) {
        if (CollUtil.isEmpty(items)) {
            return Collections.emptyList();
        }
        Map<Long, ErpWorkerDO> workerMap = convertMap(
                workerService.getWorkerList(convertSet(items, ErpWorkLogItemDO::getWorkerId)),
                ErpWorkerDO::getId);
        Map<Long, ErpWorkTypeDO> workTypeMap = convertMap(
                workTypeService.getWorkTypeList(convertSet(items, ErpWorkLogItemDO::getWorkTypeId)),
                ErpWorkTypeDO::getId);
        return BeanUtils.toBean(items, WorkLogItemRespVO.class, vo -> {
            ErpWorkerDO worker = workerMap.get(vo.getWorkerId());
            if (worker != null) {
                vo.setWorkerName(worker.getName());
            }
            ErpWorkTypeDO workType = workTypeMap.get(vo.getWorkTypeId());
            if (workType != null) {
                vo.setWorkTypeName(workType.getName());
            }
        });
    }

    private static void fillItemLogInfo(List<WorkLogItemRespVO> voList,
                                        Map<Long, ErpWorkLogDO> workLogMap,
                                        Map<Long, ErpProjectDO> projectMap) {
        for (WorkLogItemRespVO vo : voList) {
            ErpWorkLogDO workLog = workLogMap.get(vo.getLogId());
            if (workLog == null) {
                continue;
            }
            vo.setLogNo(workLog.getNo());
            vo.setLogStatus(workLog.getStatus());
            ErpProjectDO project = projectMap.get(workLog.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
        }
    }

}

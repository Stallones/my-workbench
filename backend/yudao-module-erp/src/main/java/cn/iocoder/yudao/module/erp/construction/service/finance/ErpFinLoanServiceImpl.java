package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.loan.LoanSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinLoanOffsetDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinLoanMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinLoanOffsetMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.BorrowerTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.enums.LoanStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.*;

/**
 * erp 借支 Service 实现类
 */
@Service
@Validated
public class ErpFinLoanServiceImpl implements ErpFinLoanService {

    private static final int AMOUNT_SCALE = 6;

    @Resource
    private ErpFinLoanMapper finLoanMapper;
    @Resource
    private ErpFinLoanOffsetMapper finLoanOffsetMapper;
    @Resource
    private ErpWorkerService workerService;
    @Resource
    private ErpTeamService teamService;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;
    @Resource
    private ErpDocumentEventService documentEventService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createLoan(LoanSaveReqVO createReqVO) {
        // 1. 校验借款人、金额、项目
        validateLoanFields(createReqVO);
        // 2. 插入：待放款、未冲销，余额 = 借款金额
        BigDecimal amount = createReqVO.getAmount().setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        ErpFinLoanDO loan = BeanUtils.toBean(createReqVO, ErpFinLoanDO.class);
        loan.setNo(noRedisDAO.generate(ErpNoRedisDAO.LOAN_NO_PREFIX));
        loan.setAmount(amount);
        loan.setOffsetAmount(BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP));
        loan.setBalanceAmount(amount);
        loan.setStatus(LoanStatusEnum.PENDING.getStatus());
        finLoanMapper.insert(loan);
        return loan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateLoan(LoanSaveReqVO updateReqVO) {
        // 1. 校验存在且为待放款
        ErpFinLoanDO loan = validateLoanExists(updateReqVO.getId());
        if (!Objects.equals(loan.getStatus(), LoanStatusEnum.PENDING.getStatus())) {
            throw exception(LOAN_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
        // 2. 校验字段
        validateLoanFields(updateReqVO);
        // 3. 带状态条件更新；金额变化后 offset = 0、balance = amount
        BigDecimal amount = updateReqVO.getAmount().setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        int updated = finLoanMapper.update(null, new LambdaUpdateWrapper<ErpFinLoanDO>()
                .eq(ErpFinLoanDO::getId, updateReqVO.getId())
                .eq(ErpFinLoanDO::getStatus, LoanStatusEnum.PENDING.getStatus())
                .set(ErpFinLoanDO::getBorrowerType, updateReqVO.getBorrowerType())
                .set(ErpFinLoanDO::getBorrowerId, updateReqVO.getBorrowerId())
                .set(ErpFinLoanDO::getProjectId, updateReqVO.getProjectId())
                .set(ErpFinLoanDO::getLoanDate, updateReqVO.getLoanDate())
                .set(ErpFinLoanDO::getAmount, amount)
                .set(ErpFinLoanDO::getOffsetAmount,
                        BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                .set(ErpFinLoanDO::getBalanceAmount, amount)
                .set(ErpFinLoanDO::getRemark, updateReqVO.getRemark()));
        if (updated == 0) {
            throw exception(LOAN_UPDATE_FAIL_STATUS, updateReqVO.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteLoan(Long id) {
        // 1. 校验存在且为待放款
        ErpFinLoanDO loan = validateLoanExists(id);
        if (!Objects.equals(loan.getStatus(), LoanStatusEnum.PENDING.getStatus())) {
            throw exception(LOAN_DELETE_FAIL_STATUS, id);
        }
        // 2. 带状态条件逻辑删除，避免并发放款后仍删除
        int deleted = finLoanMapper.delete(new LambdaQueryWrapper<ErpFinLoanDO>()
                .eq(ErpFinLoanDO::getId, id)
                .eq(ErpFinLoanDO::getStatus, LoanStatusEnum.PENDING.getStatus()));
        if (deleted == 0) {
            throw exception(LOAN_DELETE_FAIL_STATUS, id);
        }
    }

    @Override
    public ErpFinLoanDO validateLoanExists(Long id) {
        ErpFinLoanDO loan = finLoanMapper.selectById(id);
        if (loan == null) {
            throw exception(LOAN_NOT_EXISTS);
        }
        return loan;
    }

    @Override
    public LoanRespVO getLoan(Long id) {
        return buildLoanRespVOList(Collections.singletonList(validateLoanExists(id))).get(0);
    }

    @Override
    public PageResult<LoanRespVO> getLoanPage(LoanPageReqVO pageReqVO) {
        PageResult<ErpFinLoanDO> pageResult = finLoanMapper.selectPage(pageReqVO);
        return new PageResult<>(buildLoanRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public ErpFinLoanDO getLoanForUpdate(Long id) {
        ErpFinLoanDO loan = finLoanMapper.selectByIdForUpdate(id);
        if (loan == null) {
            throw exception(LOAN_NOT_EXISTS);
        }
        return loan;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payLoan(Long id) {
        // 1. 校验存在
        validateLoanExists(id);
        // 2. 带状态条件更新：待放款 -> 已放款
        int updated = finLoanMapper.update(null, new LambdaUpdateWrapper<ErpFinLoanDO>()
                .eq(ErpFinLoanDO::getId, id)
                .eq(ErpFinLoanDO::getStatus, LoanStatusEnum.PENDING.getStatus())
                .set(ErpFinLoanDO::getStatus, LoanStatusEnum.PAID.getStatus()));
        if (updated == 0) {
            throw exception(LOAN_PAY_FAIL_STATUS, id);
        }
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.LOAN, id, "PAY",
                LoanStatusEnum.PENDING.getStatus(), LoanStatusEnum.PAID.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void payLoanWithPayment(Long id, Long paymentId) {
        // 1. 加锁校验存在且待放款
        ErpFinLoanDO loan = getLoanForUpdate(id);
        if (!Objects.equals(loan.getStatus(), LoanStatusEnum.PENDING.getStatus())) {
            throw exception(LOAN_PAY_FAIL_STATUS, id);
        }
        // 2. 带状态条件更新：待放款 -> 已放款，记录付款单
        int updated = finLoanMapper.update(null, new LambdaUpdateWrapper<ErpFinLoanDO>()
                .eq(ErpFinLoanDO::getId, id)
                .eq(ErpFinLoanDO::getStatus, LoanStatusEnum.PENDING.getStatus())
                .set(ErpFinLoanDO::getStatus, LoanStatusEnum.PAID.getStatus())
                .set(ErpFinLoanDO::getPaymentId, paymentId));
        if (updated == 0) {
            throw exception(LOAN_PAY_FAIL_STATUS, id);
        }
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.LOAN, id, "PAY",
                LoanStatusEnum.PENDING.getStatus(), LoanStatusEnum.PAID.getStatus(),
                null, "付款单 " + paymentId, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseLoanPayment(Long id, Long paymentId) {
        // 1. 行锁检查：已发生冲销的借支不能直接回滚放款，必须先作废冲销来源（工资/报销）
        ErpFinLoanDO loan = finLoanMapper.selectByIdForUpdate(id);
        if (loan != null && (Objects.equals(loan.getStatus(), LoanStatusEnum.PARTIAL_OFFSET.getStatus())
                || Objects.equals(loan.getStatus(), LoanStatusEnum.SETTLED.getStatus()))) {
            throw exception(PAYMENT_FAIL_LOAN_OFFSET_EXISTS, id);
        }
        // 2. 带状态条件回滚：仅当仍是该付款单放款的已放款状态
        int updated = finLoanMapper.update(null, new LambdaUpdateWrapper<ErpFinLoanDO>()
                .eq(ErpFinLoanDO::getId, id)
                .eq(ErpFinLoanDO::getStatus, LoanStatusEnum.PAID.getStatus())
                .eq(ErpFinLoanDO::getPaymentId, paymentId)
                .set(ErpFinLoanDO::getStatus, LoanStatusEnum.PENDING.getStatus())
                .set(ErpFinLoanDO::getPaymentId, null));
        if (updated == 0) {
            throw exception(PAYMENT_FAIL_SOURCE_NOT_REVERSIBLE, id);
        }
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.LOAN, id, "PAY_REVERSE",
                LoanStatusEnum.PAID.getStatus(), LoanStatusEnum.PENDING.getStatus(),
                null, "付款单 " + paymentId + " 失败回滚", null);
    }

    @Override
    public BigDecimal getOutstandingBalance(Long workerId) {
        return finLoanMapper.selectListOutstanding(workerId).stream()
                .map(loan -> nullToZero(loan.getBalanceAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    @Override
    public List<ErpFinLoanDO> getOutstandingLoanListForUpdate(Long workerId) {
        return finLoanMapper.selectListOutstandingForUpdate(workerId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void offsetLoans(Long workerId, String bizType, Long bizId, BigDecimal amount,
                            LocalDate offsetDate) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        BigDecimal target = amount.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        // 1. 加锁查询工人未结清借支（FIFO），并校验余额充足
        List<ErpFinLoanDO> loans = finLoanMapper.selectListOutstandingForUpdate(workerId);
        BigDecimal outstanding = loans.stream()
                .map(loan -> nullToZero(loan.getBalanceAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (target.compareTo(outstanding) > 0) {
            throw exception(LOAN_OFFSET_EXCEED, target, outstanding);
        }
        // 2. 按 loan_date、id 升序逐笔冲销
        BigDecimal remaining = target;
        for (ErpFinLoanDO loan : loans) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal balance = nullToZero(loan.getBalanceAmount());
            BigDecimal consume = balance.min(remaining);
            if (consume.signum() <= 0) {
                continue;
            }
            // 2.1 写冲销明细
            ErpFinLoanOffsetDO offset = ErpFinLoanOffsetDO.builder()
                    .loanId(loan.getId())
                    .bizType(bizType)
                    .bizId(bizId)
                    .amount(consume.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP))
                    .offsetDate(offsetDate)
                    .build();
            finLoanOffsetMapper.insert(offset);
            // 2.2 回写借支余额与状态
            BigDecimal newOffsetAmount = nullToZero(loan.getOffsetAmount()).add(consume)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            BigDecimal newBalanceAmount = balance.subtract(consume)
                    .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
            if (newBalanceAmount.signum() < 0
                    || newOffsetAmount.add(newBalanceAmount).compareTo(nullToZero(loan.getAmount())) != 0) {
                throw exception(LOAN_BALANCE_NEGATIVE);
            }
            loan.setOffsetAmount(newOffsetAmount);
            loan.setBalanceAmount(newBalanceAmount);
            loan.setStatus(newBalanceAmount.signum() == 0
                    ? LoanStatusEnum.SETTLED.getStatus() : LoanStatusEnum.PARTIAL_OFFSET.getStatus());
            finLoanMapper.updateById(loan);
            remaining = remaining.subtract(consume).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverseOffset(String bizType, Long bizId) {
        // 1. 查询本业务单据产生的冲销明细
        List<ErpFinLoanOffsetDO> offsets = finLoanOffsetMapper.selectListByBiz(bizType, bizId);
        if (CollUtil.isEmpty(offsets)) {
            return;
        }
        // 2. 逐笔加锁回滚借支，并删除冲销明细
        for (ErpFinLoanOffsetDO offset : offsets) {
            ErpFinLoanDO loan = finLoanMapper.selectByIdForUpdate(offset.getLoanId());
            if (loan != null) {
                BigDecimal newOffsetAmount = nullToZero(loan.getOffsetAmount())
                        .subtract(nullToZero(offset.getAmount()))
                        .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
                BigDecimal newBalanceAmount = nullToZero(loan.getBalanceAmount())
                        .add(nullToZero(offset.getAmount()))
                        .setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
                if (newOffsetAmount.signum() < 0
                        || newOffsetAmount.add(newBalanceAmount).compareTo(nullToZero(loan.getAmount())) != 0) {
                    throw exception(LOAN_BALANCE_NEGATIVE);
                }
                loan.setOffsetAmount(newOffsetAmount);
                loan.setBalanceAmount(newBalanceAmount);
                loan.setStatus(newOffsetAmount.signum() == 0
                        ? LoanStatusEnum.PAID.getStatus() : LoanStatusEnum.PARTIAL_OFFSET.getStatus());
                finLoanMapper.updateById(loan);
            }
            finLoanOffsetMapper.deleteById(offset.getId());
        }
    }

    private void validateLoanFields(LoanSaveReqVO reqVO) {
        // 1. 借款人类型
        if (!BorrowerTypeEnum.isValid(reqVO.getBorrowerType())) {
            throw exception(LOAN_BORROWER_TYPE_INVALID, reqVO.getBorrowerType());
        }
        // 2. 金额
        if (reqVO.getAmount() == null || reqVO.getAmount().signum() <= 0) {
            throw exception(LOAN_AMOUNT_INVALID);
        }
        // 3. 借款人存在性
        if (BorrowerTypeEnum.WORKER.getType().equals(reqVO.getBorrowerType())) {
            if (reqVO.getBorrowerId() == null) {
                throw exception(LOAN_BORROWER_INVALID, reqVO.getBorrowerType(), null);
            }
            workerService.validateWorkerExists(reqVO.getBorrowerId());
        } else if (BorrowerTypeEnum.TEAM.getType().equals(reqVO.getBorrowerType())) {
            if (reqVO.getBorrowerId() == null) {
                throw exception(LOAN_BORROWER_INVALID, reqVO.getBorrowerType(), null);
            }
            teamService.validateTeamExists(reqVO.getBorrowerId());
        } else if (BorrowerTypeEnum.EMPLOYEE.getType().equals(reqVO.getBorrowerType())) {
            if (reqVO.getBorrowerId() == null || adminUserService.getUser(reqVO.getBorrowerId()) == null) {
                throw exception(LOAN_BORROWER_INVALID, reqVO.getBorrowerType(), reqVO.getBorrowerId());
            }
        }
        // 4. 项目：可选，存在则校验
        if (reqVO.getProjectId() != null) {
            projectService.validateProjectExists(reqVO.getProjectId());
        }
    }

    /**
     * 将借支 DO 列表转换为 VO，并批量填充借款人、项目名称
     */
    private List<LoanRespVO> buildLoanRespVOList(List<ErpFinLoanDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 按借款人类型批量加载名称
        Set<Long> workerIds = convertSet(list, loan -> BorrowerTypeEnum.WORKER.getType()
                .equals(loan.getBorrowerType()) ? loan.getBorrowerId() : null);
        Map<Long, ErpWorkerDO> workerMap = CollUtil.isEmpty(workerIds)
                ? Collections.emptyMap()
                : convertMap(workerService.getWorkerList(workerIds), ErpWorkerDO::getId);
        Set<Long> teamIds = convertSet(list, loan -> BorrowerTypeEnum.TEAM.getType()
                .equals(loan.getBorrowerType()) ? loan.getBorrowerId() : null);
        Map<Long, ErpTeamDO> teamMap = CollUtil.isEmpty(teamIds)
                ? Collections.emptyMap()
                : convertMap(teamService.getTeamList(teamIds), ErpTeamDO::getId);
        Set<Long> employeeIds = convertSet(list, loan -> BorrowerTypeEnum.EMPLOYEE.getType()
                .equals(loan.getBorrowerType()) ? loan.getBorrowerId() : null);
        Map<Long, AdminUserDO> employeeMap = CollUtil.isEmpty(employeeIds)
                ? Collections.emptyMap()
                : convertMap(adminUserService.getUserList(employeeIds), AdminUserDO::getId);
        // 2. 批量加载项目
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpFinLoanDO::getProjectId)),
                ErpProjectDO::getId);
        // 3. 转换并填充
        return BeanUtils.toBean(list, LoanRespVO.class, vo -> {
            if (BorrowerTypeEnum.WORKER.getType().equals(vo.getBorrowerType())) {
                ErpWorkerDO worker = workerMap.get(vo.getBorrowerId());
                if (worker != null) {
                    vo.setBorrowerName(worker.getName());
                }
            } else if (BorrowerTypeEnum.TEAM.getType().equals(vo.getBorrowerType())) {
                ErpTeamDO team = teamMap.get(vo.getBorrowerId());
                if (team != null) {
                    vo.setBorrowerName(team.getName());
                }
            } else if (BorrowerTypeEnum.EMPLOYEE.getType().equals(vo.getBorrowerType())) {
                AdminUserDO employee = employeeMap.get(vo.getBorrowerId());
                if (employee != null) {
                    vo.setBorrowerName(employee.getNickname());
                }
            }
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
        });
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}

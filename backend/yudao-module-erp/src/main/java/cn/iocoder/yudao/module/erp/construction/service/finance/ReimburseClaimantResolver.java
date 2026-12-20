package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.reimburse.ReimbursePageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinReimburseDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpTeamDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.labor.ErpWorkerDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinReimburseMapper;
import cn.iocoder.yudao.module.erp.construction.enums.ReimburseApplicantTypeEnum;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpTeamService;
import cn.iocoder.yudao.module.erp.construction.service.labor.ErpWorkerService;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_APPLICANT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_APPLICANT_TYPE_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_CLAIMANT_INVALID;
import static cn.iocoder.yudao.module.erp.construction.enums.ErrorCodeConstants.REIMBURSE_CLAIMANT_NAME_MISMATCH;

/**
 * 报销人身份解析器：集中负责报销人写入校验与姓名归一化、分页关键字 ID 反查、
 * 列表/树状只读档案姓名批量解析与同人判定。
 */
@Component
public class ReimburseClaimantResolver {

    private static final int CLAIMANT_LOOKUP_LIMIT = 2000;

    private final ErpArchiveLookupMapper archiveLookupMapper;
    private final ErpWorkerService workerService;
    private final ErpTeamService teamService;
    private final AdminUserService adminUserService;

    public ReimburseClaimantResolver(ErpArchiveLookupMapper archiveLookupMapper,
                                     ErpWorkerService workerService,
                                     ErpTeamService teamService,
                                     AdminUserService adminUserService) {
        this.archiveLookupMapper = archiveLookupMapper;
        this.workerService = workerService;
        this.teamService = teamService;
        this.adminUserService = adminUserService;
    }

    /**
     * 校验并归一化报销人类型、ID 与姓名（写路径只查有效档案，绝不读已删除记录）。
     */
    public ResolvedClaimant validateAndResolve(String rawType, Long rawId, String rawName) {
        String claimantType = StrUtil.isBlank(rawType)
                ? ReimburseApplicantTypeEnum.OTHER.getType()
                : rawType.trim().toUpperCase();
        if (!ReimburseApplicantTypeEnum.isValid(claimantType)) {
            throw exception(REIMBURSE_APPLICANT_TYPE_INVALID, claimantType);
        }
        Long claimantId = rawId;
        if (ReimburseApplicantTypeEnum.OTHER.getType().equals(claimantType)
                || (claimantId != null && claimantId <= 0)) {
            claimantId = null;
        }
        String trimmedName = StrUtil.trimToNull(rawName);
        if (ReimburseApplicantTypeEnum.OTHER.getType().equals(claimantType)) {
            if (trimmedName == null) {
                throw exception(REIMBURSE_CLAIMANT_INVALID, claimantType, null);
            }
            return new ResolvedClaimant(claimantType, null, trimmedName);
        }
        if (claimantId == null) {
            if (trimmedName == null) {
                throw exception(REIMBURSE_CLAIMANT_INVALID, claimantType, null);
            }
            return new ResolvedClaimant(claimantType, null, trimmedName);
        }
        String archiveName;
        if (ReimburseApplicantTypeEnum.WORKER.getType().equals(claimantType)) {
            ErpWorkerDO worker = workerService.validateWorkerExists(claimantId);
            archiveName = worker != null ? worker.getName() : null;
        } else if (ReimburseApplicantTypeEnum.TEAM.getType().equals(claimantType)) {
            ErpTeamDO team = teamService.validateTeamExists(claimantId);
            archiveName = team != null ? team.getName() : null;
        } else if (ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(claimantType)) {
            AdminUserDO user = adminUserService.getUser(claimantId);
            if (user == null) {
                throw exception(REIMBURSE_APPLICANT_INVALID, claimantType, claimantId);
            }
            archiveName = user.getNickname();
        } else {
            throw exception(REIMBURSE_CLAIMANT_INVALID, claimantType, claimantId);
        }
        String normalizedName = resolveAndValidateArchiveName(
                claimantType, claimantId, archiveName, trimmedName);
        return new ResolvedClaimant(claimantType, claimantId, normalizedName);
    }

    /**
     * 按关键字批量反查匹配的报销人档案 ID（只读分页查询，含软删档案）。
     */
    public ErpFinReimburseMapper.ClaimantSearch buildClaimantSearch(ReimbursePageReqVO reqVO) {
        String keyword = reqVO != null ? StrUtil.trimToNull(reqVO.getClaimantName()) : null;
        if (keyword == null) {
            return ErpFinReimburseMapper.ClaimantSearch.empty();
        }
        List<Long> workerIds = nonNullList(
                archiveLookupMapper.selectWorkerIdsByNameLikeIncludingDeleted(keyword));
        List<Long> teamIds = nonNullList(
                archiveLookupMapper.selectTeamIdsByNameLikeIncludingDeleted(keyword));
        List<Long> employeeIds = nonNullList(
                archiveLookupMapper.selectSystemUserIdsByNicknameLikeIncludingDeleted(keyword));
        long matchedCount = (long) workerIds.size() + teamIds.size() + employeeIds.size();
        if (matchedCount > CLAIMANT_LOOKUP_LIMIT) {
            return new ErpFinReimburseMapper.ClaimantSearch(
                    Collections.emptyList(), Collections.emptyList(),
                    Collections.emptyList(), true);
        }
        return new ErpFinReimburseMapper.ClaimantSearch(
                workerIds, teamIds, employeeIds, false);
    }

    /**
     * 批量加载报销单关联的档案当前姓名（只读展示，含软删档案兜底）。
     */
    public ClaimantLookup loadLookup(Collection<ErpFinReimburseDO> rows) {
        if (CollUtil.isEmpty(rows)) {
            return ClaimantLookup.empty();
        }
        Set<Long> workerIds = new LinkedHashSet<>();
        Set<Long> teamIds = new LinkedHashSet<>();
        Set<Long> employeeIds = new LinkedHashSet<>();
        for (ErpFinReimburseDO row : rows) {
            ClaimantRef claimant = toRef(row);
            if (claimant.id() == null) {
                continue;
            }
            if (ReimburseApplicantTypeEnum.WORKER.getType().equals(claimant.type())) {
                workerIds.add(claimant.id());
            } else if (ReimburseApplicantTypeEnum.TEAM.getType().equals(claimant.type())) {
                teamIds.add(claimant.id());
            } else if (ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(claimant.type())) {
                employeeIds.add(claimant.id());
            }
        }
        Map<Long, String> workers = workerIds.isEmpty() ? Collections.emptyMap()
                : toArchiveNameMap(archiveLookupMapper.selectWorkersIncludingDeleted(workerIds));
        Map<Long, String> teams = teamIds.isEmpty() ? Collections.emptyMap()
                : toArchiveNameMap(archiveLookupMapper.selectTeamsIncludingDeleted(teamIds));
        Map<Long, String> employees = employeeIds.isEmpty() ? Collections.emptyMap()
                : toArchiveNameMap(archiveLookupMapper.selectSystemUsersIncludingDeleted(employeeIds));
        return new ClaimantLookup(workers, teams, employees);
    }

    public static ClaimantRef toRef(ErpFinReimburseDO row) {
        String type = row.getClaimantType();
        type = StrUtil.isBlank(type) ? ReimburseApplicantTypeEnum.OTHER.getType()
                : type.trim().toUpperCase();
        Long id = row.getClaimantId();
        if (id != null && id <= 0) {
            id = null;
        }
        boolean archiveReference = ReimburseApplicantTypeEnum.WORKER.getType().equals(type)
                || ReimburseApplicantTypeEnum.TEAM.getType().equals(type)
                || ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(type);
        if (!archiveReference) {
            id = null;
        }
        return new ClaimantRef(type, id, StrUtil.trimToNull(row.getClaimantName()));
    }

    public static String resolveDisplayName(ClaimantRef claimant, ClaimantLookup lookup,
                                            String emptyName) {
        String archiveName = null;
        if (claimant.id() != null && lookup != null) {
            if (ReimburseApplicantTypeEnum.WORKER.getType().equals(claimant.type())) {
                archiveName = lookup.workers().get(claimant.id());
            } else if (ReimburseApplicantTypeEnum.TEAM.getType().equals(claimant.type())) {
                archiveName = lookup.teams().get(claimant.id());
            } else if (ReimburseApplicantTypeEnum.EMPLOYEE.getType().equals(claimant.type())) {
                archiveName = lookup.employees().get(claimant.id());
            }
        }
        if (StrUtil.isNotBlank(archiveName)) {
            return archiveName.trim();
        }
        if (StrUtil.isNotBlank(claimant.fallbackName())) {
            return claimant.fallbackName();
        }
        return emptyName;
    }

    public static boolean sameClaimant(ErpFinReimburseDO first, ErpFinReimburseDO candidate) {
        if (!Objects.equals(first.getClaimantType(), candidate.getClaimantType())) {
            return false;
        }
        if (first.getClaimantId() != null || candidate.getClaimantId() != null) {
            return Objects.equals(first.getClaimantId(), candidate.getClaimantId());
        }
        return Objects.equals(StrUtil.trim(first.getClaimantName()),
                StrUtil.trim(candidate.getClaimantName()));
    }

    private static String resolveAndValidateArchiveName(String claimantType, Long claimantId,
                                                        String archiveName, String inputName) {
        if (StrUtil.isBlank(archiveName)) {
            return inputName;
        }
        String normalizedArchiveName = archiveName.trim();
        if (inputName == null) {
            return normalizedArchiveName;
        }
        if (!StrUtil.equals(inputName, normalizedArchiveName)) {
            throw exception(REIMBURSE_CLAIMANT_NAME_MISMATCH,
                    inputName, claimantType, claimantId, normalizedArchiveName);
        }
        return inputName;
    }

    private static List<Long> nonNullList(List<Long> ids) {
        return ids != null ? ids : Collections.emptyList();
    }

    private static Map<Long, String> toArchiveNameMap(
            List<ErpArchiveLookupMapper.ArchiveNameRow> rows) {
        if (CollUtil.isEmpty(rows)) {
            return Collections.emptyMap();
        }
        Map<Long, String> result = new LinkedHashMap<>(rows.size());
        for (ErpArchiveLookupMapper.ArchiveNameRow row : rows) {
            if (row != null && row.getId() != null && StrUtil.isNotBlank(row.getName())) {
                result.put(row.getId(), row.getName().trim());
            }
        }
        return result;
    }

    public record ResolvedClaimant(String type, Long id, String name) {
    }

    public record ClaimantRef(String type, Long id, String fallbackName) {
    }

    public record ClaimantKey(String type, Long id, String freeTextName) {

        public static ClaimantKey of(ClaimantRef claimant, String displayName) {
            if (claimant.id() != null) {
                return new ClaimantKey(claimant.type(), claimant.id(), null);
            }
            return new ClaimantKey(claimant.type(), null, displayName);
        }
    }

    public record ClaimantLookup(Map<Long, String> workers,
                                 Map<Long, String> teams,
                                 Map<Long, String> employees) {

        public static ClaimantLookup empty() {
            return new ClaimantLookup(Collections.emptyMap(), Collections.emptyMap(),
                    Collections.emptyMap());
        }
    }

}

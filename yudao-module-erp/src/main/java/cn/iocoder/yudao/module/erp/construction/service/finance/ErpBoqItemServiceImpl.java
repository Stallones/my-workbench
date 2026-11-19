package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpBoqItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.finance.ErpFinMeasurementItemMapper;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpContractMapper;
import cn.iocoder.yudao.module.erp.dal.redis.no.ErpNoRedisDAO;
import cn.iocoder.yudao.module.erp.construction.enums.BoqItemStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractPartyTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractStatusEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ContractTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.DocumentBizTypeConstants;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpDocumentEventService;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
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
 * erp BOQ 清单项 Service 实现类
 *
 * 合同条件：status=10、contract_type in (OWNER, SUPPLEMENT)、party_type=CUSTOMER、项目一致；
 * 同一合同下 item_code 唯一；仅启用的叶子项可计量；已计量行禁改编码/单价和禁删。
 */
@Service
@Validated
public class ErpBoqItemServiceImpl implements ErpBoqItemService {

    private static final int AMOUNT_SCALE = 6;
    private static final long ROOT_PARENT_ID = 0L;
    private static final int MAX_PARENT_DEPTH = 64;

    @Resource
    private ErpBoqItemMapper boqItemMapper;
    @Resource
    private ErpFinMeasurementItemMapper measurementItemMapper;
    @Resource
    private ErpContractMapper contractMapper;
    @Resource
    private ErpProjectService projectService;
    @Resource
    private ErpDocumentEventService documentEventService;
    @Resource
    private ErpNoRedisDAO noRedisDAO;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createBoqItem(BoqItemSaveReqVO createReqVO) {
        // 1. 校验字段、项目、合同条件、父项、清单编码唯一
        validateBoqItemFields(createReqVO);
        projectService.validateProjectExists(createReqVO.getProjectId());
        validateContractForBoq(createReqVO.getContractId(), createReqVO.getProjectId());
        validateParent(createReqVO.getContractId(), createReqVO.getParentId(), null,
                createReqVO.getStatus() != null
                        ? createReqVO.getStatus() : BoqItemStatusEnum.ENABLED.getStatus());
        validateItemCodeUnique(createReqVO.getContractId(), createReqVO.getItemCode(), null);
        // 2. 插入：内部号后端生成，忽略请求值；金额 = 数量 × 单价
        ErpBoqItemDO item = BeanUtils.toBean(createReqVO, ErpBoqItemDO.class);
        item.setNo(noRedisDAO.generate(ErpNoRedisDAO.BOQ_ITEM_NO_PREFIX));
        item.setParentId(normalizeParentId(createReqVO.getParentId()));
        item.setQuantity(normalize(createReqVO.getQuantity()));
        item.setUnitPrice(normalize(createReqVO.getUnitPrice()));
        item.setAmount(calculateAmount(item.getQuantity(), item.getUnitPrice()));
        item.setMeasuredQuantity(zero());
        item.setMeasuredAmount(zero());
        item.setStatus(createReqVO.getStatus() != null
                ? createReqVO.getStatus() : BoqItemStatusEnum.ENABLED.getStatus());
        item.setSort(createReqVO.getSort() != null ? createReqVO.getSort() : 0);
        boqItemMapper.insert(item);
        // 3. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.BOQ_ITEM, item.getId(), "CREATE",
                null, item.getStatus(), null, null, null);
        return item.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateBoqItem(BoqItemSaveReqVO updateReqVO) {
        // 1. 加锁校验存在
        ErpBoqItemDO oldItem = boqItemMapper.selectByIdForUpdate(updateReqVO.getId());
        if (oldItem == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        // 2. 存在子项时不允许变更合同/项目，避免子项跨合同成为孤儿
        if ((!Objects.equals(oldItem.getContractId(), updateReqVO.getContractId())
                || !Objects.equals(oldItem.getProjectId(), updateReqVO.getProjectId()))
                && boqItemMapper.selectCountByParentId(updateReqVO.getId()) > 0) {
            throw exception(BOQ_ITEM_CONTRACT_CHANGE_HAS_CHILDREN, updateReqVO.getId());
        }
        // 3. 校验字段、项目、合同条件、父项、清单编码唯一
        validateBoqItemFields(updateReqVO);
        projectService.validateProjectExists(updateReqVO.getProjectId());
        validateContractForBoq(updateReqVO.getContractId(), updateReqVO.getProjectId());
        validateParent(updateReqVO.getContractId(), updateReqVO.getParentId(), updateReqVO.getId(),
                updateReqVO.getStatus() != null ? updateReqVO.getStatus() : oldItem.getStatus());
        validateItemCodeUnique(updateReqVO.getContractId(), updateReqVO.getItemCode(), updateReqVO.getId());
        // 4. 已计量行：不能改编码/单价/合同/项目/父项，数量不得低于已计量
        validateMeasuredUpdate(oldItem, updateReqVO);
        // 5. 更新：编号不允许修改，置空后保留数据库原值
        ErpBoqItemDO updateObj = BeanUtils.toBean(updateReqVO, ErpBoqItemDO.class);
        updateObj.setNo(null);
        updateObj.setParentId(normalizeParentId(updateReqVO.getParentId()));
        updateObj.setQuantity(normalize(updateReqVO.getQuantity()));
        updateObj.setUnitPrice(normalize(updateReqVO.getUnitPrice()));
        updateObj.setAmount(calculateAmount(updateObj.getQuantity(), updateObj.getUnitPrice()));
        boqItemMapper.updateById(updateObj);
        // 6. 记录单据事件
        documentEventService.record(DocumentBizTypeConstants.BOQ_ITEM, updateReqVO.getId(), "UPDATE",
                oldItem.getStatus(), updateReqVO.getStatus() != null ? updateReqVO.getStatus() : oldItem.getStatus(),
                null, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBoqItem(Long id) {
        // 1. 加锁校验存在
        ErpBoqItemDO item = boqItemMapper.selectByIdForUpdate(id);
        if (item == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        // 2. 已计量不允许删除
        if (nullToZero(item.getMeasuredQuantity()).signum() > 0) {
            throw exception(BOQ_ITEM_DELETE_FAIL_MEASURED, id);
        }
        // 3. 被未作废计量单引用（含审定量为 0 的行）时拒绝，避免作废计量时 BOQ 行缺失导致整单卡死
        if (measurementItemMapper.selectCountActiveByBoqItemId(id) > 0) {
            throw exception(BOQ_ITEM_DELETE_FAIL_REFERENCED, id);
        }
        // 4. 有子项时拒绝，避免孤儿行
        if (boqItemMapper.selectCountByParentId(id) > 0) {
            throw exception(BOQ_ITEM_DELETE_FAIL_CHILDREN, id);
        }
        // 5. 逻辑删除
        boqItemMapper.deleteById(id);
        documentEventService.record(DocumentBizTypeConstants.BOQ_ITEM, id, "DELETE",
                item.getStatus(), null, null, null, null);
    }

    @Override
    public BoqItemRespVO getBoqItem(Long id) {
        return buildBoqItemRespVOList(Collections.singletonList(validateBoqItemExists(id))).get(0);
    }

    @Override
    public PageResult<BoqItemRespVO> getBoqItemPage(BoqItemPageReqVO pageReqVO) {
        PageResult<ErpBoqItemDO> pageResult = boqItemMapper.selectPage(pageReqVO);
        return new PageResult<>(buildBoqItemRespVOList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<BoqItemSimpleRespVO> getBoqItemListByContract(Long contractId, Boolean onlyLeaf, Integer status) {
        // 1. 查询合同下全部清单项（含父子）
        List<ErpBoqItemDO> allList = boqItemMapper.selectListByContractId(contractId);
        if (CollUtil.isEmpty(allList)) {
            return Collections.emptyList();
        }
        // 2. 叶子判定：没有被启用子项引用的行
        Set<Long> parentIds = convertSet(allList, item -> Objects.equals(item.getStatus(),
                BoqItemStatusEnum.ENABLED.getStatus()) ? item.getParentId() : null);
        // 3. 过滤叶子/状态并转换为精简 VO
        List<BoqItemSimpleRespVO> result = new ArrayList<>();
        for (ErpBoqItemDO item : allList) {
            if (Boolean.TRUE.equals(onlyLeaf) && parentIds.contains(item.getId())) {
                continue;
            }
            if (status != null && !Objects.equals(status, item.getStatus())) {
                continue;
            }
            BoqItemSimpleRespVO vo = BeanUtils.toBean(item, BoqItemSimpleRespVO.class);
            vo.setRemainingQuantity(calculateRemaining(item));
            result.add(vo);
        }
        return result;
    }

    @Override
    public ErpBoqItemDO validateBoqItemExists(Long id) {
        ErpBoqItemDO item = boqItemMapper.selectById(id);
        if (item == null) {
            throw exception(BOQ_ITEM_NOT_EXISTS);
        }
        return item;
    }

    @Override
    public ErpBoqItemDO validateBoqItemMeasurable(Long id, Long contractId, Long projectId) {
        // 1. 存在性
        ErpBoqItemDO item = validateBoqItemExists(id);
        // 2. 必须启用
        if (!Objects.equals(item.getStatus(), BoqItemStatusEnum.ENABLED.getStatus())) {
            throw exception(BOQ_ITEM_LEAF_REQUIRED, id);
        }
        // 3. 必须属于同一合同、同一项目
        if (!Objects.equals(item.getContractId(), contractId) || !Objects.equals(item.getProjectId(), projectId)) {
            throw exception(BOQ_ITEM_CONTRACT_INVALID, contractId);
        }
        // 4. 必须是叶子（无启用子项）
        if (boqItemMapper.selectCountByParentIdAndStatus(id, BoqItemStatusEnum.ENABLED.getStatus()) > 0) {
            throw exception(BOQ_ITEM_LEAF_REQUIRED, id);
        }
        return item;
    }

    @Override
    public List<ErpBoqItemDO> getBoqItemListForUpdate(Collection<Long> ids) {
        return boqItemMapper.selectListByIdsForUpdate(ids);
    }

    private void validateBoqItemFields(BoqItemSaveReqVO reqVO) {
        // 1. 状态
        if (reqVO.getStatus() != null && !BoqItemStatusEnum.isValid(reqVO.getStatus())) {
            throw exception(BOQ_ITEM_STATUS_INVALID, reqVO.getStatus());
        }
        // 2. 数量、单价非负
        if (reqVO.getQuantity() == null || reqVO.getQuantity().signum() < 0
                || reqVO.getUnitPrice() == null || reqVO.getUnitPrice().signum() < 0) {
            throw exception(BOQ_ITEM_AMOUNT_INVALID);
        }
    }

    private void validateContractForBoq(Long contractId, Long projectId) {
        ErpContractDO contract = contractMapper.selectById(contractId);
        boolean valid = contract != null
                && Objects.equals(contract.getStatus(), ContractStatusEnum.EFFECTIVE.getStatus())
                && (ContractTypeEnum.OWNER.getType().equals(contract.getContractType())
                || ContractTypeEnum.SUPPLEMENT.getType().equals(contract.getContractType()))
                && ContractPartyTypeEnum.CUSTOMER.getPartyType().equals(contract.getPartyType())
                && Objects.equals(contract.getProjectId(), projectId);
        if (!valid) {
            throw exception(BOQ_ITEM_CONTRACT_INVALID, contractId);
        }
    }

    private void validateParent(Long contractId, Long parentIdRaw, Long selfId, Integer effectiveStatus) {
        long parentId = normalizeParentId(parentIdRaw);
        if (parentId == ROOT_PARENT_ID) {
            return;
        }
        // 不能以自身作为父项
        if (selfId != null && parentId == selfId) {
            throw exception(BOQ_ITEM_PARENT_INVALID, parentId);
        }
        // 父项必须存在且属于同一合同
        ErpBoqItemDO parent = boqItemMapper.selectById(parentId);
        if (parent == null || !Objects.equals(parent.getContractId(), contractId)) {
            throw exception(BOQ_ITEM_PARENT_INVALID, parentId);
        }
        // 父项已有审定量时不允许挂启用子项，避免已计量叶子变为非叶子
        if (Objects.equals(effectiveStatus, BoqItemStatusEnum.ENABLED.getStatus())
                && nullToZero(parent.getMeasuredQuantity()).signum() > 0) {
            throw exception(BOQ_ITEM_PARENT_MEASURED, parentId);
        }
        // 防止环：沿父链向上，遇到自身即拒绝
        ErpBoqItemDO cursor = parent;
        for (int depth = 0; depth < MAX_PARENT_DEPTH; depth++) {
            Long cursorParentId = cursor.getParentId();
            if (cursorParentId == null || cursorParentId == ROOT_PARENT_ID) {
                break;
            }
            if (selfId != null && cursorParentId.equals(selfId)) {
                throw exception(BOQ_ITEM_PARENT_INVALID, parentId);
            }
            cursor = boqItemMapper.selectById(cursorParentId);
            if (cursor == null) {
                break;
            }
        }
    }

    private void validateItemCodeUnique(Long contractId, String itemCode, Long excludeId) {
        if (boqItemMapper.selectCountByContractIdAndItemCode(contractId, itemCode, excludeId) > 0) {
            throw exception(BOQ_ITEM_ITEM_CODE_EXISTS, contractId, itemCode);
        }
    }

    private void validateMeasuredUpdate(ErpBoqItemDO oldItem, BoqItemSaveReqVO reqVO) {
        BigDecimal measuredQuantity = nullToZero(oldItem.getMeasuredQuantity());
        if (measuredQuantity.signum() <= 0) {
            return;
        }
        boolean changed = !Objects.equals(oldItem.getItemCode(), reqVO.getItemCode())
                || nullToZero(oldItem.getUnitPrice()).compareTo(nullToZero(reqVO.getUnitPrice())) != 0
                || nullToZero(reqVO.getQuantity()).compareTo(measuredQuantity) < 0
                || !Objects.equals(oldItem.getContractId(), reqVO.getContractId())
                || !Objects.equals(oldItem.getProjectId(), reqVO.getProjectId())
                || !Objects.equals(normalizeParentId(oldItem.getParentId()), normalizeParentId(reqVO.getParentId()));
        if (changed) {
            throw exception(BOQ_ITEM_UPDATE_FAIL_MEASURED, reqVO.getId());
        }
    }

    /**
     * 将清单项 DO 列表转换为 VO，并批量填充项目名称、合同名称、剩余数量
     */
    private List<BoqItemRespVO> buildBoqItemRespVOList(List<ErpBoqItemDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, ErpProjectDO> projectMap = convertMap(
                projectService.getProjectList(convertSet(list, ErpBoqItemDO::getProjectId)),
                ErpProjectDO::getId);
        Map<Long, ErpContractDO> contractMap = convertMap(
                contractMapper.selectByIds(convertSet(list, ErpBoqItemDO::getContractId)),
                ErpContractDO::getId);
        Map<Long, ErpBoqItemDO> itemMap = convertMap(list, ErpBoqItemDO::getId);
        return BeanUtils.toBean(list, BoqItemRespVO.class, vo -> {
            ErpProjectDO project = projectMap.get(vo.getProjectId());
            if (project != null) {
                vo.setProjectName(project.getName());
            }
            ErpContractDO contract = contractMap.get(vo.getContractId());
            if (contract != null) {
                vo.setContractName(contract.getName());
            }
            vo.setRemainingQuantity(calculateRemaining(itemMap.get(vo.getId())));
        });
    }

    private static BigDecimal calculateRemaining(ErpBoqItemDO item) {
        if (item == null) {
            return zero();
        }
        return normalize(nullToZero(item.getQuantity()).subtract(nullToZero(item.getMeasuredQuantity())));
    }

    private static BigDecimal calculateAmount(BigDecimal quantity, BigDecimal unitPrice) {
        return normalize(nullToZero(quantity).multiply(nullToZero(unitPrice)));
    }

    private static BigDecimal normalize(BigDecimal value) {
        return nullToZero(value).setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(AMOUNT_SCALE, RoundingMode.HALF_UP);
    }

    private static Long normalizeParentId(Long parentId) {
        return parentId != null ? parentId : ROOT_PARENT_ID;
    }

    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

}

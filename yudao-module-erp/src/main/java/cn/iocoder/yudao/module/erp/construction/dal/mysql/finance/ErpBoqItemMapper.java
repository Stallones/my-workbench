package cn.iocoder.yudao.module.erp.construction.dal.mysql.finance;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.boq.BoqItemPageReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpBoqItemDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * erp BOQ 清单项 Mapper
 */
@Mapper
public interface ErpBoqItemMapper extends BaseMapperX<ErpBoqItemDO> {

    default PageResult<ErpBoqItemDO> selectPage(BoqItemPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ErpBoqItemDO>()
                .eqIfPresent(ErpBoqItemDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ErpBoqItemDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ErpBoqItemDO::getItemType, reqVO.getItemType())
                .eqIfPresent(ErpBoqItemDO::getMaterialSource, reqVO.getMaterialSource())
                .eqIfPresent(ErpBoqItemDO::getCategory, reqVO.getCategory())
                .likeIfPresent(ErpBoqItemDO::getItemCode, reqVO.getItemCode())
                .likeIfPresent(ErpBoqItemDO::getItemName, reqVO.getItemName())
                .likeIfPresent(ErpBoqItemDO::getMaterial, reqVO.getMaterial())
                .and(reqVO.getKeyword() != null && !reqVO.getKeyword().isBlank(),
                        w -> w.like(ErpBoqItemDO::getItemCode, reqVO.getKeyword().trim())
                                .or().like(ErpBoqItemDO::getItemName, reqVO.getKeyword().trim())
                                .or().like(ErpBoqItemDO::getSpec, reqVO.getKeyword().trim()))
                .eqIfPresent(ErpBoqItemDO::getStatus, reqVO.getStatus())
                // 分类按字典顺序（低压→中压→非金属→电气仪表→其他→设备），再按导入行序、编号升序；
                // 分页必须由数据库排序，才能保证跨页顺序与 Excel 一致。SQL 为静态常量，无注入风险。
                .last("ORDER BY CASE category" +
                        " WHEN 'LOW_PRESSURE' THEN 0" +
                        " WHEN 'MID_PRESSURE' THEN 1" +
                        " WHEN 'NON_METAL' THEN 2" +
                        " WHEN 'ELECTRIC_INSTRUMENT' THEN 3" +
                        " WHEN 'OTHER' THEN 4" +
                        " WHEN 'EQUIPMENT' THEN 5" +
                        " ELSE 6 END ASC, sort ASC, id ASC"));
    }

    default ErpBoqItemDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpBoqItemDO::getId, id);
    }

    /**
     * 查询项目级 MATERIAL 清单项：按名称 + 规格（空值等价 ""）+ 单位匹配启用项。
     * 供采购订单手填辅材时自动复用/创建项目库存维度。
     */
    default ErpBoqItemDO selectProjectMaterialItem(Long projectId, String itemName, String spec, String unit) {
        return selectOne(new LambdaQueryWrapperX<ErpBoqItemDO>()
                .eq(ErpBoqItemDO::getProjectId, projectId)
                .eq(ErpBoqItemDO::getContractId, 0L)
                .eq(ErpBoqItemDO::getItemType, "MATERIAL")
                .eq(ErpBoqItemDO::getItemName, itemName)
                .apply("COALESCE(spec, '') = {0}", spec)
                .eq(ErpBoqItemDO::getUnit, unit)
                .eq(ErpBoqItemDO::getStatus, 0)
                .last("LIMIT 1"));
    }

    /**
     * 查询合同下全部清单项（含父子），按排序、编号升序
     *
     * @param contractId 合同编号
     * @return 清单项列表
     */
    default List<ErpBoqItemDO> selectListByContractId(Long contractId) {
        return selectList(new LambdaQueryWrapperX<ErpBoqItemDO>()
                .eq(ErpBoqItemDO::getContractId, contractId)
                .orderByAsc(ErpBoqItemDO::getSort)
                .orderByAsc(ErpBoqItemDO::getId));
    }

    /**
     * 统计项目 + 合同下清单编码数量；MATERIAL 项目级 contractId=0 时等价于项目内唯一
     *
     * @param projectId  项目编号
     * @param contractId 合同编号
     * @param itemCode   清单编码
     * @param excludeId  排除的清单项编号，可为空
     * @return 数量
     */
    default Long selectCountByProjectIdAndContractIdAndItemCode(Long projectId, Long contractId,
                                                                 String itemCode, Long excludeId) {
        return selectCount(new LambdaQueryWrapper<ErpBoqItemDO>()
                .eq(ErpBoqItemDO::getProjectId, projectId)
                .eq(ErpBoqItemDO::getContractId, contractId)
                .eq(ErpBoqItemDO::getItemCode, itemCode)
                .ne(excludeId != null, ErpBoqItemDO::getId, excludeId));
    }

    /**
     * 按项目 + 物料来源 + 关键字筛选 BOQ 编号，供项目库存分页/汇总使用。
     */
    default List<ErpBoqItemDO> selectListByMaterialFilter(Long projectId, String materialSource, String keyword) {
        String trimmed = keyword != null ? keyword.trim() : null;
        return selectList(new LambdaQueryWrapperX<ErpBoqItemDO>()
                .eqIfPresent(ErpBoqItemDO::getProjectId, projectId)
                .eqIfPresent(ErpBoqItemDO::getMaterialSource, materialSource)
                .and(trimmed != null && !trimmed.isEmpty(),
                        w -> w.like(ErpBoqItemDO::getItemCode, trimmed)
                                .or().like(ErpBoqItemDO::getItemName, trimmed)
                                .or().like(ErpBoqItemDO::getSpec, trimmed)));
    }

    /**
     * 查询项目下指定类型的清单项，供采购/消耗选择器使用
     */
    default List<ErpBoqItemDO> selectListByProjectIdAndItemType(Long projectId, String itemType, Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpBoqItemDO>()
                .eq(ErpBoqItemDO::getProjectId, projectId)
                .eq(ErpBoqItemDO::getItemType, itemType)
                .eqIfPresent(ErpBoqItemDO::getStatus, status)
                .orderByAsc(ErpBoqItemDO::getSort)
                .orderByAsc(ErpBoqItemDO::getId));
    }

    /**
     * 查询项目下指定状态的清单项，供 A/B 料选品接口使用
     */
    default List<ErpBoqItemDO> selectListByProjectIdAndStatus(Long projectId, Integer status) {
        return selectList(new LambdaQueryWrapperX<ErpBoqItemDO>()
                .eq(ErpBoqItemDO::getProjectId, projectId)
                .eqIfPresent(ErpBoqItemDO::getStatus, status)
                .orderByAsc(ErpBoqItemDO::getSort)
                .orderByAsc(ErpBoqItemDO::getId));
    }

    default Long selectCountByParentId(Long parentId) {
        return selectCount(ErpBoqItemDO::getParentId, parentId);
    }

    default Long selectCountByParentIdAndStatus(Long parentId, Integer status) {
        return selectCount(new LambdaQueryWrapper<ErpBoqItemDO>()
                .eq(ErpBoqItemDO::getParentId, parentId)
                .eq(ErpBoqItemDO::getStatus, status));
    }

    /**
     * 按 id 升序锁定 BOQ 行，供计量审定/作废使用，避免死锁
     *
     * @param ids 清单项编号集合
     * @return 清单项列表
     */
    default List<ErpBoqItemDO> selectListByIdsForUpdate(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return selectListForUpdate(new LambdaQueryWrapper<ErpBoqItemDO>()
                .in(ErpBoqItemDO::getId, ids)
                .orderByAsc(ErpBoqItemDO::getId));
    }

}

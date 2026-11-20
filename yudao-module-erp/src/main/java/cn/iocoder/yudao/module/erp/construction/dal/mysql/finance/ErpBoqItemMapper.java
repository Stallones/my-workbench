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
                .likeIfPresent(ErpBoqItemDO::getItemCode, reqVO.getItemCode())
                .likeIfPresent(ErpBoqItemDO::getItemName, reqVO.getItemName())
                .eqIfPresent(ErpBoqItemDO::getStatus, reqVO.getStatus())
                .orderByAsc(ErpBoqItemDO::getSort)
                .orderByAsc(ErpBoqItemDO::getId));
    }

    default ErpBoqItemDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ErpBoqItemDO::getId, id);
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

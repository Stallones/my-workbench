package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodePageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodeRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.finance.vo.costcode.CostCodeSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpFinCostCodeDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * erp 成本科目 Service 接口
 */
public interface ErpCostCodeService {

    /**
     * 创建成本科目
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createCostCode(@Valid CostCodeSaveReqVO createReqVO);

    /**
     * 更新成本科目
     *
     * @param updateReqVO 更新信息
     */
    void updateCostCode(@Valid CostCodeSaveReqVO updateReqVO);

    /**
     * 删除成本科目
     *
     * 存在子科目或已被项目成本引用时不允许删除
     *
     * @param id 编号
     */
    void deleteCostCode(Long id);

    /**
     * 校验成本科目存在
     *
     * @param id 编号
     * @return 成本科目
     */
    ErpFinCostCodeDO validateCostCodeExists(Long id);

    /**
     * 获得成本科目列表
     *
     * @param ids 编号数组
     * @return 成本科目列表
     */
    List<ErpFinCostCodeDO> getCostCodeList(Collection<Long> ids);

    /**
     * 获得指定状态的成本科目列表
     *
     * @param status 状态
     * @return 成本科目列表
     */
    List<ErpFinCostCodeDO> getCostCodeListByStatus(Integer status);

    /**
     * 获得成本科目分页
     *
     * @param pageReqVO 分页查询
     * @return 成本科目分页
     */
    PageResult<CostCodeRespVO> getCostCodePage(CostCodePageReqVO pageReqVO);

}

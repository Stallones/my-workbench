package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.project.vo.contract.ContractSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * erp 合同 Service 接口
 */
public interface ErpContractService {

    /**
     * 创建合同
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createContract(@Valid ContractSaveReqVO createReqVO);

    /**
     * 更新合同
     *
     * @param updateReqVO 更新信息
     */
    void updateContract(@Valid ContractSaveReqVO updateReqVO);

    /**
     * 删除合同
     *
     * @param id 编号
     */
    void deleteContract(Long id);

    /**
     * 校验合同存在
     *
     * @param id 编号
     * @return 合同
     */
    ErpContractDO validateContractExists(Long id);

    /**
     * 获得合同
     *
     * @param id 编号
     * @return 合同
     */
    ContractRespVO getContractVO(Long id);

    /**
     * 获得项目下的合同列表
     *
     * @param projectId 项目编号
     * @return 合同列表
     */
    List<ContractRespVO> getContractListByProjectId(Long projectId);

    /**
     * 获得合同精简列表
     *
     * @param projectId 项目编号，可为空
     * @return 合同精简列表
     */
    List<ErpContractDO> getContractSimpleList(Long projectId);

    /**
     * 获得合同分页
     *
     * @param pageReqVO 分页查询
     * @return 合同分页
     */
    PageResult<ContractRespVO> getContractPage(ContractPageReqVO pageReqVO);

}

package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaSaveReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.quota.EngQuotaSimpleRespVO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.engineering.ErpEngQuotaDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * erp 企业/清单外定额库 Service 接口
 */
public interface ErpEngQuotaService {

    Long createQuota(@Valid EngQuotaSaveReqVO createReqVO);

    void updateQuota(@Valid EngQuotaSaveReqVO updateReqVO);

    void updateQuotaStatus(Long id, Integer status);

    void deleteQuota(Long id);

    ErpEngQuotaDO validateQuotaExists(Long id);

    /**
     * 校验定额存在且启用
     */
    ErpEngQuotaDO validateQuotaEnabled(Long id);

    ErpEngQuotaDO getQuotaDO(Long id);

    List<ErpEngQuotaDO> getQuotaList(Collection<Long> ids);

    Map<Long, ErpEngQuotaDO> getQuotaMap(Collection<Long> ids);

    EngQuotaRespVO getQuota(Long id);

    PageResult<EngQuotaRespVO> getQuotaPage(EngQuotaPageReqVO pageReqVO);

    List<EngQuotaSimpleRespVO> getQuotaSimpleList();

}

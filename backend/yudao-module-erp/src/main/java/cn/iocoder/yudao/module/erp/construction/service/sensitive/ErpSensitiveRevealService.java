package cn.iocoder.yudao.module.erp.construction.service.sensitive;

import cn.iocoder.yudao.module.erp.construction.controller.admin.sensitive.vo.SensitiveRevealReqVO;

/**
 * ERP 敏感字段按需揭盲 Service
 */
public interface ErpSensitiveRevealService {

    /**
     * 按业务类型、记录编号与字段名按需返回明文（含权限校验与审计日志）
     *
     * @param reqVO 请求参数
     * @return 明文值，记录不存在或字段为空时返回 null
     */
    String reveal(SensitiveRevealReqVO reqVO);

}

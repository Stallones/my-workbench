package cn.iocoder.yudao.module.erp.construction.service.engineering;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogDefaultsRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogMaterialPullRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogPageReqVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogRespVO;
import cn.iocoder.yudao.module.erp.construction.controller.admin.engineering.vo.constructionlog.ConstructionLogSaveReqVO;
import jakarta.validation.Valid;

import java.time.LocalDate;

/**
 * 施工日志 Service 接口
 */
public interface ErpConstructionLogService {

    /**
     * 获取新建施工日志的默认带出值（版号、工程名称、施工单位及当日/累计甲供入库材料）
     */
    ConstructionLogDefaultsRespVO getDefaults(Long projectId, LocalDate logDate);

    /**
     * 拉取指定项目截至指定日期的甲供入库材料（用于刷新快照）
     */
    ConstructionLogMaterialPullRespVO pullMaterials(Long projectId, LocalDate logDate);

    /**
     * 创建施工日志
     */
    Long createConstructionLog(@Valid ConstructionLogSaveReqVO createReqVO);

    /**
     * 更新施工日志
     */
    void updateConstructionLog(@Valid ConstructionLogSaveReqVO updateReqVO);

    /**
     * 删除施工日志
     */
    void deleteConstructionLog(Long id);

    /**
     * 获取施工日志详情（含材料汇总快照）
     */
    ConstructionLogRespVO getConstructionLog(Long id);

    /**
     * 获取施工日志分页列表
     */
    PageResult<ConstructionLogRespVO> getConstructionLogPage(ConstructionLogPageReqVO pageReqVO);

}

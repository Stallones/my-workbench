package cn.iocoder.yudao.module.erp.construction.service.project;

/**
 * erp 单据事件 Service 接口
 */
public interface ErpDocumentEventService {

    /**
     * 记录一条单据事件
     *
     * @param bizType        业务类型
     * @param bizId          业务编号
     * @param action         操作动作
     * @param fromStatus     变更前状态
     * @param toStatus       变更后状态
     * @param operatorUserId 操作人用户编号；为空时取当前登录用户
     * @param comment        操作意见
     * @param snapshot       快照，JSON 字符串
     * @return 事件编号
     */
    Long record(String bizType, Long bizId, String action, Integer fromStatus, Integer toStatus,
                Long operatorUserId, String comment, String snapshot);

}

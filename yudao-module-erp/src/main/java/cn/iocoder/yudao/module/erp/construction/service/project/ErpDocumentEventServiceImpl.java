package cn.iocoder.yudao.module.erp.construction.service.project;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpDocumentEventDO;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.project.ErpDocumentEventMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;

/**
 * erp 单据事件 Service 实现类
 */
@Service
@Validated
public class ErpDocumentEventServiceImpl implements ErpDocumentEventService {

    @Resource
    private ErpDocumentEventMapper documentEventMapper;

    @Override
    public Long record(String bizType, Long bizId, String action, Integer fromStatus, Integer toStatus,
                       Long operatorUserId, String comment, String snapshot) {
        ErpDocumentEventDO event = ErpDocumentEventDO.builder()
                .bizType(bizType)
                .bizId(bizId)
                .action(action)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .operatorUserId(operatorUserId != null ? operatorUserId : SecurityFrameworkUtils.getLoginUserId())
                .eventTime(LocalDateTime.now())
                .comment(comment)
                .snapshot(snapshot)
                .build();
        documentEventMapper.insert(event);
        return event.getId();
    }

}

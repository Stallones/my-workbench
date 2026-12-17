package cn.iocoder.yudao.module.erp.construction.service.common;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpArchiveLookupMapper;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ERP 确认人统一读写支持。
 */
@Component
public class ErpConfirmUserSupport {

    private final ErpArchiveLookupMapper archiveLookupMapper;

    public ErpConfirmUserSupport(ErpArchiveLookupMapper archiveLookupMapper) {
        this.archiveLookupMapper = archiveLookupMapper;
    }

    public ConfirmStamp currentStamp() {
        return new ConfirmStamp(
                SecurityFrameworkUtils.getLoginUserId(),
                StrUtil.blankToDefault(SecurityFrameworkUtils.getLoginUserNickname(), ""),
                LocalDateTime.now());
    }

    public Map<Long, String> resolveUserNicknameMap(Collection<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyMap();
        }
        List<ErpArchiveLookupMapper.ArchiveNameRow> users =
                archiveLookupMapper.selectSystemUsersIncludingDeleted(userIds);
        if (CollUtil.isEmpty(users)) {
            return Collections.emptyMap();
        }
        Map<Long, String> result = new LinkedHashMap<>(users.size());
        for (ErpArchiveLookupMapper.ArchiveNameRow user : users) {
            if (user.getId() != null && StrUtil.isNotBlank(user.getName())) {
                result.put(user.getId(), user.getName());
            }
        }
        return result;
    }

    public String resolveDisplayConfirmedBy(Long confirmUserId, String storedConfirmedBy,
                                            Map<Long, String> nicknameMap) {
        if (confirmUserId != null && nicknameMap != null) {
            String currentNickname = nicknameMap.get(confirmUserId);
            if (StrUtil.isNotBlank(currentNickname)) {
                return currentNickname;
            }
        }
        return storedConfirmedBy;
    }

    public record ConfirmStamp(Long userId, String nickname, LocalDateTime confirmTime) {
    }

}

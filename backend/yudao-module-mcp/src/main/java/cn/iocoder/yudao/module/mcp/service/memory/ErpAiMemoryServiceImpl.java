package cn.iocoder.yudao.module.mcp.service.memory;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpProjectDO;
import cn.iocoder.yudao.module.erp.construction.enums.ProjectStatusEnum;
import cn.iocoder.yudao.module.erp.construction.service.project.ErpProjectService;
import cn.iocoder.yudao.module.mcp.controller.admin.memory.vo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * ERP AI 项目记忆 Service 实现类
 */
@Service
@RequiredArgsConstructor
public class ErpAiMemoryServiceImpl implements ErpAiMemoryService {

    private final MemoryMarkdownEngine engine;
    private final ErpProjectService erpProjectService;

    @Override
    public List<AiMemoryScopeRespVO> listScopes() {
        List<AiMemoryScopeRespVO> scopes = new ArrayList<>();
        MemoryMarkdownEngine.MemoryStats globalStats = engine.probeStats(MemoryMarkdownEngine.SCOPE_GLOBAL);
        scopes.add(AiMemoryScopeRespVO.builder()
                .scope(MemoryMarkdownEngine.SCOPE_GLOBAL)
                .label("全局记忆（跨项目通用）")
                .exists(globalStats.exists())
                .itemCount(globalStats.itemCount())
                .lastModifiedTime(globalStats.lastModifiedTime())
                .build());

        List<ErpProjectDO> projects = erpProjectService.getProjectSimpleList();
        for (ErpProjectDO project : projects) {
            if (Objects.equals(project.getStatus(), ProjectStatusEnum.CLOSED.getStatus())) {
                continue;
            }
            String scope = "project-" + project.getId();
            MemoryMarkdownEngine.MemoryStats stats = engine.probeStats(scope);
            scopes.add(AiMemoryScopeRespVO.builder()
                    .scope(scope)
                    .label(project.getName())
                    .projectId(project.getId())
                    .projectNo(project.getNo())
                    .exists(stats.exists())
                    .itemCount(stats.itemCount())
                    .lastModifiedTime(stats.lastModifiedTime())
                    .build());
        }
        return scopes;
    }

    @Override
    public AiMemoryContentRespVO getContent(String scope) {
        String title = resolveScopeTitle(scope);
        return toRespVO(engine.read(scope, title));
    }

    @Override
    public AiMemoryContentRespVO saveContent(AiMemorySaveReqVO reqVO) {
        String actor = resolveActorName();
        return toRespVO(engine.saveRaw(reqVO.getScope(), reqVO.getRawContent(), actor));
    }

    @Override
    public AiMemoryContentRespVO upsertEntry(String scope, int section, String key, Map<String, String> fields) {
        String title = resolveScopeTitle(scope);
        String actor = resolveActorName();
        return toRespVO(engine.upsert(scope, title, section, key, fields, actor));
    }

    @Override
    public List<AiMemoryHistoryRespVO> listHistory(String scope) {
        return engine.listHistory(scope).stream()
                .map(s -> AiMemoryHistoryRespVO.builder()
                        .fileName(s.getFileName())
                        .sizeBytes(s.getSizeBytes())
                        .createTime(s.getCreateTime())
                        .build())
                .toList();
    }

    @Override
    public String getHistoryContent(String scope, String file) {
        return engine.readHistoryContent(scope, file);
    }

    @Override
    public AiMemoryContentRespVO rollback(AiMemoryRollbackReqVO reqVO) {
        String actor = resolveActorName();
        return toRespVO(engine.rollback(reqVO.getScope(), reqVO.getFile(), actor));
    }

    private String resolveScopeTitle(String scope) {
        engine.validateScope(scope);
        String trimmed = scope.trim();
        if (MemoryMarkdownEngine.SCOPE_GLOBAL.equals(trimmed)) {
            return "全局记忆";
        }
        Long projectId = Long.valueOf(trimmed.substring("project-".length()));
        List<ErpProjectDO> list = erpProjectService.getProjectList(List.of(projectId));
        return list.isEmpty() ? trimmed : list.get(0).getName();
    }

    private String resolveActorName() {
        String nickname = SecurityFrameworkUtils.getLoginUserNickname();
        if (StrUtil.isNotBlank(nickname)) {
            return nickname;
        }
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return userId != null ? "u" + userId : "admin";
    }

    private AiMemoryContentRespVO toRespVO(MemoryMarkdownEngine.MemoryDocument doc) {
        return AiMemoryContentRespVO.builder()
                .scope(doc.getScope())
                .title(doc.getTitle())
                .lastUpdated(doc.getLastUpdated())
                .updatedBy(doc.getUpdatedBy())
                .exists(doc.isExists())
                .rawContent(doc.getRawContent())
                .section1Rows(doc.getSection1Rows())
                .section2Rows(doc.getSection2Rows())
                .section3Rows(doc.getSection3Rows())
                .section4Rules(doc.getSection4Rules())
                .build();
    }

}

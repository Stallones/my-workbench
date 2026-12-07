package cn.iocoder.yudao.module.mcp.service.memory;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mcp.enums.McpErrorCodeConstants;
import cn.iocoder.yudao.module.mcp.framework.config.McpServerProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemoryMarkdownEngineTest {

    @TempDir
    Path tempDir;

    private MemoryMarkdownEngine engine;

    @BeforeEach
    void setUp() {
        McpServerProperties props = new McpServerProperties();
        props.setMemoryDir(tempDir.toString());
        props.setMemoryMaxHistory(50);
        engine = new MemoryMarkdownEngine(props);
    }

    @Test
    void readInitialTemplate_returnsFourSectionsWithoutPersisting() {
        MemoryMarkdownEngine.MemoryDocument doc = engine.read("project-1024", "东区市政改造");
        assertThat(doc.isExists()).isFalse();
        assertThat(doc.getRawContent()).contains("## 1. 人员与班组映射");
        assertThat(doc.getRawContent()).contains("## 2. 供应商与物料目录映射");
        assertThat(doc.getRawContent()).contains("## 3. 计价清单与合同清单映射");
        assertThat(doc.getRawContent()).contains("## 4. 业务规则与习惯");
    }

    @Test
    void upsertMultipleSections_preservesAllRowsAndCreatesHistoryRollback() {
        String scope = "project-1024";
        engine.upsert(scope, "东区市政改造", 1, "老王",
                Map.of("type", "WORKER", "targetId", "1024", "standardName", "王建国", "remark", "模板工"), "ai-gateway");
        engine.upsert(scope, "东区市政改造", 2, "12#铁丝",
                Map.of("type", "CATALOG", "targetId", "88", "standardName", "镀锌铁丝 DN12", "remark", "1捆=25kg"), "ai-gateway");
        engine.upsert(scope, "东区市政改造", 3, "室外穿线",
                Map.of("type", "PRICING_ITEM", "targetId", "305", "standardName", "0304-012 室外照明穿线管敷设", "remark", "m"), "ai-gateway");
        engine.upsert(scope, "东区市政改造", 4, "[报销] 柴油",
                Map.of("category", "报销", "rule", "刘工买柴油默认归类 FUEL"), "ai-gateway");
        engine.upsert(scope, "东区市政改造", 4, "[采购] 顺达五金",
                Map.of("category", "采购", "rule", "顺达五金送货单未注明税率时按 NONE"), "ai-gateway");

        // 更新第 1 节同名 key，不应丢弃其他节和其他行
        MemoryMarkdownEngine.MemoryDocument updated = engine.upsert(scope, "东区市政改造", 1, "老王",
                Map.of("type", "WORKER", "targetId", "1024", "standardName", "王建国", "remark", "模板工，加班1.5倍"), "admin");

        assertThat(updated.getSection1Rows()).hasSize(1);
        assertThat(updated.getSection1Rows().get(0).getRemark()).isEqualTo("模板工，加班1.5倍");
        assertThat(updated.getSection2Rows()).hasSize(1);
        assertThat(updated.getSection2Rows().get(0).getKey()).isEqualTo("12#铁丝");
        assertThat(updated.getSection3Rows()).hasSize(1);
        assertThat(updated.getSection3Rows().get(0).getKey()).isEqualTo("室外穿线");
        assertThat(updated.getSection4Rules()).hasSize(2);

        // 历史快照验证（5 次覆盖前快照）
        List<MemoryMarkdownEngine.SnapshotInfo> history = engine.listHistory(scope);
        assertThat(history).hasSize(5);

        // 回滚到最早期仅含 1 条老王（模板工）且无第 2~4 节数据的快照
        String earliestSnapshot = history.get(history.size() - 1).getFileName();
        MemoryMarkdownEngine.MemoryDocument rolledBack = engine.rollback(scope, earliestSnapshot, "admin");
        assertThat(rolledBack.getSection1Rows()).hasSize(1);
        assertThat(rolledBack.getSection1Rows().get(0).getRemark()).isEqualTo("模板工");
        assertThat(rolledBack.getSection2Rows()).isEmpty();
        // 回滚前也会生成一份快照
        assertThat(engine.listHistory(scope)).hasSize(6);
    }

    @Test
    void invalidScopeOrSnapshot_throwsException() {
        assertThatThrownBy(() -> engine.read("../etc", "x"))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_MEMORY_SCOPE_INVALID.getCode());

        assertThatThrownBy(() -> engine.readHistoryContent("global", "../secret.md"))
                .isInstanceOf(ServiceException.class)
                .extracting("code")
                .isEqualTo(McpErrorCodeConstants.AI_MEMORY_SNAPSHOT_NOT_EXISTS.getCode());
    }

}

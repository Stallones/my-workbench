package cn.iocoder.yudao.module.erp.integration;

import cn.iocoder.yudao.module.erp.construction.dal.mysql.common.ErpMasterDataReferenceMapper;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * P0 批次真实 PostgreSQL 集成测试。
 *
 * <p>不启动 Spring 容器，直连本地 PostgreSQL，在独立 schema 中复刻 V26/V33/V35/V37
 * 的表级 CHECK 与局部唯一索引，验证：
 * <ul>
 *   <li>库存批次来源局部唯一索引在反审核关闭批次后释放（审核→反审核→重审）；</li>
 *   <li>成本反冲局部唯一索引与「排除已反冲」查询口径；</li>
 *   <li>机械 LEASED→OWNED 必须原子清空供应商；</li>
 *   <li>月结负应付、台班唯一占用被数据库拦截；</li>
 *   <li>月度计量四分类恒等 CHECK 覆盖逻辑删除行，V37 回填必须全表执行。</li>
 *   <li>V71 唯一证据回填、active_ref 复合外键、草稿主子软删与七类引用计数。</li>
 * </ul>
 *
 * <p>连接参数：{@code IT_DB_URL} / {@code IT_DB_USERNAME} / {@code IT_DB_PASSWORD}
 * （密码也兼容 {@code DB_PASSWORD}）。本地无数据库时整类跳过。
 */
class ErpP0PostgresIntegrationTest {

    private static final String DEFAULT_URL = "jdbc:postgresql://127.0.0.1:5433/my-workbench";
    private static final String DEFAULT_USERNAME = "postgres";
    private static final Pattern MIGRATION_FILE_PATTERN =
            Pattern.compile("^V(\\d+)__\\w+\\.sql$");

    private static Connection connection;
    private static String schema;
    private static String jdbcUrl;
    private static String jdbcUsername;
    private static String jdbcPassword;

    @BeforeAll
    static void setUpDatabase() throws Exception {
        jdbcUrl = System.getenv().getOrDefault("IT_DB_URL", DEFAULT_URL);
        jdbcUsername = System.getenv().getOrDefault("IT_DB_USERNAME", DEFAULT_USERNAME);
        jdbcPassword = System.getenv().getOrDefault("IT_DB_PASSWORD",
                System.getenv("DB_PASSWORD"));
        Assumptions.assumeTrue(jdbcPassword != null && !jdbcPassword.isBlank(),
                "未设置 IT_DB_PASSWORD / DB_PASSWORD，跳过真实 PostgreSQL 集成测试");
        try {
            connection = DriverManager.getConnection(jdbcUrl, jdbcUsername, jdbcPassword);
        } catch (SQLException ex) {
            Assumptions.abort("无法连接 PostgreSQL(" + jdbcUrl + ")，跳过集成测试: " + ex.getMessage());
        }
        schema = "it_erp_p0_" + System.currentTimeMillis();
        execute("CREATE SCHEMA " + schema);
        connection.setSchema(schema);
        createSchemaObjects();
    }

    @AfterAll
    static void tearDownDatabase() throws Exception {
        if (connection != null) {
            connection.setSchema("public");
            execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            connection.close();
        }
    }

    // ==================== P0-1 审核 → 反审核 → 重审 ====================

    @Test
    void stockBatchSourceIndex_isReleasedOnlyAfterBatchClosed() throws Exception {
        long batchId = insertReturningId("""
                INSERT INTO erp_stock_batch
                  (batch_no, project_id, warehouse_id, owner_type, source_type, source_id, status)
                VALUES ('B20261121000001', 1, 2, 'B', 'PURCHASE_IN', 1001, 20)
                RETURNING id
                """);
        execute("""
                INSERT INTO erp_stock_batch_item
                  (batch_id, boq_item_id, source_item_id, in_count, remain_count)
                VALUES (%d, 10, 0, 10, 10)
                """.formatted(batchId));
        // 同一来源再次入库：status=20 的局部唯一索引必须拦住
        assertThatThrownBy(() -> execute("""
                INSERT INTO erp_stock_batch
                  (batch_no, project_id, warehouse_id, owner_type, source_type, source_id, status)
                VALUES ('B20261121000002', 1, 2, 'B', 'PURCHASE_IN', 1001, 20)
                """))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("uk_erp_stock_batch_source");

        // 反审核：入库数量全部扣回，批次明细 remain_count 归零
        execute("""
                UPDATE erp_stock_batch_item
                SET remain_count = remain_count - in_count
                WHERE batch_id = %d
                """.formatted(batchId));
        assertThat(queryLong("""
                SELECT count(*) FROM erp_stock_batch_item
                WHERE batch_id = %d AND remain_count = in_count
                """.formatted(batchId))).isZero();
        int closed = execute("""
                UPDATE erp_stock_batch b
                SET status = 40
                WHERE b.id = %d
                  AND NOT EXISTS (
                    SELECT 1 FROM erp_stock_batch_item i
                    WHERE i.batch_id = b.id AND i.remain_count <> 0)
                """.formatted(batchId));
        assertThat(closed).isEqualTo(1);
        assertThat(queryLong("SELECT status FROM erp_stock_batch WHERE id = " + batchId))
                .isEqualTo(40L);
        // 重新审核：旧批次已作废，同来源可以重新建 20 状态批次
        execute("""
                INSERT INTO erp_stock_batch
                  (batch_no, project_id, warehouse_id, owner_type, source_type, source_id, status)
                VALUES ('B20261121000003', 1, 2, 'B', 'PURCHASE_IN', 1001, 20)
                """);
        assertThat(queryLong("""
                SELECT count(*) FROM erp_stock_batch
                WHERE source_type = 'PURCHASE_IN' AND source_id = 1001 AND status = 20
                """)).isEqualTo(1L);
    }

    // ==================== P0-2 成本反冲幂等 ====================

    @Test
    void projectCostReversalIndex_blocksSecondActiveReversal() throws Exception {
        long originId = insertReturningId("""
                INSERT INTO erp_project_cost
                  (project_id, cost_type, cost_code_id, source_type, source_id, source_item_id,
                   amount, direction, posting_version)
                VALUES (1, 'MACHINE', 0, 'MACHINE_SETTLEMENT', 2001, 0, 1200, 1, 0)
                RETURNING id
                """);
        execute("""
                INSERT INTO erp_project_cost
                  (project_id, cost_type, cost_code_id, source_type, source_id, source_item_id,
                   amount, direction, reversal_of, posting_version)
                VALUES (1, 'MACHINE', 0, 'MACHINE_SETTLEMENT', 2001, 0, -1200, -1, %d, 0)
                """.formatted(originId));
        assertThatThrownBy(() -> execute("""
                INSERT INTO erp_project_cost
                  (project_id, cost_type, cost_code_id, source_type, source_id, source_item_id,
                   amount, direction, reversal_of, posting_version)
                VALUES (1, 'MACHINE', 0, 'MACHINE_SETTLEMENT', 2001, 0, -1200, -1, %d, 0)
                """.formatted(originId)))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("uk_erp_project_cost_reversal");
        // 已反冲原分录必须被「排除有效反向分录」查询过滤
        assertThat(queryLong("""
                SELECT count(*) FROM erp_project_cost
                WHERE source_type = 'MACHINE_SETTLEMENT' AND source_id = 2001
                  AND reversal_of IS NULL
                  AND id NOT IN (
                    SELECT reversal_of FROM erp_project_cost
                    WHERE reversal_of IS NOT NULL AND deleted = 0)
                """)).isZero();
        // 重新激活（逻辑删除反向分录）后，原分录重新可反冲
        execute("UPDATE erp_project_cost SET deleted = 1 WHERE reversal_of = " + originId);
        assertThat(queryLong("""
                SELECT count(*) FROM erp_project_cost
                WHERE source_type = 'MACHINE_SETTLEMENT' AND source_id = 2001
                  AND reversal_of IS NULL
                  AND id NOT IN (
                    SELECT reversal_of FROM erp_project_cost
                    WHERE reversal_of IS NOT NULL AND deleted = 0)
                """)).isEqualTo(1L);
        execute("""
                INSERT INTO erp_project_cost
                  (project_id, cost_type, cost_code_id, source_type, source_id, source_item_id,
                   amount, direction, reversal_of, posting_version)
                VALUES (1, 'MACHINE', 0, 'MACHINE_SETTLEMENT', 2001, 0, -1200, -1, %d, 0)
                """.formatted(originId));
    }

    // ==================== P0-5 外租改自有 ====================

    @Test
    void machineOwnershipCheck_requiresSupplierClearedInSameStatement() throws Exception {
        long machineId = insertReturningId("""
                INSERT INTO erp_machine (ownership_type, supplier_id, default_daily_rate, billing_unit, status)
                VALUES ('LEASED', 5, 1200, 'DAY', 0)
                RETURNING id
                """);
        // 旧实现：先改 ownership_type，再单独清 supplier_id，第一条 SQL 即被 CHECK 拦截
        assertThatThrownBy(() -> execute(
                "UPDATE erp_machine SET ownership_type = 'OWNED' WHERE id = " + machineId))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("chk_erp_machine_ownership");
        // 修复后：单条 UPDATE 同时写 ownership_type 与 supplier_id
        int updated = execute("""
                UPDATE erp_machine
                SET ownership_type = 'OWNED', supplier_id = NULL, default_daily_rate = 0
                WHERE id = %d
                """.formatted(machineId));
        assertThat(updated).isEqualTo(1);
        assertThat(queryLong("SELECT supplier_id FROM erp_machine WHERE id = " + machineId))
                .isNull();
    }

    // ==================== P0-6 月结负应付 / 台班唯一占用 ====================

    @Test
    void machineSettlementAmountCheck_rejectsNegativePayableAndOverPaid() {
        assertThatThrownBy(() -> execute("""
                INSERT INTO erp_machine_settlement (payable_amount, paid_amount, status)
                VALUES (-1, 0, 0)
                """))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("chk_erp_machine_settlement_amounts");
        assertThatThrownBy(() -> execute("""
                INSERT INTO erp_machine_settlement (payable_amount, paid_amount, status)
                VALUES (100, 101, 0)
                """))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("chk_erp_machine_settlement_amounts");
        assertThatCodeDoesNotThrow(() -> execute("""
                INSERT INTO erp_machine_settlement (payable_amount, paid_amount, status)
                VALUES (100, 0, 0)
                """));
    }

    @Test
    void machineSettlementItemShiftIndex_allowsOnlyOneActiveBinding() throws Exception {
        long firstId = insertReturningId("""
                INSERT INTO erp_machine_settlement_item
                  (settlement_id, shift_id, item_type, is_active)
                VALUES (1, 3001, 'SHIFT', 1)
                RETURNING id
                """);
        assertThatThrownBy(() -> execute("""
                INSERT INTO erp_machine_settlement_item
                  (settlement_id, shift_id, item_type, is_active)
                VALUES (2, 3001, 'SHIFT', 1)
                """))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("uk_erp_machine_settlement_item_shift");
        execute("UPDATE erp_machine_settlement_item SET is_active = 0 WHERE id = " + firstId);
        execute("""
                INSERT INTO erp_machine_settlement_item
                  (settlement_id, shift_id, item_type, is_active)
                VALUES (2, 3001, 'SHIFT', 1)
                """);
    }

    // ==================== P0-7 来源单全局防重 / 手工清单行唯一 ====================

    @Test
    void measurementItemSourceIndex_releasedByInactiveAndScopedByCategory() throws Exception {
        long firstId = insertReturningId("""
                INSERT INTO erp_fin_measurement_item
                  (measurement_id, work_category, source_doc_type, source_doc_id, source_doc_item_id, is_active)
                VALUES (1, 'CHANGE_VISA', 'CHANGE_ORDER', 11, 31, 1)
                RETURNING id
                """);
        // 来源明细已被其他计量单有效占用：全局防重（跨计量单）
        assertThatThrownBy(() -> execute("""
                INSERT INTO erp_fin_measurement_item
                  (measurement_id, work_category, source_doc_type, source_doc_id, source_doc_item_id, is_active)
                VALUES (2, 'CHANGE_VISA', 'CHANGE_ORDER', 11, 31, 1)
                """))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("uk_erp_fin_measurement_item_source");
        // 作废计量单将 is_active 置 0 后释放来源明细
        execute("UPDATE erp_fin_measurement_item SET is_active = 0 WHERE id = " + firstId);
        execute("""
                INSERT INTO erp_fin_measurement_item
                  (measurement_id, work_category, source_doc_type, source_doc_id, source_doc_item_id, is_active)
                VALUES (2, 'CHANGE_VISA', 'CHANGE_ORDER', 11, 31, 1)
                """);

        // 手工清单行：同计量单同分类同清单项唯一，跨分类可并存
        execute("""
                INSERT INTO erp_fin_measurement_item (measurement_id, work_category, boq_item_id)
                VALUES (3, 'NEW_INSTALL', 55)
                """);
        assertThatThrownBy(() -> execute("""
                INSERT INTO erp_fin_measurement_item (measurement_id, work_category, boq_item_id)
                VALUES (3, 'NEW_INSTALL', 55)
                """))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("uk_erp_fin_measurement_item_boq");
        execute("""
                INSERT INTO erp_fin_measurement_item (measurement_id, work_category, boq_item_id)
                VALUES (3, 'DEMOLITION', 55)
                """);
    }

    // ==================== P0-7 V37 回填必须覆盖软删除行 ====================

    @Test
    void measurementCategorySumCheck_coversSoftDeletedRows() throws Exception {
        execute("""
                INSERT INTO erp_fin_measurement
                  (deleted, declared_amount, approved_amount,
                   new_install_declared_amount, new_install_approved_amount,
                   demolition_declared_amount, demolition_approved_amount,
                   change_visa_declared_amount, change_visa_approved_amount,
                   rework_declared_amount, rework_approved_amount)
                VALUES (1, 100, 50, 0, 0, 0, 0, 0, 0, 0, 0)
                """);
        // 只在 deleted = 0 上回填时，表级 CHECK 仍会因软删除行失败
        assertThatThrownBy(() -> execute("""
                ALTER TABLE erp_fin_measurement ADD CONSTRAINT chk_it_declared_sum
                CHECK (declared_amount = new_install_declared_amount + demolition_declared_amount
                       + change_visa_declared_amount + rework_declared_amount)
                """))
                .isInstanceOf(SQLException.class);
        // 修正后的 V37：全表回填（含 deleted = 1）
        execute("""
                UPDATE erp_fin_measurement
                SET new_install_declared_amount = declared_amount,
                    new_install_approved_amount = approved_amount
                WHERE new_install_declared_amount = 0
                  AND new_install_approved_amount = 0
                  AND demolition_declared_amount = 0
                  AND demolition_approved_amount = 0
                  AND change_visa_declared_amount = 0
                  AND change_visa_approved_amount = 0
                  AND rework_declared_amount = 0
                  AND rework_approved_amount = 0
                  AND (declared_amount <> 0 OR approved_amount <> 0)
                """);
        execute("""
                ALTER TABLE erp_fin_measurement ADD CONSTRAINT chk_it_declared_sum
                CHECK (declared_amount = new_install_declared_amount + demolition_declared_amount
                       + change_visa_declared_amount + rework_declared_amount)
                """);
        execute("""
                ALTER TABLE erp_fin_measurement ADD CONSTRAINT chk_it_approved_sum
                CHECK (approved_amount = new_install_approved_amount + demolition_approved_amount
                       + change_visa_approved_amount + rework_approved_amount)
                """);
        assertThat(queryLong("""
                SELECT new_install_declared_amount FROM erp_fin_measurement WHERE deleted = 1
                """)).isEqualTo(100L);
    }

    // ==================== V71 引用完整性迁移 ====================

    @Test
    void v71_referenceIntegrity_replaysMigrationAndEnforcesSemantics() throws Exception {
        String v71Schema = schema + "_v71";
        execute("CREATE SCHEMA " + v71Schema);
        try (Connection v71 = openSchemaConnection(v71Schema)) {
            replayMigrationsThrough(v71, 70);
            MigrationSnapshot before = insertV71Fixtures(v71);
            executeSqlScript(v71, readMigrationFile("V71__erp_reference_integrity.sql"));

            verifyV71BackfillAndAudit(v71, before);
            verifyV71ActiveReferenceSemantics(v71, v71Schema);
            verifyV71RenamePenetration(v71);
            verifyV71MasterReferenceCounts(v71, v71Schema);
        } finally {
            execute("DROP SCHEMA IF EXISTS " + v71Schema + " CASCADE");
        }
    }

    private static void replayMigrationsThrough(Connection target, int maxVersion) throws Exception {
        Path repoRoot = resolveRepoRoot();
        executeSqlScript(target, Files.readString(
                repoRoot.resolve("backend/sql/postgresql/ruoyi-vue-pro.sql"), StandardCharsets.UTF_8));
        executeSqlScript(target, Files.readString(
                repoRoot.resolve("backend/sql/postgresql/quartz.sql"), StandardCharsets.UTF_8));

        Path migrationDir = repoRoot.resolve(
                "backend/yudao-server/src/main/resources/db/migration");
        List<Path> migrations;
        try (Stream<Path> files = Files.list(migrationDir)) {
            migrations = files
                    .filter(Files::isRegularFile)
                    .filter(path -> MIGRATION_FILE_PATTERN.matcher(
                            path.getFileName().toString()).matches())
                    .filter(path -> migrationVersion(path) <= maxVersion)
                    .sorted(Comparator.comparingInt(ErpP0PostgresIntegrationTest::migrationVersion))
                    .toList();
        }
        for (Path migration : migrations) {
            executeSqlScript(target, Files.readString(migration, StandardCharsets.UTF_8));
        }
    }

    private static MigrationSnapshot insertV71Fixtures(Connection target) throws SQLException {
        executeSqlScript(target, """
                INSERT INTO system_users (id, username, nickname, create_time, deleted) VALUES
                  (990001, 'v71_dup_a', 'V71重名确认人', '2026-01-01 09:00:00', 0),
                  (990002, 'v71_dup_b', 'V71重名确认人', '2026-01-02 09:00:00', 0),
                  (990003, 'v71_renamed', 'V71改名后', '2026-01-01 09:00:00', 0),
                  (990004, 'v71_deleted', 'V71软删确认人', '2026-01-01 09:00:00', 1),
                  (990005, 'v71_unique', 'V71唯一确认人', '2026-01-01 09:00:00', 0),
                  (990006, 'v71_at_time', 'V71当时唯一', '2026-01-01 09:00:00', 0),
                  (990007, 'v71_after_time', 'V71当时唯一', '2026-01-20 09:00:00', 0),
                  (990008, 'v71_new_same', 'V71后建同名', '2026-01-11 09:00:00', 0),
                  (990009, 'v71_null_a', 'V71无时间重名', '2026-01-01 09:00:00', 0),
                  (990010, 'v71_null_b', 'V71无时间重名', '2026-01-02 09:00:00', 0);

                INSERT INTO erp_project (id, no, name, status)
                VALUES (88001, 'V71-PROJECT', 'V71引用项目', 0);

                INSERT INTO erp_machine_shift
                  (id, no, project_id, machine_id, supplier_id, work_date, period_ym,
                   shift_days, daily_rate, amount, confirmed_by, confirm_time)
                VALUES
                  (991001, 'V71-SH-01', 88001, 88001, 88001, '2026-01-10', '2026-01',
                   1, 100, 100, 'V71重名确认人', '2026-01-10 12:00:00'),
                  (991002, 'V71-SH-02', 88001, 88001, 88001, '2026-01-11', '2026-01',
                   1, 100, 100, 'V71改名前', '2026-01-10 12:00:00'),
                  (991003, 'V71-SH-03', 88001, 88001, 88001, '2026-01-12', '2026-01',
                   1, 100, 100, 'V71软删确认人', '2026-01-10 12:00:00'),
                  (991004, 'V71-SH-04', 88001, 88001, 88001, '2026-01-13', '2026-01',
                   1, 100, 100, 'V71唯一确认人', '2026-01-10 12:00:00'),
                  (991005, 'V71-SH-05', 88001, 88001, 88001, '2026-01-14', '2026-01',
                   1, 100, 100, 'V71当时唯一', '2026-01-10 12:00:00'),
                  (991006, 'V71-SH-06', 88001, 88001, 88001, '2026-01-15', '2026-01',
                   1, 100, 100, 'V71后建同名', '2026-01-10 12:00:00'),
                  (991007, 'V71-SH-07', 88001, 88001, 88001, '2026-01-16', '2026-01',
                   1, 100, 100, 'V71无时间重名', NULL),
                  (991008, 'V71-SH-08', 88001, 88001, 88001, '2026-01-17', '2026-01',
                   1, 100, 100, '', '2026-01-10 12:00:00');

                INSERT INTO erp_machine_settlement
                  (id, no, supplier_id, period_ym, settle_date, confirmed_by, confirm_time)
                VALUES
                  (991101, 'V71-MSET-01', 88001, '2026-01', '2026-01-31',
                   'V71唯一确认人', '2026-01-10 12:00:00');

                INSERT INTO erp_eng_change_order
                  (id, no, project_id, contract_id, change_type, title, occur_date, period_ym,
                   confirmed_by, confirm_time)
                VALUES
                  (991201, 'V71-CO-01', 88001, 88001, 'VISA', 'V71确认单',
                   '2026-01-10', '2026-01', 'V71唯一确认人', '2026-01-10 12:00:00');

                INSERT INTO erp_eng_daily_measure
                  (id, no, project_id, contract_id, warehouse_id, measure_date, period_ym,
                   confirmed_by, confirm_time)
                VALUES
                  (991301, 'V71-DM-01', 88001, 88001, 88001, '2026-01-10', '2026-01',
                   'V71唯一确认人', '2026-01-10 12:00:00');

                INSERT INTO erp_eng_rework
                  (id, no, project_id, liability_type, title, occur_date, period_ym,
                   confirmed_by, confirm_time)
                VALUES
                  (991401, 'V71-RW-01', 88001, 'OWNER', 'V71返工',
                   '2026-01-10', '2026-01', 'V71唯一确认人', '2026-01-10 12:00:00');

                INSERT INTO erp_work_type (id, code, name, status, sort, deleted) VALUES
                  (992001, 'V71WT1', 'V71软删工种', 0, 0, 1),
                  (992002, 'V71WT2', 'V71重名工种', 0, 0, 0),
                  (992003, 'V71WT3', 'V71重名工种', 0, 0, 0);

                INSERT INTO erp_worker (id, no, name, work_type_id)
                VALUES (993001, 'V71W1', 'V71工人甲', 992001);

                INSERT INTO erp_eng_change_order_worker
                  (id, change_order_id, project_id, worker_id, worker_name, work_type_name, amount)
                VALUES
                  (994001, 991201, 88001, 993001, 'V71工人甲', 'V71软删工种', 0),
                  (994002, 991201, 88001, 993001, 'V71工人甲', 'V71重名工种', 0),
                  (994003, 991201, 88001, 993001, 'V71工人甲', '', 0),
                  (994004, 991201, 88001, NULL, '自由工人', 'V71软删工种', 0);

                INSERT INTO erp_fin_reimburse
                  (id, no, applicant_type, applicant_id, reimburse_date, total_amount,
                   claimant_type, claimant_id, amount)
                VALUES
                  (1000001, 'V71-R1', 'WORKER', 88001, '2026-01-10', 120.50, NULL, NULL, 120.50),
                  (1000002, 'V71-R2', 'OTHER', 88002, '2026-01-10', 50.00, NULL, NULL, 50.00),
                  (1000003, 'V71-R3', 'OTHER', 0, '2026-01-10', 10.00, NULL, NULL, 10.00),
                  (1000004, 'V71-R4', 'TEAM', 88003, '2026-01-10', 30.00, 'WORKER', 88004, 30.00),
                  (1000005, 'V71-R5', 'WORKER', 88005, '2026-01-10', 20.00, 'WORKER', 0, 20.00);
                """);
        return new MigrationSnapshot(
                queryLong(target, """
                        SELECT (SELECT COUNT(*) FROM erp_machine_shift)
                             + (SELECT COUNT(*) FROM erp_machine_settlement)
                             + (SELECT COUNT(*) FROM erp_eng_change_order)
                             + (SELECT COUNT(*) FROM erp_eng_daily_measure)
                             + (SELECT COUNT(*) FROM erp_eng_rework)
                        """),
                queryBigDecimal(target, "SELECT COALESCE(SUM(amount), 0) FROM erp_machine_shift"),
                queryLong(target, "SELECT COUNT(*) FROM erp_fin_reimburse"),
                queryBigDecimal(target, "SELECT COALESCE(SUM(total_amount), 0) FROM erp_fin_reimburse"));
    }

    private static void verifyV71BackfillAndAudit(Connection target, MigrationSnapshot before)
            throws SQLException {
        assertThat(queryLong(target, """
                SELECT (SELECT COUNT(*) FROM erp_machine_shift)
                     + (SELECT COUNT(*) FROM erp_machine_settlement)
                     + (SELECT COUNT(*) FROM erp_eng_change_order)
                     + (SELECT COUNT(*) FROM erp_eng_daily_measure)
                     + (SELECT COUNT(*) FROM erp_eng_rework)
                """)).isEqualTo(before.confirmRowCount());
        assertThat(queryBigDecimal(target,
                "SELECT COALESCE(SUM(amount), 0) FROM erp_machine_shift"))
                .isEqualByComparingTo(before.shiftAmount());
        assertThat(queryLong(target, "SELECT COUNT(*) FROM erp_fin_reimburse"))
                .isEqualTo(before.reimburseCount());
        assertThat(queryBigDecimal(target,
                "SELECT COALESCE(SUM(total_amount), 0) FROM erp_fin_reimburse"))
                .isEqualByComparingTo(before.reimburseAmount());

        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_shift WHERE id = 991001")).isNull();
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_shift WHERE id = 991002")).isNull();
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_shift WHERE id = 991003"))
                .isEqualTo(990004L);
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_shift WHERE id = 991004"))
                .isEqualTo(990005L);
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_shift WHERE id = 991005"))
                .isEqualTo(990006L);
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_shift WHERE id = 991006")).isNull();
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_shift WHERE id = 991007")).isNull();
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_shift WHERE id = 991008")).isNull();
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_machine_settlement WHERE id = 991101"))
                .isEqualTo(990005L);
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_eng_change_order WHERE id = 991201"))
                .isEqualTo(990005L);
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_eng_daily_measure WHERE id = 991301"))
                .isEqualTo(990005L);
        assertThat(queryLong(target,
                "SELECT confirm_user_id FROM erp_eng_rework WHERE id = 991401"))
                .isEqualTo(990005L);

        assertThat(queryLong(target,
                "SELECT work_type_id FROM erp_eng_change_order_worker WHERE id = 994001"))
                .isEqualTo(992001L);
        assertThat(queryLong(target,
                "SELECT work_type_id FROM erp_eng_change_order_worker WHERE id = 994002")).isNull();
        assertThat(queryLong(target,
                "SELECT work_type_id FROM erp_eng_change_order_worker WHERE id = 994003"))
                .isEqualTo(992001L);
        assertThat(queryLong(target,
                "SELECT work_type_id FROM erp_eng_change_order_worker WHERE id = 994004")).isNull();

        assertThat(queryLong(target, """
                SELECT COUNT(*)
                FROM information_schema.columns
                WHERE table_schema = current_schema()
                  AND table_name = 'erp_fin_reimburse'
                  AND column_name IN ('applicant_type', 'applicant_id')
                """)).isZero();
        assertThat(queryString(target,
                "SELECT claimant_type FROM erp_fin_reimburse WHERE id = 1000001"))
                .isEqualTo("WORKER");
        assertThat(queryLong(target,
                "SELECT claimant_id FROM erp_fin_reimburse WHERE id = 1000001"))
                .isEqualTo(88001L);
        assertThat(queryString(target,
                "SELECT claimant_type FROM erp_fin_reimburse WHERE id = 1000002"))
                .isEqualTo("OTHER");
        assertThat(queryLong(target,
                "SELECT claimant_id FROM erp_fin_reimburse WHERE id = 1000002")).isNull();
        assertThat(queryString(target,
                "SELECT claimant_type FROM erp_fin_reimburse WHERE id = 1000003"))
                .isEqualTo("OTHER");
        assertThat(queryLong(target,
                "SELECT claimant_id FROM erp_fin_reimburse WHERE id = 1000003")).isNull();
        assertThat(queryLong(target,
                "SELECT claimant_id FROM erp_fin_reimburse WHERE id = 1000004"))
                .isEqualTo(88004L);
        assertThat(queryLong(target,
                "SELECT claimant_id FROM erp_fin_reimburse WHERE id = 1000005")).isNull();

        assertThat(queryLong(target, """
                SELECT COUNT(*)
                FROM v_erp_reference_integrity_audit
                WHERE issue_type = 'UNRESOLVED_CONFIRMER'
                  AND table_name = 'erp_machine_shift'
                  AND record_id = '991002'
                """)).isEqualTo(1L);
        assertThat(queryLong(target, """
                SELECT COUNT(*)
                FROM v_erp_reference_integrity_audit
                WHERE issue_type = 'UNRESOLVED_CONFIRMER'
                  AND table_name = 'erp_machine_shift'
                  AND record_id = '991004'
                """)).isZero();
    }

    private static void verifyV71ActiveReferenceSemantics(Connection target, String targetSchema)
            throws Exception {
        execute(target, """
                INSERT INTO erp_worker (id, no, name)
                VALUES (10001, 'V71-A', '已软删工人')
                """);
        execute(target, "UPDATE erp_worker SET deleted = 1 WHERE id = 10001");
        execute(target, """
                INSERT INTO erp_meal_record (id, no, project_id, meal_date, meal_type)
                VALUES (20001, 'V71-MR-A', 88001, '2026-02-01', 'LUNCH')
                """);
        assertThatThrownBy(() -> execute(target, """
                INSERT INTO erp_meal_record_item
                  (id, record_id, worker_id, meal_portions, unit_price, amount)
                VALUES (30001, 20001, 10001, 1, 10, 10)
                """))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("fk_erp_meal_record_item_worker_live");

        execute(target, """
                INSERT INTO erp_worker (id, no, name)
                VALUES (10002, 'V71-B', '有效引用工人')
                """);
        execute(target, """
                INSERT INTO erp_meal_record (id, no, project_id, meal_date, meal_type)
                VALUES (20002, 'V71-MR-B', 88001, '2026-02-02', 'LUNCH')
                """);
        execute(target, """
                INSERT INTO erp_meal_record_item
                  (id, record_id, worker_id, meal_portions, unit_price, amount)
                VALUES (30002, 20002, 10002, 1, 10, 10)
                """);
        assertThatThrownBy(() -> execute(
                target, "UPDATE erp_worker SET deleted = 1 WHERE id = 10002"))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("fk_erp_meal_record_item_worker_live");

        execute(target, """
                INSERT INTO erp_eng_change_order_worker
                  (id, change_order_id, project_id, worker_id,
                   worker_name, work_type_name, amount)
                VALUES (30003, 991201, 88001, NULL, '自由工人', '自由工种', 0)
                """);

        execute(target, """
                INSERT INTO erp_worker (id, no, name)
                VALUES (10004, 'V71-D', '草稿工人')
                """);
        execute(target, """
                INSERT INTO erp_meal_record (id, no, project_id, meal_date, meal_type)
                VALUES (20004, 'V71-MR-D', 88001, '2026-02-04', 'LUNCH')
                """);
        execute(target, """
                INSERT INTO erp_meal_record_item
                  (id, record_id, worker_id, meal_portions, unit_price, amount)
                VALUES (30004, 20004, 10004, 1, 10, 10)
                """);
        assertThat(execute(
                target, "UPDATE erp_meal_record_item SET deleted = 1 WHERE id = 30004"))
                .isEqualTo(1);
        assertThat(execute(
                target, "UPDATE erp_meal_record SET deleted = 1 WHERE id = 20004"))
                .isEqualTo(1);
        assertThat(queryLong(target,
                "SELECT active_ref FROM erp_meal_record_item WHERE id = 30004")).isNull();

        execute(target, """
                INSERT INTO erp_worker (id, no, name)
                VALUES (10005, 'V71-E', '并发工人')
                """);
        execute(target, """
                INSERT INTO erp_meal_record (id, no, project_id, meal_date, meal_type)
                VALUES (20005, 'V71-MR-E', 88001, '2026-02-05', 'LUNCH')
                """);
        RaceResult race = raceReferenceInsertAndParentSoftDelete(
                targetSchema, 10005, 20005, 30005);
        assertThat(race.insertSucceeded() ^ race.deleteSucceeded()).isTrue();
        String failure = race.insertSucceeded() ? race.deleteError() : race.insertError();
        assertThat(failure).contains("fk_erp_meal_record_item_worker_live");
        assertThat(queryLong(target, """
                SELECT COUNT(*)
                FROM erp_worker worker
                JOIN erp_meal_record_item item ON item.worker_id = worker.id
                WHERE worker.id = 10005
                  AND worker.deleted = 1
                  AND item.deleted = 0
                """)).isZero();
    }

    private static void verifyV71RenamePenetration(Connection target) throws SQLException {
        execute(target, """
                UPDATE system_users
                SET nickname = 'V71改名后确认人', deleted = 1
                WHERE id = 990005
                """);
        assertThat(queryString(target, """
                SELECT u.nickname
                FROM erp_machine_shift s
                JOIN system_users u ON u.id = s.confirm_user_id
                WHERE s.id = 991004
                  AND u.deleted = 1
                """)).isEqualTo("V71改名后确认人");

        execute(target, """
                INSERT INTO erp_worker (id, no, name)
                VALUES (10006, 'V71-NAME', '工人旧名')
                """);
        execute(target, """
                UPDATE erp_worker
                SET name = '工人新名', deleted = 1
                WHERE id = 10006
                """);
        assertThat(queryString(target,
                "SELECT name FROM erp_worker WHERE id = 10006")).isEqualTo("工人新名");
        assertThat(queryLong(target,
                "SELECT deleted FROM erp_worker WHERE id = 10006")).isEqualTo(1L);

        execute(target, """
                UPDATE erp_work_type
                SET name = 'V71软删工种改名'
                WHERE id = 992001
                """);
        assertThat(queryString(target, """
                SELECT work_type.name
                FROM erp_eng_change_order_worker item
                JOIN erp_work_type work_type ON work_type.id = item.work_type_id
                WHERE item.id = 994001
                  AND work_type.deleted = 1
                """)).isEqualTo("V71软删工种改名");
    }

    private static void verifyV71MasterReferenceCounts(Connection target, String targetSchema)
            throws SQLException {
        executeSqlScript(target, """
                INSERT INTO erp_work_type (id, code, name)
                VALUES (1100001, 'V71REFWT', '引用工种');
                INSERT INTO erp_team (id, no, name)
                VALUES (1100002, 'V71REF-T', '引用班组');
                INSERT INTO erp_supplier (id, name)
                VALUES (1100005, '引用供应商');
                INSERT INTO erp_customer (id)
                VALUES (1100007);
                INSERT INTO erp_account (id, name, status, sort)
                VALUES (1100009, '引用账户', 0, 0);
                INSERT INTO erp_warehouse (id, name, sort, status)
                VALUES (1100011, '引用仓库', 0, 0);
                INSERT INTO erp_worker (id, no, name, work_type_id, default_team_id)
                VALUES (1100003, 'V71REF-W', '引用工人', 1100001, 1100002);
                INSERT INTO erp_team_member (id, team_id, worker_id)
                VALUES (1100004, 1100002, 1100003);
                INSERT INTO erp_machine (id, no, name, supplier_id)
                VALUES (1100006, 'V71REF-M', '引用机械', 1100005);
                INSERT INTO erp_project (id, no, name, customer_id)
                VALUES (1100008, 'V71REF-P', '引用项目', 1100007);
                INSERT INTO erp_fin_account_opening (id, account_id, opening_date)
                VALUES (1100010, 1100009, '2026-12-01');
                INSERT INTO erp_project_warehouse (id, project_id, warehouse_id)
                VALUES (1100012, 1100008, 1100011);
                """);

        UnpooledDataSource dataSource = new UnpooledDataSource();
        dataSource.setDriver("org.postgresql.Driver");
        dataSource.setUrl(jdbcUrl);
        dataSource.setUsername(jdbcUsername);
        dataSource.setPassword(jdbcPassword);
        Configuration configuration = new Configuration(new Environment(
                "v71-integration", new JdbcTransactionFactory(), dataSource));
        configuration.addMapper(ErpMasterDataReferenceMapper.class);
        SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(configuration);

        try (SqlSession session = factory.openSession(true)) {
            session.getConnection().setSchema(targetSchema);
            ErpMasterDataReferenceMapper mapper =
                    session.getMapper(ErpMasterDataReferenceMapper.class);
            assertThat(mapper.countWorkerReferences(1100003L)).isPositive();
            assertThat(mapper.countTeamReferences(1100002L)).isPositive();
            assertThat(mapper.countWorkTypeReferences(1100001L)).isPositive();
            assertThat(mapper.countSupplierReferences(1100005L)).isPositive();
            assertThat(mapper.countCustomerReferences(1100007L)).isPositive();
            assertThat(mapper.countAccountReferences(1100009L)).isPositive();
            assertThat(mapper.countWarehouseReferences(1100011L)).isPositive();
        }
    }

    private static RaceResult raceReferenceInsertAndParentSoftDelete(
            String targetSchema, long workerId, long recordId, long itemId) throws Exception {
        String insertSql = """
                INSERT INTO erp_meal_record_item
                  (id, record_id, worker_id, meal_portions, unit_price, amount)
                VALUES (%d, %d, %d, 1, 10, 10)
                """.formatted(itemId, recordId, workerId);
        String deleteSql = "UPDATE erp_worker SET deleted = 1 WHERE id = " + workerId;

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<SqlAttempt> insertTask =
                    () -> runRacedSql(targetSchema, ready, start, insertSql);
            Callable<SqlAttempt> deleteTask =
                    () -> runRacedSql(targetSchema, ready, start, deleteSql);
            Future<SqlAttempt> insertFuture = executor.submit(insertTask);
            Future<SqlAttempt> deleteFuture = executor.submit(deleteTask);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            try {
                SqlAttempt insert = insertFuture.get(15, TimeUnit.SECONDS);
                SqlAttempt delete = deleteFuture.get(15, TimeUnit.SECONDS);
                return new RaceResult(
                        insert.success(),
                        insert.error(),
                        delete.success(),
                        delete.error());
            } catch (ExecutionException ex) {
                throw new AssertionError("并发引用测试任务异常", ex.getCause());
            }
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private static SqlAttempt runRacedSql(String targetSchema, CountDownLatch ready,
                                          CountDownLatch start, String sql) {
        try (Connection racedConnection = openSchemaConnection(targetSchema)) {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                return new SqlAttempt(false, "start timeout");
            }
            try {
                execute(racedConnection, sql);
                return new SqlAttempt(true, null);
            } catch (SQLException ex) {
                return new SqlAttempt(false, ex.getMessage());
            }
        } catch (SQLException | InterruptedException ex) {
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return new SqlAttempt(false, ex.getMessage());
        }
    }

    // ==================== Schema 复刻 ====================

    private static void createSchemaObjects() throws SQLException {
        execute("""
                CREATE TABLE erp_stock_batch (
                  id bigserial PRIMARY KEY,
                  batch_no varchar(64) NOT NULL,
                  project_id int8,
                  warehouse_id int8,
                  owner_type varchar(8),
                  source_type varchar(32),
                  source_id int8,
                  status int2 NOT NULL,
                  deleted int2 NOT NULL DEFAULT 0
                )
                """);
        execute("""
                CREATE UNIQUE INDEX uk_erp_stock_batch_source
                ON erp_stock_batch (source_type, source_id)
                WHERE deleted = 0 AND status = 20
                """);
        execute("""
                CREATE TABLE erp_stock_batch_item (
                  id bigserial PRIMARY KEY,
                  batch_id int8 NOT NULL,
                  boq_item_id int8 NOT NULL,
                  source_item_id int8 NOT NULL DEFAULT 0,
                  in_count numeric(24,6) NOT NULL,
                  remain_count numeric(24,6) NOT NULL,
                  deleted int2 NOT NULL DEFAULT 0
                )
                """);
        execute("""
                CREATE TABLE erp_project_cost (
                  id bigserial PRIMARY KEY,
                  project_id int8 NOT NULL,
                  cost_type varchar(32) NOT NULL,
                  cost_code_id int8 NOT NULL DEFAULT 0,
                  source_type varchar(32) NOT NULL,
                  source_id int8 NOT NULL,
                  source_item_id int8 NOT NULL DEFAULT 0,
                  amount numeric(24,6) NOT NULL,
                  direction int2 NOT NULL DEFAULT 1,
                  reversal_of int8,
                  posting_version int4 NOT NULL DEFAULT 0,
                  deleted int2 NOT NULL DEFAULT 0
                )
                """);
        execute("""
                CREATE UNIQUE INDEX uk_erp_project_cost_origin
                ON erp_project_cost (source_type, source_id, source_item_id, cost_code_id,
                                     project_id, posting_version)
                WHERE reversal_of IS NULL AND deleted = 0
                """);
        execute("""
                CREATE UNIQUE INDEX uk_erp_project_cost_reversal
                ON erp_project_cost (reversal_of)
                WHERE reversal_of IS NOT NULL AND deleted = 0
                """);
        execute("""
                CREATE TABLE erp_machine (
                  id bigserial PRIMARY KEY,
                  ownership_type varchar(16) NOT NULL,
                  supplier_id int8,
                  default_daily_rate numeric(24,6) NOT NULL DEFAULT 0,
                  billing_unit varchar(16) NOT NULL DEFAULT 'DAY',
                  status int2 NOT NULL DEFAULT 0,
                  deleted int2 NOT NULL DEFAULT 0,
                  CONSTRAINT chk_erp_machine_ownership CHECK (
                    ownership_type IN ('LEASED', 'OWNED')
                    AND ((ownership_type = 'LEASED' AND supplier_id IS NOT NULL)
                      OR (ownership_type = 'OWNED' AND supplier_id IS NULL)))
                )
                """);
        execute("""
                CREATE TABLE erp_machine_settlement (
                  id bigserial PRIMARY KEY,
                  payable_amount numeric(24,6) NOT NULL DEFAULT 0,
                  paid_amount numeric(24,6) NOT NULL DEFAULT 0,
                  status int2 NOT NULL DEFAULT 0,
                  deleted int2 NOT NULL DEFAULT 0,
                  CONSTRAINT chk_erp_machine_settlement_amounts CHECK (
                    payable_amount >= 0 AND paid_amount >= 0 AND paid_amount <= payable_amount)
                )
                """);
        execute("""
                CREATE TABLE erp_machine_settlement_item (
                  id bigserial PRIMARY KEY,
                  settlement_id int8 NOT NULL,
                  shift_id int8,
                  item_type varchar(16) NOT NULL,
                  is_active int2 NOT NULL DEFAULT 1,
                  deleted int2 NOT NULL DEFAULT 0
                )
                """);
        execute("""
                CREATE UNIQUE INDEX uk_erp_machine_settlement_item_shift
                ON erp_machine_settlement_item (shift_id)
                WHERE deleted = 0 AND is_active = 1 AND shift_id IS NOT NULL
                """);
        execute("""
                CREATE TABLE erp_fin_measurement_item (
                  id bigserial PRIMARY KEY,
                  measurement_id int8 NOT NULL,
                  work_category varchar(16) NOT NULL DEFAULT 'NEW_INSTALL',
                  boq_item_id int8,
                  source_doc_type varchar(32),
                  source_doc_id int8,
                  source_doc_item_id int8,
                  is_active int2 NOT NULL DEFAULT 1,
                  deleted int2 NOT NULL DEFAULT 0
                )
                """);
        execute("""
                CREATE UNIQUE INDEX uk_erp_fin_measurement_item_source
                ON erp_fin_measurement_item (source_doc_type, source_doc_item_id)
                WHERE deleted = 0 AND is_active = 1 AND source_doc_id IS NOT NULL
                """);
        execute("""
                CREATE UNIQUE INDEX uk_erp_fin_measurement_item_boq
                ON erp_fin_measurement_item (measurement_id, work_category, boq_item_id)
                WHERE deleted = 0 AND boq_item_id IS NOT NULL AND source_doc_id IS NULL
                """);
        execute("""
                CREATE TABLE erp_fin_measurement (
                  id bigserial PRIMARY KEY,
                  deleted int2 NOT NULL DEFAULT 0,
                  declared_amount numeric(24,6) NOT NULL DEFAULT 0,
                  approved_amount numeric(24,6) NOT NULL DEFAULT 0,
                  new_install_declared_amount numeric(24,6) NOT NULL DEFAULT 0,
                  new_install_approved_amount numeric(24,6) NOT NULL DEFAULT 0,
                  demolition_declared_amount numeric(24,6) NOT NULL DEFAULT 0,
                  demolition_approved_amount numeric(24,6) NOT NULL DEFAULT 0,
                  change_visa_declared_amount numeric(24,6) NOT NULL DEFAULT 0,
                  change_visa_approved_amount numeric(24,6) NOT NULL DEFAULT 0,
                  rework_declared_amount numeric(24,6) NOT NULL DEFAULT 0,
                  rework_approved_amount numeric(24,6) NOT NULL DEFAULT 0
                )
                """);
    }

    // ==================== JDBC 小工具 ====================

    private static int execute(String sql) throws SQLException {
        return execute(connection, sql);
    }

    private static int execute(Connection target, String sql) throws SQLException {
        try (Statement statement = target.createStatement()) {
            return statement.executeUpdate(sql);
        }
    }

    private static long insertReturningId(String sql) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getLong(1);
        }
    }

    private static Long queryLong(String sql) throws SQLException {
        return queryLong(connection, sql);
    }

    private static Long queryLong(Connection target, String sql) throws SQLException {
        try (Statement statement = target.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            assertThat(resultSet.next()).isTrue();
            long value = resultSet.getLong(1);
            return resultSet.wasNull() ? null : value;
        }
    }

    private static String queryString(Connection target, String sql) throws SQLException {
        try (Statement statement = target.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getString(1);
        }
    }

    private static BigDecimal queryBigDecimal(Connection target, String sql) throws SQLException {
        try (Statement statement = target.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getBigDecimal(1);
        }
    }

    private static void executeSqlScript(Connection target, String sql) throws SQLException {
        String normalized = sql
                .replaceAll("(?m)^BEGIN;\\s*$", "")
                .replaceAll("(?m)^COMMIT;\\s*$", "");
        try (Statement statement = target.createStatement()) {
            statement.setQueryTimeout(120);
            statement.execute(normalized);
        }
    }

    private static Connection openSchemaConnection(String targetSchema) throws SQLException {
        Connection target = DriverManager.getConnection(jdbcUrl, jdbcUsername, jdbcPassword);
        target.setSchema(targetSchema);
        return target;
    }

    private static String readMigrationFile(String filename) throws IOException {
        return Files.readString(resolveRepoRoot().resolve(
                "backend/yudao-server/src/main/resources/db/migration/" + filename),
                StandardCharsets.UTF_8);
    }

    private static int migrationVersion(Path migration) {
        Matcher matcher = MIGRATION_FILE_PATTERN.matcher(migration.getFileName().toString());
        if (!matcher.matches()) {
            throw new IllegalArgumentException("非法迁移文件名: " + migration);
        }
        return Integer.parseInt(matcher.group(1));
    }

    private static Path resolveRepoRoot() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("AGENTS.md"))
                    && Files.exists(current.resolve("backend/sql/postgresql/ruoyi-vue-pro.sql"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException(
                "无法从 " + System.getProperty("user.dir") + " 定位仓库根目录");
    }

    private static void assertThatCodeDoesNotThrow(ThrowingRunnable runnable) {
        try {
            runnable.run();
        } catch (SQLException ex) {
            throw new AssertionError("预期 SQL 成功，实际失败: " + ex.getMessage(), ex);
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws SQLException;
    }

    private record MigrationSnapshot(long confirmRowCount, BigDecimal shiftAmount,
                                     long reimburseCount, BigDecimal reimburseAmount) {
    }

    private record SqlAttempt(boolean success, String error) {
    }

    private record RaceResult(boolean insertSucceeded, String insertError,
                              boolean deleteSucceeded, String deleteError) {
    }
}

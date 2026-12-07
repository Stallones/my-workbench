package cn.iocoder.yudao.module.erp.integration;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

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
 * </ul>
 *
 * <p>连接参数：{@code IT_DB_URL} / {@code IT_DB_USERNAME} / {@code IT_DB_PASSWORD}
 * （密码也兼容 {@code DB_PASSWORD}）。本地无数据库时整类跳过。
 */
class ErpP0PostgresIntegrationTest {

    private static final String DEFAULT_URL = "jdbc:postgresql://127.0.0.1:5433/my-workbench";
    private static final String DEFAULT_USERNAME = "postgres";

    private static Connection connection;
    private static String schema;

    @BeforeAll
    static void setUpDatabase() throws Exception {
        String url = System.getenv().getOrDefault("IT_DB_URL", DEFAULT_URL);
        String username = System.getenv().getOrDefault("IT_DB_USERNAME", DEFAULT_USERNAME);
        String password = System.getenv().getOrDefault("IT_DB_PASSWORD",
                System.getenv("DB_PASSWORD"));
        Assumptions.assumeTrue(password != null && !password.isBlank(),
                "未设置 IT_DB_PASSWORD / DB_PASSWORD，跳过真实 PostgreSQL 集成测试");
        try {
            connection = DriverManager.getConnection(url, username, password);
        } catch (SQLException ex) {
            Assumptions.abort("无法连接 PostgreSQL(" + url + ")，跳过集成测试: " + ex.getMessage());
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
        try (Statement statement = connection.createStatement()) {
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
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(sql)) {
            assertThat(resultSet.next()).isTrue();
            long value = resultSet.getLong(1);
            return resultSet.wasNull() ? null : value;
        }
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
}

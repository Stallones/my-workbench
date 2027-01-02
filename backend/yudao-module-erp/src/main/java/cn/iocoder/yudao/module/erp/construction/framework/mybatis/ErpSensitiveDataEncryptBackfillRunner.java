package cn.iocoder.yudao.module.erp.construction.framework.mybatis;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * 敏感字段存量密文幂等回填器
 *
 * 启动时扫描 5 张业务表，将尚未带 {@link ErpEncryptTypeHandler#CIPHER_PREFIX} 前缀的
 * 非空字段（含历史明文与旧版 EncryptTypeHandler 无前缀密文）统一归一化为 ENC:v1: 密文。
 * 仅记录处理条数，严禁打印任何敏感字段内容。
 */
@Component
@Slf4j
public class ErpSensitiveDataEncryptBackfillRunner implements ApplicationRunner {

    private record TableSpec(String tableName, List<String> columns) {
    }

    private static final List<TableSpec> TABLE_SPECS = List.of(
            new TableSpec("erp_worker", List.of("id_card", "mobile", "bank_account")),
            new TableSpec("erp_payroll_item", List.of("bank_account")),
            new TableSpec("erp_account", List.of("bank_account_no")),
            new TableSpec("erp_fin_account_transfer", List.of("from_bank_account_no", "to_bank_account_no")),
            new TableSpec("erp_supplier", List.of("mobile", "telephone", "bank_account"))
    );

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        for (TableSpec spec : TABLE_SPECS) {
            int updated = backfillTable(spec);
            if (updated > 0) {
                log.info("[backfill][table={} updatedRows={}]", spec.tableName(), updated);
            }
        }
    }

    private int backfillTable(TableSpec spec) {
        StringJoiner selectCols = new StringJoiner(", ");
        selectCols.add("id");
        StringJoiner whereCond = new StringJoiner(" OR ");
        for (String col : spec.columns()) {
            selectCols.add(col);
            whereCond.add("(" + col + " IS NOT NULL AND " + col + " <> '' AND "
                    + col + " NOT LIKE '" + ErpEncryptTypeHandler.CIPHER_PREFIX + "%')");
        }
        String selectSql = "SELECT " + selectCols + " FROM " + spec.tableName() + " WHERE " + whereCond;
        List<PendingRow> rows = jdbcTemplate.query(selectSql, (rs, rowNum) -> {
            Long id = rs.getLong("id");
            List<String> values = new ArrayList<>(spec.columns().size());
            for (String col : spec.columns()) {
                values.add(rs.getString(col));
            }
            return new PendingRow(id, values);
        });
        if (rows.isEmpty()) {
            return 0;
        }
        int updated = 0;
        for (PendingRow row : rows) {
            StringJoiner setClause = new StringJoiner(", ");
            List<Object> params = new ArrayList<>();
            for (int i = 0; i < spec.columns().size(); i++) {
                String raw = row.values().get(i);
                if (raw == null || raw.isEmpty() || ErpEncryptTypeHandler.isEncryptedWithPrefix(raw)) {
                    continue;
                }
                String normalized = ErpEncryptTypeHandler.encrypt(ErpEncryptTypeHandler.decrypt(raw));
                setClause.add(spec.columns().get(i) + " = ?");
                params.add(normalized);
            }
            if (params.isEmpty()) {
                continue;
            }
            params.add(row.id());
            String updateSql = "UPDATE " + spec.tableName() + " SET " + setClause + " WHERE id = ?";
            updated += jdbcTemplate.update(updateSql, params.toArray());
        }
        return updated;
    }

    private record PendingRow(Long id, List<String> values) {
    }

}

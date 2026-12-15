package cn.iocoder.yudao.module.mcp.tool.gateway;

import cn.iocoder.yudao.module.erp.construction.enums.AttendanceTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.EngChangeTypeEnum;
import cn.iocoder.yudao.module.erp.enums.purchase.ErpSupplierTypeEnum;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 契约一致性测试：确保 erp-resources.yml 操作手册与当前 ERP 业务表、枚举及表单白名单严格同步
 */
class ErpResourceCatalogSyncTest {

    private static final Set<String> PRESET_REIMBURSE_CATEGORIES = Set.of(
            "MEAL", "HOTEL", "PURCHASE_ADVANCE", "REPAIR", "FUEL", "TRAVEL", "OTHER"
    );

    private static final Set<String> MATERIAL_CATEGORIES = Set.of(
            "PIPE_FITTING", "VALVE_FLANGE", "WELDING_CONSUMABLE", "FASTENER_GASKET",
            "ANTICORROSION_INSULATION", "ELECTRIC_INSTRUMENT", "HARDWARE_PPE", "OTHER"
    );

    private final ErpResourceCatalog catalog = new ErpResourceCatalog();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void reimburseSchema_matchesV57PresetCategoriesAndDropsRetiredFields() {
        ErpResourceSpec spec = catalog.get("REIMBURSE");
        assertThat(spec).isNotNull();
        assertThat(spec.getStatusEnum()).containsOnlyKeys("0", "10", "20");
        assertThat(spec.getStatusEnum()).doesNotContainKey("40");

        List<String> writeFieldNames = spec.getWriteFields().stream()
                .map(ErpResourceSpec.FieldSpec::getName)
                .toList();
        assertThat(writeFieldNames)
                .contains("claimantName", "payWithSalary", "expenseCategory",
                        "machineId", "allowIncludedOverride")
                .doesNotContain("originalPayChannel", "claimantType", "status");
        ErpResourceSpec.FieldSpec claimantNameField = spec.getWriteFields().stream()
                .filter(f -> "claimantName".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(claimantNameField.isRequired()).isFalse();
        assertThat(claimantNameField.getRequiredMode()).isEqualTo("CONDITIONAL");

        ErpResourceSpec.FieldSpec catWriteField = spec.getWriteFields().stream()
                .filter(f -> "expenseCategory".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(catWriteField.getEnumValues()).containsExactlyInAnyOrderElementsOf(PRESET_REIMBURSE_CATEGORIES);

        ErpResourceSpec.FieldSpec catFilterField = spec.getReadFilters().stream()
                .filter(f -> "expenseCategory".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(catFilterField.getEnumValues()).containsExactlyInAnyOrderElementsOf(PRESET_REIMBURSE_CATEGORIES);

        ErpResourceSpec.FieldSpec statusFilterField = spec.getReadFilters().stream()
                .filter(f -> "status".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(statusFilterField.getEnumValues()).containsExactly("0", "10", "20");
    }

    @Test
    void masterDataAndWorkLogAndEngineeringSchemas_matchCurrentEnumsAndDropDeadFields() {
        // 1. WORK_LOG: attendanceType 仅 FULL/HALF/LEAVE，无 OVERTIME 与 status=20
        ErpResourceSpec workLog = catalog.get("WORK_LOG");
        assertThat(workLog.getStatusEnum()).containsOnlyKeys("0", "5", "10");
        ErpResourceSpec.FieldSpec attendanceField = workLog.getItemFields().stream()
                .filter(f -> "attendanceType".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(attendanceField.getEnumValues()).containsExactlyInAnyOrder(AttendanceTypeEnum.ARRAYS);

        // 2. 主数据均不含后端忽略的死字段 code；MACHINE 不含已下线 billingUnit
        for (String masterCode : List.of("WORKER", "TEAM", "SUPPLIER", "CATALOG", "MACHINE")) {
            ErpResourceSpec spec = catalog.get(masterCode);
            assertThat(spec.getWriteFields())
                    .extracting(ErpResourceSpec.FieldSpec::getName)
                    .as("resource %s should not expose dead field 'code'", masterCode)
                    .doesNotContain("code", "status");
        }
        ErpResourceSpec machine = catalog.get("MACHINE");
        assertThat(writeFieldNames(machine)).doesNotContain("billingUnit");

        // 2.1 财务计费/资金敏感字段不得暴露给外部写入
        assertThat(writeFieldNames(catalog.get("WORKER")))
                .doesNotContain("defaultDailyWage", "taxType", "bankName", "bankAccount", "bankAccountName");
        assertThat(writeFieldNames(catalog.get("SUPPLIER")))
                .doesNotContain("taxNo", "taxPercent", "bankName", "bankAccount", "bankAddress");
        assertThat(writeFieldNames(catalog.get("CATALOG")))
                .doesNotContain("refUnitPrice", "defaultInvoiceType", "defaultTaxPercent");
        assertThat(writeFieldNames(machine))
                .doesNotContain("defaultDailyRate", "fuelIncluded", "repairIncluded");
        assertThat(findWriteField(machine, "ownershipType").isCreateOnly()).isTrue();
        assertThat(findWriteField(machine, "supplierId").isCreateOnly()).isTrue();
        assertThat(findWriteField(catalog.get("WORKER"), "idCard").isCreateOnly()).isTrue();
        assertThat(findWriteField(catalog.get("WORKER"), "workTypeId").isCreateOnly()).isTrue();
        assertThat(findWriteField(catalog.get("TEAM"), "workTypeId").isCreateOnly()).isTrue();
        assertThat(findWriteField(catalog.get("CATALOG"), "supplierId").isCreateOnly()).isTrue();
        assertThat(findWriteField(catalog.get("CATALOG"), "unit").isCreateOnly()).isTrue();

        // 3. 枚举值对齐后端 Java Enum
        ErpResourceSpec.FieldSpec supType = catalog.get("SUPPLIER").getWriteFields().stream()
                .filter(f -> "supplierType".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(supType.getEnumValues()).containsExactlyInAnyOrder(
                Arrays.stream(ErpSupplierTypeEnum.values()).map(ErpSupplierTypeEnum::getType).toArray(String[]::new));

        ErpResourceSpec.FieldSpec catalogCategory = catalog.get("CATALOG").getWriteFields().stream()
                .filter(f -> "category".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(catalogCategory.getEnumValues()).containsExactlyInAnyOrderElementsOf(MATERIAL_CATEGORIES);

        ErpResourceSpec.FieldSpec changeType = catalog.get("CHANGE_ORDER").getWriteFields().stream()
                .filter(f -> "changeType".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(changeType.getEnumValues()).containsExactlyInAnyOrder(EngChangeTypeEnum.ARRAYS);

        // 3.1 MCP 采购入口只应具备采购订单创建权限，不再自动审批订单或创建入库单
        assertThat(catalog.get("PURCHASE_IN").getCreatePermissions())
                .containsExactly("erp:purchase-order:create");

        // 4. V59 已下线作废状态的单据 statusEnum 不含已作废
        assertThat(catalog.get("MACHINE_SHIFT").getStatusEnum()).containsOnlyKeys("0", "10");
        assertThat(catalog.get("DAILY_MEASURE").getStatusEnum()).containsOnlyKeys("0", "10");
        assertThat(catalog.get("CHANGE_ORDER").getStatusEnum()).containsOnlyKeys("0", "10");
        assertThat(catalog.get("RECEIVABLE").getStatusEnum()).containsOnlyKeys("0", "10", "20");

        // 5. 施工日志资源注册及天气枚举一致
        ErpResourceSpec constructionLog = catalog.get("CONSTRUCTION_LOG");
        assertThat(constructionLog).isNotNull();
        assertThat(constructionLog.isReadable()).isTrue();
        assertThat(constructionLog.isWritable()).isTrue();
        assertThat(constructionLog.getWriteActions()).containsExactly("CREATE", "UPDATE");
        ErpResourceSpec.FieldSpec weatherField = constructionLog.getWriteFields().stream()
                .filter(f -> "weatherTypes".equals(f.getName()))
                .findFirst().orElseThrow();
        assertThat(weatherField.getEnumValues()).containsExactlyInAnyOrder("SUNNY", "CLOUDY", "RAINY", "SNOWY");
    }

    @Test
    void externalMasterDataWrites_rejectFinancialSensitiveFieldsAndCreateOnlyMutations() {
        Map<String, List<String>> sensitiveFields = Map.of(
                "WORKER", List.of("defaultDailyWage", "taxType", "bankName", "bankAccount", "bankAccountName"),
                "SUPPLIER", List.of("taxNo", "taxPercent", "bankName", "bankAccount", "bankAddress"),
                "CATALOG", List.of("refUnitPrice", "defaultInvoiceType", "defaultTaxPercent"),
                "MACHINE", List.of("defaultDailyRate", "fuelIncluded", "repairIncluded"));
        for (Map.Entry<String, List<String>> entry : sensitiveFields.entrySet()) {
            ErpResourceSpec spec = catalog.get(entry.getKey());
            for (String field : entry.getValue()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", 1L);
                row.put("name", "外部写入测试");
                row.put(field, "1");
                List<String> errors = catalog.validateWriteFieldWhitelist(spec, "UPDATE", row);
                assertThat(errors)
                        .as("%s.%s should not be externally writable", entry.getKey(), field)
                        .anyMatch(error -> error.contains(field) && error.contains("白名单"));
            }
        }

        ErpResourceSpec machine = catalog.get("MACHINE");
        for (String field : List.of("ownershipType", "supplierId")) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", 1L);
            row.put("name", "外部写入测试");
            row.put(field, "supplierId".equals(field) ? 2L : "OWNED");
            List<String> errors = catalog.validateWriteFieldWhitelist(machine, "UPDATE", row);
            assertThat(errors)
                    .as("MACHINE.%s should be createOnly", field)
                    .anyMatch(error -> error.contains(field) && error.contains("CREATE"));
        }
        Map<String, List<String>> createOnlyFields = Map.of(
                "WORKER", List.of("workTypeId"),
                "TEAM", List.of("workTypeId"),
                "CATALOG", List.of("supplierId", "unit"));
        for (Map.Entry<String, List<String>> createOnlyField : createOnlyFields.entrySet()) {
            ErpResourceSpec spec = catalog.get(createOnlyField.getKey());
            for (String field : createOnlyField.getValue()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", 1L);
                row.put("name", "外部写入测试");
                row.put(field, "1");
                List<String> errors = catalog.validateWriteFieldWhitelist(spec, "UPDATE", row);
                assertThat(errors)
                        .as("%s.%s should be createOnly", createOnlyField.getKey(), field)
                        .anyMatch(error -> error.contains(field) && error.contains("CREATE"));
            }
        }

        List<String> createErrors = catalog.validateWriteFieldWhitelist(
                catalog.get("WORKER"), "CREATE",
                Map.of("name", "张三", "idCard", "321102199001011234", "defaultDailyWage", 320));
        assertThat(createErrors).anyMatch(error -> error.contains("defaultDailyWage") && error.contains("白名单"));
    }

    @Test
    void allWritableExamples_passWriteFieldWhitelistWithoutErrors() throws Exception {
        for (ErpResourceSpec spec : catalog.listAll()) {
            if (!spec.isWritable()) {
                continue;
            }
            assertThat(spec.getWriteExample())
                    .as("Writable resource %s must provide writeExample", spec.getCode())
                    .isNotBlank();
            Map<String, Object> exampleMap = objectMapper.readValue(
                    spec.getWriteExample(), new TypeReference<>() {});
            String action = spec.getWriteActions().contains("CREATE")
                    ? "CREATE"
                    : spec.getWriteActions().get(0);
            List<String> errors = catalog.validateWriteFieldWhitelist(spec, action, exampleMap);
            assertThat(errors)
                    .as("writeExample of %s must pass catalog whitelist validation", spec.getCode())
                    .isEmpty();
        }
    }

    private static List<String> writeFieldNames(ErpResourceSpec spec) {
        return spec.getWriteFields().stream()
                .map(ErpResourceSpec.FieldSpec::getName)
                .toList();
    }

    private static ErpResourceSpec.FieldSpec findWriteField(ErpResourceSpec spec, String fieldName) {
        return spec.getWriteFields().stream()
                .filter(field -> fieldName.equals(field.getName()))
                .findFirst()
                .orElseThrow();
    }

}

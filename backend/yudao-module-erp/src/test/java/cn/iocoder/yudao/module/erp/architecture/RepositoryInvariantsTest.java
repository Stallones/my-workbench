package cn.iocoder.yudao.module.erp.architecture;

import cn.iocoder.yudao.module.erp.construction.dal.dataobject.finance.ErpFinPaymentItemDO;
import cn.iocoder.yudao.module.erp.construction.dal.dataobject.project.ErpContractDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseInDO;
import com.baomidou.mybatisplus.annotation.TableName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 仓库工程不变量与运行态守卫测试：用可执行检查替代纯文档约束（FIN-1 / DB-2 / DB-3 / RUNTIME-1 / RUNTIME-2）。
 */
class RepositoryInvariantsTest {

    private static final Pattern MIGRATION_NAME_PATTERN =
            Pattern.compile("^V([1-9][0-9]*)__[a-z0-9_]+\\.sql$");

    private static final Pattern COST_LEDGER_WRITE_PATTERN = Pattern.compile(
            "\\bprojectCostMapper\\.(?:insert|update|delete|reactivate)\\w*\\s*\\(");

    private static final Pattern CASH_FLOW_MAPPER_WRITE_PATTERN = Pattern.compile(
            "\\b(?:paymentMapper|ownerReceiptMapper|accountTransferMapper|otherEntryMapper)\\.(?:insert|update)\\w*\\s*\\(");

    private static final Pattern FUND_GUARD_CALL_PATTERN = Pattern.compile(
            "\\bfundBalanceGuard\\.(?:validateSufficient|validateAccountFlowDate|validateTransfer)\\s*\\(");

    private static final Pattern STOCK_LEDGER_WRITE_PATTERN = Pattern.compile(
            "\\b(?:stockMapper|stockBatchMapper|batchMapper|stockBatchItemMapper|batchItemMapper|stockRecordMapper)"
                    + "\\.(?:insert|update|delete)\\w*\\s*\\(");

    private static final Pattern ATTACHMENT_WRITE_PATTERN = Pattern.compile(
            "\\battachmentMapper\\.(?:insert|update|delete)\\w*\\s*\\(");

    private static final Pattern EXTERNAL_PROCESS_PATTERN = Pattern.compile(
            "\\bProcessBuilder\\b|Runtime\\.getRuntime\\(\\)\\.exec\\b");

    private static final Pattern UPDATE_CALL_PATTERN = Pattern.compile("\\.update\\s*\\(");

    private static final Pattern WRAPPER_SET_PATTERN = Pattern.compile("\\.set\\s*\\(");

    private static final Pattern WRAPPER_INIT_PATTERN = Pattern.compile(
            "(?:LambdaUpdateWrapper|UpdateWrapper)(?:\\s*<[^>]*>)?\\s+(\\w+)\\s*=");

    private static final Pattern METHOD_DECLARATION_PATTERN = Pattern.compile(
            "(?m)^\\s*(?:public|protected|private)\\s+"
                    + "(?:(?:static|final|synchronized)\\s+)*"
                    + "[\\w.$<>?,\\[\\]\\s]+\\s+(\\w+)\\s*\\([^;{}]*\\)\\s*"
                    + "(?:throws\\s+[^{]+)?\\{");

    private static final Pattern INCLUDING_DELETED_CALL_PATTERN = Pattern.compile(
            "\\b\\w*IncludingDeleted\\w*\\s*\\(");

    private static final Pattern ARCHIVE_NAME_GUARD_PATTERN = Pattern.compile(
            "(?:StrUtil\\.)?is(?:Not)?Blank\\s*\\([^;{}]*?\\."
                    + "(?:getWorkerName|getWorkerCode|getWorkerNo|getWorkTypeName"
                    + "|getItemCode|getItemName)\\s*\\(\\s*\\)");

    private static final Pattern CONFIRM_USER_RECEIVER_PATTERN = Pattern.compile(
            "\\b(\\w+)\\.setConfirmedBy\\s*\\(");

    private static final Pattern LEGACY_FINANCE_OR_CUSTOMER_IMPORT_PATTERN = Pattern.compile(
            "(?m)^\\s*import\\s+(?:static\\s+)?(cn\\.iocoder\\.yudao\\.module\\.erp\\.service\\.(?:finance|customer)\\.[\\w.*]+)\\s*;");

    private static final Set<String> ALLOWED_MASTER_DATA_ADAPTER_LEGACY_IMPORTS = Set.of(
            "cn.iocoder.yudao.module.erp.service.finance.ErpAccountService",
            "cn.iocoder.yudao.module.erp.service.customer.ErpCustomerService");

    // ========== 1. Live Repository Invariant Checks ==========

    @Test
    void fin1_costAndStockLedgers_haveSingleWriteOwner_andProfitReportUsesCostLedger() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> erpSources = readJavaSources(repoRoot.resolve("backend/yudao-module-erp/src/main/java"));

        assertThat(findCostLedgerWriteViolations(erpSources)).isEmpty();
        assertThat(findStockLedgerWriteViolations(erpSources)).isEmpty();

        String profitMapperSource = Files.readString(repoRoot.resolve(
                "backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/construction/dal/mysql/report/"
                        + "ErpProjectProfitReportMapper.java"), StandardCharsets.UTF_8);
        assertThat(findProfitReportCostSourceViolations(profitMapperSource)).isEmpty();
    }

    @Test
    void fin2_cashFlowWritersAndOpening_enforceAccountOpeningDateGuard() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> erpSources = readJavaSources(repoRoot.resolve("backend/yudao-module-erp/src/main/java"));

        assertThat(findFundOpeningGuardViolations(erpSources)).isEmpty();
    }

    @Test
    void sto2_documentAttachments_haveSingleWriteOwner() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> erpSources = readJavaSources(repoRoot.resolve("backend/yudao-module-erp/src/main/java"));

        assertThat(findAttachmentWriteViolations(erpSources)).isEmpty();
    }

    @Test
    void db2_flywayMigrations_areImmutableAndWellNamed() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> frozenChecksums = loadFrozenChecksums();
        assertThat(frozenChecksums).isNotEmpty();

        Path migrationDir = repoRoot.resolve("backend/yudao-server/src/main/resources/db/migration");
        Map<String, String> actualChecksums = new TreeMap<>();
        try (Stream<Path> files = Files.list(migrationDir)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                actualChecksums.put(file.getFileName().toString(), sha256Hex(Files.readAllBytes(file)));
            }
        }

        assertThat(findMigrationViolations(frozenChecksums, actualChecksums)).isEmpty();
    }

    @Test
    void db3_mybatisPlusEntityUpdates_doNotUseUnconditionalWrapperSet() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> sources = new LinkedHashMap<>();
        for (String module : List.of("yudao-module-erp", "yudao-module-mcp", "yudao-module-agent")) {
            sources.putAll(readJavaSources(repoRoot.resolve("backend/" + module + "/src/main/java")));
        }

        assertThat(findDb3Violations(sources)).isEmpty();
    }

    @Test
    void runtime1_productionRuntime_isSelfContainedAndPureJava() throws IOException {
        Path repoRoot = resolveRepoRoot();
        String dockerfile = Files.readString(repoRoot.resolve("deploy/Dockerfile.backend"), StandardCharsets.UTF_8);
        String composeProd = Files.readString(repoRoot.resolve("deploy/docker-compose.prod.yaml"), StandardCharsets.UTF_8);

        Map<String, String> sources = new LinkedHashMap<>();
        for (String module : List.of("yudao-module-erp", "yudao-module-mcp", "yudao-module-agent")) {
            sources.putAll(readJavaSources(repoRoot.resolve("backend/" + module + "/src/main/java")));
        }

        assertThat(findRuntime1Violations(dockerfile, composeProd, sources)).isEmpty();
    }

    @Test
    void runtime2_andDatasourceAndFlywayProdConfigs_matchInvariants() throws IOException {
        Path repoRoot = resolveRepoRoot();
        String composeProd = Files.readString(repoRoot.resolve("deploy/docker-compose.prod.yaml"), StandardCharsets.UTF_8);
        String appLocal = Files.readString(
                repoRoot.resolve("backend/yudao-server/src/main/resources/application-local.yaml"),
                StandardCharsets.UTF_8);
        String appProd = Files.readString(
                repoRoot.resolve("backend/yudao-server/src/main/resources/application-prod.yaml"),
                StandardCharsets.UTF_8);

        assertThat(findRuntime2Violations(composeProd)).isEmpty();
        assertThat(findDatasourceAndFlywayConfigViolations(appLocal, appProd)).isEmpty();
    }

    @Test
    void erpReferenceIntegrity_auditAndConfirmationWritesUseSharedOwner() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> sources = readJavaSources(
                repoRoot.resolve("backend/yudao-module-erp/src/main/java"));

        assertThat(findAuditWriteViolations(sources)).isEmpty();
    }

    @Test
    void erpReferenceIntegrity_readPathsAlwaysPreferArchiveNames() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> sources = readJavaSources(
                repoRoot.resolve("backend/yudao-module-erp/src/main/java"));

        assertThat(findArchiveNameGuardViolations(sources)).isEmpty();
    }

    @Test
    void erpReferenceIntegrity_writeAndValidationPathsDoNotUseIncludingDeletedLookups()
            throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> sources = readJavaSources(
                repoRoot.resolve("backend/yudao-module-erp/src/main/java"));

        assertThat(findIncludingDeletedWriteViolations(sources)).isEmpty();
    }

    @Test
    void erpReferenceIntegrity_reimburseMapperDoesNotSearchNamesOnIdentityRows()
            throws IOException {
        Path repoRoot = resolveRepoRoot();
        String mapperSource = Files.readString(repoRoot.resolve(
                "backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/construction/"
                        + "dal/mysql/finance/ErpFinReimburseMapper.java"), StandardCharsets.UTF_8);

        assertThat(findReimburseIdentityNameSearchViolations(mapperSource)).isEmpty();
    }

    @Test
    void pricingSingleSource_forbidsLegacyBoqOrQuotaWritesAndMeasuredAccumulators() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> sources = readJavaSources(
                repoRoot.resolve("backend/yudao-module-erp/src/main/java"));

        assertThat(findPricingSingleSourceViolations(sources)).isEmpty();
    }

    @Test
    void reimburseAndAttachmentSingleSource_forbidsDualColumnsAndRetiredTableWrites() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> sources = readJavaSources(
                repoRoot.resolve("backend/yudao-module-erp/src/main/java"));

        assertThat(findReimburseAndRetiredSingleSourceViolations(sources)).isEmpty();
    }

    @Test
    void legacyDependencies_constructionAndMcp_doNotImportRetiredFinanceOrCustomerServices() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Map<String, String> sources = new LinkedHashMap<>();
        sources.putAll(readJavaSources(repoRoot.resolve(
                "backend/yudao-module-erp/src/main/java/cn/iocoder/yudao/module/erp/construction")));
        sources.putAll(readJavaSources(repoRoot.resolve(
                "backend/yudao-module-mcp/src/main/java")));

        assertThat(findLegacyFinanceAndCustomerImportViolations(sources)).isEmpty();
    }

    @Test
    void opsAndBoundaryConfigs_enforceCommonLoopbackProdBackupSafetyAndGitignore() throws IOException {
        Path repoRoot = resolveRepoRoot();
        String composeCommon = Files.readString(repoRoot.resolve("deploy/docker-compose.common.yaml"), StandardCharsets.UTF_8);
        String composeProd = Files.readString(repoRoot.resolve("deploy/docker-compose.prod.yaml"), StandardCharsets.UTF_8);
        String appLocal = Files.readString(
                repoRoot.resolve("backend/yudao-server/src/main/resources/application-local.yaml"),
                StandardCharsets.UTF_8);
        String appProd = Files.readString(
                repoRoot.resolve("backend/yudao-server/src/main/resources/application-prod.yaml"),
                StandardCharsets.UTF_8);
        String gitignore = Files.readString(repoRoot.resolve(".gitignore"), StandardCharsets.UTF_8);

        assertThat(findCommonComposeLoopbackViolations(composeCommon)).isEmpty();
        assertThat(findProdBackupSafetyViolations(composeProd)).isEmpty();
        assertThat(findBackupDefaultViolations(composeProd, appLocal, appProd)).isEmpty();
        assertThat(findGitignoreSecretBoundaryViolations(gitignore)).isEmpty();
    }

    @Test
    void aiOperatorRedline_v78RevokesAndSubsequentMigrationsDoNotRegrantForbiddenPermissions() throws IOException {
        Path repoRoot = resolveRepoRoot();
        Path migrationDir = repoRoot.resolve("backend/yudao-server/src/main/resources/db/migration");
        Map<String, String> migrations = new TreeMap<>();
        try (Stream<Path> files = Files.list(migrationDir)) {
            for (Path file : files.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".sql")).sorted().toList()) {
                migrations.put(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8));
            }
        }

        assertThat(findAiOperatorRedlineViolations(migrations)).isEmpty();
    }

    @Test
    void db4_doEntities_matchFlywaySchemaColumns() throws IOException, ClassNotFoundException {
        Path sourceRoot = resolveRepoRoot().resolve("backend/yudao-module-erp/src/main/java");
        FlywaySchemaRegistry registry = FlywaySchemaRegistry.current();
        List<String> violations = new ArrayList<>();
        int scannedErpDos = 0;

        try (Stream<Path> files = Files.walk(sourceRoot)) {
            List<Path> doFiles = files
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith("DO.java"))
                    .sorted()
                    .toList();
            for (Path file : doFiles) {
                String rel = sourceRoot.relativize(file).toString().replace('\\', '/');
                String className = rel.substring(0, rel.length() - ".java".length()).replace('/', '.');
                Class<?> clazz = Class.forName(className);
                if (FlywaySchemaRegistry.resolveErpTableName(clazz) == null) {
                    continue;
                }
                scannedErpDos++;
                violations.addAll(registry.validateEntityColumns(clazz));
            }
        }

        assertThat(scannedErpDos).as("Expected > 50 ERP DO classes scanned against Flyway schema").isGreaterThan(50);
        assertThat(violations).isEmpty();
    }

    // ========== 2. Negative Self-Tests (Proving Each Enforcer Catches Real Violations) ==========

    @Test
    void negativeSelfTest_fin1_catchesRogueCostOrStockWriteAndDirectTableQuery() {
        Map<String, String> badSources = Map.of(
                "ErpBadFinanceServiceImpl.java",
                "public void post() { projectCostMapper.insert(costDO); }",
                "ErpBadPurchaseServiceImpl.java",
                "public void deduct() { stockMapper.updateCountIncrement(1L, delta, false); }"
        );

        assertThat(findCostLedgerWriteViolations(badSources))
                .singleElement()
                .satisfies(msg -> assertThat(msg).contains("ErpProjectCostService"));
        assertThat(findStockLedgerWriteViolations(badSources))
                .singleElement()
                .satisfies(msg -> assertThat(msg).contains("ErpStockLedgerService"));

        String badReport = """
                @Select("SELECT project_id, SUM(amount) FROM erp_payroll GROUP BY project_id")
                List<ProjectCostRow> selectCostAmounts(Collection<Long> projectIds);
                """;
        assertThat(findProfitReportCostSourceViolations(badReport))
                .isNotEmpty()
                .anyMatch(msg -> msg.contains("erp_project_cost"));
    }

    @Test
    void negativeSelfTest_fin2_catchesUncheckedCashFlowWriterOrOpeningSave() {
        Map<String, String> badSources = Map.of(
                "ErpFinOwnerReceiptServiceImpl.java",
                """
                        class ErpFinOwnerReceiptServiceImpl {
                            void postOwnerReceipt(ErpFinOwnerReceiptDO receipt) {
                                ownerReceiptMapper.insert(receipt);
                            }
                        }
                        """,
                "ErpFundBalanceGuard.java",
                """
                        class ErpFundBalanceGuard {
                            public void validateSufficient(Long accountId, BigDecimal amount, LocalDate bizDate) {
                                erpAdapter.getAccountForUpdate(accountId);
                            }
                            public void validateAccountFlowDate(Long accountId, LocalDate bizDate) {
                                validateBizDateNotBeforeOpening(accountId, bizDate);
                            }
                            public void validateTransfer(Long fromId, Long toId, BigDecimal amount, LocalDate d) {
                                validateBizDateNotBeforeOpening(fromId, d);
                            }
                        }
                        """,
                "ErpFundLedgerServiceImpl.java",
                """
                        class ErpFundLedgerServiceImpl {
                            public Long saveAccountOpening(ReqVO reqVO) {
                                accountOpeningMapper.insert(opening);
                                return opening.getId();
                            }
                        }
                        """
        );

        assertThat(findFundOpeningGuardViolations(badSources))
                .hasSize(3)
                .anyMatch(msg -> msg.contains("ErpFinOwnerReceiptServiceImpl.java")
                        && msg.contains("ErpFundBalanceGuard#validateSufficient / validateAccountFlowDate / validateTransfer"))
                .anyMatch(msg -> msg.contains("ErpFundBalanceGuard.java")
                        && msg.contains("validateSufficient")
                        && msg.contains("validateBizDateNotBeforeOpening"))
                .anyMatch(msg -> msg.contains("ErpFundLedgerServiceImpl.java")
                        && msg.contains("validateOpeningDateNotAfterPostedFlows"));
    }

    @Test
    void negativeSelfTest_sto2_catchesRogueAttachmentWrite() {
        Map<String, String> badSources = Map.of(
                "ErpBadWorkLogServiceImpl.java",
                "public void save() { attachmentMapper.insert(att); }"
        );

        assertThat(findAttachmentWriteViolations(badSources))
                .singleElement()
                .satisfies(msg -> assertThat(msg).contains("ErpDocumentAttachmentService"));
    }

    @Test
    void negativeSelfTest_pricingSingleSource_catchesLegacyWritesAndMeasuredAccumulators() {
        Map<String, String> badSources = Map.of(
                "ErpBadBoqWriter.java",
                "public void save() { boqItemMapper.updateById(item); }",
                "ErpBadQuotaSql.java",
                "@Update(\"UPDATE erp_eng_quota SET measured_quantity = 1 WHERE id = #{id}\") void hack();",
                "ErpBadAccumulator.java",
                "public void acc() { pricingItemService.accumulateMeasured(1L, qty, amt); }",
                "ErpPricingItemDO.java",
                "public class ErpPricingItemDO { private BigDecimal measuredQuantity; }",
                "ErpBadPricingSql.java",
                "@Update(\"UPDATE erp_pricing_item SET measured_amount = 0 WHERE id = #{id}\") void reset();"
        );

        assertThat(findPricingSingleSourceViolations(badSources))
                .hasSize(5)
                .anyMatch(msg -> msg.contains("ErpBadBoqWriter.java"))
                .anyMatch(msg -> msg.contains("ErpBadQuotaSql.java"))
                .anyMatch(msg -> msg.contains("ErpBadAccumulator.java"))
                .anyMatch(msg -> msg.contains("ErpPricingItemDO.java"))
                .anyMatch(msg -> msg.contains("ErpBadPricingSql.java"));
    }

    @Test
    void negativeSelfTest_reimburseAndRetiredSingleSource_catchesDualColumnsAndRetiredWrites() {
        Map<String, String> badSources = Map.of(
                "ErpFinReimburseDO.java",
                "public class ErpFinReimburseDO { private BigDecimal amount; private LocalDate expenseDate; private String proofImages; }",
                "ErpEngChangeOrderDO.java",
                "public class ErpEngChangeOrderDO { private String imageUrlsJson; }",
                "ErpBadLoanDao.java",
                "@Update(\"UPDATE erp_fin_loan SET balance_amount = 0 WHERE id = #{id}\") void hack();",
                "ErpBadLegacyPayDao.java",
                "@Insert(\"INSERT INTO erp_finance_payment (id) VALUES (1)\") void hack();"
        );

        assertThat(findReimburseAndRetiredSingleSourceViolations(badSources))
                .hasSize(6)
                .anyMatch(msg -> msg.contains("amount"))
                .anyMatch(msg -> msg.contains("expenseDate"))
                .anyMatch(msg -> msg.contains("proofImages"))
                .anyMatch(msg -> msg.contains("imageUrlsJson"))
                .anyMatch(msg -> msg.contains("ErpBadLoanDao.java"))
                .anyMatch(msg -> msg.contains("ErpBadLegacyPayDao.java"));
    }

    @Test
    void negativeSelfTest_db2_catchesModifiedMissingOrDuplicateMigration() {
        Map<String, String> frozen = Map.of("V1__erp_schema.sql", "abc123");

        assertThat(findMigrationViolations(frozen, Map.of("V1__erp_schema.sql", "tampered")))
                .singleElement()
                .satisfies(msg -> assertThat(msg).contains("V<n>__*.sql"));

        assertThat(findMigrationViolations(frozen, Map.of("V1__renamed.sql", "abc123")))
                .anyMatch(msg -> msg.contains("missing") && msg.contains("V1__erp_schema.sql"));

        assertThat(findMigrationViolations(frozen, Map.of(
                "V1__erp_schema.sql", "abc123",
                "V71__first.sql", "111",
                "V71__second.sql", "222")))
                .singleElement()
                .satisfies(msg -> assertThat(msg).contains("duplicate version V71"));
    }

    @Test
    void negativeSelfTest_db3_catchesInlineAndVariableTwoArgWrapperSet() {
        String inlineViolation = """
                class BadService {
                    void save(FooDO entity) {
                        fooMapper.update(entity, new LambdaUpdateWrapper<FooDO>()
                                .eq(FooDO::getId, entity.getId())
                                .set(FooDO::getRemark, null));
                    }
                }
                """;
        String varViolation = """
                class BadService {
                    void save(FooDO entity) {
                        LambdaUpdateWrapper<FooDO> wrapper = new LambdaUpdateWrapper<FooDO>()
                                .eq(FooDO::getId, entity.getId());
                        wrapper.set(FooDO::getRemark, null);
                        fooMapper.update(entity, wrapper);
                    }
                }
                """;

        assertThat(findDb3Violations(Map.of("Inline.java", inlineViolation)))
                .singleElement()
                .satisfies(msg -> assertThat(msg)
                        .contains(".set(entity.getX() == null, ...)")
                        .contains("mapper.update(null, wrapper)"));

        assertThat(findDb3Violations(Map.of("Var.java", varViolation)))
                .singleElement()
                .satisfies(msg -> assertThat(msg).contains("2-arg .set("));
    }

    @Test
    void negativeSelfTest_runtime1_catchesMissingFontsHostMountAndProcessBuilder() {
        String badDockerfile = "FROM eclipse-temurin:17-jre\nRUN apt-get install -y libreoffice\n";
        String badCompose = "services:\n  workbench-backend:\n    volumes:\n      - /mnt/c/Windows/Fonts:/fonts\n";
        Map<String, String> badSources = Map.of(
                "PdfHelper.java", "void run() { new ProcessBuilder(\"soffice\"); }"
        );

        List<String> violations = findRuntime1Violations(badDockerfile, badCompose, badSources);
        assertThat(violations)
                .anyMatch(msg -> msg.contains("fonts-arphic-uming"))
                .anyMatch(msg -> msg.contains("libreoffice"))
                .anyMatch(msg -> msg.contains("/mnt/c/Windows/Fonts"))
                .anyMatch(msg -> msg.contains("ProcessBuilder"));
    }

    @Test
    void negativeSelfTest_runtime2AndConfigs_catchLoopbackAndDruidPreparedCache() {
        String badCompose = "services:\n  workbench-backend:\n    environment:\n      DB_HOST: 127.0.0.1\n";
        assertThat(findRuntime2Violations(badCompose))
                .anyMatch(msg -> msg.contains("127.0.0.1"))
                .anyMatch(msg -> msg.contains("host.docker.internal"));

        String badLocal = "pool-prepared-statements: true\nmax-pool-prepared-statement-per-connection-size: 20\n";
        String badProd = "pool-prepared-statements: false\nvalidate-on-migrate: false\n";
        assertThat(findDatasourceAndFlywayConfigViolations(badLocal, badProd))
                .anyMatch(msg -> msg.contains("application-local.yaml"))
                .anyMatch(msg -> msg.contains("validate-on-migrate: true"));
    }

    @Test
    void negativeSelfTest_erpReferenceIntegrity_catchesNameGuardsAndBypassedOwners() {
        Map<String, String> sources = Map.of(
                "ErpMealRecordServiceImpl.java",
                """
                        class ErpMealRecordServiceImpl {
                            private void buildDetailRespVO(DetailVO itemVO) {
                                if (StrUtil.isBlank(itemVO.getWorkerName())) {
                                    itemVO.setWorkerName("旧名");
                                }
                            }
                        }
                        """,
                "ErpMachineServiceImpl.java",
                """
                        class ErpMachineServiceImpl {
                            public void updateMachine(MachineDO machine) {
                                machine.setUpdater(SecurityFrameworkUtils.getLoginUserNickname());
                            }
                        }
                        """,
                "ErpBadWorkerServiceImpl.java",
                """
                        class ErpBadWorkerServiceImpl {
                            public void updateWorker(WorkerDO worker) {
                                archiveLookupMapper.selectWorkersIncludingDeleted(List.of(worker.getId()));
                            }
                        }
                        """,
                "ErpMachineShiftServiceImpl.java",
                """
                        class ErpMachineShiftServiceImpl {
                            public void confirm(MachineShiftDO shift, String nickname) {
                                shift.setConfirmedBy(nickname);
                            }
                        }
                        """
        );

        assertThat(findAuditWriteViolations(sources))
                .anyMatch(msg -> msg.contains("getLoginUserNickname"))
                .anyMatch(msg -> msg.contains("setConfirmedBy"));
        assertThat(findArchiveNameGuardViolations(sources))
                .singleElement()
                .satisfies(msg -> msg.contains("itemVO"));
        assertThat(findIncludingDeletedWriteViolations(sources))
                .singleElement()
                .satisfies(msg -> msg.contains("updateWorker"));

        String badMapper = """
                class ErpFinReimburseMapper {
                    void selectPage(ReqVO reqVO) {
                        wrapper.and(reqVO.getClaimantName() != null,
                                w -> w.like(ErpFinReimburseDO::getClaimantName, reqVO.getClaimantName()));
                    }
                }
                """;
        assertThat(findReimburseIdentityNameSearchViolations(badMapper))
                .singleElement()
                .satisfies(msg -> msg.contains("claimant_id IS NULL"));
    }

    @Test
    void negativeSelfTest_legacyDependencies_catchesUnauthorizedFinanceOrCustomerImports() {
        Map<String, String> sources = new LinkedHashMap<>();
        sources.put("construction/framework/masterdata/ErpMasterDataAdapterImpl.java", """
                package cn.iocoder.yudao.module.erp.construction.framework.masterdata;
                import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
                import cn.iocoder.yudao.module.erp.service.customer.ErpCustomerService;
                public class ErpMasterDataAdapterImpl {}
                """);
        assertThat(findLegacyFinanceAndCustomerImportViolations(sources)).isEmpty();

        Map<String, String> badSources = new LinkedHashMap<>();
        badSources.put("construction/framework/masterdata/ErpMasterDataAdapterImpl.java", """
                import cn.iocoder.yudao.module.erp.service.finance.ErpFinancePaymentService;
                public class ErpMasterDataAdapterImpl {}
                """);
        badSources.put("construction/service/finance/BadFinanceServiceImpl.java", """
                import cn.iocoder.yudao.module.erp.service.customer.*;
                public class BadFinanceServiceImpl {}
                """);
        badSources.put("yudao-module-mcp/src/main/java/BadMcpTool.java", """
                import cn.iocoder.yudao.module.erp.service.finance.ErpAccountService;
                public class BadMcpTool {}
                """);

        assertThat(findLegacyFinanceAndCustomerImportViolations(badSources))
                .hasSize(3)
                .anyMatch(msg -> msg.contains("ErpFinancePaymentService"))
                .anyMatch(msg -> msg.contains("service.customer.*"))
                .anyMatch(msg -> msg.contains("BadMcpTool.java"));
    }

    @Test
    void negativeSelfTest_opsAndBoundaryConfigs_catchExposedPortsUnsafeBackupAndMissingGitignore() {
        String badCommon = """
                services:
                  postgresql:
                    ports:
                      - "5433:5432"
                  minio:
                    ports:
                      - "0.0.0.0:9000:9000"
                      - "127.0.0.1:9001:9001"
                """;
        assertThat(findCommonComposeLoopbackViolations(badCommon))
                .hasSize(2)
                .anyMatch(msg -> msg.contains("5433:5432"))
                .anyMatch(msg -> msg.contains("0.0.0.0:9000:9000"));

        String badProd = """
                services:
                  workbench-backend:
                    environment:
                      ERP_BACKUP_ENABLED: ${ERP_BACKUP_ENABLED:-false}
                      ERP_BACKUP_ENV: DEV
                      ERP_BACKUP_ALLOW_DEV_REFRESH: "true"
                """;
        assertThat(findProdBackupSafetyViolations(badProd))
                .hasSize(2)
                .anyMatch(msg -> msg.contains("ERP_BACKUP_ENV"))
                .anyMatch(msg -> msg.contains("ERP_BACKUP_ALLOW_DEV_REFRESH"));

        String badProdApp = """
                  backup:
                    enabled: ${ERP_BACKUP_ENABLED:false}
                """;
        String badLocalApp = """
                  backup:
                    enabled: ${ERP_BACKUP_ENABLED:true}
                """;
        assertThat(findBackupDefaultViolations(badProd, badLocalApp, badProdApp))
                .hasSize(3)
                .anyMatch(msg -> msg.contains("docker-compose.prod.yaml"))
                .anyMatch(msg -> msg.contains("application-prod.yaml"))
                .anyMatch(msg -> msg.contains("application-local.yaml"));

        String badGitignore = "# /.local/\n*.log\n";
        assertThat(findGitignoreSecretBoundaryViolations(badGitignore))
                .hasSize(2)
                .anyMatch(msg -> msg.contains(".local"))
                .anyMatch(msg -> msg.contains("_ref"));
    }

    @Test
    void negativeSelfTest_aiOperatorRedline_catchesMissingV78RevokeOrRegrant() {
        Map<String, String> missingRevoke = Map.of(
                "V78__erp_ai_operator_permission_tighten.sql",
                "UPDATE system_role_menu rm SET deleted = 1 FROM system_role r, system_menu m WHERE r.code = 'ai_operator' AND m.permission IN ('erp:meal-record:confirm');"
        );
        assertThat(findAiOperatorRedlineViolations(missingRevoke))
                .hasSize(5)
                .anyMatch(msg -> msg.contains("erp:meal-record:unconfirm"))
                .anyMatch(msg -> msg.contains("erp:purchase-in:update-status"));

        Map<String, String> regrant = Map.of(
                "V78__erp_ai_operator_permission_tighten.sql",
                """
                        UPDATE system_role_menu rm SET deleted = 1
                        FROM system_role r, system_menu m
                        WHERE r.code = 'ai_operator' AND m.permission IN (
                            'erp:meal-record:confirm', 'erp:meal-record:unconfirm', 'erp:meal-record:delete',
                            'erp:construction-log:delete', 'erp:purchase-order:update-status', 'erp:purchase-in:update-status'
                        );
                        """,
                "V79__bad_regrant.sql",
                """
                        INSERT INTO system_role_menu (role_id, menu_id)
                        SELECT r.id, m.id FROM system_role r, system_menu m
                        WHERE r.code = 'ai_operator' AND m.permission = 'erp:meal-record:confirm';
                        """
        );
        assertThat(findAiOperatorRedlineViolations(regrant))
                .singleElement()
                .satisfies(msg -> assertThat(msg)
                        .contains("V79__bad_regrant.sql")
                        .contains("erp:meal-record:confirm"));
    }

    @Test
    void negativeSelfTest_db4_catchesRealPastNotNullMismatchesAndMissingColumns() {
        // Real past mistake #1 (commit 8f25fb80): owner/supplement contract inserted with partyType = null before V83
        ErpContractDO supplement = ErpContractDO.builder()
                .no("HT20261231000001")
                .projectId(1L)
                .name("一车间蝶阀拆除补充合同")
                .contractType("SUPPLEMENT")
                .partyType(null)
                .build();
        assertThat(FlywaySchemaRegistry.loadThrough(82).validateInsert(supplement, "negativeSelfTest"))
                .anySatisfy(msg -> assertThat(msg)
                        .contains("erp_contract.party_type")
                        .contains("V11__erp_project_core.sql")
                        .contains("DROP NOT NULL"));
        assertThat(FlywaySchemaRegistry.current().validateInsert(supplement, "negativeSelfTest")).isEmpty();

        // Real past mistake #2 (fixed in V47): purchase_in draft inserted with accountId = null before V47
        ErpPurchaseInDO purchaseIn = ErpPurchaseInDO.builder()
                .no("CGRK20261201000001")
                .status(10)
                .supplierId(1L)
                .accountId(null)
                .inTime(LocalDateTime.of(2026, 12, 1, 10, 0))
                .build();
        assertThat(FlywaySchemaRegistry.loadThrough(46).validateInsert(purchaseIn, "negativeSelfTest"))
                .anySatisfy(msg -> assertThat(msg)
                        .contains("erp_purchase_in.account_id")
                        .contains("DROP NOT NULL"));
        assertThat(FlywaySchemaRegistry.loadThrough(47).validateInsert(purchaseIn, "negativeSelfTest"))
                .noneMatch(msg -> msg.contains("erp_purchase_in.account_id"));

        // Live bug #3 (caught by FlywayInsertNullabilityGuard and fixed in V84): manual OTHER payment item bizId = null
        ErpFinPaymentItemDO paymentItem = ErpFinPaymentItemDO.builder()
                .paymentId(1L)
                .bizType("OTHER")
                .bizId(null)
                .build();
        assertThat(FlywaySchemaRegistry.loadThrough(83).validateInsert(paymentItem, "negativeSelfTest"))
                .anySatisfy(msg -> assertThat(msg)
                        .contains("erp_fin_payment_item.biz_id")
                        .contains("V13__erp_finance.sql")
                        .contains("DROP NOT NULL"));
        assertThat(FlywaySchemaRegistry.current().validateInsert(paymentItem, "negativeSelfTest")).isEmpty();

        // Missing DO column detection
        assertThat(FlywaySchemaRegistry.current().validateEntityColumns(DummyBadContractDO.class))
                .singleElement()
                .satisfies(msg -> assertThat(msg).contains("erp_contract.non_existent_column"));
    }

    @TableName("erp_contract")
    private static final class DummyBadContractDO {
        @SuppressWarnings("unused")
        private String nonExistentColumn;
    }

    // ========== 3. Pure Check Implementations ==========

    static List<String> findCostLedgerWriteViolations(Map<String, String> sources) {
        List<String> violations = new ArrayList<>();
        sources.forEach((path, content) -> {
            if (path.endsWith("ErpProjectCostServiceImpl.java")) {
                return;
            }
            String stripped = stripCommentsAndStrings(content);
            Matcher matcher = COST_LEDGER_WRITE_PATTERN.matcher(stripped);
            if (matcher.find()) {
                violations.add(path + ": direct cost ledger mutation (" + matcher.group().trim()
                        + "); use ErpProjectCostService instead (FIN-1).");
            }
        });
        return violations;
    }

    static List<String> findStockLedgerWriteViolations(Map<String, String> sources) {
        List<String> violations = new ArrayList<>();
        sources.forEach((path, content) -> {
            if (path.endsWith("ErpStockLedgerServiceImpl.java")) {
                return;
            }
            String stripped = stripCommentsAndStrings(content);
            Matcher matcher = STOCK_LEDGER_WRITE_PATTERN.matcher(stripped);
            if (matcher.find()) {
                violations.add(path + ": direct stock/batch/record mutation (" + matcher.group().trim()
                        + "); use ErpStockLedgerService.post/reverse instead (FIN-1 / D-026).");
            }
        });
        return violations;
    }

    static List<String> findFundOpeningGuardViolations(Map<String, String> sources) {
        List<String> violations = new ArrayList<>();
        sources.forEach((path, content) -> {
            String stripped = stripCommentsAndStrings(content);
            if (path.endsWith("ServiceImpl.java")
                    && CASH_FLOW_MAPPER_WRITE_PATTERN.matcher(stripped).find()
                    && !FUND_GUARD_CALL_PATTERN.matcher(stripped).find()) {
                violations.add(path + ": cash-flow ledger mutation without opening-date guard; "
                        + "call ErpFundBalanceGuard#validateSufficient / validateAccountFlowDate / validateTransfer (FIN-2).");
            }
            if (path.endsWith("ErpFundBalanceGuard.java")) {
                List<MethodBlock> methods = extractMethodBlocks(stripped);
                for (String methodName : List.of("validateSufficient", "validateAccountFlowDate", "validateTransfer")) {
                    MethodBlock block = methods.stream()
                            .filter(m -> m.name().equals(methodName))
                            .findFirst()
                            .orElse(null);
                    if (block == null || !block.body().contains("validateBizDateNotBeforeOpening(")) {
                        violations.add(path + ": " + methodName
                                + " must call validateBizDateNotBeforeOpening(...) so bizDate is never ignored (FIN-2).");
                    }
                }
            }
            if (path.endsWith("ErpFundLedgerServiceImpl.java")) {
                MethodBlock saveOpening = extractMethodBlocks(stripped).stream()
                        .filter(m -> m.name().equals("saveAccountOpening"))
                        .findFirst()
                        .orElse(null);
                if (saveOpening == null || !saveOpening.body().contains("validateOpeningDateNotAfterPostedFlows(")) {
                    violations.add(path + ": saveAccountOpening must call validateOpeningDateNotAfterPostedFlows(...) (FIN-2).");
                }
            }
        });
        return violations;
    }

    static List<String> findAttachmentWriteViolations(Map<String, String> sources) {
        List<String> violations = new ArrayList<>();
        sources.forEach((path, content) -> {
            if (path.endsWith("ErpDocumentAttachmentServiceImpl.java")) {
                return;
            }
            String stripped = stripCommentsAndStrings(content);
            Matcher matcher = ATTACHMENT_WRITE_PATTERN.matcher(stripped);
            if (matcher.find()) {
                violations.add(path + ": direct attachment mutation (" + matcher.group().trim()
                        + "); use ErpDocumentAttachmentService instead (STO-2).");
            }
        });
        return violations;
    }

    static List<String> findProfitReportCostSourceViolations(String mapperSource) {
        List<String> violations = new ArrayList<>();
        int idx = mapperSource.indexOf("selectCostAmounts");
        if (idx < 0) {
            violations.add("ErpProjectProfitReportMapper must define selectCostAmounts querying erp_project_cost.");
            return violations;
        }
        int start = Math.max(0, idx - 600);
        String snippet = mapperSource.substring(start, idx);
        if (!snippet.contains("FROM erp_project_cost")) {
            violations.add("selectCostAmounts must query FROM erp_project_cost as single source of truth (FIN-1).");
        }
        for (String forbiddenTable : List.of("erp_payroll", "erp_fin_reimburse", "erp_machine_settlement", "erp_purchase_in")) {
            if (snippet.contains(forbiddenTable)) {
                violations.add("selectCostAmounts must not derive cost from " + forbiddenTable + "; use erp_project_cost (FIN-1).");
            }
        }
        return violations;
    }

    static List<String> findMigrationViolations(Map<String, String> frozenChecksums, Map<String, String> actualChecksums) {
        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, String> entry : frozenChecksums.entrySet()) {
            String file = entry.getKey();
            String expectedHash = entry.getValue();
            String actualHash = actualChecksums.get(file);
            if (actualHash == null) {
                violations.add("Frozen Flyway migration missing or renamed: " + file
                        + ". Never modify/rename applied migrations; add a higher V<n>__*.sql instead (DB-2).");
            } else if (!expectedHash.equals(actualHash)) {
                violations.add("Frozen Flyway migration modified: " + file
                        + ". Never edit applied migrations; add a new higher V<n>__*.sql instead (DB-2).");
            }
        }

        Set<Integer> seenVersions = new LinkedHashSet<>();
        for (String file : actualChecksums.keySet()) {
            Matcher matcher = MIGRATION_NAME_PATTERN.matcher(file);
            if (!matcher.matches()) {
                violations.add("Invalid Flyway migration filename: " + file + " (expected V<n>__<snake_case>.sql).");
                continue;
            }
            int version = Integer.parseInt(matcher.group(1));
            if (!seenVersions.add(version)) {
                violations.add("Flyway migration duplicate version V" + version + " in " + file + " (DB-2).");
            }
        }
        return violations;
    }

    static List<String> findDb3Violations(Map<String, String> sources) {
        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            String path = entry.getKey();
            String cleaned = stripCommentsAndStrings(entry.getValue());
            Matcher updateMatcher = UPDATE_CALL_PATTERN.matcher(cleaned);
            while (updateMatcher.find()) {
                int openParen = cleaned.indexOf('(', updateMatcher.start());
                int closeParen = findMatchingParen(cleaned, openParen);
                if (closeParen < 0) {
                    continue;
                }
                List<String> args = splitTopLevelArgs(cleaned.substring(openParen + 1, closeParen));
                if (args.size() != 2) {
                    continue;
                }
                String entityArg = args.get(0).trim();
                String wrapperArg = args.get(1).trim();
                if ("null".equals(entityArg)) {
                    continue;
                }
                if (wrapperArg.contains("LambdaUpdateWrapper") || wrapperArg.contains("UpdateWrapper")) {
                    checkWrapperSetCalls(path, wrapperArg, violations);
                } else if (wrapperArg.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
                    int windowStart = Math.max(0, updateMatcher.start() - 2500);
                    String context = cleaned.substring(windowStart, updateMatcher.start());
                    if (declaresUpdateWrapper(context, wrapperArg)) {
                        checkWrapperVariableSetCalls(path, context, wrapperArg, violations);
                    }
                }
            }
        }
        return violations;
    }

    private static boolean declaresUpdateWrapper(String context, String varName) {
        Matcher m = WRAPPER_INIT_PATTERN.matcher(context);
        while (m.find()) {
            if (varName.equals(m.group(1))) {
                return true;
            }
        }
        return false;
    }

    private static void checkWrapperVariableSetCalls(String path, String context, String varName, List<String> violations) {
        int declIdx = -1;
        Matcher m = WRAPPER_INIT_PATTERN.matcher(context);
        while (m.find()) {
            if (varName.equals(m.group(1))) {
                declIdx = m.start();
            }
        }
        if (declIdx < 0) {
            return;
        }
        String scope = context.substring(declIdx);
        // Check initializer chain and subsequent varName.set(...) calls
        int eqIdx = scope.indexOf('=');
        int semiIdx = findStatementSemicolon(scope, eqIdx + 1);
        if (eqIdx >= 0 && semiIdx > eqIdx) {
            checkWrapperSetCalls(path, scope.substring(eqIdx + 1, semiIdx), violations);
        }
        Pattern chainedVarSet = Pattern.compile("\\b" + Pattern.quote(varName) + "\\s*\\.set\\s*\\(");
        Matcher setMatcher = chainedVarSet.matcher(scope);
        while (setMatcher.find()) {
            int openParen = scope.indexOf('(', setMatcher.start());
            int closeParen = findMatchingParen(scope, openParen);
            if (closeParen > openParen) {
                validateSetArgs(path, scope.substring(openParen + 1, closeParen), violations);
            }
        }
    }

    private static void checkWrapperSetCalls(String path, String wrapperExpr, List<String> violations) {
        Matcher setMatcher = WRAPPER_SET_PATTERN.matcher(wrapperExpr);
        while (setMatcher.find()) {
            int openParen = wrapperExpr.indexOf('(', setMatcher.start());
            int closeParen = findMatchingParen(wrapperExpr, openParen);
            if (closeParen > openParen) {
                validateSetArgs(path, wrapperExpr.substring(openParen + 1, closeParen), violations);
            }
        }
    }

    private static void validateSetArgs(String path, String insideParens, List<String> violations) {
        List<String> setArgs = splitTopLevelArgs(insideParens);
        if (setArgs.size() == 2) {
            violations.add(path + ": mapper.update(entity, wrapper) uses 2-arg .set(" + insideParens.trim()
                    + "), which causes PostgreSQL duplicate column assignment when entity field is non-null. "
                    + "Use 3-arg .set(entity.getX() == null, ...) or mapper.update(null, wrapper) (DB-3).");
        }
    }

    static List<String> findRuntime1Violations(String dockerfile, String composeProd, Map<String, String> sources) {
        List<String> violations = new ArrayList<>();
        for (String required : List.of(
                "fonts-arphic-uming", "fonts-wqy-zenhei",
                "ERP_CONSTRUCTION_LOG_PDF_FONT_PATH", "-Djava.awt.headless=true")) {
            if (!dockerfile.contains(required)) {
                violations.add("deploy/Dockerfile.backend must include '" + required + "' (RUNTIME-1).");
            }
        }
        String lowerDocker = dockerfile.toLowerCase();
        for (String forbidden : List.of("python", "libreoffice", "soffice")) {
            if (lowerDocker.contains(forbidden)) {
                violations.add("deploy/Dockerfile.backend must not depend on external tool '" + forbidden + "' (RUNTIME-1).");
            }
        }
        if (!composeProd.contains("-Djava.awt.headless=true")) {
            violations.add("deploy/docker-compose.prod.yaml must enable -Djava.awt.headless=true (RUNTIME-1).");
        }
        for (String forbiddenMount : List.of("/mnt/c/Windows/Fonts", "/usr/share/fonts")) {
            if (composeProd.contains(forbiddenMount)) {
                violations.add("deploy/docker-compose.prod.yaml must not bind host font directory " + forbiddenMount + " (RUNTIME-1).");
            }
        }
        sources.forEach((path, content) -> {
            String stripped = stripCommentsAndStrings(content);
            Matcher m = EXTERNAL_PROCESS_PATTERN.matcher(stripped);
            if (m.find()) {
                violations.add(path + ": external command invocation '" + m.group() + "' is forbidden; use pure Java (RUNTIME-1).");
            }
        });
        return violations;
    }

    static List<String> findRuntime2Violations(String composeProd) {
        List<String> violations = new ArrayList<>();
        for (String key : List.of("DB_HOST", "REDIS_HOST")) {
            Matcher m = Pattern.compile("\\b" + key + "\\s*:\\s*([^\\s#]+)").matcher(composeProd);
            while (m.find()) {
                String value = m.group(1);
                if (value.contains("127.0.0.1") || value.contains("localhost")) {
                    violations.add("deploy/docker-compose.prod.yaml " + key + " must use Docker service name, not "
                            + value + " (RUNTIME-2).");
                }
            }
        }
        if (!composeProd.contains("host.docker.internal:host-gateway")) {
            violations.add("deploy/docker-compose.prod.yaml must map host.docker.internal:host-gateway (RUNTIME-2).");
        }
        return violations;
    }

    static List<String> findDatasourceAndFlywayConfigViolations(String appLocalYaml, String appProdYaml) {
        List<String> violations = new ArrayList<>();
        checkYamlFlag(violations, "application-local.yaml", appLocalYaml, "pool-prepared-statements: false");
        checkYamlFlag(violations, "application-local.yaml", appLocalYaml, "max-pool-prepared-statement-per-connection-size: 0");
        checkYamlFlag(violations, "application-prod.yaml", appProdYaml, "pool-prepared-statements: false");
        checkYamlFlag(violations, "application-prod.yaml", appProdYaml, "max-pool-prepared-statement-per-connection-size: 0");
        checkYamlFlag(violations, "application-prod.yaml", appProdYaml, "validate-on-migrate: true");
        checkYamlFlag(violations, "application-prod.yaml", appProdYaml, "out-of-order: false");
        return violations;
    }

    private static void checkYamlFlag(List<String> violations, String filename, String content, String expectedLine) {
        if (!content.contains(expectedLine)) {
            violations.add(filename + " must contain '" + expectedLine + "'.");
        }
    }

    // ========== 4. Helpers ==========

    private static Path resolveRepoRoot() {
        Path current = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        while (current != null) {
            if (Files.exists(current.resolve("AGENTS.md"))
                    && Files.exists(current.resolve("deploy/Dockerfile.backend"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Could not resolve repository root from " + System.getProperty("user.dir"));
    }

    private static Map<String, String> readJavaSources(Path root) throws IOException {
        Map<String, String> files = new TreeMap<>();
        if (!Files.exists(root)) {
            return files;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path path : walk.filter(p -> p.toString().endsWith(".java")).sorted().toList()) {
                files.put(root.relativize(path).toString(), Files.readString(path, StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    static List<String> findAuditWriteViolations(Map<String, String> sources) {
        Set<String> confirmServices = Set.of(
                "ErpMachineShiftServiceImpl.java",
                "ErpMachineSettlementServiceImpl.java",
                "ErpEngChangeOrderServiceImpl.java",
                "ErpEngDailyMeasureServiceImpl.java",
                "ErpEngReworkServiceImpl.java"
        );
        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            String path = entry.getKey();
            String cleaned = stripCommentsAndStrings(entry.getValue());
            if (!path.endsWith("ErpConfirmUserSupport.java")
                    && cleaned.contains("getLoginUserNickname(")) {
                violations.add(path + ": getLoginUserNickname() must only be called inside "
                        + "ErpConfirmUserSupport.currentStamp().");
            }
            if (!confirmServices.contains(Path.of(path).getFileName().toString())) {
                continue;
            }
            Matcher matcher = CONFIRM_USER_RECEIVER_PATTERN.matcher(cleaned);
            while (matcher.find()) {
                String receiver = matcher.group(1);
                int openParen = cleaned.indexOf('(', matcher.start());
                int closeParen = findMatchingParen(cleaned, openParen);
                if (closeParen < 0) {
                    continue;
                }
                String value = cleaned.substring(openParen + 1, closeParen).trim();
                boolean displayReceiver = receiver.toLowerCase().endsWith("vo")
                        || "resp".equals(receiver) || "result".equals(receiver);
                boolean allowedValue = value.equals("\"\"") || "null".equals(value)
                        || value.matches(".*\\b\\w+\\.nickname\\(\\)");
                if (!displayReceiver && !allowedValue) {
                    violations.add(path + ": " + receiver
                            + ".setConfirmedBy(...) bypasses ErpConfirmUserSupport.currentStamp().");
                }
            }
        }
        return violations;
    }

    static List<String> findArchiveNameGuardViolations(Map<String, String> sources) {
        Map<String, Set<String>> guardedMethods = Map.of(
                "ErpMealRecordServiceImpl.java", Set.of("buildDetailRespVO"),
                "ErpEngChangeOrderServiceImpl.java", Set.of(
                        "getChangeOrderDetail", "buildChangeOrderWorkerRespVOList",
                        "buildChangeOrderRespVOList"),
                "ErpStockLedgerController.java", Set.of("getRecordPage")
        );
        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            String path = entry.getKey();
            String filename = Path.of(path).getFileName().toString();
            Set<String> methods = guardedMethods.get(filename);
            if (methods == null) {
                continue;
            }
            for (MethodBlock method : extractMethodBlocks(entry.getValue())) {
                if (!methods.contains(method.name())) {
                    continue;
                }
                Matcher matcher = ARCHIVE_NAME_GUARD_PATTERN.matcher(method.body());
                if (matcher.find()) {
                    violations.add(path + "#" + method.name() + ": "
                            + matcher.group().trim()
                            + " can block live archive-name resolution.");
                }
            }
        }
        return violations;
    }

    static List<String> findIncludingDeletedWriteViolations(Map<String, String> sources) {
        Pattern writeMethod = Pattern.compile(
                "(?i)^(?:create|update|delete|save|confirm|unconfirm|validate|sync|post|reverse).*");
        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, String> entry : sources.entrySet()) {
            String path = entry.getKey();
            if (!path.endsWith("ServiceImpl.java")) {
                continue;
            }
            for (MethodBlock method : extractMethodBlocks(entry.getValue())) {
                if (!writeMethod.matcher(method.name()).matches()) {
                    continue;
                }
                Matcher matcher = INCLUDING_DELETED_CALL_PATTERN.matcher(method.body());
                if (matcher.find()) {
                    violations.add(path + "#" + method.name() + ": write/validation path calls "
                            + matcher.group().trim()
                            + "; IncludingDeleted lookups are read-only.");
                }
            }
        }
        return violations;
    }

    static List<String> findReimburseIdentityNameSearchViolations(String mapperSource) {
        String cleaned = stripCommentsAndStrings(mapperSource).toLowerCase();
        Pattern fuzzyName = Pattern.compile(
                "\\.like\\s*\\(\\s*erpfinreimbursedo::getclaimantname\\b");
        Matcher matcher = fuzzyName.matcher(cleaned);
        List<String> violations = new ArrayList<>();
        while (matcher.find()) {
            int start = Math.max(0, matcher.start() - 600);
            int end = Math.min(cleaned.length(), matcher.end() + 600);
            String context = cleaned.substring(start, end);
            boolean freeTextGuarded = context.contains("claimant_id is null")
                    || context.contains("::getclaimantid, null")
                    || context.contains("::getclaimantid, isNull")
                    || context.contains("getclaimantid, null")
                    || context.contains("isnull(erpfinreimbursedo::getclaimantid)");
            if (!freeTextGuarded) {
                violations.add("ErpFinReimburseMapper: fuzzy claimant_name search must be guarded by "
                        + "claimant_id IS NULL; identity rows must match by resolved claimant IDs.");
            }
        }
        return violations;
    }

    private static List<String> findPricingSingleSourceViolations(Map<String, String> sources) {
        Pattern legacyMapperWrite = Pattern.compile(
                "\\b(?:boqItemMapper|engQuotaMapper|quotaMapper)\\.(?:insert|update|delete)\\w*\\s*\\(");
        Pattern legacySqlWrite = Pattern.compile(
                "(?i)\\b(?:INSERT\\s+INTO|UPDATE|DELETE\\s+FROM)\\s+(?:erp_boq_item|erp_eng_quota)\\b");
        Pattern accumulatorCall = Pattern.compile(
                "\\baccumulateMeasured\\s*\\(");
        Pattern pricingDoField = Pattern.compile(
                "\\b(?:measuredQuantity|measuredAmount)\\b");
        Pattern pricingBuilderOrRef = Pattern.compile(
                "(?:ErpPricingItemDO\\s*\\.\\s*builder\\s*\\([^;]*?\\.measured(?:Quantity|Amount)\\s*\\(|"
                        + "ErpPricingItemDO::getMeasured(?:Quantity|Amount))");
        Pattern pricingSqlWrite = Pattern.compile(
                "(?i)\\bUPDATE\\s+erp_pricing_item\\b[^;]*?\\bmeasured_(?:quantity|amount)\\b");

        List<String> violations = new ArrayList<>();
        sources.forEach((path, source) -> {
            String stripped = stripCommentsAndStrings(source);
            if (legacyMapperWrite.matcher(stripped).find()) {
                violations.add(path + ": forbidden write to retired boq/quota mapper");
            }
            if (legacySqlWrite.matcher(source).find()) {
                violations.add(path + ": forbidden SQL write to retired table erp_boq_item/erp_eng_quota");
            }
            if (accumulatorCall.matcher(stripped).find()) {
                violations.add(path + ": forbidden accumulateMeasured() call; PricingCatalog aggregates live");
            }
            if (path.endsWith("ErpPricingItemDO.java") && pricingDoField.matcher(stripped).find()) {
                violations.add(path + ": forbidden measuredQuantity/measuredAmount field on ErpPricingItemDO");
            }
            if (pricingBuilderOrRef.matcher(stripped).find() || pricingSqlWrite.matcher(source).find()) {
                violations.add(path + ": forbidden measuredQuantity/measuredAmount write/reference on erp_pricing_item");
            }
        });
        return violations;
    }

    private static List<String> findReimburseAndRetiredSingleSourceViolations(Map<String, String> sources) {
        Pattern reimburseDualField = Pattern.compile("\\b(amount|expenseDate|proofImages)\\b");
        Pattern changeOrderDualField = Pattern.compile("\\b(imageUrlsJson|imageUrls)\\b");
        Pattern retiredSqlWrite = Pattern.compile(
                "(?i)\\b(?:INSERT\\s+INTO|UPDATE|DELETE\\s+FROM)\\s+"
                        + "(?:erp_finance_payment|erp_finance_payment_item|erp_finance_receipt|"
                        + "erp_finance_receipt_item|erp_fin_loan|erp_fin_loan_offset|"
                        + "erp_work_rate|erp_project_doc)\\b");
        List<String> violations = new ArrayList<>();
        sources.forEach((path, source) -> {
            String stripped = stripCommentsAndStrings(source);
            if (path.endsWith("ErpFinReimburseDO.java")) {
                Matcher m = reimburseDualField.matcher(stripped);
                while (m.find()) {
                    violations.add(path + ": forbidden dual/removed field " + m.group(1) + " on ErpFinReimburseDO");
                }
            }
            if (path.endsWith("ErpEngChangeOrderDO.java")) {
                Matcher m = changeOrderDualField.matcher(stripped);
                while (m.find()) {
                    violations.add(path + ": forbidden dual/removed field " + m.group(1) + " on ErpEngChangeOrderDO");
                }
            }
            if (retiredSqlWrite.matcher(source).find()) {
                violations.add(path + ": forbidden SQL write to retired table");
            }
        });
        return violations;
    }

    static List<String> findLegacyFinanceAndCustomerImportViolations(Map<String, String> sources) {
        List<String> violations = new ArrayList<>();
        sources.forEach((path, source) -> {
            String cleaned = stripCommentsAndStrings(source);
            boolean isMasterDataAdapter = path.endsWith("ErpMasterDataAdapterImpl.java");
            Matcher matcher = LEGACY_FINANCE_OR_CUSTOMER_IMPORT_PATTERN.matcher(cleaned);
            while (matcher.find()) {
                String imported = matcher.group(1);
                if (isMasterDataAdapter && ALLOWED_MASTER_DATA_ADAPTER_LEGACY_IMPORTS.contains(imported)) {
                    continue;
                }
                violations.add(path + ": forbidden legacy import " + imported
                        + "; only ErpMasterDataAdapterImpl may import ErpAccountService/ErpCustomerService.");
            }
        });
        return violations;
    }

    static List<String> findCommonComposeLoopbackViolations(String composeCommonYaml) {
        List<String> violations = new ArrayList<>();
        int portsIndent = -1;
        for (String rawLine : composeCommonYaml.split("\\R")) {
            String withoutComment = rawLine.replaceFirst("\\s*#.*$", "");
            String trimmed = withoutComment.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int indent = leadingSpaces(withoutComment);
            if (portsIndent >= 0) {
                if (indent > portsIndent && trimmed.startsWith("-")) {
                    String mapping = trimmed.substring(1).trim();
                    mapping = mapping.replaceAll("^[\"']|[\"']$", "");
                    if (!mapping.startsWith("127.0.0.1:")) {
                        violations.add("deploy/docker-compose.common.yaml port '" + mapping
                                + "' must bind to 127.0.0.1: only.");
                    }
                    continue;
                }
                if (indent <= portsIndent) {
                    portsIndent = -1;
                }
            }
            if (trimmed.equals("ports:")) {
                portsIndent = indent;
            }
        }
        return violations;
    }

    static List<String> findProdBackupSafetyViolations(String composeProdYaml) {
        List<String> violations = new ArrayList<>();
        if (!Pattern.compile("(?m)^\\s*ERP_BACKUP_ENV\\s*:\\s*[\"']?PROD[\"']?\\s*(?:#.*)?$")
                .matcher(composeProdYaml).find()) {
            violations.add("deploy/docker-compose.prod.yaml must set ERP_BACKUP_ENV: PROD.");
        }
        if (!Pattern.compile("(?m)^\\s*ERP_BACKUP_ALLOW_DEV_REFRESH\\s*:\\s*[\"']?false[\"']?\\s*(?:#.*)?$")
                .matcher(composeProdYaml).find()) {
            violations.add("deploy/docker-compose.prod.yaml must set ERP_BACKUP_ALLOW_DEV_REFRESH: \"false\".");
        }
        return violations;
    }

    static List<String> findBackupDefaultViolations(
            String composeProdYaml,
            String appLocalYaml,
            String appProdYaml
    ) {
        List<String> violations = new ArrayList<>();
        if (!Pattern.compile("(?m)^[ \\t]*ERP_BACKUP_ENABLED:[ \\t]*\\$\\{ERP_BACKUP_ENABLED:-true\\}[ \\t]*(?:#.*)?$")
                .matcher(composeProdYaml).find()) {
            violations.add("deploy/docker-compose.prod.yaml must default ERP_BACKUP_ENABLED to true.");
        }
        if (!hasBackupEnabledDefault(appProdYaml, "true")) {
            violations.add("application-prod.yaml must default yudao.backup.enabled to true.");
        }
        if (!hasBackupEnabledDefault(appLocalYaml, "false")) {
            violations.add("application-local.yaml must default yudao.backup.enabled to false.");
        }
        return violations;
    }

    private static boolean hasBackupEnabledDefault(String yaml, String expected) {
        return Pattern.compile("(?m)^[ \\t]*backup:[ \\t]*\\r?\\n[ \\t]+enabled:[ \\t]*"
                        + "\\$\\{ERP_BACKUP_ENABLED:" + expected + "\\}[ \\t]*(?:#.*)?$")
                .matcher(yaml).find();
    }

    static List<String> findGitignoreSecretBoundaryViolations(String gitignore) {
        Set<String> activeEntries = new LinkedHashSet<>();
        for (String rawLine : gitignore.split("\\R")) {
            String trimmed = rawLine.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            activeEntries.add(trimmed);
        }
        List<String> violations = new ArrayList<>();
        if (!activeEntries.contains("/.local/") && !activeEntries.contains(".local/")) {
            violations.add(".gitignore must ignore /.local/ to protect local secrets and runtime state.");
        }
        if (!activeEntries.contains("/_ref/") && !activeEntries.contains("_ref/")) {
            violations.add(".gitignore must ignore /_ref/ to keep upstream reference directory out of git.");
        }
        return violations;
    }

    static List<String> findAiOperatorRedlineViolations(Map<String, String> migrations) {
        List<String> forbiddenPermissions = List.of(
                "erp:meal-record:confirm",
                "erp:meal-record:unconfirm",
                "erp:meal-record:delete",
                "erp:construction-log:delete",
                "erp:purchase-order:update-status",
                "erp:purchase-in:update-status"
        );
        List<String> violations = new ArrayList<>();
        String v78File = "V78__erp_ai_operator_permission_tighten.sql";
        String v78Sql = migrations.get(v78File);
        if (v78Sql == null) {
            violations.add("Missing required permission-tightening migration " + v78File + " (V78).");
        } else {
            for (String permission : forbiddenPermissions) {
                if (!v78Sql.contains("'" + permission + "'")) {
                    violations.add(v78File + " must revoke forbidden ai_operator permission '" + permission + "'.");
                }
            }
        }

        for (Map.Entry<String, String> entry : migrations.entrySet()) {
            String filename = entry.getKey();
            Matcher matcher = MIGRATION_NAME_PATTERN.matcher(filename);
            if (!matcher.matches()) {
                continue;
            }
            int version = Integer.parseInt(matcher.group(1));
            if (version <= 78) {
                continue;
            }
            String sql = entry.getValue();
            String lower = sql.toLowerCase();
            if (!lower.contains("system_role_menu") || !lower.contains("ai_operator")) {
                continue;
            }
            if (!Pattern.compile("(?is)insert\\s+into\\s+system_role_menu\\b").matcher(sql).find()) {
                continue;
            }
            for (String permission : forbiddenPermissions) {
                if (sql.contains("'" + permission + "'")) {
                    violations.add(filename + " must not re-grant forbidden ai_operator permission '"
                            + permission + "' revoked by V78.");
                }
            }
        }
        return violations;
    }

    private static int leadingSpaces(String line) {
        int count = 0;
        while (count < line.length() && line.charAt(count) == ' ') {
            count++;
        }
        return count;
    }

    private static List<MethodBlock> extractMethodBlocks(String source) {
        String cleaned = stripCommentsAndStrings(source);
        Matcher matcher = METHOD_DECLARATION_PATTERN.matcher(cleaned);
        List<MethodBlock> methods = new ArrayList<>();
        while (matcher.find()) {
            int openBrace = matcher.end() - 1;
            int closeBrace = findMatchingBrace(cleaned, openBrace);
            if (closeBrace > openBrace) {
                methods.add(new MethodBlock(matcher.group(1),
                        cleaned.substring(openBrace + 1, closeBrace)));
            }
        }
        return methods;
    }

    private static Map<String, String> loadFrozenChecksums() throws IOException {
        Map<String, String> map = new TreeMap<>();
        try (InputStream is = RepositoryInvariantsTest.class.getResourceAsStream("/architecture/frozen-migrations.sha256")) {
            assertThat(is).as("frozen-migrations.sha256 test resource must exist").isNotNull();
            String text = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            for (String line : text.split("\\R")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                String[] parts = trimmed.split("\\s+", 2);
                assertThat(parts).hasSize(2);
                map.put(parts[1], parts[0]);
            }
        }
        return map;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * 剥离 Java 注释与字符串字面量内容（保留等长空格占位），避免注释示例触发静态规则误报。
     */
    static String stripCommentsAndStrings(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int n = source.length();
        int i = 0;
        while (i < n) {
            char c = source.charAt(i);
            if (c == '/' && i + 1 < n && source.charAt(i + 1) == '/') {
                out.append("  ");
                i += 2;
                while (i < n && source.charAt(i) != '\n') {
                    out.append(' ');
                    i++;
                }
            } else if (c == '/' && i + 1 < n && source.charAt(i + 1) == '*') {
                out.append("  ");
                i += 2;
                while (i < n) {
                    if (source.charAt(i) == '*' && i + 1 < n && source.charAt(i + 1) == '/') {
                        out.append("  ");
                        i += 2;
                        break;
                    }
                    out.append(source.charAt(i) == '\n' ? '\n' : ' ');
                    i++;
                }
            } else if (c == '"' && i + 2 < n && source.charAt(i + 1) == '"' && source.charAt(i + 2) == '"') {
                out.append("\"\"\"");
                i += 3;
                while (i < n) {
                    if (source.charAt(i) == '"' && i + 2 < n
                            && source.charAt(i + 1) == '"' && source.charAt(i + 2) == '"') {
                        out.append("\"\"\"");
                        i += 3;
                        break;
                    }
                    out.append(source.charAt(i) == '\n' ? '\n' : ' ');
                    i++;
                }
            } else if (c == '"') {
                out.append('"');
                i++;
                while (i < n) {
                    char sc = source.charAt(i);
                    if (sc == '\\' && i + 1 < n) {
                        out.append("  ");
                        i += 2;
                    } else if (sc == '"') {
                        out.append('"');
                        i++;
                        break;
                    } else {
                        out.append(' ');
                        i++;
                    }
                }
            } else if (c == '\'') {
                out.append('\'');
                i++;
                while (i < n) {
                    char sc = source.charAt(i);
                    if (sc == '\\' && i + 1 < n) {
                        out.append("  ");
                        i += 2;
                    } else if (sc == '\'') {
                        out.append('\'');
                        i++;
                        break;
                    } else {
                        out.append(' ');
                        i++;
                    }
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    private static int findMatchingParen(String text, int openParenIndex) {
        if (openParenIndex < 0 || openParenIndex >= text.length() || text.charAt(openParenIndex) != '(') {
            return -1;
        }
        int depth = 0;
        for (int i = openParenIndex; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static int findMatchingBrace(String text, int openBraceIndex) {
        if (openBraceIndex < 0 || openBraceIndex >= text.length()
                || text.charAt(openBraceIndex) != '{') {
            return -1;
        }
        int depth = 0;
        for (int i = openBraceIndex; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static int findStatementSemicolon(String text, int startIndex) {
        int parenDepth = 0;
        for (int i = Math.max(0, startIndex); i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(') {
                parenDepth++;
            } else if (c == ')' && parenDepth > 0) {
                parenDepth--;
            } else if (c == ';' && parenDepth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static List<String> splitTopLevelArgs(String text) {
        List<String> args = new ArrayList<>();
        int parenDepth = 0;
        int angleDepth = 0;
        int braceDepth = 0;
        int start = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(') {
                parenDepth++;
            } else if (c == ')' && parenDepth > 0) {
                parenDepth--;
            } else if (c == '{') {
                braceDepth++;
            } else if (c == '}' && braceDepth > 0) {
                braceDepth--;
            } else if (c == '<') {
                angleDepth++;
            } else if (c == '>' && angleDepth > 0 && (i == 0 || text.charAt(i - 1) != '-')) {
                angleDepth--;
            } else if (c == ',' && parenDepth == 0 && braceDepth == 0 && angleDepth == 0) {
                args.add(text.substring(start, i));
                start = i + 1;
            }
        }
        String tail = text.substring(start).trim();
        if (!tail.isEmpty()) {
            args.add(tail);
        }
        return args;
    }

    private record MethodBlock(String name, String body) {
    }

}

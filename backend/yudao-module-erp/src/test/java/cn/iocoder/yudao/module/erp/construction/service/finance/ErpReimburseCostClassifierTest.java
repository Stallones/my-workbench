package cn.iocoder.yudao.module.erp.construction.service.finance;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ErpReimburseCostClassifier} 的单元测试。
 */
class ErpReimburseCostClassifierTest {

    @Test
    void resolveCostType_vehicleFuelUsesMachineAssociation() {
        assertThat(ErpReimburseCostClassifier.resolveCostType("FUEL", null)).isEqualTo("EXPENSE");
        assertThat(ErpReimburseCostClassifier.resolveCostType("FUEL", 88L)).isEqualTo("MACHINE");
    }

    @Test
    void resolveCostType_machineAndLegacyAliasesAlwaysMapToMachine() {
        assertThat(ErpReimburseCostClassifier.resolveCostType("MACHINE_FUEL", null))
                .isEqualTo("MACHINE");
        assertThat(ErpReimburseCostClassifier.resolveCostType("MACHINE_REPAIR", null))
                .isEqualTo("MACHINE");
        assertThat(ErpReimburseCostClassifier.resolveCostType("REPAIR", null))
                .isEqualTo("MACHINE");
    }

    @Test
    void resolveCostType_remainingCategoriesMapToMaterialOrExpense() {
        assertThat(ErpReimburseCostClassifier.resolveCostType("MATERIAL_MISC", null))
                .isEqualTo("MATERIAL");
        assertThat(ErpReimburseCostClassifier.resolveCostType("PURCHASE_ADVANCE", null))
                .isEqualTo("MATERIAL");
        assertThat(ErpReimburseCostClassifier.resolveCostType("TRAVEL", null))
                .isEqualTo("EXPENSE");
        assertThat(ErpReimburseCostClassifier.resolveCostType(null, 88L))
                .isEqualTo("EXPENSE");
    }

}

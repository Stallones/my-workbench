package cn.iocoder.yudao.module.erp.construction.service.finance;

import cn.iocoder.yudao.module.erp.construction.enums.CostTypeEnum;
import cn.iocoder.yudao.module.erp.construction.enums.ExpenseCategoryEnum;

/**
 * 报销费用分类到项目成本类型的统一规则。
 *
 * <p>通用「加油/车辆」只有在明确关联机械时才归入机械成本；
 * 机械油料、机械维修和快捷报销中的「机械」始终归入机械成本。
 */
public final class ErpReimburseCostClassifier {

    private ErpReimburseCostClassifier() {
    }

    public static String resolveCostType(String expenseCategory, Long machineId) {
        if (isMachineCost(expenseCategory, machineId)) {
            return CostTypeEnum.MACHINE.getCostType();
        }
        if (ExpenseCategoryEnum.MATERIAL_MISC.getCategory().equals(expenseCategory)
                || ExpenseCategoryEnum.PURCHASE_ADVANCE.getCategory().equals(expenseCategory)) {
            return CostTypeEnum.MATERIAL.getCostType();
        }
        return CostTypeEnum.EXPENSE.getCostType();
    }

    public static boolean isMachineCost(String expenseCategory, Long machineId) {
        if (ExpenseCategoryEnum.MACHINE_FUEL.getCategory().equals(expenseCategory)
                || ExpenseCategoryEnum.MACHINE_REPAIR.getCategory().equals(expenseCategory)
                || ExpenseCategoryEnum.REPAIR.getCategory().equals(expenseCategory)) {
            return true;
        }
        return ExpenseCategoryEnum.FUEL.getCategory().equals(expenseCategory) && machineId != null;
    }

}

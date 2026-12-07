# 种子 SQL 侦察报告（只读）

- 主文件：`/home/marcus/project/my-workbench/backend/sql/mysql/ruoyi-vue-pro.sql`（9841 行）
- 对比主仓：`/home/marcus/project/my-workbench/_ref/ruoyi-vue-pro/sql/mysql/ruoyi-vue-pro.sql`（9862 行）
- 侦察方式：逐行解析 mysqldump 的 `INSERT` 语句；下文 `line` 均指该条 `INSERT` 在主文件中的起始行号。
- 范围：仅公开种子 SQL。该 dump 只有 48 张表（`system_*` / `infra_*` / `yudao_demo*`），**不含任何 `erp_*` 业务表 DDL**，本报告也未查找官方 ERP DDL。

> 约定：`visible` 在 dump 中是 `bit(1)` 字面量，`b'1'` = 显示、`b'0'` = 隐藏；`status` 的 `0` = 正常（菜单/字典/角色通用）。表中 `—` 表示 NULL 或空字符串（目录的 `component` 常为 `''`，按钮的 `component_name` 常为 NULL）。ERP 菜单 140 个候选 id 中 `735` 属于 CRM（`待办事项`，line 3963），不属于 ERP，因此 ERP 实际为 **139 条**。

## 1. ERP 菜单树（id 597 起）

### 1.1 总览

- 根菜单：`id=597`、`parent_id=0`、`type=1`、`name=ERP 系统`、`path=/erp`、`icon=simple-icons:erpnext`、`sort=300`，line **3825**。
- 规模：**139 条** = 6 条 `type=1`（含根） + 22 条 `type=2` + 111 条 `type=3`。
- 数据特征：139 条的 `visible` 全部为 `b'1'`、`status` 全部为 `0`、`deleted` 全部为 `b'0'`、`keep_alive`/`always_show` 全部为 `b'1'`。
- 一级业务目录：`598 产品管理 / 617 库存管理 / 636 采购管理 / 651 销售管理 / 679 财务管理`；另有 `736 ERP 首页`（`type=2`，直接挂在 597 下，权限 `erp:statistics:query`）。
- `type=2` 页面的 `permission` 基本为空（仅 ERP 首页有 `erp:statistics:query`）；按钮权限统一为 `erp:<业务>:<action>`。
- ERP 菜单插入块集中在 line **3825–3964**；紧挨着的 `735`（line 3963）是 CRM 菜单，不要把 597–736 的整数区间整体当成 ERP。

### 1.2 逐条清单（按业务分类）

#### 根节点

| id | line | type | parent_id | name | path | component | component_name | permission | visible | status |
|---:|---:|---:|---:|---|---|---|---|---|---|---|
| 597 | 3825 | 1 | 0 | ERP 系统 | /erp | — | — | — | b'1' | 0 |

#### product 产品管理

| id | line | type | parent_id | name | path | component | component_name | permission | visible | status |
|---:|---:|---:|---:|---|---|---|---|---|---|---|
| 598 | 3826 | 1 | 597 | 产品管理 | product | — | — | — | b'1' | 0 |
| 599 | 3827 | 2 | 598 | 产品信息 | product | erp/product/product/index | ErpProduct | — | b'1' | 0 |
| 600 | 3828 | 3 | 599 | 产品查询 | — | — | — | erp:product:query | b'1' | 0 |
| 601 | 3829 | 3 | 599 | 产品创建 | — | — | — | erp:product:create | b'1' | 0 |
| 602 | 3830 | 3 | 599 | 产品更新 | — | — | — | erp:product:update | b'1' | 0 |
| 603 | 3831 | 3 | 599 | 产品删除 | — | — | — | erp:product:delete | b'1' | 0 |
| 604 | 3832 | 3 | 599 | 产品导出 | — | — | — | erp:product:export | b'1' | 0 |
| 605 | 3833 | 2 | 598 | 产品分类 | product-category | erp/product/category/index | ErpProductCategory | — | b'1' | 0 |
| 606 | 3834 | 3 | 605 | 分类查询 | — | — | — | erp:product-category:query | b'1' | 0 |
| 607 | 3835 | 3 | 605 | 分类创建 | — | — | — | erp:product-category:create | b'1' | 0 |
| 608 | 3836 | 3 | 605 | 分类更新 | — | — | — | erp:product-category:update | b'1' | 0 |
| 609 | 3837 | 3 | 605 | 分类删除 | — | — | — | erp:product-category:delete | b'1' | 0 |
| 610 | 3838 | 3 | 605 | 分类导出 | — | — | — | erp:product-category:export | b'1' | 0 |
| 611 | 3839 | 2 | 598 | 产品单位 | unit | erp/product/unit/index | ErpProductUnit | — | b'1' | 0 |
| 612 | 3840 | 3 | 611 | 单位查询 | — | — | — | erp:product-unit:query | b'1' | 0 |
| 613 | 3841 | 3 | 611 | 单位创建 | — | — | — | erp:product-unit:create | b'1' | 0 |
| 614 | 3842 | 3 | 611 | 单位更新 | — | — | — | erp:product-unit:update | b'1' | 0 |
| 615 | 3843 | 3 | 611 | 单位删除 | — | — | — | erp:product-unit:delete | b'1' | 0 |
| 616 | 3844 | 3 | 611 | 单位导出 | — | — | — | erp:product-unit:export | b'1' | 0 |

#### purchase 采购管理

| id | line | type | parent_id | name | path | component | component_name | permission | visible | status |
|---:|---:|---:|---:|---|---|---|---|---|---|---|
| 636 | 3864 | 1 | 597 | 采购管理 | purchase | — | — | — | b'1' | 0 |
| 637 | 3865 | 2 | 636 | 供应商信息 | supplier | erp/purchase/supplier/index | ErpSupplier | — | b'1' | 0 |
| 638 | 3866 | 3 | 637 | 供应商查询 | — | — | — | erp:supplier:query | b'1' | 0 |
| 639 | 3867 | 3 | 637 | 供应商创建 | — | — | — | erp:supplier:create | b'1' | 0 |
| 640 | 3868 | 3 | 637 | 供应商更新 | — | — | — | erp:supplier:update | b'1' | 0 |
| 641 | 3869 | 3 | 637 | 供应商删除 | — | — | — | erp:supplier:delete | b'1' | 0 |
| 642 | 3870 | 3 | 637 | 供应商导出 | — | — | — | erp:supplier:export | b'1' | 0 |
| 700 | 3928 | 2 | 636 | 采购订单 | order | erp/purchase/order/index | ErpPurchaseOrder | — | b'1' | 0 |
| 701 | 3929 | 3 | 700 | 采购订单查询 | — | — | — | erp:purchase-order:query | b'1' | 0 |
| 702 | 3930 | 3 | 700 | 采购订单创建 | — | — | — | erp:purchase-order:create | b'1' | 0 |
| 703 | 3931 | 3 | 700 | 采购订单更新 | — | — | — | erp:purchase-order:update | b'1' | 0 |
| 704 | 3932 | 3 | 700 | 采购订单删除 | — | — | — | erp:purchase-order:delete | b'1' | 0 |
| 705 | 3933 | 3 | 700 | 采购订单导出 | — | — | — | erp:purchase-order:export | b'1' | 0 |
| 706 | 3934 | 3 | 700 | 采购订单审批 | — | — | — | erp:purchase-order:update-status | b'1' | 0 |
| 707 | 3935 | 2 | 636 | 采购入库 | in | erp/purchase/in/index | ErpPurchaseIn | — | b'1' | 0 |
| 708 | 3936 | 3 | 707 | 采购入库查询 | — | — | — | erp:purchase-in:query | b'1' | 0 |
| 709 | 3937 | 3 | 707 | 采购入库创建 | — | — | — | erp:purchase-in:create | b'1' | 0 |
| 710 | 3938 | 3 | 707 | 采购入库更新 | — | — | — | erp:purchase-in:update | b'1' | 0 |
| 711 | 3939 | 3 | 707 | 采购入库删除 | — | — | — | erp:purchase-in:delete | b'1' | 0 |
| 712 | 3940 | 3 | 707 | 采购入库导出 | — | — | — | erp:purchase-in:export | b'1' | 0 |
| 713 | 3941 | 3 | 707 | 采购入库审批 | — | — | — | erp:purchase-in:update-status | b'1' | 0 |
| 714 | 3942 | 2 | 636 | 采购退货 | return | erp/purchase/return/index | ErpPurchaseReturn | — | b'1' | 0 |
| 715 | 3943 | 3 | 714 | 采购退货查询 | — | — | — | erp:purchase-return:query | b'1' | 0 |
| 716 | 3944 | 3 | 714 | 采购退货创建 | — | — | — | erp:purchase-return:create | b'1' | 0 |
| 717 | 3945 | 3 | 714 | 采购退货更新 | — | — | — | erp:purchase-return:update | b'1' | 0 |
| 718 | 3946 | 3 | 714 | 采购退货删除 | — | — | — | erp:purchase-return:delete | b'1' | 0 |
| 719 | 3947 | 3 | 714 | 采购退货导出 | — | — | — | erp:purchase-return:export | b'1' | 0 |
| 720 | 3948 | 3 | 714 | 采购退货审批 | — | — | — | erp:purchase-return:update-status | b'1' | 0 |

#### sale 销售管理

| id | line | type | parent_id | name | path | component | component_name | permission | visible | status |
|---:|---:|---:|---:|---|---|---|---|---|---|---|
| 651 | 3879 | 1 | 597 | 销售管理 | sale | — | — | — | b'1' | 0 |
| 652 | 3880 | 2 | 651 | 客户信息 | customer | erp/sale/customer/index | ErpCustomer | — | b'1' | 0 |
| 653 | 3881 | 3 | 652 | 客户查询 | — | — | — | erp:customer:query | b'1' | 0 |
| 654 | 3882 | 3 | 652 | 客户创建 | — | — | — | erp:customer:create | b'1' | 0 |
| 655 | 3883 | 3 | 652 | 客户更新 | — | — | — | erp:customer:update | b'1' | 0 |
| 656 | 3884 | 3 | 652 | 客户删除 | — | — | — | erp:customer:delete | b'1' | 0 |
| 657 | 3885 | 3 | 652 | 客户导出 | — | — | — | erp:customer:export | b'1' | 0 |
| 672 | 3900 | 2 | 651 | 销售订单 | order | erp/sale/order/index | ErpSaleOrder | — | b'1' | 0 |
| 673 | 3901 | 3 | 672 | 销售订单查询 | — | — | — | erp:sale-order:query | b'1' | 0 |
| 674 | 3902 | 3 | 672 | 销售订单创建 | — | — | — | erp:sale-order:create | b'1' | 0 |
| 675 | 3903 | 3 | 672 | 销售订单更新 | — | — | — | erp:sale-order:update | b'1' | 0 |
| 676 | 3904 | 3 | 672 | 销售订单删除 | — | — | — | erp:sale-order:delete | b'1' | 0 |
| 677 | 3905 | 3 | 672 | 销售订单导出 | — | — | — | erp:sale-order:export | b'1' | 0 |
| 678 | 3906 | 3 | 672 | 销售订单审批 | — | — | — | erp:sale-order:update-status | b'1' | 0 |
| 686 | 3914 | 2 | 651 | 销售出库 | out | erp/sale/out/index | ErpSaleOut | — | b'1' | 0 |
| 687 | 3915 | 3 | 686 | 销售出库查询 | — | — | — | erp:sale-out:query | b'1' | 0 |
| 688 | 3916 | 3 | 686 | 销售出库创建 | — | — | — | erp:sale-out:create | b'1' | 0 |
| 689 | 3917 | 3 | 686 | 销售出库更新 | — | — | — | erp:sale-out:update | b'1' | 0 |
| 690 | 3918 | 3 | 686 | 销售出库删除 | — | — | — | erp:sale-out:delete | b'1' | 0 |
| 691 | 3919 | 3 | 686 | 销售出库导出 | — | — | — | erp:sale-out:export | b'1' | 0 |
| 692 | 3920 | 3 | 686 | 销售出库审批 | — | — | — | erp:sale-out:update-status | b'1' | 0 |
| 693 | 3921 | 2 | 651 | 销售退货 | return | erp/sale/return/index | ErpSaleReturn | — | b'1' | 0 |
| 694 | 3922 | 3 | 693 | 销售退货查询 | — | — | — | erp:sale-return:query | b'1' | 0 |
| 695 | 3923 | 3 | 693 | 销售退货创建 | — | — | — | erp:sale-return:create | b'1' | 0 |
| 696 | 3924 | 3 | 693 | 销售退货更新 | — | — | — | erp:sale-return:update | b'1' | 0 |
| 697 | 3925 | 3 | 693 | 销售退货删除 | — | — | — | erp:sale-return:delete | b'1' | 0 |
| 698 | 3926 | 3 | 693 | 销售退货导出 | — | — | — | erp:sale-return:export | b'1' | 0 |
| 699 | 3927 | 3 | 693 | 销售退货审批 | — | — | — | erp:sale-return:update-status | b'1' | 0 |

#### stock 库存管理

| id | line | type | parent_id | name | path | component | component_name | permission | visible | status |
|---:|---:|---:|---:|---|---|---|---|---|---|---|
| 617 | 3845 | 1 | 597 | 库存管理 | stock | — | — | — | b'1' | 0 |
| 618 | 3846 | 2 | 617 | 仓库信息 | warehouse | erp/stock/warehouse/index | ErpWarehouse | — | b'1' | 0 |
| 619 | 3847 | 3 | 618 | 仓库查询 | — | — | — | erp:warehouse:query | b'1' | 0 |
| 620 | 3848 | 3 | 618 | 仓库创建 | — | — | — | erp:warehouse:create | b'1' | 0 |
| 621 | 3849 | 3 | 618 | 仓库更新 | — | — | — | erp:warehouse:update | b'1' | 0 |
| 622 | 3850 | 3 | 618 | 仓库删除 | — | — | — | erp:warehouse:delete | b'1' | 0 |
| 623 | 3851 | 3 | 618 | 仓库导出 | — | — | — | erp:warehouse:export | b'1' | 0 |
| 624 | 3852 | 2 | 617 | 产品库存 | stock | erp/stock/stock/index | ErpStock | — | b'1' | 0 |
| 625 | 3853 | 3 | 624 | 库存查询 | — | — | — | erp:stock:query | b'1' | 0 |
| 626 | 3854 | 3 | 624 | 库存导出 | — | — | — | erp:stock:export | b'1' | 0 |
| 627 | 3855 | 2 | 617 | 出入库明细 | record | erp/stock/record/index | ErpStockRecord | — | b'1' | 0 |
| 628 | 3856 | 3 | 627 | 库存明细查询 | — | — | — | erp:stock-record:query | b'1' | 0 |
| 629 | 3857 | 3 | 627 | 库存明细导出 | — | — | — | erp:stock-record:export | b'1' | 0 |
| 630 | 3858 | 2 | 617 | 其它入库 | in | erp/stock/in/index | ErpStockIn | — | b'1' | 0 |
| 631 | 3859 | 3 | 630 | 其它入库单查询 | — | — | — | erp:stock-in:query | b'1' | 0 |
| 632 | 3860 | 3 | 630 | 其它入库单创建 | — | — | — | erp:stock-in:create | b'1' | 0 |
| 633 | 3861 | 3 | 630 | 其它入库单更新 | — | — | — | erp:stock-in:update | b'1' | 0 |
| 634 | 3862 | 3 | 630 | 其它入库单删除 | — | — | — | erp:stock-in:delete | b'1' | 0 |
| 635 | 3863 | 3 | 630 | 其它入库单导出 | — | — | — | erp:stock-in:export | b'1' | 0 |
| 643 | 3871 | 3 | 630 | 其它入库单审批 | — | — | — | erp:stock-in:update-status | b'1' | 0 |
| 644 | 3872 | 2 | 617 | 其它出库 | out | erp/stock/out/index | ErpStockOut | — | b'1' | 0 |
| 645 | 3873 | 3 | 644 | 其它出库单查询 | — | — | — | erp:stock-out:query | b'1' | 0 |
| 646 | 3874 | 3 | 644 | 其它出库单创建 | — | — | — | erp:stock-out:create | b'1' | 0 |
| 647 | 3875 | 3 | 644 | 其它出库单更新 | — | — | — | erp:stock-out:update | b'1' | 0 |
| 648 | 3876 | 3 | 644 | 其它出库单删除 | — | — | — | erp:stock-out:delete | b'1' | 0 |
| 649 | 3877 | 3 | 644 | 其它出库单导出 | — | — | — | erp:stock-out:export | b'1' | 0 |
| 650 | 3878 | 3 | 644 | 其它出库单审批 | — | — | — | erp:stock-out:update-status | b'1' | 0 |
| 658 | 3886 | 2 | 617 | 库存调拨 | move | erp/stock/move/index | ErpStockMove | — | b'1' | 0 |
| 659 | 3887 | 3 | 658 | 库存调度单查询 | — | — | — | erp:stock-move:query | b'1' | 0 |
| 660 | 3888 | 3 | 658 | 库存调度单创建 | — | — | — | erp:stock-move:create | b'1' | 0 |
| 661 | 3889 | 3 | 658 | 库存调度单更新 | — | — | — | erp:stock-move:update | b'1' | 0 |
| 662 | 3890 | 3 | 658 | 库存调度单删除 | — | — | — | erp:stock-move:delete | b'1' | 0 |
| 663 | 3891 | 3 | 658 | 库存调度单导出 | — | — | — | erp:stock-move:export | b'1' | 0 |
| 664 | 3892 | 3 | 658 | 库存调度单审批 | — | — | — | erp:stock-move:update-status | b'1' | 0 |
| 665 | 3893 | 2 | 617 | 库存盘点 | check | erp/stock/check/index | ErpStockCheck | — | b'1' | 0 |
| 666 | 3894 | 3 | 665 | 库存盘点单查询 | — | — | — | erp:stock-check:query | b'1' | 0 |
| 667 | 3895 | 3 | 665 | 库存盘点单创建 | — | — | — | erp:stock-check:create | b'1' | 0 |
| 668 | 3896 | 3 | 665 | 库存盘点单更新 | — | — | — | erp:stock-check:update | b'1' | 0 |
| 669 | 3897 | 3 | 665 | 库存盘点单删除 | — | — | — | erp:stock-check:delete | b'1' | 0 |
| 670 | 3898 | 3 | 665 | 库存盘点单导出 | — | — | — | erp:stock-check:export | b'1' | 0 |
| 671 | 3899 | 3 | 665 | 库存盘点单审批 | — | — | — | erp:stock-check:update-status | b'1' | 0 |

#### finance 财务管理

| id | line | type | parent_id | name | path | component | component_name | permission | visible | status |
|---:|---:|---:|---:|---|---|---|---|---|---|---|
| 679 | 3907 | 1 | 597 | 财务管理 | finance | — | — | — | b'1' | 0 |
| 680 | 3908 | 2 | 679 | 结算账户 | account | erp/finance/account/index | ErpAccount | — | b'1' | 0 |
| 681 | 3909 | 3 | 680 | 结算账户查询 | — | — | — | erp:account:query | b'1' | 0 |
| 682 | 3910 | 3 | 680 | 结算账户创建 | — | — | — | erp:account:create | b'1' | 0 |
| 683 | 3911 | 3 | 680 | 结算账户更新 | — | — | — | erp:account:update | b'1' | 0 |
| 684 | 3912 | 3 | 680 | 结算账户删除 | — | — | — | erp:account:delete | b'1' | 0 |
| 685 | 3913 | 3 | 680 | 结算账户导出 | — | — | — | erp:account:export | b'1' | 0 |
| 721 | 3949 | 2 | 679 | 付款单 | payment | erp/finance/payment/index | ErpFinancePayment | — | b'1' | 0 |
| 722 | 3950 | 3 | 721 | 付款单查询 | — | — | — | erp:finance-payment:query | b'1' | 0 |
| 723 | 3951 | 3 | 721 | 付款单创建 | — | — | — | erp:finance-payment:create | b'1' | 0 |
| 724 | 3952 | 3 | 721 | 付款单更新 | — | — | — | erp:finance-payment:update | b'1' | 0 |
| 725 | 3953 | 3 | 721 | 付款单删除 | — | — | — | erp:finance-payment:delete | b'1' | 0 |
| 726 | 3954 | 3 | 721 | 付款单导出 | — | — | — | erp:finance-payment:export | b'1' | 0 |
| 727 | 3955 | 3 | 721 | 付款单审批 | — | — | — | erp:finance-payment:update-status | b'1' | 0 |
| 728 | 3956 | 2 | 679 | 收款单 | receipt | erp/finance/receipt/index | ErpFinanceReceipt | — | b'1' | 0 |
| 729 | 3957 | 3 | 728 | 收款单查询 | — | — | — | erp:finance-receipt:query | b'1' | 0 |
| 730 | 3958 | 3 | 728 | 收款单创建 | — | — | — | erp:finance-receipt:create | b'1' | 0 |
| 731 | 3959 | 3 | 728 | 收款单更新 | — | — | — | erp:finance-receipt:update | b'1' | 0 |
| 732 | 3960 | 3 | 728 | 收款单删除 | — | — | — | erp:finance-receipt:delete | b'1' | 0 |
| 733 | 3961 | 3 | 728 | 收款单导出 | — | — | — | erp:finance-receipt:export | b'1' | 0 |
| 734 | 3962 | 3 | 728 | 收款单审批 | — | — | — | erp:finance-receipt:update-status | b'1' | 0 |

#### ERP 首页

| id | line | type | parent_id | name | path | component | component_name | permission | visible | status |
|---:|---:|---:|---:|---|---|---|---|---|---|---|
| 736 | 3964 | 2 | 597 | ERP 首页 | home | erp/home/index.vue | ErpHome | erp:statistics:query | b'1' | 0 |

### 1.3 每个页面的按钮权限数量

| 分类 | 页面 id | 页面名称 | 页面 path | 按钮数 | 按钮 id 与权限后缀 |
|---|---:|---|---|---:|---|
| product 产品管理 | 599 | 产品信息 | product | 5 | 600 `erp:product:query`; 601 `erp:product:create`; 602 `erp:product:update`; 603 `erp:product:delete`; 604 `erp:product:export` |
| product 产品管理 | 605 | 产品分类 | product-category | 5 | 606 `erp:product-category:query`; 607 `erp:product-category:create`; 608 `erp:product-category:update`; 609 `erp:product-category:delete`; 610 `erp:product-category:export` |
| product 产品管理 | 611 | 产品单位 | unit | 5 | 612 `erp:product-unit:query`; 613 `erp:product-unit:create`; 614 `erp:product-unit:update`; 615 `erp:product-unit:delete`; 616 `erp:product-unit:export` |
| purchase 采购管理 | 637 | 供应商信息 | supplier | 5 | 638 `erp:supplier:query`; 639 `erp:supplier:create`; 640 `erp:supplier:update`; 641 `erp:supplier:delete`; 642 `erp:supplier:export` |
| purchase 采购管理 | 700 | 采购订单 | order | 6 | 701 `erp:purchase-order:query`; 702 `erp:purchase-order:create`; 703 `erp:purchase-order:update`; 704 `erp:purchase-order:delete`; 705 `erp:purchase-order:export`; 706 `erp:purchase-order:update-status` |
| purchase 采购管理 | 707 | 采购入库 | in | 6 | 708 `erp:purchase-in:query`; 709 `erp:purchase-in:create`; 710 `erp:purchase-in:update`; 711 `erp:purchase-in:delete`; 712 `erp:purchase-in:export`; 713 `erp:purchase-in:update-status` |
| purchase 采购管理 | 714 | 采购退货 | return | 6 | 715 `erp:purchase-return:query`; 716 `erp:purchase-return:create`; 717 `erp:purchase-return:update`; 718 `erp:purchase-return:delete`; 719 `erp:purchase-return:export`; 720 `erp:purchase-return:update-status` |
| sale 销售管理 | 652 | 客户信息 | customer | 5 | 653 `erp:customer:query`; 654 `erp:customer:create`; 655 `erp:customer:update`; 656 `erp:customer:delete`; 657 `erp:customer:export` |
| sale 销售管理 | 672 | 销售订单 | order | 6 | 673 `erp:sale-order:query`; 674 `erp:sale-order:create`; 675 `erp:sale-order:update`; 676 `erp:sale-order:delete`; 677 `erp:sale-order:export`; 678 `erp:sale-order:update-status` |
| sale 销售管理 | 686 | 销售出库 | out | 6 | 687 `erp:sale-out:query`; 688 `erp:sale-out:create`; 689 `erp:sale-out:update`; 690 `erp:sale-out:delete`; 691 `erp:sale-out:export`; 692 `erp:sale-out:update-status` |
| sale 销售管理 | 693 | 销售退货 | return | 6 | 694 `erp:sale-return:query`; 695 `erp:sale-return:create`; 696 `erp:sale-return:update`; 697 `erp:sale-return:delete`; 698 `erp:sale-return:export`; 699 `erp:sale-return:update-status` |
| stock 库存管理 | 618 | 仓库信息 | warehouse | 5 | 619 `erp:warehouse:query`; 620 `erp:warehouse:create`; 621 `erp:warehouse:update`; 622 `erp:warehouse:delete`; 623 `erp:warehouse:export` |
| stock 库存管理 | 624 | 产品库存 | stock | 2 | 625 `erp:stock:query`; 626 `erp:stock:export` |
| stock 库存管理 | 627 | 出入库明细 | record | 2 | 628 `erp:stock-record:query`; 629 `erp:stock-record:export` |
| stock 库存管理 | 630 | 其它入库 | in | 6 | 631 `erp:stock-in:query`; 632 `erp:stock-in:create`; 633 `erp:stock-in:update`; 634 `erp:stock-in:delete`; 635 `erp:stock-in:export`; 643 `erp:stock-in:update-status` |
| stock 库存管理 | 644 | 其它出库 | out | 6 | 645 `erp:stock-out:query`; 646 `erp:stock-out:create`; 647 `erp:stock-out:update`; 648 `erp:stock-out:delete`; 649 `erp:stock-out:export`; 650 `erp:stock-out:update-status` |
| stock 库存管理 | 658 | 库存调拨 | move | 6 | 659 `erp:stock-move:query`; 660 `erp:stock-move:create`; 661 `erp:stock-move:update`; 662 `erp:stock-move:delete`; 663 `erp:stock-move:export`; 664 `erp:stock-move:update-status` |
| stock 库存管理 | 665 | 库存盘点 | check | 6 | 666 `erp:stock-check:query`; 667 `erp:stock-check:create`; 668 `erp:stock-check:update`; 669 `erp:stock-check:delete`; 670 `erp:stock-check:export`; 671 `erp:stock-check:update-status` |
| finance 财务管理 | 680 | 结算账户 | account | 5 | 681 `erp:account:query`; 682 `erp:account:create`; 683 `erp:account:update`; 684 `erp:account:delete`; 685 `erp:account:export` |
| finance 财务管理 | 721 | 付款单 | payment | 6 | 722 `erp:finance-payment:query`; 723 `erp:finance-payment:create`; 724 `erp:finance-payment:update`; 725 `erp:finance-payment:delete`; 726 `erp:finance-payment:export`; 727 `erp:finance-payment:update-status` |
| finance 财务管理 | 728 | 收款单 | receipt | 6 | 729 `erp:finance-receipt:query`; 730 `erp:finance-receipt:create`; 731 `erp:finance-receipt:update`; 732 `erp:finance-receipt:delete`; 733 `erp:finance-receipt:export`; 734 `erp:finance-receipt:update-status` |
| ERP 首页 | 736 | ERP 首页 | home | 0 | — |

按钮数量校验：product 15、stock 33、purchase 23、sale 23、finance 17，合计 **111**；另有 ERP 首页 0 个按钮。最常见的页面是 6 个按钮（query/create/update/delete/export + update-status），纯查询页只有 2 个（query/export）。

## 2. ERP 字典

### 2.1 `system_dict_type`（`erp_*`，共 2 条）

| id | type | name | status | line |
|---:|---|---|---:|---:|
| 77 | erp_stock_record_biz_type | ERP 库存明细的业务类型 | 0 | 2697 |
| 78 | erp_audit_status | ERP 审批状态 | 0 | 2698 |

### 2.2 `system_dict_data`（对应值，共 22 条）

| id | dict_type | sort | value | label | color_type | css_class | line |
|---:|---|---:|---|---|---|---|---:|
| 323 | erp_audit_status | 10 | 10 | 未审核 | default | — | 868 |
| 324 | erp_audit_status | 20 | 20 | 已审核 | success | — | 869 |
| 319 | erp_stock_record_biz_type | 10 | 10 | 其它入库 | — | — | 864 |
| 320 | erp_stock_record_biz_type | 11 | 11 | 其它入库（作废） | danger | — | 865 |
| 321 | erp_stock_record_biz_type | 20 | 20 | 其它出库 | — | — | 866 |
| 322 | erp_stock_record_biz_type | 21 | 21 | 其它出库（作废） | danger | — | 867 |
| 325 | erp_stock_record_biz_type | 30 | 30 | 调拨入库 | — | — | 870 |
| 326 | erp_stock_record_biz_type | 31 | 31 | 调拨入库（作废） | danger | — | 871 |
| 327 | erp_stock_record_biz_type | 32 | 32 | 调拨出库 | — | — | 872 |
| 328 | erp_stock_record_biz_type | 33 | 33 | 调拨出库（作废） | danger | — | 873 |
| 329 | erp_stock_record_biz_type | 40 | 40 | 盘盈入库 | — | — | 874 |
| 330 | erp_stock_record_biz_type | 41 | 41 | 盘盈入库（作废） | danger | — | 875 |
| 331 | erp_stock_record_biz_type | 42 | 42 | 盘亏出库 | — | — | 876 |
| 332 | erp_stock_record_biz_type | 43 | 43 | 盘亏出库（作废） | danger | — | 877 |
| 333 | erp_stock_record_biz_type | 50 | 50 | 销售出库 | — | — | 878 |
| 334 | erp_stock_record_biz_type | 51 | 51 | 销售出库（作废） | danger | — | 879 |
| 335 | erp_stock_record_biz_type | 60 | 60 | 销售退货入库 | — | — | 880 |
| 336 | erp_stock_record_biz_type | 61 | 61 | 销售退货入库（作废） | danger | — | 881 |
| 337 | erp_stock_record_biz_type | 70 | 70 | 采购入库 | — | — | 882 |
| 338 | erp_stock_record_biz_type | 71 | 71 | 采购入库（作废） | danger | — | 883 |
| 339 | erp_stock_record_biz_type | 80 | 80 | 采购退货出库 | — | — | 884 |
| 340 | erp_stock_record_biz_type | 81 | 81 | 采购退货出库（作废） | danger | — | 885 |

说明：`erp_stock_record_biz_type` 20 条（319–322、325–340），`erp_audit_status` 2 条（323、324），合计 22 条；主仓与主文件完全一致。`erp_stock_record_biz_type` 的“作废”值统一用 `color_type=danger`，其余为空。

## 3. 角色与菜单分配

### 3.1 admin 角色

| id | name | code | type | status | tenant_id | line |
|---:|---|---|---:|---:|---:|---:|
| 1 | 超级管理员 | super_admin | 1 | 0 | 1 | 7110 |

即：admin 用户对应的超级管理员角色是 `system_role.id=1`、`code=super_admin`、`type=1`（内置）、`tenant_id=1`。

### 3.2 `system_role_menu` 是否已分配 ERP 菜单

**结论：SQL 种子里没有给任何角色分配 ERP 菜单（597–736 一条都没有）。** 证据：

```sql
-- 主文件中 role_id=1 的 245 条分配，menu_id 最小 1169、最大 25288，均不在 ERP 区间
SELECT COUNT(*) FROM system_role_menu WHERE role_id = 1 AND menu_id BETWEEN 597 AND 736; -- 0
-- 扩大到场所有角色，结果仍为 0
SELECT COUNT(*) FROM system_role_menu WHERE menu_id BETWEEN 597 AND 736; -- 0
-- 反向校验：role_id=1 的 245 条中，最小/最大 menu_id
SELECT MIN(menu_id), MAX(menu_id), COUNT(*) FROM system_role_menu WHERE role_id = 1; -- 1169, 25288, 245
```

- `common` 角色（id=2）有 635 条分配，同样不含 ERP。
- 因此 ERP 菜单仅靠 `system_menu` 存在；若运行时不按 `super_admin` 做代码旁路，admin 也看不到 ERP。第三阶段若要求 admin 显式拥有 ERP，需要补 `system_role_menu` 行。

### 3.3 `system_role_menu` 的 id 上限与分配写法

- 主文件最大 id：**12202**（line 9233，`role_id=213, menu_id=25342`）；DDL `AUTO_INCREMENT = 12203`。
- 主仓 `_ref` 最大 id：**12498**（ref line 7574，`role_id=1, menu_id=25362`，tenant 1）。该行是手工补种，反而大于 DDL 的 12203，说明 **不能只信 AUTO_INCREMENT，必须用 `MAX(id)+1` 规划**。
- 分配写法：一行一条 `INSERT`，显式写 `id`，列为 `(id, role_id, menu_id, creator, create_time, updater, update_time, deleted, tenant_id)`；没有批量 `VALUES`、没有 `ON DUPLICATE KEY`。样例：

```sql
INSERT INTO `system_role_menu` (`id`, `role_id`, `menu_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`) VALUES (263, 109, 1, '1', '2022-02-22 00:56:14', '1', '2026-08-14 01:49:42', b'0', 121);
INSERT INTO `system_role_menu` (`id`, `role_id`, `menu_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`) VALUES (12202, 213, 25342, '1', '2026-10-30 16:22:20', '1', '2026-10-30 16:22:20', b'0', 1);
```

- `tenant_id` 必须与角色的租户一致（role 1/2/3 等 → 1；role 109 → 121；role 111 → 122）。种子里 role 1 有 12 条 `tenant_id=0`（line 7736、8655–8665），属于异常数据。
- 数据质量提示：`system_role_menu` 存在 18 组重复 `(role_id, menu_id)`（多出 35 行，例如 role 109 + menu 4 重复 3 次），另有 64 行指向 32 个不存在的 menu_id（如 1679、1684、1703…），做新种子时不要原样复制。

## 4. ID 规划

### 4.1 各表 id 上限

| 表 | 主文件最大 id | 主文件 AUTO_INCREMENT | 主仓最大 id | 证据（主文件 line） |
|---|---:|---:|---:|---:|
| `system_menu` | 25343 | 25344 | 25369 | 6674（25343 页面更新） |
| `system_role_menu` | 12202 | 12203 | 12498 | 9233（role 213 → menu 25342） |
| `system_dict_type` | 627 | 628 | 627 | 3071（cms_census_issue_type） |
| `system_dict_data` | 3013 | 3014 | 3025 | 2595（cms_static_task_type） |
| `system_role` | 213 | 214 | 213 | 7123（cms_remaining_writer_20261030） |
| `system_users` | 282 | 283 | 282 | 9685（cmsremaining20261030） |
| `system_dept` | 125 | 130 | 125 | 517 |

注意：主仓 `system_menu` 的 7 条手工补种（25362–25369）和 `system_role_menu` 的 12498 都大于各自 DDL 的 AUTO_INCREMENT，再次说明规划时以 `MAX(id)` 为准。

### 4.2 menu id 的分块规律

- 菜单 id 是**全局命名空间**（`system_menu` 没有 `tenant_id`），不按租户分段。
- 公开种子基本按“模块块”分配：核心 1–~2000；`PMS=8000`、`OA=8200`、`EAM=12940`、`AI Agent=20410`、`AI2=20738`、`workbench=22429`、`chart-center=22430`；后补的 CMS 功能集中在 25243–25343。
- 主文件最大 25343，且 25344–25999 目前为空。

### 4.3 建议

| 用途 | 建议 id 段 | 依据 |
|---|---|---|
| 新 workbench 菜单 | **26000–26999**（根菜单建议 26000） | 现有最大 25343；26000 起完全避开当前数据，并给上游可能使用的 25344–25999 留出空间。若只追求最小可用，25344+ 也可行，但将来合上游时有碰撞风险。 |
| 新 workbench 的角色-菜单分配 | **13000–13999** | 主文件最大 12202，主仓已出现 12498；13000 起可同时避开两条线。仅用主文件时 12203+ 也可。 |
| 新 workbench 字典类型 | **700–799** | 现有最大 627（EAM/CMS 已占 570–627）；628–699 留空，700 起成块管理。直接用 628+ 也合法。 |
| 新 workbench 字典数据 | **3100–3199** | 主文件最大 3013、主仓最大 3025；3100 起避开两者。直接用 3014+ 也可。 |
| 新角色 | **214+** | `system_role` 最大 213、AUTO_INCREMENT=214；建议新角色从 214 或 300 起。 |

## 5. 未启用模块的根菜单清单

背景：后端只有 `yudao-module-system`、`yudao-module-infra` 两个业务模块（`/home/marcus/project/my-workbench/backend/`），pay/bpm/mp/member/mall/crm/erp/ai/iot/mes/wms/im/hrm/cms/fms/pms/oa/eam/ai1/ai2 在 SQL 里有菜单、但后端没有对应 Java 模块，属于“有菜单、未启用”。前端 `web-antd/src/views` 等目录反而有这些模块的页面。

下表按 `parent_id=0` 列出全部 28 个根菜单；`sub` 为含根自身的递归子树规模。

| id | line | type | name | path | sub | t1/t2/t3 | 外链 | 归类/备注 |
|---:|---:|---:|---|---|---:|---|---|---|
| 1 | 3236 | 1 | 系统管理 | /system | 122 | 6/27/89 | 否 | 核心模块（后端已存在） |
| 2 | 3237 | 1 | 基础设施 | /infra | 76 | 3/22/51 | 否 | 核心模块（后端已存在） |
| 114 | 3349 | 1 | 支付管理 | /pay | 39 | 3/9/27 | 否 | 业务模块 `pay`（未启用） |
| 148 | 3377 | 1 | 工作流程 | /bpm | 59 | 3/15/41 | 否 | 业务模块 `bpm`（未启用） |
| 194 | 3422 | 1 | 作者动态 | https://www.iocoder.cn | 1 | 1/0/0 | 是 | 外链（type=1，无子菜单） |
| 207 | 3435 | 2 | 报表管理 | /report | 10 | 0/4/6 | 否 | **异常**：根节点却是 `type=2` |
| 272 | 3500 | 1 | MP 公众号管理 | /mp | 51 | 1/11/39 | 否 | 业务模块 `mp`（未启用） |
| 347 | 3575 | 1 | Boot 开发文档 | https://doc.iocoder.cn/ | 1 | 1/0/0 | 是 | 外链（type=1，无子菜单） |
| 348 | 3576 | 1 | Cloud 开发文档 | https://cloud.iocoder.cn | 1 | 1/0/0 | 是 | 外链（type=1，无子菜单） |
| 373 | 3601 | 1 | 会员中心 | /member | 38 | 2/8/28 | 否 | 业务模块 `member`（未启用） |
| 449 | 3677 | 1 | MALL 商城系统 | /mall | 186 | 12/40/134 | 否 | 业务模块 `mall`（未启用） |
| 480 | 3708 | 1 | CRM 系统 | /crm | 92 | 3/23/66 | 否 | 业务模块 `crm`（未启用） |
| 597 | 3825 | 1 | ERP 系统 | /erp | 139 | 6/22/111 | 否 | 业务模块 `erp`（未启用）；ERP 明细见 §1 |
| 791 | 4019 | 1 | AI 大模型 | /ai | 57 | 2/16/39 | 否 | 业务模块 `ai`（未启用） |
| 860 | 4086 | 1 | IoT 物联网 | /iot | 74 | 5/11/58 | 否 | 业务模块 `iot`（未启用） |
| 959 | 4172 | 1 | MES 系统 | /mes | 385 | 9/61/315 | 否 | 业务模块 `mes`（未启用） |
| 1348 | 4557 | 1 | WMS 系统 | /wms | 69 | 3/12/54 | 否 | 业务模块 `wms`（未启用） |
| 1418 | 4626 | 1 | IM 即时通讯 | /im | 51 | 5/14/32 | 否 | 业务模块 `im`（未启用） |
| 1476 | 4684 | 1 | HRM 人力资源 | /hrm | 161 | 14/36/111 | 否 | 业务模块 `hrm`（未启用） |
| 1637 | 4845 | 1 | 网站管理 | /cms | 279 | 9/44/226 | 否 | 业务模块 `cms`（未启用） |
| 1894 | 4980 | 1 | FMS 财务管理 | /fms | 133 | 6/26/101 | 否 | 业务模块 `fms`（未启用） |
| 8000 | 5113 | 1 | PMS 项目管理 | /pms | 48 | 3/13/32 | 否 | 业务模块 `pms`（未启用） |
| 8200 | 5161 | 1 | OA 办公协同 | /oa | 151 | 16/42/93 | 否 | 业务模块 `oa`（未启用） |
| 12940 | 5356 | 1 | EAM 资产管理 | /eam | 1052 | 29/201/822 | 否 | 业务模块 `eam`（未启用） |
| 20410 | 5762 | 1 | AI Agent 平台 | /ai1 | 49 | 1/9/39 | 否 | 业务模块 `ai1`（未启用） |
| 20738 | 5806 | 1 | AI2 | /ai2 | 71 | 1/10/60 | 否 | 业务模块 `ai2`（未启用） |
| 22429 | 6521 | 1 | 工作台 | /workbench | 12 | 2/8/2 | 否 | 本地预置工作台，见 §6 |
| 22430 | 6522 | 1 | 图表中心 | /chart-center | 32 | 3/15/14 | 否 | 本地预置图表中心 |

- 20 个业务模块根菜单合计 **3184 条菜单**，占全库 3439 条的 92.6%；核心 system+infra 只有 122+76=198 条。第三阶段若只要 system/infra/erp，可安全过滤掉大头；若要保留 `22429` 工作台，则还需保留它依赖的 EAM 页面，不能把 EAM 全部删掉。
- 外链根菜单 3 个：`194 作者动态`（`https://www.iocoder.cn`）、`347 Boot 开发文档`（`https://doc.iocoder.cn/`）、`348 Cloud 开发文档`（`https://cloud.iocoder.cn`），均为 `type=1`、无子菜单。
- `207 报表管理` 的 `type=2` 却 `parent_id=0`，是结构异常；它有 4 个 `type=2` 子节点和 6 个 `type=3`（sub=10）。
- 除 207 外，其余根菜单都是 `type=1`；所有根菜单 `visible=b'1'`、`status=0`。

## 6. 预置「工作台」根菜单 22429

### 6.1 根行

| id | line | type | parent_id | name | path | icon | component | component_name | permission | visible | status |
|---:|---:|---:|---:|---|---|---|---|---|---|---|---|
| 22429 | 6521 | 1 | 0 | 工作台 | /workbench | ep:monitor | — | — | — | b'1' | 0 |

创建/更新时间均为 `2026-10-17 13:04:40`，creator/updater 为空，`sort=0`。

### 6.2 子树（12 条）

| id | line | type | parent_id | name | path | component | component_name | permission |
|---:|---:|---:|---:|---|---|---|---|---|
| 22429 | 6521 | 1 | 0 | 工作台 | /workbench | — | — | — |
| 22444 | 6536 | 1 | 22429 | 我的固资 | my-asset | — | — | — |
| 21021 | 5988 | 2 | 22444 | 全员盘点 | inventory-employee | eam/inventory/employee/index | EamInventoryEmployee | — |
| 21022 | 5989 | 3 | 21021 | 员工盘点登记 | — | — | — | eam:inventory:employee-update |
| 21023 | 5990 | 3 | 21021 | 员工盘点查询 | — | — | — | eam:inventory:employee-query |
| 22449 | 6540 | 2 | 22444 | 资产申请 | my-apply | eam/asset/employee-apply/index?pageCode=self | EamAssetEmployeeApplySelf | — |
| 22450 | 6541 | 2 | 22444 | 交接申请 | my-handover | eam/asset/employee-handover/index?pageCode=self | EamAssetEmployeeHandoverSelf | — |
| 22451 | 6542 | 2 | 22444 | 报失申请 | my-loss | eam/asset/employee-loss/index?pageCode=self | EamAssetEmployeeLossSelf | — |
| 22452 | 6543 | 2 | 22444 | 报修申请 | my-repair | eam/asset/employee-repair/index?pageCode=self | EamAssetEmployeeRepairSelf | — |
| 22453 | 6544 | 2 | 22444 | 资产上报 | my-user-report | eam/asset/user-report/index | EamAssetUserReportSelf | — |
| 22454 | 6545 | 2 | 22444 | 物品申请 | my-goods-apply | eam/stock/goods/use/index | EamStockGoodsUseSelf | — |
| 22470 | 6561 | 2 | 22444 | 我的资产（待建设） | my-asset-list | Error/404?todo=my-asset-list | EamTodoMyAsset | — |

结构：`22429 工作台(根)` → `22444 我的固资(type=1)` → 8 个 `type=2` 页面 + 2 个 `type=3` 按钮。

要点/异常：

- 这不是通用工作台，而是 **EAM 员工自助**：资产申请、交接、报失、报修、资产上报、物品申请等，component 全指向 `eam/asset/employee-*` 和 `eam/stock/goods/use`。
- `22470 我的资产（待建设）` 的 component 是 `Error/404?todo=my-asset-list`，明确是占位 404。
- `21021 全员盘点`、`21022/21023` 的 id 远小于父节点 22444，却以 22444 为父，说明是后期硬挂进来的；`21021` 同时把 2 个按钮带进了工作台子树。
- `22429` 只分配给 EAM 角色：`system_role_menu` 11876（role 190 → 22429）、11891（role 190 → 22444）、11962（role 191 → 22429）、11963（role 191 → 22444）；role 1/2 均未分配。
- 旁边还有 `22430 图表中心`（root，type=1，sub=32），同样分配给 role 190（11877）。

## 7. DDL 约定

### 7.1 BaseDO 列（以 `system_users` 为准）

| 列 | 类型 | NULL/默认 | 排序规则 | 注释 |
|---|---|---|---|---|
| `id` | `bigint` | `NOT NULL AUTO_INCREMENT` | — | 各表主键，如“用户ID” |
| `creator` | `varchar(64)` | `NULL DEFAULT ''` | `utf8mb4_unicode_ci` | 创建者 |
| `create_time` | `datetime` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | — | 创建时间 |
| `updater` | `varchar(64)` | `NULL DEFAULT ''` | `utf8mb4_unicode_ci` | 更新者 |
| `update_time` | `datetime` | `NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | — | 更新时间 |
| `deleted` | `bit(1)` | `NOT NULL DEFAULT b'0'` | — | 是否删除（逻辑删除，**不是** datetime） |
| `tenant_id` | `bigint` | `NOT NULL DEFAULT 0` | — | 租户编号（仅多租户表有） |

- 表级：`ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci`；所有 varchar 列显式 `CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci`。
- 主键：``PRIMARY KEY (`id`) USING BTREE``。
- 索引：``INDEX `idx_xxx`(`col` ASC) USING BTREE``；没有外键约束。示例：`system_users` 有 `idx_username`、`idx_mobile`、`idx_email`、`idx_dept_id`；`system_role_menu` 只有 `idx_role_id(role_id)`，**没有** `(role_id, menu_id)` 唯一索引。
- `system_dict_type` 额外有 `deleted_time datetime NULL DEFAULT NULL`；`system_dict_data` 没有。

### 7.2 `tenant_id` 有无（与本次种子相关的表）

| 表 | tenant_id | 说明 |
|---|---|---|
| `system_users` | 有 | `bigint NOT NULL DEFAULT 0`，并有 4 个二级索引 |
| `system_role` | 有 | 角色按租户隔离 |
| `system_role_menu` | 有 | 租户 + 角色 + 菜单；只有 `idx_role_id` |
| `system_dept` | 有 | 部门按租户隔离 |
| `system_user_role` / `system_user_post` / `system_post` | 有 | 关联/岗位表 |
| `system_menu` | **无** | 菜单是全局表，id 全局唯一，不分租户 |
| `system_dict_type` / `system_dict_data` | **无** | 字典全局；字典 id/type 也全局唯一 |

全库 48 张表中 26 张有 `tenant_id`；`system_menu`、`system_dict_*`、`system_tenant*`、`system_mail_*`、`system_sms_*`、`system_oauth2_client` 等没有。

### 7.3 对第三阶段的含义

- 新表应沿用同一套 BaseDO：`bigint` 自增主键 + `creator/updater` + `create_time/update_time` + `bit(1) deleted`；若做多租户，再加 `tenant_id bigint NOT NULL DEFAULT 0`。
- `system_menu` 与字典是全局表，新增 workbench 菜单/字典时不要加 `tenant_id`；角色-菜单分配才带 `tenant_id`。
- 本 dump 没有 `erp_*` 或 workbench 业务表，第三阶段需要自己写业务表 DDL；`system_users` 可直接作为列类型/默认值/索引写法的模板。

## 8. 结论：复用 / 新建 / 清理

### 8.1 可直接复用

1. **ERP 菜单树 597–736（139 条）**：结构完整、id 连续、visible/status 干净，按 product/stock/purchase/sale/finance 五段组织，权限命名统一。主文件与主仓完全一致，可直接作为 ERP 菜单种子。
2. **ERP 字典 2 个类型 + 22 条数据（type 77/78，data 319–340）**：够用且与菜单审批/库存明细业务对应，可直接复用。
3. **admin 角色行（id=1, code=super_admin）** 和 **BaseDO/pk/index 写法** 可直接复用。
4. 若接受 EAM 员工自助作为“工作台”，`22429` 子树可复用；但它不适合作为通用工作台（见 8.3）。

### 8.2 必须新建

1. **workbench 业务表 DDL**：dump 中不存在 workbench/erp 业务表，必须新写，并遵循 §7 的 BaseDO 约定。
2. **workbench 菜单**：建议新根菜单 **26000**，页面/按钮占 26000–26999；不要改 597 起的 ERP id，也不要复用 22429 的 EAM 语义。
3. **角色-菜单分配**：ERP 菜单当前对任何角色都未分配（含 role 1）。若运行时没有 `super_admin` 旁路，必须为 admin 补 597–736 的 `system_role_menu` 行；建议 id 从 **13000** 起。
4. **workbench 字典**：如需要新字典，type id 从 **700** 起、data id 从 **3100** 起。
5. **新角色**：如需独立 workbench 角色，`system_role.id` 从 **214** 起。

### 8.3 必须清理 / 不要照搬

1. **`system_role_menu` 脏数据**：64 行孤儿引用（32 个不存在的 menu_id）、18 组重复分配（多 35 行）、12 条 `tenant_id=0` 的 role 1 记录。做干净种子时应过滤。
2. **`22429 工作台` 不是通用工作台**：其子树是 EAM 员工自助，含 404 占位（22470）和倒挂挂载（21021–21023）。如果第三阶段要“工作台”，应新建根菜单，而不是把它改名复用。
3. **未启用模块菜单应过滤**：20 个业务模块根菜单合计 3184 条（占 3439 条的 92.6%），且后端没有对应 Java 模块；只保留 system/infra/erp/workbench 时能显著缩小种子。
4. **主仓 vs 主文件的差异**：`_ref` 多出 7 条 AI 菜单（25362、25364–25369）、12 条 AI 字典（3014–3025）和 1 条 role_menu（12498）。主文件已经把它们清掉；第三阶段要明确以主文件为准，避免合并时把 `_ref` 的 AI/OCR/语音种子带回来。
5. **不要依赖 AUTO_INCREMENT**：主仓的手工补种已让 `system_menu` 最大 id（25369）/`system_role_menu` 最大 id（12498）超过 DDL 的 AUTO_INCREMENT（25344/12203）。新 id 一律用 `MAX(id)+1` 或固定预留段。

## 9. 主仓对比摘要

| 表 | 主文件 | 主仓 `_ref` | 差异 |
|---|---:|---:|---|
| `system_menu` | 3439 | 3446 | ref 多 7 条 AI 菜单：25362 OCR 文字识别、25364 语音管理、25365/25366 语音查询/删除、25367 OCR 管理、25368/25369 OCR 查询/删除 |
| `system_dict_data` | 2050 | 2062 | ref 多 12 条 ai_* 字典（3014–3025） |
| `system_role_menu` | 2086 | 2087 | ref 多 id=12498（role 1 → menu 25362，tenant 1） |
| `system_dict_type` | 451 | 451 | 相同 |
| `system_role` | 14 | 14 | 相同 |
| `system_users` | 27 | 27 | 相同 |

结论：ERP 相关种子在主文件与主仓完全一致；差异只在 AI/OCR/语音，主文件是清理后的版本。

---

附：本报告所有 id/line 均由脚本逐条解析 dump 得到；ERP 的 735（CRM 待办事项）已按 parent 链从 ERP 统计中排除。

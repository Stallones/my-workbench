<script lang="ts" setup>
import StockLedgerView from '../shared/stock-ledger-view.vue';

/** ERP 甲供库存（纯只读台账：合同量 / 累计到场 / 已退回 / 累计消耗 / 当前结存） */
defineOptions({ name: 'ErpStockOwnerStock' });
</script>

<template>
  <StockLedgerView owner-type="A" title="甲供库存" />
</template>

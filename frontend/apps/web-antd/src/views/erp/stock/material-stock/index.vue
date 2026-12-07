<script lang="ts" setup>
import StockLedgerView from '../shared/stock-ledger-view.vue';

/** ERP 物料库存（纯只读台账：累计入库 / 累计消耗 / 当前结存 / 结存估值 + FIFO 批次流水） */
defineOptions({ name: 'ErpStockMaterialStock' });
</script>

<template>
  <StockLedgerView owner-type="B" title="物料库存" />
</template>

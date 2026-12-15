<script lang="ts" setup>
import type { ErpDocFlowApi } from '#/api/erp/construction/doc-flow';

import { ref, watch } from 'vue';
import { useRouter } from 'vue-router';

import { Button, Tag } from 'ant-design-vue';

import { getDocFlowTrace } from '#/api/erp/construction/doc-flow';

const props = defineProps<{
  docId?: number;
  docType?: string;
}>();

const emit = defineEmits<{
  navigate: [];
}>();

const router = useRouter();
const steps = ref<ErpDocFlowApi.DocFlowStep[]>([]);
let requestSeq = 0;

watch(
  () => [props.docType, props.docId] as const,
  async ([docType, docId]) => {
    const seq = ++requestSeq;
    if (!docType || !docId) {
      steps.value = [];
      return;
    }
    try {
      const resp = await getDocFlowTrace(docType, docId);
      if (seq !== requestSeq) {
        return;
      }
      steps.value = resp?.steps ?? [];
    } catch {
      if (seq === requestSeq) {
        steps.value = [];
      }
    }
  },
  { immediate: true },
);

function getStepCardClass(state?: ErpDocFlowApi.DocFlowStepState) {
  switch (state) {
    case 'ACTIVE': {
      return 'border-primary/60 bg-primary/5';
    }
    case 'DONE': {
      return 'border-emerald-500/40 bg-emerald-50/40 dark:bg-emerald-950/20';
    }
    case 'VOIDED': {
      return 'border-red-400/40 bg-red-50/40 dark:bg-red-950/20';
    }
    default: {
      return 'border-border/70 bg-card/60';
    }
  }
}

function handleNavigate(routePath?: string) {
  if (!routePath) {
    return;
  }
  emit('navigate');
  void router.push(routePath);
}
</script>

<template>
  <div
    v-if="steps.length > 0"
    class="mb-3 rounded-md border border-border bg-muted/25 px-3 py-2.5"
  >
    <div class="mb-2 text-xs font-medium text-muted-foreground">
      单据流转链路
    </div>
    <div class="flex items-stretch gap-2 overflow-x-auto pb-1">
      <template v-for="(step, idx) in steps" :key="`${step.stageKey}-${idx}`">
        <div
          class="flex min-w-[128px] max-w-[240px] flex-1 flex-col justify-between gap-1 rounded-md border px-2.5 py-2 transition-colors"
          :class="getStepCardClass(step.state)"
        >
          <div class="flex items-center justify-between gap-1.5">
            <span class="truncate text-xs font-medium text-foreground">
              {{ step.stageLabel }}
            </span>
            <Tag
              v-if="step.statusLabel"
              :color="step.statusColor || 'default'"
              class="mr-0! text-[11px]!"
            >
              {{ step.statusLabel }}
            </Tag>
          </div>

          <div
            v-if="step.docNo"
            class="truncate font-mono text-xs text-foreground/90"
          >
            <Button
              v-if="step.routePath"
              type="link"
              size="small"
              class="h-auto! p-0! font-mono! text-xs!"
              @click="handleNavigate(step.routePath)"
            >
              {{ step.docNo }}
            </Button>
            <span v-else>{{ step.docNo }}</span>
          </div>

          <div
            v-if="step.amountSummary"
            class="text-xs font-medium text-muted-foreground"
          >
            {{ step.amountSummary }}
          </div>

          <div
            v-if="step.subDocs && step.subDocs.length > 0"
            class="mt-0.5 flex flex-wrap gap-1"
          >
            <template
              v-for="(sub, subIdx) in step.subDocs"
              :key="`${sub.docType}-${sub.docId ?? subIdx}`"
            >
              <Tag
                :color="sub.statusColor || 'default'"
                class="mr-0! text-[11px]!"
                :class="sub.routePath ? 'cursor-pointer hover:opacity-80' : ''"
                @click="handleNavigate(sub.routePath)"
              >
                {{ sub.docNo || sub.docType }}
                <template v-if="sub.statusLabel">
                  · {{ sub.statusLabel }}
                </template>
              </Tag>
            </template>
          </div>
        </div>

        <div
          v-if="idx < steps.length - 1"
          class="flex shrink-0 items-center px-0.5 text-xs text-muted-foreground"
        >
          →
        </div>
      </template>
    </div>
  </div>
</template>

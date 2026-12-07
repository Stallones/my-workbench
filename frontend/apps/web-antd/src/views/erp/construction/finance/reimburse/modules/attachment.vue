<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';
import type { UploadRequestOption } from 'ant-design-vue/es/vc-upload/interface';

import type { ErpConstructionFinanceApi } from '#/api/erp/construction/finance';

import { computed, onMounted, ref, watch } from 'vue';

import { useAccess } from '@vben/access';

import { Button, message, Popconfirm, Table, Upload } from 'ant-design-vue';

import {
  createReimburseAttachment,
  deleteReimburseAttachment,
  getReimburseAttachmentList,
} from '#/api/erp/construction/finance';
import { uploadFile } from '#/api/infra/file';

import { REIMBURSE_STATUS } from '../../constants';

const props = defineProps<{ reimburseId: number; status?: number }>();
const emit = defineEmits(['success']);

const loading = ref(false);
const uploading = ref(false);
const attachments = ref<ErpConstructionFinanceApi.ReimburseAttachment[]>([]);
const { hasAccessByCodes } = useAccess();

/** 已审核/已报销状态外允许补充上传附件 */
const canUpload = computed(
  () =>
    hasAccessByCodes(['erp:reimburse:create']) &&
    props.status !== REIMBURSE_STATUS.VOIDED,
);

/** 仅草稿（或未传入状态）允许删除附件 */
const canDelete = computed(
  () =>
    hasAccessByCodes(['erp:reimburse:delete']) &&
    (props.status === undefined || props.status === REIMBURSE_STATUS.DRAFT),
);

const columns: TableColumnsType<ErpConstructionFinanceApi.ReimburseAttachment> =
  [
    { title: '文件名', dataIndex: 'fileName', key: 'fileName', width: 260 },
    { title: '大小', dataIndex: 'fileSize', key: 'fileSize', width: 100 },
    {
      title: '上传时间',
      dataIndex: 'createTime',
      key: 'createTime',
      width: 180,
    },
    { title: '操作', key: 'actions', width: 80 },
  ];

/** 格式化文件大小 */
function formatFileSize(size?: number) {
  if (!size) {
    return '-';
  }
  if (size < 1024) {
    return `${size} B`;
  }
  if (size < 1024 * 1024) {
    return `${(size / 1024).toFixed(1)} KB`;
  }
  return `${(size / 1024 / 1024).toFixed(1)} MB`;
}

/** 加载附件列表 */
async function loadAttachments() {
  if (!props.reimburseId) {
    attachments.value = [];
    return;
  }
  loading.value = true;
  try {
    attachments.value = await getReimburseAttachmentList(props.reimburseId);
  } finally {
    loading.value = false;
  }
}

/** 上传附件 */
async function customRequest(options: UploadRequestOption) {
  const file = options.file as File;
  uploading.value = true;
  try {
    const res: any = await uploadFile({ file });
    const fileUrl = typeof res === 'string' ? res : res?.url || res?.data;
    if (!fileUrl) {
      throw new Error('上传失败：未返回文件地址');
    }
    const fileObj = res && typeof res === 'object' ? res : undefined;
    await createReimburseAttachment({
      bizId: props.reimburseId,
      fileId: fileObj?.id,
      fileUrl,
      fileName: fileObj?.name || file.name,
      fileSize:
        (Number(fileObj?.size) > 0 ? Number(fileObj.size) : undefined) ??
        file.size,
    });
    options.onSuccess?.(res);
    message.success('附件上传成功');
    await loadAttachments();
    emit('success');
  } catch (error) {
    message.error((error as Error).message || '上传失败');
    options.onError?.(error as Error);
  } finally {
    uploading.value = false;
  }
}

/** 删除附件 */
async function handleDelete(record: Record<string, any>) {
  const row = record as ErpConstructionFinanceApi.ReimburseAttachment;
  if (!row.id) {
    return;
  }
  await deleteReimburseAttachment(row.id);
  message.success('附件删除成功');
  await loadAttachments();
  emit('success');
}

watch(
  () => props.reimburseId,
  () => loadAttachments(),
);
onMounted(loadAttachments);
</script>

<template>
  <div>
    <div v-if="canUpload" class="mb-2 flex justify-end">
      <Upload
        :custom-request="customRequest"
        :disabled="uploading"
        :show-upload-list="false"
      >
        <Button :loading="uploading" type="default">上传附件</Button>
      </Upload>
    </div>
    <Table
      :columns="columns"
      :data-source="attachments"
      :loading="loading"
      :pagination="false"
      row-key="id"
      size="small"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'fileName'">
          <a
            v-if="record.fileUrl"
            :href="record.fileUrl"
            target="_blank"
            rel="noopener noreferrer"
          >
            {{ record.fileName || '查看附件' }}
          </a>
          <span v-else>-</span>
        </template>
        <template v-else-if="column.key === 'fileSize'">
          {{ formatFileSize(record.fileSize) }}
        </template>
        <template v-else-if="column.key === 'actions'">
          <Popconfirm
            v-if="canDelete"
            title="确认删除该附件吗？"
            @confirm="handleDelete(record)"
          >
            <Button type="link" danger size="small">删除</Button>
          </Popconfirm>
          <span v-else>-</span>
        </template>
      </template>
    </Table>
  </div>
</template>

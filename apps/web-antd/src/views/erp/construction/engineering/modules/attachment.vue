<script lang="ts" setup>
import type { TableColumnsType } from 'ant-design-vue';
import type { UploadRequestOption } from 'ant-design-vue/es/vc-upload/interface';

import type { ErpConstructionEngineeringApi } from '#/api/erp/construction/engineering';

import { onMounted, ref, watch } from 'vue';

import { useAccess } from '@vben/access';

import { Button, message, Popconfirm, Table, Upload } from 'ant-design-vue';

import {
  createEngChangeOrderAttachment,
  createEngReworkAttachment,
  deleteEngChangeOrderAttachment,
  deleteEngReworkAttachment,
  getEngChangeOrderAttachmentList,
  getEngReworkAttachmentList,
} from '#/api/erp/construction/engineering';
import { uploadFile } from '#/api/infra/file';

const props = withDefaults(
  defineProps<{
    bizId?: number;
    bizType: 'CHANGE_ORDER' | 'REWORK';
    permissionPrefix?: string;
    readonly?: boolean;
  }>(),
  {
    bizId: undefined,
    permissionPrefix: '',
    readonly: false,
  },
);
const emit = defineEmits(['success']);

const loading = ref(false);
const uploading = ref(false);
const attachments = ref<ErpConstructionEngineeringApi.EngAttachment[]>([]);
const { hasAccessByCodes } = useAccess();

const columns: TableColumnsType<ErpConstructionEngineeringApi.EngAttachment> = [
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

/** 是否可上传附件：后端附件新增接口要求 create 权限 */
function canUpload() {
  return (
    !props.readonly &&
    Boolean(props.permissionPrefix) &&
    hasAccessByCodes([`${props.permissionPrefix}:create`])
  );
}

/** 是否可删除附件：后端附件删除接口要求 update 权限 */
function canDelete() {
  return (
    !props.readonly &&
    Boolean(props.permissionPrefix) &&
    hasAccessByCodes([`${props.permissionPrefix}:update`])
  );
}

/** 加载附件列表 */
async function loadAttachments() {
  if (!props.bizId) {
    attachments.value = [];
    return;
  }
  loading.value = true;
  try {
    attachments.value =
      props.bizType === 'CHANGE_ORDER'
        ? await getEngChangeOrderAttachmentList(props.bizId)
        : await getEngReworkAttachmentList(props.bizId);
  } finally {
    loading.value = false;
  }
}

/** 上传附件 */
async function customRequest(options: UploadRequestOption) {
  if (!props.bizId) {
    return;
  }
  const file = options.file as File;
  uploading.value = true;
  try {
    const res: any = await uploadFile({ file });
    const fileUrl = typeof res === 'string' ? res : res?.url || res?.data;
    if (!fileUrl) {
      throw new Error('上传失败：未返回文件地址');
    }
    const fileObj = res && typeof res === 'object' ? res : undefined;
    const data: ErpConstructionEngineeringApi.EngAttachmentSaveReq = {
      bizId: props.bizId,
      fileId: fileObj?.id,
      fileUrl,
      fileName: fileObj?.name || file.name,
      fileSize:
        (Number(fileObj?.size) > 0 ? Number(fileObj.size) : undefined) ??
        file.size,
    };
    await (props.bizType === 'CHANGE_ORDER'
      ? createEngChangeOrderAttachment(data)
      : createEngReworkAttachment(data));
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
  const row = record as ErpConstructionEngineeringApi.EngAttachment;
  if (!row.id) {
    return;
  }
  await (props.bizType === 'CHANGE_ORDER'
    ? deleteEngChangeOrderAttachment(row.id)
    : deleteEngReworkAttachment(row.id));
  message.success('附件删除成功');
  await loadAttachments();
  emit('success');
}

watch(
  () => [props.bizId, props.bizType],
  () => loadAttachments(),
);
onMounted(loadAttachments);
</script>

<template>
  <div>
    <div v-if="canUpload()" class="mb-2 flex justify-end">
      <Upload
        :custom-request="customRequest"
        :disabled="uploading || !bizId"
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
            v-if="canDelete()"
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

# 前端平台侦察：Vben5 / web-antd 接入、开发、构建事实

> 路径约定：下文路径均相对 `/home/marcus/project/my-workbench`。所有结论均来自源码，行号为当前工作区实际行号。

---

## 1. 版本与引擎

| 事实 | 证据 |
| --- | --- |
| `.node-version` 固定为 `24.16.0` | `frontend/.node-version:1` |
| engines: node `^22.18.0 \|\| ^24.12.0`，pnpm `>=11.0.0` | `frontend/package.json:110-113` |
| `packageManager`: `pnpm@11.16.0` | `frontend/package.json:114` |
| 仓库根版本 `5.7.0` | `frontend/package.json:3` |
| `yudao-version`: `2026.10.0-snapshot` | `frontend/package.json:5` |
| web-antd 应用版本 `5.8.0`（与根 5.7.0 不一致） | `frontend/apps/web-antd/package.json:3` |
| 只允许 pnpm：`preinstall: npx only-allow pnpm` | `frontend/package.json:57` |
| workspace 覆盖 `apps/*`、`packages/*`、`packages/effects/*` 等 | `frontend/pnpm-workspace.yaml:1-14` |

`apps/web-antd` 脚本逐字（`frontend/apps/web-antd/package.json:18-24`）：

```json
"build": "pnpm vite build --mode production",
"build:analyze": "pnpm vite build --mode analyze",
"dev": "pnpm vite --mode development",
"preview": "vite preview",
"typecheck": "cross-env NODE_OPTIONS=--max-old-space-size=8192 vue-tsc --noEmit --skipLibCheck"
```

注意：`apps/web-antd/package.json` **没有** `check:type` 脚本，实际脚本名是 `typecheck`。根目录 `check:type` 是 `turbo run typecheck`（`frontend/package.json:44`），根 `check` 串联 circular/dep/type/cspell（`frontend/package.json:40`）。

---

## 2. 环境与代理

| 项 | 值 | 证据 |
| --- | --- | --- |
| dev 端口 | `5666` | `frontend/apps/web-antd/.env.development:2` |
| dev `VITE_GLOB_API_URL` | `/admin-api` | `frontend/apps/web-antd/.env.development:9` |
| dev `VITE_BASE_URL` | `http://127.0.0.1:48080` | `frontend/apps/web-antd/.env.development:7` |
| prod `VITE_GLOB_API_URL` | `http://127.0.0.1:48080/admin-api` | `frontend/apps/web-antd/.env.production:6` |
| prod router history | `hash` | `frontend/apps/web-antd/.env.production:17` |
| 应用标题 / 命名空间 | 芋道管理系统 / `yudao-vben-antd` | `frontend/apps/web-antd/.env:2,5` |
| 租户开关 / 验证码开关 | `true` / `false`（dev） | `frontend/apps/web-antd/.env:14,17` |
| API 加解密 | 开启，AES，头 `X-Api-Encrypt` | `frontend/apps/web-antd/.env:29-33` |
| 后端默认端口 | `48080` | `backend/yudao-server/src/main/resources/application-dev.yaml:1-2`、`backend/yudao-server/src/main/resources/application-local.yaml:1-2` |

Vite 代理（`frontend/apps/web-antd/vite.config.ts:11-22`）：

- `server.allowedHosts: true`（`:12`）
- `/admin-api` → `http://localhost:48080/admin-api`（`:18`）
- `changeOrigin: true`（`:15`）
- `rewrite: path.replace(/^\/admin-api/, '')`（`:16`）
- `ws: true`（`:19`）
- `resolve.dedupe: ['vue-router']`（`:9`）

请求层 baseURL 的实际来源：`useAppConfig()` 只读取 `VITE_GLOB_API_URL`（`frontend/packages/effects/hooks/src/use-app-config.ts:24-26`）。开发环境直接用 import.meta.env（`:14-16`）；生产环境读取构建产物 `_app-config-*.js` 注入的 `window._VBEN_ADMIN_PRO_APP_CONF_`（`frontend/internal/vite-config/src/plugins/extra-app-config.ts:39-43,79-91`）。`VITE_BASE_URL` 不参与 `useAppConfig`。

---

## 3. 菜单到路由

### 3.1 入口与 glob

- 应用覆盖为**后端路由模式**：`accessMode: 'backend'`（`frontend/apps/web-antd/src/preferences.ts:20-23`；框架默认是 `frontend`，见 `frontend/packages/@core/preferences/src/config.ts:5`）。
- `generateAccess()` 调用 `generateAccessible(preferences.app.accessMode, ...)`（`frontend/apps/web-antd/src/router/access.ts:25`）。
- `pageMap`：`import.meta.glob('../views/**/*.vue')`（`frontend/apps/web-antd/src/router/access.ts:17`）。键形如 `../views/erp/product/category/index.vue`。
- `layoutMap`：`{ BasicLayout, IFrameView }`（`frontend/apps/web-antd/src/router/access.ts:20-23`）。
- 菜单来源：`accessStore.accessMenus`，在守卫里由 `authStore.fetchUserInfo()` 预加载（`frontend/apps/web-antd/src/router/guard.ts:104-117`；写入见 `frontend/apps/web-antd/src/store/auth.ts:154-163`；接口 `/system/auth/get-permission-info`，`frontend/apps/web-antd/src/api/core/auth.ts:115-123`）。
- 转换：`convertServerMenuToRouteRecordStringComponent(accessMenus)`（`frontend/apps/web-antd/src/router/access.ts:27-32`）。
- 静态路由模块：`import.meta.glob('./modules/**/*.ts', { eager: true })`（`frontend/apps/web-antd/src/router/routes/index.ts:7-9`），与后端路由合并，静态路由整体作为 `options.routes` 传入（`frontend/apps/web-antd/src/router/guard.ts:120-126`；合并见 `frontend/packages/utils/src/helpers/generate-routes-backend.ts:55-56`）。

### 3.2 后端菜单字段 → 路由字段

`frontend/packages/utils/src/helpers/generate-menus.ts:103-208`：

| 路由字段 | 来源 / 规则 | 证据 |
| --- | --- | --- |
| `path` | 父路径 + 自身 path；无前导 `/` 时补 `/` | `:150-157` |
| `name` | `menu.componentName || menu.name`；重名时追加 `menu.id` 并 `console.error` | `:159-165` |
| `component` | 后端 `component` 原值；若含 `?`，拆出 query 后去掉 query 部分 | `:167-181` |
| `meta.title` | `menu.name` | `:190` |
| `meta.icon` | `menu.icon` | `:187` |
| `meta.keepAlive` | `menu.keepAlive` | `:188` |
| `meta.order` | `menu.sort` | `:189` |
| `meta.hideInMenu` | `!menu.visible` | `:186` |
| 外链 | `http(s)` path：有 `_iframe` → `component: 'IFrameView'` + `iframeSrc`；否则 `link` | `:110-138` |
| 顶级目录 | `children && parentId === 0` → `component = 'BasicLayout'` | `:139-141` |
| `Layout` 别名 | `component === 'Layout'` → `'BasicLayout'` | `:142-144` |
| 非顶级目录（有 children） | `component = ''`（父级只做分组） | `:146-148` |

额外处理：

- `generateAccessible` 注册路由时，若顶层路由有 children 且不是 `noBasicLayout`，会 `delete route.component`，避免多层 BasicLayout（`frontend/packages/effects/access/src/accessible.ts:38-44`）。
- 根路由本身就是 `BasicLayout`（`frontend/apps/web-antd/src/router/routes/core.ts:30-40`）；登录页使用 `AuthPageLayout`（`:41-49`）。
- 已有同名路由会原地替换而不是重复添加；处理了切换用户后一级目录不更新、`homePath` 404 的问题（`frontend/packages/effects/access/src/accessible.ts:45-56`）。
- 没有 redirect 且首个子路由非绝对路径时自动补 redirect；首个子路由是 `:id` 之类的动态段时不补（`frontend/packages/effects/access/src/accessible.ts:141-176`）。

### 3.3 component 字符串如何命中文件

`frontend/packages/utils/src/helpers/generate-routes-backend.ts`：

1. `pageMap` 的键统一 normalize：去掉 `./`/`../`，补 `/`，再去掉前缀 `/views`（`:38-45,97-108`）。
   - `../views/erp/product/category/index.vue` → `/erp/product/category/index.vue`。
2. `component` 先 normalize；没有 `.vue` 后缀则补 `.vue`（`:80-84`）。
   - 菜单 `erp/product/category/index` → `/erp/product/category/index.vue` → 命中 pageMap。
   - 菜单 `erp/home/index.vue`（SQL 中确实带 `.vue`）也能命中（`backend/sql/mysql/ruoyi-vue-pro.sql:3964`）。
3. 先查 `layoutMap[component]`，命中则用 layout（`BasicLayout`/`IFrameView`）（`:76-79`）。
4. 命中 pageMap 则赋值为页面组件；**未命中时 `console.error` 并回退 `/_core/fallback/not-found.vue`**（`:85-90`）。

因此 `component` 是**相对 `src/views` 的、无 `views/` 前缀的路径**（可带或不带 `.vue`）。`componentKeys` 由 `import.meta.glob('../../views/**/*.vue')` 生成，供菜单表单“组件名称”自动补全（`frontend/apps/web-antd/src/router/routes/index.ts:39-47`；`frontend/apps/web-antd/src/views/system/menu/data.ts:22,165-181`）。

### 3.4 目录 / 菜单 / 按钮

- 枚举：`SystemMenuTypeEnum = { DIR: 1, MENU: 2, BUTTON: 3 }`（`frontend/packages/constants/src/biz-system-enum.ts:18-22`）；后端同名枚举 `MenuTypeEnum`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/enums/permission/MenuTypeEnum.java:13-18`）。
- 目录（1）：可有 path/icon/children，通常 `component` 为空；前端菜单表单里 path 仅对 DIR/MENU 显示，且顶级必须以 `/` 开头、子级不能以 `/` 开头（`frontend/apps/web-antd/src/views/system/menu/data.ts:117-150`）。
- 菜单（2）：`component`、`componentName` 只对 MENU 显示（`frontend/apps/web-antd/src/views/system/menu/data.ts:151-181`）。
- 按钮（3）：
  - 只承载 `permission`；权限标识对 BUTTON/MENU 显示（`frontend/apps/web-antd/src/views/system/menu/data.ts:185-200`）。
  - 后端保存时把按钮的 `component`/`componentName`/`icon`/`path` 清空（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/service/permission/MenuServiceImpl.java:302-308`）。
  - 返回菜单树前会 `removeIf(type === BUTTON)`（`backend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/convert/auth/AuthConvert.java:53-54`），所以按钮**不会成为路由**。
  - 同一份菜单列表中，所有 `permission` 会被收进 `permissions` 数组（`AuthConvert.java:37`）；前端存入 `accessStore.accessCodes`（`frontend/apps/web-antd/src/store/auth.ts:162-163`；`frontend/packages/stores/src/modules/access.ts:13,86`）。

---

## 4. 页面范式（system/user 与 erp/product/category）

两个页面结构完全同构：`index.vue`（列表页）+ `data.ts`（schema/columns 工厂）+ `modules/form.vue`（弹窗表单）。

### 4.1 标准 imports

`erp/product/category/index.vue:1-21`：

```ts
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { ErpProductCategoryApi } from '#/api/erp/product/category';
import { ref } from 'vue';
import { DocAlert, Page, useVbenModal } from '@vben/common-ui';
import { downloadFileFromBlobPart } from '@vben/utils';
import { message } from 'ant-design-vue';
import { ACTION_ICON, TableAction, useVbenVxeGrid } from '#/adapter/vxe-table';
import { deleteProductCategory, exportProductCategory, getProductCategoryList } from '#/api/erp/product/category';
import { $t } from '#/locales';
import { useGridColumns, useQueryFormSchema } from './data';
import Form from './modules/form.vue';
```

`system/user/index.vue:1-30` 额外使用：

- `confirm`（来自 `@vben/common-ui`，`:8`）
- `DICT_TYPE`（`@vben/constants`，`:9`）
- `getDictLabel`（`@vben/hooks`，`:10`）
- `downloadFileFromBlobPart, isEmpty`（`@vben/utils`，`:11`）
- `Card, message`（`ant-design-vue`，`:13`）
- 自定义部门树组件 `DeptTreeSelect`（`:24`）

`data.ts` 标准 imports（`frontend/apps/web-antd/src/views/system/user/data.ts:1-15`）：

```ts
import type { VbenFormSchema } from '#/adapter/form';
import type { VxeTableGridOptions } from '#/adapter/vxe-table';
import type { SystemUserApi } from '#/api/system/user';
import { useAccess } from '@vben/access';
import { CommonStatusEnum, DICT_TYPE } from '@vben/constants';
import { getDictOptions } from '@vben/hooks';
import { $t } from '@vben/locales';
import { handleTree } from '@vben/utils';
import { z } from '#/adapter/form';
```

ERP 分类的 `data.ts` 同样使用 `CommonStatusEnum, DICT_TYPE`、`getDictOptions`、`handleTree`、`z`（`frontend/apps/web-antd/src/views/erp/product/category/data.ts:1-10`）。

`modules/form.vue` 标准 imports（`frontend/apps/web-antd/src/views/erp/product/category/modules/form.vue:1-18`）：`computed/ref`、`useVbenModal`、`message`、`useVbenForm`、API 的 create/get/update、`$t`、`useFormSchema`。

### 4.2 职责划分

| 文件 | 职责 | 证据 |
| --- | --- | --- |
| `index.vue` | 组合 Grid + Modal；声明工具栏/行操作；导出、删除、状态切换；`useVbenVxeGrid` 的 `proxyConfig.ajax.query` 接后端 | 分类：`.../category/index.vue:23-109,112-181`；用户：`.../system/user/index.vue:32-191,194-295` |
| `data.ts` | 纯 schema/columns 工厂：`useFormSchema()`（新增/修改）、`useQueryFormSchema()` 或 `useGridFormSchema()`（搜索）、`useGridColumns()`（列） | 分类：`.../category/data.ts:12-150`；用户：`.../system/user/data.ts:17-360` |
| `modules/form.vue` | 弹窗内表单：打开时 `getXxx(id)` 回填、提交时 validate + create/update、`emit('success')` | 分类：`.../category/modules/form.vue:20-84`；用户：`.../system/user/modules/form.vue:16-78` |

关键写法：

- 列表页用 `useVbenModal({ connectedComponent: Form, destroyOnClose: true })` 声明弹窗，`setData(row|null).open()` 打开（分类 `index.vue:23-26,47-59`；用户 `index.vue:32-50,74-86`）。
- Grid 统一 `height: 'auto'`、`rowConfig.keyField: 'id'`、`toolbarConfig: { refresh: true, search: true }`（分类 `index.vue:80-108`；用户 `index.vue:158-186`）。
- 分页接口的代理回调签名 `query: async ({ page }, formValues)`，并拼 `pageNo/pageSize`（`frontend/apps/web-antd/src/views/system/user/index.vue:166-176`）；固定全局代理响应字段为 `list/total`（`frontend/apps/web-antd/src/adapter/vxe-table.ts:67-75`）。
- 树表（分类）用 `treeConfig.transform: true` + `parentField/rowField`（分类 `index.vue:101-107`），列上 `treeNode: true`（`data.ts:120`）。
- 状态列用渲染器 `CellSwitch`，可带 `attrs.beforeChange`；权限不足时 disabled（用户 `data.ts:333-345`）。字典列用 `CellDict` + `props.type`（分类 `data.ts:130-137`）。
- 工具栏/行操作统一 `TableAction`：`actions` 平铺、`dropDownActions` 下拉；`auth` 直接写权限码；删除用 `popConfirm`（分类 `index.vue:124-177`；用户 `index.vue:219-290`）。
- `ACTION_ICON` 是 lucide 图标常量（`frontend/apps/web-antd/src/components/table-action/icons.ts:1-16`）。
- 导出：API 模块 `requestClient.download(...)` 返回 Blob，页面用 `downloadFileFromBlobPart({ fileName, source })` 触发下载（分类 API `frontend/apps/web-antd/src/api/erp/product/category/index.ts:57-62` + 页面 `index.vue:40-44`；用户 API `frontend/apps/web-antd/src/api/system/user/index.ts:77-80` + 页面 `index.vue:57-64`）。
- 删除：`message.loading({ duration: 0 })` + `try/finally hideLoading()`，成功后 `gridApi.query()` 刷新（分类 `index.vue:61-74`）。
- 弹窗提交范式：`showDefaultActions: false`；`onConfirm` 里 `await formApi.validate()`，无效直接 return；`modalApi.lock()`；成功后 `await modalApi.close(); emit('success'); message.success(...)`；`finally modalApi.unlock()`（分类 `modules/form.vue:28-62`；用户 `modules/form.vue:24-58`）。
- `onOpenChange(false)` 清空本地 `formData`；打开时读取 `modalApi.getData()`，有 id 才请求详情并 `formApi.setValues()`（分类 `form.vue:63-83`；用户 `form.vue:59-77`）。

---

## 5. 字典与权限

### 5.1 DICT_TYPE

- 统一导出：`const DICT_TYPE = { ...ERP_DICT, ...SYSTEM_DICT, ...COMMON_DICT, ... }`，`export { DICT_TYPE }`（`frontend/packages/constants/src/dict-enum.ts:434-456`）。
- ERP 现有项只有两条（`frontend/packages/constants/src/dict-enum.ts:129-133`）：

```ts
const ERP_DICT = {
  ERP_AUDIT_STATUS: 'erp_audit_status', // ERP 审批状态
  ERP_STOCK_RECORD_BIZ_TYPE: 'erp_stock_record_biz_type', // 库存明细的业务类型
} as const;
```

- 实际使用：审批状态 `DICT_TYPE.ERP_AUDIT_STATUS`（例：`frontend/apps/web-antd/src/views/erp/stock/check/data.ts:234,300`）；库存业务类型 `DICT_TYPE.ERP_STOCK_RECORD_BIZ_TYPE`（`frontend/apps/web-antd/src/views/erp/stock/record/data.ts:47,100`）。分类页的状态用的是 `DICT_TYPE.COMMON_STATUS`，不是 ERP 字典（`frontend/apps/web-antd/src/views/erp/product/category/data.ts:79,105,135`）。

### 5.2 字典读取

- `getDictLabel(dictType: string, value: any): string`，找不到返回 `''`（`frontend/packages/effects/hooks/src/use-dict.ts:228-230`）；比较时两侧都 `String()`，因此 `1` 与 `'1'` 都能匹配（`:195-204`）。
- `getDictOptions(dictType, valueType?: 'boolean'|'number'|'string')`，默认 `'string'`；返回 `{ label, value }[]`（`frontend/packages/effects/hooks/src/use-dict.ts:250-297`）。
- 字典加载：守卫中 `setupDictHandler(getSimpleDictDataList)`（`frontend/apps/web-antd/src/router/guard.ts:155-157`）；`preloadDicts()` 与用户/菜单加载并行，无缓存时放行路由前等待（`guard.ts:98-99,128-129`；实现 `frontend/packages/effects/hooks/src/use-dict.ts:106-134`）；数据源 `/system/dict-data/simple-list`（`frontend/apps/web-antd/src/api/system/dict/data/index.ts:21-26`）。

### 5.3 v-access 指令 / AccessControl

- 注册：`registerAccessDirective(app)`（`frontend/apps/web-antd/src/bootstrap.ts:51-52`）。
- 指令实现：`v-access:code="codeOrCodes"` 用 `hasAccessByCodes`；`v-access:role` 仅在 `accessMode === 'frontend'` 时用 `hasAccessByRoles`，否则仍走 codes（`frontend/packages/effects/access/src/directive.ts:4-5,20-23`）。无权限时直接 `el.remove()`，只在 `mounted` 执行（`:25-38`）。
- 当前应用是 backend 模式，因此 `v-access:role` 不具备角色判断效果；应使用 `v-access:code`。
- 业务示例：`v-access:code="['pms:kb:library:update']"`（`frontend/apps/web-antd/src/views/pms/kb/document/knowledge-library-sidebar.vue:99`）。
- 组件方式：`<AccessControl :codes="[...]" type="code">`；默认 `type='role'`（`frontend/packages/effects/access/src/access-control.vue:13-41,44-47`；导出见 `frontend/packages/effects/access/src/index.ts:1`）。
- JS 判断：`useAccess().hasAccessByCodes(codes)`（`frontend/packages/effects/access/src/use-access.ts:29-34`）；列/按钮里也这样用（`frontend/apps/web-antd/src/views/system/user/data.ts:304,341`）。
- `TableAction` 的 `auth: string[]` 内部即 `hasAccessByCodes`，空数组视为有权限（`frontend/apps/web-antd/src/components/table-action/table-action.vue:44-58`）。

---

## 6. 请求层

核心文件：`frontend/apps/web-antd/src/api/request.ts`。

| 项 | 事实 | 证据 |
| --- | --- | --- |
| baseURL | `const { apiURL } = useAppConfig(import.meta.env, import.meta.env.PROD)`，即 `VITE_GLOB_API_URL` | `request.ts:23`；`frontend/packages/effects/hooks/src/use-app-config.ts:24-26` |
| 主客户端 | `requestClient = createRequestClient(apiURL, { responseReturn: 'data' })`，业务代码直接拿 `data` | `request.ts:235-237` |
| 基础客户端 | `baseRequestClient = new RequestClient({ baseURL: apiURL })`，供登录/刷新/登出不走统一拦截 | `request.ts:239-253` |
| 请求头 | `Authorization: Bearer <token>`、`Accept-Language`、`tenant-id`、`visit-tenant-id`；`isToken:false`/`isVisitTenant:false` 用于匿名请求 | `request.ts:74-114` |
| API 加密 | `isEncrypt` 头存在时 AES 加密 body 并加 `X-Api-Encrypt: true`；响应按同头解密 | `request.ts:98-136` |
| 业务成功码 | `defaultResponseInterceptor({ codeField:'code', dataField:'data', successCode:0 })` | `request.ts:182-189` |
| Blob 业务错误 | `download` 得到 Blob 后若 content-type 为 JSON 且 `code !== 0`，解析并抛出 axios 风格错误，让 401 刷新逻辑接管 | `request.ts:139-180` |
| 401 / token | `authenticateResponseInterceptor` + `doRefreshToken()`；刷新成功更新 accessToken，失败清空并登出/弹登录过期 | `request.ts:33-68,191-207` |
| 通用错误提示 | `errorMessageResponseInterceptor`：`error/message/msg` 优先；`code===401` 不重复提示；`code===901` 追加本地环境文档提示；否则 `message.error` | `request.ts:209-230` |
| 下载 | `requestClient.download(url, { params })` 默认 `responseType:'blob'`、`responseReturn:'body'`，返回 Blob | `frontend/packages/effects/request/src/request-client/modules/downloader.ts:25-34` |
| 保存 Blob | `downloadFileFromBlobPart({ fileName, source })` 创建对象 URL 并触发下载 | `frontend/packages/@core/base/shared/src/utils/download.ts:123-136` |

API 模块范式（`frontend/apps/web-antd/src/api/erp/product/category/index.ts`）：

- `export namespace ErpProductCategoryApi { export interface ProductCategory {...} }`（`:3-14`）
- `requestClient.get/post/put/delete`，URL 为后端 REST 路径（`:16-55`）
- 导出：`requestClient.download('/erp/product-category/export-excel', { params })`（`:57-62`）

分页约定：`PageParam` / `PageResult<T>` 来自 `@vben/request`（`frontend/apps/web-antd/src/api/system/user/index.ts:1,37-43`），后端 page 返回 `list/total`，与 vxe 全局代理响应字段一致（`frontend/apps/web-antd/src/adapter/vxe-table.ts:67-75`）。

---

## 7. ERP 页面清单与菜单 component 对应关系

菜单种子数据在 `backend/sql/mysql/ruoyi-vue-pro.sql`。ERP 根目录为 `597 /erp`（`:3825`），二级目录：产品 `598`（`:3826`）、库存 `617`（`:3845`）、采购 `636`（`:3864`）、销售 `651`（`:3879`）、财务 `679`（`:3907`）。

| 菜单 id | 名称 | 菜单 path | component（DB） | 组件名称 | 对应视图 | SQL 行 |
| --- | --- | --- | --- | --- | --- | --- |
| 599 | 产品信息 | `product` | `erp/product/product/index` | ErpProduct | `frontend/apps/web-antd/src/views/erp/product/product/index.vue` | `:3827` |
| 605 | 产品分类 | `product-category` | `erp/product/category/index` | ErpProductCategory | `.../views/erp/product/category/index.vue` | `:3833` |
| 611 | 产品单位 | `unit` | `erp/product/unit/index` | ErpProductUnit | `.../views/erp/product/unit/index.vue` | `:3839` |
| 618 | 仓库信息 | `warehouse` | `erp/stock/warehouse/index` | ErpWarehouse | `.../views/erp/stock/warehouse/index.vue` | `:3846` |
| 624 | 产品库存 | `stock` | `erp/stock/stock/index` | ErpStock | `.../views/erp/stock/stock/index.vue` | `:3852` |
| 627 | 出入库明细 | `record` | `erp/stock/record/index` | ErpStockRecord | `.../views/erp/stock/record/index.vue` | `:3855` |
| 630 | 其它入库 | `in` | `erp/stock/in/index` | ErpStockIn | `.../views/erp/stock/in/index.vue` | `:3858` |
| 637 | 供应商信息 | `supplier` | `erp/purchase/supplier/index` | ErpSupplier | `.../views/erp/purchase/supplier/index.vue` | `:3865` |
| 644 | 其它出库 | `out` | `erp/stock/out/index` | ErpStockOut | `.../views/erp/stock/out/index.vue` | `:3872` |
| 652 | 客户信息 | `customer` | `erp/sale/customer/index` | ErpCustomer | `.../views/erp/sale/customer/index.vue` | `:3880` |
| 658 | 库存调拨 | `move` | `erp/stock/move/index` | ErpStockMove | `.../views/erp/stock/move/index.vue` | `:3886` |
| 665 | 库存盘点 | `check` | `erp/stock/check/index` | ErpStockCheck | `.../views/erp/stock/check/index.vue` | `:3893` |
| 672 | 销售订单 | `order` | `erp/sale/order/index` | ErpSaleOrder | `.../views/erp/sale/order/index.vue` | `:3900` |
| 680 | 结算账户 | `account` | `erp/finance/account/index` | ErpAccount | `.../views/erp/finance/account/index.vue` | `:3908` |
| 686 | 销售出库 | `out` | `erp/sale/out/index` | ErpSaleOut | `.../views/erp/sale/out/index.vue` | `:3914` |
| 693 | 销售退货 | `return` | `erp/sale/return/index` | ErpSaleReturn | `.../views/erp/sale/return/index.vue` | `:3921` |
| 700 | 采购订单 | `order` | `erp/purchase/order/index` | ErpPurchaseOrder | `.../views/erp/purchase/order/index.vue` | `:3928` |
| 707 | 采购入库 | `in` | `erp/purchase/in/index` | ErpPurchaseIn | `.../views/erp/purchase/in/index.vue` | `:3935` |
| 714 | 采购退货 | `return` | `erp/purchase/return/index` | ErpPurchaseReturn | `.../views/erp/purchase/return/index.vue` | `:3942` |
| 721 | 付款单 | `payment` | `erp/finance/payment/index` | ErpFinancePayment | `.../views/erp/finance/payment/index.vue` | `:3949` |
| 728 | 收款单 | `receipt` | `erp/finance/receipt/index` | ErpFinanceReceipt | `.../views/erp/finance/receipt/index.vue` | `:3956` |
| 736 | ERP 首页 | `home` | `erp/home/index.vue`（带 `.vue`） | ErpHome | `.../views/erp/home/index.vue` | `:3964` |

事实补充：

- 以上 22 个页面条目与 `frontend/apps/web-antd/src/views/erp/**/index.vue` 的 22 个文件一一对应；`erp/home` 是唯一不带 `index.vue` 之外差异的特例（SQL 中 component 直接写了 `.vue`）。
- ERP 菜单的 `keep_alive` 均为 `b'1'`、`visible` 均为 `b'1'`（例如 `:3827`、`:3964`）。
- 统计相关只有 API，没有独立菜单/视图：`frontend/apps/web-antd/src/api/erp/statistics/purchase/index.ts`、`.../sale/index.ts`，由 ERP 首页消费（`frontend/apps/web-antd/src/views/erp/home/index.vue:2-3,11-12,24-34`）。
- 按钮权限示例：分类的 query/create/update/delete/export 是 `erp:product-category:*`（`backend/sql/mysql/ruoyi-vue-pro.sql:3834-3838`），页面 `auth` 数组直接使用这些码（`frontend/apps/web-antd/src/views/erp/product/category/index.vue:130,137,155,162,170`）。

### web-antd 与 web-ele 的差异（只列事实）

| 维度 | web-antd | web-ele |
| --- | --- | --- |
| UI 依赖 | `ant-design-vue`、`@form-create/ant-design-vue`、`@form-create/antd-designer`（`frontend/apps/web-antd/package.json:29-30,49`） | `element-plus`、`@form-create/element-ui`、`@form-create/designer`、dev `unplugin-element-plus`（`frontend/apps/web-ele/package.json:29-30,58,77`） |
| dev 端口 | `5666`（`frontend/apps/web-antd/.env.development:2`） | `5777`（`frontend/apps/web-ele/.env.development:2`） |
| namespace | `yudao-vben-antd`（`frontend/apps/web-antd/.env:5`） | `yudao-vben-ele`（`frontend/apps/web-ele/.env:5`） |
| Vite 插件 | `dedupe: ['vue-router']` + `server.allowedHosts: true`（`frontend/apps/web-antd/vite.config.ts:7-13`） | `viteCssLayerPlugin({ layerName: 'el', packageName: 'element-plus' })` + `ElementPlus({ format:'esm' })`，无 `allowedHosts`（`frontend/apps/web-ele/vite.config.ts:9-13,14-24`） |
| preferences 扩展 | 额外 `definePreferencesExtension`：表单全屏、租户模式、默认表格分页、报表标题（`frontend/apps/web-antd/src/preferences.ts:6-11,38-85`） | 只覆盖 app/footer/copyright（`frontend/apps/web-ele/src/preferences.ts:1-26`） |
| vxe 渲染器 | `CellImage/CellImages/CellLink/CellTag/CellSwitch` 用 ant-design-vue 的 `Image/ImagePreviewGroup/Button/Tag/Switch`（`frontend/apps/web-antd/src/adapter/vxe-table.ts:28-35,89-202`） | 同位置改用 `element-plus` 的 `ElImage/ElPopconfirm/ElSwitch/ElTag`（`frontend/apps/web-ele/src/adapter/vxe-table.ts:28,82-99,102-129,131-141,143-185,189-222,226`） |
| 表单适配 | `baseModelPropName: 'value'` + 显式 map（ApiSelect/ApiTreeSelect 用 `modelValue`，Checkbox/Radio/Switch 用 `checked`，Upload 用 `fileList`）（`frontend/apps/web-antd/src/adapter/form.ts:13-30`） | 只显式设置 `Upload: 'fileList'`、`CheckboxGroup: 'model-value'`（`frontend/apps/web-ele/src/adapter/form.ts:13-20`） |
| 路由模式 | `accessMode: 'backend'`（`frontend/apps/web-antd/src/preferences.ts:22`） | `accessMode: 'backend'`（`frontend/apps/web-ele/src/preferences.ts:12`） |
| ERP 视图 | `views/erp/**/index.vue` 22 个 | 同样 22 个，路径一致 |

---

## 8. 已知坑（均带源码依据）

### 8.1 i18n key

- 页面里 `$t` 来自 `#/locales`，最终绑定 `@vben/locales` 的全局 `i18n.t`（`frontend/apps/web-antd/src/locales/index.ts:9-13,102`；`frontend/packages/locales/src/index.ts:9`）。
- 常用 key 已有定义：`ui.actionTitle.create/edit/delete/export/import`（`frontend/packages/locales/src/langs/zh-CN/ui.json:15-26`）、`ui.actionMessage.*`（`:27-44`）、`common.edit/delete/enabled/disabled`（`frontend/packages/locales/src/langs/zh-CN/common.json:15-18`）。
- 应用自有语言包只从 `./langs/**/*.json` 匹配（`frontend/apps/web-antd/src/locales/index.ts:22-27`），当前只有 `page.json`、`utils.json`（`frontend/apps/web-antd/src/locales/langs/zh-CN/`）。新增 key 若写在别处不会被加载。
- 缺失 key 时 vue-i18n 返回 key 本身；开发环境 `missingWarn: !import.meta.env.PROD`（`frontend/apps/web-antd/src/locales/index.ts:93-99`），控制台会告警，页面/标题显示原始 key。
- 后端菜单 `name` 直接作为 `meta.title`（`frontend/packages/utils/src/helpers/generate-menus.ts:190`），动态标题却执行 `$t(routeTitle)`（`frontend/apps/web-antd/src/bootstrap.ts:73-79`）；菜单表单渲染也执行 `$t(label)`（`frontend/apps/web-antd/src/views/system/menu/data.ts:73`）。因此菜单名是中文时依赖“未命中返回原字符串”的兜底，不能把它当 i18n key 使用。
- `CellOperation` 对未注册的操作文案用 `$te` 判断后回退原字符串（`frontend/apps/web-antd/src/adapter/vxe-table.ts:242`）。

### 8.2 keep-alive

- 后端菜单的 `keep_alive` 写入 `meta.keepAlive`（`frontend/packages/utils/src/helpers/generate-menus.ts:188`）。只有 `meta.keepAlive` 为真，`updateCacheTabs` 才会把 tab 名加入缓存集合（`frontend/packages/stores/src/modules/tabbar.ts:571-590`，具体 `keepAlive` 判断在 `:576-580`）。
- `KeepAlive` 的 `include` 就是这份缓存集合（`frontend/packages/effects/layouts/src/basic/content/content.vue:49-53,68-72`）。所以菜单没勾“缓存”时，页面切换必然重建。
- 路由名来自 `menu.componentName || menu.name`（`generate-menus.ts:159-165`）；KeepAlive 按组件 `name` 匹配，`transformComponent` 会尝试把组件名改成路由名（`frontend/packages/effects/layouts/src/hooks/index.ts:16-50`）。页面若自写 `defineOptions({ name })`，应与菜单 `component_name` 保持一致；ERP 的库存/财务页就是这样做的（例：`frontend/apps/web-antd/src/views/erp/stock/stock/index.vue:15`、`.../erp/finance/receipt/index.vue:25`）。
- `generateAccessible` 对 `meta.keepAlive` 的懒加载组件额外包一层同名 `defineComponent`，以支持按路由名缓存（`frontend/packages/effects/access/src/accessible.ts:118-139`）。
- 后端菜单转换**不复制 `domCached`**，只复制 `hideInMenu/icon/keepAlive/order/title/query`（`generate-menus.ts:183-195`）。因此 `<RouteCachedPage v-if="route.meta.domCached">` 这条 DOM 缓存分支（`content.vue:37-42`）对后端菜单不会触发；实际生效的是上面 KeepAlive 路径。

### 8.3 表格高度

- 全局样式强制 `.vxe-grid { height: auto !important; }`（`frontend/packages/effects/plugins/src/vxe-table/style.css:61-63`），全局 grid 还有 `minHeight: 180`（`frontend/apps/web-antd/src/adapter/vxe-table.ts:51`）。因此不要指望在 `gridOptions.height` 写固定像素值来固定表体高度。
- 页面的通用组合是：`<Page auto-content-height>` + `gridOptions.height: 'auto'`（分类 `index.vue:82,113`；用户 `index.vue:164,195`）。`Page` 的 auto 模式会加 `overflow-hidden`、内容区 `min-h-0 flex-1 overflow-y-auto`，并设置 `contain: size`（`frontend/packages/effects/common-ui/src/components/page/page.vue:20-35,42-49,98-108`）。
- 若页面没有 `Page auto-content-height`（或外层容器没有确定高度），`height: auto` 的 grid 可能随内容撑开/滚动异常。ERP 中唯一没有该属性的页面是 `erp/home`，它没有表格（`frontend/apps/web-antd/src/views/erp/home/index.vue:38`）。
- 搜索表单是异步组件，首屏后会继续变高；grid 只在表单容器尺寸变化时 `recalculate(true)`（`frontend/packages/effects/plugins/src/vxe-table/use-vxe-grid.vue:70-85`），不会因为 tab 激活、父容器动画等自动重算。切换/刷新后高度不对时，需要触发 `gridApi.grid.recalculate(true)` 或重新查询。
- 同一页面多个表格时，`gridOptions.formConfig.enabled` 会被忽略并告警，必须使用 `formOptions`（`frontend/packages/effects/plugins/src/vxe-table/use-vxe-grid.vue:392-397`）。

### 8.4 弹窗表单校验

- Modal 默认底栏“确认”只是调用 `modalApi.onConfirm()`（`frontend/packages/@core/ui-kit/popup-ui/src/modal/modal.vue:386`），API 层只是转调回调（`frontend/packages/@core/ui-kit/popup-ui/src/modal/modal-api.ts:145-147`），**不会自动执行表单校验**。
- 页面表单统一 `showDefaultActions: false`，去掉表单自身的提交/重置按钮（分类 `modules/form.vue:38`；用户 `modules/form.vue:34`），校验必须在 `onConfirm` 里手动做：`const { valid } = await formApi.validate(); if (!valid) return;`（分类 `modules/form.vue:42-47`；`validate()` 实现见 `frontend/packages/@core/ui-kit/form-ui/src/form-api.ts:647-660`）。
- 提交中调用 `modalApi.lock()`，会禁用取消、盖 spinner、阻止手动关闭并让确认按钮 loading（`modal-api.ts:113-120`；按钮 `confirmLoading || submitting` 见 `modal.vue:385`）；必须在 `finally` 中 `unlock()`。
- `setValues(null)` 是 no-op（`form-api.ts:537-544`），且非 `filterFields:false` 时是逐字段 merge，不会清空未传字段（`:557-563`）。因此“编辑后再新增”如果组件未销毁，会残留旧值。现有页面依赖 `useVbenModal({ destroyOnClose: true })` 销毁重建（分类 `index.vue:23-26`、用户 `index.vue:32-50`）；改成 `destroyOnClose:false` 时必须在 `onOpenChange(false)` 手动 `formApi.reset()`。
- `onOpenChange` 只在 `isOpen` 真正变化时触发（`modal-api.ts:71-78`）；重复 `open()` 不会重新回填。

### 8.5 路由缓存 / 刷新

- 刷新标签页通过 `excludeCachedTabs` + `renderRouteView=false` 强制卸载再挂载（`frontend/packages/stores/src/modules/tabbar.ts:418-441`）；`KeepAlive` 的 `exclude` 也接这份集合（`content.vue:51,70`）。
- `resetRoutes` 已导出（`frontend/apps/web-antd/src/router/index.ts:38,45`），但应用内没有调用点；切换用户/菜单刷新目前依赖 `accessStore.isAccessChecked` 与 `generateAccessible` 的同名替换逻辑（`frontend/packages/effects/access/src/accessible.ts:45-56`）。
- `getCachedRoutes`/`RouteCachedView` 只处理 `meta.domCached` 的页面（`frontend/packages/effects/layouts/src/route-cached/route-cached-view.vue:24-60`；`cached-tab-keys.ts:9-13`），而后端菜单不会产生 `domCached`（见 8.2），所以调整后端菜单 `keep_alive` 才是控制页面缓存的有效手段。
- preferences 变更依赖本地缓存，源码明确提示“更改配置后请清空缓存，否则可能不生效”（`frontend/apps/web-antd/src/preferences.ts:16`）。

### 8.6 菜单/组件字符串相关

- `component` 未命中 pageMap 不会静默失败，而是显示 404 fallback 并打印 `route component is invalid`（`frontend/packages/utils/src/helpers/generate-routes-backend.ts:85-90`）。改菜单组件地址后必须确认文件真实存在于 `src/views` 下。
- 组件地址支持带 query（会被拆到 `meta.query`，`generate-menus.ts:167-181`），但页面路径本身不应包含 query。
- 目录节点有 children 时 `component` 会被清空（`generate-menus.ts:146-148`），顶级目录变 `BasicLayout`（`:139-141`）；不要给“有子菜单的目录”再填一个页面组件，否则会被覆盖/删除。

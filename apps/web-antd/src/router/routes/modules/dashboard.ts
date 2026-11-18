import type { RouteRecordRaw } from 'vue-router';

import { $t } from '#/locales';

/**
 * Vben 演示 dashboard 已删除（多模块残留清理，2026-11-18）。
 * 保留旧路径重定向，避免浏览器缓存的 preferences.defaultHomePath
 * 或旧标签页仍指向 /dashboard/*；真正的首页是 /workbench。
 */
const routes: RouteRecordRaw[] = [
  {
    meta: {
      hideInMenu: true,
      title: $t('page.dashboard.title'),
    },
    name: 'Dashboard',
    path: '/dashboard',
    redirect: '/workbench',
    children: [
      {
        name: 'Workspace',
        path: 'workspace',
        redirect: '/workbench',
        meta: {
          hideInMenu: true,
          title: $t('page.dashboard.workspace'),
        },
      },
      {
        name: 'Analytics',
        path: 'analytics',
        redirect: '/workbench',
        meta: {
          hideInMenu: true,
          title: $t('page.dashboard.analytics'),
        },
      },
    ],
  },
  {
    name: 'Profile',
    path: '/profile',
    component: () => import('#/views/_core/profile/index.vue'),
    meta: {
      icon: 'ant-design:profile-outlined',
      title: $t('ui.widgets.profile'),
      hideInMenu: true,
      fullPathKey: false, // 社交绑定回调后会去掉地址中的 code 等参数，使用 path 作为标签页 key，保证更新原标签页，且不重建页面
    },
  },
];

export default routes;

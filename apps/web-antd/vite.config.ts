import process from 'node:process';

import { defineConfig } from '@vben/vite-config';

// 代理目标只保留协议+主机+端口；/admin-api 由请求路径原样带到后端。
const proxyTarget = (
  process.env.VITE_PROXY_TARGET ?? 'http://localhost:48080'
).replace(/\/admin-api\/?$/, '');

export default defineConfig(async () => {
  return {
    application: {},
    vite: {
      resolve: {
        // 锁文件中 vue-router 被解析为两份实例时，统一为一份，避免 useRouter() 拿不到路由
        dedupe: ['vue-router'],
      },
      server: {
        allowedHosts: true,
        proxy: {
          '/admin-api': {
            changeOrigin: true,
            // 默认指向本地 48080；可用 VITE_PROXY_TARGET 指向其他后端（如演示库 48082）
            target: proxyTarget,
            ws: true,
          },
        },
      },
    },
  };
});

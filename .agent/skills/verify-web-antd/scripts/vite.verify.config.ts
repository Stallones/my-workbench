import os from 'node:os';
import path from 'node:path';
import process from 'node:process';

import baseConfig from '../../../../frontend/apps/web-antd/vite.config';

export default async function verifyViteConfig(env: unknown) {
  const resolved =
    typeof baseConfig === 'function' ? await baseConfig(env as never) : baseConfig;

  return {
    ...resolved,
    cacheDir:
      process.env.VERIFY_VITE_CACHE_DIR ||
      path.join(os.tmpdir(), 'verify-web-antd', 'vite-cache'),
  };
}

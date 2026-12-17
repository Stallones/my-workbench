import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

import { describe, expect, it } from 'vitest';

const HARDCODED_ENDPOINT_PATTERN =
  /(https?:\/\/|wss?:\/\/|127\.0\.0\.1|\blocalhost\b)/i;

/**
 * Validates that a production Vite env file preserves same-origin runtime
 * derivation (UI-1) instead of hardcoding hosts, ports, or schemes.
 */
export function validateProdEnv(content: string): string[] {
  const violations: string[] = [];
  const entries = new Map<string, string>();

  for (const rawLine of content.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line || line.startsWith('#')) {
      continue;
    }
    const eqIndex = line.indexOf('=');
    if (eqIndex <= 0) {
      continue;
    }
    const key = line.slice(0, eqIndex).trim();
    const value = line.slice(eqIndex + 1).trim();
    entries.set(key, value);

    if (HARDCODED_ENDPOINT_PATTERN.test(value)) {
      violations.push(
        `${key}=${value} hardcodes a host/scheme/loopback address; keep production same-origin (UI-1).`,
      );
    }
  }

  const baseUrl = entries.get('VITE_BASE_URL') ?? '';
  if (baseUrl !== '') {
    violations.push(
      `VITE_BASE_URL must be empty in .env.production so runtime derives window.location.origin (got '${baseUrl}').`,
    );
  }

  const apiUrl = entries.get('VITE_GLOB_API_URL') ?? '';
  if (!apiUrl.startsWith('/') || apiUrl.includes('://')) {
    violations.push(
      `VITE_GLOB_API_URL must be a same-origin relative path starting with '/' (got '${apiUrl}').`,
    );
  }

  return violations;
}

describe('UI-1 production same-origin invariant', () => {
  it('keeps apps/web-antd/.env.production free of hardcoded hosts and ports', () => {
    const currentDir = path.dirname(fileURLToPath(import.meta.url));
    const envProdPath = path.resolve(currentDir, '../../.env.production');
    const content = fs.readFileSync(envProdPath, 'utf8');

    expect(validateProdEnv(content)).toEqual([]);
  });

  it('catches hardcoded scheme, host, or port in synthetic .env.production', () => {
    const badEnv = [
      'VITE_BASE_URL=http://127.0.0.1:48080',
      'VITE_GLOB_API_URL=http://prod:28080/admin-api',
    ].join('\n');

    const violations = validateProdEnv(badEnv);
    expect(violations.length).toBeGreaterThanOrEqual(4);
    expect(violations.join('\n')).toContain('VITE_BASE_URL');
    expect(violations.join('\n')).toContain('VITE_GLOB_API_URL');
    expect(violations.join('\n')).toContain('same-origin');
  });
});

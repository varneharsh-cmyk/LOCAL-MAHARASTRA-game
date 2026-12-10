import { copyFileSync, cpSync, existsSync, mkdirSync, readFileSync, statSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { defineConfig, loadEnv, type Plugin } from 'vite';

const __filename = fileURLToPath(import.meta.url);
const __dirname = dirname(__filename);

const CLOUDFLARE_MAX_ASSET_BYTES = 25 * 1024 * 1024;

function copyWebExportAssets(rootDir: string, outDir: string): Plugin {
  return {
    name: 'copy-web-export-assets',
    closeBundle() {
      mkdirSync(outDir, { recursive: true });

      const staticFiles = ['manifest.json', 'service-worker.js'];
      for (const file of staticFiles) {
        const src = resolve(rootDir, file);
        if (existsSync(src)) {
          copyFileSync(src, resolve(outDir, file));
        }
      }

      const iconsSrc = resolve(rootDir, 'icons');
      if (existsSync(iconsSrc)) {
        cpSync(iconsSrc, resolve(outDir, 'icons'), { recursive: true });
      }

      const distIndex = resolve(outDir, 'index.html');
      if (existsSync(distIndex)) {
        const html = readFileSync(distIndex, 'utf8').replace(
          /href="\.\/assets\/manifest-[^"]+\.json"/,
          'href="./manifest.json"',
        );
        writeFileSync(distIndex, html, 'utf8');
      }

      const apkSrc = resolve(rootDir, 'Local_Maharashtra.apk');
      if (existsSync(apkSrc)) {
        const size = statSync(apkSrc).size;
        if (size <= CLOUDFLARE_MAX_ASSET_BYTES) {
          copyFileSync(apkSrc, resolve(outDir, 'Local_Maharashtra.apk'));
        }
      }
    },
  };
}

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, __dirname, '');
  const webRoot = resolve(__dirname, 'web_export');
  const distDir = resolve(__dirname, 'dist');

  const safeGeminiKey = env.GEMINI_API_KEY ?? env.VITE_GEMINI_API_KEY ?? '';
  const safeFirebaseApiKey = env.FIREBASE_API_KEY ?? env.VITE_FIREBASE_API_KEY ?? '';

  return {
    root: webRoot,
    base: './',
    publicDir: resolve(__dirname, 'public'),
    plugins: [copyWebExportAssets(webRoot, distDir)],
    define: {
      'process.env.GEMINI_API_KEY': JSON.stringify(safeGeminiKey),
      'process.env.FIREBASE_API_KEY': JSON.stringify(safeFirebaseApiKey),
    },
    build: {
      outDir: distDir,
      emptyOutDir: true,
      rollupOptions: {
        input: {
          main: resolve(webRoot, 'index.html'),
          admin: resolve(webRoot, 'admin.html'),
        },
      },
    },
  };
});

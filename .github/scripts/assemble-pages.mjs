// @author 池老师
// 池老师出品：合并三个前端构建产物，生成 GitHub Pages 站点根目录与 SPA 回退页
import fs from 'node:fs'
import path from 'node:path'

// 前端工程根目录（脚本位于 .github/scripts 下，向上两级为仓库根，前端统一位于 frontend 下）
const rootDir = path.resolve(import.meta.dirname, '..', '..')
const frontDir = path.join(rootDir, 'frontend')
// 站点输出目录，供 actions/upload-pages-artifact 上传
const siteDir = path.join(rootDir, '_site')
// GitHub Pages 仓库站点路径前缀，例如 /invest
const repoName = (process.env.PAGES_REPO || 'invest').trim().replace(/^\/+|\/+$/g, '')
// 页面基路径前缀，例如 /invest/accounting-page/
const basePrefix = `/${repoName}/`

// 三个子应用的名称与页面标题，统一登记便于扩展
const apps = [
  { name: 'accounting-page', title: '账务页面' },
  { name: 'invest-admin-page', title: '投资管理后台' },
  { name: 'sms-page', title: '短信转发' }
]

// 若旧站点目录存在则先清空，保证每次发布产物干净
fs.rmSync(siteDir, { recursive: true, force: true })
// 创建站点根目录
fs.mkdirSync(siteDir, { recursive: true })

// 遍历所有子应用，复制各自 dist 目录并注入 SPA 路径恢复脚本
for (const app of apps) {
  // 构建产物源目录（前端工程位于 frontend 下）
  const distDir = path.join(frontDir, app.name, 'dist')
  // 目标目录，例如 _site/accounting-page
  const targetDir = path.join(siteDir, app.name)
  // 产物不存在时直接失败，避免发布空页面
  if (!fs.existsSync(distDir)) {
    throw new Error(`构建产物不存在：${distDir}`)
  }
  // 复制构建产物到站点子目录
  fs.cpSync(distDir, targetDir, { recursive: true })
  // 读取子应用入口 HTML
  const indexPath = path.join(targetDir, 'index.html')
  const html = fs.readFileSync(indexPath, 'utf8')
  // 注入脚本：当 404.html 通过 ?redirect= 跳回 index.html 时，恢复浏览器地址栏的 history 路由路径
  const restoreScript = `<!-- 池老师出品：SPA 路由恢复脚本 -->
<script>
(function () {
  // 读取 404 回退时携带的原始访问路径
  var params = new URLSearchParams(window.location.search);
  var redirect = params.get('redirect');
  // 仅当路径以当前应用基路径开头时恢复，避免非法跳转
  if (redirect && redirect.indexOf(${JSON.stringify(basePrefix + app.name + '/')}) === 0) {
    // 用 replaceState 恢复地址栏，不重新发起请求
    window.history.replaceState(null, '', redirect);
  }
})();
</script>`
  // 将恢复脚本插入到 head 标签之后，确保早于业务脚本执行
  const patched = html.replace(/<head[^>]*>/i, (match) => `${match}\n${restoreScript}`)
  // 写回注入后的入口 HTML
  fs.writeFileSync(indexPath, patched, 'utf8')
  // 同时生成子目录 404.html 以便本地静态服务器预览时也能回退
  fs.writeFileSync(path.join(targetDir, '404.html'), patched, 'utf8')
}

// 生成站点根导航页，列出所有子应用入口
const appLinks = apps.map((app) =>
  `    <li><a href="${basePrefix}${app.name}/">${app.title}（${app.name}）</a></li>`
).join('\n')
// 后端站点文档工作树（gh-pages 分支检出目录）存在时，导航页追加文档入口（由 Publish Backend Site 工作流发布）
const siteLink = fs.existsSync(path.join(rootDir, 'gh-pages-site'))
  ? `    <li><a href="${basePrefix}site/">后端站点文档（backend site）</a></li>\n`
  : ''
// 根首页 HTML 内容，包含「池老师出品」署名
const indexHtml = `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>invest 前端发布入口</title>
  <style>
    body { font-family: system-ui, -apple-system, sans-serif; max-width: 720px; margin: 48px auto; padding: 0 20px; color: #1f2937; }
    h1 { font-size: 24px; } li { margin: 12px 0; } a { color: #2563eb; text-decoration: none; }
    footer { margin-top: 40px; color: #6b7280; font-size: 13px; }
  </style>
</head>
<body>
  <h1>invest 前端发布入口</h1>
  <p>由 GitHub Actions 工作流自动构建并发布。</p>
  <ul>
${appLinks}
${siteLink}</ul>
  <footer>池老师出品</footer>
</body>
</html>
`
// 写入站点根 index.html
fs.writeFileSync(path.join(siteDir, 'index.html'), indexHtml, 'utf8')

// 生成根 404.html：GitHub Pages 找不到 history 路由文件时返回此页，按路径前缀回退到对应子应用
const fallbackHtml = `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8" />
  <title>正在跳转...</title>
  <!-- 池老师出品：GitHub Pages SPA 路由回退脚本 -->
  <script>
  (function () {
    // 当前访问路径（含查询参数），例如 /invest/accounting-page/login
    var original = window.location.pathname + window.location.search;
    // 遍历子应用基路径，匹配当前请求所属的子应用
    var bases = ${JSON.stringify(apps.map((app) => basePrefix + app.name + '/'))};
    for (var i = 0; i < bases.length; i++) {
      if (original.indexOf(bases[i]) === 0) {
        // 跳回子应用 index.html，并通过 redirect 参数携带原始路由
        window.location.replace(bases[i] + 'index.html?redirect=' + encodeURIComponent(original));
        return;
      }
    }
    // 未匹配任何子应用时回到站点导航首页
    window.location.replace(${JSON.stringify(basePrefix)});
  })();
  </script>
</head>
<body>正在跳转...</body>
</html>
`
// 写入根 404.html
fs.writeFileSync(path.join(siteDir, '404.html'), fallbackHtml, 'utf8')
// 写入 .nojekyll，禁止 Jekyll 处理下划线开头的静态资源
fs.writeFileSync(path.join(siteDir, '.nojekyll'), '', 'utf8')

// 输出组装完成摘要，便于在 Actions 日志中核对
console.log(`[池老师出品] Pages 站点已生成：${siteDir}`)
console.log(`[池老师出品] 站点路径前缀：${basePrefix}`)
for (const app of apps) {
  console.log(`[池老师出品] - ${basePrefix}${app.name}/`)
}

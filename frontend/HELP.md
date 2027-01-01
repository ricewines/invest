# invest-page 前端操作手册（Windows PowerShell）

## 1 配置 Node.js 环境变量（IDE内置Node）

```shell
edit D:\Users\CXH\data\secret\.env.secret.txt
```

```shell
Get-Content D:\Users\CXH\data\secret\.env.secret.txt | ForEach-Object {$l=$_.Trim();if($l -and !$l.StartsWith("#")){$i=$l.IndexOf('=');$k=$l.Substring(0,$i).Trim();$v=$l.Substring($i+1).Trim();[Environment]::SetEnvironmentVariable($k,$v,"Process")}} ; 
echo "QAZCXH_163_COM_MAIL_PASSWORD=$env:QAZCXH_163_COM_MAIL_PASSWORD";
echo "ZHI_PU_AI_API_KEY=$env:ZHI_PU_AI_API_KEY";

; $env:PATH+=";"+$env:USERPROFILE+"\AppData\Roaming\JetBrains\IntelliJIdea2026.3\node\versions\26.15.1\" ;
# 校验npm版本
npm -v;
echo "INVEST_VERSION=$env:INVEST_VERSION";
```

```shell
cd ~/IdeaProjects/ricewines/invest/frontend
```

### 1. 将环境变量版本号写入 package.json

```powershell
cd accounting-page;
if ([string]::IsNullOrWhiteSpace($env:INVEST_VERSION)) { throw "INVEST_VERSION 未设置" }
npm pkg set "version=$env:INVEST_VERSION";
cd ..
```

```shell
cd accounting-page ;
# 读取 package.json
;$pkg = Get-Content ./package.json -Raw | ConvertFrom-Json;

;$pkgVersion = $pkg.version;
;$envVersion = $env:INVEST_VERSION;

Write-Host "package.json version: $pkgVersion";
Write-Host "INVEST_VERSION env:   $envVersion";

if ($pkgVersion -eq $envVersion) {
    Write-Host "✅ 版本校验通过，二者相等";
} else {
    Write-Error "❌ 版本不匹配！package.json:$pkgVersion , INVEST_VERSION:$envVersion";
};
cd ..;
```
### 2. 将环境变量版本号写入 package.json

```powershell
cd invest-admin-page;
if ([string]::IsNullOrWhiteSpace($env:INVEST_VERSION)) { throw "INVEST_VERSION 未设置" }
npm pkg set "version=$env:INVEST_VERSION";
cd ..
```

```shell
cd invest-admin-page ;
# 读取 package.json
;$pkg = Get-Content ./package.json -Raw | ConvertFrom-Json;

;$pkgVersion = $pkg.version;
;$envVersion = $env:INVEST_VERSION;

Write-Host "package.json version: $pkgVersion";
Write-Host "INVEST_VERSION env:   $envVersion";

if ($pkgVersion -eq $envVersion) {
    Write-Host "✅ 版本校验通过，二者相等"
} else {
    Write-Error "❌ 版本不匹配！package.json:$pkgVersion , INVEST_VERSION:$envVersion"
};
cd ..;
```

### 3. 将环境变量版本号写入 package.json（sms-page）

```powershell
cd sms-page;
if ([string]::IsNullOrWhiteSpace($env:INVEST_VERSION)) { throw "INVEST_VERSION 未设置" }
npm pkg set "version=$env:INVEST_VERSION";
cd ..
```

### 4. 构建全部三个前端子项目

```shell
cd accounting-page ; npm run build ; cd ..;
cd invest-admin-page ; npm run build ; cd ..;
cd sms-page ; npm run build ; cd ..;
```

## 3 Git 提交代码 + 打版本标签

```shell
git add . ; git commit -m "feat: 修复认证功能，补全sse使用认证功能 #43" ; 
# 拉取主线代码变基
git pull origin main --rebase ;
git tag -a v$env:INVEST_VERSION -m "发布版本$env:INVEST_VERSION" ;
git push origin v$env:INVEST_VERSION ; git push origin dev_chixh ;
```

## 5 NPM 包发布流程

### 5.1 工作流自动发布（推荐）

工作流文件 `.github/workflows/publish-npm.yml` 会在推送 `v*` 版本标签或手动触发时，分别安装依赖、构建两个子项目并发布到 npm 仓库：

1. 在仓库 `Settings → Secrets and variables → Actions → Secrets` 新增 `NPM_TOKEN`（npm 自动化发布令牌）。
2. 推送版本标签自动触发：`git push origin v$env:INVEST_VERSION`；或在 `Actions → Publish npm → Run workflow` 手动补发。

### 5.2 本地手动登录 NPM 仓库

```shell
npm login
```

### 5.3 本地发布 accounting-page 模块

```shell
cd ./accounting-page ; npm publish; cd ..;
```

### 5.4 本地发布 invest-admin-page 模块

```shell
cd ./invest-admin-page ; npm publish; cd ..;
```

### 5.5 本地发布 sms-page 模块

```shell
cd ./sms-page ; npm publish; cd ..;
```

## 6 登录方式联调（邮箱验证码 / 账号密码）

启动 `invest-auth`（默认 6013，本地 chixuehui profile 可通过 `--auth.code.dev-mode=true` 开启固定验证码 123456）后：

1. 前端开发服务：`accounting-page` 端口 6015、`invest-admin-page` 端口 6014、`sms-page` 端口 6016，均已配置 `/invest/auth/api` 代理到 6013。
2. 邮箱验证码登录：输入邮箱 → 发送验证码 → 输入 6 位验证码登录（走 `/auth/send-code` + `/auth/login`）。
3. 账号密码登录：输入 LDAP 用户名（如 `onkel`）或邮箱 + 密码登录（走 `/auth/login/password`）：
   - LDAP 目录账号：直接以 LDAP 用户名 + LDAP 密码通过 OpenLDAP 认证并自动建立本地映射；
   - 邮箱账号：邮箱验证码注册时设置账号密码，或先邮箱验证码登录再调 `/auth/user/set-password` 设置密码；
   - LDAP 用户也可先 `/auth/user/bind-email` 绑定邮箱、`/auth/user/set-password` 追加本地密码，之后邮箱验证码与密码两种模式均可登录。

## 7 注册 / 完善资料 / 退出登录闭环

1. 登录页切换到「邮箱注册」Tab：输入邮箱 → 发送验证码 → 输入 6 位验证码 → 点击「注册并继续」。
2. 前端自动跳转 `/complete-profile` 完善资料页：填写用户名（3-32 位字母/数字/下划线/点/短横线）、密码与确认密码（8-64 位），提交后调用 `POST /auth/user/set-password`，由服务端写入 OpenLDAP（`uid` + `mail` + `userPassword`）。
3. 完善资料成功后进入业务页；此时两种登录方式均可用：
   - 邮箱验证码登录：同一邮箱 + 验证码；
   - 账号密码登录：OpenLDAP 用户名或邮箱 + 刚设置的密码。
4. 若注册后未完善资料就关闭页面/退出，下次用邮箱验证码登录会再次被路由守卫强制进入 `/complete-profile`。
5. 退出登录：业务页右上角「退出」调用 `POST /auth/logout`（令牌加入黑名单），清空本地令牌后回到登录页。
6. 本地联调可先在 `invest-auth` 用 `--auth.code.dev-mode=true` 开启固定验证码 123456；OpenLDAP 管理口令默认 `poolpool`，可用 `INVEST_AUTH_LDAP_ADMIN_PASSWORD` 覆盖。

## 8 GitHub Actions 自动发布到 GitHub Pages（#24）

### 8.1 启用 GitHub Pages

进入仓库 `Settings → Pages → Build and deployment`，将 Source 设置为 `GitHub Actions`（首次运行工作流时通常会自动启用）。

### 8.2 配置后端接口地址（可选）

进入 `Settings → Secrets and variables → Actions → Variables`，按实际后端地址新增仓库变量：

| 变量名 | 用途 | 当前取值 |
|--------|------|----------|
| `VITE_AUTH_API_BASE` | 统一认证中心接口前缀 | `https://invest-accounting.app.workbuddy.host/invest/auth/api` |
| `VITE_ACCOUNTING_API_BASE` | 账务业务接口前缀 | `https://invest-accounting.app.workbuddy.host/invest/accounting/api` |
| `VITE_MACRO_API_BASE` | 投资管理/短信业务接口前缀 | `https://invest-accounting.app.workbuddy.host/invest/macro/api` |
| `VITE_SHARECODE` | 发布平台分享码（平台门禁） | `YUQ7GXZGQL` |

说明：

- 三个后端前缀统一取自已发布的 HTTPS 网关 `https://invest-accounting.app.workbuddy.host/`（分享链接 `?sharecode=YUQ7GXZGQL`），由 `domain-deploy/invest-gateway` 反向代理至源站。
- WorkBuddy 应用域名带平台门禁，跨域调用必须提供分享码：前端会用 `VITE_SHARECODE` 给所有接口请求追加 `?sharecode=` 查询参数（`accounting-page` 走 axios 拦截器、`invest-admin-page` 与 `sms-page` 走全局 fetch 包装）；未配置该变量时保持原样。
- 平台网关对 `https://ricewines.github.io` 已放行 CORS（含 `Authorization` 预检）；未配置变量时前端沿用 `/invest/auth/api`、`/invest/accounting/api`、`/invest/macro/api` 相对路径。
- 发布平台会在转发时覆盖 `Authorization` 请求头（换成平台自身令牌），因此业务令牌统一通过白名单请求头 `X-Auth-Token: Bearer <token>` 透传；后端 `BusinessTokenHeaderFilter` 会将其映射为 `Authorization`。前端所有鉴权请求同时携带两个头，本地与发布环境行为一致。

### 8.3 触发发布

1. 推送 `v*` 版本标签且改动涉及 `frontend/accounting-page/**`、`frontend/invest-admin-page/**`、`frontend/sms-page/**` 或工作流文件时自动触发（工作流位于 invest 仓库根 `.github/workflows/publish-pages.yml`）。
2. 或在 GitHub 仓库 `ricewines/invest` 的 `Actions → Publish Pages → Run workflow` 手动触发。
3. 注意：同一 `v*` 标签会同时触发后端 Maven Central 发布（`release.yml`）与前端 npm 发布（`publish-npm.yml`），两者互不影响。

### 8.6 故障排查：完善资料提示「令牌无效或已过期」

- 原因：发布平台覆盖了 `Authorization` 头，业务令牌未到达后端。
- 处理：确认前端已带 `X-Auth-Token` 头（线上 JS 可搜索该字符串），且三个后端服务已使用包含 `BusinessTokenHeaderFilter` 的版本（`mvn -o -pl invest-auth,invest-accounting,invest-macro package` 后替换容器 jar 并重启）。

### 8.4 验证发布结果

- 工作流完成后，在 `Actions → Publish Pages → deploy` 步骤查看 `page_url`。
- 站点默认地址：`https://ricewines.github.io/invest/`
  - 账务页面：`https://ricewines.github.io/invest/accounting-page/`
  - 投资管理后台：`https://ricewines.github.io/invest/invest-admin-page/`
  - 短信转发：`https://ricewines.github.io/invest/sms-page/`
  - 深链接（如 `/invest/accounting-page/login`）由根 `404.html` 自动回退到对应子应用并恢复路由。

### 8.5 本地模拟 Pages 构建

```bash
cd ~/IdeaProjects/ricewines/invest/frontend
cd accounting-page
MSYS_NO_PATHCONV=1 VITE_PUBLIC_BASE=/invest/accounting-page/ npm run build
cd ../invest-admin-page
MSYS_NO_PATHCONV=1 VITE_PUBLIC_BASE=/invest/invest-admin-page/ npm run build
cd ../sms-page
MSYS_NO_PATHCONV=1 VITE_PUBLIC_BASE=/invest/sms-page/ npm run build
cd ../..
PAGES_REPO=invest node .github/scripts/assemble-pages.mjs
```

（前端工程位于 invest 仓库 `frontend/` 下，组装脚本位于仓库根 `.github/scripts/`；Windows Git Bash 需 `MSYS_NO_PATHCONV=1` 防止把 `/invest/...` 转成 Windows 路径；PowerShell / Linux 无需此设置。）

池老师出品

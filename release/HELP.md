# HELP.md

## invest 项目本地操作手册

```shell
edit D:\Users\CXH\data\secret\.env.secret.txt
```

### 1 Windows PowerShell 加载环境变量

读取密钥配置文件，注入进程级环境变量

```shell
Get-Content D:\Users\CXH\data\secret\.env.secret.txt | ForEach-Object {$l=$_.Trim();if($l -and !$l.StartsWith("#")){$i=$l.IndexOf('=');$k=$l.Substring(0,$i).Trim();$v=$l.Substring($i+1).Trim();[Environment]::SetEnvironmentVariable($k,$v,"Process")}} ; 
echo "ZHI_PU_AI_API_KEY=$env:ZHI_PU_AI_API_KEY";
echo "SPRING_PROFILES_ACTIVE=$env:SPRING_PROFILES_ACTIVE";
; $env:JAVA_HOME = "C:\Users\chixu\.jdks\openjdk-27.0.1.1" ; echo "已设置JAVA_HOME：$env:JAVA_HOME" ;
# 校验Java版本
& "$env:JAVA_HOME\bin\java.exe" -version ;

;$env:PATH+=";"+$env:USERPROFILE+"\AppData\Roaming\JetBrains\IntelliJIdea2026.3\node\versions\26.15.1\" ;
# 校验npm版本
npm -v;
echo "INVEST_VERSION=$env:INVEST_VERSION";
```

### 2 切换项目目录

后端 Maven 工程位于 `backend/`，Maven 相关命令均需在 `backend/` 下执行：

```shell
cd ~/IdeaProjects/ricewines/invest/backend;

### 4 版本升级操作

#### 4.1 统一修改全模块版本（不生成pom备份文件）

./mvnw versions:set --define newVersion=$env:INVEST_VERSION -DgenerateBackupPoms=false ;

# 4.2 本地编译安装

./mvnw clean install;
```

### 6 前端（frontend）构建与发布

前端工程位于 `frontend/`（原 `invest-page/`，含 `accounting-page`、`invest-admin-page` 两个子项目），详细操作见 `frontend/HELP.md`，要点如下：

```shell
cd ~/IdeaProjects/ricewines/invest/frontend
```

### 1. 将环境变量版本号写入 package.json

```powershell
cd accounting-page;
if ([string]::IsNullOrWhiteSpace($env:INVEST_VERSION)) { throw "INVEST_VERSION 未设置" }
npm pkg set "version=$env:INVEST_VERSION";
cd ..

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

```shell
cd accounting-page ;npm install; npm run build ; cd ..;
cd invest-admin-page ; npm install; npm run build ; cd ..;
```



### 5 Git 提交、打标签、推送发布流程

```shell
git add . ; git commit -m "feat: 数据库路径错误处理 #44" ; 
# 拉取主线代码变基
git pull origin main --rebase ;
git tag -a v$env:INVEST_VERSION -m "发布版本$env:INVEST_VERSION" ;
# 推送版本标签与开发分支
git push origin v$env:INVEST_VERSION ;
git push origin dev_chixh ;
```

```shell
# 生成站点文档
./mvnw site:site ;
# 本地预览站点
./mvnw site:stage ;
```

### 5.1 初始化时使用

```shell
# 创建孤立分支，不带任何提交历史
git checkout --orphan gh-pages;
# 清空分支下全部文件
git rm -rf .;
# 生成初始空提交
git commit --allow-empty -m "init gh‑pages for maven site";
# 推送到远程仓库
git push origin gh-pages;
# 切回你的主业务分支(main/master)
git checkout main;
```

```shell
# 推送文档至代码仓库
./mvnw scm-publish:publish-scm ;
```

```shell
Remove-Item -Recurse -Force target/ ;
```



- 线上发布：推送 `v*` 标签（或 `Actions → Publish Pages / Publish npm → Run workflow` 手动触发）。
- 线上地址：`https://ricewines.github.io/invest/`；npm 发布需 invest 仓库 Secret `NPM_TOKEN`。

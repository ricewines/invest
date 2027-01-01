# README.md

# invest 项目说明（后端 + 前端）

## 一、项目简述

invest 金融业务项目，后端位于 `backend/`（Spring Boot + Maven GraalVM Native，制品支持发布至 Maven Central 中央仓库），前端位于 `frontend/`（Vue 3 + Vite，原独立仓库 `ricewines/invest-page` 已并入本仓库）。

## 二、关键规范

1. **GPG签名强制规范**
   Maven Central 会直接拒绝无密码、无有效公钥的GPG签名制品； 发布前必须为GPG私钥设置密码，并将公钥上传至
   `keys.openpgp.org` / `keyserver.ubuntu.com` 公钥服务器。
2. **版本管理规范**
   通过 `versions:set` 统一管理多模块版本，默认关闭pom备份文件生成。
3. **依赖配置**
   邮件服务、智谱AI接口密钥通过本地环境文件 `.env.secret.txt` 注入，禁止明文写在代码/配置文件。

## 三、配套技术说明

1. 构建工具：Maven / Maven Wrapper
2. JDK 版本：OpenJDK 26.0.2
3. 支持 GraalVM Native 原生镜像打包
4. 制品发布：Sonatype Maven Central

## 四、环境配置说明

敏感配置统一存放本地路径：`D:\Users\CXH\data\secret\.env.secret.txt`
包含配置项：

- INVEST_VERSION：项目版本号
- QAZCXH_163_COM_MAIL_PASSWORD：163邮箱密码
- ZHI_PU_AI_API_KEY：智谱AI调用密钥

## 五、构建与发布注意事项

1. 正式发布前必须校验GPG公钥已同步至公钥服务器，等待3~10分钟同步完成再执行deploy；
2. 发布打包命令需增加参数跳过Spring Boot重打包、Native镜像构建：

```shell
./mvnw clean deploy -Dmaven.test.skip=true -DskipNativeBuild -Dspring-boot.repackage.skip=true
```

3. 所有敏感密钥、密码仅通过环境变量注入，禁止写入代码仓库。

## 六、工程结构

```
invest/
├── backend/             # 后端 Maven 工程
│   ├── invest-auth/         # 统一认证中心
│   ├── invest-accounting/   # 账务业务服务
│   ├── invest-macro/        # 投资宏观数据服务
│   └── pom.xml              # 后端父 POM（mvnw 在 backend/ 下使用）
├── frontend/            # 前端工程（原独立仓库 ricewines/invest-page 并入，原 invest-page 目录）
│   ├── accounting-page/     # 账务页面（端口 6015）
│   ├── invest-admin-page/   # 投资管理后台页面（端口 6014）
│   └── sms-page/            # 短信转发独立页面（端口 6016）
└── .github/             # 工作流与站点组装脚本
    ├── workflows/publish-pages.yml   # 前端发布到 GitHub Pages（并合并后端站点文档）
    ├── workflows/publish-npm.yml     # 前端 npm 包发布
    ├── workflows/publish-site.yml    # 后端站点文档发布（Maven site → gh-pages → /invest/site/）
    ├── workflows/release.yml         # 后端发布到 Maven Central
    └── scripts/assemble-pages.mjs    # Pages 站点组装脚本
```

- 前端线上地址：`https://ricewines.github.io/invest/`（导航页）、`/invest/accounting-page/`、`/invest/invest-admin-page/`、`/invest/sms-page/`。
- 后端站点文档（Maven site，含各模块 javadoc 与依赖报告）线上地址：`https://ricewines.github.io/invest/site/`，由 `Publish Backend Site` 工作流推 `v*` 标签或手动触发发布，内容存档于 gh-pages 分支并自动并入前端站点。
- 推送 `v*` 标签会同时触发后端 Maven Central 发布与前端 npm / Pages 发布；仓库 Variables（`VITE_AUTH_API_BASE` 等）与 Pages 已在 `ricewines/invest` 仓库配置。
- 各端详细说明：后端见 `backend/` 下各模块 README；前端见 `frontend/README.md`（英文版 `README_EN.md`）与根目录 `HELP.md`。

池老师出品
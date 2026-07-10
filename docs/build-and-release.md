# 构建与发布

## 本地构建

Windows：

```powershell
.\gradlew.bat build
```

Linux 或 macOS：

```bash
./gradlew build
```

构建产物位于：

```text
build/libs
```

服务器部署使用：

```text
neoplay-<version>-1.21.1-neoforge-all.jar
```

## GitHub Actions 构建

仓库包含 Gradle 构建和发布 workflow。推送和 pull request 会运行：

```bash
./gradlew build -Pmod_version=<version>-1.21.1-neoforge
```

发布版本沿用 Phone 仓库的提交模式：只有提交信息第一行的第一个词是 `v` 开头的版本号时才会发布 release。例如正式版提交标题写成：

```text
v0.0.7
```

workflow 会自动构建 `0.0.7-1.21.1-neoforge`，创建 `v0.0.7` release，并上传 `build/libs/*-all.jar`。如果存在 `.github/release-notes/v0.0.7.md`，会把它作为 release 说明。普通提交只运行构建，不发布版本。

## GitHub Pages 文档

仓库包含 MkDocs 文档配置和 Pages workflow。启用方式：

1. 打开 GitHub 仓库的 Settings。
2. 进入 Pages。
3. Source 选择 GitHub Actions。
4. 推送到 `main` 或 `master`。

workflow 会执行：

```bash
mkdocs build --strict
```

如果仓库已经在 Settings -> Pages 中选择 GitHub Actions 作为 Source，workflow 会将生成的 `site/` 发布到 GitHub Pages。未启用 Pages 时，workflow 只构建文档并跳过部署，避免因为 Pages site 还不存在而让文档构建失败。

# 安装与依赖

## 运行需求

- Minecraft `1.21.1`
- NeoForge `21.1.x`
- Java `21`
- Kotlin For Forge `5.x`

Neoplay 是服务端 Mod。被录制的普通玩家不需要安装 Replay Mod 或 Flashback。

## 选择 jar

服务器部署请使用 `-all` 结尾的构建产物：

```text
neoplay-<version>-1.21.1-neoforge-all.jar
```

`-all` jar 内置 ReplayStudio。非 `-all` jar 是开发用精简产物，服务器直接部署通常会缺少 ReplayStudio 相关类。

Kotlin 运行库不要 shade 进 Neoplay；请通过 Kotlin For Forge 提供。这样可以避免和其他 NeoForge Mod 在 Java 模块层出现 Kotlin 包导出冲突。

## 安装步骤

1. 安装 NeoForge 1.21.1 服务端。
2. 安装 Kotlin For Forge。
3. 将 Neoplay 的 `-all` jar 放入 `mods`。
4. 启动服务器一次，生成配置。
5. 打开 `config/Neoplay/config.json` 调整录制目录、下载端口和默认格式。
6. 执行 `/replay reload` 或重启服务器。

## 默认路径

配置文件：

```text
config/Neoplay/config.json
```

玩家回放默认保存到：

```text
recordings/players
```

区块回放默认保存到：

```text
recordings/chunks
```

# Neoplay

Neoplay 是一个面向 Minecraft 1.21.1 / NeoForge 21.1.x 的服务端回放录制 Mod，移植自 senseiwells 的 ServerReplay。当前移植版完全基于 NeoForge 原生能力实现，不依赖 Fabric Loader、Fabric API 或运行时兼容层。

它可以在服务器侧录制玩家或固定区块区域，并输出 Replay Mod 兼容的 `.mcpr` 回放文件；也可以输出 Flashback `.zip` 文件，或在双格式模式下同时保存两种格式。

## 功能概览

- 服务端录制玩家回放，不要求被录制玩家安装回放客户端。
- 服务端录制固定区块区域，适合活动、建筑、红石机器和服务器事件留档。
- 输出 Replay Mod `.mcpr`，支持 `/replay view` 在服务器内查看。
- 输出 Flashback `.zip`，支持通过 `/replay download` 下载后在 Flashback 客户端中打开。
- 支持 `both` 双格式录制模式，同时生成 `.mcpr` 和 `.zip`。
- 支持录制标记、状态查询、自动恢复未正常关闭的录制文件。
- 提供 C2ME、Carpet、VMP、Servux、Syncmatica 等兼容处理。

## 当前边界

`/replay view` 只打开 Replay Mod `.mcpr` 文件。Flashback `.zip` 文件不注册服务器内查看命令，需要下载到安装了 Flashback 的客户端中打开。

## 快速开始

1. 安装 Minecraft 1.21.1、NeoForge 21.1.x 和 Kotlin For Forge 5.x。
2. 将 `neoplay-<version>-1.21.1-neoforge-all.jar` 放入服务器 `mods` 目录。
3. 启动服务器生成配置文件。
4. 给测试账号 OP 权限。
5. 执行 `/replay start players <玩家>` 开始录制。
6. 执行 `/replay stop players <玩家>` 停止并保存。

保存后的 Replay Mod 文件可以用 `/replay view players <玩家名> <回放名>` 查看。

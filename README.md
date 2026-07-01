# Neoplay

Neoplay 是一个面向 NeoForge 1.21.1 的服务端回放录制 Mod。它可以在服务器侧录制兼容 Replay Mod 的 `.mcpr` 回放文件，支持玩家录制、区块区域录制、服内查看回放和回放下载。

本项目移植自 [senseiwells/ServerReplay](https://github.com/senseiwells/ServerReplay)，目标版本锁定为 Minecraft `1.21.1`。

## 功能

- 在服务端录制一个或多个玩家的回放。
- 录制固定区块区域，支持为区块录制命名。
- 保存兼容 Replay Mod 的 `.mcpr` 文件。
- 通过 `/replay view` 在游戏内查看已保存回放。
- 在录制过程中添加回放标记。
- 可选的 HTTP 回放下载链接。
- 中文指令反馈。
- 针对 NeoForge 1.21.1 的兼容性处理，包括面向 C2ME 的区块加载行为调整。

## 运行需求

- Minecraft `1.21.1`
- NeoForge `21.1.x`
- Java `21`
- [Kotlin For Forge](https://www.curseforge.com/minecraft/mc-mods/kotlin-for-forge) `5.x`

服务器部署请使用 `-all` 结尾的构建产物。非 `-all` jar 是开发用的精简产物，不包含 ReplayStudio。

## 安装

1. 构建或下载 `neoplay-<version>+mc1.21.1-neoforge-all.jar`。
2. 在服务器安装 Kotlin For Forge。
3. 将 Neoplay 的 `-all` jar 放入服务器 `mods` 目录。
4. 启动服务器一次，生成 `config/Neoplay/config.json`。

默认情况下，录制文件会保存到 `recordings/players` 和 `recordings/chunks`。

## 指令

主要指令需要权限等级 `4`。

```mcfunction
/replay enable
/replay disable
/replay reload
/replay status
```

玩家录制：

```mcfunction
/replay start players <players>
/replay stop players <players> [save]
/replay stop all [save]
```

区块录制：

```mcfunction
/replay start chunks from <fromX> <fromZ> to <toX> <toZ> [in <dimension>] [named <name>]
/replay start chunks around <x> <z> radius <radius> [in <dimension>] [named <name>]
/replay stop chunks named <name> [save]
/replay stop chunks all [save]
```

已保存回放的查看和下载：

```mcfunction
/replay view players <name> <replay>
/replay view chunks <area> <replay>
/replay download players <name> <replay>
/replay download chunks <area> <replay>
```

回放标记：

```mcfunction
/replay marker add players <players> [marker]
/replay marker add chunks named <name> [marker]
```

在游戏内查看回放时，额外控制指令会暴露在 `/replay view` 下，包括暂停、倍速、跳转、进度条、重置镜头、列出标记和关闭回放等操作。

## 关于 Replay Mod

Neoplay 可以在服务端录制并查看回放，不要求被录制的玩家安装 Replay Mod。如果需要在普通客户端回放查看器中打开导出的 `.mcpr` 文件，请在客户端安装 Replay Mod。

## 配置

配置文件生成位置：

```text
config/Neoplay/config.json
```

常用配置项：

- `enabled`：全局录制开关。
- `player_predicate`：自动玩家录制规则。
- `chunks`：自动区块区域录制规则。
- `chunk_recording_path` 和 `player_recording_path`：录制输出目录。
- `replay_http_port` 和 `allow_downloading_replays`：回放下载服务设置。
- `include_resource_packs`：是否将资源包写入回放文件。

服务器运行时修改配置后，可执行 `/replay reload` 重新加载。

## 构建

Windows：

```powershell
.\gradlew.bat build
```

Linux 或 macOS：

```bash
./gradlew build
```

构建产物输出到 `build/libs`。

用于服务器部署的文件是：

```text
build/libs/neoplay-<version>+mc1.21.1-neoforge-all.jar
```

## 开发说明

- 项目使用 Kotlin 和 Java 21。
- NeoForge 元数据由 `src/main/templates/META-INF/neoforge.mods.toml` 生成。
- `-all` jar 只内置 ReplayStudio；Kotlin 运行库由 Kotlin For Forge 提供。
- 本地构建输出、运行目录、录制文件、日志、上游临时检出目录和本地工作区元数据已在 Git 中排除。

## 许可证

Neoplay 使用 MIT License 发布。部分代码来源于 senseiwells 的 ServerReplay，该项目同样使用 MIT License。

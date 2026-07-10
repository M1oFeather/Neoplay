# Neoplay

Neoplay 是一个面向 NeoForge 1.21.1 的服务端回放录制 Mod。它可以在服务器侧录制兼容 Replay Mod 的 `.mcpr` 回放文件，也可以切换为 Flashback `.zip` 录制格式，或同时录制两种格式，支持玩家录制、区块区域录制、服内查看 Replay Mod 回放和回放下载。

本项目移植自 [senseiwells/ServerReplay](https://github.com/senseiwells/ServerReplay)，目标版本锁定为 Minecraft `1.21.1`。当前移植版完全基于 NeoForge 原生能力实现：使用 NeoForge 事件、ModDevGradle、Access Transformer 和 `neoforge.mods.toml` 元数据，不依赖 Fabric Loader、Fabric API 或运行时兼容层。

## 功能

- 在服务端录制一个或多个玩家的回放。
- 录制固定区块区域，支持为区块录制命名。
- 保存兼容 Replay Mod 的 `.mcpr` 文件。
- 可选保存 Flashback `.zip` 文件。
- 可选 `both` 双格式模式，同时保存 `.mcpr` 和 `.zip`。
- 通过 `/replay view` 在游戏内查看已保存的 Replay Mod `.mcpr` 回放。
- 在录制过程中添加回放标记。
- 可选的 HTTP 回放下载链接，支持 `.mcpr` 和 `.zip`。
- 中文指令反馈。
- 针对 NeoForge 1.21.1 的兼容性处理，包括面向 C2ME、Carpet、VMP、Servux 和 Syncmatica 的可选兼容层。
- 可选 CMagic 兼容：在 CMagic 开演时自动录制 majo 和 operator 玩家，闭幕时自动停止保存。

## 运行需求

- Minecraft `1.21.1`
- NeoForge `21.1.x`
- Java `21`
- [Kotlin For Forge](https://www.curseforge.com/minecraft/mc-mods/kotlin-for-forge) `5.x`

服务器部署请使用 `-all` 结尾的构建产物。非 `-all` jar 是开发用的精简产物，不包含 ReplayStudio。

## 安装

1. 构建或下载 `neoplay-<version>-1.21.1-neoforge-all.jar`。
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
/replay encoding
/replay mode
/replay encoding replay
/replay encoding replay_mod
/replay encoding flashback
/replay encoding both
/replay cmagic
/replay cmagic enable
/replay cmagic disable
```

`/replay encoding` 和 `/replay mode` 都可以查看当前默认录制模式。切换模式会写入 `config/Neoplay/config.json`，服务器重启后仍会保留；`replay` 和 `replay_mod` 都表示 Replay Mod `.mcpr` 模式。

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
/replay view cmagic <session> <role> <name> <replay>
/replay download players <name> <replay>
/replay download chunks <area> <replay>
/replay download cmagic <session> <role> <name> <replay>
```

回放标记：

```mcfunction
/replay marker add players <players> [marker]
/replay marker add chunks named <name> [marker]
```

在游戏内查看回放时，额外控制指令会暴露在 `/replay view` 下，包括暂停、倍速、跳转、进度条、重置镜头、列出标记和关闭回放等操作。

`/replay view` 只支持 Replay Mod `.mcpr`。Flashback `.zip` 文件可以通过 `/replay download` 下载，需要使用安装了 Flashback 的客户端打开；当前不会注册 Flashback 的服务器内查看命令。使用 `both` 模式时会同时保存 `*-replay_mod.mcpr` 和 `*-flashback.zip`，查看命令会打开 `.mcpr`。

## 关于 Replay Mod

Neoplay 可以在服务端录制并查看回放，不要求被录制的玩家安装 Replay Mod。如果需要在普通客户端回放查看器中打开导出的 `.mcpr` 文件，请在客户端安装 Replay Mod。

## 兼容性

Neoplay 会按运行环境自动启用兼容 mixin；没有安装对应 Mod 时不会加载这些兼容项。

- C2ME：替换区块加载/卸载监听路径，避免与 C2ME 的 chunk system 冲突。
- Carpet：修正假玩家视距和假玩家连接的录制行为。
- VMP：在 VMP 接管实体追踪时同步更新区块录制的实体追踪范围。
- Servux、Syncmatica：过滤不适合写入回放的服务端辅助网络包。
- CMagic：默认关闭。启用后监听 `cmagic` 的开演/闭幕事件；开演时自动录制当前在线的 majo 和 operator 玩家，闭幕时自动停止保存。自动录制保存到 `recordings/cmagic/<session>/<role>/<name>/`，文件名前缀默认为 `cmagic-`，下载和查看使用 `/replay download cmagic ...` 与 `/replay view cmagic ...`。

## 配置

配置文件生成位置：

```text
config/Neoplay/config.json
```

常用配置项：

- `enabled`：全局录制开关。
- `default_encoding`：默认录制模式，支持 `replay_mod`、`flashback` 和 `both`，默认值为 `replay_mod`。
- `player_predicate`：自动玩家录制规则。
- `chunks`：自动区块区域录制规则。
- `chunk_recording_path` 和 `player_recording_path`：录制输出目录。
- `replay_http_port` 和 `allow_downloading_replays`：回放下载服务设置。
- `include_resource_packs`：是否将资源包写入回放文件。
- `cmagic_compat.enabled`：是否启用 CMagic 开演/闭幕自动录制，默认关闭。
- `cmagic_compat.recording_path`：CMagic 自动录制输出根目录，默认 `recordings/cmagic`。
- `cmagic_compat.file_prefix`：CMagic 自动录制文件名前缀，默认 `cmagic-`。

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
build/libs/neoplay-<version>-1.21.1-neoforge-all.jar
```

## 文档站

项目根目录包含 MkDocs 配置，中文文档位于 `docs/`。本地预览：

```powershell
python -m pip install mkdocs
python -m mkdocs serve
```

推送到 GitHub 后，可在仓库 Pages 设置中选择 GitHub Actions，由 `.github/workflows/docs.yml` 自动发布文档网页。

## 开发说明

- 项目使用 Kotlin 和 Java 21。
- NeoForge 元数据由 `src/main/templates/META-INF/neoforge.mods.toml` 生成。
- `-all` jar 只内置 ReplayStudio；Kotlin 运行库由 Kotlin For Forge 提供。
- 本地构建输出、运行目录、录制文件、日志、上游临时检出目录和本地工作区元数据已在 Git 中排除。

## 许可证

Neoplay 使用 MIT License 发布。部分代码来源于 senseiwells 的 ServerReplay，该项目同样使用 MIT License。

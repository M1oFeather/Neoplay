# 指令手册

所有主指令默认需要权限等级 `4`。

## 基础管理

```mcfunction
/replay enable
/replay disable
/replay reload
/replay status
```

`/replay status` 会显示当前录制状态、录制时长和文件大小信息。

## CMagic 兼容

```mcfunction
/replay cmagic
/replay cmagic status
/replay cmagic enable
/replay cmagic disable
```

CMagic 兼容默认关闭。启用后，Neoplay 会监听 `cmagic` 的开演/闭幕事件：开演时自动录制当前在线的 majo 和 operator 玩家，闭幕时自动停止并保存这些自动录制。

## 切换录制格式

```mcfunction
/replay encoding
/replay mode
/replay encoding replay
/replay encoding replay_mod
/replay encoding flashback
/replay encoding both
/replay mode replay
/replay mode replay_mod
/replay mode flashback
/replay mode both
```

- `replay_mod`：保存 `.mcpr`，支持 `/replay view`。
- `replay`：`replay_mod` 的短别名。
- `flashback`：保存 `.zip`，通过 `/replay download` 下载后用 Flashback 客户端打开。
- `both`：同时保存 `.mcpr` 和 `.zip`，查看命令打开 `.mcpr`。

`/replay encoding` 和 `/replay mode` 都会显示当前默认录制模式。切换模式会写入 `config/Neoplay/config.json`，服务器重启后仍会保留。

切换格式只影响之后新启动的录制，不会改变已经在录制中的任务。

## 玩家录制

```mcfunction
/replay start players <players>
/replay stop players <players> [save]
/replay stop all [save]
```

`save` 默认为 `true`。如果传入 `false`，停止时会丢弃本次录制。

## 区块录制

```mcfunction
/replay start chunks from <fromX> <fromZ> to <toX> <toZ>
/replay start chunks from <fromX> <fromZ> to <toX> <toZ> in <dimension>
/replay start chunks from <fromX> <fromZ> to <toX> <toZ> in <dimension> named <name>
/replay start chunks around <x> <z> radius <radius>
/replay start chunks around <x> <z> radius <radius> in <dimension>
/replay start chunks around <x> <z> radius <radius> in <dimension> named <name>
/replay stop chunks named <name> [save]
/replay stop chunks all [save]
```

区块坐标使用 Minecraft chunk 坐标，不是方块坐标。

## 查看与下载

```mcfunction
/replay view players <name> <replay>
/replay view chunks <area> <replay>
/replay view cmagic <session> <role> <name> <replay>
/replay download players <name> <replay>
/replay download chunks <area> <replay>
/replay download cmagic <session> <role> <name> <replay>
```

`/replay view` 只支持 `.mcpr`。如果使用 `flashback` 或 `both` 生成了 `.zip`，请使用 `/replay download` 下载。

CMagic 自动录制和手动玩家录制分开保存，下载和查看也使用单独的 `cmagic` 子命令。路径结构默认为：

```text
recordings/cmagic/<session>/<role>/<name>/
```

## 标记

```mcfunction
/replay marker add players <players> [marker]
/replay marker add chunks named <name> [marker]
```

标记会写入当前录制文件。Replay Mod 和 Flashback 格式都会接收标记数据。

## Recent clips / full archives

Operator level 4:

```
/replay encoding rolling_replay_mod
/replay clip players <one-player> <seconds>
/replay clip chunks <name> <seconds>
/replay archive <name> <chunkX> <chunkZ> <radius>
```

The clip window is configured in `rolling_buffer`. Requests exceeding it are
rejected. Clips preserve recording; archives use ordinary full MCPR recording
regardless of the current default encoding. Use existing stop/view/download commands.

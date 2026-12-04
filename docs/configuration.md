# 配置说明

配置文件位于：

```text
config/Neoplay/config.json
```

修改配置后可以执行：

```mcfunction
/replay reload
```

## 常用配置

| 配置项 | 说明 |
| --- | --- |
| `enabled` | 全局录制开关。 |
| `default_encoding` | 默认录制格式。支持 `replay_mod`、`flashback`、`both`。 |
| `player_predicate` | 自动玩家录制规则。 |
| `chunks` | 自动区块区域录制规则。 |
| `player_recording_path` | 玩家录制输出目录。 |
| `chunk_recording_path` | 区块录制输出目录。 |
| `allow_downloading_replays` | 是否允许通过 HTTP 下载回放。 |
| `replay_http_port` | 回放下载服务端口。 |
| `include_resource_packs` | 是否将资源包写入 Replay Mod 回放。 |
| `recover_unsaved_replays` | 是否在下次启动时尝试恢复异常中断的录制。 |
| `cmagic_compat.enabled` | 是否启用 CMagic 开演/闭幕自动录制，默认关闭。 |
| `cmagic_compat.recording_path` | CMagic 自动录制输出根目录，默认 `recordings/cmagic`。 |
| `cmagic_compat.file_prefix` | CMagic 自动录制文件名前缀，默认 `cmagic-`。 |

## 默认录制格式

```json
{
  "default_encoding": "replay_mod"
}
```

可选值：

- `replay_mod`：只生成 `.mcpr`。
- `flashback`：只生成 `.zip`。
- `both`：同时生成 `.mcpr` 和 `.zip`。

`both` 会增加 CPU、IO 和磁盘占用，建议先在测试服确认性能后再用于长期自动录制。

## HTTP 下载

启用下载需要同时满足：

```json
{
  "allow_downloading_replays": true,
  "replay_http_port": 0
}
```

端口设置为 `0` 时由系统自动分配端口。若服务器有防火墙或反向代理，请改成固定端口并放行。

## CMagic 兼容

默认配置：

```json
{
  "cmagic_compat": {
    "enabled": false,
    "recording_path": "recordings/cmagic",
    "file_prefix": "cmagic-"
  }
}
```

也可以在游戏内执行：

```mcfunction
/replay cmagic enable
/replay cmagic disable
```

切换后会写入配置文件，服务器重启后仍会保留。自动录制只影响 CMagic 开演后新启动的录制；已经存在的手动玩家录制不会被 CMagic 闭幕自动停止。

## Rolling replay buffer (opt-in)

Set `default_encoding` to `rolling_replay_mod` (or run `/replay encoding
rolling_replay_mod`) **before starting recorders**. Existing normal Replay Mod,
Flashback and dual-format modes are unchanged. Players need no client recorder.

```json
"rolling_buffer": {
  "seconds": 60,
  "checkpoint_seconds": 20,
  "max_bytes_per_recorder": 67108864,
  "max_bytes_total": 201326592,
  "min_free_disk_bytes": 268435456
}
```

- `/replay clip players <one-player> <seconds>` saves that player's recent history.
- `/replay clip chunks <name> <seconds>` saves a named region's recent history.
- `/replay archive <name> <chunkX> <chunkZ> <radius>` starts a **normal full-event
  MCPR recorder**, even when the default mode is rolling. Stop with the existing
  `/replay stop chunks named <name> true` command.

Saving a clip does not stop or restart recording. Completed `.mcpr` clips can be
opened with the server viewer, or downloaded for a compatible client viewer.
A same-version client with the recorded content mods is needed for modded worlds.

Only explicitly saved clips are written to disk in rolling mode. Stopping,
logging out or crashing discards unsaved buffered history. A cold/shortened buffer
saves the available duration and records it in `server_replay_meta.json`.

The buffer stores encoded packets with periodic login/configuration/world
checkpoints, not video and not copies of every world file. Exports select the
checkpoint preceding the requested start, apply earlier state-building deltas
at time zero and rebase subsequent timestamps. Earlier sound/chat/title/particle
packets are omitted. Later checkpoints are not inserted into the exported stream.
Exported time starts at the requested position; initialization can still take time.

The retained window is a maximum target: memory pressure evicts old **complete**
segments first, so a clip may be shorter. If one checkpoint/current segment cannot
fit, that recorder disables its buffer and logs the reason; it does not crash the
server or silently write an unbounded recording. Accounting includes a conservative
per-frame allowance but does not claim to bound total JVM overhead.

There is one asynchronous clip export at a time globally, compressed at level 1.
An in-flight export pins up to one buffer's packet data until it finishes, in
addition to the live buffer allowance. It checks disk headroom before writing and
publishes the final file atomically. Shutdown waits for an in-flight export.
Saved clips and full archives **still need an administrator's retention policy**.

Checkpoints are built on the server thread using already-loaded chunks. Large
areas/many player recorders can cause spikes. Start with 60 seconds, a small region
and no voice recording; benchmark your actual modpack before enabling every player.
Server viewing uses raw same-version MCPR packets, avoiding ReplayStudio's
vanilla-only assumptions about modded configuration registry NBT values.

While viewing a server replay, live player recording is stopped to prevent playback
from recording itself. Returning to the live world restarts recording when the
configured automatic player predicate permits it. Recorded keepalive, ping and
disconnect packets are filtered; only the real connection controls its lifecycle.

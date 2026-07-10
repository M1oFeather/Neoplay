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

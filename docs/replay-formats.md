# 回放格式

Neoplay 目前支持三种录制模式。

## Replay Mod

配置值：

```json
"default_encoding": "replay_mod"
```

输出文件：

```text
*.mcpr
```

特性：

- 支持 `/replay view` 服务器内查看。
- 支持 `/replay download` 下载。
- 兼容 Replay Mod 客户端。
- 支持资源包写入。

## Flashback

配置值：

```json
"default_encoding": "flashback"
```

输出文件：

```text
*.zip
```

特性：

- 支持服务端录制和下载。
- 支持 Flashback chunked 文件结构、tick action、chunk cache、markers。
- 需要安装 Flashback 的客户端打开。
- 当前不支持 `/replay view` 服务器内查看。

## 双格式

配置值：

```json
"default_encoding": "both"
```

输出文件示例：

```text
2026-07-10_00-30-00-both-replay_mod.mcpr
2026-07-10_00-30-00-both-flashback.zip
```

特性：

- 同一次录制同时写 Replay Mod 和 Flashback。
- `/replay view` 使用 `.mcpr`。
- `/replay download` 可以下载 `.mcpr` 或 `.zip`。
- 异常中断恢复会分别追踪两个临时录制路径。

## 选择建议

- 需要服内查看：选择 `replay_mod`。
- 只给 Flashback 客户端使用：选择 `flashback`。
- 需要同时分发两种客户端格式：选择 `both`。

双格式会把同一批服务端包写入两个容器，性能开销高于单格式录制。

## CMagic 自动录制命名

CMagic 兼容启用后，开演自动录制会使用当前默认录制模式，但会和手动录制分开保存。

默认路径：

```text
recordings/cmagic/<session>/<role>/<name>/
```

默认文件名前缀：

```text
cmagic-
```

例如 Replay Mod 模式下可能生成：

```text
recordings/cmagic/2026-07-10--21-00-00/majo/Dev_<uuid>/cmagic-2026-07-10--21-00-05.mcpr
```

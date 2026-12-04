## Why

启动后的首次通知请求失败时，Android 会把空结果当成已加载的历史。网络恢复后，旧消息可能作为新通知弹出。

## What Changes

- 前台轮询在首次成功读取通知后建立基线。
- 请求失败时维持已有状态，按原轮询间隔重试。

## Capabilities

### Modified Capabilities

- `android-session-interaction` 的前台通知初始化。

## Impact

涉及 Android 前台通知轮询。

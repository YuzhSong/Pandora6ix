## Why

旧会话的请求可能在新会话建立后才返回 401，导致新会话被清除。

## What Changes

- Web 在处理 401 前核对请求发出时的令牌。
- 旧会话的 401 按取消的请求处理。

## Capabilities

### Modified Capabilities

- `web-admin-shell` 的会话失效处理。

## Impact

涉及 Web API 客户端和会话回归测试。

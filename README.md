# JinkraLobby

所有子服统一的 /lobby 回大厅指令和进服提示。

## 要求

Paper 1.20 以上（Leaf、Purpur 等同系核心也可以），Java 17 以上，接在 Velocity 或 BungeeCord 代理后面。代理是 Velocity 时，`velocity.toml` 里的 `bungee-plugin-message-channel` 要是 `true`。

## 说明

每个子服都装一份：

- `/lobby` 或 `/hub` 回大厅。
- 进服时在聊天框显示提示，MiniMessage 格式，可以点击。装了 AuthMe 的服要登录后才显示。
- 有材质包的服可以等材质包装好再显示，装不上就送回大厅。材质包写在这里而不是 `server.properties`，就会等皮肤换好再弹窗，窗口不会被换肤关掉。

配置在 `plugins/JinkraLobby/config.yml`，改完执行 `/jlobby reload`，会顺便给自己看一遍。需要 `jinkralobby.admin` 权限，默认 OP 有。

| 项目 | 作用 |
| --- | --- |
| `lobby` | 大厅在代理里的名字 |
| `is-lobby` | 这个服自己是不是大厅 |
| `pack-url`、`pack-sha1`、`pack-prompt` | 必须装的材质包：下载地址、校验值、弹窗里的说明，不用就留空 |
| `wait-for-pack` | 等材质包装好再显示提示 |
| `welcome` | 提示的每一行 |

`示例` 文件夹里是大厅、创造服、Bingo、闯关图四种提示，可以照着改。

## 安装

从 [Releases](https://github.com/Jinkra/JinkraLobby/releases) 下载 `JinkraLobby.jar`，放进服务器的 `plugins` 文件夹，重启。

## 编译

需要 JDK 25 以上。把依赖放进 `libs` 文件夹：

- `libraries`：启动过一次的 Paper 或 Leaf 1.21.11 服务端生成的依赖文件夹，整个复制过来
- `SkinsRestorer.jar`

```powershell
powershell -ExecutionPolicy Bypass -File build.ps1 -Jdk "JDK 所在的文件夹"
```

成品是 `dist\JinkraLobby.jar`。

© Made by [Jinkra](https://jinkra.slatt.cn)

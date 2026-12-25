# 森罗物语：玩偶·玩家 (Kaleidoscope Doll Player)

用一块羊毛，把自己或朋友的 Minecraft 皮肤做成玩偶。你可以把它摆在家里、戴在头上，或用「玩偶定格片」留住此刻的皮肤。

这是 Minecraft Java 版的 **Fabric 扩展模组**，需要同时安装《森罗物语：玩偶》Fabric 移植版。

[下载玩家扩展](https://github.com/WM-wuming/Kaleidoscope-Doll-Player/releases) · [下载玩偶前置](https://github.com/WM-wuming/KaleidoscopeDoll-Refabricated-Fabric/releases) · [制作玩偶](#制作玩偶) · [从源码构建](#从源码构建) · [English](#english)

> [!IMPORTANT]
> 从旧版工坊模组迁移前，请先备份存档。旧模组 `kaleidoscope_doll_workshop` 的物品和方块不会自动转换为本扩展 `kaleidoscope_doll_player` 的内容。

## 安装

| Minecraft 版本 | 游戏运行所需 Java |
| --- | --- |
| 26.4.1、26.4、26.3、26.2、26.1.2、26.1 | 25 |
| 1.21.11、1.21.10、1.21.8、1.21.5、1.21.4、1.21.1、1.21、1.20.6 | 21 |
| 1.20.4、1.20.2、1.20.1 | 17 |

1. 为你的 Minecraft 版本安装 [Fabric Loader](https://fabricmc.net/use/installer/) `0.20.1` 或更高版本。
2. 下载下表中的两个模组，以及 [Fabric API](https://modrinth.com/mod/fabric-api)、[GeckoLib](https://modrinth.com/mod/geckolib) 和 [Forge Config API Port](https://modrinth.com/mod/forge-config-api-port)。所有文件都要选择与游戏版本匹配的 **Fabric** 版。
3. 把这 5 个 JAR 放入游戏实例的 `mods/` 目录。多人游戏时，客户端和服务端都要安装。

| 必装模组 | Minecraft 26.4.1 文件名示例 |
| --- | --- |
| [森罗物语：玩偶·玩家（本扩展）](https://github.com/WM-wuming/Kaleidoscope-Doll-Player/releases) | `kaleidoscope_doll_player-1.0.10-fabric+mc26.4.1.jar` |
| [森罗物语：玩偶（前置）](https://github.com/WM-wuming/KaleidoscopeDoll-Refabricated-Fabric/releases) `1.4.10-fabric` 或更高版本 | `kaleidoscopedoll-26.4.1-fabric-1.4.10-fabric.jar` |

在扩展的 Releases 页面展开预发布版的 **Assets**，选择与游戏版本完全一致的文件。以 `-sources.jar` 结尾的是源码包，不要放入 `mods/`。

## 制作玩偶

打开前置模组的**电脑**（`kaleidoscope_doll:computer`），把羊毛放进输入槽，在搜索框选择一种输入方式：

| 搜索框内容 | 使用的皮肤 | 之后会更新吗？ |
| --- | --- | --- |
| 留空 | 按你当前的玩家名查询 | 会，定格后停止 |
| 玩家名 | 优先查询 Minecraft 正版账户，查无此人时再查 LittleSkin | 会，定格后停止 |
| HTTP(S) 图片直链 | 将 PNG 图片保存在玩偶中，不依赖原链接 | 不会，制作时已定格 |

点击 **✔** 消耗 1 块羊毛，制作 1 只玩偶。按住 **Shift** 点击 **✔**，会用完输入槽里的全部羊毛。

**放置与互动：** 手持玩偶，潜行并右键方块即可放置。手持玩偶右键空气，或空手右键已摆放的玩偶，可以捏一捏它。也可以直接把玩偶放进头部装备栏。

### 定格皮肤

用玩家名制作的普通玩偶放在物品栏中或作为方块摆放时，会定期检查皮肤更新。想保留当前造型，先等皮肤加载完成，再用 **1 张纸 + 1 枚紫水晶碎片** 无序合成 **1 张玩偶定格片**。

- **已摆放的玩偶：** 手持定格片，右键玩家玩偶方块或可骑乘的玩家玩偶实体。
- **物品栏中的玩偶：** 用光标拿起定格片，右键自己物品栏中的玩家玩偶。对一组玩偶操作时，每次只定格其中 1 只。

保存期间请不要移动玩偶或定格片。成功后，物品提示会显示「皮肤已定格」。生存模式下，只有保存成功才会消耗定格片。

### 衍生玩法

以下玩法都会保留玩家皮肤，包括已定格的皮肤。

| 想要的效果 | 做法 |
| --- | --- |
| 功能玩偶 | 将玩家玩偶与不死图腾、雪球、鸡蛋、末影珍珠或风弹中的任意一种合成 |
| 可骑乘玩偶 | 将玩家玩偶与黏液球合成 |
| 戴头盔的同时佩戴玩偶 | 在铁砧左槽放头盔、右槽放玩家玩偶，消耗 1 级经验 |

`1.20.1`、`1.20.2` 和 `1.20.4` 没有风弹玩偶配方。[JEI](https://modrinth.com/mod/jei) 为可选模组；本扩展的 JEI 配方集成仅适用于表中的 `1.21.10`、`1.21.11` 和 `26.x` 版本。

## 常见问题

### 找不到工坊电脑或生成按钮？

本扩展不再提供独立的工坊电脑。请打开前置模组的电脑，检查界面上是否有 **✔**。如果没有，请确认客户端已加载本扩展，而不只是前置模组。

### 为什么没有使用 LittleSkin 皮肤？

只有正版接口明确返回「玩家不存在」时才会查询 LittleSkin。同名正版账户优先，网络超时也不会触发切换。玩家名只能包含 1 至 16 个英文字母、数字或下划线。LittleSkin 和 PNG 直链都使用经典手臂模型。

### 为什么 PNG 链接加载失败？

链接必须直接返回 `64×64` 或 `64×32` 的 PNG 图片，不能是预览网页或重定向链接。下载文件不能超过 256 KiB，转换后的 PNG 不能超过 17,000 字节。下载完成前请保持电脑界面打开。

## 从源码构建

使用 **JDK 25** 运行 Gradle，并准备与目标 Minecraft 版本匹配的 Kaleidoscope Doll `1.4.10-fabric` JAR。仓库不包含前置 JAR。以下示例构建默认版本 `26.4.1` 并运行世界测试，请将路径换成本地前置文件的位置。

```powershell
.\gradlew.bat build runGameTest "-PminecraftTarget=26.4.1" "-PlocalDollDependency=C:/mods/kaleidoscopedoll-26.4.1-fabric-1.4.10-fabric.jar"
```

```bash
./gradlew build runGameTest -PminecraftTarget=26.4.1 \
  "-PlocalDollDependency=$HOME/mods/kaleidoscopedoll-26.4.1-fabric-1.4.10-fabric.jar"
```

- **切换版本：** 同时修改 `-PminecraftTarget` 和前置 JAR 路径。旧版还需安装上表对应的 JDK 21 或 17。若 Gradle 未检测到工具链，将 `DOLL_GAME_JDK` 设为该 JDK 的目录，并传入 `-Porg.gradle.java.installations.fromEnv=DOLL_GAME_JDK`。
- **构建产物：** 默认版本位于 `build/libs/`，其他版本位于 `build/minecraft-<版本>/libs/`。

<details>
<summary>GitHub Actions 构建与发布规则</summary>

[Build Fabric mod](https://github.com/WM-wuming/Kaleidoscope-Doll-Player/actions/workflows/build.yml) 在推送到 `fabric`、向该分支发起 PR 或手动触发时运行。CI 从[前置仓库](https://github.com/WM-wuming/KaleidoscopeDoll-Refabricated-Fabric)检出[工作流](.github/workflows/build.yml)指定的提交，逐版本构建前置和本扩展，再运行世界测试。

主仓库 `fabric` 分支的推送或手动构建在全部版本通过后自动发布预发布版。标题为模组版本号，标签为 `build-<提交短 SHA>`，同一提交不重复发布。PR 只生成 Actions Artifacts。每个版本包含扩展 JAR 和源码 JAR，不含前置。

</details>

## 署名与许可

本扩展是 **Li Suchen** 的 [Kaleidoscope Doll Workshop](https://github.com/lisuchen118/Kaleidoscope-Doll-Workshop/tree/1.20.1-fabric) 的非官方 Fabric 移植与扩展，基于提交 [`086c300`](https://github.com/lisuchen118/Kaleidoscope-Doll-Workshop/commit/086c300b8f17e46516c9da6bad3ba9274154a2b6)。按正版玩家名制作玩偶、头部佩戴和捏玩偶的音效均继承自原项目。

代码采用 [GPL-3.0-only](LICENSE)。原项目经 **药水棒冰（ysbb）** 许可使用了部分《森罗物语：玩偶》的贴图、模型和音效。这些素材的版权归原权利人所有，不适用 GPL；未经许可不得提取、再分发或用于其他项目。

## English

**Kaleidoscope Doll Player** is an unofficial Fabric port and extension of Li Suchen's *Kaleidoscope Doll Workshop*. It adds player-skin dolls to **Kaleidoscope Doll Refabricated**.

**Install:** Check the [Minecraft and Java version table](#安装). Use Fabric Loader `0.20.1` or newer. Install [this add-on](https://github.com/WM-wuming/Kaleidoscope-Doll-Player/releases), [the base mod](https://github.com/WM-wuming/KaleidoscopeDoll-Refabricated-Fabric/releases) `1.4.10-fabric` or newer, Fabric API, GeckoLib and Forge Config API Port on both client and server. Pick the Fabric JARs for your exact game version, not the `-sources.jar` files.

**Make a doll:** Put wool in the base mod's computer. Leave the search field blank for your own player name, enter another player's name, or paste a direct HTTP(S) link to a `64×64` or `64×32` PNG without redirects. Click **✔** to make one doll or Shift-click to use all the wool in the slot. Sneak and right-click a block to place the doll.

**Choose a skin:** Minecraft accounts take priority. LittleSkin is queried only when the official service confirms that the name does not exist. LittleSkin and direct PNGs use classic arms. A direct PNG is saved **inside the doll**, so the original link can go offline.

**Keep a skin:** Name-based dolls refresh periodically in your inventory or as placed blocks. Craft a **Doll Snapshot** with one paper and one amethyst shard in any arrangement. Use it on a placed doll or rideable doll, or pick up the snapshot with your cursor and right-click a doll in your inventory. Functional, rideable and helmet-mounted variants retain the skin.

**Compatibility:** JEI integration is available on the listed `1.21.10`, `1.21.11` and `26.x` versions. Wind charge dolls are unavailable on `1.20.1`, `1.20.2` and `1.20.4`. Back up your world before upgrading: items and blocks from `kaleidoscope_doll_workshop` do not migrate automatically.

Code: [GPL-3.0-only](LICENSE). Borrowed textures, models and sounds are excluded from the GPL and remain the property of their respective rights holders.

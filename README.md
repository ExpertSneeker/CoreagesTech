# 远古科技 0.1.0

远古之心自研的 Slimefun 中文分支附属。指南分组为“远古科技”，使用 ExpertSneeker 的皮肤头作为图标。首件物品为远古扳手。图标固定使用 2026-11-30 在 Mojang 核对的公开纹理，服务器启动时无需查询账号。

## 构建

在本工作区用 JDK 25 执行：

```sh
./prepare-libs.sh
./mvnw -B clean package
```

产物为 `target/CoreagesTech-0.1.0.jar`。编译依赖取自 `临时/测试服/Networks方案评估-20261122.6r0o9dzc/srv` 下的 Paper 26.3-245 运行库和 `plugins/Slimefun.jar`。所有依赖均仅在编译时使用，SHA-256 见 `libs.sha256`。Slimefun 的 SHA-256 为 `901da7ce251e7bc491333510c3ffb9c1a82105342eb864c6fab02bad6580f0b2`。需求把这个哈希列在 fix2 文件名下，该文件内 plugin.yml 的版本为 `c111c35-coreages.20261115.collector-Beta`；复现构建按哈希选取。

## 使用

在增强型工作台用 Slimefun 铜锭和钢锭合成。第一行中间放铜锭，第二行中间放钢锭、右侧放铜锭，第三行左侧放钢锭。研究默认消耗 10 级经验。

主手持扳手左键有 Slimefun 数据的方块。符合条件时插件只在 BlockDamageEvent 设置瞬间挖掘，后续交由 Paper、Slimefun 和保护插件处理。玩家退出会清除内存冷却。烈焰棒材质额外拦截熔炉燃料消耗。

## 配置

- `wrench.cooldown-ms` 为正整数，默认 200。黑名单、冷却和潜行筛选会安静地跳过加速。
- `wrench.blacklist` 填 Slimefun 方块 ID，默认空。`only-heads`、`require-sneak` 默认关闭。
- `wrench.id` 默认 `COREAGES_WRENCH`，物品发放后应保留该 ID。`name`、`lore` 接受 & 颜色格式。
- `material` 默认 `BLAZE_ROD`，也支持 `STICK`、`BRICK`、`PRISMARINE_SHARD`。
- Slimefun 的 `Items.yml` 可以独立关闭该物品。`Researches.yml` 的 `coreagestech.wrench.cost` 控制研究费用。配方变更需要重新构建。

本轮分支为 `feat/wrench`。验收范围及测试限制见运维主仓库的 2026-11-29 远古科技扳手测试记录。

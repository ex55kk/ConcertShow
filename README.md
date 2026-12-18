<h1 align="center"><img src="docs/header.svg" alt="ConcertShow · 演唱会总控" width="100%"></h1>

**[下载插件](https://github.com/ex55kk/ConcertShow/releases/download/v1.0.0/ConcertShow-1.0.0.jar)**　·　[现场口令](#主持人手卡)　·　[全部命令](#全部命令)　·　[舞台配置](src/main/resources/config.yml)　·　[测试报告](TEST-REPORT.md)

《稻香》唱到最后一句，先别急着放烟花。等观众投完票，主持人点「结束节目」并确认。平均分够了，台左的苦力怕脸和台右的星形烟花一起升空。

ConcertShow 管节目单、观众评分和谢幕特效。**什么时候开票、什么时候收场，主持人说了算。** 唱歌、语音和伴奏需要另外安排。服务端用 Paper 26.2 和 Java 25，观众用原版客户端即可，不需要资源包或前置插件。

## 主持人手卡

舞台和歌曲都设好以后，演出时常用的就这几条。

| 现场 | 在游戏里输入 |
| --- | --- |
| 看节目单，叫下一组歌手上台 | `/concert gui` |
| 歌手就位，开始这一场 | `/concert play "稻香"` |
| 邀请观众打分 | `/concert vote start optional` |
| 看还有多少人没投 | `/concert vote status` |
| 歌曲结束，结算本场 | `/concert end`，30 秒内输入 `/concert confirm` |
| 回看每个人的打分 | `/concert history` |

> [!TIP]
> 第一次联排建议用非强制评分。强制模式下，有评分权限的歌手和管理员也要投票。有人掉线迟迟没回来，可以用 `/concert end force` 并确认，只计算收到的有效票。

## 第一次联排

### 开服与布置舞台

1. 从 [Releases](https://github.com/ex55kk/ConcertShow/releases) 下载 `ConcertShow-1.0.0.jar`，或在本地构建后从 `build/libs/` 取出 JAR。停服后放入服务端的 `plugins/`。升级时先备份整个 `plugins/ConcertShow/`，移走同名旧版 JAR。
2. 用 Java 25 启动 Paper 26.2。确认控制台出现“演唱会管理已启用”。以 OP 身份进服，输入 `/concert gui` 或 `/concert panel`。
3. 站在预定舞台中央，面向观众，点「舞台管理 → 设为我的位置」。该点保存世界、坐标与朝向。节目开始时歌手自行上台。
4. 分别站到舞台左右的露天位置，点「烟花管理 → 在脚下添加发射点」，在聊天栏输入 `left` 或 `right`。点击对应图标设置形状、数量、间隔和飞行等级。先做单点测试，再用总控的「烟花测试」联排。

### 排节目和开票

1. 在「歌曲管理 → 添加歌曲」依次发送歌名和歌手列表。多人用逗号分隔。进入详情调整顺序、指定下一首。通过「音效管理」试听成功与失败音效，在「合格分数设置」核对合格线。
2. 选择「开始节目」，点击歌曲开始。也可在歌曲详情里选择「立即开始」。任一时刻仅允许一个节目进行。演出中可在主界面或「当前节目详情」查看歌手和实时均分。
3. 演唱开始后或即将结束时，点「非强制评分」或「强制评分」。前者在聊天栏提供 11 个可点分数，后者向有权限的在线玩家打开评分界面。管理员若有评分权限，也需先提交再回总控。
4. 在「评分监控」查看已评、未评、平均、最高、最低及个人提交时间。未投票者不会按 0 分计算。强制模式下如有人离线，可等待重连或选择「强制结束」。

### 谢幕和下一首

点「结束节目」并确认。默认合格线是 **6 分**，没投票的人不记零分。

| 有效票举例 | 均分 | 默认效果 |
| --- | ---: | --- |
| 8 分、4 分 | 6.00 | 刚好合格。已启用的发射点放烟花，舞台播放成功音效，喷出钻石、绿宝石和金锭 |
| 2 分、4 分 | 3.00 | 播放失败音效，喷出名为 **Shit!** 的可可豆 |
| 无人打分 | — | 只记入历史，不触发成功或失败特效 |

特效物品不能拾取，默认 100 游戏刻后清理。「下一首节目」打开预选歌曲或清单里的下一首，歌手就位后点「立即开始」。返场再唱同一首也会单独记分。

<details>
<summary><strong>用命令布置舞台、设置左右烟花并连演两首歌</strong></summary>

在对应位置分段执行。示例用两位歌手与两个独立发射点，第二场可改用强制评分。

```text
/concert stage set
```

走到左侧发射点。

```text
/concert firework point add left
/concert firework point type left CREEPER
/concert firework point amount left 20
/concert firework point interval left 0.5
/concert firework point power left 2
```

走到右侧发射点。

```text
/concert firework point add right
/concert firework point type right STAR
/concert firework point amount right 30
/concert firework point interval right 0.2
/concert firework test
/concert song add "稻香" "张三,李四"
/concert song add "夜空中 最亮的星" "王五"
/concert play "稻香"
/concert vote start optional
```

给观众留出投票时间，待演唱结束后执行。

```text
/concert vote status
/concert end
/concert confirm
/concert play "夜空中 最亮的星"
/concert vote start forced
```

全员提交后再用 `/concert end` 并确认。若仍有人缺席，请使用 `/concert end force` 并确认。最后用 `/concert history` 回顾。

</details>

## 权限和确认

| 权限 | 默认 | 范围 |
| --- | --- | --- |
| `concert.admin` | OP | 总控、节目、舞台、烟花、音效、规则、监控、历史和结算 |
| `concert.vote` | 所有玩家 | 参加当前场次的非强制或强制评分 |
| `concert.correct` | OP | 同时持有管理权限时才能修正本场已提交分数，保留审计记录 |

普通玩家只能查看帮助和参与评分。可通过权限插件将管理权与修正权分别授予工作人员。控制台可执行不需要玩家位置、声音试听和打开界面的管理命令。请直接在游戏内执行位置设置、传送、试听和 GUI 操作。

结束节目、移除舞台、删除歌曲、删除发射点均需二次确认。命令发起后，30 秒内点聊天里的「确认」或输入 `/concert confirm`。每名操作者只有一个待确认操作，旧按钮绑定旧操作。其他管理员改变节目或配置后，旧确认失效。GUI 在确认页点击绿色方块执行，点红色方块返回。

<details>
<summary><strong>总控面板、聊天输入和翻页操作</strong></summary>

- 总控共 54 格。第一行显示状态，第二、三行是节目和舞台操作，第四、五行包括前后节目、详情、规则、合格线、坐标、刷新与关闭。结算后保留上场摘要，下一场开始时切换。
- 仅普通左键触发按钮。Shift、双击、快捷栏交换、丢弃、拖动及副手交换会被拦截。确认前关闭界面会取消该次按钮操作。
- 歌曲、发射点、音效库、历史及修正记录每页 45 项。监控每页 36 名观众，保留第一行状态。底行箭头负责翻页与返回。固定界面各一页。
- 文字和数字设置会关闭菜单并提示输入。90 秒内直接发一条聊天消息，不用加命令前缀或引号。插件会拦截这次输入。输入“取消”返回。超时后聊天恢复正常。若同时有其他插件管理聊天，联排时检查是否有冲突。
- 「烟花形状」读取 `FireworkEffect.Type.values()`。小球 BALL、大球 BALL_LARGE、星形 STAR、苦力怕脸 CREEPER、爆裂 BURST 使用不同图标。选择立即保存。单点测试允许测试停用的点，总测试和节目特效只使用已启用的点。
- 音效库可按名称片段搜索，点击结果会保存并试听。两种结果单独设置和恢复默认值。音效名称使用原生注册表键。玩家客户端需开启主音量。
- 监控页用头颅图标列出已评和未评玩家。查看详情可见 UUID、分数、提交时间和修正记录。获得修正权限后可以通过独立按钮输入新分数并确认。已结束场次只读。

</details>

## 全部命令

[节目和投票](#节目和投票)　·　[烟花](#烟花发射点)　·　[音效](#音效设置)　·　[备份与恢复](#配置备份与恢复)

以下命令均以 `/concert ` 开头。尖括号表示必填，方括号表示可选。带空格的歌名用英文双引号包裹，内部双引号写成 `\"`，反斜线写成 `\\`。支持中文、英文、空格、标点和特殊字符。歌名区分大小写，首尾空格会去除。歌手可用英文逗号、中文逗号或顿号分隔，同名去重。所有分支提供上下文 Tab 补全，自由文字由操作者填写。

### 节目和投票

| 命令 | 功能 |
| --- | --- |
| `help` | 按权限显示帮助 |
| `gui`、`panel` | 打开总控 |
| `confirm` | 确认最后一次仍有效的待确认操作 |
| `stage set`、`stage info` | 保存当前站位与朝向、查看坐标 |
| `stage teleport`、`stage remove` | 手动传送、移除中心点 |
| `song add <歌名> <歌手列表>` | 添加到清单末尾 |
| `song list`、`song info <歌名>` | 查看全部节目、查询详情 |
| `song rename <歌名> <新歌名>` | 改名，要求歌名唯一 |
| `song singer <歌名> <歌手列表>` | 替换整组歌手 |
| `song order <歌名> <序号>` | 移动到指定顺序，首位为 1 |
| `song next <歌名>` | 预选下一首，在该曲开始后清除预选 |
| `song remove <歌名>` | 删除歌曲，保留历史。进行中的节目禁止编辑或删除 |
| `play <歌名>`、`current` | 开始指定场次、查询当前节目 |
| `vote start [optional/forced]` | 选择非强制或强制模式，省略参数使用默认模式。每场仅开启一次 |
| `vote status` | 查询模式、人数和分数统计 |
| `vote submit <0～10>` | 玩家提交一次整数分。聊天按钮额外带场次编号，过期按钮会被拒绝 |
| `vote correct <玩家名或UUID> <新分数>` | 双权限管理员修正本场有效票，记录操作者、前后分值与时间 |
| `rule mode <optional/forced>` | 更改默认模式，已开启的评分保持原模式 |
| `rule threshold <分数>` | 修改合格线，结算时生效 |
| `end`、`end force` | 正常或强制结束节目，均须确认 |
| `history` | 游戏内打开历史页，控制台列出历史摘要 |

### 烟花发射点

| 烟花命令 | 功能 |
| --- | --- |
| `firework point add <ID>` | 在当前位置创建，ID 用 1～48 个汉字、字母、数字、下划线或短横线 |
| `firework point list`、`firework point info <ID>` | 查看列表或详情 |
| `firework point move <ID>`、`firework point teleport <ID>` | 移到脚下、传送至发射点 |
| `firework point gui <ID>`、`firework point type <ID> <类型>` | 打开形状选择、直接设置形状 |
| `firework point amount <ID> <数量>` | 1～500，默认 20 |
| `firework point interval <ID> <秒>` | 0.05～60，四舍五入到最近的游戏刻，默认 0.5 |
| `firework point power <ID> <等级>` | 原生飞行等级 0～255，推荐 1～3，默认 2 |
| `firework point enabled <ID> <on/off>` | 开启或停用，默认开启 |
| `firework point test <ID>`、`firework test` | 单点测试、测试全部可用且开启的发射点 |
| `firework point remove <ID>` | 删除指定发射点 |

### 音效设置

| 音效命令 | 功能 |
| --- | --- |
| `sound set <结果> <音效键>` | success 表示合格，failure 表示不合格。示例 `/concert sound set failure minecraft:entity.villager.no` |
| `sound volume <结果> <音量>` | 设置音量 |
| `sound pitch <结果> <音调>` | 设置音调 |
| `sound test <结果>` | 仅操作者试听 |
| `sound reset <结果>` | 还原该结果的音效键、音量和音调 |

音效支持完整键、去掉 `minecraft:` 的键或能唯一匹配到注册表键的下划线形式，如 `UI_TOAST_CHALLENGE_COMPLETE`。Tab 根据输入过滤，最多显示 100 项，可继续输入缩小范围。

## 评分和特效细则

- 开启时纳入所有具有评分权限的在线玩家，包括歌手和管理员。中途加入且有权限的玩家可参加。掉线保留人数与投票，重新加入后未评者继续收到提示。拒绝重复投票、过期按钮和越界分数。
- 强制模式下未评者关闭评分页后下一游戏刻重新打开。已投票玩家正常关闭。强制结束会忽略缺席者。未开启评分也可正常结束，按零票存档。
- 按实际分数总和与合格线乘有效人数比较，显示的平均值四舍五入保留两位。历史中保存该场合格线。每次修正保留原提交时间。

<details>
<summary><strong>烟花、跨世界音效和物品清理</strong></summary>

- 每个发射点在同一游戏刻开始，按独立快照计时。改动对下一次发射生效。使用原生烟花实体并拦截演出烟花伤害。请在露天预留空间，极高的飞行等级可能超出视野。避免反复叠加大批量测试。
- 未设置舞台或世界尚未加载时，保留配置并跳过依赖舞台的音效和喷射。可用的独立发射点仍会工作。无可用发射点时仍执行已配置的舞台效果。已跳过的特效不在世界载入时补播。
- 同世界向听者发送舞台坐标的音效。超出常规衰减距离时，沿舞台方向就近补声。跨世界在听者处播放。音量为 0、客户端静音或特定音效的衰减特性会影响听感。
- 喷射物采用真实掉落实体，带插件标记，阻止玩家、生物、漏斗拾取以及掉落物合并。它们不随区块存档。100 游戏刻在 20 TPS 时约 5 秒，服务器低 TPS 时实际时间会延长。

</details>

## 配置、备份与恢复

首次启动在 `plugins/ConcertShow/` 自动创建文件。配置模板见 [config.yml](src/main/resources/config.yml)。命令和面板改动立即生效。手动修改前请停服并备份，修改后重新启动。

| config.yml 字段 | 默认值 | 说明 |
| --- | --- | --- |
| `pass-score` | 6.0 | 0～10，包含等于合格线的情况 |
| `default-mode` | optional | optional 或 forced |
| `effects.diamond`、`effects.emerald`、`effects.gold` | 各 30 | 每类 0～500 个 |
| `effects.cocoa` | 80 | 0～500 个 |
| `effects.lifetime-ticks` | 100 | 1～1200 游戏刻 |
| `effects.upward`、`effects.horizontal` | 0.85、0.45 | 向上和水平速度基数，各 0.01～3，实际速度随机 |
| `sounds.success.key` | minecraft:ui.toast.challenge_complete | 原生成就音效 |
| `sounds.failure.key` | minecraft:entity.villager.no | 原生村民拒绝音效 |
| `sounds.success.volume`、`sounds.failure.volume` | 1.0 | 0～10，0 静音 |
| `sounds.success.pitch`、`sounds.failure.pitch` | 1.0 | 0.5～2 |

<details>
<summary><strong>show.json 里保存了什么，重启后会不会重复结算</strong></summary>

为使节目结束、清空当前状态和写入历史同时提交，运行数据集中在 UTF-8 的 `show.json`。其中 `stage` 保存舞台，`points` 保存发射点，`songs` 保存有序清单，`next` 保存预选节目，`current` 保存进行中场次，`history` 保存已结算场次和评分审计。空的可选字段会省略。每场的 `audience`、`votes`、`changes` 分别是观众、评分和修正记录，时间为 Unix 毫秒。界面按服务器时区显示。请限制数据文件与备份的读取权限。

写入采用同目录临时文件和替换，保留上一次版本的 `.bak`。同一游戏刻的观众输入合并写入，正常停服会刷盘。突然断电可能损失最后一刻未写入的投票。管理操作直接保存。先保存结算状态再发特效，重启恢复未结束场次，已结束场次不重播。若恰在落盘后中断，余下特效将跳过。历史长期保留，数据量特别大时建议联排测量磁盘写入与服务器负载。

</details>

遇到配置或数据损坏，插件会停止加载并保留原文件。停服后复制整个目录留底，检查错误字段或用核对过的 `.bak` 副本恢复对应文件，再启动。备份可能处于上一场结算前，请先核对历史与当前节目，避免手动重复结算。

<details>
<summary><strong>源码结构和构建步骤 · Paper 26.2 build 119</strong></summary>

需要完整 JDK 25。项目自带 Gradle 9.6.1 Wrapper。首次联网构建会下载 Gradle、Paper API 和测试依赖。

```powershell
.\gradlew.bat clean build
```

Linux 或 macOS 可用 `sh gradlew clean build`。产物在 `build/libs/ConcertShow-1.0.0.jar`，单元测试结果在 `build/reports/tests/test/index.html`。实测范围见 [测试报告](TEST-REPORT.md)。

- `ConcertShow` 负责生命周期、事件、评分入口和单个周期调度器。
- `Show` 负责节目、场次、发射点和结算，`Store` 与 `Settings` 负责持久化。
- `Commands` 与 `Args` 提供命令、权限、确认与补全。GUI 按钮直接调用相同的操作入口。
- `InterfaceBase` 与 `Menus` 负责菜单、输入、分页和防止物品移动，`Effects` 负责实体和声音。

版本依据可查阅 [Paper 项目配置](https://docs.papermc.io/paper/dev/project-setup/)、[Java 要求](https://docs.papermc.io/paper/getting-started/)、[26.2 烟花形状](https://jd.papermc.io/paper/26.2/org/bukkit/FireworkEffect.Type.html)、[烟花实体](https://jd.papermc.io/paper/26.2/org/bukkit/entity/Firework.html)与[音效注册表](https://jd.papermc.io/paper/26.2/org/bukkit/Registry.html)。

</details>

[版本说明](https://github.com/ex55kk/ConcertShow/releases/tag/v1.0.0)　·　[服务端实测记录](TEST-REPORT.md)

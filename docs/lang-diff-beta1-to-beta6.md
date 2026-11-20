# 语言文件对比：1.0.5-beta.1 → 1.0.5-beta.6

- 旧版：`D:\Desktop\[1.21.11][Malilib] X-Tweak-1.0.5-beta.1.jar` 内 `assets/xtweak/lang/zh_cn.json`
- 新版：fabric\src\main\resources\assets\xtweak\lang\zh_cn.json（仓库内唯一权威语言文件）

统计：新增 259 条，修改 3 条，删除 140 条。

## 修改（重点审核）

| 键 | beta.1 | beta.6 |
|---|---|---|
| `xtweak.config.comment.mixinSelfCheck` | 读取本模组的Mixin配置,检查每个Mixin类文件是否存在、refmap是否完整、配置是否已注册；只依赖类加载器和Mixin,不依赖Minecraft版本,结果写入日志并在聊天栏提示 | 读取本模组的Mixin配置,检查每个Mixin类文件是否存在、refmap是否完整、配置是否已注册；只依赖类加载器和Mixin,不依赖Minecraft版本,结果只写入日志 |
| `xtweak.config.comment.searchBackpack` | 需要用的物品不在快捷栏时,自动从主背包换进快捷栏或副手 | 需要用的物品不在快捷栏时，自动从主背包换进快捷栏或副手；关掉后仍可用潜影盒取物（如果开启） |
| `xtweak.screen.profiles.saveCurrent` | 保存当前配置 | 导出配置 |

## 新增

| 键 | beta.6 |
|---|---|
| `xtweak.config.button.plugins` | 打开插件管理器 |
| `xtweak.config.comment.cameraDistance` | 第三人称相机不再被方块挡住而贴到角色身上,可穿透方块保持设定距离;按住热键滚动滚轮可调整 |
| `xtweak.config.comment.cameraDistanceScroll` | 开启后按住热键滚动滚轮调整相机距离 |
| `xtweak.config.comment.cameraDistanceScrollHotkey` | 按住此键滚动滚轮才调整相机距离,默认 Left Alt |
| `xtweak.config.comment.cameraDistanceScrollStep` | 滚轮每格改变的距离(格),范围0.1~3,默认0.5 |
| `xtweak.config.comment.cameraDistanceThroughBlocks` | 开启后第三人称相机无视方块碰撞,始终与角色保持设定距离 |
| `xtweak.config.comment.cameraDistanceValue` | 第三人称相机与角色保持的距离(格),范围0~1024,默认4 |
| `xtweak.config.comment.editMode` | 编辑模式：可拖动功能和顶部分类；右键功能名可隐藏/重命名；ESC 或热键退出；正常控件交互会被屏蔽 |
| `xtweak.config.comment.editModeAllMalilib` | 其他模组的 malilib 配置界面也启用编辑模式：拖动排序、右键改名/改 Tooltip/隐藏；只改 X-Tweak 自己保存的显示数据，不改对方文件 |
| `xtweak.config.comment.fireOverlay` | 着火时屏幕火焰的高度和透明度 |
| `xtweak.config.comment.fireOverlayHeight` | 1.0 = 原版位置；越大整片火焰越往上平移,不会拉伸变形 |
| `xtweak.config.comment.fireOverlayOpacity` | 0.0 = 完全透明；原版约为 0.9 |
| `xtweak.config.comment.globalItemSupply` | 统一决定自动功能从哪里取物：主背包、潜影盒；关掉总开关后只认快捷栏/副手。 |
| `xtweak.config.comment.itemScrollerCreativeCompat` | 创造模式背包里把鼠标放在物品上按 Ctrl+Shift+Q 时,也会丢弃所有同类物品[需要安装 ItemScroller] |
| `xtweak.config.comment.lpctoolsQuickShulker` | 让 LPCTools 的填充助手/流体清理等自动补货支持潜影盒取物；投影打印机、Hana 版打印机、BetterShulkerHUD 的快捷取物也走同一 QuickShulker 容器路径。需要 LPCTools + QuickShulker。 |
| `xtweak.config.comment.malilibConfigFavorites` | 每个配置行右侧显示 ★ 按钮，点亮的配置项稳定置顶；配置界面按钮行可切换只看收藏；关闭后收藏按钮与排序都不再生效 |
| `xtweak.config.comment.malilibDragScroll` | 在 malilib 列表的空白处按住左键上下拖动来滚动列表 |
| `xtweak.config.comment.malilibSearchEnhance` | 搜索配置时同时匹配自定义显示名与自定义 Tooltip，便于按自己的叫法查找 |
| `xtweak.config.comment.malilibSmoothScroll` | malilib 系界面滚动相关修改的总开关；子设置里包含平滑滚动（可单独关闭）、平滑程度、拖动滚动；关掉总开关则全部恢复原版 |
| `xtweak.config.comment.malilibSmoothScrollEnabled` | 关闭后滚动恢复原版直接跳变，但其它 Malilib 修改仍生效 |
| `xtweak.config.comment.malilibSmoothScrollSmoothness` | 0 为立即滚动；数值越大越柔和、但到位越慢（默认 0.6） |
| `xtweak.config.comment.moveRuleNoBerrySlowdown` | 穿过甜浆果丛时不再被粘滞速度拖慢,扎伤仍保留 |
| `xtweak.config.comment.openPluginManager` | 打开插件管理器：查看已安装插件、启用或禁用插件、重新扫描热加载插件目录 |
| `xtweak.config.comment.overlayModify` | 覆盖层修改总开关;关闭后下面的埋入方块、火焰、南瓜覆盖层修改全部不生效 |
| `xtweak.config.comment.plugins` | 插件管理器 —— 查看已安装插件、启用/禁用、排序；把插件 jar 拖进窗口即可添加或更新 |
| `xtweak.config.comment.pumpkinOverlay` | 戴着雕刻南瓜时屏幕遮罩的透明度 |
| `xtweak.config.comment.pumpkinOverlayOpacity` | 0.0 = 完全透明；1.0 = 原版南瓜头遮罩 |
| `xtweak.config.comment.showHiddenOptions` | 打开后,被隐藏的配置项会以灰色显示,可以右键恢复;关闭时完全隐藏 |
| `xtweak.config.comment.shulkerExtract` | 背包里没有目标物品时自动打开潜影盒取物；一盒空了自动换下一盒。需要 QuickShulker。 |
| `xtweak.config.comment.shulkerPreSupplyMode` | 手动切换：使用右边的固定数值；动态切换：根据实际消耗速度在 32~576 之间自动调整，消耗越快阈值越高。 |
| `xtweak.config.comment.shulkerPreSupplyThreshold` | 手动模式下的固定预填充阈值，范围 1~576；动态模式下由消耗速度自动决定，此项不生效。阈值高于 64 时一次会按阈值连续取多组。 |
| `xtweak.config.name.cameraDistance` | 人称相机修改 |
| `xtweak.config.name.cameraDistanceScroll` | 滚轮调整距离 |
| `xtweak.config.name.cameraDistanceScrollHotkey` | 滚轮调整热键 |
| `xtweak.config.name.cameraDistanceScrollStep` | 滚轮调整步长 |
| `xtweak.config.name.cameraDistanceThroughBlocks` | 穿透方块相机 |
| `xtweak.config.name.cameraDistanceValue` | 相机距离 |
| `xtweak.config.name.editMode` | 编辑模式 |
| `xtweak.config.name.editModeAllMalilib` | 应用到所有Malilib界面 |
| `xtweak.config.name.fireOverlay` | 火焰覆盖层 |
| `xtweak.config.name.fireOverlayHeight` | 覆盖层高度 |
| `xtweak.config.name.fireOverlayOpacity` | 覆盖层透明度 |
| `xtweak.config.name.globalItemSupply` | 全局取物设置 |
| `xtweak.config.name.itemScrollerCreativeCompat` | ItemScroller创造兼容 |
| `xtweak.config.name.lpctoolsQuickShulker` | LPCTools快捷潜影盒取物兼容 |
| `xtweak.config.name.malilibConfigFavorites` | 配置项收藏夹 |
| `xtweak.config.name.malilibDragScroll` | 拖动滚动 |
| `xtweak.config.name.malilibSearchEnhance` | 搜索增强 |
| `xtweak.config.name.malilibSmoothScroll` | Malilib修改 |
| `xtweak.config.name.malilibSmoothScrollEnabled` | 平滑滚动 |
| `xtweak.config.name.malilibSmoothScrollSmoothness` | 平滑程度 |
| `xtweak.config.name.moveRuleNoBerrySlowdown` | 禁用浆果减速功能 |
| `xtweak.config.name.openPluginManager` | 插件管理器 |
| `xtweak.config.name.overlayModify` | 覆盖层修改 |
| `xtweak.config.name.plugins` | 插件管理器 |
| `xtweak.config.name.pumpkinOverlay` | 南瓜覆盖层 |
| `xtweak.config.name.pumpkinOverlayOpacity` | 覆盖层透明度 |
| `xtweak.config.name.showHiddenOptions` | 显示隐藏选项 |
| `xtweak.config.name.shulkerExtract` | 潜影盒内取物 |
| `xtweak.config.name.shulkerPreSupplyMode` | 预填充阈值 |
| `xtweak.config.name.shulkerPreSupplyThreshold` | 数值 |
| `xtweak.config.prettyName.cameraDistance` | 人称相机修改 |
| `xtweak.config.prettyName.cameraDistanceScroll` | 滚轮调整距离 |
| `xtweak.config.prettyName.cameraDistanceScrollHotkey` | 滚轮调整热键 |
| `xtweak.config.prettyName.cameraDistanceScrollStep` | 滚轮调整步长 |
| `xtweak.config.prettyName.cameraDistanceThroughBlocks` | 穿透方块相机 |
| `xtweak.config.prettyName.cameraDistanceValue` | 相机距离 |
| `xtweak.config.prettyName.editMode` | 编辑模式 |
| `xtweak.config.prettyName.editModeAllMalilib` | 应用到所有Malilib界面 |
| `xtweak.config.prettyName.fireOverlay` | 火焰覆盖层 |
| `xtweak.config.prettyName.fireOverlayHeight` | 覆盖层高度 |
| `xtweak.config.prettyName.fireOverlayOpacity` | 覆盖层透明度 |
| `xtweak.config.prettyName.globalItemSupply` | 全局取物设置 |
| `xtweak.config.prettyName.itemScrollerCreativeCompat` | ItemScroller创造兼容 |
| `xtweak.config.prettyName.lpctoolsQuickShulker` | LPCTools快捷潜影盒取物兼容 |
| `xtweak.config.prettyName.malilibConfigFavorites` | 配置项收藏夹 |
| `xtweak.config.prettyName.malilibDragScroll` | 拖动滚动 |
| `xtweak.config.prettyName.malilibSearchEnhance` | 搜索增强 |
| `xtweak.config.prettyName.malilibSmoothScroll` | Malilib修改 |
| `xtweak.config.prettyName.malilibSmoothScrollEnabled` | 平滑滚动 |
| `xtweak.config.prettyName.malilibSmoothScrollSmoothness` | 平滑程度 |
| `xtweak.config.prettyName.moveRuleNoBerrySlowdown` | 禁用浆果减速功能 |
| `xtweak.config.prettyName.openPluginManager` | 插件管理器 |
| `xtweak.config.prettyName.overlayModify` | 覆盖层修改 |
| `xtweak.config.prettyName.plugins` | 插件管理器 |
| `xtweak.config.prettyName.pumpkinOverlay` | 南瓜覆盖层 |
| `xtweak.config.prettyName.pumpkinOverlayOpacity` | 覆盖层透明度 |
| `xtweak.config.prettyName.showHiddenOptions` | 显示隐藏选项 |
| `xtweak.config.prettyName.shulkerExtract` | 潜影盒内取物 |
| `xtweak.config.prettyName.shulkerPreSupplyMode` | 预填充阈值 |
| `xtweak.config.prettyName.shulkerPreSupplyThreshold` | 阈值数值 |
| `xtweak.config.rename.cancel` | 取消 |
| `xtweak.config.rename.clear` | 清空 |
| `xtweak.config.rename.hint` | 首次打开会显示原内容；清空名称并保存会显示为空；Tooltip 回车换行，保存为 \n |
| `xtweak.config.rename.name` | 显示名称 |
| `xtweak.config.rename.nameHint` | 留空则显示为空；需要原名点「重置原文」 |
| `xtweak.config.rename.reset` | 重置原文 |
| `xtweak.config.rename.save` | 保存 |
| `xtweak.config.rename.title` | 重命名 |
| `xtweak.config.rename.tooltip` | Tooltip |
| `xtweak.config.rename.tooltipHint` | 支持多行，回车换行 |
| `xtweak.config.value.exampleOption.option_a` | 选项 A |
| `xtweak.config.value.exampleOption.option_b` | 选项 B |
| `xtweak.config.value.exampleOption.option_c` | 选项 C |
| `xtweak.config.value.exampleOption.option_d` | 选项 D |
| `xtweak.config.value.listFilterMode.blacklist` | 黑名单 |
| `xtweak.config.value.listFilterMode.whitelist` | 白名单 |
| `xtweak.config.value.listIconSizeMode.auto` | 自适应 |
| `xtweak.config.value.listIconSizeMode.manual` | 手动 |
| `xtweak.config.value.modListScrollMode.disabled` | 关闭 |
| `xtweak.config.value.modListScrollMode.remember_recent` | 最近打开置顶 |
| `xtweak.config.value.modListScrollMode.remember_scroll` | 记住滚动位置 |
| `xtweak.config.value.preSupplyThresholdMode.dynamic` | 动态切换 |
| `xtweak.config.value.preSupplyThresholdMode.manual` | 手动切换 |
| `xtweak.config.value.scanStructureMode.all` | 全种类结构 |
| `xtweak.config.value.scanStructureMode.limited` | 限制结构（只认我列的那些） |
| `xtweak.crossmod.cancel` | 取消 |
| `xtweak.crossmod.config` | 配置：%s |
| `xtweak.crossmod.hide` | 隐藏此选项 |
| `xtweak.crossmod.name` | 显示名 |
| `xtweak.crossmod.rename` | 重命名… |
| `xtweak.crossmod.save` | 保存 |
| `xtweak.crossmod.title` | 重命名 |
| `xtweak.crossmod.tooltip` | Tooltip |
| `xtweak.crossmod.unhide` | 恢复显示 |
| `xtweak.disclaimer.accept` | 同意 |
| `xtweak.disclaimer.line1` | X-Tweak 会大量修改整合包本体：包括修改游戏逻辑、渲染、界面、热键、网络数据包处理， |
| `xtweak.disclaimer.line2` | 以及注入其他模组的类。部分修改是运行期注入、不会写回模组文件。 |
| `xtweak.disclaimer.line3` | 删除 X-Tweak 后，这些修改不一定会完整复原；部分设置可能残留，个别功能可能因缺少补丁而表现异常。 |
| `xtweak.disclaimer.line4` | 请先备份存档与整合包。继续使用即表示你理解并接受上述风险。 |
| `xtweak.disclaimer.line5` | 点击「同意」进入游戏主界面；点击「拒绝」将关闭客户端。 |
| `xtweak.disclaimer.refuse` | 拒绝 |
| `xtweak.disclaimer.title` | X-Tweak 使用前须知 |
| `xtweak.gui.context.cancelExit` | 不保存退出 |
| `xtweak.gui.context.hide` | 隐藏 |
| `xtweak.gui.context.move` | 进入编辑模式 |
| `xtweak.gui.context.rename` | 重命名 |
| `xtweak.gui.context.saveExit` | 保存并退出 |
| `xtweak.gui.context.show` | 显示 |
| `xtweak.gui.move.cancel` | 取消 |
| `xtweak.gui.move.hint` | 编辑模式：拖动选项/分类调整顺序，右键选项或分类页改名与 Tooltip；ESC 取消且不保存 |
| `xtweak.gui.move.save` | 保存位置 |
| `xtweak.gui.tab.linkage` | 联动 |
| `xtweak.hotkeys.category.linkage` | 联动 |
| `xtweak.list.biome.badlands_plateau` | 恶地高原 |
| `xtweak.list.biome.bamboo_jungle_hills` | 竹林丘陵 |
| `xtweak.list.biome.birch_forest_hills` | 桦木森林丘陵 |
| `xtweak.list.biome.dappled_forest` | 斑驳森林 |
| `xtweak.list.biome.dark_forest_hills` | 黑森林丘陵 |
| `xtweak.list.biome.deep_warm_ocean` | 暖水深海 |
| `xtweak.list.biome.desert_hills` | 沙漠丘陵 |
| `xtweak.list.biome.desert_lakes` | 沙漠湖泊 |
| `xtweak.list.biome.jungle_hills` | 丛林丘陵 |
| `xtweak.list.biome.modified_badlands_plateau` | 恶地高原变种 |
| `xtweak.list.biome.modified_gravelly_mountains` | 沙砾山地变种 |
| `xtweak.list.biome.modified_jungle` | 丛林变种 |
| `xtweak.list.biome.modified_jungle_edge` | 丛林边缘变种 |
| `xtweak.list.biome.modified_wooded_badlands_plateau` | 繁茂恶地高原变种 |
| `xtweak.list.biome.mountain_edge` | 山地边缘 |
| `xtweak.list.biome.mushroom_field_shore` | 蘑菇岛岸 |
| `xtweak.list.biome.old_growth_pine_taiga_hills` | 原始松木针叶林丘陵 |
| `xtweak.list.biome.old_growth_spruce_taiga_hills` | 原始云杉针叶林丘陵 |
| `xtweak.list.biome.rainforest` | 雨林 |
| `xtweak.list.biome.seasonal_forest` | 季节性森林 |
| `xtweak.list.biome.shattered_savanna_plateau` | 破碎热带草原高原 |
| `xtweak.list.biome.shrubland` | 灌木地 |
| `xtweak.list.biome.snowy_mountains` | 雪山 |
| `xtweak.list.biome.snowy_taiga_hills` | 积雪针叶林丘陵 |
| `xtweak.list.biome.snowy_taiga_mountains` | 积雪针叶林山地 |
| `xtweak.list.biome.sulfur_caves` | 硫磺洞穴 |
| `xtweak.list.biome.swamp_hills` | 沼泽丘陵 |
| `xtweak.list.biome.taiga_hills` | 针叶林丘陵 |
| `xtweak.list.biome.taiga_mountains` | 针叶林山地 |
| `xtweak.list.biome.tall_birch_hills` | 高桦木丘陵 |
| `xtweak.list.biome.wooded_hills` | 森林丘陵 |
| `xtweak.list.structure.abandoned_camp` | 废弃营地 |
| `xtweak.list.structure.ancient_city` | 远古城市 |
| `xtweak.list.structure.bastion` | 堡垒遗迹 |
| `xtweak.list.structure.desert_pyramid` | 沙漠神殿 |
| `xtweak.list.structure.desert_well` | 沙漠水井 |
| `xtweak.list.structure.end_city` | 末地城 |
| `xtweak.list.structure.end_gateway` | 末地折跃门 |
| `xtweak.list.structure.end_island` | 末地小岛 |
| `xtweak.list.structure.feature` | 地形特征 |
| `xtweak.list.structure.fortress` | 下界要塞 |
| `xtweak.list.structure.geode` | 紫水晶洞 |
| `xtweak.list.structure.igloo` | 雪屋 |
| `xtweak.list.structure.jungle_temple` | 丛林神庙 |
| `xtweak.list.structure.mansion` | 林地府邸 |
| `xtweak.list.structure.mineshaft` | 废弃矿井 |
| `xtweak.list.structure.monument` | 海底神殿 |
| `xtweak.list.structure.nether_fossil` | 下界化石 |
| `xtweak.list.structure.ocean_ruin` | 海底废墟 |
| `xtweak.list.structure.outpost` | 掠夺者前哨 |
| `xtweak.list.structure.ruined_portal` | 废弃传送门 |
| `xtweak.list.structure.ruined_portal_nether` | 下界废弃传送门 |
| `xtweak.list.structure.shipwreck` | 沉船 |
| `xtweak.list.structure.stronghold` | 要塞 |
| `xtweak.list.structure.swamp_hut` | 女巫小屋 |
| `xtweak.list.structure.trail_ruins` | 古迹废墟 |
| `xtweak.list.structure.treasure` | 埋藏的宝藏 |
| `xtweak.list.structure.trial_chambers` | 试炼密室 |
| `xtweak.list.structure.village` | 村庄 |
| `xtweak.list.structure.world_spawn` | 世界出生点 |
| `xtweak.plugin.button.disable` | 禁用 |
| `xtweak.plugin.button.done` | 完成 |
| `xtweak.plugin.button.down` | 下移 |
| `xtweak.plugin.button.enable` | 启用 |
| `xtweak.plugin.button.enableDisable` | 启用/禁用 |
| `xtweak.plugin.button.open` | 插件管理器 |
| `xtweak.plugin.button.openDirectory` | 打开目录 |
| `xtweak.plugin.button.rescan` | 重新扫描 |
| `xtweak.plugin.button.up` | 上移 |
| `xtweak.plugin.count` | 共 %s 个插件 |
| `xtweak.plugin.directory` | 插件目录：%s |
| `xtweak.plugin.dropHint` | 把插件 jar 直接拖进本窗口即可添加；热加载插件支持运行期添加/移除 |
| `xtweak.plugin.empty.drop` | 把插件 jar 拖进本窗口即可添加 |
| `xtweak.plugin.empty.hot` | 热加载插件目录：%s |
| `xtweak.plugin.empty.title` | 还没有发现任何插件 |
| `xtweak.plugin.error` | 错误：%s |
| `xtweak.plugin.hint` | 插件放在 config/xtweak/plugins/；把插件 jar 拖进本窗口即可添加，启用/禁用立即生效 |
| `xtweak.plugin.notReady` | 插件系统未就绪：当前只能显示空列表，启动完成后可用 |
| `xtweak.plugin.state.disabled` | 已禁用 |
| `xtweak.plugin.state.discovered` | 已发现 |
| `xtweak.plugin.state.failed` | 加载失败 |
| `xtweak.plugin.state.incompatible` | 不兼容 |
| `xtweak.plugin.state.loaded` | 已加载 |
| `xtweak.plugin.state.unknown` | 状态未知 |
| `xtweak.plugin.status.actionFailed` | 操作失败，详见 x-modlog/x-tweak.log |
| `xtweak.plugin.status.disabled` | 已禁用插件：%s |
| `xtweak.plugin.status.enabled` | 已启用插件：%s |
| `xtweak.plugin.status.importFailed` | 导入插件失败，详见 x-modlog/x-tweak.log |
| `xtweak.plugin.status.imported` | 已添加 %s 个插件，失败 %s 个 |
| `xtweak.plugin.status.importedError` | 已添加 %s 个，失败 %s 个；首个错误：%s |
| `xtweak.plugin.status.moveFailed` | 移动插件失败，详见 x-modlog/x-tweak.log |
| `xtweak.plugin.status.moved` | 已移动插件：%s |
| `xtweak.plugin.status.noJars` | 拖入的文件里没有插件 jar |
| `xtweak.plugin.status.noneSelected` | 先在上面的列表里点选一个插件 |
| `xtweak.plugin.status.notReady` | 插件系统尚未就绪，暂时不能执行该操作 |
| `xtweak.plugin.status.openFailed` | 打开插件目录失败，详见 x-modlog/x-tweak.log |
| `xtweak.plugin.status.rescanFailed` | 重新扫描失败，详见 x-modlog/x-tweak.log |
| `xtweak.plugin.status.rescanned` | 重新扫描完成：新加载 %s 个热加载插件 |
| `xtweak.plugin.status.unchanged` | 插件状态没有变化，详见 x-modlog/x-tweak.log |
| `xtweak.plugin.title` | 插件管理器 |
| `xtweak.screen.export.all` | 全选 |
| `xtweak.screen.export.base` | 基础配置（X-Tweak 本体，含界面布局与热键） |
| `xtweak.screen.export.cancel` | 取消 |
| `xtweak.screen.export.confirm` | 导出 |
| `xtweak.screen.export.crossMod` | 关联其他 Malilib 模组的排列/文本修改：%s |
| `xtweak.screen.export.done` | 已创建档案：%s（可在档案文件夹里分享） |
| `xtweak.screen.export.failed` | 导出失败（详见日志） |
| `xtweak.screen.export.name` | 档案名称 |
| `xtweak.screen.export.noPlugins` | 没有检测到可导出的插件配置 |
| `xtweak.screen.export.none` | 全不选 |
| `xtweak.screen.export.off` | 不包含 |
| `xtweak.screen.export.on` | 包含 |
| `xtweak.screen.export.plugins` | 插件配置 |
| `xtweak.screen.export.title` | 导出配置 |
| `xtweak.screen.profiles.openFolder` | 打开档案文件夹 |

## 删除（beta.1 有、beta.6 没有）

| 键 | beta.1 |
|---|---|
| `xtweak.command.locate.busy` | 上一次搜索还没结束,稍等一下 |
| `xtweak.command.locate.distance` | （距离%s格,点击坐标可填入传送命令） |
| `xtweak.command.locate.failed` | 搜索出错：%s |
| `xtweak.command.locate.header` | 最近的[%1$s]： |
| `xtweak.command.locate.headerNext` | [%1$s]（下一条）： |
| `xtweak.command.locate.noArgumentBiome` | 请在biome后面写上群系的名字或id |
| `xtweak.command.locate.noArgumentStructure` | 请在structure后面写上结构的名字或id |
| `xtweak.command.locate.noHistory` | 暂未搜索,没有下一个 |
| `xtweak.command.locate.noMore` | 当前范围内没有[%1$s] |
| `xtweak.command.locate.noNative` | 推算用的原生库没加载成功（只支持Windows x64）,换台机器或看日志 |
| `xtweak.command.locate.notFound` | 附近没有找到[%s] |
| `xtweak.command.locate.notReady` | 暂时算不了：没进世界,或者没有可用种子（连服务器时请用/xt seed填） |
| `xtweak.command.locate.searching` | 正在搜索最近的[%s]… |
| `xtweak.command.locate.seedCleared` | 已清空手填种子——回到[存档种子/上次记住的种子] |
| `xtweak.command.locate.seedCurrent` | 当前种子：%s（来源：%s） |
| `xtweak.command.locate.seedInvalid` | 认不出种子[%s],可以写数字或任意文字（会按原版规则算哈希） |
| `xtweak.command.locate.seedNone` | 当前没有可用种子——手填为空,也读不到存档种子（连服务器时客户端拿不到世界种子） |
| `xtweak.command.locate.seedSaved` | 已写进配置并保存,地图会立刻按新种子重算 |
| `xtweak.command.locate.seedSet` | 种子已设为%s（种子值%s） |
| `xtweak.command.locate.sourceLevel` | 存档种子 |
| `xtweak.command.locate.sourceManual` | 手填种子 |
| `xtweak.command.locate.sourceStored` | 本世界上次用的种子 |
| `xtweak.command.locate.unknownBiome` | 认不出群系[%s],可以写id（如minecraft:plains）或译名（如平原） |
| `xtweak.command.locate.unknownStructure` | 认不出结构[%s],可以写id（如village）或译名（如村庄） |
| `xtweak.command.locate.unknownSub` | 没有[%s]这个子命令——只有biome / structure / next |
| `xtweak.command.locate.usageBiome` | §6/xt sml biome §f<群系id或译名> §7—搜索最近的群系 |
| `xtweak.command.locate.usageExample` | §8例：§7/xt sml biome樱花树林§8·§7/xt sml structure village §8·§7/xt seed 12345 |
| `xtweak.command.locate.usageNext` | §6/xt sml next §7—切到下一条搜索结果 |
| `xtweak.command.locate.usageSeed` | §6/xt seed §f<种子> §7—设定种子并写进配置；§6/xt seed clear §7—清空 |
| `xtweak.command.locate.usageStructure` | §6/xt sml structure §f<结构id或译名> §7—搜索最近的结构 |
| `xtweak.command.locate.wrongDimension` | [%s]不在当前维度 |
| `xtweak.config.comment.seedMap` | 在Xaero世界地图上按种子推算群系与结构
需要前置模组Xaero's World Map |
| `xtweak.config.comment.seedMapBiomeFilterMode` | 黑名单=名单里的群系不画,其余照常画
白名单=只画名单里的群系[名单为空时什么都不画] |
| `xtweak.config.comment.seedMapBiomeOpacity` | 群系层有多不透明[%%]
0 =不画群系层,100 =完全盖住地图
默认35：能同时看清群系分布和真实地形；觉得挡地图就往下调 |
| `xtweak.config.comment.seedMapBiomes` | 展开后每行是[图标+译名+ id],可搜索、可从群系表点选、可上下移动
过滤只影响画不画,不参与任何推算 |
| `xtweak.config.comment.seedMapRememberPerWorld` | 换存档/换维度时自动切回那个世界上次用的种子
关掉后只认[手填种子]与[存档种子],已经记住的不会被删除 |
| `xtweak.config.comment.seedMapSeed` | 留空=用[本世界上次用过的种子]或[当前存档的种子]
数字或文本都行：纯数字按数值处理,文本按hashCode处理（与游戏内建世界一致）
注意：超出long范围的数字会被当成文本,结果和你想的那个数字完全不同 |
| `xtweak.config.comment.seedMapShowBiomes` | 在地图上按群系上色 |
| `xtweak.config.comment.seedMapShowStructures` | 在地图上标出村庄/要塞/古城等结构的落点 |
| `xtweak.config.comment.seedMapStructureFilterMode` | 黑名单=名单里的结构不画,其余照常画
白名单=只画名单里的结构[名单为空时什么都不画]
默认是白名单,名单里预置了三种：世界出生点、村庄、要塞
想加别的结构[海底神殿、远古城市、试炼密室…]在下面那个名单里点[添加]就行 |
| `xtweak.config.comment.seedMapStructureIconSize` | 只在[图标大小模式=手动]时生效
1.0 =默认；小于1更不挡地图,大于1更容易看见
只影响图标画多大,不影响结构的判定范围 |
| `xtweak.config.comment.seedMapStructureIconSizeMode` | 自适应=跟着地图缩放自动调大小[缩得越远越小],右边那个数就不用了、会置灰；
手动=用右边填的倍数,完全自己说了算
下面那个数在自适应模式下仍然保留,切回手动时接着用 |
| `xtweak.config.comment.seedMapStructureMaxIcons` | 一屏最多画多少个结构图标[默认300]
这是唯一控制图标密度的选项：扫描阶段按它决定一次最多看多少个采样格,
绘制阶段按它在屏幕上均匀抽稀[按方格分桶,不是只画前几个],所以图标始终铺满整个视野
缩得远、一屏格子多到看不全时才会跳格；格子数没超预算时一格不跳、一个不漏
稀有的结构——要塞、林地府邸、海底神殿、远古城市、下界要塞、堡垒遗迹、末地城、世界出生点——
不参与抽稀,缩得再远也始终显示：它们本来就画不出几个,漏一个就是白跑几千格
调大更全但更卡,调小更流畅[每个图标都是一次物品渲染] |
| `xtweak.config.comment.seedMapStructures` | 展开后每行是[图标+译名+ id],可搜索、可从结构表点选
默认[白名单模式]预置：世界出生点、村庄、要塞
按类型过滤,不区分变种：写village就是全部村庄 |
| `xtweak.config.comment.seedMapVersion` | 按哪个版本的结构生成规则推算
同一个种子在不同版本下算出来的村庄/要塞位置会不一样[结构间距和群系分布都改过],
看老存档的种子地图时选错版本,位置会整体偏几百格
跟随客户端=用当前游戏版本,一般都对
可选范围只有1.21.5 ~ 1.21.11,这是原生库里编进去的群系查找表的范围 |
| `xtweak.config.name.seedMap` | 种子地图 |
| `xtweak.config.name.seedMapBiomeFilterMode` | 群系名单用法 |
| `xtweak.config.name.seedMapBiomeOpacity` | 群系不透明度 |
| `xtweak.config.name.seedMapBiomes` | 群系名单 |
| `xtweak.config.name.seedMapRememberPerWorld` | 每个世界分别记住种子 |
| `xtweak.config.name.seedMapSeed` | 种子 |
| `xtweak.config.name.seedMapShowBiomes` | 显示群系 |
| `xtweak.config.name.seedMapShowStructures` | 显示结构 |
| `xtweak.config.name.seedMapStructureFilterMode` | 结构名单用法 |
| `xtweak.config.name.seedMapStructureIconSize` | 结构图标大小 |
| `xtweak.config.name.seedMapStructureIconSizeMode` | 图标大小模式 |
| `xtweak.config.name.seedMapStructureMaxIcons` | 结构图标上限 |
| `xtweak.config.name.seedMapStructures` | 结构名单 |
| `xtweak.config.name.seedMapVersion` | 结构生成版本 |
| `xtweak.config.prettyName.seedMap` | 种子地图 |
| `xtweak.config.prettyName.seedMapBiomeFilterMode` | 群系名单用法 |
| `xtweak.config.prettyName.seedMapBiomeOpacity` | 群系不透明度 |
| `xtweak.config.prettyName.seedMapBiomes` | 群系名单 |
| `xtweak.config.prettyName.seedMapRememberPerWorld` | 每个世界分别记住种子 |
| `xtweak.config.prettyName.seedMapSeed` | 种子 |
| `xtweak.config.prettyName.seedMapShowBiomes` | 显示群系 |
| `xtweak.config.prettyName.seedMapShowStructures` | 显示结构 |
| `xtweak.config.prettyName.seedMapStructureFilterMode` | 结构名单用法 |
| `xtweak.config.prettyName.seedMapStructureIconSize` | 结构图标大小 |
| `xtweak.config.prettyName.seedMapStructureIconSizeMode` | 结构图标大小模式 |
| `xtweak.config.prettyName.seedMapStructureMaxIcons` | 一屏最多显示几个结构 |
| `xtweak.config.prettyName.seedMapStructures` | 结构名单 |
| `xtweak.config.prettyName.seedMapVersion` | 结构生成版本 |
| `xtweak.config.value.seedMapFilterMode.blacklist` | 黑名单 |
| `xtweak.config.value.seedMapFilterMode.whitelist` | 白名单 |
| `xtweak.config.value.seedMapIconSizeMode.auto` | 自适应 |
| `xtweak.config.value.seedMapIconSizeMode.manual` | 手动 |
| `xtweak.config.value.seedMapVersion.auto` | 跟随客户端 |
| `xtweak.gui.tab.persistence` | 持久化 |
| `xtweak.hotkeys.category.persistence` | 持久化 |
| `xtweak.seedmap.biome.badlands_plateau` | 恶地高原 |
| `xtweak.seedmap.biome.bamboo_jungle_hills` | 竹林丘陵 |
| `xtweak.seedmap.biome.birch_forest_hills` | 桦木森林丘陵 |
| `xtweak.seedmap.biome.dappled_forest` | 斑驳森林 |
| `xtweak.seedmap.biome.dark_forest_hills` | 黑森林丘陵 |
| `xtweak.seedmap.biome.deep_warm_ocean` | 暖水深海 |
| `xtweak.seedmap.biome.desert_hills` | 沙漠丘陵 |
| `xtweak.seedmap.biome.desert_lakes` | 沙漠湖泊 |
| `xtweak.seedmap.biome.jungle_hills` | 丛林丘陵 |
| `xtweak.seedmap.biome.modified_badlands_plateau` | 恶地高原变种 |
| `xtweak.seedmap.biome.modified_gravelly_mountains` | 沙砾山地变种 |
| `xtweak.seedmap.biome.modified_jungle` | 丛林变种 |
| `xtweak.seedmap.biome.modified_jungle_edge` | 丛林边缘变种 |
| `xtweak.seedmap.biome.modified_wooded_badlands_plateau` | 繁茂恶地高原变种 |
| `xtweak.seedmap.biome.mountain_edge` | 山地边缘 |
| `xtweak.seedmap.biome.mushroom_field_shore` | 蘑菇岛岸 |
| `xtweak.seedmap.biome.old_growth_pine_taiga_hills` | 原始松木针叶林丘陵 |
| `xtweak.seedmap.biome.old_growth_spruce_taiga_hills` | 原始云杉针叶林丘陵 |
| `xtweak.seedmap.biome.rainforest` | 雨林 |
| `xtweak.seedmap.biome.seasonal_forest` | 季节性森林 |
| `xtweak.seedmap.biome.shattered_savanna_plateau` | 破碎热带草原高原 |
| `xtweak.seedmap.biome.shrubland` | 灌木地 |
| `xtweak.seedmap.biome.snowy_mountains` | 雪山 |
| `xtweak.seedmap.biome.snowy_taiga_hills` | 积雪针叶林丘陵 |
| `xtweak.seedmap.biome.snowy_taiga_mountains` | 积雪针叶林山地 |
| `xtweak.seedmap.biome.sulfur_caves` | 硫磺洞穴 |
| `xtweak.seedmap.biome.swamp_hills` | 沼泽丘陵 |
| `xtweak.seedmap.biome.taiga_hills` | 针叶林丘陵 |
| `xtweak.seedmap.biome.taiga_mountains` | 针叶林山地 |
| `xtweak.seedmap.biome.tall_birch_hills` | 高桦木丘陵 |
| `xtweak.seedmap.biome.wooded_hills` | 森林丘陵 |
| `xtweak.seedmap.structure.abandoned_camp` | 废弃营地 |
| `xtweak.seedmap.structure.ancient_city` | 远古城市 |
| `xtweak.seedmap.structure.bastion` | 堡垒遗迹 |
| `xtweak.seedmap.structure.desert_pyramid` | 沙漠神殿 |
| `xtweak.seedmap.structure.desert_well` | 沙漠水井 |
| `xtweak.seedmap.structure.end_city` | 末地城 |
| `xtweak.seedmap.structure.end_gateway` | 末地折跃门 |
| `xtweak.seedmap.structure.end_island` | 末地小岛 |
| `xtweak.seedmap.structure.feature` | 地形特征 |
| `xtweak.seedmap.structure.fortress` | 下界要塞 |
| `xtweak.seedmap.structure.geode` | 紫水晶洞 |
| `xtweak.seedmap.structure.igloo` | 雪屋 |
| `xtweak.seedmap.structure.jungle_temple` | 丛林神庙 |
| `xtweak.seedmap.structure.mansion` | 林地府邸 |
| `xtweak.seedmap.structure.mineshaft` | 废弃矿井 |
| `xtweak.seedmap.structure.monument` | 海底神殿 |
| `xtweak.seedmap.structure.nether_fossil` | 下界化石 |
| `xtweak.seedmap.structure.ocean_ruin` | 海底废墟 |
| `xtweak.seedmap.structure.outpost` | 掠夺者前哨 |
| `xtweak.seedmap.structure.ruined_portal` | 废弃传送门 |
| `xtweak.seedmap.structure.ruined_portal_nether` | 下界废弃传送门 |
| `xtweak.seedmap.structure.shipwreck` | 沉船 |
| `xtweak.seedmap.structure.stronghold` | 要塞 |
| `xtweak.seedmap.structure.swamp_hut` | 女巫小屋 |
| `xtweak.seedmap.structure.trail_ruins` | 古迹废墟 |
| `xtweak.seedmap.structure.treasure` | 埋藏的宝藏 |
| `xtweak.seedmap.structure.trial_chambers` | 试炼密室 |
| `xtweak.seedmap.structure.village` | 村庄 |
| `xtweak.seedmap.structure.world_spawn` | 世界出生点 |

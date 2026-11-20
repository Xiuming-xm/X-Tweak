# X-Tweak 遗留资产审计（只读分析）

范围：F:\X-Series\X-Tweak\main-1.21.11（common/fabric/agent/plugins:seedmap/plugins:particlenetwork，MC 1.21.11）
方法：全仓 grep（本报告一律非 git 命令亦用 Select-String 复核）+ 自写脚本对 592 个 .java、695 个资源/配置文本做引用计数、mixin 注册表与文件集合双向比对、git ls-files/check-ignore 校验。未修改任何仓库文件，未运行 gradle/git 写操作。
基线：工作区 265.7 MB / 2319 文件（.git 另计 5.2 MB / 448 文件）；common/src/main/java 532 个 java，其中 528 个有 ≥1 处外部引用，4 个 0 引用。

## 一、可安全删除

| 路径 | 类型 | 证据 | 建议 | 体积 |
|---|---|---|---|---|
| common/src/main/java/ink/xiuming/xtweak/gui/CrossModContextMenu.java | 死代码 | 全仓引用计数 0（仅自身 2 处）；无 mixin/json 登记 | 删除 | 2.8 KB |
| common/src/main/java/.../gui/curve/CurveEditScreen.java | 死代码 | 外部引用 0；配套 9 条 lang 键 xtweak.gui.curveEdit.*（zh_cn.json:1965-1973）成孤儿 | 删除（附 lang 键） | 16.2 KB |
| common/src/main/java/.../gui/ProfileNameScreen.java | 死代码 | 外部引用 0；4 条 xtweak.screen.profileName.*（zh_cn.json:1851-1854）成孤儿 | 删除（附 lang 键） | 2.2 KB |
| fabric/src/main/java/.../mixin/ItemInstancingPhysicsSceneDirtyMixin.java | 未注册 mixin | 7 个 mixins.json 均未登记（脚本比对 0 命中）；其余文件 0 引用 | 删除，或登记进 iteminstancing.mixins.json | 0.9 KB |
| fabric/src/main/resources/xtweak.mixins.json | 失效注册 | 声明 package=ink.xiuming.xtweak.mixin.fabric 但该目录不存在（Test-Path=False），client:[] 为空；却被 fabric.mod.json mixins 首项加载 | 删除并同步删 fabric.mod.json mixins 第 1 项 | 0.2 KB |
| fabric/src/main/resources/{xtweak/native, assets/xtweak/items, META-INF}/ | 空目录残留 | 各 0 条目（DLL 与 items 模型早已迁移/删除） | 删除空目录 | 0 B |
| fabric/libs/（含 maven 子路径） | 空目录残留 | fabric/libs 递归 0 条目；根 build.gradle:12-13 仍声明本地 maven | 删目录 + 删 build.gradle:12-13 | 0 B |
| 根 build.gradle:12-13（maven{url=rootProject.file("fabric/libs/maven")}） | 失效构建配置 | 目标目录不存在；iteminstancing 已改为 vendored 源码 fabric/src/main/java/first/（34 文件） | 删除两行 | — |
| fabric/build.gradle:47-50（from(third_party) include *-NOTICE.txt） | 失效构建配置 | third_party 工作区已不存在，块为空转 | 删除该块 | — |
| 根目录 build-*.log ×7（compile/fabric/fabric-final/fabric-final2/seedmap/v2/v2b） | 构建日志 | .gitignore:17 *.log 已忽略（git check-ignore 命中），工作区纯残留 | 删除 | 42.9 KB |
| lang-new-additions.json（根） | 一次性中间产物 | 内容为 xtweak.config.* 增量键，与 zh_cn.json 现有 2150 键同批；未被任何 gradle/java 引用 | 删除或移入 docs/ | 6.4 KB |
| common/_dist/、fabric/_dist/（5 个手工 jar） | 手工构建产物 | 3 个 jar 为 0 KB；未进 .gitignore（check-ignore 未命中） | 删除 + .gitignore 增加 _dist/ | 3.6 MB |
| third_party/LattiCG/（51 文件）+ third_party/LATTICG-NOTICE.txt + HANDOVER.md | git 索引残留 | git status 为 D（已从工作区删，仍 100% 在索引：git ls-tree 合计 301,508 B）；java/gradle/json 0 引用，仅 2 份旧 docs 提到 | git rm 后提交 | 295 KB |
| docs/archive/开发交接-2026-10-25.md（74.8 KB）、docs/archive/HANDOVER-2026-10-22.md（25 KB） | 过期交接文档 | 描述的结构已不存在：archive/开发交接:50 要求 zh_cn+en_us 双语言文件、:563 说 DLL 产物在 fabric/.../xtweak/native（现移至 plugins/seedmap） | 删除或保留在 archive | 100 KB |

小计：非缓存可删 ≈ 3.9 MB / 约 66 文件（含 _dist 3.6 MB / 5 文件、git 索引 295 KB / 51 文件）。

## 二、需确认

| 路径 | 类型 | 证据 | 建议 | 体积 |
|---|---|---|---|---|
| .gradle/ 整个目录 | 构建缓存 | 224.6 MB / 182 文件，其中 loom-cache 214.9 MB；.gitignore:2 已覆盖（check-ignore 命中） | 可删（重构建会重新生成） | 224.6 MB |
| common/build 15.2 MB/830、fabric/build 11.4 MB/362、plugins/seedmap/build 5.6 MB/76、particlenetwork/build 0.3 MB/19、agent/build 0.02 MB/12 | 编译产物 | 均被 .gitignore:3 build/ 覆盖（check-ignore 对 common/build、agent/build 命中） | 可删 | 32.5 MB |
| native/（build.sh + src/xtweak_seedmap.c + test/*.c） | 未跟踪源码 | 与运行期 DLL 同源（plugins/seedmap NativeSeedMap.java:18 资源路径 /xtweak/native/xtweak_seedmap.dll）；但 build.sh:21 引用已删的 third_party/cubiomes、:22 OUT_DIR 指向旧主 jar 路径 → 脚本已失效 | 保留源码 + 修脚本，或整体删除（待确认是否还需重编） | 10 KB |
| tools/strip-png-metadata.py | 一次性脚本 | 仅旧 docs 引用（archive/开发交接:440、:583）；PNG 元数据已剥（textures 96 个 PNG 合计仅 17 KB） | 保留（重新导出贴图时用）/删除待定 | 3.7 KB |
| docs/ 其余 15 份（0.44 MB，含 交付说明 16.5 KB、插件系统规格 48.6 KB、lang-diff 32.9 KB、zh_cn-new-keys-beta6.json 18.5 KB） | 过期/待判文档 | docs/26x同步到1.0.4-交付说明.md:60 明确「en_us.json 已删，只留 zh_cn」；插件规格仍与 plugins/ 实现对应 | 规格类保留，交付/差异类归档 | 0.44 MB |
| XTweakConfigs.java:1153-1159 七个 LIST_*_FILTER_MODE | 永久隐藏的配置项 | ConfigVisibility.register(..., () -> false) 恒 false，属「示例」组（XTweakConfigHandler.java:117 readGroup(...,"示例")） | 保留（示例/回归用）或删除 | — |
| .architectury-transformer/ | 中间产物 | 仅 debug.log，靠 .gitignore:17 *.log 命中而非显式规则 | 显式加入 .gitignore | 0 B |
| docs/archive 剩余 2 份（开发交接-2026-10-26.md、插件开发指南.md） | 交接文档 | 部分路径描述已过期（DLL 位置、en_us 双文件） | 归档/过期即删 | 50 KB |

## 三、必须保留（曾列为可疑，证据证明在用）

| 路径 | 类型 | 证据 | 建议 | 体积 |
|---|---|---|---|---|
| fabric/src/main/resources/assets/xtweak/xtweak/（37 JSON） | 非重复目录 | ArmorTrimItemFix.java:23 NAMESPACE="xtweak" + :123 FileToIdConverter.json(NAMESPACE+"/"+dir)，createLister("trimmables"/"materials")、:  patterns.json → 实际路径即 xtweak:xtweak/trimmables、materials、patterns.json | 保留 | 4 KB |
| assets/xtweak/textures/trims/（72 PNG） | 非冗余 | ArmorTrimItemFix.java:136 拼 "trims/items/"+type+"/"+type+"_"+pattern+"_trim"，与目录结构逐一对齐 | 保留 | 17 KB |
| xtweak-lpctools.mixins.json / xtweak-itemscroller.mixins.json | 非冗余 | fabric.mod.json mixins 列表第 5/6 项；plugin 类 LpctoolsMixinPlugin / ItemScrollerMixinPlugin 存在；5+1 条 mixin 全部命中现文件 | 保留 | 0.7 KB |
| iteminstancing.mixins.json + iteminstancing.accesswidener + fabric/src/main/java/first/（34 文件） | vendored 模块 | fabric.mod.json 末项 mixins 与 accessWidener 引用；20 条 mixin 全部命中 first.iteminstancing.mixin | 保留 | 0.15 MB |
| agent/（4 java + build.gradle） | 在打包链路里 | settings.gradle:17 include；fabric/build.gradle:38/53-55 把 xtweak-agent.jar 打进 jar 的 xtweak/agent/ | 保留（但 git 未跟踪，见汇总） | 12 KB |
| plugins/seedmap、plugins:particlenetwork | 在加载链路里 | settings.gradle:17 include；fabric/build.gradle:76-77 dependsOn remapJar、:208-247 部署到 config/xtweak/plugins；seedmap 内含 595 KB DLL（NativeSeedMap.java:18 加载） | 保留 | 6.7 MB（含各自 build） |
| fabric/src/main/resources/assets/xtweak/lang/zh_cn.json | 语言文件 | 2150 键；仓库无 en_us.json（全仓 12 处 en_us 命中里 10 处在 docs、2 处在代码中与本地语言无关路径/回退逻辑），交付说明:60 记录「已删 en_us」为有意决定 | 保留，勿再补 en_us | 181 KB |
| plugins/*/lang/zh_cn.json | 语言文件 | seedmap 138 键、particlenetwork 30 键，均随插件 jar 发布 | 保留 | 15 KB |

## 体积与文件数汇总

- 构建产物与缓存 260.9 MB / 1491 文件，占工作区 98.2 %；其中 .gradle 224.6 MB/182（loom-cache 214.9 MB）、*/build 32.7 MB/1304、_dist 3.5 MB/5。
- 清理缓存（.gradle + */build + _dist）后：265.7 MB → ≈ 4.9 MB，2319 → 828 文件，可减 ≈ 260.8 MB / 1491 文件。
- 再叠加本次认定的非缓存遗留（4 个死类 22 KB、空 mixin 配置 0.2 KB、7 个 build-*.log 42.9 KB、lang-new-additions.json 6.4 KB、git 索引里 third_party 51 文件 295 KB、过期交接文档 ≈100 KB）：再减 ≈ 0.5 MB / 约 70 文件。
- 合计预计可缩减 ≈ 261.3 MB / ≈ 1561 文件；单看「入库资产（非构建缓存）」可减 ≈ 0.5 MB。
- 注意：third_party/LattiCG 的 295 KB 只是索引不再跟踪，git 历史（.git 5.2 MB）里仍存 blob，真实历史瘦身需 filter-repo/gc（本审计不执行，标记待确认）。
- .gitignore 覆盖情况：.gradle/ :2、build/ :3、*.log :17 均已命中；_dist/ 与 .architectury-transformer/ 未被显式覆盖（后者靠 *.log 命中）。
- 未验证项（待确认）：mixin target 在 1.21.11 映射下是否全部存在（需编译期辅助，未构建）；method 级死方法（仅做到类级 + 配置项级 0 引用扫描）；git 历史瘦身效果。

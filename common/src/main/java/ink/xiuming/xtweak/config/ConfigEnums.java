package ink.xiuming.xtweak.config;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

public class ConfigEnums
{

    /**
     * 模组列表记忆的工作模式（模组列表记忆 的 {@code Config.Mode}）。
     *
     * <p>对照：{@code common/.../config/Config.java:93-98}，三个取值同名同序。</p>
     */
    public enum ModListScrollMode implements IConfigOptionListEntry
    {
        DISABLED("disabled", "关闭"),
        REMEMBER_RECENT("remember_recent", "最近打开置顶"),
        REMEMBER_SCROLL("remember_scroll", "记住滚动位置");

        private final String value;
        private final String displayName;

        ModListScrollMode(String value, String displayName)
        {
            this.value = value;
            this.displayName = displayName;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return this.displayName;
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            ModListScrollMode[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (ModListScrollMode mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * pin / unpin 用的修饰键（模组列表记忆 的 {@code Config.Key}）。
     *
     * <p>对照：{@code common/.../config/Config.java:100-105}；
     * 判定落在 {@code 模组列表记忆.hasKeyDown(MouseButtonEvent, Config.Key)}
     * （{@code common/.../模组列表记忆.java:103-110}），1.21.11 上
     * {@code MouseButtonEvent} 实现 {@code InputWithModifiers}，三个 hasXxxDown 都在。</p>
     *
     * <p><b>2026-10-17 修正</b>：显示名原本是<b>硬编码</b>的（{@code "Ctrl"} /
     * {@code "不按修饰键（点击即触发）"}），英文界面会显示中文。现改为
     * <b>与 {@link StepHeightTiming} 相同</b>的翻译键写法
     * （{@code xtweak.config.value.modifierKey.*}，中英各一份），
     * 存储用的 {@code stringValue} 保持小写，未变。</p>
     */
    /**
     * <b>「种子破解」扫描结构的方式</b>。
     *
     * <p>「全种类」：所有结构都参与方块识别；
     * 「限制结构」：只识别用户自己列出来的那几种（更准、更省事）。</p>
     */
    public enum ScanStructureMode implements IConfigOptionListEntry
    {
        ALL("all", "全种类结构"),
        LIMITED("limited", "限制结构（只认我列的那些）");

        private final String value;
        private final String displayName;

        ScanStructureMode(String value, String displayName)
        {
            this.value = value;
            this.displayName = displayName;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return this.displayName;
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            ScanStructureMode[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (ScanStructureMode mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    public enum ModifierKey implements IConfigOptionListEntry
    {
        CONTROL("control", "xtweak.config.value.modifierKey.control"),
        ALT("alt", "xtweak.config.value.modifierKey.alt"),
        SHIFT("shift", "xtweak.config.value.modifierKey.shift"),
        NONE("none", "xtweak.config.value.modifierKey.none");

        private final String value;
        private final String translationKey;

        ModifierKey(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            ModifierKey[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (ModifierKey key : values())
            {
                if (key.value.equals(value))
                {
                    return key;
                }
            }

            return this;
        }
    }

    /**
     * 步高增强的生效时机。
     *
     * <p>三个取值 {@code Always / Sneaking / NotSneaking}，默认 {@code Always}。</p>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.stepHeightTiming.*}（中英各一份），
     * 这样 {@code en_us} 不会显示中文；存储用的 {@code stringValue} 保持小写下划线，与
     * {@link SeedHandMode} 的写法一致。</p>
     */
    public enum StepHeightTiming implements IConfigOptionListEntry
    {
        ALWAYS("always", "xtweak.config.value.stepHeightTiming.always"),
        SNEAKING("sneaking", "xtweak.config.value.stepHeightTiming.sneaking"),
        NOT_SNEAKING("not_sneaking", "xtweak.config.value.stepHeightTiming.notSneaking");

        private final String value;
        private final String translationKey;

        StepHeightTiming(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            StepHeightTiming[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (StepHeightTiming timing : values())
            {
                if (timing.value.equals(value))
                {
                    return timing;
                }
            }

            return this;
        }
    }

    /**
     * 「掉落物形式」的三种取值（{@code dropStyleMode}）。
     *
     * <p>两条技术路线合到一个开关里，由它二选一：</p>
     * <ul>
     *   <li>{@link #FLAT_2D} —— <b>2D 掉落物</b>：核心是让掉落物正对镜头
     *       （{@code poseStack.mulPose(cameraOrientation())}）。</li>
     * </ul>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.dropStyleMode.*}（中英各一份），
     * 这样 {@code en_us} 不会显示中文；存储用的 {@code stringValue} 保持小写下划线，
     * 与 {@link SeedHandMode} / {@link StepHeightTiming} 的写法一致。</p>
     */
    public enum DropStyleMode implements IConfigOptionListEntry
    {
        VANILLA("vanilla", "xtweak.config.value.dropStyleMode.vanilla"),
        PHYSICS("physics", "xtweak.config.value.dropStyleMode.physics"),
        FLAT_2D("flat_2d", "xtweak.config.value.dropStyleMode.flat2d");

        private final String value;
        private final String translationKey;

        DropStyleMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            DropStyleMode[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (DropStyleMode mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    public enum ExampleOption implements IConfigOptionListEntry
    {
        OPTION_A("option_a", "选项 A"),
        OPTION_B("option_b", "选项 B"),
        OPTION_C("option_c", "选项 C"),
        OPTION_D("option_d", "选项 D");

        private final String value;
        private final String displayName;

        ExampleOption(String value, String displayName)
        {
            this.value = value;
            this.displayName = displayName;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return this.displayName;
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            ExampleOption[] values = values();
            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;
            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (ExampleOption opt : values())
            {
                if (opt.getStringValue().equals(value))
                    return opt;
            }
            return this;
        }
    }

    /**
     * 「全向移动」在作弊模式下用哪一套速度设置（配置名 {@code multiDirectionalType}）。
     *
     * <p><b>两支各自保存自己的数值、互不影响</b>：切到哪一支就只用哪一支的值，
     * 改一支的数值不会动到另一支（它们在 {@code PersonalConfig.MultiDirectionalMovement}
     * 里是两套彼此独立的配置项，互相之间没有任何同步代码）。</p>
     *
     * <p>不作弊（{@code multiDirectionalCheatMode = false}）时完全不看这个枚举 ——
     * 所有方向统一按原版速度 1.0 处理，且这一支的配置项都被
     * {@code ConfigVisibility} 从界面上隐藏。</p>
 *
 *
     * <p>显示名走语言文件 {@code xtweak.config.value.multiDirectionalType.*}（中英各一份），
     * 这样 {@code en_us} 不会显示中文；存储用的 {@code stringValue} 保持小写下划线，
     * 与 {@link StepHeightTiming} / {@link DropStyleMode} 的写法一致。</p>
     */
    public enum DirectionalSpeedSettingType implements IConfigOptionListEntry
    {
        OMNI("omni", "xtweak.config.value.multiDirectionalType.omni"),
        DIRECTIONAL("directional", "xtweak.config.value.multiDirectionalType.directional");

        private final String value;
        private final String translationKey;

        DirectionalSpeedSettingType(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            DirectionalSpeedSettingType[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (DirectionalSpeedSettingType type : values())
            {
                if (type.value.equals(value))
                {
                    return type;
                }
            }

            return this;
        }
    }

    /**
     * 「盔甲透明度」用哪一套数值（配置名 {@code armorSeeThroughType}）。
     *
     * <p>按用户要求做成与 {@link DirectionalSpeedSettingType} 一致的<b>类型切换</b>，
     * 但两支之间没有「作弊 / 不作弊」的含义，纯粹是两套彼此独立的数值：</p>
     *
     * <ul>
     *   
     *   <li>{@link #PER_PIECE} —— <b>单独</b>：只用逐部位 10 项
     *       （自己 / 他人 × 头盔 / 胸甲 / 护腿 / 靴子 / 鞘翅），每个部位单独调；
     *       两个总档在界面上被隐藏。</li>
     * </ul>
     *
     * <p><b>两套数值互不影响</b>：切换本项只改「界面上显示哪一套」与「运行期读哪一套」，
     * <b>不写任何配置项</b>；两套各自独立保存 —— 在「全套」里把总档改成 40，
     * 切到「单独」把头盔改成 10，再切回「全套」读到的仍然是 40
     * （它们在 {@link PersonalConfig.ArmorSeeThrough} 里是两组彼此独立的配置项，
     * 互相之间没有任何同步代码）。</p>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.armorSeeThroughType.*}（中英各一份），
     * 这样 {@code en_us} 不会显示中文；存储用的 {@code stringValue} 保持小写下划线，
     * 与 {@link DirectionalSpeedSettingType} / {@link StepHeightTiming} 的写法一致。</p>
     */
    public enum ArmorSeeThroughType implements IConfigOptionListEntry
    {
        FULL("full", "xtweak.config.value.armorSeeThroughType.full"),
        PER_PIECE("per_piece", "xtweak.config.value.armorSeeThroughType.perPiece");

        private final String value;
        private final String translationKey;

        ArmorSeeThroughType(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            ArmorSeeThroughType[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (ArmorSeeThroughType type : values())
            {
                if (type.value.equals(value))
                {
                    return type;
                }
            }

            return this;
        }
    }

    /**
     * 自动农商的<b>交互手</b>（2026-10-19 用户要求：把原来的「用副手交互」布尔改成下拉枚举）。
     *
     * <h2>为什么是枚举而不是布尔</h2>
     *
     * <p>布尔只能表达「是不是副手」，但两种模式的<b>子配置完全不同</b>：</p>
     * <ul>
     *   <li><b>主手</b>：要把物品换进快捷栏某一格，于是需要「允许换出的槽位」白名单
     *       （用户原话「不然老把我的工具顶掉」）；</li>
     *   <li><b>副手</b>：物品直接落进副手，快捷栏一格都不动，没有「哪一格被顶掉」这回事，
     *       取而代之的是「用完怎么把副手恢复原样」。</li>
     * </ul>
     *
     * <p>用一个布尔去管两种模式的子项，界面上就只能把无关的开关也一起摆出来。
     * 换成枚举之后，配合 {@code ConfigVisibility} 按取值显隐，每种模式只看到自己那一组。</p>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.farmHandMode.*}（中英各一份），
     * 存储值保持小写下划线，与 {@link ArmorSeeThroughType} 的写法一致。</p>
     */
    public enum FarmHandMode implements IConfigOptionListEntry
    {
        MAIN_HAND("main_hand", "xtweak.config.value.farmHandMode.mainHand"),
        OFF_HAND("off_hand", "xtweak.config.value.farmHandMode.offHand");

        private final String value;
        private final String translationKey;

        FarmHandMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            FarmHandMode[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (FarmHandMode mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * 末影之眼定位要塞的<b>模式</b>（需求 #18）。
     *
     * <p>三者共用同一套射线采集（{@code EyeStrongholdTracker}），只是解算用的
     * 数学不同，详见 {@link ink.xiuming.xtweak.feature.EyeStrongholdSolver}：</p>
     * <ul>
     *   <li>{@link #SINGLE} —— <b>单眼</b>：一条射线 + 要塞环带先验，
     *       得到一个「带误差棒的区间估计」。<b>数学上一条射线解不出唯一坐标</b>
     *       （一个方程、两个未知量），这一点在报告里如实说明。</li>
     *   <li>{@link #DOUBLE} —— <b>双眼</b>：两条射线的<b>最小二乘</b>交会，
     *       这是第一个能给出真正坐标的模式。</li>
     *   <li>{@link #TRIPLE} —— <b>三眼</b>：三条射线的最小二乘，
     *       多出来的那条用于<b>残差自检</b>（最差射线到解的距离）。</li>
     * </ul>
     *
     * <p>三个模式可以<b>同时运行并互相比对</b>：把子设置里的「相互校验」打开即可
     * （默认开），此时无论本项选了哪个模式，三个模式都会各自出解，
     * 并在聊天栏 / HUD 里给出它们之间的最大偏差。</p>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.eyeStrongholdMode.*}（中英各一份），
     * 这样 {@code en_us} 不会显示中文；存储用的 {@code stringValue} 保持小写下划线。</p>
     */
    public enum EyeStrongholdMode implements IConfigOptionListEntry
    {
        SINGLE("single", "xtweak.config.value.eyeStrongholdMode.single"),
        DOUBLE("double", "xtweak.config.value.eyeStrongholdMode.double"),
        TRIPLE("triple", "xtweak.config.value.eyeStrongholdMode.triple");

        private final String value;
        private final String translationKey;

        EyeStrongholdMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            EyeStrongholdMode[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (EyeStrongholdMode mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * 「高亮影响你睡觉的怪物」的高亮方式（配置名 {@code sleepMonsterHighlightStyle}，需求 #21）。
     *
     * <p>三种都是 1.21.11 上真实可行的手段，差别与各自的实现细节写在
     * {@link ink.xiuming.xtweak.feature.SleepMonsterHighlight} 类注释第 3 节：</p>
     *
     * <ul>
     *   <li>{@link #OUTLINE} —— <b>描边轮廓</b>：借用原版实体描边通道
     *       （{@code EntityRenderState.outlineColor} → {@code OutlineBufferSource}），
     *       与原版「发光」药水效果同一条路，隔着墙也能看到轮廓。</li>
     *   <li>{@link #GLOW} —— <b>发光效果</b>：描边之上再把 {@code EntityRenderState.lightCoords}
     *       改成 {@code LightTexture.FULL_BRIGHT}，暗处也全身发亮
     *       （原版 Glowing 效果本身只有描边，所以本实现这样定义两档才有可见区别）。</li>
     *   <li>{@link #BOX} —— <b>方框</b>：在 {@code LevelRenderer.submitEntities} 出口用
     *       {@code SubmitNodeCollector.submitCustomGeometry} 提交 12 条红色线框边
     *       （{@code RenderTypes.lines()}），像 F3+B 那样会被方块正常遮挡。</li>
     * </ul>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.sleepMonsterHighlightStyle.*}（中英各一份），
     * 这样 {@code en_us} 不会显示中文；存储用的 {@code stringValue} 保持小写下划线。</p>
     */
    public enum SleepMonsterHighlightStyle implements IConfigOptionListEntry
    {
        OUTLINE("outline", "xtweak.config.value.sleepMonsterHighlightStyle.outline"),
        GLOW("glow", "xtweak.config.value.sleepMonsterHighlightStyle.glow"),
        BOX("box", "xtweak.config.value.sleepMonsterHighlightStyle.box");

        private final String value;
        private final String translationKey;

        SleepMonsterHighlightStyle(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            SleepMonsterHighlightStyle[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (SleepMonsterHighlightStyle style : values())
            {
                if (style.value.equals(value))
                {
                    return style;
                }
            }

            return this;
        }
    }

    /**
     * 自动钓鱼：钓到东西之后<b>提示方式</b>（默认动作栏）。
     *
     * <p>默认是「动作栏提示」；另有用户要求补的
     * 「钓到东西的提示方式（聊天/动作栏/音效）」。
     * 本工程不引入音效档（不额外播声音，避免和原版收竿音重复），所以只有三档。</p>
     */
    public enum FarmFishingNotify implements IConfigOptionListEntry
    {
        OFF("off", "xtweak.config.value.farmAutoFishingNotify.off"),
        ACTIONBAR("actionbar", "xtweak.config.value.farmAutoFishingNotify.actionbar"),
        CHAT("chat", "xtweak.config.value.farmAutoFishingNotify.chat");

        private final String value;
        private final String translationKey;

        FarmFishingNotify(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            FarmFishingNotify[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (FarmFishingNotify mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * 自动钓鱼：<b>只在什么天气下钓</b>（默认不限）。
     *
     * <p>判据完全走原版已同步到客户端的字段：{@code ClientLevel.isThundering()} /
     * {@code isRaining()}（javap 实测两个方法 1.21.11 都在 {@code Level} 上）。</p>
     */
    public enum FarmFishingWeather implements IConfigOptionListEntry
    {
        ANY("any", "xtweak.config.value.farmAutoFishingWeather.any"),
        RAIN("rain", "xtweak.config.value.farmAutoFishingWeather.rain"),
        THUNDER("thunder", "xtweak.config.value.farmAutoFishingWeather.thunder");

        private final String value;
        private final String translationKey;

        FarmFishingWeather(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            FarmFishingWeather[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (FarmFishingWeather weather : values())
            {
                if (weather.value.equals(value))
                {
                    return weather;
                }
            }

            return this;
        }
    }

    /**
     * 自动钓鱼：<b>只在哪个维度钓</b>（默认不限）。
     *
     * <p>判据是客户端已有的 {@code Level.dimension()}（javap 实测 1.21.11 返回
     * {@code ResourceKey<Level>}），三个原版维度各自一个常量。</p>
     */
    public enum FarmFishingDimension implements IConfigOptionListEntry
    {
        ANY("any", "xtweak.config.value.farmAutoFishingDimension.any"),
        OVERWORLD("overworld", "xtweak.config.value.farmAutoFishingDimension.overworld"),
        NETHER("nether", "xtweak.config.value.farmAutoFishingDimension.nether"),
        END("end", "xtweak.config.value.farmAutoFishingDimension.end");

        private final String value;
        private final String translationKey;

        FarmFishingDimension(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            FarmFishingDimension[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (FarmFishingDimension dimension : values())
            {
                if (dimension.value.equals(value))
                {
                    return dimension;
                }
            }

            return this;
        }
    }

    /**
     * 自动钓鱼：<b>咬钩判定方式</b>（配置项 {@code farmAutoFishingDetectionMode}，默认实体检测）。
     *
     * <p>只有两档 —— 声音检测（自定义收竿音效 / 声音来源 / 声音距离）那条路用户明确说「没必要」，
     * 所以这里<b>不存在</b> {@code SOUND} 这一档。</p>
     *
     * <ul>
     *   <li>{@link #ENTITY} —— <b>实体检测</b>（默认）：直接读浮标本体同步下来的咬钩状态
     *       {@code FishingHook.biting}（私有字段，由 {@code DATA_BITING} 驱动；javap 证据见
     *       {@code mixin/FishingHookAccessor}）。这是服务端亲口宣布的「咬了」，
     *       既不依赖阈值调参、也不依赖稳定期，判定更准更快。</li>
     *   
     * </ul>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.farmAutoFishingDetectionMode.*}（中英各一份）。</p>
     */
    public enum FarmFishingDetection implements IConfigOptionListEntry
    {
        ENTITY("entity", "xtweak.config.value.farmAutoFishingDetectionMode.entity"),
        MOTION("motion", "xtweak.config.value.farmAutoFishingDetectionMode.motion");

        private final String value;
        private final String translationKey;

        FarmFishingDetection(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            FarmFishingDetection[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (FarmFishingDetection detection : values())
            {
                if (detection.value.equals(value))
                {
                    return detection;
                }
            }

            return this;
        }
    }

    /**
     * 鞘翅拖尾的<b>取色方式</b>（配置项 {@code wingTrailColorMode}）。
     *
     * <p>另一种做法是把颜色做成 16 档自定义<b>附魔</b>
     * （{@code data/<ns>/enchantment/{color}_trail.json}），鞘翅上打了哪个就出哪个颜色。
     * 本实现只要「拖尾」不要附魔，所以改成这里两档。</p>
     *
     * <ul>
     *   <li>{@link #SOLID} —— <b>固定颜色</b>：直接用颜色选择器
     *       （{@code wingTrailColor}，ARGB）的颜色。默认档。</li>
     *   <li>{@link #RAINBOW} —— <b>彩虹循环</b>：色相按玩家自己的 tick 计数推进，
     *       速度随水平速度加快（悬停时基本不动），所以飞得越快彩带变色越快。</li>
     * </ul>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.wingTrailColorMode.*}（中英各一份），
     * 这样 {@code en_us} 不会显示中文；存储用的 {@code stringValue} 是小写下划线，
     * 与 {@link SleepMonsterHighlightStyle} 的写法一致。</p>
     */
    public enum WingTrailColorMode implements IConfigOptionListEntry
    {
        SOLID("solid", "xtweak.config.value.wingTrailColorMode.solid"),
        RAINBOW("rainbow", "xtweak.config.value.wingTrailColorMode.rainbow");

        private final String value;
        private final String translationKey;

        WingTrailColorMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            WingTrailColorMode[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (WingTrailColorMode mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * 鞘翅拖尾的<b>生效对象</b>（配置项 {@code wingTrailSpan}）。
     *
     * <p>纯客户端功能里这一项的含义与直觉略有不同：<b>所有判定都发生在本机</b>，
     * 所以「他人」指的是<b>你的客户端能看到的</b>那些玩家 ——
     * 拖尾是每个人各自在自己屏幕上画的，谁也看不到"别人给你画"的拖尾。
     * 因此这一项调的是「我这台机器上给谁画」。</p>
     *
     * <ul>
     *   <li>{@link #SELF} —— 只给自己画。默认档。</li>
     *   <li>{@link #OTHERS} —— 只给别人画（自己不画），适合截图 / 观察别人。</li>
     *   <li>{@link #ALL} —— 都画。</li>
     * </ul>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.wingTrailSpan.*}（中英各一份）。</p>
     */
    public enum WingTrailSpan implements IConfigOptionListEntry
    {
        SELF("self", "xtweak.config.value.wingTrailSpan.self"),
        OTHERS("others", "xtweak.config.value.wingTrailSpan.others"),
        ALL("all", "xtweak.config.value.wingTrailSpan.all");

        private final String value;
        private final String translationKey;

        WingTrailSpan(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            WingTrailSpan[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (WingTrailSpan span : values())
            {
                if (span.value.equals(value))
                {
                    return span;
                }
            }

            return this;
        }
    }

    /**
     * 鞘翅拖尾的<b>粒子风格</b>（配置项 {@code wingTrailStyle}）。
     *
     * <p>RIBBON / PUFF 两档不换渲染通道，只是换「怎么撒原版 {@code trail} 粒子」的参数组合 ——
     * 因为原版这条粒子线本身没有可调的硬度 / 衰减参数，能变的只有
     * 密度与随机散布（见 {@code feature/WingTrailParticles} 类注释）。
     * 第三档 {@link #CONTOUR} 是 2026-10-17 C-2 新增的<b>自绘网格</b>路线（见第 11 节）。</p>
     *
     * <ul>
     *   <li>{@link #RIBBON} —— <b>彩带</b>：粒子<b>贴着</b>贝塞尔曲线撒，
     *       点位密，连成一条连续的带子。与常见观感一致，也是默认档。</li>
     *   <li>{@link #PUFF} —— <b>雾团</b>：粒子点位稀疏（约彩带的 1/3），
     *       但每个都带一个球面随机偏移，看起来是一团蓬松的雾而不是线。
     *       常见的 {@code big_trail} 附魔就是这个观感，本实现把它变成一个风格档。</li>
     *   <li>{@link #CONTOUR} —— <b>真丝带（三角带网格）</b>：<b>不撒粒子</b>，
     *       把左右两条线的历史点按「切线 × 视线」展开成三角带 quad，经
     *       {@code collector.submitCustomGeometry} 走原版管线自绘。
     *       与光影（Iris）的兼容性未实测，属未验证项。</li>
     * </ul>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.wingTrailStyle.*}（中英各一份）。</p>
     */
    public enum WingTrailStyle implements IConfigOptionListEntry
    {
        RIBBON("ribbon", "xtweak.config.value.wingTrailStyle.ribbon"),
        PUFF("puff", "xtweak.config.value.wingTrailStyle.puff"),
        CONTOUR("contour", "xtweak.config.value.wingTrailStyle.contour");

        private final String value;
        private final String translationKey;

        WingTrailStyle(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            WingTrailStyle[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (WingTrailStyle style : values())
            {
                if (style.value.equals(value))
                {
                    return style;
                }
            }

            return this;
        }
    }

    /**
     * <b>展示框渲染优化的隐藏模式</b>（2026-10-20 新增）。
     *
     * <p>与 {@code PersonalConfig.ItemFrameOptimization.MODE} 对应；显示名走语言文件
     * {@code xtweak.config.value.itemFrameRenderMode.*}（中英各一份）。</p>
     */
    public enum ItemFrameRenderMode implements IConfigOptionListEntry
    {
        KEEP_VISIBLE("keep_visible", "xtweak.config.value.itemFrameRenderMode.keepVisible"),
        MAPS_ONLY("maps_only", "xtweak.config.value.itemFrameRenderMode.mapsOnly"),
        ALL_ITEMS("all_items", "xtweak.config.value.itemFrameRenderMode.allItems");

        private final String value;
        private final String translationKey;

        ItemFrameRenderMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            ItemFrameRenderMode[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (ItemFrameRenderMode mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * <b>日志等级</b>（2026-10-20 新增，用于「调试」分类下的「日志等级」配置）。
     *
     * <h2>为什么需要它（来自经验库 cfg-01）</h2>
     *
     * <p>本工程的 {@code XtweakLog.debug(...)} 原来只受 malilib 的
     * {@code LOGGER.isDebugEnabled()} 控制。而<b>「日志被开关屏蔽」与「代码没执行」在观测上
     * 完全不可区分</b> —— 按关键字统计得到 0 条就误判成「没生效」，白跑一轮。</p>
     *
     * <p>所以把等级做成显式档位，由本模组自己决定输出哪一级，并在
     * <b>界面里可见</b>（玩家/排查者能确认「现在是什么等级」）：</p>
     *
     * <ul>
     *   <li>{@code QUIET} —— 只输出 WARN / ERROR（默认）。日常游玩不刷屏；</li>
     *   <li>{@code NORMAL} —— 加上 INFO（关键流程：批量开始/结束、拒绝原因）；</li>
     *   <li>{@code VERBOSE} —— 加上 DEBUG（逐格/逐帧诊断，排查问题用）；</li>
     *   <li>{@code TRACE} —— 加上 TRACE（最细，含内部状态变化）。</li>
     * </ul>
     *
     * <p><b>不变的铁律</b>：{@code WARN} / {@code ERROR} 永远输出，<b>不受任何档位影响</b> ——
     * 失败原因、残留、拦截记录这类"决定性证据"必须始终可见（cfg-01 的核心）。</p>
     */
    public enum LogLevel implements IConfigOptionListEntry
    {
        QUIET("quiet", "xtweak.config.value.logLevel.quiet"),
        NORMAL("normal", "xtweak.config.value.logLevel.normal"),
        VERBOSE("verbose", "xtweak.config.value.logLevel.verbose"),
        TRACE("trace", "xtweak.config.value.logLevel.trace");

        private final String value;
        private final String translationKey;

        LogLevel(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            LogLevel[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (LogLevel level : values())
            {
                if (level.value.equals(value))
                {
                    return level;
                }
            }

            return this;
        }
    }

    /**
     * 穿牌开箱的生效范围（2026-10-20 新增）。
     *
     * <p>空手 = 主手为空；持有物品 = 主手拿着物品；均有 = 不限制。</p>
     */
    public enum SignClickThroughScope implements IConfigOptionListEntry
    {
        EMPTY_HAND("empty_hand", "xtweak.config.value.signClickThroughScope.emptyHand"),
        HOLDING_ITEM("holding_item", "xtweak.config.value.signClickThroughScope.holdingItem"),
        BOTH("both", "xtweak.config.value.signClickThroughScope.both");

        private final String value;
        private final String translationKey;

        SignClickThroughScope(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int id = this.ordinal();
            int next = forward ? id + 1 : id - 1;
            SignClickThroughScope[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (SignClickThroughScope mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * 「容器填充」的填充类型。
     */
    public enum ContainerFillType implements IConfigOptionListEntry
    {
        SINGLE("single", "xtweak.config.value.containerFillType.single"),
        AB("ab", "xtweak.config.value.containerFillType.ab");

        private final String value;
        private final String translationKey;

        ContainerFillType(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int next = this.ordinal() + (forward ? 1 : -1);

            if (next >= values().length) next = 0;
            if (next < 0) next = values().length - 1;

            return values()[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (ContainerFillType type : values())
            {
                if (type.value.equalsIgnoreCase(value) || type.name().equalsIgnoreCase(value))
                {
                    return type;
                }
            }

            return this;
        }
    }

    /**
     * 「范围填充」的填充模式。
     */
    public enum AreaFillMode implements IConfigOptionListEntry
    {
        NORMAL("normal", "xtweak.config.value.areaFillMode.normal"),
        MOSAIC("mosaic", "xtweak.config.value.areaFillMode.mosaic"),
        /**
         * 替换模式：两种方块 —— 第一个是**替换用的方块**（要放下去的），
         * 第二个是**要被替换的方块**（只处理原来是它的格子）。
         *
         * <p>逐格处理：原来是要被替换的那种 ⇒ 拆掉它、再放下替换用方块；别的方块一律不碰。
         * 等价于「按方块类型筛选 + 破坏后填充」，所以<b>不受「只填充空气」限制</b>。</p>
         */
        REPLACE("replace", "xtweak.config.value.areaFillMode.replace");

        private final String value;
        private final String translationKey;

        AreaFillMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int next = this.ordinal() + (forward ? 1 : -1);

            if (next >= values().length) next = 0;
            if (next < 0) next = values().length - 1;

            return values()[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (AreaFillMode mode : values())
            {
                if (mode.value.equalsIgnoreCase(value) || mode.name().equalsIgnoreCase(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * 「范围填充」的填充类型：只处理空气 / 破坏原有方块后替换。
     */
    public enum AreaFillFillType implements IConfigOptionListEntry
    {
        AIR_ONLY("air_only", "xtweak.config.value.areaFillFillType.airOnly"),
        REPLACE("replace", "xtweak.config.value.areaFillFillType.replace");

        private final String value;
        private final String translationKey;

        AreaFillFillType(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int next = this.ordinal() + (forward ? 1 : -1);

            if (next >= values().length) next = 0;
            if (next < 0) next = values().length - 1;

            return values()[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (AreaFillFillType type : values())
            {
                if (type.value.equalsIgnoreCase(value) || type.name().equalsIgnoreCase(value))
                {
                    return type;
                }
            }

            return this;
        }
    }

    /**
     * 实体数量显示：统计哪些实体。
     *
     * <ul>
     *   <li>{@link #ALL} —— <b>全部实体</b>：掉落物、投射物、载具、经验球等都算；</li>
     *   <li>{@link #LIVING} —— <b>仅生物</b>：只统计 {@code LivingEntity}（玩家、怪物、动物、盔甲架…）。</li>
     * </ul>
     *
     * <p>显示名走语言文件 {@code xtweak.config.value.entityCountMode.*}（中英各一份），
     * 存储用的 {@code stringValue} 保持小写，和本文件其它模式枚举一致。</p>
     */
    public enum EntityCountMode implements IConfigOptionListEntry
    {
        ALL("all", "xtweak.config.value.entityCountMode.all"),
        LIVING("living", "xtweak.config.value.entityCountMode.living");

        private final String value;
        private final String translationKey;

        EntityCountMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int next = this.ordinal() + (forward ? 1 : -1);

            if (next >= values().length) next = 0;
            if (next < 0) next = values().length - 1;

            return values()[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (EntityCountMode mode : values())
            {
                if (mode.value.equalsIgnoreCase(value) || mode.name().equalsIgnoreCase(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    /**
     * 实体数量显示：名单怎么用。
     *
     * <ul>
     *   <li>{@link #BLACKLIST} —— <b>黑名单</b>：名单里的实体 <b>不</b> 统计，其它都统计；</li>
     *   <li>{@link #WHITELIST} —— <b>白名单</b>：<b>只</b>统计名单里的实体。</li>
     * </ul>
     *
     * <p>实体与物品各有一份名单（掉落物展开后按物品类型统计，两套注册名可能重名，
     * 例如 {@code minecraft:arrow} 既是实体也是物品），所以这里只决定「用哪一套名单」，
     * 具体名单在配置里分开维护。</p>
     */
    public enum EntityCountFilterMode implements IConfigOptionListEntry
    {
        BLACKLIST("blacklist", "xtweak.config.value.entityCountFilterMode.blacklist"),
        WHITELIST("whitelist", "xtweak.config.value.entityCountFilterMode.whitelist");

        private final String value;
        private final String translationKey;

        EntityCountFilterMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        @Override
        public String getStringValue()
        {
            return this.value;
        }

        @Override
        public String getDisplayName()
        {
            return StringUtils.translate(this.translationKey);
        }

        @Override
        public IConfigOptionListEntry cycle(boolean forward)
        {
            int next = this.ordinal() + (forward ? 1 : -1);

            if (next >= values().length) next = 0;
            if (next < 0) next = values().length - 1;

            return values()[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (EntityCountFilterMode mode : values())
            {
                if (mode.value.equalsIgnoreCase(value) || mode.name().equalsIgnoreCase(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }
}

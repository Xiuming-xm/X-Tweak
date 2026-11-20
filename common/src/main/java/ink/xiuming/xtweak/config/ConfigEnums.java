package ink.xiuming.xtweak.config;

import fi.dy.masa.malilib.config.IConfigOptionListEntry;
import fi.dy.masa.malilib.util.StringUtils;

public class ConfigEnums
{

    public enum ModListScrollMode implements IConfigOptionListEntry
    {
        DISABLED("disabled", "xtweak.config.value.modListScrollMode.disabled"),
        REMEMBER_RECENT("remember_recent", "xtweak.config.value.modListScrollMode.remember_recent"),
        REMEMBER_SCROLL("remember_scroll", "xtweak.config.value.modListScrollMode.remember_scroll");

        private final String value;
        private final String translationKey;

        ModListScrollMode(String value, String translationKey)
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

    public enum ScanStructureMode implements IConfigOptionListEntry
    {
        ALL("all", "xtweak.config.value.scanStructureMode.all"),
        LIMITED("limited", "xtweak.config.value.scanStructureMode.limited");

        private final String value;
        private final String translationKey;

        ScanStructureMode(String value, String translationKey)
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

    public enum DropStyleMode implements IConfigOptionListEntry
    {
        PHYSICS("physics", "xtweak.config.value.dropStyleMode.physics"),
        PHYSICS_MERGED("physics_merged", "xtweak.config.value.dropStyleMode.physicsMerged"),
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
        OPTION_A("option_a", "xtweak.config.value.exampleOption.option_a"),
        OPTION_B("option_b", "xtweak.config.value.exampleOption.option_b"),
        OPTION_C("option_c", "xtweak.config.value.exampleOption.option_c"),
        OPTION_D("option_d", "xtweak.config.value.exampleOption.option_d");

        private final String value;
        private final String translationKey;

        ExampleOption(String value, String translationKey)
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

    public enum GlintMode implements IConfigOptionListEntry
    {
        FIXED("fixed", "xtweak.config.value.enchantGlintMode.fixed"),
        RAINBOW("rainbow", "xtweak.config.value.enchantGlintMode.rainbow");

        private final String value;
        private final String translationKey;

        GlintMode(String value, String translationKey)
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
            GlintMode[] values = values();

            if (next >= values.length) next = 0;
            if (next < 0) next = values.length - 1;

            return values[next];
        }

        @Override
        public IConfigOptionListEntry fromString(String value)
        {
            for (GlintMode mode : values())
            {
                if (mode.value.equals(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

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

    public enum AreaFillMode implements IConfigOptionListEntry
    {
        NORMAL("normal", "xtweak.config.value.areaFillMode.normal"),
        MOSAIC("mosaic", "xtweak.config.value.areaFillMode.mosaic"),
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

    public enum EntityCountMode implements IConfigOptionListEntry
    {
        ALL("all", "xtweak.config.value.entityCountMode.all"),
        FILTERED("filtered", "xtweak.config.value.entityCountMode.filtered");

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

    public enum ListFilterMode implements IConfigOptionListEntry
    {
        BLACKLIST("blacklist", "xtweak.config.value.listFilterMode.blacklist"),
        WHITELIST("whitelist", "xtweak.config.value.listFilterMode.whitelist");

        private final String value;
        private final String translationKey;

        ListFilterMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        public boolean isWhitelist()
        {
            return this == WHITELIST;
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
            for (ListFilterMode mode : values())
            {
                if (mode.value.equalsIgnoreCase(value) || mode.name().equalsIgnoreCase(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    public enum ListIconSizeMode implements IConfigOptionListEntry
    {
        AUTO("auto", "xtweak.config.value.listIconSizeMode.auto"),
        MANUAL("manual", "xtweak.config.value.listIconSizeMode.manual");

        private final String value;
        private final String translationKey;

        ListIconSizeMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        public boolean isAuto()
        {
            return this == AUTO;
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
            for (ListIconSizeMode mode : values())
            {
                if (mode.value.equalsIgnoreCase(value) || mode.name().equalsIgnoreCase(value))
                {
                    return mode;
                }
            }

            return this;
        }
    }

    public enum PreSupplyThresholdMode implements IConfigOptionListEntry
    {
        MANUAL("manual", "xtweak.config.value.preSupplyThresholdMode.manual"),
        DYNAMIC("dynamic", "xtweak.config.value.preSupplyThresholdMode.dynamic");

        private final String value;
        private final String translationKey;

        PreSupplyThresholdMode(String value, String translationKey)
        {
            this.value = value;
            this.translationKey = translationKey;
        }

        public boolean isDynamic()
        {
            return this == DYNAMIC;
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
            for (PreSupplyThresholdMode mode : values())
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
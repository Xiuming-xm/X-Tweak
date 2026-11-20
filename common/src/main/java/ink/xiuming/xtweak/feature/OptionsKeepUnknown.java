package ink.xiuming.xtweak.feature;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;

import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.XTweakConfigs;

public final class OptionsKeepUnknown
{
    private static final char SEPARATOR = ':';

    private static final Map<String, String> PENDING = new LinkedHashMap<>();

    private static File LAST_FILE;

    private OptionsKeepUnknown()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.REMEMBER_MY_TXT.getBooleanValue();
    }

    public static void onLoad(File optionsFile, CompoundTag fixedOptions)
    {
        LAST_FILE = optionsFile;

        PENDING.clear();

        if (fixedOptions == null)
        {
            return;
        }

        for (String key : fixedOptions.keySet())
        {
            if (key.isEmpty() || key.indexOf(SEPARATOR) >= 0)
            {
                continue;
            }

            fixedOptions.getString(key).ifPresent(value -> PENDING.put(key, value));
        }

        PENDING.remove("version");
    }

    public static void onSave(File optionsFile)
    {
        if (isEnabled() == false || PENDING.isEmpty() || optionsFile == null)
        {
            return;
        }

        try
        {
            writeBack(optionsFile);
        }
        catch (IOException | RuntimeException e)
        {
            XtweakLog.error("按键绑定记忆", "补写 options.txt",
                    "补写失败，本次未保留未识别的选项（原版保存流程已正常结束，不影响游戏）", e);
        }
    }

    public static void repairAfterConfigLoaded()
    {
        File optionsFile = LAST_FILE;

        if (optionsFile != null)
        {
            onSave(optionsFile);
        }
    }

    private static void writeBack(File optionsFile) throws IOException
    {
        List<String> existingLines = Files.readAllLines(optionsFile.toPath(), StandardCharsets.UTF_8);
        Set<String> existingKeys = new LinkedHashSet<>();

        for (String line : existingLines)
        {
            int separatorIndex = line.indexOf(SEPARATOR);

            if (separatorIndex > 0)
            {
                existingKeys.add(line.substring(0, separatorIndex));
            }
        }

        Map<String, String> missing = new LinkedHashMap<>();

        for (Map.Entry<String, String> entry : PENDING.entrySet())
        {
            if (existingKeys.contains(entry.getKey()) == false)
            {
                missing.put(entry.getKey(), entry.getValue());
            }
        }

        if (missing.isEmpty())
        {
            return;
        }

        for (Map.Entry<String, String> entry : missing.entrySet())
        {
            existingLines.add(entry.getKey() + SEPARATOR + entry.getValue());
        }

        Files.write(optionsFile.toPath(), existingLines, StandardCharsets.UTF_8);

        if (PersonalConfig.OptionsKeepUnknown.ANNOUNCE.getBooleanValue())
        {
            XtweakLog.info("按键绑定记忆", "补写完成", "已把 {} 条原版不认识的选项补写回 options.txt", missing.size());
        }
        else
        {
            XtweakLog.debug("按键绑定记忆", "补写完成", "已把 {} 条原版不认识的选项补写回 options.txt", missing.size());
        }
    }

}

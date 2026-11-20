package ink.xiuming.xtweak.feature.seedmap;

import java.util.Locale;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.Component;

import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;

public final class SeedMapCommand
{
    private static final String LOG_TAG = SeedMapFeature.LOG_TAG;

    private static final String ROOT = "xt";

    private static final String ROOT_ALT = "xtweak";

    private static final String SUB = "sml";

    private static final String SUB_SEED = "seed";

    private static final java.util.Set<String> CLEAR_WORDS = java.util.Set.of(
            "clear", "reset", "off", "none", "-", "清空", "清除", "重置");

    /** 补全只往当前连接的命令树里挂一次；换连接（重进世界 / 换服）后重新挂。 */
    private static Object suggestionsDispatcher;

    private SeedMapCommand()
    {
    }

    /**
     * 原来靠 mixin 在命令树包到达时挂补全；改成热加载插件后不再有 mixin，
     * 由插件 tick 在进世界后调用一次（补全失败只影响提示，不影响命令执行）。
     */
    public static void ensureSuggestions(Minecraft client)
    {
        if (SeedMapPlugin.isActive() == false || client == null)
        {
            return;
        }

        ClientPacketListener connection = client.getConnection();

        if (connection == null)
        {
            suggestionsDispatcher = null;

            return;
        }

        CommandDispatcher<ClientSuggestionProvider> dispatcher;

        try
        {
            dispatcher = connection.getCommands();
        }
        catch (Throwable ignored)
        {
            return;
        }

        if (dispatcher == null || dispatcher == suggestionsDispatcher)
        {
            return;
        }

        registerSuggestions(dispatcher);
        suggestionsDispatcher = dispatcher;
    }


    public static boolean intercept(String command)
    {
        if (SeedMapPlugin.isActive() == false)
        {
            return false;
        }

        String[] tokens = split(command);

        if (tokens.length < 2 || isRoot(tokens[0]) == false)
        {
            return false;
        }

        boolean seed = SUB_SEED.equalsIgnoreCase(tokens[1]);

        if (seed == false && SUB.equalsIgnoreCase(tokens[1]) == false)
        {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        try
        {
            if (seed)
            {
                executeSeed(client, tokens);
            }
            else
            {
                execute(client, tokens);
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "命令", "/{} {} 处理失败：{}", ROOT, tokens[1], throwable.toString());
            chat(client, Component.literal("§c种子地图命令出错：" + throwable));
        }

        return true;
    }

    private static void execute(Minecraft client, String[] tokens)
    {
        if (tokens.length < 3)
        {
            usage(client);

            return;
        }

        String sub = tokens[2].toLowerCase(Locale.ROOT);

        switch (sub)
        {
            case "next" -> SeedMapLocate.next(client);
            case "biome" -> locateBiome(client, tokens);
            case "structure" -> locateStructure(client, tokens);
            default ->
            {
                chat(client, SeedMapLocateTexts.unknownSub(tokens[2]));
                usage(client);
            }
        }
    }

    private static void locateBiome(Minecraft client, String[] tokens)
    {
        String query = join(tokens, 3);

        if (query.isEmpty())
        {
            chat(client, SeedMapLocateTexts.noArgumentBiome());

            return;
        }

        int biome = SeedMapPalette.idOfLoose(query);

        if (biome < 0)
        {
            chat(client, SeedMapLocateTexts.unknownBiome(query));

            return;
        }

        SeedMapLocate.locateBiome(client, biome, query);
    }

    private static void locateStructure(Minecraft client, String[] tokens)
    {
        String query = join(tokens, 3);

        if (query.isEmpty())
        {
            chat(client, SeedMapLocateTexts.noArgumentStructure());

            return;
        }

        SeedMapStructure type = resolveStructure(query);

        if (type == null)
        {
            chat(client, SeedMapLocateTexts.unknownStructure(query));

            return;
        }

        SeedMapLocate.locateStructure(client, type, query);
    }


    private static void executeSeed(Minecraft client, String[] tokens)
    {
        String raw = join(tokens, 2);

        if (raw.isEmpty())
        {
            showSeed(client);

            return;
        }

        boolean literal = raw.startsWith("=");
        String seedText = literal ? raw.substring(1).trim() : raw;

        if (seedText.isEmpty())
        {
            chat(client, SeedMapLocateTexts.seedInvalid(raw));

            return;
        }

        if (literal == false && CLEAR_WORDS.contains(seedText.toLowerCase(Locale.ROOT)))
        {
            SeedMapConfigs.SEED.setStringValue("");
            persistSeed();
            chat(client, SeedMapLocateTexts.seedCleared());

            return;
        }

        Long seed = SeedMapFeature.parseSeed(seedText);

        if (seed == null)
        {
            chat(client, SeedMapLocateTexts.seedInvalid(raw));

            return;
        }

        SeedMapConfigs.SEED.setStringValue(seedText);
        persistSeed();
        chat(client, SeedMapLocateTexts.seedSet(seedText, String.valueOf(seed)));
        chat(client, SeedMapLocateTexts.seedSaved());
    }

    private static void persistSeed()
    {
        try
        {
            XTweakConfigHandler.saveNow();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "命令", "种子写盘失败（本次会话内仍然生效）：{}", throwable.toString());
        }

        try
        {
            ConfigLiveUpdate.markChanged();
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void showSeed(Minecraft client)
    {
        Long manual = SeedMapFeature.manualSeed();

        if (manual != null)
        {
            chat(client, SeedMapLocateTexts.seedCurrent(String.valueOf(manual),
                    SeedMapLocateTexts.sourceManual()));

            return;
        }

        try
        {
            if (SeedMapConfigs.REMEMBER_PER_WORLD.getBooleanValue())
            {
                Long stored = SeedMapStore.get(SeedMapWorldKey.current());

                if (stored != null)
                {
                    chat(client, SeedMapLocateTexts.seedCurrent(String.valueOf(stored),
                            SeedMapLocateTexts.sourceStored()));

                    return;
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        Long level = SeedMapFeature.levelSeed();

        if (level != null)
        {
            chat(client, SeedMapLocateTexts.seedCurrent(String.valueOf(level),
                    SeedMapLocateTexts.sourceLevel()));

            return;
        }

        chat(client, SeedMapLocateTexts.seedNone());
    }

    static SeedMapStructure resolveStructure(String text)
    {
        String query = text.trim();

        if (query.isEmpty())
        {
            return null;
        }

        String bare = query.toLowerCase(Locale.ROOT).startsWith("minecraft:")
                ? query.substring("minecraft:".length())
                : query;

        SeedMapStructure direct = SeedMapStructure.byId(bare);

        if (direct != null)
        {
            return direct;
        }

        String squashed = squash(query);

        for (SeedMapStructure type : SeedMapStructure.values())
        {
            if (type.displayName().equalsIgnoreCase(query)
                    || squash(type.displayName()).equalsIgnoreCase(squashed)
                    || squash(type.id()).equalsIgnoreCase(squashed))
            {
                return type;
            }
        }

        return null;
    }


    public static void registerSuggestions(CommandDispatcher<ClientSuggestionProvider> dispatcher)
    {
        if (SeedMapPlugin.isActive() == false)
        {
            return;
        }

        if (dispatcher == null)
        {
            return;
        }

        try
        {
            registerUnder(dispatcher, ROOT);
            registerUnder(dispatcher, ROOT_ALT);
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_TAG, "命令", "挂补全失败（不影响使用）：{}", throwable.toString());
        }
    }

    private static void registerUnder(CommandDispatcher<ClientSuggestionProvider> dispatcher, String root)
    {
        dispatcher.register(LiteralArgumentBuilder.<ClientSuggestionProvider>literal(root)
                .then(LiteralArgumentBuilder.<ClientSuggestionProvider>literal(SUB_SEED)
                        .then(RequiredArgumentBuilder
                                .<ClientSuggestionProvider, String>argument("种子", StringArgumentType.greedyString())
                                .suggests(seedSuggestions())))
                .then(LiteralArgumentBuilder.<ClientSuggestionProvider>literal(SUB)
                        .then(LiteralArgumentBuilder.<ClientSuggestionProvider>literal("biome")
                                .then(RequiredArgumentBuilder
                                        .<ClientSuggestionProvider, String>argument("群系", StringArgumentType.greedyString())
                                        .suggests(biomeSuggestions())))
                        .then(LiteralArgumentBuilder.<ClientSuggestionProvider>literal("structure")
                                .then(RequiredArgumentBuilder
                                        .<ClientSuggestionProvider, String>argument("结构", StringArgumentType.greedyString())
                                        .suggests(structureSuggestions())))
                        .then(LiteralArgumentBuilder.<ClientSuggestionProvider>literal("next"))));
    }

    private static SuggestionProvider<ClientSuggestionProvider> biomeSuggestions()
    {
        return (CommandContext<ClientSuggestionProvider> context, SuggestionsBuilder builder) ->
        {
            String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);

            for (int id = 0; id < SeedMapPalette.count(); id++)
            {
                String key = SeedMapPalette.shortNameOf(id);

                if (key == null)
                {
                    continue;
                }

                suggest(builder, key, remaining);
                suggest(builder, SeedMapPalette.nameOf(id), remaining);
            }

            return builder.buildFuture();
        };
    }

    private static SuggestionProvider<ClientSuggestionProvider> structureSuggestions()
    {
        return (CommandContext<ClientSuggestionProvider> context, SuggestionsBuilder builder) ->
        {
            String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);

            for (SeedMapStructure type : SeedMapStructure.values())
            {
                suggest(builder, type.id(), remaining);
                suggest(builder, type.displayName(), remaining);
            }

            return builder.buildFuture();
        };
    }

    private static SuggestionProvider<ClientSuggestionProvider> seedSuggestions()
    {
        return (CommandContext<ClientSuggestionProvider> context, SuggestionsBuilder builder) ->
        {
            String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);

            try
            {
                Long current = SeedMapFeature.currentSeed();

                if (current != null)
                {
                    suggest(builder, String.valueOf(current), remaining);
                }
            }
            catch (Throwable ignored)
            {
            }

            suggest(builder, "clear", remaining);

            return builder.buildFuture();
        };
    }

    private static void suggest(SuggestionsBuilder builder, String candidate, String remaining)
    {
        if (candidate == null || candidate.isEmpty())
        {
            return;
        }

        if (remaining.isEmpty() || candidate.toLowerCase(Locale.ROOT).startsWith(remaining))
        {
            builder.suggest(candidate);
        }
    }


    private static String[] split(String command)
    {
        if (command == null)
        {
            return new String[0];
        }

        String text = command.trim();

        if (text.startsWith("/"))
        {
            text = text.substring(1).trim();
        }

        return text.isEmpty() ? new String[0] : text.split("\\s+");
    }

    private static boolean isRoot(String token)
    {
        return ROOT.equalsIgnoreCase(token) || ROOT_ALT.equalsIgnoreCase(token);
    }

    private static String join(String[] tokens, int from)
    {
        if (from >= tokens.length)
        {
            return "";
        }

        StringBuilder builder = new StringBuilder();

        for (int i = from; i < tokens.length; i++)
        {
            if (builder.length() > 0)
            {
                builder.append(' ');
            }

            builder.append(tokens[i]);
        }

        return builder.toString().trim();
    }

    private static String squash(String text)
    {
        StringBuilder builder = new StringBuilder(text.length());

        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);

            if (Character.isWhitespace(c) || c == '_' || c == '-')
            {
                continue;
            }

            builder.append(Character.toLowerCase(c));
        }

        return builder.toString();
    }

    private static void usage(Minecraft client)
    {
        for (Component line : SeedMapLocateTexts.usage())
        {
            chat(client, line);
        }
    }

    private static void chat(Minecraft client, Component message)
    {
        try
        {
            client.gui.getChat().addMessage(message);
        }
        catch (Throwable ignored)
        {
        }
    }
}

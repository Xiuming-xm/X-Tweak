package ink.xiuming.xtweak.feature.litematica.preview;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

public class SchematicPreviewCache {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   public static final Map<String, ItemIconState> ICONS = new HashMap<>();
   private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("schematicpreview_cache.json");
   private static boolean dirty;

   public static void markDirty() {
      dirty = true;
   }

   public static void loadOrCreate() {
      if (Files.exists(PATH)) {
         load();
      } else {
         forceSave();
      }
   }

   public static void load() {
      if (Files.exists(PATH)) {
         try (Reader reader = new InputStreamReader(Files.newInputStream(PATH))) {
            decode(JsonParser.parseReader(reader).getAsJsonObject());
         } catch (Exception var5) {
            SchematicPreview.LOGGER.warn("Cache load exception {}", PATH, var5);
         }
      }
   }

   public static void save() {
      if (dirty) {
         forceSave();
      }
   }

   public static void forceSave() {
      dirty = false;

      try {
         JsonObject json = new JsonObject();
         encode(json);

         try (Writer writer = new OutputStreamWriter(Files.newOutputStream(PATH))) {
            GSON.toJson(json, writer);
         }
      } catch (Exception var6) {
         SchematicPreview.LOGGER.warn("Cache save exception {}", PATH, var6);
      }
   }

   private static void decode(JsonObject json) {
      ICONS.clear();
      JsonObject icons = json.getAsJsonObject("icons");
      if (icons != null) {
         icons.asMap().forEach((k, v) -> ItemIconState.CODEC.decode(JsonOps.INSTANCE, v).ifSuccess(p -> ICONS.put(k, (ItemIconState)p.getFirst())));
      }
   }

   private static void encode(JsonObject json) {
      JsonObject icons = new JsonObject();
      ICONS.forEach((k, v) -> ItemIconState.CODEC.encodeStart(JsonOps.INSTANCE, v).ifSuccess(j -> icons.add(k, j)));
      json.add("icons", icons);
   }
}

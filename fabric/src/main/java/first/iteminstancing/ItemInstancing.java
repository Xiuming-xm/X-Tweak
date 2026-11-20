package first.iteminstancing;

import first.iteminstancing.client.ItemBatchRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;

public final class ItemInstancing implements ClientModInitializer {
    public static final first.iteminstancing.compat.IrisCompatibility IRIS = new first.iteminstancing.compat.IrisCompatibility();
    public static final first.iteminstancing.compat.SodiumCompatibility SODIUM = new first.iteminstancing.compat.SodiumCompatibility();
    public static final first.iteminstancing.compat.DroppedItemCompatibility DROPPED = new first.iteminstancing.compat.DroppedItemCompatibility();
    public static final first.iteminstancing.client.GenericItemRenderer GENERIC = new first.iteminstancing.client.GenericItemRenderer();
    public static final first.iteminstancing.client.GenericShadowRenderer SHADOWS = new first.iteminstancing.client.GenericShadowRenderer();
    public static final ItemBatchRenderer RENDERER = new ItemBatchRenderer();
    public static final Settings CONFIG = new Settings();

    @Override
    public void onInitializeClient() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public Identifier getFabricId() {
                return Identifier.fromNamespaceAndPath("iteminstancing", "meshes");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                invalidate();
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> invalidate());
        WorldRenderEvents.AFTER_ENTITIES.register(context -> RENDERER.flush(context.worldState().cameraRenderState));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> invalidate());
    }

    // Fabric 的断开事件可能在网络线程触发，GL 资源统一回到渲染线程释放
    private static void invalidate() {
        if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            RENDERER.invalidate();
            GENERIC.invalidate();
            SHADOWS.invalidate();
        } else net.minecraft.client.Minecraft.getInstance().execute(ItemInstancing::invalidate);
    }

    // 配置由 X-Tweak 的「ItemInstancing 物品渲染实例化（测试）」子项驱动，ItemInstancing 不再自带界面/配置文件。
    public static final class Settings {
        public final Value<Boolean> enabled = new Value<>(true);
        public final Value<Boolean> optimizeDroppedItems = new Value<>(false);
        public final Value<Boolean> physicalDroppedItems = new Value<>(false);
        public final Value<Boolean> skipVisibilityChecks = new Value<>(true);
        public final Value<Double> cacheUpdateBudgetMs = new Value<>(2.0D);

        private Settings() {
        }
    }

    public static final class Value<T> {
        private volatile T value;

        private Value(T defaultValue) {
            this.value = defaultValue;
        }

        public T get() {
            return value;
        }

        public void set(T value) {
            this.value = value;
        }
    }
}

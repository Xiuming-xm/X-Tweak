package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import fi.dy.masa.litematica.util.EntityUtils;
import ink.xiuming.xtweak.feature.litematica.SurvivalToolModes;
import net.minecraft.world.entity.player.Player;

/**
 * <b>生存全投影功能 —— 第二层：解掉「执行时」的创造模式校验</b>。
 *
 * <h2>为什么要单独做这一层</h2>
 *
 * <p>第一层（{@link LitematicaSurvivalToolModeMixin}）只让<b>工具模式能切换</b>；
 * 真正执行时 Litematica 还会各自再查一次创造模式，查不到就只弹一句
 * {@code litematica.error.generic.creative_mode_only} 然后<b>直接返回</b>。
 * 用户实测：「可以切换，但执行好像还有一次校验」—— 就是这个。</p>
 *
 * <h2>校验点（javap 实测，Litematica 0.26.16，全 jar 只有 6 处调用）</h2>
 *
 * <pre>
 * ToolUtils.fillSelectionVolumes(Minecraft, BlockState, BlockState)        偏移 11 → 355 报错
 * ToolUtils.deleteSelectionVolumes(AreaSelection, boolean, …, Minecraft)   偏移 11 → 329 报错
 * SchematicUtils.moveCurrentlySelectedWorldRegionTo(BlockPos, Minecraft)   偏移 11 →  20 报错
 * SchematicPlacementManager.pastePlacementToWorld(…, Minecraft)            偏移 13 → 344 报错
 * SchematicProject.pasteToWorld()                                          偏移 22 →  31 报错
 * InventoryUtils（没有任何报错文案，纯行为判定）
 * </pre>
 *
 * <p>六处<b>全都</b>是同一个静态谓词：{@code EntityUtils.isCreativeMode(Player)}。
 * 而且整个 jar 里引用它的类<b>只有 7 个</b>（含它自己），所以直接改这一个方法
 * 既是最省事的，影响面也是可数的 —— 不会像「全局假装创造」那样波及无关逻辑。</p>
 *
 * <h2>边界</h2>
 *
 * <ul>
 *   <li><b>只改客户端判定</b>：不写 {@code PlayerAbilities}、不发包、不动服务端；
 *       需要权限的操作到服务端仍会被原样拒绝（用户口径：跟原版一样失败即可）。</li>
 *   <li>开关关闭时 {@code isCreativeMode} 原样返回，逐字回原版。</li>
 * </ul>
 */
@Mixin(value = EntityUtils.class, remap = false)
public abstract class LitematicaCreativeCheckMixin
{
    /**
     * 把「这个玩家是不是创造模式」的判定在开关打开时改成 {@code true}。
     *
     * <p>{@code isCreativeMode} 是 {@code static}，所以回调也必须是 {@code static}；
     * 返回 {@code boolean} ⇒ 用 {@code CallbackInfoReturnable<Boolean>} + {@code setReturnValue}。</p>
     */
    @Inject(method = "isCreativeMode", at = @At("RETURN"), cancellable = true)
    private static void xtweak$pretendCreative(Player player, CallbackInfoReturnable<Boolean> cir)
    {
        if (SurvivalToolModes.isEnabled())
        {
            cir.setReturnValue(Boolean.TRUE);
        }
    }
}
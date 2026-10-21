package ink.xiuming.xtweak.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.item.CreativeModeTab;

import ink.xiuming.xtweak.feature.InventorySearchMemory;

/**
 * 「创造模式物品栏搜索词记忆」的注入点（目标版本 {@code 1.21.11}）。
 *
 * <h2>一、目标类型的 class / interface 身份（javap 实测）</h2>
 *
 * <p>目标 {@code net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen}：</p>
 *
 * <pre>
 * // javap -p -cp &lt;1.21.11 官方映射 jar&gt; net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
 * public class net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
 *        extends net.minecraft.client.gui.screens.inventory.AbstractContainerScreen&lt;...$ItemPickerMenu&gt;
 * </pre>
 *
 * <p><b>是 class（不是 interface）</b>，所以本 mixin <b>必须写成 class</b>
 * （这里是 {@code abstract class}，因为下面有一个 {@code @Shadow abstract} 方法）。
 * 若把目标是 class 的 mixin 写成 interface，启动即
 * {@code InvalidMixinException: @Mixin target type mismatch}（本工程已因此崩过）。</p>
 *
 * <p>被 {@code @Shadow} 的三个成员也都是 class / 字段，不是 interface：</p>
 *
 * <pre>
 * // javap -p 输出（节选）
 * private static net.minecraft.world.item.CreativeModeTab selectedTab;          // class
 * private net.minecraft.client.gui.components.EditBox searchBox;                // class
 * private void refreshSearchResults();                                          // 私有实例方法
 *
 * // 相关类型
 * public class net.minecraft.client.gui.components.EditBox extends AbstractWidget   // class
 * public final class net.minecraft.client.input.KeyEvent extends java.lang.Record   // final class
 * public class net.minecraft.world.item.CreativeModeTab                              // class
 * public final class net.minecraft.world.item.CreativeModeTab$Type extends Enum     // 枚举，含 SEARCH
 * </pre>
 *
 * <h2>二、注入点总表（每个 {@code @At} 都在字节码里数过）</h2>
 *
 *
 * <p>{@code method} 选择器<b>全部写裸名字、不带描述符</b>，理由同
 * {@link LivingEntityClimbMixin} 类注释里那句：<b>私有成员不做描述符重映射</b>
 * （{@code selectTab} 是 {@code private}），而裸名字由 Loom 的 Mixin AP
 * 沿继承链解析后写进 refmap，产物里会变成 intermediary 名（见第六节的产物证据）。
 * 四个名字在 {@code CreativeModeInventoryScreen} 里<b>各自只有一个候选</b>：
 * javap 全文里 {@code keyReleased} / {@code init} / {@code selectTab} / {@code removed}
 * 各只有 1 处声明（{@code init} 虽然父类 {@code Screen} 有 3 个重载，
 * 但本类只声明了无参那一个，而 Mixin 只在目标类自己的方法里匹配）——
 * 所以 {@code defaultRequire: 1} 下不会撞多候选。</p>
 *
 * <h2>三、原版为什么会把搜索词弄丢（{@code javap -p -c} 的原始证据）</h2>
 *
 * <p>{@code private void selectTab(CreativeModeTab)} 的尾部（方法体 1405~1753 行，字节码 660~768）：</p>
 *
 * <pre>
 *  660: getstatic     #241   // Field selectedTab:LCreativeModeTab;
 *  663: invokevirtual #245   // CreativeModeTab.getType()LCreativeModeTab$Type;
 *  666: getstatic     #313   // Field CreativeModeTab$Type.SEARCH
 *  669: if_acmpne     718
 *  672: getfield searchBox / iconst_1 / EditBox.setVisible:(Z)V
 *  681: getfield searchBox / iconst_0 / EditBox.setCanLoseFocus:(Z)V
 *  689: getfield searchBox / iconst_1 / EditBox.setFocused:(Z)V
 *  696: aload_2                      // 局部变量 2 = 进入方法时的旧 selectedTab
 *  697: aload_1                      // 参数 = 新页签
 *  698: if_acmpeq     711
 *  701: getfield searchBox / ldc "" / EditBox.setValue:(Ljava/lang/String;)V   &lt;-- 进入搜索页签时清空
 *  711: aload_0 / invokevirtual #316 // Method refreshSearchResults:()V          &lt;-- 恢复动作要赶在这之后
 *  715: goto          752
 *  718: getfield searchBox / iconst_0 / EditBox.setVisible:(Z)V                 &lt;-- 非搜索页签分支
 *  727: getfield searchBox / iconst_1 / EditBox.setCanLoseFocus:(Z)V
 *  735: getfield searchBox / iconst_0 / EditBox.setFocused:(Z)V
 *  743: getfield searchBox / ldc "" / EditBox.setValue:(Ljava/lang/String;)V   &lt;-- 离开搜索页签时也清空
 *  752: aload_0 / fconst_0 / putfield scrollOffs:F
 *  758: menu.scrollTo(0.0f)
 *  768: return                                                                 &lt;-- 注入点 3（TAIL）
 * </pre>
 *
 * <p>{@code private void refreshSearchResults()} 的声明在 1143 行，它读
 * {@code searchBox.getValue()}（offset 26 的 {@code EditBox.getValue:()Ljava/lang/String;}）
 * 决定往 {@code ItemPickerMenu.items} 里填什么 —— 所以「先把值塞回搜索框、再调它」是恢复列表的正确顺序。</p>
 *
 * <p><b>「{@code refreshSearchResults} 在整个类里被调用几次」也数过，留个底：</b>
 * javap 全文里 {@code Method refreshSearchResults:()V} 共出现 <b>5 次</b>
 * （{@code containerTick} 之外的 5 处：offset 41 在 {@code tryRefreshInvalidatedTabs} 之后、
 * offset 53 在 {@code resize}、offset 57 在 {@code charTyped}、offset 151 在 {@code keyPressed}、
 * offset 712 在 {@code selectTab}）。其中<b>只有 1 次在 {@code selectTab} 里</b>，
 * 所以就算改用 {@code INVOKE} 靶子也不会撞多候选 ——
 * 不这么做只是为了绕开本工程那条「不要新增 {@code @At(target = "Lnet/minecraft/<Mojang 名>;...")}
 * 字符串」的硬约束（Loom 会把它重映射成 {@code LLnet/minecraft/...}，多一个 {@code L}，启动即崩；
 * 本工程 {@code KeepUnknownOptionsMixin} 已因此崩过一次）。</p>
 *
 * <h2>四、本实现与注入点的差异（以及为什么等价）</h2>
 *
 *
 * <p><b>顺序上的一处重叠（幂等，无害）</b>：原版 {@code init()} 自己在 offset 126 / 191
 * 调了两次 {@code selectTab(...)}，所以打开创造物品栏时注入点 3 会先跑一次、
 * 注入点 2 再跑一次，值相同、列表刷两遍。</p>
 *
 * <h2>五、为什么不用 {@code @Redirect} / {@code @ModifyArg} 去「阻止原版清空」</h2>
 *
 * <p>看起来最省事的做法是把 offset 701/743 那两次 {@code EditBox.setValue("")} 重定向掉。
 * <b>不能这么做</b>：{@code @Redirect} 是<b>独占</b>注入器，同一处调用只要被另一个模组
 * （或本工程另一个混入同一方法的功能）也 {@code @Redirect} 了，就是
 * {@code Redirect conflict} 启动崩溃 —— 本工程在实现该规则 那批功能时已经踩过一次。
 * 用 {@code @Inject} + 自己把值塞回去是可叠加的，多模组共存安全。</p>
 *
 * <h2>六、纯客户端</h2>
 *
 * <p>{@code CreativeModeInventoryScreen} 在 {@code net.minecraft.client.*} 下，本 mixin 又只登记在
 * {@code fabric/src/main/resources/xtweak-common.mixins.json} 的 {@code client} 数组里，
 * 专用服务端不会加载它。总开关关闭时，四个回调全部在
 * {@link InventorySearchMemory} 的入口处直接返回，一行都不写。</p>
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class InventorySearchMemoryMixin
{
    /**
     * 当前选中的页签。
     *
     * <pre>
     * // javap -p net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
     * private static net.minecraft.world.item.CreativeModeTab selectedTab;
     * // 对照
     * //   f  Ldkk;  R  field_2896  selectedTab
     * </pre>
     *
     * <p>是 {@code private static}，可用 {@code @Shadow} 直接读（Mixin 会放宽访问级别）。</p>
     */
    @Shadow
    private static CreativeModeTab selectedTab;

    /**
     * 界面上的搜索框。
     *
     * <pre>
     * // javap -p
     * private net.minecraft.client.gui.components.EditBox searchBox;
     * // 对照
     * //   f  Lgjn;  U  field_2894  searchBox
     * </pre>
     *
     * <p>只有 {@code init()} 走「创造模式」那条分支时才会被构造
     * （offset 61 的 {@code putfield searchBox}）；非创造模式玩家走 offset 197 的提前返回，
     * 字段保持 null —— 所以下面每个用到它的地方都要判空。</p>
     */
    @Shadow
    private EditBox searchBox;

    /**
     * 按当前搜索框内容重填物品列表（私有方法）。
     *
     * <pre>
     * // javap -p
     * private void refreshSearchResults();
     * // 对照
     * //   m  ()V  J  method_2464  refreshSearchResults
     * </pre>
     *
     * <p>描述符是 {@code ()V}，<b>不含任何需要重映射的类型</b>，所以这个 {@code @Shadow}
     * 在产物里只会被改掉名字（{@code refreshSearchResults} → {@code method_2464}）。
     * 写成 {@code protected abstract} ——
     * Mixin 对抽象 {@code @Shadow} 方法会把目标方法挂到 mixin 类上，
     * 因此本类必须是 {@code abstract}。</p>
     */
    @Shadow
    protected abstract void refreshSearchResults();

    /**
     * 注入点 1 —— 每次松键都把搜索框里的当前文字记进内存。
     *
     * <p>挂在 {@code HEAD}，也就是原版那句 {@code this.ignoreTextInput = false;}
     * 与 {@code super.keyReleased(keyEvent)} 派发<b>之前</b>；
     * 此刻搜索框里的值就是玩家刚打完的内容
     * （见 {@link InventorySearchMemory#onKeyReleased(net.minecraft.client.gui.components.EditBox)}）。</p>
     *
     * <p>{@code keyReleased} 在目标类里只声明一次，且返回值是 {@code boolean}
     * （javap：唯一一条 {@code ireturn} 在 offset 10，方法体只有 4 条指令），
     * 所以回调签名必须带 {@code CallbackInfoReturnable<Boolean>}。</p>
     */
    @Inject(method = "keyReleased", at = @At("HEAD"))
    private void xtweak$rememberQuery(KeyEvent keyEvent, CallbackInfoReturnable<Boolean> cir)
    {
        InventorySearchMemory.onKeyReleased(this.searchBox);
    }

    /**
     * 注入点 2 —— 界面重新打开时把记忆的搜索词塞回搜索框。
     *
     * <p>挂在 {@code init()V} 的 {@code TAIL}：此刻原版已经建好搜索框、
     * 设好可见性/聚焦，并（在 offset 126 / 191）调完 {@code selectTab}，
     * 所以 {@code selectedTab} 已经是「上次关界面时那个页签」。</p>
     *
     * <p>{@code init()} 在目标类里只声明一次、只有 1 个 {@code return}（offset 218），
     * 其中 offset 197~215 那条「非创造模式 → 换成 {@code InventoryScreen}」的分支
     * 会 {@code goto 218} 汇合到同一个 return，所以 {@code TAIL} 在两条路径上都会跑到 ——
     * 但那条路径上 {@code searchBox} 是 null、{@code selectedTab} 也不是 SEARCH，
     * 两个判定都会把回调挡在门外。</p>
     */
    @Inject(method = "init", at = @At("TAIL"))
    private void xtweak$restoreQueryOnInit(CallbackInfo ci)
    {
        if (InventorySearchMemory.isSearchTab(selectedTab) && InventorySearchMemory.restore(this.searchBox))
        {
            this.refreshSearchResults();
        }
    }

    /**
     * 注入点 3 —— 切页签切回搜索页签时把搜索词塞回去。
     *
     * <p>挂在 {@code selectTab(CreativeModeTab)} 的 {@code TAIL}（唯一 {@code return} 在 offset 768）。
     * 原版在这个方法的 offset 701 / 743 会主动
     * {@code searchBox.setValue("")} 把玩家的搜索词清掉，我们在它之后把值写回去、
     * 再自己调一次 {@code refreshSearchResults()} 让物品列表跟着变 ——
     * 最终状态与原版「先塞值再刷新」的做法一致，
     * 详细对照见类注释第四节。</p>
     *
     * <p>{@code super.selectTab} 不在本方法里（这是 {@code CreativeModeInventoryScreen}
     * 自己的私有方法），所以 TAIL 就是原版全部逻辑跑完之后。</p>
     */
    @Inject(method = "selectTab", at = @At("TAIL"))
    private void xtweak$restoreQueryOnTabSwitch(CreativeModeTab tab, CallbackInfo ci)
    {
        if (InventorySearchMemory.isSearchTab(selectedTab) && InventorySearchMemory.restoreOnTabSwitch(this.searchBox))
        {
            this.refreshSearchResults();
        }
    }

    /**
     * 注入点 4（<b>本实现补充</b>，没有）—— 关闭界面时再记一次，并把「跨重启」那一份落盘。
     *
     * <p>{@code removed()} 是原版关界面必经的一步（javap：只声明一次、1 个 {@code return}，
     * 方法体会先 {@code super.removed()} 再摘掉 {@code CreativeInventoryListener}）。
     * {@code TAIL} 处搜索框字段还没被清掉，读到的仍然是关界面那一刻玩家看到的内容。</p>
     *
     * <p>这一处只做「补记 + 落盘」，<b>不做恢复</b>：{@code removed()} 之后界面就没了。
     * 落盘也仅在玩家打开了
     * {@code inventorySearchMemoryPersist} 且值真的变过时才发生
     * （见 {@link InventorySearchMemory#flush()}）。</p>
     */
    @Inject(method = "removed", at = @At("TAIL"))
    private void xtweak$rememberQueryOnRemoved(CallbackInfo ci)
    {
        InventorySearchMemory.onScreenRemoved(this.searchBox);
    }
}

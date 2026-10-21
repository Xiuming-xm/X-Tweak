package ink.xiuming.xtweak.feature;

/**
 * <b>「本模组自己发起的交互动作」凭证</b>。
 *
 * <h2>1. 为什么需要这层凭证</h2>
 *
 * <p>本工程有一批<b>拦截类</b>功能，它们做的事情都是「在某个原版入口上判断一下，
 * 命中就取消 / 改写 / 接管」：</p>
 *
 * <ul>
 *   <li>{@link CropBreakGuard}：在 {@code MultiPlayerGameMode.startDestroyBlock} /
 *       {@code continueDestroyBlock} 的 HEAD 取消「破坏未成熟作物」；</li>
 *   <li>{@link PreciseSlabBreaking}：在 {@code startDestroyBlock} 的 HEAD 记录「玩家要拆双半砖」；
 *       </li>
 *   <li>{@link HarvestAutoSeed}：在 {@code useItemOn} 的 HEAD 把「右键成熟作物」接管成收割 + 补种；</li>
 *   <li>{@link SignClickThrough}：在 {@code useItemOn} 的参数上把「告示牌」换成它后面的可交互方块。</li>
 * </ul>
 *
 * <p>而这些拦截点同时也是<b>本模组自己</b>要用的入口。典型例子是「活塞强制破坏」这类自动化：
 * 它会自己去调 {@code gameMode.useItemOn(...)} 放活塞、调 {@code gameMode.startDestroyBlock(...)}
 * 挖掉活塞。这些调用和玩家手动点击<b>走的是同一条原版方法</b>，拦截类功能无法从参数上区分
 * 「这是玩家点的」还是「这是模组自己发的」—— 于是模组自己的动作会被模组自己拦掉：
 * 活塞放不下去 / 刚放下的活塞被当成「未成熟作物」拦掉 / 挖活塞的破坏被当成玩家拆双半砖。</p>
 *
 * <p>这层凭证要解决的问题就是：<b>让「模组自己发起的动作」在执行期间带一个可见的标记，
 * 拦截类功能看到标记就一律放行。</b>凭证只增加「放行」这一个分支，
 * 平时恒为 {@code null}（没有自主动作在跑），所以对玩家正常操作<b>没有</b>任何行为改变。</p>
 *
 * <h2>2. 用法（一条规则：自己发的动作必须包起来）</h2>
 *
 * <pre>
 * SelfActionGuard.runOwned("pistonForceBreak", () -&gt; {
 *     gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hitResult);   // 放活塞
 * });
 * </pre>
 *
 * <p>拦截类功能的判定入口统一在最前面加一句：</p>
 *
 * <pre>
 * if (SelfActionGuard.isOwned())
 * {
 *     return &lt;放行 / 不拦截&gt;;
 * }
 * </pre>
 *
 * <p><b>这一句必须放在各功能自己的「开关是否开启」判断之前</b>：无论那个功能开没开，
 * 都不该拦自家动作 —— 放行的优先级最高，否则会出现「关掉该功能反而才正常」的怪现象。</p>
 *
 * <h2>3. 为什么用 {@code String ownerId} 而不是布尔 / 枚举</h2>
 *
 * <p>布尔只能回答「有没有自主动作」，排错时看不出是谁发的；枚举则每加一个功能就要改一次
 * 公开 API。{@code String} 让调用方自己约定标识（例如 {@code "pistonForceBreak"}），
 * 既能用 {@link #isOwnedBy(String)} 做精细放行（只给自己人放行、别的功能仍然受拦），
 * 又不用改本类。</p>
 *
 * <h2>4. 凭证什么时候清（两层保证）</h2>
 *
 * <ol>
 *   <li><b>{@link #runOwned} 的 {@code finally} 一定清</b>：正常结束、抛
 *       {@link RuntimeException}、甚至抛 {@link Error} 都会走到 {@code finally}，
 *       凭证不会因为一次动作失败而留到下一刻。</li>
 *   <li><b>每 tick 兜底清一次</b>（{@link #resetForTick()}，由客户端 tick 钩子调用）：
 *       防御「将来有人没包 {@code runOwned} 就手写状态」或「凭证在极端的重入路径里被留残」。
 *       凭证留到下一刻的危险是：整刻所有拦截功能都放行，玩家手动操作也会失效。
 *       所以这条兜底宁可多清一次（清的时候打一条 DEBUG 方便定位），也绝不允许它跨 tick 存活。</li>
 * </ol>
 *
 * <h2>5. 线程与嵌套</h2>
 *
 * <p>只允许在<b>客户端主线程</b>使用（原版客户端的 tick、输入、交互全在这条线程上），
 * 因此这里不做同步。支持嵌套：{@link #runOwned} 进入时记下上一层的发起者，
 * 退出时原样恢复 —— 内层动作结束后，外层动作的凭证仍然有效。</p>
 */
public final class SelfActionGuard
{
    /** 当前正在执行的自主动作的发起者；{@code null} = 当前没有自主动作在跑。 */
    private static String currentOwner;

    private SelfActionGuard()
    {
    }

    /**
     * 把一次「本模组自己发起的动作」包在凭证里执行。
     *
     * <p>进入时把凭证置为 {@code ownerId}，退出时（{@code finally}）恢复成进入前的值。
     * 这个恢复语义让嵌套调用成立：内层用别的 {@code ownerId} 执行完后，外层凭证仍在。</p>
     *
     * @param ownerId 发起者标识（约定用功能 id，例如 {@code "pistonForceBreak"}；
     *                {@code null} 当作空串处理，仍然算「有凭证」）
     * @param action  要执行的动作；{@code null} 时什么都不做
     */
    public static void runOwned(String ownerId, Runnable action)
    {
        if (action == null)
        {
            return;
        }

        String previous = currentOwner;
        currentOwner = ownerId == null ? "" : ownerId;

        try
        {
            action.run();
        }
        finally
        {
            currentOwner = previous;
        }
    }

    /** 当前是否正处于「本模组自己发起的动作」里（拦截类功能看到 true 必须放行）。 */
    public static boolean isOwned()
    {
        return currentOwner != null;
    }

    /**
     * 当前的自主动作是不是指定的发起者发出的。
     *
     * <p>给「只放行自己、仍要拦别的功能」的场景用；一般拦截点直接用 {@link #isOwned()} 就够。</p>
     *
     * @param ownerId 要比较的发起者标识（{@code null} 按空串比较）
     * @return true = 有凭证且发起者一致
     */
    public static boolean isOwnedBy(String ownerId)
    {
        return currentOwner != null && currentOwner.equals(ownerId == null ? "" : ownerId);
    }

    /**
     * 每 tick 的兜底清理：把可能残留的凭证清掉。
     *
     * <p>正常路径上 {@link #runOwned} 的 {@code finally} 已经把凭证清了，
     * 所以这里绝大多数时候什么都不做。只有真的出现「凭证跨到了下一刻」才会打一条 DEBUG ——
     * 那种情况必须查：凭证残留会让整刻的拦截功能全部放行。</p>
     *
     * <p>调用点放在客户端 tick 的收尾（{@code Minecraft.tick()} 的 TAIL），
     * 也就是本刻所有动作都结束之后 —— 它既不会清掉正在进行的动作的凭证，
     * 又能保证下一刻从「无凭证」的干净状态开始。这个顺序有一个前提：
     * 自主动作都发生在它之前（输入处理、玩家 tick、各功能的 tick 回调）。
     * 如果以后有代码在这个回调<b>之后</b>的其它 tick 钩子里发起自主动作，
     * 那个动作仍然必须自己用 {@link #runOwned} 包起来（由它的 {@code finally} 负责清），
     * 本方法不会替它兜底。</p>
     */
    public static void resetForTick()
    {
        if (currentOwner == null)
        {
            return;
        }

        XtweakLog.debug("自主动作凭证", "兜底清理",
                "上一刻残留的凭证（owner={}）没有在 finally 里清掉，已强制清除："
                        + "请检查是否有动作没有用 runOwned 包起来", currentOwner);

        currentOwner = null;
    }
}

package ink.xiuming.xtweak.feature;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;

/**
 * 重配置阶段的「桥接界面」—— 贴上一帧截图，不画任何文字
 * （较早版本
 * 的 {@code ReconfigBridgeScreen.java}）。
 *
 * <h2>它替换掉的是什么</h2>
 *
 * <p>1.21.11 里多人服务器可以要求客户端在连接过程中重配置（典型触发：服务器下发资源包）。
 * 原版这时会把 {@code net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen}
 * 顶到最前面 —— 一个带进度条和「断开连接」按钮的界面。本功能认为这个界面属于
 * 「实现细节泄漏到玩家眼前」，于是把它换成一个<b>只贴背景截图、没有任何控件</b>的界面。</p>
 *
 * <h2>关键：不能只是「不显示」，还必须继续驱动连接</h2>
 *
 * <p>本实现的 {@code tick()} 必须完整接住这件事：</p>
 *
 * <pre>
 * &#64;Override
 * public void tick() {
 *     // connection 的心跳是由这个界面驱动的。
 *     // 若重配置阶段永远走不完，玩家会卡在服务器上（原版界面自带「断开连接」按钮）。
 *     if (this.connection.isConnected()) {
 *         this.connection.tick();
 *     } else {
 *         this.connection.handleDisconnection();
 *     }
 * }
 * </pre>
 *
 * <p>也就是说<b>连接的心跳是被这个界面驱动的</b>。我们把界面换掉，就必须在新界面里
 * 把同一份 {@code tick} 逻辑原样接过来，否则重配置阶段永远走不完，玩家会卡在服务器上。
 * 本类完整实现了这段。</p>
 *
 * <h2>怎么拿到 {@code Connection}</h2>
 *
 * <p>{@code javap} 核对 1.21.11 的
 * {@code net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl}：</p>
 *
 * <pre>
 * protected final net.minecraft.network.Connection connection;   // &lt;-- protected final，不是 public
 * </pre>
 *
 * <p>它<b>没有</b> {@code getConnection()} 这种公开访问器，所以要通过
 * {@code ClientPacketListener} 暴露出来的那条路读它。本实现的做法是：
 * 在 {@code Minecraft} 拿连接、再取它内部的 {@code Connection}，
 * 因此<b>不需要任何 access widener / class tweaker</b>。</p>
 *
 * <h2>关于背景贴图的取舍</h2>
 *
 * <p>1.21.11 的 {@code GuiGraphics} 有
 * {@code public void blit(RenderPipeline, Identifier, int, int, float, float, int, int, int, int, int)}
 * （11 参数），本类用它贴背景截图：</p>
 * <pre>
 * guiGraphics.blit(RenderPipelines.GUI_TEXTURED, CapturedFrame.CAPTURED_FRAME_ID,
 *                  0, 0, 0F, 0F, this.width, this.height, this.width, this.height);
 * </pre>
 *
 * <p>{@code javap} 确认 1.21.11 的
 * {@code net.minecraft.client.renderer.RenderPipelines} 有
 * {@code public static final RenderPipeline GUI_TEXTURED}。</p>
 *
 * <p>如果截图纹理没能及时注册（{@code Screenshot.takeScreenshot} 是异步的），
 * 这里的 {@code blit} 会贴到一张不存在的纹理 ID —— 原版纹理管理器对未知 ID 会
 * 走 missing texture（紫黑格）。本实现不额外兜底，
 * 因为一旦兜底就要在这条渲染热路径上加判断。</p>
 */
public final class SkipLoadingReconfigBridgeScreen extends Screen
{
    private final Connection connection;

    public SkipLoadingReconfigBridgeScreen(Connection connection)
    {
        // 界面标题不显示（本类不渲染任何文字），字面量随便取一个
        super(Component.literal("weee"));
        this.connection = connection;
    }

    /**
     * 只贴背景截图，不画任何控件或文字。
     */
    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick)
    {
        guiGraphics.blit(RenderPipelines.GUI_TEXTURED, SkipLoadingScreenManager.getCapturedFrameId(),
                0, 0, 0.0F, 0.0F, this.width, this.height, this.width, this.height);
    }

    /**
     * 不画原版背景（原版 {@code Screen.renderBackground} 会画模糊/blur 与暗化层，
     * 那会让我们的截图变暗）。与既有口径一致地留空。
     */
    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick)
    {
    }

    /**
     * 驱动连接心跳 —— 见类注释，这一段<b>不能省</b>，否则会卡死在重配置阶段。
     */
    @Override
    public void tick()
    {
        if (this.connection.isConnected())
        {
            this.connection.tick();
        }
        else
        {
            this.connection.handleDisconnection();
        }
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    /**
     * 不允许 ESC 关掉 —— 关掉就没有界面驱动连接了（同款注释：
     * 可能把玩家困在服务器上）。
     */
    @Override
    public boolean shouldCloseOnEsc()
    {
        return false;
    }

    @Override
    protected boolean shouldNarrateNavigation()
    {
        return false;
    }
}

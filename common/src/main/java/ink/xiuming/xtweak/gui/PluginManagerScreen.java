package ink.xiuming.xtweak.gui;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import ink.xiuming.xtweak.api.PluginDescriptor;
import ink.xiuming.xtweak.api.PluginHandle;
import ink.xiuming.xtweak.api.PluginImportResult;
import ink.xiuming.xtweak.api.PluginSource;
import ink.xiuming.xtweak.api.PluginState;
import ink.xiuming.xtweak.api.XtweakPlugins;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 游戏内插件管理器：列出所有已发现插件（Fabric 模组通道 + 热加载通道），
 * 支持启用/禁用选中项、重扫热加载目录、打开插件目录。
 *
 * <p>所有插件数据都从 {@link XtweakPlugins} 静态门面读取；插件系统未初始化时
 * {@link XtweakPlugins#handles()} 返回空列表、目录门面会抛异常，本界面全部做了
 * 兜底，保证任何状态下都能打开、都能安全退出，不会把配置界面拖崩。</p>
 */
public final class PluginManagerScreen extends Screen
{
    private static final String LOG_FEATURE = "插件管理器";

    private static final int ROW_HEIGHT = 26;
    private static final int LIST_MAX_WIDTH = 560;
    private static final int LIST_MIN_WIDTH = 160;
    private static final int HINT_LINE_HEIGHT = 10;
    private static final int HINT_TOP = 34;
    private static final int SCROLLBAR_WIDTH = 3;
    private static final int BUTTON_HEIGHT = 20;
    private static final int BUTTON_GAP = 4;
    private static final int BUTTON_MIN_WIDTH = 24;
    private static final int BOTTOM_BUTTON_MARGIN = 26;
    private static final int STATUS_ROW_HEIGHT = 16;
    private static final int REVISION_CHECK_FRAMES = 10;

    private static final int COLOR_TEXT = 0xFFFFFFFF;
    private static final int COLOR_DIM = 0xFFB0B0B0;
    private static final int COLOR_FAINT = 0xFF808080;
    private static final int COLOR_ERROR = 0xFFFF6B6B;
    private static final int COLOR_OK = 0xFF7CD06A;
    private static final int COLOR_WARN = 0xFFFFC94A;
    private static final int COLOR_PANEL = 0x66000000;
    private static final int COLOR_BORDER = 0x40FFFFFF;
    private static final int COLOR_ROW_HOVER = 0x30FFFFFF;
    private static final int COLOR_ROW_SELECTED = 0x553A6EA5;
    private static final int COLOR_ROW_SEPARATOR = 0x20FFFFFF;
    private static final int COLOR_SCROLL_TRACK = 0x40000000;

    private final Screen parent;
    private final List<PluginHandle> handles = new ArrayList<>();
    private final List<String> hintLines = new ArrayList<>();

    private String pluginsDir = "";
    private String modsDir = "";
    private String selectedId;
    private String status;
    private boolean statusError;
    private int scroll;
    private int frameCounter;
    private long lastRevision = -1L;

    private int listLeft;
    private int listTop;
    private int listWidth;
    private int listBottom;
    private int visibleRows;

    private Button enableButton;
    private Button upButton;
    private Button downButton;
    private Button rescanButton;
    private Button openButton;

    public PluginManagerScreen(Screen parent)
    {
        super(Component.translatable("xtweak.plugin.title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen()
    {
        return false;
    }

    /** 完成/ESC 都回到打开本界面之前的界面；没有 parent（目录按钮/快捷键）时回到 X-Tweak 配置界面。 */
    @Override
    public void onClose()
    {
        if (this.minecraft == null)
        {
            return;
        }

        this.minecraft.setScreen(this.parent != null ? this.parent : new XTweakConfigGui());
    }

    @Override
    protected void init()
    {
        super.init();
        this.reloadPaths();
        this.reloadHandles();
        this.lastRevision = this.pluginRevision();
        this.buildHintLines();
        this.layout();
        this.buildButtons();
        this.refreshButtons();
    }

    private void reloadPaths()
    {
        this.modsDir = this.gameDirectory().resolve("mods").toString();
        this.pluginsDir = this.pluginsPath().toString();
    }

    private Path gameDirectory()
    {
        try
        {
            return FabricLoader.getInstance().getGameDir();
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_FEATURE, "目录", "读取游戏目录失败：{}", String.valueOf(throwable));

            return Path.of(".").toAbsolutePath();
        }
    }

    private Path pluginsPath()
    {
        try
        {
            if (XtweakPlugins.isReady())
            {
                Path directory = XtweakPlugins.pluginsDirectory();

                if (directory != null)
                {
                    return directory;
                }
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_FEATURE, "目录", "读取热加载插件目录失败：{}", String.valueOf(throwable));
        }

        return this.gameDirectory().resolve("config").resolve("xtweak").resolve("plugins");
    }

    /** 重新从插件门面取一份快照；失败时保留空列表，不向调用方抛异常。 */
    private void reloadHandles()
    {
        this.handles.clear();

        try
        {
            List<PluginHandle> current = XtweakPlugins.handles();

            if (current != null)
            {
                for (PluginHandle handle : current)
                {
                    if (handle != null)
                    {
                        this.handles.add(handle);
                    }
                }
            }
        }
        catch (Throwable throwable)
        {
            XtweakLog.warn(LOG_FEATURE, "列表", "读取插件列表失败：{}", String.valueOf(throwable));
        }

        // 固定顺序：先 Fabric 模组通道，再热加载通道，同类按显示名排序，避免每次重扫顺序跳动。
        this.handles.sort(Comparator.comparingInt(PluginManagerScreen::sourceRank)
                .thenComparing(PluginManagerScreen::nameOf, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(PluginManagerScreen::idOf));

        this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll()));
    }

    /** 插件系统 revision；未就绪或读取失败时返回固定值，避免每帧抖动导致反复重建。 */
    private long pluginRevision()
    {
        if (XtweakPlugins.isReady() == false)
        {
            return -1L;
        }

        try
        {
            return XtweakPlugins.revision();
        }
        catch (Throwable ignored)
        {
            return -2L;
        }
    }

    /** 每 10 帧比对一次 revision，只有变化才重建列表（选中项按 id 保持）。 */
    private void checkRevision()
    {
        this.frameCounter++;

        if ((this.frameCounter % REVISION_CHECK_FRAMES) != 0)
        {
            return;
        }

        long revision = this.pluginRevision();

        if (revision == this.lastRevision)
        {
            return;
        }

        this.lastRevision = revision;
        this.reloadHandles();
        this.refreshButtons();
    }

    private void buildHintLines()
    {
        this.hintLines.clear();
        this.hintLines.addAll(this.wrapText(tr("xtweak.plugin.hint"), this.listWidthValue()));
        this.hintLines.addAll(this.wrapText(tr("xtweak.plugin.dropHint"), this.listWidthValue()));

        if (XtweakPlugins.isReady() == false)
        {
            this.hintLines.add(tr("xtweak.plugin.notReady"));
        }
    }

    private int listWidthValue()
    {
        return Math.max(LIST_MIN_WIDTH, Math.min(LIST_MAX_WIDTH, this.width - 20));
    }

    private List<String> wrapText(String text, int maxWidth)
    {
        List<String> lines = new ArrayList<>();

        if (text == null || text.isEmpty())
        {
            return lines;
        }

        String[] paragraphs = text.split("\n", -1);

        for (String paragraph : paragraphs)
        {
            StringBuilder line = new StringBuilder();

            for (int i = 0; i < paragraph.length(); i++)
            {
                char character = paragraph.charAt(i);

                if (line.length() > 0 && this.font.width(line.toString() + character) > maxWidth)
                {
                    lines.add(line.toString());
                    line.setLength(0);
                }

                line.append(character);
            }

            lines.add(line.toString());
        }

        return lines;
    }

    private void layout()
    {
        this.listWidth = this.listWidthValue();
        this.listLeft = (this.width - this.listWidth) / 2;

        int hintEnd = HINT_TOP + Math.max(1, this.hintLines.size()) * HINT_LINE_HEIGHT;

        this.listTop = hintEnd + 4;
        this.listBottom = Math.max(this.listTop + ROW_HEIGHT,
                this.height - BOTTOM_BUTTON_MARGIN - STATUS_ROW_HEIGHT);
        this.visibleRows = Math.max(1, (this.listBottom - this.listTop) / ROW_HEIGHT);
        this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll()));
    }

    private void buildButtons()
    {
        final int buttonY = this.height - BOTTOM_BUTTON_MARGIN;
        final String[] labels = {
                tr("xtweak.plugin.button.enableDisable"),
                tr("xtweak.plugin.button.up"),
                tr("xtweak.plugin.button.down"),
                tr("xtweak.plugin.button.rescan"),
                tr("xtweak.plugin.button.openDirectory"),
                tr("xtweak.plugin.button.done")
        };
        final int count = labels.length;
        final int[] widths = new int[count];
        int contentWidth = 0;

        for (int i = 0; i < count; i++)
        {
            widths[i] = this.font.width(labels[i]) + 12;
            contentWidth += widths[i];
        }

        final int available = Math.max(120, this.width - 8);
        final int total = contentWidth + BUTTON_GAP * (count - 1);

        if (total > available)
        {
            final int space = Math.max(count * BUTTON_MIN_WIDTH, available - BUTTON_GAP * (count - 1));

            for (int i = 0; i < count; i++)
            {
                widths[i] = Math.max(BUTTON_MIN_WIDTH, widths[i] * space / Math.max(1, contentWidth));
            }
        }

        int used = BUTTON_GAP * (count - 1);

        for (int i = 0; i < count; i++)
        {
            used += widths[i];
        }

        int buttonX = Math.max(4, (this.width - used) / 2);

        Button enable = Button.builder(this.enableLabel(),
                button -> this.toggleSelected()).bounds(buttonX, buttonY, widths[0], BUTTON_HEIGHT).build();
        this.addRenderableWidget(enable);
        this.enableButton = enable;
        buttonX += widths[0] + BUTTON_GAP;

        Button up = Button.builder(Component.translatable("xtweak.plugin.button.up"),
                button -> this.moveSelected(-1)).bounds(buttonX, buttonY, widths[1], BUTTON_HEIGHT).build();
        this.addRenderableWidget(up);
        this.upButton = up;
        buttonX += widths[1] + BUTTON_GAP;

        Button down = Button.builder(Component.translatable("xtweak.plugin.button.down"),
                button -> this.moveSelected(1)).bounds(buttonX, buttonY, widths[2], BUTTON_HEIGHT).build();
        this.addRenderableWidget(down);
        this.downButton = down;
        buttonX += widths[2] + BUTTON_GAP;

        Button rescan = Button.builder(Component.translatable("xtweak.plugin.button.rescan"),
                button -> this.rescanHotPlugins()).bounds(buttonX, buttonY, widths[3], BUTTON_HEIGHT).build();
        this.addRenderableWidget(rescan);
        this.rescanButton = rescan;
        buttonX += widths[3] + BUTTON_GAP;

        Button open = Button.builder(Component.translatable("xtweak.plugin.button.openDirectory"),
                button -> this.openPluginsDirectory()).bounds(buttonX, buttonY, widths[4], BUTTON_HEIGHT).build();
        this.addRenderableWidget(open);
        this.openButton = open;
        buttonX += widths[4] + BUTTON_GAP;

        Button done = Button.builder(Component.translatable("xtweak.plugin.button.done"),
                button -> this.onClose()).bounds(buttonX, buttonY, widths[5], BUTTON_HEIGHT).build();
        this.addRenderableWidget(done);
    }

    private void refreshButtons()
    {
        this.applySelection();

        final PluginHandle handle = this.selectedHandle();
        final int index = this.selectedIndex();
        final int count = this.handles.size();
        final boolean ready = XtweakPlugins.isReady();

        if (this.enableButton != null)
        {
            this.enableButton.active = handle != null && ready;
            this.enableButton.setMessage(this.enableLabel());
        }

        if (this.upButton != null)
        {
            this.upButton.active = ready && index > 0;
        }

        if (this.downButton != null)
        {
            this.downButton.active = ready && index >= 0 && index < count - 1;
        }

        if (this.rescanButton != null)
        {
            this.rescanButton.active = ready;
        }

        if (this.openButton != null)
        {
            this.openButton.active = ready;
        }
    }

    /** 选中项可能被重扫移除；这里统一把失效的选择清掉。 */
    private void applySelection()
    {
        if (this.selectedId != null && this.selectedHandle() == null)
        {
            this.selectedId = null;
        }
    }

    private PluginHandle selectedHandle()
    {
        if (this.selectedId == null)
        {
            return null;
        }

        for (PluginHandle handle : this.handles)
        {
            if (this.selectedId.equals(idOf(handle)))
            {
                return handle;
            }
        }

        return null;
    }

    private int selectedIndex()
    {
        if (this.selectedId == null)
        {
            return -1;
        }

        for (int i = 0; i < this.handles.size(); i++)
        {
            if (this.selectedId.equals(idOf(this.handles.get(i))))
            {
                return i;
            }
        }

        return -1;
    }

    private boolean isSelected(PluginHandle handle)
    {
        return this.selectedId != null && this.selectedId.equals(idOf(handle));
    }

    private void select(PluginHandle handle)
    {
        this.selectedId = idOf(handle);
        this.refreshButtons();
    }

    private Component enableLabel()
    {
        final PluginHandle handle = this.selectedHandle();

        if (handle == null)
        {
            return Component.translatable("xtweak.plugin.button.enableDisable");
        }

        return Component.translatable(handle.enabled()
                ? "xtweak.plugin.button.disable" : "xtweak.plugin.button.enable");
    }

    private void toggleSelected()
    {
        final PluginHandle handle = this.selectedHandle();

        if (handle == null)
        {
            this.setStatus(tr("xtweak.plugin.status.noneSelected"), true);

            return;
        }

        if (XtweakPlugins.isReady() == false)
        {
            this.setStatus(tr("xtweak.plugin.status.notReady"), true);

            return;
        }

        final String id = idOf(handle);
        final String name = nameOf(handle);
        final boolean enable = handle.enabled() == false;
        final boolean changed;

        try
        {
            changed = XtweakPlugins.setEnabled(id, enable);
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(LOG_FEATURE, "启用禁用", "切换插件 {} 状态失败", throwable, id);
            this.setStatus(tr("xtweak.plugin.status.actionFailed"), true);

            return;
        }

        this.selectedId = id;
        this.reloadHandles();
        this.refreshButtons();

        if (changed)
        {
            this.setStatus(tr(enable ? "xtweak.plugin.status.enabled" : "xtweak.plugin.status.disabled", name), false);
        }
        else
        {
            this.setStatus(tr("xtweak.plugin.status.unchanged"), true);
        }
    }

    /** delta = -1 上移、+1 下移；边界由列表索引判断，到界时对应按钮置灰。 */
    private void moveSelected(int delta)
    {
        final PluginHandle handle = this.selectedHandle();

        if (handle == null)
        {
            this.setStatus(tr("xtweak.plugin.status.noneSelected"), true);

            return;
        }

        if (XtweakPlugins.isReady() == false)
        {
            this.setStatus(tr("xtweak.plugin.status.notReady"), true);

            return;
        }

        final String id = idOf(handle);
        final String name = nameOf(handle);

        try
        {
            XtweakPlugins.movePlugin(id, delta);
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(LOG_FEATURE, "排序", "移动插件 {} 位置失败", throwable, id);
            this.setStatus(tr("xtweak.plugin.status.moveFailed"), true);

            return;
        }

        this.selectedId = id;
        this.reloadHandles();
        this.refreshButtons();
        this.lastRevision = this.pluginRevision();
        this.setStatus(tr("xtweak.plugin.status.moved", name), false);
    }

    /** 把插件 jar 拖进本窗口即可添加；热加载插件立即生效，Fabric 插件仍需重启。 */
    @Override
    public void onFilesDrop(List<Path> paths)
    {
        if (paths == null || paths.isEmpty())
        {
            return;
        }

        final List<Path> jars = new ArrayList<>();

        for (Path path : paths)
        {
            if (isJarFile(path))
            {
                jars.add(path);
            }
        }

        if (jars.isEmpty())
        {
            this.setStatus(tr("xtweak.plugin.status.noJars"), true);

            return;
        }

        if (XtweakPlugins.isReady() == false)
        {
            this.setStatus(tr("xtweak.plugin.status.notReady"), true);

            return;
        }

        final PluginImportResult result;

        try
        {
            result = XtweakPlugins.importPluginJars(jars);
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(LOG_FEATURE, "拖放导入", "导入插件 jar 失败", throwable);
            this.setStatus(tr("xtweak.plugin.status.importFailed"), true);

            return;
        }

        if (result == null)
        {
            this.setStatus(tr("xtweak.plugin.status.importFailed"), true);

            return;
        }

        final int imported = result.imported();
        final int rejected = result.rejected();
        final String firstError = firstError(result);

        this.reloadHandles();
        this.refreshButtons();
        this.lastRevision = this.pluginRevision();

        if (firstError == null)
        {
            this.setStatus(tr("xtweak.plugin.status.imported", imported, rejected), rejected > 0);
        }
        else
        {
            this.setStatus(tr("xtweak.plugin.status.importedError", imported, rejected, firstError), true);
        }
    }

    private static boolean isJarFile(Path path)
    {
        if (path == null || path.getFileName() == null)
        {
            return false;
        }

        return path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar");
    }

    private static String firstError(PluginImportResult result)
    {
        try
        {
            for (String error : result.errors())
            {
                if (error != null && error.isBlank() == false)
                {
                    return error.trim();
                }
            }
        }
        catch (Throwable ignored)
        {
        }

        return null;
    }

    private void rescanHotPlugins()
    {
        if (XtweakPlugins.isReady() == false)
        {
            this.setStatus(tr("xtweak.plugin.status.notReady"), true);

            return;
        }

        final int loaded;

        try
        {
            loaded = XtweakPlugins.reloadHotPlugins();
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(LOG_FEATURE, "热扫描", "重新扫描热加载插件目录失败", throwable);
            this.setStatus(tr("xtweak.plugin.status.rescanFailed"), true);

            return;
        }

        this.reloadHandles();
        this.refreshButtons();
        this.setStatus(tr("xtweak.plugin.status.rescanned", loaded), false);
    }

    private void openPluginsDirectory()
    {
        try
        {
            XtweakPlugins.openPluginsDirectory();
        }
        catch (Throwable throwable)
        {
            XtweakLog.error(LOG_FEATURE, "目录", "打开热加载插件目录失败", throwable);
            this.setStatus(tr("xtweak.plugin.status.openFailed"), true);
        }
    }

    private void setStatus(String message, boolean error)
    {
        this.status = message;
        this.statusError = error;
    }

    private int maxScroll()
    {
        return Math.max(0, this.handles.size() - this.visibleRows);
    }

    private int rowIndexAt(int mouseX, int mouseY)
    {
        if (mouseX < this.listLeft || mouseX >= this.listLeft + this.listWidth)
        {
            return -1;
        }

        if (mouseY < this.listTop || mouseY >= this.listBottom)
        {
            return -1;
        }

        int row = (mouseY - this.listTop) / ROW_HEIGHT;

        if (row < 0 || row >= this.visibleRows)
        {
            return -1;
        }

        int index = this.scroll + row;

        return index < this.handles.size() ? index : -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent click, boolean doubleClick)
    {
        if (click.button() == 0)
        {
            int index = this.rowIndexAt((int) click.x(), (int) click.y());

            if (index >= 0)
            {
                this.select(this.handles.get(index));

                return true;
            }
        }

        return super.mouseClicked(click, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY)
    {
        if (scrollY != 0.0D && mouseX >= this.listLeft && mouseX < this.listLeft + this.listWidth
                && mouseY >= this.listTop && mouseY < this.listBottom)
        {
            int delta = scrollY < 0.0D ? 1 : -1;
            this.scroll = Math.max(0, Math.min(this.maxScroll(), this.scroll + delta));

            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick)
    {
        this.layout();
        this.checkRevision();
        super.render(graphics, mouseX, mouseY, partialTick);
        this.drawHeader(graphics);
        this.drawList(graphics, mouseX, mouseY);
        this.drawFooter(graphics);
    }

    private void drawHeader(GuiGraphics graphics)
    {
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 8, COLOR_TEXT);
        graphics.drawString(this.font, this.clampText(tr("xtweak.plugin.directory", this.pluginsDir),
                this.listWidth - 4), this.listLeft, 21, COLOR_FAINT, false);

        for (int i = 0; i < this.hintLines.size(); i++)
        {
            graphics.drawString(this.font, this.clampText(this.hintLines.get(i), this.width - 20),
                    this.listLeft, HINT_TOP + i * HINT_LINE_HEIGHT, COLOR_DIM, false);
        }
    }

    private void drawList(GuiGraphics graphics, int mouseX, int mouseY)
    {
        graphics.fill(this.listLeft - 1, this.listTop - 1,
                this.listLeft + this.listWidth + 1, this.listBottom + 1, COLOR_BORDER);
        graphics.fill(this.listLeft, this.listTop, this.listLeft + this.listWidth, this.listBottom, COLOR_PANEL);

        if (this.handles.isEmpty())
        {
            this.drawEmptyState(graphics);

            return;
        }

        for (int row = 0; row < this.visibleRows; row++)
        {
            int index = this.scroll + row;

            if (index >= this.handles.size())
            {
                break;
            }

            PluginHandle handle = this.handles.get(index);
            int rowY = this.listTop + row * ROW_HEIGHT;
            boolean hovered = mouseX >= this.listLeft && mouseX < this.listLeft + this.listWidth
                    && mouseY >= rowY && mouseY < rowY + ROW_HEIGHT;

            if (this.isSelected(handle))
            {
                graphics.fill(this.listLeft, rowY, this.listLeft + this.listWidth, rowY + ROW_HEIGHT, COLOR_ROW_SELECTED);
                graphics.fill(this.listLeft, rowY, this.listLeft + 2, rowY + ROW_HEIGHT, COLOR_OK);
            }
            else if (hovered)
            {
                graphics.fill(this.listLeft, rowY, this.listLeft + this.listWidth, rowY + ROW_HEIGHT, COLOR_ROW_HOVER);
            }

            this.drawRow(graphics, handle, rowY);

            if (row < this.visibleRows - 1)
            {
                graphics.fill(this.listLeft + 3, rowY + ROW_HEIGHT - 1,
                        this.listLeft + this.listWidth - 3, rowY + ROW_HEIGHT, COLOR_ROW_SEPARATOR);
            }
        }

        this.drawScrollbar(graphics);
    }

    private void drawRow(GuiGraphics graphics, PluginHandle handle, int rowY)
    {
        final int textLeft = this.listLeft + 5;
        final int right = this.listLeft + this.listWidth - 6;
        final String stateText = this.stateText(handle);
        final int stateWidth = this.font.width(stateText);
        final int nameMaxWidth = Math.max(16, right - textLeft - stateWidth - 8);

        graphics.drawString(this.font, this.clampText(nameOf(handle), nameMaxWidth),
                textLeft, rowY + 4, COLOR_TEXT, true);
        graphics.drawString(this.font, stateText, right - stateWidth, rowY + 4, this.stateColor(handle), false);

        final String detail = this.detailText(handle);
        final String error = this.errorText(handle);
        final int detailWidth = right - textLeft;

        if (error.isEmpty())
        {
            graphics.drawString(this.font, this.clampText(detail, detailWidth),
                    textLeft, rowY + 15, COLOR_FAINT, false);

            return;
        }

        final String errorLabel = this.clampText(tr("xtweak.plugin.error", error),
                Math.max(20, detailWidth / 2));
        final String detailLabel = this.clampText(detail,
                Math.max(20, detailWidth - this.font.width(errorLabel) - 8));

        graphics.drawString(this.font, detailLabel, textLeft, rowY + 15, COLOR_FAINT, false);
        graphics.drawString(this.font, errorLabel, right - this.font.width(errorLabel),
                rowY + 15, COLOR_ERROR, false);
    }

    private void drawEmptyState(GuiGraphics graphics)
    {
        final int centerX = this.listLeft + this.listWidth / 2;
        final int centerY = (this.listTop + this.listBottom) / 2;
        final int maxWidth = Math.max(60, this.listWidth - 8);
        int y = Math.max(this.listTop + 10, centerY - 16);

        graphics.drawCenteredString(this.font, Component.literal(tr("xtweak.plugin.empty.title")),
                centerX, y, COLOR_TEXT);
        y += 16;
        graphics.drawCenteredString(this.font,
                Component.literal(this.clampText(tr("xtweak.plugin.empty.hot", this.pluginsDir), maxWidth)),
                centerX, y, COLOR_DIM);
        y += 14;
        graphics.drawCenteredString(this.font,
                Component.literal(this.clampText(tr("xtweak.plugin.empty.drop"), maxWidth)),
                centerX, y, COLOR_OK);
    }

    private void drawScrollbar(GuiGraphics graphics)
    {
        int maxScroll = this.maxScroll();

        if (maxScroll <= 0)
        {
            return;
        }

        final int trackHeight = this.listBottom - this.listTop;
        final int barX = this.listLeft + this.listWidth - SCROLLBAR_WIDTH;
        final int thumbHeight = Math.max(16,
                (int) ((long) trackHeight * this.visibleRows / Math.max(1, this.handles.size())));
        final int travel = Math.max(0, trackHeight - thumbHeight);
        final int thumbY = this.listTop + (int) ((long) travel * this.scroll / maxScroll);

        graphics.fill(barX, this.listTop, barX + SCROLLBAR_WIDTH, this.listBottom, COLOR_SCROLL_TRACK);
        graphics.fill(barX, thumbY, barX + SCROLLBAR_WIDTH, thumbY + thumbHeight, COLOR_TEXT);
    }

    private void drawFooter(GuiGraphics graphics)
    {
        final int statusY = this.listBottom + 3;

        if (this.status != null)
        {
            graphics.drawString(this.font, this.clampText(this.status, this.listWidth - 70),
                    this.listLeft, statusY, this.statusError ? COLOR_ERROR : COLOR_DIM, false);
        }

        String countText = tr("xtweak.plugin.count", this.handles.size());
        graphics.drawString(this.font, countText,
                this.listLeft + this.listWidth - this.font.width(countText), statusY, COLOR_FAINT, false);
    }

    private String clampText(String text, int maxWidth)
    {
        if (text == null)
        {
            return "";
        }

        if (maxWidth <= 0)
        {
            return "";
        }

        if (this.font.width(text) <= maxWidth)
        {
            return text;
        }

        final String ellipsis = "...";
        final int ellipsisWidth = this.font.width(ellipsis);
        StringBuilder builder = new StringBuilder();
        int builderWidth = 0;

        for (int i = 0; i < text.length(); i++)
        {
            String next = text.substring(i, i + 1);
            // 逐字符累加宽度即可，避免每字符 toString() + 全量重算（O(n^2)）。
            builderWidth += this.font.width(next);

            if (builderWidth + ellipsisWidth > maxWidth)
            {
                break;
            }

            builder.append(next);
        }

        return builder + ellipsis;
    }

    private String detailText(PluginHandle handle)
    {
        PluginDescriptor descriptor = safeDescriptor(handle);

        // 第二行只留版本号；来源通道/是否需重启属于实现细节，不展示给玩家。
        if (descriptor == null || descriptor.version().isEmpty())
        {
            return "";
        }

        return "v" + descriptor.version();
    }

    private String stateText(PluginHandle handle)
    {
        PluginState state = safeState(handle);

        if (state == null)
        {
            return tr("xtweak.plugin.state.unknown");
        }

        return switch (state)
        {
            case LOADED -> tr("xtweak.plugin.state.loaded");
            case DISABLED -> tr("xtweak.plugin.state.disabled");
            case FAILED -> tr("xtweak.plugin.state.failed");
            case INCOMPATIBLE -> tr("xtweak.plugin.state.incompatible");
            case DISCOVERED -> tr("xtweak.plugin.state.discovered");
        };
    }

    private int stateColor(PluginHandle handle)
    {
        PluginState state = safeState(handle);

        if (state == null)
        {
            return COLOR_DIM;
        }

        return switch (state)
        {
            case LOADED -> COLOR_OK;
            case DISABLED, DISCOVERED -> COLOR_WARN;
            case FAILED, INCOMPATIBLE -> COLOR_ERROR;
        };
    }

    private String errorText(PluginHandle handle)
    {
        try
        {
            String error = handle.error();

            if (error == null)
            {
                return "";
            }

            String text = error.trim().replace('\n', ' ');

            // 内部实现错误（mixin / 类加载 / 反射）对玩家没有意义，统一显示成可操作的提示；
            // 详细原因仍然在 x-modlog 日志里，便于排查。
            if (text.contains("mixin") || text.contains("Mixin") || text.contains("注入")
                    || text.contains("反射") || text.contains("类加载"))
            {
                return "插件未能加载，重启游戏后会自动重试";
            }

            return text;
        }
        catch (Throwable throwable)
        {
            return "";
        }
    }

    private static PluginDescriptor safeDescriptor(PluginHandle handle)
    {
        try
        {
            return handle.descriptor();
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static PluginSource safeSource(PluginHandle handle)
    {
        try
        {
            return handle.source();
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static PluginState safeState(PluginHandle handle)
    {
        try
        {
            return handle.state();
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }

    private static String nameOf(PluginHandle handle)
    {
        try
        {
            String name = handle.displayName();

            return name == null || name.isEmpty() ? idOf(handle) : name;
        }
        catch (Throwable ignored)
        {
            return idOf(handle);
        }
    }

    private static String idOf(PluginHandle handle)
    {
        try
        {
            String id = handle.id();

            return id == null ? "" : id;
        }
        catch (Throwable ignored)
        {
            return "";
        }
    }

    private static int sourceRank(PluginHandle handle)
    {
        PluginSource source = safeSource(handle);

        if (source == PluginSource.FABRIC_MOD)
        {
            return 0;
        }

        if (source == PluginSource.HOT_FOLDER)
        {
            return 1;
        }

        return 2;
    }

    private static String tr(String key, Object... args)
    {
        return Component.translatable(key, args).getString();
    }
}

package ink.xiuming.xtweak.gui;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableList.Builder;
import fi.dy.masa.malilib.config.IConfigBase;
import fi.dy.masa.malilib.gui.GuiConfigsBase;
import fi.dy.masa.malilib.gui.GuiScrollBar;
import fi.dy.masa.malilib.gui.GuiConfigsBase.ConfigOptionWrapper;
import fi.dy.masa.malilib.gui.Message;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.StringUtils;
import ink.xiuming.xtweak.api.PluginImportResult;
import ink.xiuming.xtweak.api.XtweakPlugins;
import ink.xiuming.xtweak.config.FeatureCategories;
import ink.xiuming.xtweak.config.ConfigEnums.DropStyleMode;
import ink.xiuming.xtweak.config.FeatureCategories.Category;
import ink.xiuming.xtweak.config.PersonalConfig;
import ink.xiuming.xtweak.config.PersonalConfig.ItemEntityStyle;
import ink.xiuming.xtweak.config.XTweakConfigHandler;
import ink.xiuming.xtweak.config.XTweakConfigs.Features;
import ink.xiuming.xtweak.config.XTweakConfigs.Generic;
import ink.xiuming.xtweak.config.XTweakConfigs.HudEditing;
import ink.xiuming.xtweak.config.XTweakConfigs.Instance;
import ink.xiuming.xtweak.feature.FeatureGuard;
import ink.xiuming.xtweak.feature.MalilibDragScroll;
import ink.xiuming.xtweak.feature.XtweakLog;
import ink.xiuming.xtweak.feature.piston.PbSharedConfig;
import ink.xiuming.xtweak.options.ConfigAvailability;
import ink.xiuming.xtweak.options.ConfigCompanion;
import ink.xiuming.xtweak.options.ConfigFavorites;
import ink.xiuming.xtweak.options.ConfigLiveUpdate;
import ink.xiuming.xtweak.options.ConfigUiLayout;
import ink.xiuming.xtweak.options.ConfigVisibility;
import ink.xiuming.xtweak.options.IConfigWithSettings;
import ink.xiuming.xtweak.options.TestProjects;
import ink.xiuming.xtweak.requirements.FeatureRequirements;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public class XTweakConfigGui extends GuiConfigsBase {
   private static final int TAB_WIDTH = 70;
   private static final int TAB_HEIGHT = 20;
   private static final int TAB_SPACING = 2;
   private static final int TAB_START_X = 10;
   private static final int TAB_Y = 26;
   private static final int TAB_RIGHT_MARGIN = 10;
   private static final int TAB_MAX_WIDTH_RATIO = 70;
   private static final int FILTER_BUTTON_GAP = 8;
   private static final int YACL_LIST_Y = 50;
   private static final int YACL_TAB_HIT_TOP = 20;
   private static final int YACL_TAB_HIT_BOTTOM = 50;
   private static final int YACL_SCROLL_STEP = 24;
   private static int tabRowsHeight = 20;
   // 首次进入（或本次游戏第一次打开界面）默认落在"通用"分类
   private static ConfigGuiTab lastTab = ConfigGuiTab.GENERAL;
   private static final List<ConfigGuiTab> tabOrder = new ArrayList<>();
   private ConfigGuiTab draggingTab;
   private static final int CONTEXT_ITEM_HEIGHT = 16;
   private final List<ContextEntry> contextEntries = new ArrayList<>();
   private IConfigBase contextConfig;
   private boolean contextMenuOpen;
   private int contextMenuX;
   private int contextMenuY;
   private String lastStructure = "";
   private String lastSharedWhitelist;
   private final Map<IConfigBase, Integer> depthByConfig = new IdentityHashMap<>();
   private final List<YaclStyleTabButton> tabButtons = new ArrayList<>();
   private YaclStyleTabButton favoritesFilterButton;
   private YaclStyleTabButton pluginManagerButton;
   private boolean lastFavoritesEnabled;
   private boolean lastShowExampleTab;
   private boolean lastYaclStyle;
   private int tabScrollOffset;
   private int maxTabScroll;
   private float lastPartialTick;
   private int nextTabX = 10;
   private int nextTabY = 26;
   private ConfigGuiTab selectedTab = clampTab(lastTab);
   private static final int TAB_LIST_GAP = 2;
   private boolean dragScrollPending;
   private boolean dragScrollActive;
   private boolean dragScrollPrevDown;
   private double dragScrollStartY;
   private int dragScrollStartValue;
   private long dragSampleNanos;
   private int dragSampleValue;
   private double dragVelocity;
   private boolean inertiaActive;
   private double inertiaStartValue;
   private double inertiaDistance;
   private long inertiaStartNanos;
   private long inertiaDurationMs;

   private static void refreshOpenScreenOnPassiveChange() {
      if (ConfigLiveUpdate.consumePassiveChanged()) {
         try {
            Minecraft var0 = Minecraft.getInstance();
            if (var0 != null && var0.screen instanceof XTweakConfigGui var1 && var1.getListWidget() != null) {
               ((WidgetListConfigOptions)var1.getListWidget()).refreshEntries();
            }
         } catch (Throwable var3) {
         }
      }
   }

   private static void refreshOpenScreenIfStructureChanged() {
      try {
         Minecraft var0 = Minecraft.getInstance();
         if (var0 != null && var0.screen instanceof XTweakConfigGui var1) {
            var1.refreshListIfStructureChanged();
         }
      } catch (Throwable var3) {
      }
   }

   public void refreshListIfStructureChanged() {
      if (this.getListWidget() != null) {
         String var1 = PbSharedConfig.WHITELIST.getStringValue();
         if (this.lastSharedWhitelist == null) {
            this.lastSharedWhitelist = var1;
         } else if (!this.lastSharedWhitelist.equals(var1)) {
            this.lastSharedWhitelist = var1;
            ((WidgetListConfigOptions)this.getListWidget()).refreshEntries();
            return;
         }

         if (Features.SHOW_EXAMPLE_TAB.getBooleanValue() != this.lastShowExampleTab) {
            this.initGui();
         } else if (isYaclStyle() != this.lastYaclStyle) {
            this.initGui();
         } else if (ConfigFavorites.isEnabled() != this.lastFavoritesEnabled) {
            this.initGui();
         } else {
            String var2 = this.computeStructureFingerprint();
            if (!var2.equals(this.lastStructure)) {
               ((WidgetListConfigOptions)this.getListWidget()).refreshEntries();
            }
         }
      }
   }

   private static DropStyleMode currentDropStyleMode() {
      return ItemEntityStyle.MODE.getOptionListValue() instanceof DropStyleMode var1 ? var1 : DropStyleMode.PHYSICS;
   }

   public XTweakConfigGui() {
      super(10, 50, "xtweak", null, "X-Tweak 配置", new Object[0]);
      this.setHoverInfoProvider(var0 -> ink.xiuming.xtweak.util.RichText.toLegacy(FeatureRequirements.hoverInfo(var0)));
   }

   private static boolean isYaclStyle() {
      return Features.YACL_STYLE.getBooleanValue();
   }

   public static void reloadTabOrderFromConfig() {
      loadTabOrder();
   }

   private static final String[] DEFAULT_TAB_ORDER = {
           "ALL", "GENERAL", "AUTO", "MOVEMENT", "DISPLAY", "OPERATION",
           "FIX", "SPECIAL", "SECURITY", "PERFORMANCE", "DEBUG", "INSTANCE", "LINKAGE"
   };

   private static void loadTabOrder() {
      tabOrder.clear();

      java.util.List<String> savedTabs = PersonalConfig.UiLayout.TAB_ORDER.getStrings();

      if (savedTabs.isEmpty()) {
         savedTabs = java.util.Arrays.asList(DEFAULT_TAB_ORDER);
      }

      for (String name : savedTabs) {
         try {
            ConfigGuiTab tab = ConfigGuiTab.valueOf(name);

            if (tabOrder.contains(tab) == false) {
               tabOrder.add(tab);
            }
         } catch (IllegalArgumentException ignored) {
         }
      }

      for (ConfigGuiTab tab : ConfigGuiTab.values()) {
         if (tabOrder.contains(tab) == false) {
            tabOrder.add(tab);
         }
      }
   }

   private static void saveTabOrder() {
      List<String> names = new ArrayList<>(tabOrder.size());

      for (ConfigGuiTab tab : tabOrder) {
         names.add(tab.name());
      }

      PersonalConfig.UiLayout.TAB_ORDER.setStrings(names);
      PersonalConfig.UiLayout.TAB_ORDER.setModified();
      XTweakConfigHandler.saveNow();
   }

   private static List<ConfigGuiTab> visibleTabs() {
      if (tabOrder.isEmpty()) {
         loadTabOrder();
      }

      boolean var0 = Features.SHOW_EXAMPLE_TAB.getBooleanValue();
      ArrayList var1 = new ArrayList(ConfigGuiTab.values().length);

      for (ConfigGuiTab var5 : tabOrder) {
         if (var5 != ConfigGuiTab.INSTANCE || var0) {
            var1.add(var5);
         }
      }

      return var1;
   }

   private static ConfigGuiTab clampTab(ConfigGuiTab var0) {
      return var0 == ConfigGuiTab.INSTANCE && !Features.SHOW_EXAMPLE_TAB.getBooleanValue() ? ConfigGuiTab.AUTO : var0;
   }

   protected int getBrowserHeight() {
      if (isYaclStyle()) {
         return Math.max(40, this.height - 80);
      }

      int var1 = tabRowsHeight - 20;
      return Math.max(40, this.height - 80 - Math.max(0, var1));
   }

   public void initGui() {
      loadTabOrder();
      this.selectedTab = clampTab(lastTab);
      this.lastShowExampleTab = Features.SHOW_EXAMPLE_TAB.getBooleanValue();
      boolean var1 = isYaclStyle();
      this.lastYaclStyle = var1;
      this.tabScrollOffset = 0;
      this.maxTabScroll = 0;
      this.setListPosition(this.getListX(), var1 ? 50 : 26 + this.computeTabRowsHeight() + 2);
      super.initGui();
      this.buildTabButtons();
      this.favoritesFilterButton = null;
      this.lastFavoritesEnabled = ConfigFavorites.isEnabled();
      if (this.lastFavoritesEnabled) {
         String var2 = StringUtils.translate(
            ConfigFavorites.isOnlyFavorites() ? "xtweak.gui.button.favoritesFilter.all" : "xtweak.gui.button.favoritesFilter.only", new Object[0]
         );
         int var3;
         int var4;
         if (var1) {
            var3 = 0;
            var4 = 26;
         } else {
            YaclStyleTabButton var5 = new YaclStyleTabButton(0, 0, -1, 20, var2);
            int var6 = this.getTabAvailableWidth();
            var3 = this.nextTabX;
            var4 = this.nextTabY;
            if (var3 + 8 + var5.getWidth() > var6) {
               var3 = 10;
               var4 += 22;
            } else {
               var3 += 8;
            }
         }

         YaclStyleTabButton var8 = new YaclStyleTabButton(var3, var4, -1, 20, var2);
         this.addButton(var8, (var1x, var2x) -> this.toggleFavoritesFilter());
         this.favoritesFilterButton = var8;
      }

      // 插件管理器入口：非 YACL 风格接在页签行末尾并跟随换行；YACL 风格下按钮区被裁剪，固定在页签行最左端。
      String pluginManagerText = StringUtils.translate("xtweak.plugin.button.open", new Object[0]);
      this.pluginManagerButton = new YaclStyleTabButton(0, 0, -1, 20, pluginManagerText);

      if (this.pluginManagerButton.getWidth() > 96) {
         this.pluginManagerButton.setWidth(96);
      }

      if (var1) {
         this.pluginManagerButton.setPosition(10, 26);
      } else {
         int var9 = this.favoritesFilterButton != null
               ? this.favoritesFilterButton.getX() + this.favoritesFilterButton.getWidth() + 8
               : this.nextTabX;
         int var10 = this.favoritesFilterButton != null ? this.favoritesFilterButton.getY() : this.nextTabY;

         if (var9 > 10 && var9 + this.pluginManagerButton.getWidth() > this.getTabAvailableWidth()) {
            var9 = 10;
            var10 += 22;
         } else if (this.favoritesFilterButton == null && var9 > 10) {
            var9 += 8;
         }

         this.pluginManagerButton.setPosition(var9, var10);
      }

      this.addButton(this.pluginManagerButton, (var11, var12) -> this.minecraft.setScreen(new PluginManagerScreen(this)));

      if (var1) {
         this.layoutYaclTabs();
      }
   }

   private void buildTabButtons() {
      this.tabButtons.clear();
      if (isYaclStyle()) {
         int var9 = -2;

         for (ConfigGuiTab var11 : visibleTabs()) {
            YaclStyleTabButton var12 = new YaclStyleTabButton(0, 0, -1, 20, var11.getDisplayName());
            int var13 = var12.getWidth();
            YaclStyleTabButton var14 = new YaclStyleTabButton(0, 0, var13, 20, var11.getDisplayName());
            var14.setTab(var11);
            var14.setSelected(this.selectedTab == var11);
            this.addButton(var14, (var2x, var3x) -> this.selectTab(var11));
            this.tabButtons.add(var14);
            var9 += var13 + 2;
         }

         this.nextTabX = 10 + Math.max(0, var9);
         this.nextTabY = 26;
      } else {
         int var1 = this.getTabAvailableWidth();
         int var2 = 10;
         byte var3 = 26;

         for (ConfigGuiTab var5 : visibleTabs()) {
            YaclStyleTabButton var6 = new YaclStyleTabButton(0, 0, -1, 20, var5.getDisplayName());
            int var7 = var6.getWidth();
            if (var2 > 10 && var2 + var7 > var1) {
               var2 = 10;
               var3 += 22;
            }

            YaclStyleTabButton var8 = new YaclStyleTabButton(var2, var3, var7, 20, var5.getDisplayName());
            var8.setTab(var5);
            var8.setSelected(this.selectedTab == var5);
            var8.setEnabled(this.selectedTab != var5);
            this.addButton(var8, (var2x, var3x) -> this.selectTab(var5));
            this.tabButtons.add(var8);
            var2 += var7 + 2;
         }

         this.nextTabX = var2;
         this.nextTabY = var3;
      }
   }

   private int getTabAvailableWidth() {
      return Math.max(80, this.width * 70 / 100 - 10);
   }

   private int computeTabRowsHeight() {
      if (isYaclStyle()) {
         tabRowsHeight = 20;
         return 20;
      }

      int var1 = this.getTabAvailableWidth();
      int var2 = 10;
      int var3 = 1;

      for (ConfigGuiTab var5 : visibleTabs()) {
         YaclStyleTabButton var6 = new YaclStyleTabButton(0, 0, -1, 20, var5.getDisplayName());
         int var7 = var6.getWidth();
         if (var2 > 10 && var2 + var7 > var1) {
            var2 = 10;
            var3++;
         }

         var2 += var7 + 2;
      }

      if (ConfigFavorites.isEnabled()) {
         String var8 = StringUtils.translate(
            ConfigFavorites.isOnlyFavorites() ? "xtweak.gui.button.favoritesFilter.all" : "xtweak.gui.button.favoritesFilter.only", new Object[0]
         );
         YaclStyleTabButton var10 = new YaclStyleTabButton(0, 0, -1, 20, var8);
         if (var2 + 8 + var10.getWidth() > var1) {
            var3++;
         }
      }

      // 插件管理器入口也要占位：页签行排不下时会换到下一行，这里补算行数，避免按钮盖住列表。
      int var11 = var2;

      if (ConfigFavorites.isEnabled()) {
         YaclStyleTabButton var12 = new YaclStyleTabButton(0, 0, -1, 20, StringUtils.translate(
            ConfigFavorites.isOnlyFavorites() ? "xtweak.gui.button.favoritesFilter.all" : "xtweak.gui.button.favoritesFilter.only", new Object[0]
         ));

         if (var11 + 8 + var12.getWidth() > var1) {
            var11 = 10;
         } else {
            var11 += 8 + var12.getWidth();
         }
      }

      YaclStyleTabButton var13 = new YaclStyleTabButton(0, 0, -1, 20,
            StringUtils.translate("xtweak.plugin.button.open", new Object[0]));

      if (var11 > 10 && var11 + 8 + var13.getWidth() > var1) {
         var3++;
      }

      tabRowsHeight = var3 * 20 + (var3 - 1) * 2;
      int var9 = Math.max(20, this.height * 40 / 100);
      tabRowsHeight = Math.min(tabRowsHeight, var9);
      return tabRowsHeight;
   }

   private void toggleFavoritesFilter() {
      boolean var1 = !ConfigFavorites.isOnlyFavorites();
      ConfigFavorites.setOnlyFavorites(var1);
      if (this.favoritesFilterButton != null) {
         String var2 = StringUtils.translate(var1 ? "xtweak.gui.button.favoritesFilter.all" : "xtweak.gui.button.favoritesFilter.only", new Object[0]);
         this.favoritesFilterButton.setDisplayString(var2);
         this.favoritesFilterButton.setWidth(this.favoritesFilterButton.getStringWidth(var2) + 10);
         if (isYaclStyle()) {
            this.layoutYaclTabs();
         }
      }

      if (this.getListWidget() != null) {
         ((WidgetListConfigOptions)this.getListWidget()).refreshEntries();
      }
   }

   protected WidgetListConfigOptions createListWidget(int var1, int var2) {
      return new XTweakListWidgetListConfigOptions(
         var1, var2, this.getBrowserWidth(), this.getBrowserHeight(), this.getConfigWidth(), 0.0F, this.useKeybindSearch(), this
      );
   }

   private void selectTab(ConfigGuiTab var1) {
      if (this.selectedTab != var1) {
         if (ConfigUiLayout.isEditMode()) {
            this.exitEditMode(false);
         }

         this.closeContextMenu();
         this.selectedTab = var1;
         lastTab = var1;
         this.updateTabButtons();
         if (this.getListWidget() != null) {
            // 先把这次刷新标记成「换页」，列表才会用左侧滑入而不是整页抬高一行。
            SmoothMotion.markTabSwitch();
            ((WidgetListConfigOptions)this.getListWidget()).refreshEntries();
         }
      }
   }

   private void updateTabButtons() {
      List var1 = visibleTabs();
      boolean var2 = isYaclStyle();

      for (int var3 = 0; var3 < var1.size() && var3 < this.tabButtons.size(); var3++) {
         YaclStyleTabButton var4 = this.tabButtons.get(var3);
         boolean var5 = this.selectedTab == var1.get(var3);
         var4.setSelected(var5);
         var4.setEnabled(var2 || !var5);
      }
   }

   private YaclStyleTabButton tabButtonAt(double var1, double var3) {
      for (YaclStyleTabButton var5 : this.tabButtons) {
         if (var5.isMouseOver((int)var1, (int)var3)) {
            return var5;
         }
      }

      return null;
   }

   private void beginTabDrag(ConfigGuiTab var1) {
      this.draggingTab = var1;
   }

   private void dragTabTo(double var1, double var3) {
      YaclStyleTabButton var5 = this.tabButtonAt(var1, var3);

      if (var5 != null && var5.getTab() != null && var5.getTab() != this.draggingTab) {
         this.reorderTabs(this.draggingTab, var5.getTab());
      }
   }

   private void reorderTabs(ConfigGuiTab var1, ConfigGuiTab var2) {
      int var3 = tabOrder.indexOf(var1);
      int var4 = tabOrder.indexOf(var2);

      if (var3 < 0 || var4 < 0 || var3 == var4) {
         return;
      }

      final java.util.Map<String, double[]> previousPositions = this.tabPositions();

      tabOrder.remove(var3);
      tabOrder.add(var4, var1);

      List<ConfigGuiTab> var5 = visibleTabs();
      List<YaclStyleTabButton> var6 = new ArrayList<>(this.tabButtons.size());

      for (ConfigGuiTab var8 : var5) {
         for (YaclStyleTabButton var10 : this.tabButtons) {
            if (var10.getTab() == var8) {
               var6.add(var10);
               break;
            }
         }
      }

      if (var6.size() == this.tabButtons.size()) {
         this.tabButtons.clear();
         this.tabButtons.addAll(var6);
         this.relayoutTabButtons();
         this.updateTabButtons();

         if (isYaclStyle() == false) {
            this.tabRowsHeight = this.computeTabRowsHeight();
            this.setListPosition(this.getListX(), 26 + this.tabRowsHeight + 2);
         }

         // 拖动分类页换位后，让各页从旧位置平滑滑到新位置。
         SmoothMotion.animateTabs(previousPositions, this.tabPositions());
      }
   }

   /** 当前分类页按钮的坐标，用于换位后的平滑动画。 */
   private java.util.Map<String, double[]> tabPositions() {
      final java.util.Map<String, double[]> positions = new java.util.HashMap<>();

      for (YaclStyleTabButton button : this.tabButtons) {
         if (button.getTab() != null) {
            positions.put(button.getTab().name(), new double[] { button.getX(), button.getY() });
         }
      }

      return positions;
   }

   private void relayoutTabButtons() {
      if (isYaclStyle()) {
         this.layoutYaclTabs();
         return;
      }

      int var1 = this.getTabAvailableWidth();
      int var2 = 10;
      int var3 = 26;

      for (YaclStyleTabButton var5 : this.tabButtons) {
         int var6 = var5.getWidth();

         if (var2 > 10 && var2 + var6 > var1) {
            var2 = 10;
            var3 += 22;
         }

         var5.setPosition(var2, var3);
         var2 += var6 + 2;
      }

      this.nextTabX = var2;
      this.nextTabY = var3;

      if (this.favoritesFilterButton != null) {
         int var7 = var2;
         int var8 = var3;
         int var9 = this.favoritesFilterButton.getWidth();

         if (var7 > 10 && var7 + 8 + var9 > var1) {
            var7 = 10;
            var8 += 22;
         } else {
            var7 += 8;
         }

         this.favoritesFilterButton.setPosition(var7, var8);
      }
   }

   private void finishTabDrag() {
      if (this.draggingTab != null) {
         this.draggingTab = null;

         // 编辑模式里分类拖动只是预览：确认时统一保存，取消时重新读回。
         if (ConfigUiLayout.isEditMode() == false) {
            saveTabOrder();
         }
      }
   }

   public void render(GuiGraphics var1, int var2, int var3, float var4) {
      // 折叠动画到时间就收尾：真正收起分组并刷新列表
      SmoothMotion.tick();
      this.pollDragScroll(var2, var3);
      this.lastPartialTick = var4;
      super.render(var1, var2, var3, var4);
      this.drawMoveHint(var1);
      this.drawDragGhost(var1, var2, var3);
      this.drawContextMenu(var1, var2, var3);
      this.drawTabTooltip(var1, var2, var3);
   }

   protected void drawScreenBackground(GuiContext var1, int var2, int var3) {
      if (!isYaclStyle()) {
         super.drawScreenBackground(var1, var2, var3);
      } else {
         if (this.minecraft.level == null) {
            this.renderPanorama(var1, this.lastPartialTick);
         }

         this.renderBlurredBackground(var1);
         this.renderMenuBackground(var1);
         int var4 = this.getListY();
         var1.blit(RenderPipelines.GUI_TEXTURED, Screen.HEADER_SEPARATOR, 0, var4 - 6, 0.0F, 0.0F, this.width, 2, 32, 2);
         var1.blit(RenderPipelines.GUI_TEXTURED, Screen.FOOTER_SEPARATOR, 0, var4 + this.getBrowserHeight(), 0.0F, 0.0F, this.width, 2, 32, 2);
      }

      // 背景画完、标题与控件画之前：给插件留的"配置界面背景层"钩子。
      ConfigScreenBackgrounds.render(var1, this, var2, var3, this.lastPartialTick);
   }

   protected void drawTitle(GuiContext var1, int var2, int var3, float var4) {
      if (!isYaclStyle()) {
         super.drawTitle(var1, var2, var3, var4);
      } else {
         this.drawString(var1, this.getTitleString(), 10, 8, -1);
      }
   }

   protected void drawButtons(GuiContext var1, int var2, int var3, float var4) {
      if (!isYaclStyle()) {
         super.drawButtons(var1, var2, var3, var4);
      } else {
         var1.enableScissor(0, 20, this.getTabAvailableWidth(), 50);
         super.drawButtons(var1, var2, var3, var4);
         var1.disableScissor();
      }
   }

   public boolean onMouseScrolled(double var1, double var3, double var5, double var7) {
      if (isYaclStyle() && var3 >= 20.0 && var3 <= 50.0) {
         double var9 = var7 != 0.0 ? var7 : var5;
         if (var9 != 0.0) {
            int var11 = this.tabScrollOffset - (int)Math.round(var9 * 24.0);
            int var12 = Math.max(0, Math.min(var11, this.maxTabScroll));
            if (var12 != this.tabScrollOffset) {
               this.tabScrollOffset = var12;
               this.layoutYaclTabs();
            }
         }

         return true;
      } else {
         return super.onMouseScrolled(var1, var3, var5, var7);
      }
   }

   public void onClose() {
      this.finishTabDrag();
      ConfigUiLayout.cancelEditMode();
      XTweakConfigHandler.saveNow();
      this.closeContextMenu();
      super.onClose();
   }

   /** 打开配置界面时把插件 jar 直接拖进窗口即可添加：热加载插件立即生效，Fabric 插件仍需重启。 */
   @Override
   public void onFilesDrop(List<Path> paths) {
      if (paths == null || paths.isEmpty()) {
         return;
      }

      List<Path> jars = new ArrayList<>();

      for (Path path : paths) {
         if (path != null && path.getFileName() != null
               && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) {
            jars.add(path);
         }
      }

      if (jars.isEmpty()) {
         this.addMessage(Message.MessageType.WARNING,
               Component.translatable("xtweak.plugin.status.noJars").getString());
         return;
      }

      try {
         PluginImportResult result = XtweakPlugins.importPluginJars(jars);
         int imported = result == null ? 0 : result.imported();
         int rejected = result == null ? 0 : result.rejected();
         String firstError = firstImportError(result);
         String message = (rejected > 0 && firstError.isEmpty() == false)
               ? Component.translatable("xtweak.plugin.status.importedError", imported, rejected, firstError).getString()
               : Component.translatable("xtweak.plugin.status.imported", imported, rejected).getString();

         this.initGui();
         this.addMessage(rejected > 0 ? Message.MessageType.WARNING : Message.MessageType.SUCCESS, message);
      } catch (Throwable throwable) {
         XtweakLog.error("配置界面", "拖放插件", "导入插件 jar 失败", throwable);
         this.addMessage(Message.MessageType.ERROR,
               Component.translatable("xtweak.plugin.status.importFailed").getString());
      }
   }

   private static String firstImportError(PluginImportResult result) {
      if (result == null) {
         return "";
      }

      try {
         for (String error : result.errors()) {
            if (error != null && error.isBlank() == false) {
               return error.trim();
            }
         }
      } catch (Throwable ignored) {
      }

      return "";
   }

   @Override
   public boolean onKeyTyped(KeyEvent event) {
      if (this.handleMoveEscape(event)) {
         return true;
      }

      // 编辑模式下屏蔽普通控件/文本框的键盘交互，只保留退出入口。
      return ConfigUiLayout.isEditMode() || super.onKeyTyped(event);
   }


   /** ESC 只退出编辑模式并丢弃预览，不关闭界面、不保存位置。 */
   private boolean handleMoveEscape(KeyEvent event) {
      if (ConfigUiLayout.isEditMode() && event.key() == GLFW.GLFW_KEY_ESCAPE) {
         this.exitEditMode(false);
         return true;
      }

      return false;
   }

   private void enterEditMode() {
      ConfigUiLayout.startEditMode();
      this.closeContextMenu();
      if (this.getListWidget() != null) {
         ((WidgetListConfigOptions)this.getListWidget()).refreshEntries();
      }
   }

   /** save=true 保存位置；false 丢弃预览。两者都会关闭编辑模式。 */
   private void exitEditMode(boolean save) {
      this.finishTabDrag();

      if (save) {
         saveTabOrder();
         ConfigUiLayout.confirmEditMode();
      } else {
         ConfigUiLayout.cancelEditMode();
         loadTabOrder();
      }

      XTweakConfigHandler.saveNow();
      this.closeContextMenu();
      if (this.getListWidget() != null) {
         ((WidgetListConfigOptions)this.getListWidget()).refreshEntries();
      }
   }

   public void toggleEditMode() {
      if (ConfigUiLayout.isEditMode()) {
         this.exitEditMode(false);
      } else {
         this.enterEditMode();
      }
   }

   public boolean isCapturingHotkey() {
      return this.activeKeybindButton != null;
   }

   /** 拖动滚动：按下时只记录起点，不拦截点击；移动超过阈值后接管（搜索栏下方整个列表都算拖动区）。 */
   private void beginDragScroll(int mouseX, int mouseY) {
      if (MalilibDragScroll.isEnabled() == false) {
         return;
      }

      if (!(this.getListWidget() instanceof XTweakWidgetListConfigOptions var4)) {
         return;
      }

      GuiScrollBar var5 = var4.getScrollbar();

      if (var5 == null || var5.getMaxValue() <= 0 || var5.wasMouseOver()) {
         return;
      }

      int var6 = this.getListX();
      int var7 = this.getListY();

      if (mouseX < var6 || mouseX >= this.width - 10 || mouseY < var7 || mouseY >= this.height - 6) {
         return;
      }

      // 可交互处（开关/滑条/输入框/曲线图）仍然让给控件自己处理，只拖动空白区域。
      if (var4.isMouseOverInteractive(mouseX, mouseY)) {
         return;
      }

      this.dragScrollPending = true;
      this.dragScrollActive = false;
      this.dragScrollStartY = mouseY;
      this.dragScrollStartValue = var5.getValue();
      this.stopInertia();
   }

   private boolean updateDragScroll(double mouseY) {
      if (this.dragScrollPending == false && this.dragScrollActive == false) {
         return false;
      }

      if (!(this.getListWidget() instanceof XTweakWidgetListConfigOptions var3)) {
         this.dragScrollPending = false;
         this.dragScrollActive = false;
         return false;
      }

      GuiScrollBar var4 = var3.getScrollbar();

      if (var4 == null) {
         this.dragScrollPending = false;
         this.dragScrollActive = false;
         return false;
      }

      if (this.dragScrollActive == false) {
         if (Math.abs(mouseY - this.dragScrollStartY) < 3.0D) {
            return false;
         }

         this.dragScrollActive = true;
         this.dragSampleNanos = System.nanoTime();
         this.dragSampleValue = var4.getValue();
         this.dragVelocity = 0.0D;
      }

      int var5 = MalilibDragScroll.dragValue(
            var4, this.dragScrollStartValue, this.dragScrollStartY, mouseY, var3.getEntryHeightPixels());

      // 记录最近的速度：松手时用它决定要不要"甩"出去一点
      final long sampleNow = System.nanoTime();
      final double sampleDt = (sampleNow - this.dragSampleNanos) / 1_000_000.0D;

      if (sampleDt > 0.5D) {
         final double instant = (var5 - this.dragSampleValue) / sampleDt;

         // 有位移才更新速度；没位移只做温和衰减，免得一帧停顿就把甩动的速度抹掉
         if (instant != 0.0D) {
            this.dragVelocity = this.dragVelocity * 0.35D + instant * 0.65D;
         } else {
            this.dragVelocity *= 0.85D;
         }

         this.dragSampleValue = var5;
         this.dragSampleNanos = sampleNow;
      }

      if (var5 != var4.getValue()) {
         var4.setValue(var5);
         var3.refreshEntries();
      }

      return true;
   }

   /** 松手：如果刚才是快速甩动，按速度给一段沿曲线减速的惯性滚动；正常拖动几乎不生效。 */
   private void startInertia() {
      this.inertiaActive = false;

      if (!PersonalConfig.MalilibSmoothScroll.DRAG_INERTIA.getBooleanValue()) {
         this.dragVelocity = 0.0D;
         return;
      }

      final double tau = PersonalConfig.MalilibSmoothScroll.DRAG_INERTIA_STRENGTH.getDoubleValue();
      final double maxSpeed = PersonalConfig.MalilibSmoothScroll.DRAG_INERTIA_MAX.getDoubleValue();
      final double minDistance = PersonalConfig.MalilibSmoothScroll.DRAG_INERTIA_MIN.getDoubleValue();
      final double speed = Math.max(-maxSpeed, Math.min(maxSpeed, this.dragVelocity));
      final double distance = speed * tau;

      if (Math.abs(distance) < minDistance || !(this.getListWidget() instanceof XTweakWidgetListConfigOptions list)) {
         this.stopInertia();
         return;
      }

      final GuiScrollBar bar = list.getScrollbar();

      if (bar == null || bar.getMaxValue() <= 0) {
         this.stopInertia();
         return;
      }

      this.inertiaStartValue = bar.getValue();
      this.inertiaDistance = distance;
      this.inertiaStartNanos = System.nanoTime();
      this.inertiaDurationMs = Math.max(60L, Math.round(tau * 3.0D));
      this.inertiaActive = true;
      this.dragVelocity = 0.0D;
   }

   private void stopInertia() {
      this.inertiaActive = false;
      this.inertiaDistance = 0.0D;
      this.dragVelocity = 0.0D;
   }

   /** 每帧推进惯性：用配置里的曲线把"滑行进度"映射成距离比例。 */
   private void stepInertia() {
      if (!this.inertiaActive) {
         return;
      }

      if (!(this.getListWidget() instanceof XTweakWidgetListConfigOptions list)) {
         this.stopInertia();
         return;
      }

      final GuiScrollBar bar = list.getScrollbar();

      if (bar == null || bar.getMaxValue() <= 0) {
         this.stopInertia();
         return;
      }

      final double elapsedMs = (System.nanoTime() - this.inertiaStartNanos) / 1_000_000.0D;
      final double progress = elapsedMs / this.inertiaDurationMs;
      final boolean done = progress >= 1.0D;
      final double eased = done ? 1.0D : PersonalConfig.MalilibSmoothScroll.DRAG_INERTIA_CURVE.getCurve().evaluate(progress);
      final int target = (int) Math.round(this.inertiaStartValue + this.inertiaDistance * eased);
      final int clamped = Math.max(0, Math.min(bar.getMaxValue(), target));

      if (done) {
         this.inertiaActive = false;
      }

      if (clamped == bar.getValue()) {
         if (done) {
            this.stopInertia();
         }
         return;
      }

      bar.setValue(clamped);
      list.refreshEntries();

      if (clamped != target) {
         this.stopInertia();
      }
   }

   private boolean finishDragScroll() {
      boolean var1 = this.dragScrollActive;
      this.dragScrollPending = false;
      this.dragScrollActive = false;

      if (var1) {
         this.startInertia();
      }

      return var1;
   }

   /**
    * 每帧轮询：1.21.11 下 malilib 的 onMouseDragged / onMouseReleased 在列表界面里不一定会被派发，
    * 所以拖动滚动改成「每帧读真实鼠标状态 + 移动超过阈值才接管」，普通点击不受影响。
    */
   private void pollDragScroll(int mouseX, int mouseY) {
      boolean var3 = ink.xiuming.xtweak.util.MouseButtons.isLeftDown();

      if (var3 && this.dragScrollPrevDown == false) {
         this.beginDragScroll(mouseX, mouseY);
      }

      if (var3) {
         this.updateDragScroll(mouseY);
      } else if (this.dragScrollPrevDown) {
         this.finishDragScroll();
      } else {
         this.stepInertia();
      }

      this.dragScrollPrevDown = var3;
   }

   @Override
   public boolean onMouseDragged(MouseButtonEvent var1, double var2, double var4) {
      if (this.updateDragScroll(var1.y())) {
         return true;
      }

      if (this.draggingTab != null) {
         this.dragTabTo(var1.x(), var1.y());
         return true;
      }

      if (ConfigUiLayout.isDragging() && this.getListWidget() instanceof XTweakWidgetListConfigOptions var6) {
         IConfigBase var7 = var6.getConfigAt(var1.y());
         if (var7 != null && ConfigUiLayout.moveTo(var7)) {
            var6.refreshEntries();
         }

         return true;
      }

      return super.onMouseDragged(var1, var2, var4);
   }

   @Override
   public boolean onMouseReleased(MouseButtonEvent var1) {
      if (this.finishDragScroll()) {
         return true;
      }

      if (this.draggingTab != null) {
         this.finishTabDrag();
         return true;
      }

      if (ConfigUiLayout.isDragging()) {
         ConfigUiLayout.finishDrag();
         if (this.getListWidget() != null) {
            ((WidgetListConfigOptions)this.getListWidget()).refreshEntries();
         }

         return true;
      }

      return super.onMouseReleased(var1);
   }

   public boolean onMouseClicked(MouseButtonEvent var1, boolean var2) {
      // 玩家重新上手：立刻停掉惯性，避免抢滚动
      this.stopInertia();

      if (var1.button() == 0) {
         this.beginDragScroll((int)var1.x(), (int)var1.y());
      }

      if (this.clickMoveControls(var1)) {
         return true;
      }

      if (this.contextMenuOpen) {
         if (var1.button() == 0 && this.isInsideContextMenu((int)var1.x(), (int)var1.y())) {
            this.runContextEntry((int)var1.x(), (int)var1.y());
            return true;
         }

         this.closeContextMenu();
      }

      if (var1.button() == 1 && ConfigUiLayout.isEditMode()) {
         YaclStyleTabButton var9 = this.tabButtonAt(var1.x(), var1.y());

         if (var9 != null && var9.getTab() != null) {
            this.openTabContextMenu(var9.getTab(), (int)var1.x(), (int)var1.y());
            return true;
         }
      }

      if (var1.button() == 1 && this.getListWidget() instanceof XTweakWidgetListConfigOptions var3) {
         IConfigBase var5 = var3.getConfigAt(var1.y());

         if (ConfigUiLayout.isEditMode()) {
            if (var5 != null) {
               XTweakWidgetConfigOption var8 = var3.getRowAt(var1.y());

               if (var8 != null && var8.isBlankRightOfControls(var1.x(), var1.y())) {
                  this.openEditExitContext((int)var1.x(), (int)var1.y());
               } else {
                  this.openContextMenu(var5, (int)var1.x(), (int)var1.y());
               }
            } else {
               this.openEditExitContext((int)var1.x(), (int)var1.y());
            }

            return true;
         }

         if (var5 == null && this.isInsideListArea(var1.x(), var1.y())) {
            this.openBlankContext((int)var1.x(), (int)var1.y());
            return true;
         }

         if (var5 != null) {
            XTweakWidgetConfigOption var6 = var3.getRowAt(var1.y());

            if (var6 != null && var6.isBlankRightOfControls(var1.x(), var1.y())) {
               this.openBlankContext((int)var1.x(), (int)var1.y());
               return true;
            }
         }
      }

      if (ConfigUiLayout.isEditMode() && var1.button() == 0) {
         YaclStyleTabButton var6 = this.tabButtonAt(var1.x(), var1.y());

         if (var6 != null && var6.getTab() != null) {
            this.beginTabDrag(var6.getTab());
            return true;
         }
      }

      if (ConfigUiLayout.isEditMode()) {
         if (var1.button() == 0 && this.getListWidget() instanceof XTweakWidgetListConfigOptions var6) {
            XTweakWidgetConfigOption var7 = var6.getRowAt(var1.y());

            if (var7 != null && var7.getEntry() != null && var7.getEntry().getConfig() != null) {
               ConfigUiLayout.beginDrag(var7.getEntry().getConfig());
               return true;
            }
         }

         return true;
      }

      return !isYaclStyle()
            || !(var1.y() >= 20.0)
            || !(var1.y() <= 50.0)
            || !(var1.x() >= this.getTabAvailableWidth())
            || this.modSwitchWidget != null && this.modSwitchWidget.isMouseOver((int)var1.x(), (int)var1.y())
         ? super.onMouseClicked(var1, var2)
         : true;
   }

   private boolean isInsideListArea(double var1, double var3) {
      return this.getListWidget() != null
         && var1 >= (double)this.getListX()
         && var1 < (double)(this.getListX() + this.getBrowserWidth())
         && var3 >= (double)this.getListY()
         && var3 < (double)(this.getListY() + this.getBrowserHeight());
   }

   /** 编辑模式下右键分类页：重命名分类（名称 + Tooltip）。 */
   private void openTabContextMenu(ConfigGuiTab var1, int var2, int var3) {
      this.contextConfig = null;
      this.contextEntries.clear();
      this.addContextEntry("xtweak.gui.context.rename", "重命名", () -> {
         this.closeContextMenu();
         this.minecraft.setScreen(new ConfigTabRenameScreen(this, var1));
      });
      this.showContextMenu(var2, var3);
   }

   /** 悬停分类页时显示自定义 Tooltip（没有自定义就不显示）。 */
   private void drawTabTooltip(GuiGraphics var1, int var2, int var3) {
      if (this.contextMenuOpen) {
         return;
      }

      YaclStyleTabButton var4 = this.tabButtonAt(var2, var3);

      if (var4 == null || var4.getTab() == null) {
         return;
      }

      String var5 = ConfigUiLayout.customTabTooltip(var4.getTab().name());

      if (var5 == null || var5.isBlank()) {
         return;
      }

      final String legacy = ink.xiuming.xtweak.util.RichText.toLegacy(unescapeNewlines(var5));

      boolean mathDrawn = false;

      if (ink.xiuming.xtweak.util.math.MathTooltip.containsMath(legacy)) {
         try {
            // 含 $...$ 的提示由自绘 tooltip 排版：原版 tooltip 的 Component 表达不了上下标与分式
            ink.xiuming.xtweak.util.math.MathTooltip.draw(var1, this.font, var2, var3,
                    java.util.List.of(legacy.split("\n")));
            mathDrawn = true;
         } catch (Throwable ignored) {
            mathDrawn = false;
         }
      }

      if (mathDrawn == false) {
         var1.setTooltipForNextFrame(this.font, ink.xiuming.xtweak.util.RichText.toComponent(var5), var2, var3);
      }
   }

   /** 把布局里保存的转义换行（字面量反斜杠+n）还原成真实换行。 */
   private static String unescapeNewlines(String text) {
      return text.replace("\\n", "\n");
   }

   /** 右键选项本身：隐藏 / 显示 / 重命名。 */
   public void openContextMenu(IConfigBase var1, int var2, int var3) {
      if (var1 != null) {
         this.contextConfig = var1;
         this.contextEntries.clear();

         // “显示隐藏项目”不能被隐藏，否则关闭后就没有入口再把它找回来。
         if (ConfigUiLayout.isHidingLocked(var1) == false)
         {
            boolean var4 = ConfigUiLayout.isHidden(var1);
            this.addContextEntry(var4 ? "xtweak.gui.context.show" : "xtweak.gui.context.hide", var4 ? "显示" : "隐藏", () -> {
               ConfigUiLayout.toggleHidden(var1);
               this.closeContextMenu();
               this.initGui();
            });
         }
         this.addContextEntry("xtweak.gui.context.rename", "重命名", () -> {
            this.closeContextMenu();
            this.minecraft.setScreen(new ConfigRenameScreen(this, var1));
         });
         this.showContextMenu(var2, var3);
      }
   }

   /** 右键空白位置：仅作为进入编辑模式的额外入口。 */
   /** 编辑模式下右键空白区域：保存并退出 / 不保存退出。 */
   private void openEditExitContext(int var1, int var2) {
      this.contextConfig = null;
      this.contextEntries.clear();
      this.addContextEntry("xtweak.gui.context.saveExit", "保存并退出", () -> this.exitEditMode(true));
      this.addContextEntry("xtweak.gui.context.cancelExit", "不保存退出", () -> this.exitEditMode(false));
      this.showContextMenu(var1, var2);
   }

   private void openBlankContext(int var1, int var2) {
      this.contextConfig = null;
      this.contextEntries.clear();
      this.addContextEntry("xtweak.gui.context.move", "进入编辑模式", () -> {
         this.enterEditMode();
      });
      this.showContextMenu(var1, var2);
   }

   private void showContextMenu(int var1, int var2) {
      this.contextMenuOpen = true;
      int var3 = this.contextMenuWidth();
      int var4 = this.contextMenuHeight();
      this.contextMenuX = Math.max(4, Math.min(var1, this.width - var3 - 4));
      this.contextMenuY = Math.max(4, Math.min(var2, this.height - var4 - 4));
   }

   private void addContextEntry(String var1, String var2, Runnable var3) {
      this.contextEntries.add(new ContextEntry(StringUtils.getTranslatedOrFallback(var1, var2), var3));
   }

   private void closeContextMenu() {
      this.contextMenuOpen = false;
      this.contextConfig = null;
      this.contextEntries.clear();
   }

   private int contextMenuWidth() {
      int var1 = 128;

      for (ContextEntry var3 : this.contextEntries) {
         var1 = Math.max(var1, this.font.width(var3.label) + 18);
      }

      return var1;
   }

   private int contextMenuHeight() {
      return this.contextEntries.size() * 16 + 2;
   }

   private boolean isInsideContextMenu(int var1, int var2) {
      return this.contextMenuOpen
         && var1 >= this.contextMenuX
         && var1 < this.contextMenuX + this.contextMenuWidth()
         && var2 >= this.contextMenuY
         && var2 < this.contextMenuY + this.contextMenuHeight();
   }

   private void runContextEntry(int var1, int var2) {
      int var3 = (var2 - this.contextMenuY) / 16;
      if (var3 >= 0 && var3 < this.contextEntries.size()) {
         this.contextEntries.get(var3).action.run();
      }
   }

   private void drawContextMenu(GuiGraphics var1, int var2, int var3) {
      if (this.contextMenuOpen && !this.contextEntries.isEmpty()) {
         int var4 = this.contextMenuWidth();
         int var5 = this.contextMenuHeight();
         int var6 = this.contextMenuX;
         int var7 = this.contextMenuY;
         var1.fill(var6 - 1, var7 - 1, var6 + var4 + 1, var7 + var5 + 1, 0xCC000000);
         var1.fill(var6, var7, var6 + var4, var7 + var5, 0xB0202020);

         for (int var8 = 0; var8 < this.contextEntries.size(); var8++) {
            int var9 = var7 + 1 + var8 * 16;
            boolean var10 = var2 >= var6 && var2 < var6 + var4 && var3 >= var9 && var3 < var9 + 16;
            if (var10) {
               var1.fill(var6 + 1, var9, var6 + var4 - 1, var9 + 16, 0xCC3A6EA5);
            }

            var1.drawString(this.font, this.contextEntries.get(var8).label, var6 + 8, var9 + 4, -1, false);
         }
      }
   }

   private void drawDragGhost(GuiGraphics var1, int var2, int var3) {
      IConfigBase var4 = ConfigUiLayout.dragging();
      if (var4 == null || this.getListWidget() == null) {
         return;
      }

      int var5 = this.getListX();
      int var6 = Math.max(this.getListY(), Math.min(var3 - 10, this.height - 20));
      int var7 = Math.max(120, this.width - var5 - 10);
      var1.fill(var5, var6, var5 + var7, var6 + 20, 0xAA3A6EA5);
      var1.drawString(this.font, var4.getConfigGuiDisplayName(), var5 + 8, var6 + 6, -1, false);
   }

   private void drawMoveHint(GuiGraphics var1) {
      if (!ConfigUiLayout.isEditMode()) {
         return;
      }

      String var2 = StringUtils.getTranslatedOrFallback("xtweak.gui.move.hint", "编辑模式：拖动选项/分类调整顺序，右键选项或分类页改名与 Tooltip；ESC 取消且不保存");
      int var3 = this.height - 24;
      int var4 = this.moveSaveX();
      int var5 = this.moveCancelX();
      var1.drawString(this.font, var2, 10, var3 + 7, -11398, false);
      var1.fill(var4, var3, var4 + 84, var3 + 20, -13673164);
      var1.fill(var4 + 1, var3 + 1, var4 + 83, var3 + 19, -12681914);
      var1.drawString(this.font, StringUtils.getTranslatedOrFallback("xtweak.gui.move.save", "保存位置"), var4 + 8, var3 + 6, -1, false);
      var1.fill(var5, var3, var5 + 64, var3 + 20, -10965458);
      var1.fill(var5 + 1, var3 + 1, var5 + 63, var3 + 19, -8573890);
      var1.drawString(this.font, StringUtils.getTranslatedOrFallback("xtweak.gui.move.cancel", "取消"), var5 + 10, var3 + 6, -1, false);
   }

   private int moveSaveX() {
      return this.width - 20 - 84 - 6 - 64;
   }

   private int moveCancelX() {
      return this.width - 20 - 64;
   }

   private boolean clickMoveControls(MouseButtonEvent var1) {
      if (ConfigUiLayout.isEditMode() && var1.button() == 0) {
         int var2 = this.height - 24;
         if (var1.y() >= (double)var2 && var1.y() < (double)(var2 + 20)) {
            int var3 = this.moveSaveX();
            if (var1.x() >= (double)var3 && var1.x() < (double)(var3 + 84)) {
               this.exitEditMode(true);
               this.initGui();
               return true;
            }

            int var4 = this.moveCancelX();
            if (var1.x() >= (double)var4 && var1.x() < (double)(var4 + 64)) {
               this.exitEditMode(false);
               this.initGui();
               return true;
            }
         }
      }

      return false;
   }

   private void layoutYaclTabs() {
      int var1 = this.getTabAvailableWidth();
      int var2 = -2;

      for (YaclStyleTabButton var4 : this.tabButtons) {
         var2 += var4.getWidth() + 2;
      }

      if (this.favoritesFilterButton != null) {
         var2 += this.favoritesFilterButton.getWidth() + 2;
      }

      // 插件管理器入口固定在页签行最左端；页签整体右移它的宽度，横向滚动范围相应扩大。
      int var3 = this.pluginManagerButton != null ? this.pluginManagerButton.getWidth() + 4 : 0;
      this.maxTabScroll = Math.max(0, 10 + var3 + var2 - var1);
      this.tabScrollOffset = Math.max(0, Math.min(this.tabScrollOffset, this.maxTabScroll));
      int var6 = 10 + var3 - this.tabScrollOffset;

      if (this.pluginManagerButton != null) {
         this.pluginManagerButton.setPosition(10, 26);
      }

      for (YaclStyleTabButton var5 : this.tabButtons) {
         var5.setPosition(var6, 26);
         var6 += var5.getWidth() + 2;
      }

      if (this.favoritesFilterButton != null) {
         this.favoritesFilterButton.setPosition(var6 + 8, 26);
      }
   }

   /** 插件语言 / 显示名热更新后重建界面（重读布局 + 重新生成标签和列表）。 */
   public void refreshAfterLanguageChange() {
      try {
         ConfigUiLayout.reloadFromConfig();
         this.initGui();
      } catch (Throwable ignored) {
      }
   }

   private List<IConfigBase> getCurrentTabOptions() {
      ArrayList var1 = new ArrayList();
      Category var2 = this.selectedTab.getCategory();
      if (var2 == null) {
         var1.addAll(Instance.OPTIONS);
      } else {
         var1.addAll(FeatureCategories.optionsOf(var2, Features.OPTIONS));
         // 调试页只留「打开配置界面 / 插件管理器」两个热键（示例页默认隐藏，只能放这里）
         if (var2 == Category.DEBUG) {
            var1.addAll(Generic.HOTKEY_OPTIONS);
         }

         // 界面平滑动画属于「通用」页：以前跟着 Generic.OPTIONS 一起掉进了调试页，
         // 结果动画生效、开关却找不到。这里固定挂回「通用」页（可折叠分组）。
         if (var2 == Category.GENERAL) {
            var1.addAll(HudEditing.OPTIONS);
            var1.add(Generic.UI_MOTION_GROUP);
         }
      }

      return ConfigUiLayout.sorted(var1, "");
   }

   public ImmutableList<ConfigOptionWrapper> getConfigs() {
      List var1 = this.getCurrentTabOptions();
      this.lastStructure = this.computeStructureFingerprint(var1);
      this.depthByConfig.clear();
      this.collectDepths(var1, 0);
      Builder var2 = ImmutableList.builder();
      this.addOptions(var2, var1, 0);
      return var2.build();
   }

   private static boolean isRowVisible(IConfigBase var0) {
      return TestProjects.isVisible(var0)
         && ConfigVisibility.isVisible(var0)
         && !ConfigCompanion.isCompanion(var0)
         && (!ConfigUiLayout.isHidden(var0) || ConfigUiLayout.showHidden());
   }

   private void collectDepths(Iterable<? extends IConfigBase> var1, int var2) {
      for (IConfigBase var4 : var1) {
         this.depthByConfig.put(var4, var2);
         if (var4 instanceof IConfigWithSettings var5) {
            this.collectDepths(ConfigUiLayout.sorted(var5.getSubSettings(), var4.getName()), var2 + 1);
         }
      }
   }

   private static List<IConfigBase> toList(Iterable<? extends IConfigBase> var0) {
      ArrayList var1 = new ArrayList();

      for (IConfigBase var3 : var0) {
         var1.add(var3);
      }

      return var1;
   }

   private static List<IConfigBase> sortedSiblings(Iterable<? extends IConfigBase> var0) {
      List var1 = toList(var0);
      return var1.isEmpty() ? var1 : ConfigUiLayout.sorted(var1, ConfigUiLayout.parentKey((IConfigBase)var1.get(0)));
   }

   private String computeStructureFingerprint() {
      return this.computeStructureFingerprint(this.getCurrentTabOptions());
   }

   private String computeStructureFingerprint(List<? extends IConfigBase> var1) {
      StringBuilder var2 = new StringBuilder(512);
      this.collectStructure(var1, 0, var2);
      var2.append("#favoritesEnabled=").append(ConfigFavorites.isEnabled()).append('\n');
      var2.append("#onlyFavorites=").append(ConfigFavorites.isOnlyFavorites()).append('\n');
      var2.append("#showHidden=").append(ConfigUiLayout.showHidden()).append('\n');
      return var2.toString();
   }

   private void collectStructure(Iterable<? extends IConfigBase> var1, int var2, StringBuilder var3) {
      for (IConfigBase var5 : sortedSiblings(var1)) {
         if (isRowVisible(var5)) {
            boolean var6 = ConfigFavorites.isEnabled() && ConfigFavorites.isFavorite("xtweak", var5);
            var3.append(var5.getName())
               .append('|')
               .append(var2)
               .append(FeatureGuard.isConfigFailed(var5) ? "|failed" : "")
               .append(ConfigAvailability.isDisabled(var5) ? "|disabled" : "")
               .append(var6 ? "|favorite" : "");
            IConfigBase var7 = ConfigCompanion.valueOf(var5);
            if (var7 != null) {
               var3.append(ConfigAvailability.isDisabled(var7) ? "|valueDisabled" : "|valueEnabled");
            }

            var3.append('\n');
            if (var5 instanceof IConfigWithSettings var8 && var8.isExpanded()) {
               this.collectStructure(var8.getSubSettings(), var2 + 1, var3);
            }
         }
      }
   }

   private void addOptions(Builder<ConfigOptionWrapper> var1, Iterable<? extends IConfigBase> var2, int var3) {
      for (IConfigBase var5 : sortedSiblings(var2)) {
         if (isRowVisible(var5)) {
            Integer var6 = this.depthByConfig.get(var5);
            // 深度表偶尔会把已经嵌套展示的项记成顶层（插件/热加载重登记），这里以实际遍历层级兜底。
            ConfigIndent.applyIndent(var5, var6 == null ? var3 : Math.max(var6, var3));
            var1.add(new ConfigOptionWrapper(var5));
            if (var5 instanceof IConfigWithSettings var7 && var7.isExpanded()) {
               this.addOptions(var1, var7.getSubSettings(), var3 + 1);
            }
         }
      }
   }
   private static final class ContextEntry {
      private final String label;
      private final Runnable action;

      private ContextEntry(String label, Runnable action) {
         this.label = label;
         this.action = action;
      }
   }

   static {
      ConfigVisibility.register(ItemEntityStyle.ROTATE_SPEED,
              () -> currentDropStyleMode() == DropStyleMode.PHYSICS || currentDropStyleMode() == DropStyleMode.PHYSICS_MERGED);
      ConfigVisibility.register(ItemEntityStyle.AIR_ROTATE_MULTIPLIER,
              () -> currentDropStyleMode() == DropStyleMode.PHYSICS || currentDropStyleMode() == DropStyleMode.PHYSICS_MERGED);
      ConfigVisibility.register(ItemEntityStyle.RENDER_SIDES, () -> currentDropStyleMode() == DropStyleMode.FLAT_2D);
      ConfigVisibility.register(ItemEntityStyle.CAST_SHADOWS, () -> currentDropStyleMode() == DropStyleMode.FLAT_2D);
      ConfigVisibility.register(ItemEntityStyle.AFFECT_3D_MODELS, () -> currentDropStyleMode() == DropStyleMode.FLAT_2D);
      ConfigLiveUpdate.addListener(XTweakConfigGui::refreshOpenScreenIfStructureChanged);
      ConfigLiveUpdate.addListener(XTweakConfigGui::refreshOpenScreenOnPassiveChange);
   }
}

package ink.xiuming.xtweak.feature.litematica.preview.gui.widget;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting.Entry;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.PoseStack;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreview;
import ink.xiuming.xtweak.feature.litematica.preview.SchematicPreviewConfigs;
import ink.xiuming.xtweak.feature.litematica.preview.gui.GuiSchematicPreviewFullscreen;
import ink.xiuming.xtweak.feature.litematica.preview.render.PreviewsCache;
import ink.xiuming.xtweak.feature.litematica.preview.render.SchematicPreviewRenderer;

public class SchematicPreviewWidget extends WidgetBase {
   private final SchematicPreviewWidget.Renderer renderer = new SchematicPreviewWidget.Renderer(this.mc);
   private final Runnable tickAction = this::tick;
   private final List<AbstractWidget> buttons;
   private final Vector3f rotOrigin = new Vector3f();
   private final PreviewsCache cache;
   private final boolean nonStatic;
   private Path schematicFile;
   private LitematicaSchematic lastSchematic;
   private RenderTarget framebuffer;
   private boolean mouseDragging;
   private int lastMouseX;
   private int lastMouseY;
   private boolean fullscreen;
   private boolean freecam;
   private float distance;
   private float yRot;
   private float xRot;

   public SchematicPreviewWidget(PreviewsCache cache, boolean nonStatic) {
      super(0, 0, 0, 0);
      this.cache = cache;
      this.nonStatic = nonStatic;
      this.buttons = nonStatic
         ? List.of(
            new OnOffButton(
               6,
               6,
               Component.translatable("button.schematicpreview.fullscreen"),
               this::toggleFullscreen,
               SchematicPreview.id("fullscreen_on"),
               SchematicPreview.id("fullscreen_on_focused"),
               SchematicPreview.id("fullscreen_off"),
               SchematicPreview.id("fullscreen_off_focused")
            ),
            new OnOffButton(
               6,
               6,
               Component.translatable("button.schematicpreview.freecam"),
               this::toggleFreecam,
               SchematicPreview.id("freecam_on"),
               SchematicPreview.id("freecam_on_focused"),
               SchematicPreview.id("freecam_off"),
               SchematicPreview.id("freecam_off_focused")
            )
         )
         : List.of();
   }

   public void setSchematic(Path schematicFile) {
      this.schematicFile = schematicFile;
   }

   public void renderPreviewAndOverlay(GuiGraphics context, int x, int y, int width, int height) {
      SchematicPreview.addTickable(this.tickAction);
      if (x != this.x || y != this.y || width != this.width || height != this.height) {
         this.setPosition(x, y);
         this.setWidth(width);
         this.setHeight(height);
         this.resized();
      }

      int centerX = x + (width >> 1);
      int centerY = y + (height - 10 >> 1);
      CompletableFuture<LitematicaSchematic> loadingSchematic = this.cache.getSchematic(this.schematicFile);
      if (loadingSchematic.isDone()) {
         LitematicaSchematic schematic;
         if (!loadingSchematic.isCompletedExceptionally() && (schematic = loadingSchematic.join()) != null) {
            int maxVolume = SchematicPreviewConfigs.PREVIEW_MAX_VOLUME.getIntegerValue();
            Vec3i size;
            if (!this.nonStatic && maxVolume != 0 && (size = schematic.getTotalSize()).getX() * size.getY() * size.getZ() > maxVolume) {
               context.drawCenteredString(this.textRenderer, "Too big", centerX, centerY, -4473925);
            } else {
               if (this.lastSchematic == null || this.lastSchematic != schematic && !Objects.equals(this.lastSchematic.getFile(), schematic.getFile())) {
                  this.lastSchematic = schematic;
                  this.renderer.newSchematic(schematic);
                  this.resetCameraPos();
               }

               if (!this.renderer.isBuildingTerrainOrStart()) {
                  this.renderPreviewAndOverlay(context, this.mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
               } else {
                  context.drawCenteredString(this.textRenderer, "Building terrain...", centerX, centerY, -4473925);
               }
            }
         } else {
            context.drawCenteredString(this.textRenderer, "Preview load failed", centerX, centerY, -43691);
         }
      } else {
         context.drawCenteredString(this.textRenderer, "Loading preview...", centerX, centerY, -4473925);
      }
   }

   private void resized() {
      int x = this.x + 1;
      int y = this.y + 1;

      for (AbstractWidget button : this.buttons) {
         button.setPosition(x, y);
         x += button.getWidth() + 2;
      }
   }

   private void renderPreviewAndOverlay(GuiGraphics context, float tickDelta) {
      if (this.fullscreen) {
         context.fill(0, 0, context.guiWidth(), context.guiHeight(), -16777216);
      }

      boolean framebufferUpdated = this.prepareFramebuffer();
      if (this.nonStatic || framebufferUpdated || this.renderer.needsReRender()) {
         RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(this.framebuffer.getColorTexture(), 0, this.framebuffer.getDepthTexture(), 1.0);
         this.renderer.render(this.framebuffer, tickDelta);
      }

      context.guiRenderState
         .submitGuiElement(
            new BlitRenderState(
               RenderPipelines.GUI_TEXTURED,
               TextureSetup.singleTexture(this.framebuffer.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
               new Matrix3x2f(context.pose()),
               this.x,
               this.y,
               this.x + this.width,
               this.y + this.height,
               0.0F,
               1.0F,
               1.0F,
               0.0F,
               -1,
               context.scissorStack.peek()
            )
         );
      this.renderOverlay(context, tickDelta);
   }

   private boolean prepareFramebuffer() {
      double scale = this.mc.getWindow().getGuiScale();
      int scaledWidth = (int)(scale * this.width);
      int scaledHeight = (int)(scale * this.height);
      if (this.framebuffer == null) {
         this.framebuffer = new TextureTarget("SchematicPreview", scaledWidth, scaledHeight, true);
         return true;
      } else if (this.framebuffer.width == scaledWidth && this.framebuffer.height == scaledHeight) {
         return false;
      } else {
         this.framebuffer.resize(scaledWidth, scaledHeight);
         return true;
      }
   }

   private void renderOverlay(GuiGraphics context, float tickDelta) {
      int mouseX = this.getMouseX();
      int mouseY = this.getMouseY();

      for (AbstractWidget button : this.buttons) {
         button.render(context, mouseX, mouseY, tickDelta);
      }
   }

   private void toggleFullscreen(boolean fullscreen) {
      if (fullscreen) {
         this.mc.setScreen(new GuiSchematicPreviewFullscreen(this.mc.screen, this));
      } else if (this.mc.screen != null) {
         this.mc.screen.onClose();
      }
   }

   public void setFullScreen(boolean fullscreen) {
      this.fullscreen = fullscreen;
   }

   private void toggleFreecam(boolean freecam) {
      this.freecam = freecam;
      if (!freecam) {
         this.resetCameraPos();
      }
   }

   private void resetCameraPos() {
      Vec3i size = this.lastSchematic.getMetadata().getEnclosingSize();
      this.rotOrigin.set(size.getX() * 0.5F, size.getY() * 0.3F, size.getZ() * 0.5F);
      this.yRot = (float)SchematicPreviewConfigs.PREVIEW_ROTATION_Y.getDoubleValue();
      this.xRot = (float)SchematicPreviewConfigs.PREVIEW_ROTATION_X.getDoubleValue();
      this.distance = Mth.sqrt(Mth.lengthSquared(size.getX() * 0.5F, size.getY() * 0.7F, size.getZ() * 0.5F)) * 2.0F;
      this.updateRendererCameraPos();
      this.renderer.resetPosition();
   }

   private void updateRendererCameraPos() {
      this.renderer.setRotation(-this.xRot, this.yRot);
      Vector3f offset = getRotationVec(this.xRot, 180.0F + this.yRot).mul(-this.distance);
      this.renderer.setPos(this.rotOrigin.x + offset.x, this.rotOrigin.y + offset.y, this.rotOrigin.z + offset.z);
   }

   public void tick() {
      if (this.nonStatic) {
         this.renderer.tick();
         if (this.mouseDragging) {
            int x = this.getMouseX();
            int y = this.getMouseY();
            int deltaX = x - this.lastMouseX;
            int deltaY = y - this.lastMouseY;
            if (deltaX != 0 || deltaY != 0) {
               this.mouseDragged(deltaX, deltaY);
               this.lastMouseX = x;
               this.lastMouseY = y;
            }
         }
      }
   }

   private int getMouseX() {
      return (int)(this.mc.mouseHandler.xpos() * this.mc.getWindow().getGuiScaledWidth() / this.mc.getWindow().getScreenWidth());
   }

   private int getMouseY() {
      return (int)(this.mc.mouseHandler.ypos() * this.mc.getWindow().getGuiScaledHeight() / this.mc.getWindow().getScreenHeight());
   }

   private void mouseDragged(int deltaX, int deltaY) {
      float dX = (float)deltaX / this.width * 180.0F;
      float dY = (float)deltaY / this.height * 180.0F;
      if (this.freecam) {
         this.renderer.setRotation(this.renderer.getPitch() - dY, this.renderer.getYaw() - dX);
      } else {
         this.yRot = Mth.wrapDegrees(this.yRot - dX);
         this.xRot = Mth.clamp(this.xRot + dY, -90.0F, 90.0F);
         this.updateRendererCameraPos();
      }
   }

   protected boolean onMouseClickedImpl(MouseButtonEvent click, boolean doubleClick) {
      if (this.nonStatic) {
         for (AbstractWidget button : this.buttons) {
            if (button.mouseClicked(click, doubleClick)) {
               return true;
            }
         }

         if (click.button() == 0) {
            this.lastMouseX = (int)click.x();
            this.lastMouseY = (int)click.y();
            this.mouseDragging = true;
            return true;
         }
      }

      return false;
   }

   public void onMouseReleasedImpl(MouseButtonEvent click) {
      if (this.nonStatic && click.button() == 0) {
         this.mouseDragging = false;
      }
   }

   public boolean onMouseScrolledImpl(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (this.nonStatic) {
         if (verticalAmount != 0.0) {
            float am = -((float)verticalAmount);
            if (this.freecam) {
               am *= 2.0F * (Minecraft.getInstance().hasShiftDown() ? 2.0F : 1.0F) * (Minecraft.getInstance().hasControlDown() ? 2.0F : 1.0F);
               Vector3f move = getRotationVec(this.renderer.getPitch(), this.renderer.getYaw()).mul(am);
               this.renderer.setPos(this.renderer.getX() + move.x, this.renderer.getY() + move.y, this.renderer.getZ() + move.z);
            } else {
               this.distance = Mth.square(Math.max(0.0F, Mth.sqrt(this.distance) + am * 0.5F));
               this.updateRendererCameraPos();
            }
         }

         return true;
      } else {
         return false;
      }
   }

   public void removed() {
      if (this.framebuffer != null) {
         this.framebuffer.destroyBuffers();
         this.framebuffer = null;
      }

      this.renderer.close();
      SchematicPreview.removeTickable(this.tickAction);
   }

   private static Vector3f getRotationVec(float pitch, float yaw) {
      pitch *= (float) (Math.PI / 180.0);
      yaw *= (float) (Math.PI / 180.0);
      float h = Mth.cos(yaw);
      float i = Mth.sin(yaw);
      float j = Mth.cos(pitch);
      float k = Mth.sin(pitch);
      return new Vector3f(i * j, -k, h * j);
   }

   private static class Renderer {
      private final Minecraft mc;
      private final Quaternionf rotation = new Quaternionf();
      private final Vector3f lastRenderPos = new Vector3f();
      private final Vector3f prevPos = new Vector3f();
      private final Vector3f pos = new Vector3f(0.0F, 2.0F, 100.0F);
      private final Vector2f lastRenderRot = new Vector2f();
      private final Vector2f prevRot = new Vector2f();
      private final Vector2f rot = new Vector2f();
      private final CameraRenderState cameraRenderState = new CameraRenderState();
      private SchematicPreviewRenderer renderer;
      private int lastChunksBuilt;
      private boolean schematicNew;
      @Nullable
      private PerspectiveProjectionMatrixBuffer projectionMatrix;
      @Nullable
      private GpuBuffer globalUniform;

      private Renderer(Minecraft mc) {
         this.mc = mc;
      }

      private void tick() {
         this.resetPosition();
      }

      private void resetPosition() {
         this.prevPos.set(this.pos);
         this.prevRot.set(this.rot);
      }

      private float getX() {
         return this.pos.x;
      }

      private float getY() {
         return this.pos.y;
      }

      private float getZ() {
         return this.pos.z;
      }

      private void setPos(float x, float y, float z) {
         this.pos.set(x, y, z);
      }

      private float getPitch() {
         return this.rot.x;
      }

      private float getYaw() {
         return this.rot.y;
      }

      private void setRotation(float pitch, float yaw) {
         this.rot.set(Mth.clamp(pitch, -90.0F, 90.0F), Mth.wrapDegrees(yaw));
      }

      private void newSchematic(LitematicaSchematic schematic) {
         if (this.renderer == null) {
            this.renderer = new SchematicPreviewRenderer(this.mc);
         }

         this.renderer.setup(schematic);
         this.schematicNew = true;
      }

      private boolean isBuildingTerrainOrStart() {
         return this.renderer.isBuildingTerrain();
      }

      private boolean needsReRender() {
         return this.schematicNew
            || !this.pos.equals(this.lastRenderPos)
            || !this.rot.equals(this.lastRenderRot)
            || this.renderer.getBuiltChunksCount() != this.lastChunksBuilt;
      }

      private void render(RenderTarget framebuffer, float tickDelta) {
         this.schematicNew = false;
         if (!this.isBuildingTerrainOrStart()) {
            this.lastChunksBuilt = this.renderer.getBuiltChunksCount();
            this.lastRenderRot.set(Mth.lerp(tickDelta, this.prevRot.x, this.rot.x), Mth.rotLerp(tickDelta, this.prevRot.y, this.rot.y));
            this.lastRenderPos
               .set(
                  Mth.lerp(tickDelta, this.prevPos.x, this.pos.x),
                  Mth.lerp(tickDelta, this.prevPos.y, this.pos.y),
                  Mth.lerp(tickDelta, this.prevPos.z, this.pos.z)
               );
            Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
            modelViewStack.pushMatrix();
            modelViewStack.set(
               new Matrix4f()
                  .rotation(
                     this.rotation
                        .rotationYXZ(this.lastRenderRot.y * (float) (Math.PI / 180.0), this.lastRenderRot.x * (float) (Math.PI / 180.0), 0.0F)
                        .conjugate()
                  )
            );
            RenderSystem.backupProjectionMatrix();
            if (this.projectionMatrix == null) {
               this.projectionMatrix = new PerspectiveProjectionMatrixBuffer("SchematicPreview");
            }

            RenderSystem.setProjectionMatrix(
               this.projectionMatrix
                  .getBuffer(
                     new Matrix4f()
                        .perspective(
                           (float)SchematicPreviewConfigs.PREVIEW_FOV.getDoubleValue() * (float) (Math.PI / 180.0),
                           (float)framebuffer.width / framebuffer.height,
                           0.05F,
                           4096.0F
                        )
                  ),
               ProjectionType.PERSPECTIVE
            );
            GpuBuffer previousGlobalUniform = RenderSystem.getGlobalSettingsUniform();
            if (this.globalUniform == null) {
               this.globalUniform = RenderSystem.getDevice().createBuffer(() -> "SchematicPreview Global Settings UBO", 136, GlobalSettingsUniform.UBO_SIZE);
            }

            MemoryStack memoryStack = MemoryStack.stackPush();

            try {
               int floorX = Mth.floor(this.lastRenderPos.x);
               int floorY = Mth.floor(this.lastRenderPos.y);
               int floorZ = Mth.floor(this.lastRenderPos.z);
               ByteBuffer byteBuffer = Std140Builder.onStack(memoryStack, GlobalSettingsUniform.UBO_SIZE)
                  .putIVec3(floorX, floorY, floorZ)
                  .putVec3(floorX - this.lastRenderPos.x, floorY - this.lastRenderPos.y, floorZ - this.lastRenderPos.z)
                  .putVec2(Minecraft.getInstance().getWindow().getWidth(), Minecraft.getInstance().getWindow().getHeight())
                  .putFloat(1.0F)
                  .putFloat(0.0F)
                  .putInt(0)
                  .putInt(0)
                  .get();
               RenderSystem.getDevice().createCommandEncoder().writeToBuffer(this.globalUniform.slice(), byteBuffer);
            } catch (Throwable var11) {
               if (memoryStack != null) {
                  try {
                     memoryStack.close();
                  } catch (Throwable var10) {
                     var11.addSuppressed(var10);
                  }
               }

               throw var11;
            }

            if (memoryStack != null) {
               memoryStack.close();
            }

            RenderSystem.setGlobalSettingsUniform(this.globalUniform);
            this.cameraRenderState.initialized = true;
            this.cameraRenderState.orientation = this.rotation;
            this.cameraRenderState.pos = new Vec3(this.lastRenderPos.x, this.lastRenderPos.y, this.lastRenderPos.z);
            this.cameraRenderState.entityPos = this.cameraRenderState.pos;
            this.cameraRenderState.blockPos = BlockPos.containing(this.cameraRenderState.pos);
            this.mc.gameRenderer.getLighting().setupFor(Entry.LEVEL);
            this.renderer.prepareRender(this.cameraRenderState, framebuffer);
            this.renderer.renderBlocks();
            if (SchematicPreviewConfigs.RENDER_TILE.getBooleanValue()) {
               this.renderer.renderBlockEntities(new PoseStack(), tickDelta);
            }

            RenderSystem.setGlobalSettingsUniform(previousGlobalUniform);
            RenderSystem.restoreProjectionMatrix();
            modelViewStack.popMatrix();
         }
      }

      private void close() {
         if (this.renderer != null) {
            this.renderer.close();
            this.renderer = null;
         }

         if (this.projectionMatrix != null) {
            this.projectionMatrix.close();
            this.projectionMatrix = null;
         }

         if (this.globalUniform != null) {
            this.globalUniform.close();
            this.globalUniform = null;
         }
      }
   }
}

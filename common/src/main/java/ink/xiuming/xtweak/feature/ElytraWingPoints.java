package ink.xiuming.xtweak.feature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;

import org.joml.Vector3f;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.phys.Vec3;

public final class ElytraWingPoints
{
    private static final Vec3 LEFT_WING_TIP_LOCAL = new Vec3(-11.0 / 16.0, 21.0 / 16.0, 3.0 / 16.0);

    private static final Vec3 RIGHT_WING_TIP_LOCAL = new Vec3(11.0 / 16.0, 21.0 / 16.0, 3.0 / 16.0);

    private static final long MAX_SAMPLE_AGE_TICKS = 4L;

    private static final int MAX_TRACKED_ENTITIES = 512;

    private static final long PRUNE_INTERVAL_TICKS = 200L;

    private static final Map<Integer, Entry> SAMPLES = new HashMap<>();

    private static long lastPruneTick;

    private ElytraWingPoints()
    {
    }


    public static void sample(Object model, Object state, PoseStack.Pose pose)
    {
        try
        {
            sampleUnchecked(model, state, pose);
        }
        catch (Throwable ignored)
        {
        }
    }

    private static void sampleUnchecked(Object model, Object state, PoseStack.Pose pose)
    {
        if (WingTrail.isEnabled() == false)
        {
            return;
        }

        if (model instanceof ElytraModel elytra)
        {
            if (state instanceof AvatarRenderState avatar)
            {
                if (pose != null && isFirstPersonSelf(avatar) == false)
                {
                    sampleModel(elytra, avatar, pose);
                }
            }
        }
    }

    private static boolean isFirstPersonSelf(AvatarRenderState avatar)
    {
        Minecraft minecraft = Minecraft.getInstance();

        if (minecraft == null || minecraft.player == null || minecraft.options == null)
        {
            return false;
        }

        if (avatar.id != minecraft.player.getId())
        {
            return false;
        }

        return minecraft.options.getCameraType().isFirstPerson();
    }

    private static void sampleModel(ElytraModel elytra, AvatarRenderState avatar, PoseStack.Pose pose)
    {
        Minecraft minecraft = Minecraft.getInstance();
        Camera camera = minecraft.gameRenderer.getMainCamera();

        if (camera.isInitialized() == false)
        {
            return;
        }

        elytra.setupAnim(avatar);

        if (elytra instanceof ElytraWingModels wings)
        {
            PoseStack stack = new PoseStack();
            stack.last().set(pose);
            wings.xtweak$getLeftWing().translateAndRotate(stack);
            Vec3 left = toWorld(stack, LEFT_WING_TIP_LOCAL, camera);

            stack = new PoseStack();
            stack.last().set(pose);
            wings.xtweak$getRightWing().translateAndRotate(stack);
            Vec3 right = toWorld(stack, RIGHT_WING_TIP_LOCAL, camera);

            store(avatar.id, left, right);
        }
    }

    private static Vec3 toWorld(PoseStack stack, Vec3 local, Camera camera)
    {
        Vector3f transformed = new Vector3f((float) local.x, (float) local.y, (float) local.z);
        stack.last().pose().transformPosition(transformed);
        Vec3 cameraPosition = camera.position();

        return new Vec3(
                transformed.x() + cameraPosition.x,
                transformed.y() + cameraPosition.y,
                transformed.z() + cameraPosition.z);
    }

    private static void store(int entityId, Vec3 left, Vec3 right)
    {
        long tick = WingTrail.currentTick();
        Entry entry = SAMPLES.get(entityId);

        if (entry == null)
        {
            if (SAMPLES.size() >= MAX_TRACKED_ENTITIES)
            {
                return;
            }

            entry = new Entry();
            SAMPLES.put(entityId, entry);
        }

        entry.tick = tick;
        entry.left = left;
        entry.right = right;
    }


    public static Vec3[] lookup(int entityId)
    {
        Entry entry = SAMPLES.get(entityId);
        long now = WingTrail.currentTick();

        if (entry == null || entry.left == null || entry.right == null)
        {
            return null;
        }

        if (now < entry.tick || now - entry.tick > MAX_SAMPLE_AGE_TICKS)
        {
            return null;
        }

        return new Vec3[] { entry.left, entry.right };
    }

    public static void prune()
    {
        long now = WingTrail.currentTick();

        if (now - lastPruneTick <= PRUNE_INTERVAL_TICKS)
        {
            return;
        }

        lastPruneTick = now;

        List<Integer> stale = new ArrayList<>();

        for (Map.Entry<Integer, Entry> item : SAMPLES.entrySet())
        {
            Entry entry = item.getValue();

            if (entry.left == null || entry.right == null || now - entry.tick > MAX_SAMPLE_AGE_TICKS)
            {
                stale.add(item.getKey());
            }
        }

        for (int id : stale)
        {
            SAMPLES.remove(id);
        }
    }

    public static int trackedCount()
    {
        return SAMPLES.size();
    }

    private static final class Entry
    {
        private long tick = Long.MIN_VALUE;
        private Vec3 left;
        private Vec3 right;

        private Entry()
        {
        }
    }
}

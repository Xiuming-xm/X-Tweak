package ink.xiuming.xtweak.feature.fix;

import ink.xiuming.xtweak.config.XTweakConfigs;
import ink.xiuming.xtweak.feature.XtweakLog;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.phys.EntityHitResult;

public final class ShieldInteractionFix
{
    private static boolean loggedActive;

    private ShieldInteractionFix()
    {
    }

    public static boolean isEnabled()
    {
        return XTweakConfigs.Features.SHIELD_INTERACTION_FIX.getBooleanValue();
    }

    public static void onHandleKeybinds(Minecraft minecraft)
    {
        if (isEnabled() == false)
        {
            return;
        }

        if (minecraft == null || minecraft.player == null
                || minecraft.level == null || minecraft.gameMode == null)
        {
            return;
        }

        LocalPlayer player = minecraft.player;

        if (player.isUsingItem() == false || player.isBlocking() == false)
        {
            return;
        }

        if (player.isSpectator())
        {
            return;
        }

        KeyMapping keyAttack = minecraft.options.keyAttack;

        boolean clicked = false;

        while (keyAttack.consumeClick())
        {
            clicked = true;
        }

        if (clicked == false && keyAttack.isDown() == false)
        {
            return;
        }

        ItemStack mainHand = player.getMainHandItem();

        if (mainHand.isItemEnabled(minecraft.level.enabledFeatures()) == false)
        {
            return;
        }

        if (loggedActive == false)
        {
            loggedActive = true;
            XtweakLog.info("举盾交互不冲突", "生效",
                    "举盾期间已接管左键：普通攻击走 gameMode.attack，长矛走 piercingAttack");
        }

        PiercingWeapon piercing = mainHand.get(DataComponents.PIERCING_WEAPON);

        if (piercing != null)
        {
            if (clicked == false)
            {
                return;
            }

            minecraft.gameMode.piercingAttack(piercing);
            player.swing(InteractionHand.MAIN_HAND);
            return;
        }

        if (player.cannotAttackWithItem(mainHand, 0))
        {
            return;
        }

        if ((minecraft.hitResult instanceof EntityHitResult) == false)
        {
            return;
        }

        EntityHitResult hit = (EntityHitResult) minecraft.hitResult;
        AttackRange range = mainHand.get(DataComponents.ATTACK_RANGE);

        if (range != null && range.isInRange(player, hit.getLocation()) == false)
        {
            return;
        }

        Entity target = hit.getEntity();

        if (target == null)
        {
            return;
        }

        minecraft.gameMode.attack(player, target);
        player.swing(InteractionHand.MAIN_HAND);
    }
}

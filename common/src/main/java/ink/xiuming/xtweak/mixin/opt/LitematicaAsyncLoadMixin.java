package ink.xiuming.xtweak.mixin.opt;

import org.spongepowered.asm.mixin.Mixin;

import com.google.gson.JsonObject;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import fi.dy.masa.litematica.data.DataManager;
import ink.xiuming.xtweak.feature.opt.LitematicaAsyncLoad;

@Mixin(value = DataManager.class, remap = false)
public abstract class LitematicaAsyncLoadMixin
{
    @WrapMethod(method = "load")
    private static void xtweak$asyncLoad(Operation<Void> original)
    {
        if (LitematicaAsyncLoad.isEnabled())
        {
            LitematicaAsyncLoad.loadAsync(original::call);
        }
        else
        {
            original.call();
        }
    }

    @WrapMethod(method = "fromJson")
    private void xtweak$synchronizedFromJson(JsonObject object, Operation<Void> original)
    {
        if (!LitematicaAsyncLoad.isEnabled())
        {
            original.call(object);
            return;
        }

        synchronized (this)
        {
            original.call(object);
        }
    }
}

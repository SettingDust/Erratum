package settingdust.erratum.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import org.slf4j.Logger;
import settingdust.erratum.Diagnostics;

import java.util.Map;

@Mixin(SimpleJsonResourceReloadListener.class)
abstract class JsonReloadMixin {
    @WrapOperation(method = "scanDirectory",
        at = @At(value = "INVOKE", remap = false, target = "Lorg/slf4j/Logger;error(Ljava/lang/String;[Ljava/lang/Object;)V"))
    private static void erratum$readFailure(Logger logger, String message, Object[] args, Operation<Void> original,
            @Local Map.Entry<?, Resource> entry) {
        original.call(logger, "{} | " + message, Diagnostics.logArguments(entry.getValue().sourcePackId(),
                "data/" + entry.getKey().toString().replace(':', '/'), args));
    }
}

package settingdust.erratum.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import settingdust.erratum.Diagnostics;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import org.slf4j.Logger;

import java.util.Map;

@Mixin(SimpleJsonResourceReloadListener.class)
abstract class JsonReloadMixin {
    @WrapOperation(method = "prepare(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/util/Map;",
        at = @At(value = "INVOKE", remap = false, target = "Lorg/slf4j/Logger;error(Ljava/lang/String;[Ljava/lang/Object;)V"))
    private void erratum$readFailure(Logger logger, String message, Object[] args, Operation<Void> original,
            @Local Map.Entry<?, Resource> entry) {
        original.call(logger, "{} | " + message, Diagnostics.logArguments(entry.getValue().sourcePackId(),
                "data/" + entry.getKey().toString().replace(':', '/'), args));
    }

    @WrapOperation(method = "prepare(Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)Ljava/util/Map;",
        at = @At(value = "INVOKE", remap = false,
            target = "Lcom/mojang/serialization/Codec;parse(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
    private DataResult<?> erratum$parse(Codec<?> codec, DynamicOps<?> ops, Object input,
            Operation<DataResult<?>> original, @Local Map.Entry<?, Resource> entry) {
        return Diagnostics.source(entry.getValue().sourcePackId(), "data/" + entry.getKey().toString().replace(':', '/'), codec, input,
            () -> original.call(codec, ops, input));
    }
}

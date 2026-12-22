package settingdust.erratum.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import settingdust.erratum.Diagnostics;
import com.mojang.serialization.codecs.ListCodec;
import java.util.function.Consumer;
import settingdust.erratum.ListIndex;

@Mixin(value = ListCodec.class, remap = false)
abstract class ListMixin {
    @WrapOperation(method = "lambda$decode$4", at = @At(value = "INVOKE",
        target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"))
    private void erratum$iterate(Consumer<?> source, Object visitor, Operation<Void> original) {
        original.call(source, ListIndex.tracking((Consumer<?>) visitor));
    }

    @WrapOperation(method = "lambda$decode$2", at = @At(value = "INVOKE",
        target = "Lcom/mojang/serialization/Codec;decode(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
    private DataResult<?> erratum$element(Codec<?> codec, DynamicOps<?> ops, Object value, Operation<DataResult<?>> original) {
        DataResult<?> result = original.call(codec, ops, value);
        return Diagnostics.element(result, ListIndex.current(), value, codec);
    }
}

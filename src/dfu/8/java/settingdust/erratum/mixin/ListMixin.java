package settingdust.erratum.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import settingdust.erratum.Diagnostics;
import org.spongepowered.asm.mixin.Shadow;

// DFU keeps the element counter on this private inner class.
@Mixin(targets = "com.mojang.serialization.codecs.ListCodec$DecoderState", remap = false)
abstract class ListMixin {
    @Shadow private int totalCount;

    @WrapOperation(method = "accept", at = @At(value = "INVOKE",
        target = "Lcom/mojang/serialization/Codec;decode(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
    private DataResult<?> erratum$element(Codec<?> codec, DynamicOps<?> ops, Object value, Operation<DataResult<?>> original) {
        DataResult<?> result = original.call(codec, ops, value);
        return Diagnostics.element(result, totalCount - 1, value, codec);
    }
}

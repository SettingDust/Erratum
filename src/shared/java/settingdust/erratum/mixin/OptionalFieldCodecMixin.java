package settingdust.erratum.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.OptionalFieldCodec;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import settingdust.erratum.Diagnostics;

@Mixin(value = OptionalFieldCodec.class, remap = false)
abstract class OptionalFieldCodecMixin {
    @Shadow @Final private String name;
    @Shadow @Final private Codec<?> elementCodec;

    @WrapMethod(method = "decode")
    private DataResult<?> erratum$field(DynamicOps<?> ops, MapLike<?> fields, Operation<DataResult<?>> original) {
        return Diagnostics.field(name, fields, elementCodec, () -> original.call(ops, fields));
    }
}

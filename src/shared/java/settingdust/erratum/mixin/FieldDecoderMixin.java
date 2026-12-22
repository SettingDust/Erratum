package settingdust.erratum.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.FieldDecoder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import settingdust.erratum.Diagnostics;

@Mixin(value = FieldDecoder.class, remap = false)
abstract class FieldDecoderMixin {
    @Shadow @Final protected String name;
    @Shadow @Final private Decoder<?> elementCodec;

    @WrapMethod(method = "decode")
    private DataResult<?> erratum$field(DynamicOps<?> ops, MapLike<?> fields, Operation<DataResult<?>> original) {
        return Diagnostics.field(name, fields, elementCodec, () -> original.call(ops, fields));
    }
}

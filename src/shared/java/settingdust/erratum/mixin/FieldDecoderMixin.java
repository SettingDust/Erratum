package settingdust.erratum.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.FieldDecoder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import settingdust.erratum.Diagnostics;

@Mixin(value = FieldDecoder.class, remap = false)
abstract class FieldDecoderMixin {
    @Shadow @Final protected String name;
    @Shadow @Final private Decoder<?> elementCodec;

    @ModifyReturnValue(method = "decode", at = @At("RETURN"))
    private DataResult<?> erratum$field(DataResult<?> result, DynamicOps<?> ops, MapLike<?> fields) {
        return Diagnostics.field(result, name, fields, elementCodec);
    }
}

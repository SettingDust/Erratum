package settingdust.erratum.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import settingdust.erratum.Diagnostics;

import java.io.Reader;

@Mixin(RegistryDataLoader.class)
abstract class RegistryDataLoaderMixin {
    @WrapOperation(method = "loadRegistryContents",
        at = @At(value = "INVOKE", remap = false, target = "Lcom/google/gson/JsonParser;parseReader(Ljava/io/Reader;)Lcom/google/gson/JsonElement;"))
    private static JsonElement erratum$read(Reader reader, Operation<JsonElement> original,
            @Local ResourceLocation file, @Local Resource resource) {
        try {
            return original.call(reader);
        } catch (JsonParseException error) {
            Diagnostics.syntax(resource.sourcePackId(), erratum$file(file), error);
            throw error;
        }
    }

    @WrapOperation(method = "loadRegistryContents",
        at = @At(value = "INVOKE", remap = false,
            target = "Lcom/mojang/serialization/Decoder;parse(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
    private static DataResult<?> erratum$parseDecoder(Decoder<?> decoder, DynamicOps<?> ops, Object input,
            Operation<DataResult<?>> original, @Local ResourceLocation file, @Local Resource resource) {
        return Diagnostics.source(resource.sourcePackId(), erratum$file(file), decoder, input, () -> original.call(decoder, ops, input));
    }

    @Unique
    private static String erratum$file(ResourceLocation file) {
        return "data/" + file.getNamespace() + "/" + file.getPath();
    }
}

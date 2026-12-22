package settingdust.erratum.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import settingdust.erratum.Diagnostics;

import java.io.Reader;

@Mixin(RegistryDataLoader.class)
abstract class RegistryDataLoaderMixin {
    @WrapOperation(method = "loadElementFromResource",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/util/StrictJsonParser;parse(Ljava/io/Reader;)Lcom/google/gson/JsonElement;"))
    private static JsonElement erratum$read(Reader reader, Operation<JsonElement> original,
            @Local(argsOnly = true) ResourceKey<?> key, @Local(argsOnly = true) Resource resource) {
        try {
            return original.call(reader);
        } catch (JsonParseException error) {
            Diagnostics.syntax(resource.sourcePackId(), erratum$file(key), error);
            throw error;
        }
    }

    @WrapOperation(method = "loadElementFromResource",
        at = @At(value = "INVOKE", remap = false,
            target = "Lcom/mojang/serialization/Decoder;parse(Lcom/mojang/serialization/DynamicOps;Ljava/lang/Object;)Lcom/mojang/serialization/DataResult;"))
    private static DataResult<?> erratum$parseDecoder(Decoder<?> decoder, DynamicOps<?> ops, Object input,
            Operation<DataResult<?>> original, @Local(argsOnly = true) ResourceKey<?> key, @Local(argsOnly = true) Resource resource) {
        return Diagnostics.source(resource.sourcePackId(), erratum$file(key), decoder, input, () -> original.call(decoder, ops, input));
    }

    @Unique
    private static String erratum$file(ResourceKey<?> key) {
        var file = FileToIdConverter.registry(key.registryKey()).idToFile(key.identifier());
        return "data/" + file.getNamespace() + "/" + file.getPath();
    }
}

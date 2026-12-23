package erratum

import earth.terrarium.cloche.api.target.FabricTarget
import earth.terrarium.cloche.api.target.MinecraftTarget
import earth.terrarium.cloche.api.target.NeoforgeTarget
import org.gradle.api.Project
import org.gradle.api.attributes.java.TargetJvmVersion
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.kotlin.dsl.named

fun Project.configureVersion(target: MinecraftTarget, row: Version, preloader: FileCollection) = with(target) {
    minecraftVersion.set(row.game)
    // No external mod Mixins are needed on the compile classpath.
    mixinPreapplication.set(false)
    if (row.javaRelease < 25) mappings { official() }
    configurePlatformSources(this, row)
    val fabric = target is FabricTarget
    val iconFile = if (fabric) fabricIcon else forgeIcon
    metadata.icon.set("$iconDirectory/$iconFile")
    tasks.named<ProcessResources>(sourceSet.processResourcesTaskName) {
        from(iconFile) { into(iconDirectory) }
        if (target is NeoforgeTarget) {
            from("src/neoforge/common/resources") { include("META-INF/services/**") }
        }
    }
    // Forge scans the entire outer archive. Keep its classes readable on Java 17.
    val release = if (fabric) row.javaRelease else 17
    tasks.named<JavaCompile>(sourceSet.compileJavaTaskName) { options.release.set(release) }
    val neo = target is NeoforgeTarget
    for (classpath in listOf(sourceSet.compileClasspathConfigurationName, sourceSet.runtimeClasspathConfigurationName)) {
        when {
            // Resolve game libraries for the runtime JDK while emitting Java 17 bytecode.
            neo -> configurations.named(classpath) {
                attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, row.javaRelease)
            }
            // These stubs pin ASM 9.3 or 9.6, conflicting with Fabric Loader 0.20.1.
            fabric && row.game in setOf("1.21.2", "1.21.4", "1.21.6") -> configurations.named(classpath) {
                resolutionStrategy.force("org.ow2.asm:asm:9.10.1")
            }
        }
    }
    metadata.dependency {
        modId.set("minecraft")
        version {
            start.set(row.first)
            end.set(row.last)
            startInclusive.set(true)
            endExclusive.set(false)
        }
    }
    val clientTarget = requireNotNull(featureName)
    runs {
        client {
            if (neo) {
                val stage = stagePreloaderFor(clientTarget, workingDirectory, preloader)
                runTask.configure { dependsOn(stage) }
            }
        }
    }
}

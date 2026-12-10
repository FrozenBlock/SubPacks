import com.possible_triangle.gradle.settings.ResolutionStrategy

pluginManagement {
    repositories {
        mavenLocal()
        maven("https://maven.quiltmc.org/repository/release") {
            name = "Quilt"
        }
        maven("https://maven.fabricmc.net") {
            name = "Fabric"
        }
        maven("https://maven.neoforged.net/releases") {
            name = "NeoForged"
        }
        maven("https://jitpack.io") {
            name = "Jitpack"
        }
        maven("https://maven.frozenblock.net/snapshot") { // Candlelight & Triangle
            name = "FrozenBlock Snapshot"
        }
        maven("https://maven.minecraftforge.net/") {
            name = "MinecraftForge"
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

val neoforgeSnapshotMaven = settings.providers.gradleProperty("neoforge_snapshot_maven").orNull
if (!neoforgeSnapshotMaven.isNullOrBlank()) {
    pluginManagement {
        repositories {
            maven(neoforgeSnapshotMaven) { name = "NeoForge Snapshots" }
        }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version("1.0.0")
    id("net.frozenblock.triangle.helper") version("1.4")
}

helper {
    versionStrategy = ResolutionStrategy.SNAPSHOT
}

rootProject.name = "SubPacks"

object Constants {
    const val FABRIC: Boolean = true
    const val NEOFORGE: Boolean = true
}

include("sp-common")
project(":sp-common").projectDir = file("common")

if (Constants.FABRIC) {
    include("sp-fabric")
    project(":sp-fabric").projectDir = file("fabric")
}

if (Constants.NEOFORGE) {
    include("sp-neoforge")
    project(":sp-neoforge").projectDir = file("neoforge")
}

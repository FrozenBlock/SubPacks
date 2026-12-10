import com.possible_triangle.gradle.setupGithubRelease

plugins {
    id("net.frozenblock.triangle.core") version("+")
    id("net.frozenblock.triangle.common") version("+") apply(false)
    id("net.frozenblock.triangle.fabric") version("+") apply(false)
    id("net.frozenblock.triangle.neoforge") version("+") apply(false)
    id("net.frozenblock.candlelight") version("+") apply(false)

    id("org.quiltmc.gradle.licenser") version("+") apply(false)
    checkstyle
}

checkstyle {
    configFile = rootProject.file("checkstyle.xml")
    toolVersion = "10.20.2"
}

val mod_id: String by project
val mod_name: String by project
val mod_version: String by project
val subproject_prefix: String by project
val license: String by project
val mod_url: String by project
val source_url: String by project
val issues_url: String by project
val min_fabric_loader_version: String by project
val minecraft_version: String by project
val minecraft_base_version_override: String by project
val sodium_version: String by project

val lombok_version: String by project

mod {
    additional.add("mod_id", mod_id)
    additional.add("mod_version", mod_version)
    additional.add("mod_name", mod_name)
    additional.add("mod_license", license)
    additional.add("mod_url", mod_url)
    additional.add("source_url", source_url)
    additional.add("issues_url", issues_url)
    additional.add("fabric_loader_version", ">=$min_fabric_loader_version")
    if (minecraft_base_version_override.isNotEmpty()) {
        additional.add("minecraft_version", "~$minecraft_base_version_override-")
    } else {
        additional.add("minecraft_version", "~$minecraft_version-")
    }
    additional.add("sodium_version", "~$sodium_version-")
}

setupGithubRelease()

subprojects {
    apply(plugin = "net.frozenblock.triangle.core")
    apply(plugin = "net.frozenblock.candlelight")

    configure<JavaPluginExtension> {
        sourceCompatibility = JavaVersion.VERSION_25
        targetCompatibility = JavaVersion.VERSION_25
    }

    dependencies {
        compileOnly("net.frozenblock:candlelight:+")

        // Lombok
        compileOnly("org.projectlombok:lombok:$lombok_version")?.let { annotationProcessor(it) }
    }

    repositories {
        maven("https://maven.frozenblock.net/release") {
            name = "FrozenBlock"
        }
        maven("https://maven.frozenblock.net/snapshot") {
            name = "FrozenBlock Snapshot"
        }

        exclusiveContent {
            forRepository {
                maven("https://repo.spongepowered.org/repository/maven-public") {
                    name = "Sponge"
                }
            }
            filter { includeGroupAndSubgroups("org.spongepowered") }
        }
        maven("https://registry.somethingcatchy.net/repository/maven-releases/") { // Candlelight & Triangle
            name = "SomethingCatchy (MehVahdJukaar)"
        }
        maven("https://maven.frozenblock.net/caffeinemc") {
            name = "CaffeineMC"
            content {
                includeGroup("net.caffeinemc")
            }
        }
        mavenCentral()
    }

    tasks {
        withType(JavaCompile::class) {
            options.encoding = "UTF-8"
            options.release.set(25)
            options.isFork = true
            options.isIncremental = true
            options.compilerArgs.addAll(listOf("-Xmaxerrs", "4000"))
        }
    }
}

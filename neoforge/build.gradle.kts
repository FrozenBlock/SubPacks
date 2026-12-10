plugins {
    id("net.frozenblock.triangle.neoforge")
    id("org.quiltmc.gradle.licenser")
    checkstyle
}

checkstyle {
    configFile = rootProject.file("checkstyle.xml")
    toolVersion = "10.20.2"
}

val mod_id: String by project
val mod_version: String by project
val subproject_prefix: String by project
val minecraft_version: String by project
val maven_group: String by project
val archives_base_name: String by project
val neoforge_version: String by project

val sodium_version: String by project
val run_sodium: String by project
val shouldRunSodium = run_sodium == "true"

val neoforgeSnapshotMaven = findProperty("neoforge_snapshot_maven") as String?

mod {
    val minecraftNext = minecraft_version.split('.').let { "${it[0]}.${it[1].toInt() + 1}" }
    additional.add("neoforge_version_range", "[$neoforge_version,)")
    additional.add("minecraft_version_range", "[$minecraft_version,$minecraftNext-alpha)")
    additional.add("sodium_version_range", "[0.9.1,0.10-alpha)")
}

base {
    archivesName.set(archives_base_name)
}

group = maven_group

tasks.jar {
    archiveClassifier.set("neoforge")
}

repositories {
    maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
    if (!neoforgeSnapshotMaven.isNullOrBlank()) {
        maven(neoforgeSnapshotMaven) { name = "NeoForge Snapshots" }
    }
}

neoforge {
    dependOn(project(":$subproject_prefix-common"))
}

dependencies {
    if (shouldRunSodium) {
        implementation("net.caffeinemc:sodium-neoforge-mod:$sodium_version")
        implementation("net.caffeinemc:sodium-neoforge:$sodium_version")
    } else {
        compileOnly("net.caffeinemc:sodium-neoforge-mod:$sodium_version")
        compileOnly("net.caffeinemc:sodium-neoforge:$sodium_version")
    }
}

val githubActions: Boolean = System.getenv("GITHUB_ACTIONS") == "true"
val licenseChecks: Boolean = githubActions

tasks {
    license {
        if (licenseChecks) {
            rule(rootProject.file("codeformat/HEADER"))

            include("**/*.java")
        }
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

val sourcesJar: Jar by tasks
val javadocJar: Jar by tasks

artifacts {
    archives(sourcesJar)
    archives(javadocJar)
}

val changelogText = run {
    val split = rootProject.file("CHANGELOG.md").readText().split("-----------------")
    check(split.size == 2) { "Malformed changelog" }
    split[1].trim()
}

upload {
    maven {
        name.set("$mod_id-neoforge")
    }

    forEach {
        changelog = changelogText
    }
}

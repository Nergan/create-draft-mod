import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm") version "2.1.20"
    id("net.neoforged.moddev") version "2.0.146"
    `maven-publish`
    idea
}

fun prop(name: String): String = project.property(name) as String

val modId = prop("mod_id")
val modVersion = prop("mod_version")
val modGroupId = prop("mod_group_id")
val modName = prop("mod_name")
val modLicense = prop("mod_license")
val modAuthors = prop("mod_authors")
val modDescription = prop("mod_description")
val minecraftVersion = prop("minecraft_version")
val minecraftVersionRange = prop("minecraft_version_range")
val neoVersion = prop("neo_version")
val loaderVersionRange = prop("loader_version_range")
val parchmentMinecraftVersion = prop("parchment_minecraft_version")
val parchmentMappingsVersion = prop("parchment_mappings_version")
val kffVersion = prop("kff_version")
val kffVersionRange = prop("kff_version_range")
val sableVersion = prop("sable_version")
val sableVersionRange = prop("sable_version_range")
val sableCompanionVersion = prop("sable_companion_version")
val veilVersion = prop("veil_version")
val towedVersionRange = prop("towed_version_range")

version = modVersion
group = modGroupId

base {
    archivesName.set("$modId-neoforge-$minecraftVersion")
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(21))

kotlin {
    jvmToolchain(21)
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

repositories {
    maven {
        name = "Kotlin for Forge"
        url = uri("https://thedarkcolour.github.io/KotlinForForge/")
    }
    maven {
        name = "RyanHCode"
        url = uri("https://maven.ryanhcode.dev/releases")
    }
    maven {
        name = "BlameJared"
        url = uri("https://maven.blamejared.com")
    }
    maven {
        name = "Create"
        url = uri("https://maven.createmod.net")
    }
    maven {
        name = "Devos snapshots"
        url = uri("https://mvn.devos.one/snapshots")
    }
    mavenCentral()
}

neoForge {
    enable {
        version = neoVersion
        // Декомпиляция Minecraft на этой машине не помещается. Для запуска хватает уже переименованного jar.
        setDisableRecompilation(true)
    }

    parchment {
        mappingsVersion = parchmentMappingsVersion
        minecraftVersion = parchmentMinecraftVersion
    }

    runs {
        create("client") {
            client()
            jvmArguments.addAll(listOf("-Xms256m", "-Xmx2048m", "-XX:+UseSerialGC"))
            systemProperty("neoforge.enabledGameTestNamespaces", modId)
        }
        create("server") {
            server()
            programArgument("--nogui")
            systemProperty("neoforge.enabledGameTestNamespaces", modId)
        }
        configureEach {
            systemProperty("forge.logging.markers", "REGISTRIES")
            logLevel.set(org.slf4j.event.Level.DEBUG)
        }
    }

    mods {
        create(modId) {
            sourceSet(sourceSets.main.get())
        }
    }
}

// Игровой запуск. Эти jar не входят в опубликованный мод.
val localRuntime by configurations.creating
configurations.named("runtimeClasspath") {
    extendsFrom(localRuntime)
}

dependencies {
    implementation("thedarkcolour:kotlinforforge-neoforge:$kffVersion")

    // Замыкание Sable без необязательных модов Create: не JEI, не FTB, не Aeronautics.
    localRuntime("dev.ryanhcode.sable:sable-neoforge-1.21.1:$sableVersion") {
        isTransitive = false
    }
    localRuntime("dev.ryanhcode.sable-companion:sable-companion-common-1.21.1:$sableCompanionVersion") {
        isTransitive = false
    }
    localRuntime("foundry.veil:veil-neoforge-1.21.1:$veilVersion")
    localRuntime("com.simibubi.create:create-1.21.1:6.0.10-280") {
        isTransitive = false
    }
    localRuntime("net.createmod.ponder:ponder-neoforge:1.0.82+mc1.21.1") {
        isTransitive = false
    }
    localRuntime("dev.engine-room.flywheel:flywheel-neoforge-1.21.1:1.0.6") {
        isTransitive = false
    }
    localRuntime("com.tterrag.registrate:Registrate:MC1.21-1.3.0+67") {
        isTransitive = false
    }
    localRuntime("dev.ryanhcode.sable:sable-sable_rapier-1.21.1:$sableVersion") {
        isTransitive = false
    }

    // Уже переназначенный jar Sable. Не transitive: Create и Rapier в рантайме
    // приносит сам Sable, в этот мод их не затеняем.
    compileOnly("dev.ryanhcode.sable:sable-neoforge-1.21.1:$sableVersion") {
        isTransitive = false
    }
    compileOnly("dev.ryanhcode.sable-companion:sable-companion-common-1.21.1:$sableCompanionVersion") {
        isTransitive = false
    }
    // ServerSubLevel.playerSink() ссылается на тип Veil. В jar мода Veil не кладём.
    compileOnly("foundry.veil:veil-neoforge-1.21.1:$veilVersion") {
        isTransitive = false
    }

    testImplementation(platform("org.junit:junit-bom:5.10.2"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

val generateModMetadata by tasks.registering(ProcessResources::class) {
    val replaceProperties = mapOf(
        "minecraft_version" to minecraftVersion,
        "minecraft_version_range" to minecraftVersionRange,
        "neo_version" to neoVersion,
        "loader_version_range" to loaderVersionRange,
        "mod_id" to modId,
        "mod_name" to modName,
        "mod_license" to modLicense,
        "mod_version" to modVersion,
        "mod_authors" to modAuthors,
        "mod_description" to modDescription,
        "kff_version_range" to kffVersionRange,
        "sable_version_range" to sableVersionRange,
        "towed_version_range" to towedVersionRange,
    )
    inputs.properties(replaceProperties)
    from("src/main/templates")
    into("build/generated/sources/modMetadata")
    filteringCharset = "UTF-8"
    filter { line ->
        var result = line
        for ((key, value) in replaceProperties) {
            result = result.replace("\${$key}", value)
        }
        result
    }
}

sourceSets.main.get().resources.srcDir(generateModMetadata)
neoForge.ideSyncTask(generateModMetadata)

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

tasks.jar {
    manifest {
        attributes(
            "Specification-Title" to modId,
            "Specification-Vendor" to modAuthors,
            "Specification-Version" to "1",
            "Implementation-Title" to modName,
            "Implementation-Version" to modVersion,
            "Implementation-Vendor" to modAuthors,
        )
    }
}

publishing {
    publications {
        register<MavenPublication>("mavenJava") {
            from(components["java"])
        }
    }
    repositories {
        maven {
            url = uri("file://${project.projectDir}/repo")
        }
    }
}

idea {
    module {
        isDownloadSources = true
        isDownloadJavadoc = true
    }
}

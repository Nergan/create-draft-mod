pluginManagement {
    repositories {
        maven {
            name = "NeoForged"
            url = uri("https://maven.neoforged.net/releases")
        }
        maven {
            name = "Kotlin for Forge"
            url = uri("https://thedarkcolour.github.io/KotlinForForge/")
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.9.0"
}

dependencyResolutionManagement {
    repositories {
        maven {
            name = "NeoForged"
            url = uri("https://maven.neoforged.net/releases")
        }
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
}

rootProject.name = "createdraft"

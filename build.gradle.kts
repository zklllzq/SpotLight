buildscript {
    dependencies {
        // AGP 9 built-in Kotlin 运行时依赖 KGP ≥2.2.10；显式钉 2.4.21，避免落到地板版本。
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.5.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
}

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Logika bersama Notulen AI. Hanya Kotlin murni + pustaka multiplatform,
// supaya nanti bisa dipakai juga oleh app iOS (tambahkan target iosArm64 dll. di Mac).
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    // Target JVM hanya untuk menjalankan tes di komputer. Karena ada dua target,
    // commonMain dikompilasi terpisah dan tidak bisa memakai java.* / android.*.
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            api("io.ktor:ktor-client-core:3.0.1")
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            api("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
            api("com.squareup.okio:okio:3.9.1")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("io.ktor:ktor-client-mock:3.0.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
        }
        jvmTest.dependencies {
            implementation("com.squareup.okio:okio-fakefilesystem:3.9.1")
        }
    }
}

android {
    namespace = "com.geochem.notulenai.core"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

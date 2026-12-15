plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.centralv6"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.centralv6"
        // Android 6.0: o mínimo das bibliotecas AndroidX (activity 1.12). Funções que só existem em
        // versões mais novas têm alternativa ou avisam por voz (ver docs/ANALISE.md, seção 5c).
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    // Chave fixa de assinatura, vinda de variáveis de ambiente (segredo do CI; o arquivo da
    // chave nunca vai para o repositório). Sem ela, cada máquina assina com a sua chave de
    // debug e o Android recusa instalar por cima ("app não instalado"). Sem as variáveis,
    // nada muda: fica a chave de debug padrão.
    // Segredo faltando chega como texto vazio: sem os três, usa a chave de debug em vez de quebrar.
    fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
    val keystore = env("CENTRAL_V6_KEYSTORE")?.let(::file)
    val storePass = env("CENTRAL_V6_KEYSTORE_PASSWORD")
    val alias = env("CENTRAL_V6_KEY_ALIAS")
    signingConfigs {
        if (keystore != null && keystore.exists() && storePass != null && alias != null) {
            create("fixa") {
                storeFile = keystore
                storePassword = storePass
                keyAlias = alias
                keyPassword = env("CENTRAL_V6_KEY_PASSWORD") ?: storePass
            }
        } else if (keystore != null) {
            logger.warn("CENTRAL_V6_KEYSTORE definido sem senha ou alias: APK assinado com a chave de debug")
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("fixa")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // O lint roda no CI; erro real de API trava o build.
        abortOnError = true
        warningsAsErrors = false
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")
}

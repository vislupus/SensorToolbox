import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// ---- Release signing: fully automatic, everything stays inside the project folder -------------
// signing/release.jks              the release key (created on the first release build)
// signing/keystore.properties      its randomly generated password
// signing/release-cert-sha256.txt  the certificate fingerprint build-release.bat verifies against
// The folder is git-ignored. BACK IT UP: without it the app can never be updated again.
// A key is only ever created when none exists and none was recorded before; a missing key with a
// recorded fingerprint stops the build instead of silently producing an incompatible release.
// There is no fallback to the debug key.
val signingDir = rootProject.file("signing")
val releaseKeystore = File(signingDir, "release.jks")
val signingProps = File(signingDir, "keystore.properties")
val certDigestFile = File(signingDir, "release-cert-sha256.txt")
val releaseAlias = "toolbox"
val releaseRequested = gradle.startParameter.taskNames.any { name ->
    listOf("assembleRelease", "bundleRelease", "packageRelease").any { name.contains(it, ignoreCase = true) }
}

// SIGNING-LOGIC-BEGIN
fun readSigningPassword(): String? {
    if (!signingProps.isFile) return null
    val props = Properties()
    signingProps.inputStream().use { props.load(it) }
    return props.getProperty("password")?.trim()?.takeIf { it.isNotEmpty() }
}

fun newSigningPassword(): String {
    val bytes = ByteArray(24)
    SecureRandom().nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
}

fun createReleaseKey(password: String) {
    val windows = System.getProperty("os.name").lowercase().contains("win")
    val keytool = File(System.getProperty("java.home"), if (windows) "bin/keytool.exe" else "bin/keytool")
    val builder = ProcessBuilder(
        keytool.absolutePath, "-genkeypair",
        "-keystore", releaseKeystore.absolutePath, "-storetype", "PKCS12",
        "-alias", releaseAlias, "-keyalg", "RSA", "-keysize", "4096", "-validity", "36500",
        "-dname", "CN=VisLupus Toolbox",
        // The password travels in the child's environment, not on its command line.
        "-storepass:env", "TOOLBOX_KEY_PASSWORD", "-keypass:env", "TOOLBOX_KEY_PASSWORD"
    )
    builder.environment()["TOOLBOX_KEY_PASSWORD"] = password
    builder.redirectErrorStream(true)
    val process = builder.start()
    val output = process.inputStream.bufferedReader().readText()
    val exit = process.waitFor()
    if (exit != 0 || !releaseKeystore.isFile) {
        throw GradleException("Could not create the release key with ${keytool.path} (exit $exit):\n$output")
    }
}

fun releaseCertSha256(password: String): String {
    val store = KeyStore.getInstance(KeyStore.getDefaultType())
    releaseKeystore.inputStream().use { store.load(it, password.toCharArray()) }
    val certificate = store.getCertificate(releaseAlias)
        ?: throw GradleException("${releaseKeystore.path} has no key with alias '$releaseAlias'.")
    return MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString("") { "%02x".format(it) }
}

/** Returns the keystore password when a usable release key exists (creating it if allowed), else null. */
fun prepareReleaseSigning(): String? {
    if (!releaseKeystore.isFile) {
        if (!releaseRequested) return null
        if (certDigestFile.isFile) {
            throw GradleException(
                "The release key ${releaseKeystore.path} is missing, but a release was already signed with it.\n" +
                    "Restore the 'signing' folder from your backup. A new key would produce an app that\n" +
                    "cannot update the installed one, so none is created automatically."
            )
        }
        signingDir.mkdirs()
        val password = readSigningPassword() ?: newSigningPassword().also {
            signingProps.writeText(
                "# Password of signing/release.jks (alias $releaseAlias). Generated automatically.\n" +
                    "# Keep this folder private and back it up.\npassword=$it\n"
            )
        }
        createReleaseKey(password)
        certDigestFile.writeText(releaseCertSha256(password))
        logger.lifecycle("")
        logger.lifecycle("================================================================")
        logger.lifecycle(" A new release key was created in: ${signingDir.path}")
        logger.lifecycle(" BACK UP THAT FOLDER. Without it the app can never be updated.")
        logger.lifecycle("================================================================")
        logger.lifecycle("")
        return password
    }
    val password = readSigningPassword()
    if (password == null) {
        if (!releaseRequested) return null
        throw GradleException(
            "${signingProps.path} is missing or has no 'password=' line, so ${releaseKeystore.name} cannot be opened.\n" +
                "Restore the whole 'signing' folder from your backup."
        )
    }
    if (releaseRequested && !certDigestFile.isFile) {
        certDigestFile.writeText(releaseCertSha256(password))
        logger.lifecycle("Recorded the release certificate fingerprint in ${certDigestFile.path}")
    }
    return password
}
// SIGNING-LOGIC-END

val releasePassword: String? = prepareReleaseSigning()

android {
    namespace = "com.vislupus.toolbox"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vislupus.toolbox"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "1.3.1"
    }

    signingConfigs {
        if (releasePassword != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releasePassword
                keyAlias = releaseAlias
                keyPassword = releasePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (releasePassword != null) signingConfigs.getByName("release") else null
        }
        debug {
            // Lets a debug build live next to the signed release on the same phone.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = false
        resValues = false
        aidl = false
        shaders = false
    }

    // The app has no runtime dependencies besides the Kotlin stdlib, so this metadata is dead weight.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/*.kotlin_module",
                "META-INF/*.version",
                "kotlin/**",
                "DebugProbesKt.bin"
            )
        }
    }

    lint {
        checkReleaseBuilds = true
        abortOnError = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // No AndroidX, no Compose, no coroutines: the UI is drawn with framework Views (ultra-light profile).
    testImplementation("junit:junit:4.13.2")
}

import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    // Crashlytics (v3.2): crash reporting on every build Muse ships
    // (Nabeel's standing order, 2026-11-24). Auto-initializes via
    // FirebaseInitProvider — no code changes needed.
    id("com.google.firebase.crashlytics")
}

// Firebase: the google-services plugin is applied only when a real
// google-services.json for THIS app is present in app/. Ukraine
// IS registered (app 1:589528106336:android:ffbe549a04c9491fb48a05,
// project sleep-fan-v2) and the file is committed, so CI bundles the
// config — before 2026-11-29 the file was gitignored and CI shipped
// a dark build (Crashlytics SDK in dex, no config in bundle).
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Release signing: Poland's OWN per-app upload key (Play App
// Signing model like Saudi/UAE/Turkey — the upload key
// can be reset via Google if ever lost; it is NOT the fleet master
// key). It lives OUTSIDE the repo with its signing.properties beside
// it; nothing secret is ever committed. Resolution order:
// $KEYSTORE_DIR, then ~/apps/keystore-russia (the Mac build home).
// CI injects the same keystore + properties from repo secrets into
// $KEYSTORE_DIR, so the signed bundle builds on the farm too.
// When the properties file is absent (fresh clone, CI), release
// builds stay UNSIGNED rather than failing — the signed production
// build is produced where the keystore lives.
val keystoreDir = System.getenv("KEYSTORE_DIR")?.let { File(it) }
    ?: File(System.getProperty("user.home"), "apps/keystore-russia")
val signingPropsFile = File(keystoreDir, "signing.properties")
val signingProps = Properties()
val hasSigning = signingPropsFile.exists()
if (hasSigning) {
    signingPropsFile.inputStream().use { signingProps.load(it) }
}

android {
    namespace = "com.rs.russiaradio"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        // NEW listing: Ukraine Radio ships fresh as
        // com.rs.russiaradio, signed with its own upload key (above).
        applicationId = "com.rs.russiaradio"
        minSdk = 26
        targetSdk = 36
        // Versioning starts at 1 / 1.0.
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            if (hasSigning) {
                val sf = signingProps.getProperty("storeFile")
                storeFile = if (File(sf).isAbsolute) File(sf) else File(keystoreDir, sf)
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // Signed with the Ukraine upload key when it is present on
            // this machine (see above); unsigned otherwise.
            if (hasSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            // Native debug symbols (v3.2): produce
            // native-debug-symbols.zip with every release build so
            // Play's "no debug symbols" warning clears and native
            // crashes arrive symbolized.
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            // Minification intentionally off for this milestone build;
            // enable + test before a production submission.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // Pre-existing false positive: MainActivity (a ComponentActivity,
        // no fragments anywhere in the app) uses registerForActivityResult
        // for the POST_NOTIFICATIONS ask; the check demands a Fragment
        // library the app deliberately doesn't carry. Everything else in
        // lint-vital stays fully on — this one rule only.
        disable += "InvalidFragmentVersionForActivityResult"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/*.version"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Audio engine: Media3 ExoPlayer (incl. HLS for the .m3u8 stations) +
    // media session service — foreground playback, notification controls,
    // audio focus. The reconnect/backoff brain lives in RadioService.
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("androidx.media3:media3-common:1.11.1")

    // AdMob: Google Mobile Ads SDK + UMP consent. All five formats are
    // gated by ads/AdsGate (premium / rewarded ad-free window = no loads).
    // 25.3.0 -> 25.5.0 (2026-11-26): the current mediation adapters are
    // built/tested against 25.5.0 (no adapter generation targets 25.3.0),
    // and Google's tested pairing is latest adapters + latest GMA SDK.
    implementation("com.google.android.gms:play-services-ads:25.5.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")

    // AdMob MEDIATION (2026-11-26, Nabeel's order): bidding adapters for
    // six partner networks, integrated AHEAD of the network account
    // signups. Bidding adapters are configured entirely from the AdMob
    // console (server-side mediation groups): until a network is signed
    // up and mapped there it simply never bids, and the app behaves
    // exactly as AdMob-only — no code path changes. IDs/placeholders
    // live in AppConfig (MEDIATION_*); full record + signup checklist
    // in MEDIATION.md.
    implementation("com.google.ads.mediation:applovin:13.7.0.0")
    implementation("com.google.ads.mediation:unity:4.21.0.0")
    // Google's Unity adapter ships WITHOUT the Unity Ads SDK (stated in
    // its POM) — the SDK is an explicit publisher-side dependency.
    implementation("com.unity3d.ads:unity-ads:4.21.0")
    implementation("com.google.ads.mediation:vungle:7.8.0.0") // Liftoff Monetize
    implementation("com.google.ads.mediation:facebook:6.22.1.0") // Meta Audience Network
    implementation("com.google.ads.mediation:pangle:8.4.0.5.0")
    implementation("com.google.ads.mediation:mintegral:17.2.21.0")
    // Process lifecycle for the App Open ad's foreground/background rules.
    implementation("androidx.lifecycle:lifecycle-process:2.9.4")

    // Billing: RevenueCat (same SDK version + pattern as Sleep Fan).
    // The FM RevenueCat app key drops into AppConfig at listing assembly;
    // until then PremiumManager runs in its NOT_CONFIGURED fallback mode
    // and the paywall renders config prices — nothing ever dead-ends.
    implementation("com.revenuecat.purchases:purchases:11.4.3")

    // Firebase: Analytics (the GA4 pipeline) + Cloud Messaging (push).
    // Active only when google-services.json is present; see RussiaRadioApp.
    val firebaseBom = platform("com.google.firebase:firebase-bom:35.2.0")
    implementation(firebaseBom)
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-messaging")
    // Cloud Firestore: the "Your Voice" feedback inbox (write-only from
    // the app — submissions land in the `feedback` collection; the app
    // never reads it back). Guarded like everything Firebase here: no
    // google-services config = the form queues locally, never crashes.
    implementation("com.google.firebase:firebase-firestore")
    // Remote Config: the retention series' master switch + copy
    // (notify/RetentionRemoteSwitch — Sleep Fan's proven pattern).
    implementation("com.google.firebase:firebase-config")
    // Crashlytics (v3.2): the crash-reporting SDK itself (BoM-managed).
    implementation("com.google.firebase:firebase-crashlytics")
    // Play In-App Review (v3.2): the review funnel's YES path
    // (ui/ReviewPrompt.kt — fleet spec #17, same as Sleep Fan v6.3).
    implementation("com.google.android.play:review:2.0.2")

    // Station logos.
    implementation("io.coil-kt:coil-compose:2.7.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
}

// Make local.properties for CLI builds (sdk.dir) without committing it.
val localProps = rootProject.file("local.properties")
if (!localProps.exists()) {
    val sdkDir = System.getenv("ANDROID_HOME")
        ?: "${System.getProperty("user.home")}/workspace/android-toolchain/android-sdk"
    val p = Properties()
    p.setProperty("sdk.dir", sdkDir)
    localProps.outputStream().use { p.store(it, "generated") }
}

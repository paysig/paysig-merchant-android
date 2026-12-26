plugins { id("com.android.library"); id("org.jetbrains.kotlin.android"); id("maven-publish") }
group = "io.paysig"
version = "0.1.0-beta.1"
android {
 namespace = "io.paysig.merchant"
 compileSdk = 36
 defaultConfig { minSdk = 23; consumerProguardFiles("consumer-rules.pro") }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
 publishing { singleVariant("release") { withSourcesJar() } }
 lint { abortOnError = true }
}
dependencies {
 implementation("androidx.browser:browser:1.10.0")
 testImplementation("junit:junit:4.13.2")
 testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
}
afterEvaluate { publishing { publications { create<MavenPublication>("release") { from(components["release"]); artifactId = "merchant-android"; pom { name.set("PaySig Merchant Android"); description.set("Backend-mediated hosted checkout SDK; no PaySig API secrets in the app"); url.set("https://docs.paysig.io/sdks"); developers { developer { id.set("paysig"); name.set("PaySig Technologies Ltd"); email.set("support@paysig.io") } }; scm { url.set("https://github.com/paysig/paysig-merchant-android"); connection.set("scm:git:https://github.com/paysig/paysig-merchant-android.git"); developerConnection.set("scm:git:https://github.com/paysig/paysig-merchant-android.git") }; licenses { license { name.set("MIT"); url.set("https://opensource.org/licenses/MIT") } } } } }; repositories { maven { name = "releaseBundle"; url = uri(rootProject.layout.buildDirectory.dir("maven-repository")) } } } }

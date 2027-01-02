package eu.clearbudget.app.info

import eu.clearbudget.app.R

/** What the shared info page (InfoScreen.kt) shows about this app. */
val ThisApp = InfoApp(
    name = "clearbudget",
    icon = R.mipmap.ic_launcher_foreground,
    websiteLanguages = setOf(
        "en", "ar", "de", "es", "fr", "hi", "id", "it", "nl", "pl", "pt-br", "ru", "sl", "tr", "uk", "zh-hans", "zh-hant",
    ),
    // From `gradlew :app:dependencies --configuration releaseRuntimeClasspath`.
    libraries = listOf(
        InfoLibrary("Jetpack Compose, Material 3, Material Icons", Apache2),
        InfoLibrary(
            "AndroidX Activity, Annotation, Arch Core, Autofill, Collection, Concurrent, Core, CustomView, " +
                "DataStore, Emoji2, Fragment, Graphics, Interpolator, Lifecycle, Loader, Navigation, NavigationEvent, " +
                "ProfileInstaller, Room, SavedState, SQLite, Startup, Tracing, VersionedParcelable, ViewPager, Window",
            Apache2,
        ),
        InfoLibrary("Kotlin Standard Library", Apache2),
        InfoLibrary("kotlinx.coroutines, kotlinx.serialization, AtomicFU", Apache2),
        InfoLibrary("Tink", Apache2),
        InfoLibrary("Gson", Apache2),
        InfoLibrary("Okio", Apache2),
        InfoLibrary("Error Prone Annotations, JSR 305, JSpecify, JetBrains Annotations", Apache2),
        InfoLibrary("Guava ListenableFuture", Apache2),
        InfoLibrary("Protocol Buffers (AndroidX DataStore, Tink)", Protobuf),
        InfoLibrary("Google Play services", InfoLicense("Android Software Development Kit License", null)),
    ),
)

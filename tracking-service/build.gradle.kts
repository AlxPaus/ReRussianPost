plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

application { mainClass.set("ru.posttrack.history.TrackingServerKt") }

dependencies {
    implementation(project(":contracts"))
    implementation(project(":modules:shipment"))
    implementation(project(":modules:tracking"))
    implementation(project(":infrastructure:postgres"))
    implementation(project(":shared"))
    implementation(libs.kafka)
    implementation(libs.grpc.netty)
    implementation(libs.coroutines)
    implementation(libs.serialization.json)
    implementation(libs.logback.classic)
}

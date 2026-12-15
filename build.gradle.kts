plugins {
    java
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

group = "ro.ubb"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

javafx {
    version = "21"
    modules = listOf("javafx.controls", "javafx.fxml")
}

dependencies {
    implementation("org.postgresql:postgresql:42.7.7")

    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    testImplementation("org.mockito:mockito-core:5.14.2")
    testImplementation("org.mockito:mockito-junit-jupiter:5.14.2")
}

tasks.compileTestJava {
    options.compilerArgs.addAll(listOf(
        "--add-reads", "ToySocialNetwork=ALL-UNNAMED"
    ))
}

tasks.test {
    useJUnitPlatform()
    jvmArgs(
        "--add-reads", "ToySocialNetwork=ALL-UNNAMED",
        "--add-opens", "ToySocialNetwork/service=ALL-UNNAMED",
        "--add-opens", "ToySocialNetwork/domain=ALL-UNNAMED",
        "--add-opens", "ToySocialNetwork/repository=ALL-UNNAMED"
    )
}
application {
    mainModule.set("ToySocialNetwork")
    mainClass.set("ui.StartApplication")
}
val apacheCommonsCsvVersion = "1.10.0"
val jacksonVersion = "2.17.1"

dependencies {
    implementation(project(":vovk-data-core"))

    // CSV
    implementation("org.apache.commons:commons-csv:$apacheCommonsCsvVersion")

    // Jackson (core)
    implementation("com.fasterxml.jackson.core:jackson-core:$jacksonVersion")
    implementation("com.fasterxml.jackson.core:jackson-databind:$jacksonVersion")
    implementation("com.fasterxml.jackson.core:jackson-annotations:$jacksonVersion")
    implementation("com.fasterxml.jackson.dataformat:jackson-dataformat-xml:$jacksonVersion")
}

// Specific publishing settings for this artifact
publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "vovk-data-files"
        }
    }
    repositories {
        mavenLocal()
    }
}
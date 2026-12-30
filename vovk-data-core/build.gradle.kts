dependencies {
    // Subclasses that stand in for lazily loaded entities
    implementation("net.bytebuddy:byte-buddy:1.15.11")
}

// Specific publishing settings for this artifact
publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = "vovk-data-core"
        }
    }
    repositories {
        mavenLocal()
    }
}

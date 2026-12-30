plugins {
	java
	checkstyle
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
	id("com.diffplug.spotless") version "8.12.0"
}

group = "de.thm.sse-notes"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

val mockitoAgent by configurations.creating {
	isTransitive = false
}

dependencies {
	mockitoAgent("org.mockito:mockito-core")
	implementation("org.springframework.boot:spring-boot-starter-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.springframework.boot:spring-boot-starter-mail")
	runtimeOnly("org.flywaydb:flyway-mysql")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	runtimeOnly("org.bouncycastle:bcprov-jdk18on:1.87")
	runtimeOnly("org.mariadb.jdbc:mariadb-java-client")
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.testcontainers:testcontainers")
	testImplementation("org.springframework.boot:spring-boot-starter-security-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

spotless {
	java {
		target("src/**/*.java")
		googleJavaFormat("2.0.0")
        }
	format("checkstyleXml") {
		target("config/checkstyle/**/*.xml")
		endWithNewline()
	}
}

checkstyle {
	toolVersion = "14.5.0"
	configDirectory = layout.projectDirectory.dir("config/checkstyle")
}

tasks.withType<Checkstyle>().configureEach {
	maxErrors = 0
	maxWarnings = 0
}

tasks.withType<Test> {
	useJUnitPlatform()
	jvmArgumentProviders.add(
		org.gradle.process.CommandLineArgumentProvider {
			listOf("-javaagent:${mockitoAgent.singleFile.absolutePath}")
		}
	)
	testLogging {
		events("failed", "standardOut", "standardError")
	}
}

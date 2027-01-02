plugins {
    java
    id("org.springframework.boot") version "4.2.1"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.ready"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-session-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("com.github.loki4j:loki-logback-appender:2.1.1")
    implementation("org.flywaydb:flyway-mysql")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.1")
    runtimeOnly("com.mysql:mysql-connector-j")
    runtimeOnly("org.bouncycastle:bcprov-jdk18on:1.87")   // Spring Security의 Argon2가 쓴다 (D-097)
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-mysql")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.3.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

// 개발 PC에서만 쓴다. 인증번호를 콘솔에 보인다. 서버의 이미지는 프로필을 적지 않으면 보이지 않는다
tasks.bootRun {
    environment("SPRING_PROFILES_ACTIVE", System.getenv("SPRING_PROFILES_ACTIVE") ?: "local")
}

tasks.withType<Test> {
    useJUnitPlatform()
    environment("LOKI_URL", "")   // 개발 PC의 .env에 있어도 테스트의 로그는 보내지 않는다
    inputs.dir("db/seed")   // SeedDbTest가 읽는다. SQL만 고쳐도 테스트를 다시 돌린다
}

// 배포 이미지에는 실행용 jar 하나만 넣는다
tasks.jar {
    enabled = false
}

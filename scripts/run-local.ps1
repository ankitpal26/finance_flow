$ErrorActionPreference = "Stop"

if (-not $env:SPRING_PROFILES_ACTIVE) {
    $env:SPRING_PROFILES_ACTIVE = "local"
}

.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=$env:SPRING_PROFILES_ACTIVE"

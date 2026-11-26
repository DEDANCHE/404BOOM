# P0-A
Run `bash validation/p0/run.sh` with Kotlin and JDK. Tests exercise production admission, workers and rate math; the 808 stub is only a compile dependency, not a DSP integration test. Serial fallback avoids lock inversion at the cost of possible parallelism for nested operations. No CPU or heap benchmark yet. Gradle wrapper JAR and Android SDK unavailable in this environment.

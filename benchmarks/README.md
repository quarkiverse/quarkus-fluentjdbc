# Benchmarks

JMH-benchmark die de build-time gegenereerde DTO-reader vergelijkt met reflectie (`DtoParamsBenchmark`).

```bash
mvn -pl benchmarks -am install -DskipTests
cd benchmarks
mvn dependency:build-classpath -Dmdep.outputFile=target/cp.txt
java -cp "target/classes:$(cat target/cp.txt)" org.openjdk.jmh.Main -prof gc
```

Deze module wordt niet gepubliceerd (`maven.deploy.skip`).

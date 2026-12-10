FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

COPY pom.xml ./
COPY src ./src

# Maven Central puede devolver 429 cuando hay varios builds en paralelo.
# Se reintenta con espera progresiva.
RUN set -eux; \
    for attempt in 1 2 3 4 5; do \
      mvn -B -DskipTests \
        -Dmaven.wagon.http.retryHandler.count=5 \
        -Dmaven.wagon.http.retryHandler.requestSentEnabled=true \
        -Dmaven.wagon.httpconnectionManager.ttlSeconds=120 \
        package && exit 0; \
      echo "Maven falló en el intento ${attempt}. Reintentando..."; \
      sleep $((attempt * 15)); \
    done; \
    exit 1

FROM eclipse-temurin:21-jre
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --no-create-home app

COPY --from=build /app/target/order-0.0.1-SNAPSHOT.jar /app/order.jar

USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/order.jar"]

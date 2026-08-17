FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src/ src/
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 gateway
COPY --from=build /build/target/llm-gateway.jar app.jar
USER gateway
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

FROM eclipse-temurin:21-jdk AS build

WORKDIR /src

COPY src/main/java/com/example/paylink/mockbiller/MockBillerServer.java ./MockBillerServer.java

RUN javac --add-modules jdk.httpserver -d /out MockBillerServer.java

FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /out /app

ENV PORT=8091

EXPOSE 8091

CMD ["java", "--add-modules", "jdk.httpserver", "-cp", "/app", "com.example.paylink.mockbiller.MockBillerServer"]

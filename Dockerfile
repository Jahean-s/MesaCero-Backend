FROM maven:3.9-eclipse-temurin-21 AS build

WORKDIR /app

COPY backend/pom.xml ./pom.xml
COPY backend/src ./src

RUN mvn -B clean package -DskipTests

FROM tomcat:10.1-jdk21-temurin

RUN apt-get update && \
    apt-get install -y --no-install-recommends postgresql-client && \
    rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=build /app/target/mesacero-api.war /usr/local/tomcat/webapps/mesacero-api.war

COPY database/ /app/database/
COPY start.sh /app/start.sh

RUN sed -i 's/\r$//' /app/start.sh && \
    chmod +x /app/start.sh

EXPOSE 8080

CMD ["/bin/bash", "/app/start.sh"]
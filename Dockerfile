# Stage 1: build the React frontend into src/main/resources/static
FROM node:22-slim AS web
WORKDIR /app/frontend
COPY frontend/package.json ./
RUN npm install --no-audit --no-fund
COPY frontend/ ./
RUN mkdir -p ../src/main/resources && node build.mjs

# Stage 2: compile the Java backend (plain javac, no external dependencies)
FROM eclipse-temurin:21-jdk AS api
WORKDIR /app
COPY scripts/ scripts/
COPY src/ src/
COPY --from=web /app/src/main/resources/static src/main/resources/static
RUN chmod +x scripts/build.sh && scripts/build.sh

# Stage 3: small runtime image
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=api /app/build/careerpath.jar app.jar
RUN mkdir -p /data && chown 1000:1000 /data
ENV PORT=8080 DATA_DIR=/data
VOLUME /data
EXPOSE 8080
USER 1000
ENTRYPOINT ["java", "-jar", "app.jar"]

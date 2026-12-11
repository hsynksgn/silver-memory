# =====================================================================
# Backend Docker imajı (multi-stage build)
#
# 1. aşama (build): Maven + JDK içeren büyük imajda kod derlenir, .jar üretilir.
# 2. aşama (runtime): Yalnızca JRE içeren küçük imaja sadece .jar kopyalanır.
# Böylece son imaj küçük olur ve içinde derleme araçları bulunmaz.
# =====================================================================

# ---------- 1. aşama: derleme ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Önce sadece pom.xml kopyalanır ve bağımlılıklar indirilir.
# Kod değişip pom.xml değişmediğinde Docker bu katmanı önbellekten kullanır (daha hızlı build).
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Kaynak kod kopyalanır ve testler atlanarak paketlenir
# (testler CI'da ve geliştirici bilgisayarında ayrıca çalıştırılır).
COPY src ./src
RUN mvn -B -q package -DskipTests

# ---------- 2. aşama: çalıştırma ----------
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app

# Uygulama root yerine yetkisiz bir kullanıcıyla çalışır (güvenlik için).
RUN addgroup -S app && adduser -S app -G app \
    && mkdir -p /data/cv-storage && chown -R app:app /data
USER app

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080

# Konteyner belleğinin %75'ine kadar heap kullanılabilir.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]

# =====================================================================
# Web Docker imajı (multi-stage build)
#
# 1. aşama (build): Node ile TypeScript denetlenir ve Vite üretim paketi (dist/) oluşturulur.
# 2. aşama (runtime): Yalnızca statik dosyalar, root olmayan kullanıcıyla çalışan Nginx'e kopyalanır.
# Nginx aynı zamanda /api isteklerini backend'e (api servisi) iletir: tarayıcı tek adrese konuşur, CORS gerekmez.
# =====================================================================

# ---------- 1. aşama: derleme ----------
FROM node:22-alpine AS build
WORKDIR /app

# Önce yalnızca paket dosyaları: bağımlılıklar değişmedikçe bu katman önbellekten gelir
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund

COPY . .
# "build" betiği önce tsc -b ile tür denetimi yapar; hata varsa imaj oluşmaz
RUN npm run build

# ---------- 2. aşama: çalıştırma ----------
# nginx-unprivileged: root olmayan kullanıcıyla 8080 portunda dinler (güvenlik için)
FROM nginxinc/nginx-unprivileged:1.28-alpine

COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html

EXPOSE 8080

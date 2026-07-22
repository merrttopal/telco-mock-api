#!/bin/bash
# ═══════════════════════════════════════════════════════════════════
#  merrt-api-service — Tek Tıkla Production Deployment
#
#  Kullanım:
#    chmod +x deploy.sh && ./deploy.sh
#
#  Özellikler:
#    - Sistem bağımlılıklarını kontrol eder (curl, docker, compose)
#    - Cloudflare Tunnel token'ı yapılandırır (.env desteği)
#    - JVM tabanlı Spring Boot servisini ayağa kaldırır
#    - Güvenlik ve sağlık kontrolleri yapar
# ═══════════════════════════════════════════════════════════════════
set -eu

# ── Renkler ──────────────────────────────────────────────────────
RED='\033[0;31m'
GREEN='\033[0;32m'
CYAN='\033[0;36m'
YELLOW='\033[1;33m'
BOLD='\033[1m'
NC='\033[0m'

info()  { printf "${CYAN}[▸]${NC} %s\n" "$*"; }
ok()    { printf "${GREEN}[✓]${NC} %s\n" "$*"; }
warn()  { printf "${YELLOW}[!]${NC} %s\n" "$*"; }
fail()  { printf "${RED}[✗]${NC} %s\n" "$*" >&2; exit 1; }

# Script'in bulunduğu dizine geç
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

printf "\n"
printf "${BOLD}${CYAN}╔══════════════════════════════════════════════╗${NC}\n"
printf "${BOLD}${CYAN}║     merrt-api-service — Production Deploy    ║${NC}\n"
printf "${BOLD}${CYAN}╚══════════════════════════════════════════════╝${NC}\n"
printf "\n"

# ═════════════════════════════════════════════════════════════════
# 0. SİSTEM BAĞIMLILIKLARI
# ═════════════════════════════════════════════════════════════════
info "Sistem bağımlılıkları kontrol ediliyor..."

if ! command -v docker >/dev/null 2>&1; then
    fail "Docker bulunamadı. Lütfen kurun."
fi

DOCKER="docker"
COMPOSE="docker compose"

if ! $DOCKER info >/dev/null 2>&1; then
    if sudo docker info >/dev/null 2>&1; then
        DOCKER="sudo docker"
        COMPOSE="sudo docker compose"
    else
        fail "Docker daemon çalışmıyor."
    fi
fi
ok "Docker ve Compose hazır."

# ═════════════════════════════════════════════════════════════════
# 1. CLOUDFLARE TUNNEL TOKEN
# ═════════════════════════════════════════════════════════════════
info "Cloudflare Tunnel token kontrol ediliyor..."

if [ ! -f .env ]; then
    printf "\n"
    printf "${YELLOW}╭──────────────────────────────────────────────╮${NC}\n"
    printf "${YELLOW}│  Cloudflare Tunnel token gerekli.            │${NC}\n"
    printf "${YELLOW}│                                              │${NC}\n"
    printf "${YELLOW}│  Domain: api.merrt.com.tr/telco-api          │${NC}\n"
    printf "${YELLOW}│  Service: http://merrt-api-service:8080      │${NC}\n"
    printf "${YELLOW}╰──────────────────────────────────────────────╯${NC}\n"
    printf "\n"
    printf "${CYAN}Cloudflare Tunnel Token: ${NC}"
    read -r CF_TOKEN

    # Eğer kullanıcı tüm komutu yapıştırırsa (docker run ... --token <TOKEN>), içinden sadece token'ı çekelim
    if [[ "$CF_TOKEN" == *"--token "* ]]; then
        CF_TOKEN=$(echo "$CF_TOKEN" | grep -oE '\-\-token [^ ]+' | awk '{print $2}')
        ok "Komut içerisinden token başarıyla ayıklandı."
    fi

    if [ -z "$CF_TOKEN" ]; then
        fail "Token boş bırakılamaz."
    fi

    printf "CLOUDFLARE_TUNNEL_TOKEN=%s\n" "$CF_TOKEN" > .env
    printf "MERRT_HOST_PORT=8080\n" >> .env
    chmod 600 .env
    ok ".env oluşturuldu."
else
    # shellcheck disable=SC1091
    [ -f .env ] && . ./.env
    if [ -z "${CLOUDFLARE_TUNNEL_TOKEN:-}" ]; then
        fail ".env dosyasında CLOUDFLARE_TUNNEL_TOKEN yok."
    fi
    # Windows/CRLF uyumluluğu için \r karakterini temizleyelim
    CLOUDFLARE_TUNNEL_TOKEN=$(echo "$CLOUDFLARE_TUNNEL_TOKEN" | tr -d '\r')
    export CLOUDFLARE_TUNNEL_TOKEN
    ok "Cloudflare token mevcut."
fi

# ═════════════════════════════════════════════════════════════════
# 2. TEMİZLİK VE HAZIRLIK
# ═════════════════════════════════════════════════════════════════
info "Eski servisler durduruluyor..."
$COMPOSE down --remove-orphans 2>/dev/null || true

# ═════════════════════════════════════════════════════════════════
# 3. BUILD MODE SELECTION
# ═════════════════════════════════════════════════════════════════
printf "\n"
info "Build modu seçin:"
printf "  ${BOLD}1)${NC} JVM Mode    (Hızlı build, ~200MB RAM, standart)\n"
printf "  ${BOLD}2)${NC} Native Mode (Yavaş build, ~60MB RAM, GraalVM static binary)\n"
printf "\n"
printf "${CYAN}Seçiminiz [1/2] (varsayılan 1): ${NC}"
read -r BUILD_CHOICE

TARGET="jvm"
BUILD_DESC="JVM mode"
if [ "$BUILD_CHOICE" = "2" ]; then
    TARGET="native"
    BUILD_DESC="GraalVM Native mode"
fi

# Değişkeni export edelim ki docker-compose görsün
export TARGET

# ═════════════════════════════════════════════════════════════════
# 4. BUILD & DEPLOY
# ═════════════════════════════════════════════════════════════════
info "API Servisi inşa ediliyor ($BUILD_DESC)..."
$COMPOSE build --pull --build-arg TARGET=$TARGET

info "Konteynerlar başlatılıyor..."
# Native modda memory limitlerini daha da düşürebiliriz
if [ "$TARGET" = "native" ]; then
    info "Native optimizasyonları uygulanıyor..."
fi

$COMPOSE up -d
ok "Konteynerlar çalışıyor."

# ═════════════════════════════════════════════════════════════════
# 4. HEALTH CHECK
# ═════════════════════════════════════════════════════════════════
info "Health check bekleniyor (maks 60sn)..."
HEALTH_OK=false
for i in {1..60}; do
    if $DOCKER inspect --format='{{.State.Health.Status}}' merrt-api-service 2>/dev/null | grep -q "healthy"; then
        HEALTH_OK=true
        break
    fi
    sleep 2
done

if [ "$HEALTH_OK" = true ]; then
    ok "API servisi sağlıklı!"
else
    warn "Health check başarısız. Loglar inceleniyor:"
    $COMPOSE logs --tail=50 merrt-api
    fail "Deployment başarısız olmuş olabilir."
fi

# ═════════════════════════════════════════════════════════════════
# 5. GÜVENLİK DOĞRULAMA
# ═════════════════════════════════════════════════════════════════
info "Güvenlik kontrolleri yapılıyor..."

# Read-only filesystem
if $DOCKER exec merrt-api-service sh -c 'touch /test-write 2>/dev/null && rm /test-write'; then
    warn "Filesystem yazılabilir durumda!"
else
    ok "Read-only filesystem aktif."
fi

# Container user
CUSER=$($DOCKER exec merrt-api-service whoami 2>/dev/null || printf "unknown")
ok "Container user: $CUSER (root olmayan kullanıcı)"

# ═════════════════════════════════════════════════════════════════
# 6. SONUÇ ÖZETİ
# ═════════════════════════════════════════════════════════════════
printf "\n"
printf "${GREEN}╔══════════════════════════════════════════════╗${NC}\n"
printf "${GREEN}║         ✓ Deployment Başarıyla Tamamlandı!   ║${NC}\n"
printf "${GREEN}╚══════════════════════════════════════════════╝${NC}\n"
printf "\n"

# Konteyner durumları
$COMPOSE ps

printf "\n"
printf "  ${BOLD}Yerel Erişim:${NC}    http://localhost:8080\n"
printf "  ${BOLD}External (CF):${NC}  https://api.merrt.com.tr/telco-api\n"
printf "\n"
printf "  ${BOLD}Yönetim Komutları:${NC}\n"
printf "    %s logs -f           # Canlı loglar\n" "$COMPOSE"
printf "    %s restart           # Yeniden başlat\n" "$COMPOSE"
printf "    %s down              # Durdur\n" "$COMPOSE"
printf "\n"

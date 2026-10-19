# Tiện ích tuỳ chọn — mọi lệnh đều có thể chạy trực tiếp bằng docker compose.
.PHONY: up down logs ps smoke reset test-backend test-frontend

up:
	docker compose up --build -d

down:
	docker compose down

logs:
	docker compose logs -f backend

ps:
	docker compose ps

smoke:
	sh infra/scripts/smoke.sh

# CẢNH BÁO: xoá toàn bộ database và file upload local.
reset:
	docker compose down -v

test-backend:
	cd backend && ./mvnw -B -ntp verify

test-frontend:
	docker run --rm -v "$(CURDIR)/frontend:/app" -v /app/node_modules -w /app node:22-alpine sh -c "npm ci && npm test"

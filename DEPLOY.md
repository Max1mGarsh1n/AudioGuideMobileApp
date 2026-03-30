# Deploy Checklist

## Backend

1. Copy `AudioGuideMobileAppBackend/.env.example` to `AudioGuideMobileAppBackend/.env` for local work.
2. Fill in database, JWT, RabbitMQ, and Yandex variables.
3. For Render, set the same variables in the dashboard or in `render.yaml`.
4. Health endpoint is available at `/api/v1/auth/health`.

## Client

1. Copy `AudioGuideClient/.env.example` to `AudioGuideClient/.env`.
2. Set `EXPO_PUBLIC_API_URL` to your deployed backend URL, for example `https://your-backend.onrender.com/api/v1`.
3. Build with EAS using `AudioGuideClient/eas.json`.

## Docker

1. Copy `.env.example` to `.env` in the repository root.
2. Start infrastructure with `docker compose up --build`.
3. Backend will connect to PostgreSQL and RabbitMQ from the compose network.

## Notes

- Do not commit `.env` files.
- Production backend now reads secrets from environment variables.
- If your production database is empty, the backend defaults to `spring.jpa.hibernate.ddl-auto=update`. Change it to `validate` later when you introduce migrations.

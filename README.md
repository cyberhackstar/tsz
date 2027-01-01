# The Sweat Zone

Gym management app for The Sweat Zone, Tonk Road, Jaipur. Spring Boot 3.5 (Java 21) and Angular 22.

| Role | Can do |
|---|---|
| Owner | Dashboard, members, trainers, payments, expenses, pricing, classes, enquiries, notices, plans |
| Trainer | Assigned members only: attendance, workout and diet plans, progress, template library |
| Member | Check in, own workout and diet plan, lifts, measurements, class booking, payment history |

## Run a demo locally

    cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=demo
    cd frontend && npm ci && npm start     # http://localhost:4200

Demo sign-ins, all with password `demo1234`: owner `9000000000`, trainer `9000000010`, member `9000000001`.
Never use the `demo` profile on a public server.

## Deploy

    cp .env.example .env    # fill in every value
    docker compose up -d --build

Serves on port 8088. Put HTTPS in front of it before real use.

New trainers and members get a one-time temporary password and must change it at first sign-in.

## Not built yet

Online payment (Razorpay), automatic WhatsApp or SMS reminders, OTP sign-in, QR check-in,
database migrations (the schema is currently managed by Hibernate `update`) and backups.

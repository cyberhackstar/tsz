# The Sweat Zone by Abhishek

A single-club application for Tonk Road, Jaipur. The public site, front desk and member accounts use one Spring Boot API. Angular 22 serves the interface and PostgreSQL 17 stores club records. Dates and class cutoffs use Asia/Kolkata.

## Walk through the club

1. Start at the public site. Pick a program, review the schedule and request a visit. The request goes to the owner for confirmation. A preferred date does not reserve a class.
2. Open **Enquiries** as the owner. Add a follow-up date, record a visit confirmation, then enrol the visitor with an assigned trainer. Share the one-time password privately. Opening an account leaves it unpaid.
3. Under **Members → Payments**, select a plan after collecting the money. The member receives a printable receipt and updated validity. The dashboard shows six months of collections and expenses, visits over seven days, missed weeks and upcoming renewals. The payments ledger supports filtered CSV exports.
4. As a trainer, open an assigned member. Build a workout or nutrition plan from a template, review lifts and measurements, and leave a coaching note. Journal entries are shared with that member, their current trainer and the owner. Trainers see rosters for classes they teach and cannot open the payments ledger.
5. As a member, open **Gym pass**. The QR code expires after 90 seconds. The owner or assigned trainer can scan it once, using the camera or a QR image. A member can be checked in once per Jaipur day. Direct check-in is optional.
6. Reserve the next occurrence of a class. A full session offers a waitlist and an exact position. Cancellation promotes the next eligible member. Recheck the timetable for changes. Members can also use rest timers, track personal bests, see their progress and share coach updates.

The public site uses original illustrative campaign imagery. Replace it with approved club photos before making claims about the actual premises. The flyer supplies the two phone numbers, address, program names and starting ₹1,200 monthly plan. The WhatsApp link uses the destination encoded in the printed WhatsApp QR code. Confirm that the code still works, along with current rates and terms, before launch. The Instagram code could not be read reliably, so an Instagram link is omitted.

## Local demo

Use Java 21, Maven 3.9, Node 24.15+ and npm. From the repository root, start one command in each terminal.

```sh
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=demo
```

```sh
cd frontend
npm ci
npm start
```

Open [the club](http://localhost:4200). The demo binds the API to loopback and uses an in-memory H2 database. Restarting the API resets the demo. Keep the demo profile, credentials and payment keys separate from production.

| Demo account | Mobile | Password |
|---|---|---|
| Owner | 9000000000 | demo1234 |
| Trainer | 9000000010 | demo1234 |
| Member | 9000000001 | demo1234 |

## Verification

```sh
(cd backend && mvn -B verify)
cd frontend
npm ci
npm run build
npx playwright install chromium
npm test
```

Playwright starts a fresh demo API on 8080 and Angular on 4300. Stop other local processes on those ports first. The QR test transfers a generated pass image directly between two isolated browser sessions. It does not use camera hardware. The payment tests simulate the provider and check the signature implementation with local fixtures.

## Operation

See [the deployment guide](ops/DEPLOY.md) before starting Compose. Production uses Flyway and schema validation. Upgrades from the original Hibernate-managed schema require a verified backup and a one-time baseline.

Razorpay payment links are optional. Without the three credentials the front desk can still record cash, UPI and card receipts. WhatsApp actions open a draft for staff review. Automated outbound messages, OTP login, automatic refunds and multi-branch accounting are outside this release.

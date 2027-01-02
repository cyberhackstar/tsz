# The Sweat Zone by Abhishek

A multi-branch application for The Sweat Zone, based at Tonk Road, Jaipur. The public site, front desk and member accounts use one Spring Boot API. Angular 22 serves the interface and PostgreSQL 17 stores club records. Dates and class cutoffs use Asia/Kolkata.

## Walk through the club

1. Start at the public site. Pick a program, review the schedule and request a visit. The request goes to the owner for confirmation. A preferred date does not reserve a class.
2. Open **Enquiries** as the owner. Add a follow-up date, record a visit confirmation, then enrol the visitor with an assigned trainer. Share the one-time password privately. Opening an account leaves it unpaid.
3. Under **Members → Payments**, select a plan after collecting the money. The member receives a printable receipt and updated validity. The dashboard shows six months of collections and expenses, visits over seven days, missed weeks and upcoming renewals. The payments ledger supports filtered CSV exports.
4. As a trainer, open an assigned member. Build a workout or nutrition plan from a template, review lifts and measurements, and leave a coaching note. Journal entries are shared with that member, their current trainer and the owner. Trainers see rosters for classes they teach and cannot open the payments ledger.
5. As a member, open **Gym pass**. The QR code expires after 90 seconds. The owner or assigned trainer can scan it once, using the camera or a QR image. A member can be checked in once per Jaipur day. Direct check-in is optional.
6. Reserve the next occurrence of a class. A full session offers a waitlist and an exact position. Cancellation promotes the next eligible member. Use **Add to calendar** for a confirmed spot. The bell shows promotions and schedule changes. Calendar downloads are snapshots, so recheck the timetable before travel. Members can also use rest timers, track personal bests, see their progress and share coach updates.

The public site uses original illustrative campaign imagery. Replace it with approved club photos before making claims about the actual premises. The flyer supplies the two phone numbers, address, program names and starting ₹1,200 monthly plan. The WhatsApp link uses the destination encoded in the printed WhatsApp QR code. Confirm that the code still works, along with current rates and terms, before launch. The Instagram link comes from the flyer’s Instagram code. The eight activities use two original illustrative image sheets in `frontend/public/images/`. Each is a 2 × 2 grid of 4∶5 portraits. Read left to right, `club-training.webp` shows weights, group sessions, yoga and Zumba. `club-movement.webp` shows HIIT, core, flexibility and outdoor training. Keep this order when replacing them with club photography.

## Brand and navigation

The crest in `frontend/public/tsz.svg` preserves the original pixels from the supplied profile screenshot inside a round crop. The app icons use the same artwork. Use the original design file for large-format print. The campaign gallery uses generated illustrations of strength, conditioning and yoga. Visitors can swipe or use the previous and next controls. **Book a visit** carries their chosen discipline into the enquiry form.

In any workspace, select **Search**, press Ctrl+K or use ⌘K to find pages. Owners and trainers can also enter at least two characters from a member's name, phone or club ID. A trainer sees only assigned members. Closing the dialog clears the results. In the owner's overview, select a month or day in either chart to see exact values.

## Class operations

- Open **Classes** to see the next date for each weekly class. Owners can add a class, cancel one date with a reason or retire the series. Trainers can filter to classes they teach. Booking conflicts include other classes, waitlists and personal training.
- Under **Attendance**, the assigned instructor or owner can record attendance after a booked class starts. Members see only their own results in **My history**. The rate uses recorded outcomes in the last 30 days. A gym entry alone never counts as class attendance.
- Open the bell to check individual updates for reservations, waitlist promotions, schedule changes, personal training and membership benefits. The inbox is private to each account. No external message provider is required for these updates.

## Guided workout demo

1. As Aarav, open **Workout studio**, choose Monday and log a set. Refresh to resume it, select another exercise or undo the latest set. Finish the session, choose an effort level and add a short note.
2. As Coach Vikram, follow **Review sessions** on the dashboard. Compare performed sets with the original targets and write feedback. The owner can also review completed sessions across the club.
3. Return as Aarav and open the bell, then the session details. Check the feedback and the updated lift record. See [workout tracking](ops/CLUB.md#guided-workouts-and-feedback) for the exact rules.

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

## Growth tools

Forecast and dropout risk, fingerprint or face reader integration, private progress photos with comparison reports, trainer performance, automated member journeys, and a brandable installable app with push notifications. Rules and limits are in [the operations guide](ops/CLUB.md#growth-tools).

## Operation

See [the deployment guide](ops/DEPLOY.md) before starting Compose. Production uses Flyway and schema validation. Upgrades from the original Hibernate-managed schema require a verified backup and a one-time baseline.

Razorpay payment links are optional. Without the three credentials the front desk can still record cash, UPI and card receipts. WhatsApp actions open a draft for staff review. Optional renewal reminders require member permission and a configured provider. The current app supports one business with shared pricing and multiple branches. Automatic money refunds, statutory accounting and separate franchise tenants are outside this release.

## Membership desk

- Open **Trainers** as the owner. Each trainer has independent switches for editing dates and recording offline receipts. Both start off. A trainer sees only assigned members. Blocking a trainer clears both grants.
- Open **Members → Add member** or convert a visit enquiry. Ask the member about email and SMS permission. WhatsApp consent lives in the member’s routine settings. For a member who requests a review, filter **Renewal desk → Review requested** and agree on appropriate guidance before adding plans.
- For money received, choose **Offline payment** on the profile and confirm the method and amount. Cash, desk UPI and card receipts update validity immediately. New or expired memberships can be scheduled if the operator also has date permission. Current periods extend from expiry. Print the receipt or save it as a PDF. An unresolved online checkout must be refreshed by the member first.
- Use **Edit dates** for corrections, transfers or complimentary access. A reason is required. This action alone issues no receipt. **Renewal desk → Activity** lists the actor, time in India, old and new periods, reason and any receipt number. **Date history** on a profile narrows this list to one member.
- Open **Renewal desk** to combine search, trainer, branch, status and inclusive expiry dates. The short windows include active memberships ending today through the selected day. Selecting nobody includes every match across pages. Choose export columns before downloading. Keep contact lists restricted to authorised staff.
- Preview up to 50 eligible recipients per action. Use **Messages** to review posted and queued reminders. [Delivery settings and rollout checks](ops/DEPLOY.md#renewal-delivery) cover the provider setup and the differences between drafts and queued mail.

### Starting plans

A visit request can include food preference, training experience and available days. Enrolment or **My profile** creates missing plans once when the adult member chooses general suggestions. The sample week uses the goal, experience and two to four selected days. The sample meal chart uses a vegetarian, vegan or mixed menu. Starter content provides general examples, without inferred calorie or protein targets. Use personal review for minors, allergies, injuries or medical needs.

The owner and assigned trainer can edit meals, portions, serving notes, entered calories and protein, exercise sets, rest periods and coaching cues from a member’s tabs. **Progress** and **Coaching** provide measurements, lifting records and discussion. Changing contact settings preserves coach edits.

General reference material for review by the club’s professionals includes [ICMR–NIN dietary guidelines](https://www.nin.res.in/dietaryguidelines/pdfjs/locale/DGI07052024P.pdf), [WHO healthy diet](https://www.who.int/news-room/fact-sheets/detail/healthy-diet) and [WHO physical activity](https://www.who.int/news-room/fact-sheets/detail/physical-activity). The club should review the examples with its own coaches and a qualified dietitian before use.

## Walk through the business tools

1. Sign in as owner. Open **Business insights** and select a branch and a 7, 30 or 90-day period. Compare collections, expenses and visits. Move the renewal slider to estimate collections from members whose plans expire today or within the next 29 days. The slider changes a scenario, never a receipt.
2. Open the public site with `?utm_source=instagram`. Request a visit. **Follow-ups** prioritises open enquiries, unpaid accounts, recent attendance gaps and memberships around expiry. Log an outcome, verify it under **Scheduled**, then open **Enquiries** to enrol the visitor. Recording their first positive receipt updates campaign conversion.
3. Go to **Club settings**. Add a branch to publish its address and phone. Assign a home branch to a new member. The name appears on class listings and the contact block follows the selected branch. All branches share a directory, plans, trainers and class access. The owner can also review recent changes and end an account’s sessions.
4. Under **Personal training**, select Aarav, confirm receipt of a sample payment and credit a pack. As Coach Vikram, publish an open hour. As Aarav, book a session, check the credit balance and cancel it before the start. See the receipt under **Payments**. Pack sales never extend a gym membership.
5. Open **My rhythm** as Aarav. Change the weekly target, view personal bests and choose reminder and AI permissions. In the trainer account, choose **Members → Aarav Sharma → Workout → Match template**. Review the selected template, edit it and save or discard. The same workflow is available for nutrition templates.
6. Under **Payroll**, select a completed month and enter a base amount and commission percentage. Posting records a payment already made. It creates one locked expense and a private statement under the trainer’s **My pay** page. The demo uses fictional records.
7. Open **My benefits** as Aarav and choose dates for a pause. The preview shows the new expiry. Switch to the owner’s **Member benefits** page to approve or decline it. Check the member’s calendar and entry status during the pause. Resume early to return unused days.
8. Create an invitation in **My benefits**. Open the link in a private window and request a visit with a new mobile number. Enrol and record the first membership payment under that enquiry. Follow the reminder on **Club overview** to check the receipt and credit the referring member once. Check the extra days and referral totals as Aarav.
9. Install the web app from a supported phone browser over HTTPS. Launch it from the home screen. An offline visit shows a reconnect page. Accounts, bookings and QR access need a live connection.

See [the operations guide](ops/CLUB.md) for metric definitions, opt-in services, hardware pairing and release tests.

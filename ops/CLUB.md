# Club operations

## Reporting and permissions

This installation represents one business. The owner can see all branches. Members have one assigned coach. Trainers retain access to assigned members and their own classes and private sessions. Membership pricing and group classes are shared. Do not treat branches as independent tenants.

Each payment keeps the member’s branch and assigned trainer at the time of recording. Staff and QR check-ins use the member’s home branch. A connected gateway records the actual branch and accepts only home-branch badges. Historical payments stay with their original branch after reassignment. Legacy payments have no coach attribution. A trainer’s payout is allocated to their current home branch.

Business insights counts collections and expenses on their posting dates, including separate personal training sales. Net cash subtracts recorded expenses. Unrecorded costs, tax and accruals are outside these figures. Active membership is a current snapshot. The renewal scenario uses each eligible member’s last membership receipt, multiplied by the selected rate. Missing receipts contribute zero. The example rate is adjustable and carries no predictive guarantee.

The acquisition table groups leads by the visitor-supplied utm_source tag. Treat it as a label. Enrolments require a linked account created through the desk. Paid counts linked accounts with a positive receipt in the period. Collections include their receipts in that period. Use the branch comparison for cash reporting because attribution to a lead can differ from the location that accepted payment.

## Refunds

Only the owner can refund, and only a whole membership receipt. The app moves no money. It adds a negative entry dated today, so that day's collections and the trainer's month go down. A month's commission never goes below zero. Receipts recorded before this release keep the member's expiry unchanged, so check it by hand. Session packs cannot be refunded yet. A referral reward already credited stays.

## Pauses and referrals

The owner sets club-wide terms in **Member benefits → Club policy**. Both allowances start at zero in PostgreSQL. The demo offers 14 pause days per year and seven days per paid referral. Changing the terms requires the version of the rules that the owner opened. Reload if another session has saved newer terms.

### Pause requests

Choose up to 90 days per year. A pause charges both boundary dates to the calendar year of its first day, using Jaipur time. A member can have one pending or approved future or current pause. Dates must fit within the existing paid term. A pending request leaves entry open and expires if the start day has passed. Members can withdraw a pending request.

On approval the server rechecks the current allowance, dates, attendance for today and any class, waitlist or private booking conflicts. Resolve conflicts with the member before approval. Approval adds the requested days to the membership and invalidates open entry codes. Manual, badge and QR admission stop on the selected dates, as do bookings for those dates. Earlier and later dates remain available within the paid term. Private pack expiry is independent. A member on pause still has access to their account and coach.

When an owner resumes a member, today is the first day back. Only completed days remain credited. Cancelling a future pause removes all extra days. If another reservation relies on those days, resolve it before resuming. Historical receipts always show the original term.

### Referral credits

Members with active access can generate a link or invitation QR and disable it later. The WhatsApp button opens a draft. The app does not deliver it automatically. Invitations can still introduce visitors when reward days are zero. Submitting the public form with a current link records the invite and the offered days (up to 60). A campaign label alone cannot earn a reward. A disabled, paused, expired or self-referring account earns no attribution on new forms.

Enrol the visitor from that enquiry. The owner checks their first positive membership receipt and the referring member, then credits the days. Complimentary plans and training packs are excluded. The owner can follow the linked member records to confirm identity before crediting. Verify the referral is genuine, especially for duplicate enquiries or shared contact details. Expired referring members must renew before credit. Pending credits use the original offer even if the policy changes. Repeat approval cannot add days twice or create more revenue. Members see only aggregate enquiry, paid-join and reward totals. The first-receipt figure covers all referred sign-ups. Business insights includes subsequent payments in its selected time window.

## Personal training and payroll

- Only the owner records payment for a pack. It requires a current membership and active trainer. Enter the amount already collected in whole rupees. A pack and its receipt commit together. Purchases made through the desk use a unique request ID. Check the ledger before initiating a new sale following an uncertain network response.
- Appointments are one hour on the hour. Group timetable entries occupy an hour for clash checks. A reservation uses the earliest-expiring eligible credit. A before-start cancellation restores the credit to the original pack. Staff cancellation removes the slot. A no-show consumes a credit. Staff can close a started booking from **Last 30 days**. Review outstanding bookings before changing trainers. Future credits follow the member.
- Payroll uses the completed calendar month in Jaipur time. Enter whole percentages. The server validates the collection total and rounds commission to the nearest rupee. Check attendance and exceptions first. Posting creates one locked expense for today. The app does not initiate transfers, calculate tax or process statutory filings. Handle any correction under the club’s accounting controls.

## Optional integrations

All external features below are disabled by default. The demo profile never calls the live matching or messaging providers. Keep credentials on the backend. Use test accounts and a separate staging database for acceptance checks.

### Coach matching

First create reusable workout and nutrition templates in **Plan library**. Local matching compares the weekly target to scheduled days and counts goal words present in template titles. If configured with TSZ_AI_KEY and TSZ_AI_MODEL, the trainer can explicitly choose **Try AI match** for members who opted in. Configure a model that supports [structured outputs](https://developers.openai.com/api/docs/guides/structured-outputs/) on Chat Completions.

The payload includes the template type, weekly target, visits in 28 days and numeric features for up to 80 templates. No names, phone numbers, plan text, messages or measurements are submitted. The app accepts only an index in the local list and sets store to false. A disabled provider, withheld consent or invalid response triggers labelled local selection. Review drafts with a qualified coach before publication. Verify provider terms and member notices before enabling.

### WhatsApp reminders

Configure a [WhatsApp utility message template](https://www.postman.com/meta/whatsapp-business-platform/request/o65u5m5/send-message-template-text) with a single positional text field for the ISO expiry date. Set TSZ_WA_PHONE_ID, TSZ_WA_TOKEN, TSZ_WA_TEMPLATE, TSZ_WA_LANGUAGE and a supported TSZ_WA_VERSION including the leading v. Set TSZ_WA_ENABLED=true only when the template and recipient permissions are approved.

A scheduled job checks hourly between 10 am and 5 pm Jaipur time. Only active opted-in members expiring in three days qualify. A unique member and expiry claim is written before submission. If the response is ambiguous, review **Follow-ups → WhatsApp automation**. PENDING or CHECK require provider reconciliation before manual outreach. ACCEPTED means the provider acknowledged submission. The job does not automatically retry. Test opt-in, phone change, opt-out and repeated scheduled runs. All other WhatsApp buttons open drafts.

### Sign-in by code

Set TSZ_OTP_TEMPLATE to an approved WhatsApp authentication template with a copy-code button, alongside the WhatsApp settings above. Members and trainers can then sign in with a six-digit code. Owners and accounts still on a temporary password must use a password. Codes last five minutes and five guesses, with one a minute and five a day per number. Test with a real number before announcing it.

### Terminal gateway

Pair a trusted gateway from **Club settings** over HTTPS. Transfer the one-time key through a private channel. Select a member and issue a badge reference. Bind that reference to the local card or hardware record. The gym or its installer must provide an adapter for the specific reader. TSZ does not capture or match fingerprints or faces.

After a local match, the gateway sends POST /api/public/terminal/check-in with header X-TSZ-Terminal containing the branch key and JSON containing the badge UUID in the badge field. Permit a single entry only on HTTP 200 with admitted set to true. Deny on every other result, including timeout, and use the front desk for assistance. Never embed a gateway key in a browser. Restrict the endpoint to the gateway network at the reverse proxy. Rotating the key immediately invalidates the former credential. Verify expiry, duplicate attempts, wrong branch, unlinked references, offline failure and revocation with the actual gate before activation.

## Growth tools

**Forecast** estimates renewals for this month and the next two from each member's last receipt and the share of past terms renewed within 14 days. Until ten past terms exist the rate is assumed to be 70% and the page says so. Dropout scores come from fixed rules (visit gaps, falling attendance, expiry, new members without a routine) and show their reasons. Neither is a trained prediction model.

**Trainer performance** counts retention from membership terms that ended in the period for currently assigned clients. Weight goals count only clients whose goal says to lose or gain and who have two weigh-ins. The default commission rate pre-fills Payroll and can be changed per payout.

**Entry devices** accept a match result from a fingerprint or face reader. Pair a device, link each member to the user number on the reader after recording consent, and have the installer send `POST /api/public/devices/events` with header `X-TSZ-Device: <key>` and JSON `{"eventId":"unique-per-match","userId":"101"}`. Open the door only on HTTP 200 with `admitted` true. A second match on the same day admits without a second attendance record. Reader vendors use their own protocols, so an adapter is needed and must be tested on the actual hardware. No biometric data reaches TSZ.

**Progress photos** are uploaded by the member, redrawn on the server to drop metadata, and stored in the database, so database backups contain them. The member sees them; the assigned coach only while sharing is on; the owner has no view in the app. Anyone with direct database or backup access can still read them, so restrict that access and tell members.

**Journeys** are off until the owner enables them. They post club updates (birthday, missed workout, renewal, win-back) and send a push notification to subscribed devices. They do not send WhatsApp, SMS or email.

**Branding and notifications.** App branding changes the signed-in and installed app, not the public website. It is one brand per installation, not multi-tenant hosting. For push, run `npx web-push generate-vapid-keys` and set `TSZ_VAPID_PUBLIC`, `TSZ_VAPID_PRIVATE` and `TSZ_VAPID_SUBJECT`. Changing the keys requires each device to turn notifications on again. On iPhone, notifications work only after the app is added to the home screen. Test on real devices over HTTPS.

## Launch checks

Review signed-in write attempts in **Club settings**. The last 100 are shown for the selected actor. The activity log stores method, route pattern, numeric target where present, actor, response status and time. It omits credentials and request contents. It is an operational log, with no guarantee of tamper resistance. Configure retention, monitoring and an independent audit destination as required. Verify backup restoration and the [deployment checklist](DEPLOY.md). Test the installed web app on actual iOS and Android devices. The service worker caches only the public connection screen and the TSZ crest. Verify that disconnecting and reloading a member page shows the reconnect screen without account details or a QR pass.

## Group class operations

Each recurring class lasts one hour. The next available date is bookable. All dates and cutoffs use Jaipur time. Trainers cannot be assigned overlapping weekly classes, including across midnight. Members cannot hold overlapping class, waitlist or private session reservations. Adjacent hours are allowed.

Use **Classes → Manage** to cancel one upcoming date or retire a series. Give a short reason suitable for everyone on the roster, including the waitlist. This releases those places and sends private in-app updates to those members and the assigned coach. The next weekly date opens automatically after a single cancellation. Retiring stops future sessions and preserves previous registers. The **Changes** tab shows cancellations for upcoming dates and the past 30 days. Review branch and date before confirming.

A member leaving a confirmed place before class promotes the first person waiting. Disabling a member also releases their upcoming group places. Reactivation does not restore these reservations. Resolve outstanding class and private bookings before a refund that would invalidate them. A downloaded calendar event is a one-hour snapshot with the venue and no member details. It does not sync after a cancellation.

Under **Attendance**, the assigned trainer and the owner see confirmed rosters after class starts. Mark present from the start, absent after the hour ends, and select a mark again to clear it. Corrections close seven days after the start. A stale update requires a refresh. The 30-day attendance rate equals present divided by all marked places. Unmarked places and waitlists do not enter that denominator. A member sees only their own results. Entry scans remain separate.

**Club updates** shows the latest 40 events for the signed-in account. The badge counts unread items in this list. It refreshes on navigation, on opening the inbox, on returning to the tab and every minute while visible. Marking all shown as read leaves later events unread. The inbox does not send email, push notifications or WhatsApp messages. Recheck the timetable for current status.

## Guided workouts and feedback

Open **Workout studio** from the member dashboard or **Workout** page. Choose a plan and a training day. The day is a label for a routine, so a member can do Monday’s plan on Wednesday. Daily movements are included once with the selected day. An exercise without a positive set target gets one log entry. The routine is copied when the session starts. Later edits to a plan do not affect an open or completed session.

- Choose **Reps** for 1–200 repetitions or **Time** for 1–3,600 seconds. Enter 0 for bodyweight. The load field accepts up to 600 kg with two decimal places. Record the total external load per repetition. The rest timer uses the coach’s interval and the time of the last saved set.
- One draft per member is stored on the server. Only the member sees it. Reopen the studio on another signed-in device to resume. Each saved set advances the revision. If another device edits the same session, check the refreshed values before continuing. **Undo last set** reverses the most recent entry. **Discard draft** removes that unfinished workout.
- Finish after at least one set, even when leaving early. Rate the session from 1 to 10 and optionally write a note. Saving makes the result final. Repetition sets enter the existing lift log once, on the dates they were performed in Jaipur. Timed sets count towards the workout set total. Weight lifted is the sum of reps multiplied by load in kilograms. Training logs do not grant gym access, mark attendance or spend private session credits.
- The owner and the current assigned trainer can review completed sessions. Reassigning a member changes which trainer can read and respond to prior sessions. The **Workout reviews** queue prioritises the oldest outstanding workouts across all dates. **All sessions** shows newest first. Counts in the header cover the last 30 Jaipur dates, including today. Open **Members → Workout → Review sessions** for a single member.
- A coach or owner can post one final note per session. The member receives an in-app update and can open **Workout studio → My history** to read it. Ratings and comments are shared within the member, current trainer and owner views. External messages are not sent.

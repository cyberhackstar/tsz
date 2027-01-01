# Club operations

## Reporting and permissions

This installation represents one business. The owner can see all branches. Members have one assigned coach. Trainers retain access to assigned members and their own classes and private sessions. Membership pricing and group classes are shared. Do not treat branches as independent tenants.

Each payment keeps the member’s branch and assigned trainer at the time of recording. Staff and QR check-ins use the member’s home branch. A connected gateway records the actual branch and accepts only home-branch badges. Historical payments stay with their original branch after reassignment. Legacy payments have no coach attribution. A trainer’s payout is allocated to their current home branch.

Business insights counts collections and expenses on their posting dates, including separate personal training sales. Net cash subtracts recorded expenses. Unrecorded costs, tax and accruals are outside these figures. Active membership is a current snapshot. The renewal scenario uses each eligible member’s last membership receipt, multiplied by the selected rate. Missing receipts contribute zero. The example rate is adjustable and carries no predictive guarantee.

The acquisition table groups leads by the visitor-supplied utm_source tag. Treat it as a label. Enrolments require a linked account created through the desk. Paid counts linked accounts with a positive receipt in the period. Collections include their receipts in that period. Use the branch comparison for cash reporting because attribution to a lead can differ from the location that accepted payment.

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

### Terminal gateway

Pair a trusted gateway from **Club settings** over HTTPS. Transfer the one-time key through a private channel. Select a member and issue a badge reference. Bind that reference to the local card or hardware record. The gym or its installer must provide an adapter for the specific reader. TSZ does not capture or match fingerprints or faces.

After a local match, the gateway sends POST /api/public/terminal/check-in with header X-TSZ-Terminal containing the branch key and JSON containing the badge UUID in the badge field. Permit a single entry only on HTTP 200 with admitted set to true. Deny on every other result, including timeout, and use the front desk for assistance. Never embed a gateway key in a browser. Restrict the endpoint to the gateway network at the reverse proxy. Rotating the key immediately invalidates the former credential. Verify expiry, duplicate attempts, wrong branch, unlinked references, offline failure and revocation with the actual gate before activation.

## Launch checks

Review signed-in write attempts in **Club settings**. The last 100 are shown for the selected actor. The activity log stores method, route pattern, numeric target where present, actor, response status and time. It omits credentials and request contents. It is an operational log, with no guarantee of tamper resistance. Configure retention, monitoring and an independent audit destination as required. Verify backup restoration and the [deployment checklist](DEPLOY.md). Test the installed web app on actual iOS and Android devices. Only the public connection fallback is put into the service worker cache.

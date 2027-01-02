package in.sweatzone.config;

import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import java.time.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the first owner account. With the "demo" profile it also adds sample data. */
@Component
@RequiredArgsConstructor
public class Bootstrap implements ApplicationRunner {
    private final BenefitRulesRepo rules;
    private final BranchRepo branches;
    private final AppointmentRepo appointments;
    private final UserRepo users;
    private final MembershipRepo memberships;
    private final PaymentRepo payments;
    private final ExpenseRepo expenses;
    private final LeadRepo leads;
    private final AttendanceRepo attendance;
    private final ProgressRepo progress;
    private final PlanRepo plans;
    private final GymClassRepo classes;
    private final BookingRepo bookings;
    private final AnnouncementRepo announcements;
    private final PasswordEncoder passwords;
    private final Environment env;
    private final Clock clock;

    @Value("${app.admin-phone}")
    private String adminPhone;

    @Value("${app.admin-password}")
    private String adminPassword;

    @Override
    public void run(ApplicationArguments args) {
        if (rules.count()==0) {
            var settings=new BenefitRules();
            if(env.acceptsProfiles(Profiles.of("demo"))) {
                settings.setPauseDays(14);
                settings.setReferralDays(7);
            }
            rules.save(settings);
        }
        if (branches.count() == 0) {
            var branch = new Branch();
            branch.setName("Tonk Road");
            branch.setPhone("8947889695");
            branch.setAddress("3, 4, Shanti Vihar, Kalyan Nagar, Tonk Road, near Hanuman Mandir, Jaipur");
            branches.save(branch);
        }
        if (memberships.count() == 0) {
            membership("Monthly", 1, 1200);
        }
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        if (env.acceptsProfiles(Profiles.of("demo"))) {
            demo();
        } else {
            if (!adminPhone.matches("[6-9][0-9]{9}") || adminPassword.length() < 10) {
                throw new IllegalStateException("Set ADMIN_PHONE and an ADMIN_PASSWORD of 10 or more characters");
            }
            user("Owner", adminPhone, adminPassword, Role.ADMIN, null);
        }
    }

    private void demo() {
        var today = LocalDate.now(clock);
        user("Owner", "9000000000", "demo1234", Role.ADMIN, null);
        var coach = user("Coach Vikram", "9000000010", "demo1234", Role.TRAINER, null);
        plan(PlanType.WORKOUT, null, coach.getId(), "Strength · three day split", List.of(
            exercise("Monday","Chest","Bench press",3,"8"),
            exercise("Wednesday","Back","Cable row",3,"8"),
            exercise("Friday","Legs","Goblet squat",3,"8")));
        plan(PlanType.WORKOUT, null, coach.getId(), "Two day circuit", List.of(
            exercise("Tuesday","Back","Seated row",2,"8"),
            exercise("Thursday","Legs","Step up",2,"8")));
        plan(PlanType.DIET, null, coach.getId(), "Vegetarian lunch options", List.of(
            food("Monday","Lunch","Roti and paneer","1 plate",510,22),
            food("Thursday","Lunch","Rice and rajma","1 bowl",430,17)));
        var names = List.of("Aarav Sharma", "Priya Meena", "Rohit Jain", "Neha Gupta", "Kabir Singh");
        int[] validFor = {21, 4, -6, 60, 12};
        for (int i = 0; i < names.size(); i++) {
            var m = user(names.get(i), "900000000" + (i + 1), "demo1234", Role.MEMBER, i < 3 ? coach.getId() : null);
            m.setValidUntil(today.plusDays(validFor[i]));
            m.setGoal(i % 2 == 0 ? "Build muscle" : "Lose weight");
            m.setHeightCm(165 + i * 3);
            users.save(m);
            var pay = new Payment();
            pay.setMemberId(m.getId());
            pay.setAmount(1200);
            pay.setCoachId(m.getTrainerId());
            pay.setMode(i % 2 == 0 ? "UPI" : "Cash");
            pay.setMembershipName("Monthly");
            pay.setPaidOn(today.minusDays(i * 17L));
            pay.setValidUntil(m.getValidUntil());
            payments.save(pay);
            if (i<3) {
                var prospect=new Lead();
                prospect.setMemberId(m.getId());
                prospect.setPhone(m.getPhone());
                prospect.setName(m.getName());
                prospect.setSource(i==0?"Referral":"Instagram");
                prospect.setCreatedOn(pay.getPaidOn().minusDays(2));
                prospect.setStatus("JOINED");
                leads.save(prospect);
            }
            for (int d = i; d < 7; d += 2) {
                var visit = new Attendance();
                visit.setMemberId(m.getId());
                visit.setDate(today.minusDays(d + 1L));
                visit.setTime(LocalTime.of(7, 15));
                attendance.save(visit);
            }
            if (i == 0) {
                for (int w = 5; w >= 0; w--) {
                    var p = new Progress();
                    p.setMemberId(m.getId());
                    p.setDate(today.minusWeeks(w));
                    p.setWeightKg(68.0 + (5 - w) * 0.6);
                    progress.save(p);
                }
                plan(PlanType.WORKOUT, m.getId(), coach.getId(), "Strength, three days", List.of(
                    exercise("Monday", "Chest", "Bench press", 4, "8"),
                    exercise("Monday", "Triceps", "Rope pushdown", 3, "12"),
                    exercise("Wednesday", "Back", "Deadlift", 4, "5"),
                    exercise("Friday", "Legs", "Back squat", 4, "8")));
                plan(PlanType.DIET, m.getId(), coach.getId(), "Vegetarian muscle gain", List.of(
                    food("Daily", "Breakfast", "Poha with peanuts", "1 plate", 350, 10),
                    food("Daily", "Lunch", "Roti, dal and paneer", "3 roti, 1 bowl each", 750, 35),
                    food("Daily", "Evening", "Curd and banana", "1 bowl, 2 pieces", 320, 12),
                    food("Daily", "Dinner", "Rice, rajma and salad", "1 plate", 600, 22)));
            }
        }
        for (int i=0; i<6; i++) {
            var expense = new Expense();
            expense.setSpentOn(today.minusMonths(i));
            expense.setTitle("Equipment maintenance");
            expense.setAmount(450 + (i%3)*180);
            expenses.save(expense);
        }
        var enquiry = new Lead();
        enquiry.setName("Demo enquiry");
        enquiry.setSource("Instagram");
        enquiry.setPhone("9000000090");
        enquiry.setStatus("NEW");
        enquiry.setGoal("Strength");
        enquiry.setPreference("Evening");
        enquiry.setCreatedOn(today);
        enquiry.setVisitDate(today.plusDays(1));
        enquiry.setFollowUp(today);
        leads.save(enquiry);
        var day = today.plusDays(1).getDayOfWeek();
        for (var spec : List.of("Yoga|06:00|20", "Zumba and aerobics|17:30|25", "HIIT|19:00|18")) {
            var part = spec.split("\\|");
            var c = new GymClass();
            c.setName(part[0]);
            c.setDayOfWeek(day);
            day=day.plus(1);
            c.setStartTime(LocalTime.parse(part[1]));
            c.setCapacity(Integer.parseInt(part[2]));
            c.setTrainerId(coach.getId());
            classes.save(c);
            var previous=today.with(java.time.temporal.TemporalAdjusters.previous(c.getDayOfWeek()));
            for(int i=1;i<=2;i++) {
                var booking=new Booking();
                booking.setClassId(c.getId());
                booking.setDate(previous);
                booking.setMemberId(users.findByPhone("900000000"+i).orElseThrow().getId());
                if(!"HIIT".equals(c.getName()) || i==1) {
                    booking.setOutcome(i==2 && "Yoga".equals(c.getName())?"ABSENT":"PRESENT");
                    booking.setMarkedAt(previous.atTime(c.getStartTime()).plusHours(1));
                    booking.setMarkedBy(coach.getId());
                }
                bookings.save(booking);
            }
        }
        for(int days=1;days<=3;days++) {
            var slot=new Appointment();
            slot.setBranchId(1L);
            slot.setTrainerId(coach.getId());
            slot.setState("OPEN");
            slot.setStartsAt(today.plusDays(days).atTime(10,0));
            appointments.save(slot);
        }
        var a = new Announcement();
        a.setTitle("Your first visit");
        a.setBody("Open Gym pass at the front desk and ask your coach to help you log your first workout.");
        a.setCreatedOn(today);
        announcements.save(a);
    }

    private User user(String name, String phone, String password, Role role, Long trainerId) {
        var u = new User();
        u.setName(name);
        u.setPhone(phone);
        u.setPasswordHash(passwords.encode(password));
        u.setRole(role);
        u.setTrainerId(trainerId);
        u.setJoinedOn(LocalDate.now(clock));
        return users.save(u);
    }

    private void membership(String name, int months, int price) {
        var m = new Membership();
        m.setName(name);
        m.setMonths(months);
        m.setPrice(price);
        memberships.save(m);
    }

    private void plan(PlanType type, Long memberId, Long authorId, String title, List<PlanItem> items) {
        var p = new Plan();
        p.setType(type);
        p.setMemberId(memberId);
        p.setAuthorId(authorId);
        p.setTitle(title);
        p.setUpdatedOn(LocalDate.now(clock));
        p.getItems().addAll(items);
        plans.save(p);
    }

    private static PlanItem item(String day, String slot, String name) {
        var i = new PlanItem();
        i.setDay(day);
        i.setSlot(slot);
        i.setName(name);
        return i;
    }

    private static PlanItem exercise(String day, String muscle, String name, int sets, String reps) {
        var i = item(day, muscle, name);
        i.setSets(sets);
        i.setReps(reps);
        i.setRestSec(90);
        return i;
    }

    private static PlanItem food(String day, String meal, String name, String quantity, int kcal, int protein) {
        var i = item(day, meal, name);
        i.setQuantity(quantity);
        i.setKcal(kcal);
        i.setProtein(protein);
        return i;
    }
}

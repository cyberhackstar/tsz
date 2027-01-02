package in.sweatzone.web;

import in.sweatzone.domain.*;
import in.sweatzone.repo.PlanRepo;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class StarterPlans {
    private final PlanRepo plans;
    private final Clock clock;
    private final Alerts alerts;

    /** Called on creation or under a member lock. A later preference edit never replaces coaching. */
    public void apply(User member, Intake form, Long author) {
        if(form==null) return;
        form.check();
        member.setEmail(form.address());
        member.setEmailOptIn(form.emailOptIn());
        member.setSmsOptIn(form.smsOptIn());
        if(form.starterState()==null || "READY".equals(member.getStarterState())) return;
        member.setExperience(form.experience());
        member.setFoodChoice(form.foodChoice());
        member.setStarterDays(form.starterDays());
        if(!"AUTO".equals(form.starterState())) {
            member.setStarterState(form.starterState());
            if("REVIEW".equals(form.starterState()) && member.getTrainerId()!=null)
                alerts.send(member.getTrainerId(),"Plan review requested",
                    member.getName()+" would like a personal review before starting.","members");
            return;
        }
        var existing=plans.findByMemberIdOrderByIdDesc(member.getId());
        if(existing.stream().noneMatch(p->p.getType()==PlanType.DIET)) diet(member,author);
        if(existing.stream().noneMatch(p->p.getType()==PlanType.WORKOUT)) workout(member,author);
        member.setStarterState("READY");
        alerts.send(member.getId(),"Your starting plans","Review your meals and sessions with your coach before you start.","me/diet");
    }

    private Plan create(User member,Long author,PlanType type,String title,String notes) {
        var plan=new Plan();
        plan.setMemberId(member.getId());
        plan.setAuthorId(author);
        plan.setType(type);
        plan.setTitle(title);
        plan.setNotes(notes);
        plan.setUpdatedOn(LocalDate.now(clock));
        return plan;
    }

    private void diet(User member,Long author) {
        boolean vegan="VEGAN".equals(member.getFoodChoice());
        String main=switch(member.getFoodChoice()){
            case "MIXED" -> "Grilled chicken or chana";
            case "VEGAN" -> "Tofu or rajma";
            default -> "Paneer or rajma";
        };
        String style=switch(member.getFoodChoice()){
            case "MIXED" -> "Mixed";
            case "VEGAN" -> "Plant-based";
            default -> "Vegetarian";
        };
        var plan=create(member,author,PlanType.DIET,style+" · a sample day",
            "General meal ideas only. Portions, substitutions and any dietary restrictions need individual review with a qualified dietitian. No calorie target is assumed.");
        meal(plan,"Breakfast","Vegetable poha with peas",vegan?"Serve with unsweetened soy yoghurt.":"Serve with plain curd.");
        meal(plan,"Lunch","Dal, roti and seasonal sabzi","Try a different dal through the week.");
        meal(plan,"Snack","Seasonal fruit and roasted chana","Choose a fruit you enjoy.");
        meal(plan,"Dinner",main+" with rice and vegetables","Choose seasonal vegetables and serve water with the meal.");
        plans.save(plan);
    }

    private void meal(Plan plan,String slot,String name,String note) {
        var item=new PlanItem();
        item.setDay("Daily"); item.setSlot(slot); item.setName(name); item.setNote(note);
        plan.getItems().add(item);
    }

    private void workout(User member,Long author) {
        int days=member.getStarterDays();
        member.setWeeklyGoal(days);
        var schedule=switch(days) {
            case 2 -> List.of("Monday","Thursday");
            case 3 -> List.of("Monday","Wednesday","Friday");
            default -> List.of("Monday","Wednesday","Friday","Saturday");
        };
        var goal=Objects.toString(member.getGoal(),"").toLowerCase(Locale.ROOT);
        boolean strength=goal.matches(".*(strength|muscle|gain|build|bulk).*");
        boolean mobility=goal.matches(".*(yoga|flexib|mobility).*");
        int sets="NEW".equals(member.getExperience())?1:2;
        var focus=strength?"Strength":mobility?"Mobility":"Everyday fitness";
        var plan=create(member,author,PlanType.WORKOUT,focus+" · "+days+" days",
            "A general starting point. Review technique and equipment with your coach. Work at an easy pace and stop if anything feels uncomfortable.");
        for(int i=0;i<days;i++) {
            var day=schedule.get(i);
            boolean easy=i==3 || (i==1 && days==3 && !strength);
            exercise(plan,day,"Warm-up","Easy walk",1,"5 min");
            if(!easy) {
                exercise(plan,day,"Lower body","Chair sit-to-stand",sets,"6–8");
                exercise(plan,day,"Upper body","Wall push-up",sets,"6–8");
                exercise(plan,day,"Back","Light seated row",sets,"6–8");
            }
            if(mobility || easy) exercise(plan,day,"Mobility","Gentle shoulder circles",1,"5 each way");
            exercise(plan,day,"Finish","Relaxed walk",1,strength?"5 min":sets==1?"8 min":"12 min");
        }
        plans.save(plan);
    }

    private void exercise(Plan plan,String day,String slot,String name,int sets,String reps) {
        var item=new PlanItem();
        item.setDay(day); item.setSlot(slot); item.setName(name); item.setSets(sets); item.setReps(reps);
        item.setRestSec(60); plan.getItems().add(item);
    }
}

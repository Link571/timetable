package io.github.link571.timetable.recognition;

import io.github.link571.timetable.data.model.Course;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class UpdateTest {
    private Draft row(int day, String room) {
        Draft d=new Draft();
        d.day=day; d.start=1; d.duration=2;
        d.name="高等数学"; d.teacher="张老师"; d.room=room; d.weeks="1-16周";
        return d;
    }

    @Test public void exactFirstThenOptInReplacement() {
        Draft mon=row(1,"A203"), wed=row(3,"B204");
        ImportPlan first=ImportPlan.prepare(Arrays.asList(mon,wed),18,12,Collections.emptyList());
        List<Course> old=first.additions;
        assertEquals(old.get(0).getColor(),old.get(1).getColor());
        assertEquals(0, ImportPlan.prepare(Arrays.asList(mon,wed),18,12,old).changes());
        old.get(0).setId(42);
        old.get(0).setColor(123);
        old.get(0).setNotes("带教材");
        old.get(1).setId(43);
        assertEquals(123,ImportPlan.prepare(Collections.singletonList(row(5,"A")),18,12,old)
                .additions.get(0).getColor());
        for (int day : new int[]{1,2}) {
            List<Draft> next=Arrays.asList(row(day,"A303"),wed);
            ImportPlan append=ImportPlan.prepare(next,18,12,old);
            assertEquals(day==1?1:0,append.conflicts.size());
            ImportReview review=new ImportReview(next,18,12,old,true);
            assertEquals(1,review.unchanged.size());
            assertEquals(0,review.plan().changes());
            ImportReview.Change change=review.changes.get(0);
            assertEquals(Collections.singletonList(old.get(0)),change.candidates);
            review.choose(change,old.get(0),false);
            ImportPlan plan=review.plan();
            assertEquals(1,plan.changes());
            assertTrue(plan.conflicts.isEmpty());
            Course edited=plan.updates.get(0);
            assertEquals(42,edited.getId());
            assertEquals(day,edited.getDayOfWeek());
            assertEquals(123,edited.getColor());
            assertEquals("带教材",edited.getNotes());
            assertEquals("A203",old.get(0).getClassroom());
        }
    }

    @Test public void partialAndAmbiguousRequireDecisions() {
        List<Course> old=Arrays.asList(row(1,"A").course(18),row(3,"B").course(18));
        ImportReview review=new ImportReview(Arrays.asList(row(2,"C"),row(4,"D")),18,12,old,true);
        assertEquals(2,review.changes.get(0).candidates.size());
        assertEquals(0,review.plan().changes());
        review.choose(review.changes.get(0),old.get(0),false);
        assertThrows(IllegalArgumentException.class,()->review.choose(review.changes.get(1),old.get(0),false));
        assertEquals(0,review.plan().removals.size());
        review.remove.add(old.get(1));
        assertEquals(1,review.plan().removals.size());
        review.choose(review.changes.get(1),old.get(1),false);
        assertEquals(0,review.plan().removals.size());
    }

    @Test public void bottomBarDoesNotCreateExtraClassesOrHideAdjacentEveningLessons() {
        Grid grid=new Grid();
        grid.cols=Grid.edges(0,1000,5);
        grid.rows=Grid.edges(0,1200,12);
        List<Grid.Word> words=Arrays.asList(new Grid.Word("晚修",500,1020,13),
                new Grid.Word("田",180,1100,14),new Grid.Word("谍表",180,1130,13),
                new Grid.Word("课程",500,1130,13),new Grid.Word("设置",820,1130,13),
                new Grid.Word("物理",300,1100,13),new Grid.Word("B305",300,1130,13));
        List<Draft> parsed=grid.parse(words,null);
        assertEquals(1,parsed.size());
        assertEquals("物理",parsed.get(0).name);
        assertEquals(2,parsed.get(0).day);
    }

    @Test public void mixedParityAndAmbiguousInput() {
        assertEquals(Arrays.asList(1,3,5,7),Draft.parseWeeks("1-4,5-8单周",8));
        assertEquals(Arrays.asList(1,2,3,4,5,7),Draft.parseWeeks("1-4周,5-8单周",8));
        for (String text:Arrays.asList("1-5周 9-11周","1-54周","1,,3周")) {
            Draft d=new Draft();
            d.read("数学\nA203\n"+text);
            assertTrue(text,d.uncertain || d.weeks.isEmpty());
        }
    }

    @Test public void bothTextPaths() {
        String[][] examples={
            {"1-6周","123456"},{"第1到第6周","123456"},{"1-6(周)","123456"},
            {"１～６周","123456"},{"1至6周(单)","135"},{"1—6周（双）","246"},
            {"1-6周（单周）","135"},{"1-6(双周)","246"},{"1-6单周","135"},
            {"1-6双周","246"},{"单周","135"},{"双周","246"},{"每周","123456"},
            {"全周","123456"},{"第1、3、5周","135"},{"第1周，第4周","14"},
            {"周次：第2周","2"},{"1-2周,5-6周","1256"},{"1-4单周,5-6双周","136"},
            {"第1～2、4至6周","12456"}
        };
        for (String[] example : examples) {
            Draft free=new Draft();
            free.read("高等数学\nA203\n"+example[0]);
            Grid grid=new Grid();
            grid.cols=new int[]{0,200}; grid.rows=new int[]{0,180}; grid.stride=2;
            List<Grid.Word> words=Arrays.asList(new Grid.Word("高等数学",100,25,14),
                    new Grid.Word("A203",100,50,14),new Grid.Word(example[0],100,75,14));
            Draft cell=CellParser.parse(grid,words).get(0);
            for (Draft d:Arrays.asList(free,cell)) {
                StringBuilder actual=new StringBuilder();
                for(int w:Draft.parseWeeks(d.weeks,6)) actual.append(w);
                assertEquals(example[0]+" -> "+d.weeks,example[1],actual.toString());
            }
        }
    }
}

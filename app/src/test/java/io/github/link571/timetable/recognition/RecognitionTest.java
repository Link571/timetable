package io.github.link571.timetable.recognition;

import io.github.link571.timetable.data.model.Course;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RecognitionTest {
    @Test public void weekFormatsAndBounds() {
        assertEquals(Arrays.asList(1,3,5), Draft.parseWeeks("第1至6周（单）",6));
        assertEquals(Arrays.asList(2,4,6), Draft.parseWeeks("1~6双周",6));
        assertEquals(Arrays.asList(1,2,4,5), Draft.parseWeeks("1-2周，4-5周",6));
        assertEquals(Arrays.asList(1,2,3), Draft.parseWeeks("每周",3));
        for(String bad:Arrays.asList("", "0","5-2","1-19","1,,3","1-2,","1.5","周"))
            assertTrue(bad,Draft.parseWeeks(bad,18).isEmpty());
    }

    private Draft course(String weeks) {
        Draft d=new Draft();
        d.day=1;d.start=3;d.duration=2;
        d.read("计算机组成原理\n教师：张三\n教室：A203\n"+weeks);
        return d;
    }

    @Test public void fieldsAndExplicitPeriod() {
        Draft d=course("第1-16周(单)\n第1-2节");
        assertEquals("张三",d.teacher);
        assertEquals("计算机组成原理",d.name);
        assertEquals("A203",d.room);
        assertEquals(1,d.start);
        assertEquals(2,d.duration);
        assertEquals(8,d.course(16).getWeekPattern().size());
        assertEquals("",d.problem(16,12));
        assertFalse(d.problem(12,12).isEmpty());
        assertFalse(d.problem(16,1).isEmpty());
    }

    @Test public void missingWeeksNeverBecomeAllWeeks() {
        Draft d=course("");
        assertFalse(d.problem(18,12).isEmpty());
        assertThrows(IllegalArgumentException.class,()->ImportPlan.prepare(
                Collections.singletonList(d),18,12,Collections.emptyList()));
    }

    @Test public void duplicatesAndOverlapsRespectWeekParity() {
        Draft a=course("1-16单周"), b=course("双周"), c=course("3,5周");
        c.start=4;
        List<Course> old=Collections.singletonList(a.course(16));
        ImportPlan result=ImportPlan.prepare(Arrays.asList(a,b,b,c),16,12,old);
        assertEquals(2,result.duplicates);
        assertEquals(2,result.additions.size());
        assertEquals(1,result.conflicts.size());
        c.selected=false;
        assertTrue(ImportPlan.prepare(Arrays.asList(a,b,c),16,12,old).conflicts.isEmpty());
    }

    @Test public void sevenColumnsAndMissingRowDigit() {
        List<Grid.Word> words=new ArrayList<>();
        for(int i=0;i<7;i++) words.add(new Grid.Word("周"+"一二三四五六日".charAt(i),150+i*100,40,20));
        words.add(new Grid.Word("1",40,150,20));
        words.add(new Grid.Word("3",40,350,20));
        words.add(new Grid.Word("大学物理",750,225,18));
        words.add(new Grid.Word("A203",750,253,18));
        Grid g=Grid.detect(words,800,400,12);
        assertEquals(8,g.cols.length);
        Draft d=g.parse(words,null).get(0);
        assertEquals(7,d.day);
        assertEquals(2,d.start);
        assertEquals("大学物理",d.name);
        assertEquals("A203",d.room);
    }

    @Test public void twoWeekPatternsInOneSlot() {
        Grid g=new Grid();
        g.cols=new int[]{0,200};
        g.rows=new int[]{0,300};
        List<Grid.Word> words=new ArrayList<>();
        int y=20;
        for(String s:new String[]{"数学","A203","1-16周(单)","物理","B401","1-16周(双)"}) {
            words.add(new Grid.Word(s,100,y,20));
            y+=30;
        }
        List<Draft> courses=g.parse(words,null);
        assertEquals(2,courses.size());
        assertEquals("物理",courses.get(1).name);
        assertFalse(ImportPlan.overlap(courses.get(0).course(16),courses.get(1).course(16)));
    }
}

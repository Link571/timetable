package io.github.link571.timetable.recognition;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class PrintedTableTest {
    private Grid table() {
        Grid g=new Grid();
        g.cells=true;
        g.cols=Grid.edges(0,700,7);
        g.rows=new int[]{0,150,300,660,830};
        g.stride=2;
        g.sundayFirst=true;
        return g;
    }

    private void cell(List<Grid.Word> words,int x,int y,String... lines) {
        for(String line:lines){
            words.add(new Grid.Word(line,x,y,13));
            y+=25;
        }
    }

    @Test public void sundayFirstAndTwoCoursesInOneTallCell() {
        Grid grid=table().copy();
        List<Grid.Word> words=new ArrayList<>();
        cell(words,450,320,"材料力学","王明副教授","1-11(双周)[05-06","节]","理科楼A-404");
        cell(words,450,505,"城市交通","与规划","李华讲师","1-10(单周)[05-06","节]","理科楼D-104");
        cell(words,50,20,"基础物理","陈老师","1-12(周)[01-02节]","实验楼E-102");
        List<Draft> drafts=grid.parse(words,null);
        assertEquals(3,drafts.size());
        Draft sunday=drafts.get(0),a=drafts.get(1),b=drafts.get(2);
        assertEquals(7,sunday.day);
        assertEquals(12,sunday.course(18).getWeekPattern().size());
        assertEquals(4,a.day);
        assertEquals(4,b.day);
        assertEquals(5,a.start);
        assertEquals(2,b.duration);
        assertEquals("王明",a.teacher);
        assertEquals("城市交通与规划",b.name);
        assertEquals("理科楼D-104",b.room);
        assertEquals(Arrays.asList(2,4,6,8,10),a.course(18).getWeekPattern());
        assertEquals(Arrays.asList(1,3,5,7,9),b.course(18).getWeekPattern());
        assertFalse(ImportPlan.overlap(a.course(18),b.course(18)));
    }

    @Test public void parenthesesAndSharedTeacherRoomLine() {
        List<Grid.Word> words=new ArrayList<>();
        cell(words,150,18,"经济学","7号楼401（王明）","第1-15周");
        cell(words,250,18,"市场营销","李华 教204");
        cell(words,350,18,"大学英语","机自2201班","王明(4-19单周)","B-308");
        cell(words,450,18,"课程·A","A·老师","B2-305","[8-16周]");
        List<Draft> result=table().parse(words,null);
        assertEquals(4,result.size());
        assertEquals("7号楼401",result.get(0).room);
        assertEquals("王明",result.get(0).teacher);
        assertEquals("市场营销",result.get(1).name);
        assertEquals("李华",result.get(1).teacher);
        assertEquals("",result.get(1).weeks);
        assertEquals("大学英语",result.get(2).name);
        assertEquals(8,result.get(2).course(19).getWeekPattern().size());
        assertEquals("课程A",result.get(3).name);
        assertEquals(9,result.get(3).course(19).getWeekPattern().size());
    }
}

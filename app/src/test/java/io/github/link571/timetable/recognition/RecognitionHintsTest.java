package io.github.link571.timetable.recognition;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RecognitionHintsTest {
    private Draft row(String name,String room,String teacher) {
        Draft d=new Draft();
        d.name=name;
        d.room=room;
        d.teacher=teacher;
        return d;
    }

    @Test public void offersSimilarFieldsWithoutChangingDistinctClasses() {
        Draft a=row("线性代数","A301","王明");
        Draft b=row("线性代教","A301","王明");
        Draft c=row("线性代数","A303","王朋");
        Draft other=row("大学英语","A302","陈明");
        a.teacherOptions.add("王铭");
        RecognitionHints.collect(Arrays.asList(a,b,c,other));
        assertTrue(b.nameOptions.contains(a.name));
        assertEquals("线性代教",b.name);
        assertTrue(c.teacherOptions.contains("王铭"));
        assertEquals("王朋",c.teacher);
        assertTrue(c.roomOptions.contains("A301"));
        assertFalse(c.roomOptions.contains("A302"));
        assertEquals("A303",c.room);
        assertEquals("",RecognitionHints.disputes(other));
    }

    @Test public void addressRereadNeverOverridesOriginal() {
        Grid.Word first=new Grid.Word("|3号楼301（刘）",60,50,12);
        for(String text:Arrays.asList("3号楼302(刘明)","3号楼301(刘明)")) {
            Grid.Word result=CellParser.addressCandidate(first,text);
            assertEquals(first.text,result.text);
            assertTrue(result.uncertain);
            assertTrue(result.alternatives.contains("3号楼301(刘)"));
            assertTrue(result.alternatives.contains(text));
        }
    }

    @Test public void teacherSyncExcludesConfirmedSkippedOrDifferentTeachers() {
        Draft a=row("物理","B301","李红");
        Draft b=row("物理","B302","李红");
        Draft c=row("物理","B303","李红");
        Draft d=row("物理","B304","李红");
        c.checked=true;
        d.selected=false;
        assertEquals(Collections.singletonList(b),RecognitionHints.related(Arrays.asList(
                a,b,c,d,row("物理","B301","李宏"),row("数学","B302","李红")),a));
    }
}

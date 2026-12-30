package io.github.link571.timetable.recognition;

import java.util.*;

final class RecognitionHints {
    private RecognitionHints() {}

    private static boolean oneDifference(String a,String b) {
        if(a.length()!=b.length() || a.length()<3) return false;
        int count=0;
        for(int i=0;i<a.length();i++) if(a.charAt(i)!=b.charAt(i)) count++;
        return count==1;
    }

    static void collect(List<Draft> rows) {
        Map<Draft,Set<String>> readings=new IdentityHashMap<>();
        for(Draft d:rows) readings.put(d,new LinkedHashSet<>(d.teacherOptions));
        for(Draft d:rows) {
            if(d.teacher.length()==1 && Character.isIdeographic(d.teacher.charAt(0))) d.uncertain=true;
            for(Draft other:rows) {
                if(other==d || d.name.isEmpty()) continue;
                boolean sameRoom=!d.room.isEmpty() && d.room.equals(other.room);
                boolean sameTeacher=!d.teacher.isEmpty() && d.teacher.equals(other.teacher);
                if((sameRoom || sameTeacher) && oneDifference(d.name,other.name))
                    d.nameOptions.add(other.name);
                if(!d.name.equals(other.name)) continue;
                if(!other.teacher.isEmpty() && (!d.teacher.isEmpty() || sameRoom))
                    d.teacherOptions.add(other.teacher);
                if(!d.teacher.isEmpty() && !other.teacher.isEmpty() && d.teacher.charAt(0)==other.teacher.charAt(0))
                    d.teacherOptions.addAll(readings.get(other));
                if(oneDifference(d.room,other.room) && (sameTeacher || (!d.teacher.isEmpty()
                        && !other.teacher.isEmpty() && d.teacher.charAt(0)==other.teacher.charAt(0))))
                    d.roomOptions.add(other.room);
            }
            d.nameOptions.add(d.name);
            d.teacherOptions.add(d.teacher);
            d.roomOptions.add(d.room);
            d.uncertain|=!disputes(d).isEmpty();
        }
    }

    static String disputes(Draft d) {
        List<String> fields=new ArrayList<>();
        if(d.nameOptions.size()>1) fields.add("课程名");
        if(d.roomOptions.size()>1) fields.add("地点");
        if(d.teacherOptions.size()>1) fields.add("教师");
        return String.join("、",fields);
    }

    static List<Draft> related(List<Draft> rows,Draft source) {
        List<Draft> matches=new ArrayList<>();
        if(!source.name.isEmpty()) for(Draft d:rows)
            if(d!=source && d.selected && !d.checked && source.name.equals(d.name)
                    && source.teacher.equals(d.teacher)) matches.add(d);
        return matches;
    }
}

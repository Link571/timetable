package io.github.link571.timetable.recognition;

import java.util.*;
import java.util.regex.*;

/** A printed cell may contain multiple occurrences separated by rules or blank space. */
final class CellParser {
    private static final Pattern WEEK = Draft.WEEK;
    private static final Pattern BRACKET=Pattern.compile("^[\\[【]?(\\d{1,2}|B)-(\\d{1,2})[周J/]?[])】]$");
    private static final Pattern TEACHER=Pattern.compile("^(.+?)[·.\\-]?(?:副?[教敦數数救]授|副?讲师|助教|[老者]师)$");
    private static final Pattern ROOM=Pattern.compile("^(.+?(?:楼|模|栋|区|室|馆|场|教|[a-zA-Z])[-\\d]*\\d{2,4})\\(([^)]+)\\)?$");
    private static final Pattern SHORT=Pattern.compile("^([\\p{IsHan}]{2,4})(教\\d{3,4})$");
    private static final Pattern RANGE=Pattern.compile("^([^()\\d]*)\\(?(\\d{1,2})-(\\d{1,2})([单双]?)[NnW周]?\\)?$");

    static Grid.Word addressCandidate(Grid.Word original,String reading) {
        Matcher first=addressLine(original.text), next=addressLine(reading);
        if(!first.matches() || !next.matches() || first.group().equals(next.group())) return original;
        Grid.Word result=new Grid.Word(original.text,original.x,original.y,original.h,true);
        result.alternatives=Arrays.asList(first.group(),next.group());
        return result;
    }

    static Matcher addressLine(String s) {
        return ROOM.matcher(s.replaceAll("[\\s|]","").replace('（','(').replace('）',')'));
    }

    static List<Draft> parse(Grid grid,List<Grid.Word> words) {
        List<Draft> result=new ArrayList<>();
        for(int c=0;c<grid.cols.length-1;c++) for(int r=0;r<grid.rows.length-1;r++) {
            int left=grid.cols[c],right=grid.cols[c+1],top=grid.rows[r],bottom=grid.rows[r+1];
            List<Grid.Word> pieces=new ArrayList<>();
            for(Grid.Word w:words) if(w.x>=left && w.x<right && w.y>=top && w.y<bottom) pieces.add(w);
            pieces.sort(Comparator.comparingInt(w->w.y));
            int firstDraft=result.size();
            List<String> lines=new ArrayList<>();
            int prev=top, first=top;
            for(int i=0;i<pieces.size();) {
                Grid.Word w=pieces.get(i);
                int end=i+1;
                while(end<pieces.size() && pieces.get(end).y-w.y<=Math.max(2,w.h/3)) end++;
                pieces.subList(i,end).sort(Comparator.comparingInt(p->p.x));
                StringBuilder buf=new StringBuilder();
                while(i<end) buf.append(pieces.get(i++).text);
                String s=Draft.normalize(buf.toString()).replaceAll("[\\s|]","").replace('（','(').replace('）',')')
                        .replaceAll("[—–－]","-").replaceAll("[*\"“”]+$","");
                if(s.isEmpty() || s.matches("[-_.·]+|节+[]1】]?|午休|晚休")) continue;
                if(lines.size()>=3 && (!isMetadata(s) && w.y-prev>Math.max(3*w.h,(bottom-top)/8)
                        || (isRoom(lines.get(lines.size()-1)) && containsWeek(lines) && !isMetadata(s)))) {
                    int mid=(prev+w.y)/2;
                    emit(result,grid,c,r,first,mid,lines);
                    lines.clear();
                    first=mid;
                }
                lines.add(s);
                prev=w.y;
            }
            if(!lines.isEmpty()) emit(result,grid,c,r,first,bottom,lines);
            for(int i=firstDraft;i<result.size();i++) {
                Draft d=result.get(i);
                for(Grid.Word p:pieces) if(p.y>=d.top && p.y<d.bottom) {
                    d.uncertain|=p.uncertain || p.h<11;
                    for(String s:p.alternatives) {
                        Matcher match=TEACHER.matcher(s);
                        if(match.matches()) d.teacherOptions.add(match.group(1));
                        else if((match=addressLine(s)).matches()) {
                            d.roomOptions.add(match.group(1));
                            d.teacherOptions.add(match.group(2));
                        } else if(!s.equals(p.text) && d.name.contains(p.text)) {
                            d.nameOptions.add(d.name.replace(p.text,s));
                        }
                    }
                }
            }
        }
        reconcileRooms(result);
        Map<String,Integer> frequency=new HashMap<>();
        for(Draft d:result) frequency.merge(d.name,1,Integer::sum);
        for(Draft d:result) {
            if(d.name.length()<4 || frequency.getOrDefault(d.name,0)!=1) continue;
            for(Draft other:result) {
                if(other.name.length()!=d.name.length() || frequency.getOrDefault(other.name,0)<2
                        || d.teacher.isEmpty() || !other.teacher.startsWith(d.teacher.substring(0,1))) continue;
                int diff=0;
                for(int i=0;i<d.name.length();i++) if(d.name.charAt(i)!=other.name.charAt(i)) diff++;
                if(diff==1 && d.weeks.equals(other.weeks)) {
                    d.nameOptions.add(d.name);
                    d.name=other.name;
                    d.uncertain=true;
                    break;
                }
            }
        }
        for(Draft d:result) for(Draft other:result) {
            if(d==other || d.teacher.isEmpty() || !d.teacher.equals(other.teacher)) continue;
            // Recover a clipped title only when its distinctive fragment and instructor agree.
            if(d.name.startsWith("与") && d.name.length()>=3 && other.name.length()>d.name.length()
                    && other.name.contains(d.name.substring(0,d.name.length()-1))) {
                d.nameOptions.add(d.name);
                d.name=other.name;
                d.uncertain=true;
            }
        }
        RecognitionHints.collect(result);
        return result;
    }

    // A repeated building prefix can disambiguate one misread glyph. Keep
    // the actual room identifier and original recognition available for review.
    private static void reconcileRooms(List<Draft> courses) {
        Pattern address=Pattern.compile("^([\\u4e00-\\u9fff]{3,})([A-Za-z]-?\\d{3,4})$");
        Map<String,Integer> count=new HashMap<>();
        for(Draft d:courses) {
            Matcher m=address.matcher(d.room);
            if(m.matches()) count.merge(m.group(1),1,Integer::sum);
        }
        for(Draft d:courses) {
            Matcher m=address.matcher(d.room);
            if(!m.matches()) continue;
            String prefix=m.group(1);
            for(String candidate:count.keySet()) {
                if(candidate.length()!=prefix.length() || count.get(candidate)<3*count.get(prefix)) continue;
                int diff=0;
                for(int i=0;i<prefix.length();i++) if(prefix.charAt(i)!=candidate.charAt(i)) diff++;
                if(diff==1) {
                    d.roomOptions.add(d.room);
                    d.room=candidate+m.group(2);
                    d.uncertain=true;
                    break;
                }
            }
        }
    }

    private static boolean containsWeek(List<String> lines) {
        for(String s:lines) if(WEEK.matcher(s).find()) return true;
        return false;
    }

    private static boolean isRoom(String s) {
        return s.matches(".*(?:楼|教室|操场|体育馆|机房|[A-Za-z]-?\\d{3,4}$).*") || s.matches(".*\\d{3,4}$");
    }

    private static boolean isMetadata(String s) {
        return s.contains("周") || s.contains("节") || TEACHER.matcher(s).matches() || isRoom(s);
    }

    private static void emit(List<Draft> out,Grid grid,int col,int row,int top,int bottom,List<String> lines) {
        Draft d=new Draft();
        d.day=grid.day(col);
        d.start=row*grid.stride+1; d.duration=grid.stride;
        d.left=grid.cols[col]; d.right=grid.cols[col+1]; d.top=top; d.bottom=bottom;
        StringBuilder raw=new StringBuilder();
        for(String line:lines) {
            if(raw.length()>0) raw.append('\n');
            raw.append(line);
        }
        d.raw=raw.toString();
        d.uncertain=grid.inferred;
        boolean classRow=false;
        List<String> titles=new ArrayList<>();
        for(String s:lines) {
            s=s.replace('計','计').replace('數','数').replace('輪','输').replace('輸','输')
                    .replaceFirst("^([\\[【])B-","$18-");
            Matcher m;
            if(s.matches(".{0,6}\\d{4}班|.{1,3}\\d{4}[班月出H」]?") && !s.matches("[A-Za-z]-?\\d+")) {
                classRow=true;continue;
            }
            if((m=TEACHER.matcher(s)).matches()) { d.teacher=m.group(1); continue; }
            if((m=SHORT.matcher(s)).matches()) {d.teacher=m.group(1); d.room=m.group(2); continue;}
            if((m=ROOM.matcher(s)).matches()) {d.room=m.group(1).replace("号模","号楼");d.teacher=m.group(2);continue;}
            if((m=WEEK.matcher(s)).find() && (m.start()==0 || !Character.isDigit(s.charAt(m.start()-1)))) {
                String before=s.substring(0,m.start()).replaceAll("[\\[【(]+$","");
                if(!before.isEmpty() && !before.equals("第")) d.teacher=before;
                d.acceptWeeks(m.group());
                String tail=s.substring(m.end());
                if (WEEK.matcher(tail).find()) d.acceptWeeks("");
                Matcher p=Pattern.compile("(\\d{1,2})-(\\d{1,2})").matcher(tail);
                if(p.find()) {
                    int start=Integer.parseInt(p.group(1)),last=Integer.parseInt(p.group(2));
                    if(start>=1 && last>=start && last<=30) {
                        d.uncertain|=start!=d.start || last-start+1!=d.duration;
                        d.start=start;d.duration=last-start+1;
                    }
                }
                continue;
            }
            if((m=BRACKET.matcher(s)).matches()) {
                d.acceptWeeks(m.group(1).replace('B','8')+"-"+m.group(2)+"周");
                d.uncertain=true;continue;
            }
            if((classRow || s.contains("(")) && (m=RANGE.matcher(s)).matches()) {
                d.teacher=m.group(1); d.acceptWeeks(m.group(2)+"-"+m.group(3)+m.group(4)+"周");
                d.uncertain=true;continue;
            }
            if(isRoom(s)) {d.room=s.replaceAll("(号)模(?=\\d)","$1楼");continue;}
            if(s.matches(".*\\d+-\\d+.*|.*[\\[】].*|.*\\d+周.*|[()0-9.]+")) {d.uncertain=true;continue;}
            titles.add(s);
        }
        if(d.teacher.isEmpty() && titles.size()>1 && !classRow && titles.get(titles.size()-1).matches("[\\p{IsHan}]{2,3}")) {
            d.teacher=titles.remove(titles.size()-1);
            d.uncertain=true;
        }
        StringBuilder title=new StringBuilder();
        for(String part:titles) title.append(part);
        d.name=title.toString().replaceFirst("^课程[·:：-]","课程");
        if(classRow) {
            d.uncertain=true;
            d.name=d.name.replaceAll("[(く][^\\p{IsHan}]{0,3}$","");
        }
        if(!d.weeks.isEmpty() && Draft.parseWeeks(d.weeks,52).isEmpty()) {
            d.uncertain=true;
            d.weeks="";
        }
        if(!d.name.isEmpty() || !d.room.isEmpty() || !d.weeks.isEmpty()) out.add(d);
    }
}

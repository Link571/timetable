package io.github.link571.timetable.recognition;

import android.graphics.Bitmap;
import java.util.*;
import java.util.regex.*;

/** Geometry of ruled schedules. All coordinates remain in the source bitmap. */
final class PrintedTable {
    final int[] columns;
    final List<Integer> horizontal;

    PrintedTable(Bitmap image) {
        int w=image.getWidth(), h=image.getHeight();
        int[] vx=new int[w], hy=new int[h], line=new int[w], above=new int[w], previous=new int[w];
        for(int y=0;y<h;y++) {
            image.getPixels(line,0,w,0,y,w,1);
            for(int x=0;x<w;x++) {
                if(x>=2 && edge(line[x],line[x-2])) vx[x-1]++;
                if(y>=2 && edge(line[x],above[x])) hy[y-1]++;
            }
            int[] temp=above; above=previous; previous=line; line=temp;
        }
        columns=findColumns(peaks(vx,h),w);
        horizontal=peaks(hy,w);
    }

    private static boolean edge(int a,int b) {
        return Math.abs((a&255)-(b&255))+Math.abs(((a>>8)&255)-((b>>8)&255))
                +Math.abs(((a>>16)&255)-((b>>16)&255))>28;
    }

    private static List<Integer> peaks(int[] counts,int length) {
        List<Integer> out=new ArrayList<>();
        int first=-1,last=-1;
        for(int i=0;i<counts.length;i++) if(counts[i]>length*.45) {
            if(first<0 || i-last>Math.max(4,counts.length/70)) {
                if(first>=0) out.add((first+last)/2);
                first=i;
            }
            last=i;
        }
        if(first>=0) out.add((first+last)/2);
        return out;
    }

    private static int[] findColumns(List<Integer> lines,int w) {
        for(int count:new int[]{7,5}) {
            int[] best=null;
            double cost=Double.MAX_VALUE;
            for(int k=0;k+count<lines.size();k++) {
                int[] bounds=new int[count+1];
                for(int j=0;j<=count;j++) bounds[j]=lines.get(k+j);
                double cell=(bounds[5]-bounds[0])/5.0;
                if(cell<w*.078 || cell>w*.21 || bounds[count]<w*.78) continue;
                double score=0;
                for(int j=0;j<count;j++) {
                    double ratio=(bounds[j+1]-bounds[j])/cell;
                    if(ratio<(j<5?.82:.40) || ratio>1.20) {score=Double.MAX_VALUE; break;}
                    score+=Math.abs(1-ratio);
                }
                if(score<cost) {cost=score;best=bounds;}
            }
            if(best!=null) return best;
        }
        return null;
    }

    private static final Pattern PAIR=Pattern.compile("^(0[13579]|1[13579]|2[13579])[-~]?(0[2468]|[123][02468])$");
    private static int period(String text) {
        String s=text.replaceAll("[第节\\s]","");
        if(s.matches("[1-9]|[12]\\d|30")) return Integer.parseInt(s);
        return s.length()==1 ? "〇一二三四五六七八九十".indexOf(s) : -1;
    }

    void apply(Grid g,List<Grid.Word> words,int width,int height) {
        int header=-1;
        if(columns!=null) g.cols=columns.clone();
        for(Grid.Word w:words) {
            int day=Grid.weekday(w.text.replace("|",""));
            if(day==0 || w.y>height*.45 || w.x<g.cols[0]) continue;
            if(header<0) header=w.y;
            if(Math.abs(w.y-header)>Math.max(w.h,12)) continue;
            if(day==7 && w.x<g.cols[1]) g.sundayFirst=true;
        }
        if(header<0 && columns!=null && horizontal.size()>2 &&
                words.stream().filter(w->w.x<columns[0] && PAIR.matcher(w.text).matches()).count()>=2) {
            header=(horizontal.get(0)+horizontal.get(1))/2;
        }
        if(header<0) return;
        int maxPeriod=0, paired=0, large=0;
        List<Integer> timeSlots=new ArrayList<>();
        for(Grid.Word w:words) {
            if(w.x>=g.cols[0] || w.y<=header) continue;
            String s=w.text.replaceAll("[ |]","");
            if(s.contains("大节")) large++;
            if(PAIR.matcher(s).matches()) paired++;
            maxPeriod=Math.max(maxPeriod,period(s));
            if(s.matches("\\d{1,2}[:：]\\d{2}[-–~]\\d{1,2}[:：]\\d{2}")) timeSlots.add(w.y);
        }
        if(columns==null || (timeSlots.size()>=3 && maxPeriod==2*timeSlots.size())) {
            // Paired time ranges next to numbered single periods on coloured card layouts.
            if(timeSlots.size()>=3 && maxPeriod==2*timeSlots.size() && maxPeriod<=30) {
                int n=timeSlots.size();
                int step=(timeSlots.get(n-1)-timeSlots.get(0))/(n-1);
                if(step<=5) return;
                g.rows=new int[n+1];
                g.rows[0]=Math.max(header,timeSlots.get(0)-step/2);
                for(int i=1;i<n;i++) g.rows[i]=(timeSlots.get(i-1)+timeSlots.get(i))/2;
                g.rows[n]=Math.min(height,timeSlots.get(n-1)+step/2);
                g.stride=2; g.inferred=false; g.cells=true;
            }
            return;
        }
        List<Integer> lines=new ArrayList<>();
        for(int y:horizontal) if(y>header) {
            if(!lines.isEmpty() && y-lines.get(lines.size()-1)<height/32) {
                if(lines.size()==1) lines.set(0,y);
                continue;
            }
            lines.add(y);
        }
        if(lines.size()<3 || lines.size()>31) return;
        int n=lines.size()-1;
        while(n>=3 && lines.get(n)-lines.get(n-1)<(lines.get(n-1)-lines.get(0))/(n-1)*.5) {
            lines.remove(n--);
        }
        if(n<2 || lines.get(n)-lines.get(0)<height*.45) return;
        g.stride=n<=15 && (large>=2 || paired>=2 || maxPeriod==2*n || timeSlots.size()==2*n)?2:1;
        g.rows=lines.stream().mapToInt(Integer::intValue).toArray();
        g.cells=true;
        g.inferred=large==0 && paired==0 && maxPeriod==0 && timeSlots.isEmpty();
    }
}

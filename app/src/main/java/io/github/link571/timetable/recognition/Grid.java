package io.github.link571.timetable.recognition;

import java.util.*;
import java.util.regex.*;

final class Grid {
    static class Word {
        final String text;
        final int x, y, h;
        final boolean uncertain;
        List<String> alternatives=Collections.emptyList();
        Word(String text, int x, int y, int h) { this(text,x,y,h,false); }
        Word(String text,int x,int y,int h,boolean uncertain) {
            this.uncertain=uncertain;
            this.text = text.trim(); this.x = x; this.y = y; this.h = h;
        }
    }
    int[] cols, rows;
    boolean inferred, sundayFirst, cells;
    int stride=1;
    private static final Pattern LABEL = Pattern.compile("^第?0?([1-9]|[12]\\d|30)(?:[-~、](\\d{1,2}))?节?$");
    private static final String[] EN = {"mon","tue","wed","thu","fri","sat","sun"};

    static int[] edges(int lo, int hi, int count) {
        int[] result = new int[count+1];
        for (int i=0; i<=count; i++) result[i] = lo + (hi-lo)*i/count;
        return result;
    }

    static int weekday(String text) {
        String t = text.toLowerCase(Locale.ROOT).replaceAll("\\s","").replaceFirst("^(星期|礼拜|周)","")
                .replace('天','日');
        if (t.length()==1) return "一二三四五六日".indexOf(t)+1;
        for (int i=0;i<7;i++) if (t.startsWith(EN[i])) return i+1;
        return 0;
    }

    static Grid detect(List<Word> words, int width, int height, int periods) {
        Grid g = new Grid();
        int header = 0, left = width/10, right = width, count = 5;
        int best = 0;
        List<Word> headers=new ArrayList<>();
        for(Word w:words) if(weekday(w.text)>0 && headers.size()<50) headers.add(w);
        for (Word first : headers) {
            int a = weekday(first.text);
            if (a==0) continue;
            for (Word last : headers) {
                int b = weekday(last.text);
                if (b-a < 2 || Math.abs(first.y-last.y)>Math.max(first.h,last.h)) continue;
                double step = (double)(last.x-first.x)/(b-a);
                if (step < width/13.0 || step > width/4.3) continue;
                int n = b>5 || first.x+(6-a)*step < width*.95 ? 7 : 5;
                int l = (int)(first.x-(a-.5)*step);
                if (l < -width*.04 || l+step*n > width*1.1) continue;
                int score = b-a;
                if (score > best) {
                    best=score; header=(first.y+last.y)/2;
                    left=Math.max(0,l); right=Math.min(width,(int)(l+step*n)); count=n;
                }
            }
        }
        g.cols=edges(left,right,count);
        TreeMap<Integer,Integer> labels=new TreeMap<>();
        for (Word word : words) {
            if (word.x>left+width/60 || word.y<=header) continue;
            Matcher m=LABEL.matcher(word.text.replace(" ",""));
            if (!m.matches()) continue;
            int p=Integer.parseInt(m.group(1));
            int end=m.group(2)==null ? p : Integer.parseInt(m.group(2));
            if (end<p || end>30 || end-p>3 || (p>1 && labels.isEmpty() && p>4)) continue;
            if (!labels.isEmpty() && (p<=labels.lastKey() || p>labels.lastKey()+4)) continue;
            int gap=labels.isEmpty() ? (height-header)/periods : (word.y-labels.lastEntry().getValue())/(p-labels.lastKey());
            if (gap < 4) continue;
            for(int i=p;i<=end;i++) labels.put(i,word.y+(2*i-p-end)*gap/2);
        }
        // Time captions can recover digits missed on low-contrast sidebars.
        List<Integer> clocks=new ArrayList<>();
        for(Word word:words) if(word.x<=left && word.y>header && word.text.matches("\\d{1,2}[:：]\\d{2}"))
            clocks.add(word.y);
        if(clocks.size()>=3 && clocks.size()<=30 && clocks.size()>=labels.size()
                && (labels.isEmpty() || (labels.lastKey()<=clocks.size() && labels.containsKey(1) &&
                Math.abs(clocks.get(0)-labels.get(1))<(clocks.get(1)-clocks.get(0))/2))) {
            int offset=labels.isEmpty()?0:(clocks.get(0)-labels.get(1))/2;
            for(int i=0;i<clocks.size();i++) labels.put(i+1,clocks.get(i)-offset);
        }
        g.inferred = best==0 || labels.size()<2;
        if(labels.size()<2) {
            g.rows=edges(Math.min(height/2,header+height/25),height,periods);
            return g;
        }
        int n=labels.lastKey();
        int step=(labels.get(n)-labels.get(labels.firstKey()))/(n-labels.firstKey());
        int[] center=new int[n+1];
        for(int i=1;i<=n;i++) {
            int high=labels.ceilingKey(i);
            Integer low=labels.floorKey(i);
            center[i]=low==null ? labels.get(high)-(high-i)*step :
                    high==i ? labels.get(i) : labels.get(low)+(labels.get(high)-labels.get(low))*(i-low)/(high-low);
        }
        boolean valid=true;
        for(int i=2;i<=n;i++) if(center[i]-center[i-1]<4) valid=false;
        if (!valid || center[1]<=header || step<5 || center[n]>=height) {
            g.rows=edges(Math.min(header,height/2),height,periods);
            g.inferred=true;
            return g;
        }
        g.rows=new int[n+1];
        g.rows[0]=Math.max(header,center[1]-step/2);
        for(int i=1;i<n;i++) g.rows[i]=(center[i]+center[i+1])/2;
        g.rows[n]=Math.min(height,center[n]+step/2);
        return g;
    }

    interface Pixels { int at(int x, int y); }

    // Sample the inner sides of a card, away from centered text and rounded corners.
    private int shade(Pixels pixels, int col, int y) {
        int[] samples = new int[9];
        for (int i=0;i<9;i++) {
            int x = cols[col]+(cols[col+1]-cols[col])*(10+i*10)/100;
            samples[i]=pixels.at(x,y);
        }
        Arrays.sort(samples);
        return samples[4];
    }

    private static int distance(int a,int b) {
        return Math.abs((a&255)-(b&255))+Math.abs(((a>>8)&255)-((b>>8)&255))
                +Math.abs(((a>>16)&255)-((b>>16)&255));
    }

    private int[] span(Pixels pixels,int col,int row) {
        int[] result={row,row};
        if (pixels==null) return result;
        int base=shade(pixels,col,rows[row]+(rows[row+1]-rows[row])/3);
        int chroma=Math.max(Math.abs((base&255)-((base>>16)&255)), Math.abs((base&255)-((base>>8)&255)));
        if (chroma<9) return result;
        for(int direction : new int[]{-1,1}) {
            for(int r=row+direction;r>=0 && r<rows.length-1;r+=direction) {
                int h=rows[r+1]-rows[r];
                if(distance(base,shade(pixels,col,rows[r]+h/4))>25 ||
                        distance(base,shade(pixels,col,rows[r]+3*h/4))>25) break;
                int edge=rows[Math.max(r,r-direction)];
                boolean split=false;
                for(int y=Math.max(0,edge-h/5); y<Math.min(rows[rows.length-1],edge+h/5);y+=2) {
                    if(distance(base,shade(pixels,col,y))>55) { split=true; break; }
                }
                if(split) break;
                result[direction<0?0:1]=r;
            }
        }
        return result;
    }

    int day(int col) { return sundayFirst ? (col==0 ? 7 : col) : col+1; }

    Grid copy() {
        Grid g=new Grid();
        g.cols=cols.clone(); g.rows=rows.clone();
        g.cells=cells; g.inferred=inferred; g.sundayFirst=sundayFirst; g.stride=stride;
        return g;
    }

    // Only remove a bottom navigation row when two aligned tab labels are visible.
    // Keep the rest of the evening grid, including classes beside the floating bar.
    private Set<Word> navigation(List<Word> words) {
        Set<Word> controls = new HashSet<>();
        int bottom = rows[rows.length-1];
        for (Word settings : words) {
            if (settings.y < bottom*0.8 || !settings.text.matches("设置|設置")) continue;
            for (Word tab : words) {
                if (tab.x>=settings.x || Math.abs(tab.y-settings.y)>settings.h
                        || !tab.text.matches("[课課]程|[课課]表")) continue;
                int h=Math.max(tab.h,settings.h);
                for (Word w : words) {
                    if (w.x<cols[0] || settings.y-w.y>3*h || w.y>settings.y+h) continue;
                    if (Math.abs(w.x-settings.x)<2*h || Math.abs(w.x-tab.x)<2*h
                            || Math.abs(w.x-(2*tab.x-settings.x))<2*h)
                        controls.add(w);
                }
                break;
            }
        }
        return controls;
    }

    List<Draft> parse(List<Word> words, Pixels pixels) {
        if(cells) return CellParser.parse(this,words);
        Set<Word> controls = navigation(words);
        List<Draft> result=new ArrayList<>();
        for(int col=0;col<cols.length-1;col++) {
            if(Thread.currentThread().isInterrupted()) return result;
            List<Word> column=new ArrayList<>();
            for(Word w:words) if(!controls.contains(w) && w.x>=cols[col] && w.x<cols[col+1] && w.y>=rows[0] && w.y<rows[rows.length-1]
                    && !w.text.matches("午休|晚休|晚修|课间休息|\\d{1,2}[:：/]\\d{1,2}|课表|课程|设置|^[-—·]+$")) column.add(w);
            column.sort(Comparator.comparingInt(w->w.y));
            Draft draft=null;
            Word prev=null;
            StringBuilder text=new StringBuilder();
            for(Word w:column) {
                if(result.size()>200 || Thread.currentThread().isInterrupted()) return result;
                int row=0;
                while (w.y>=rows[row+1]) row++;
                int[] range=span(pixels,col,row);
                if(range[1]-range[0]>=4) range=new int[]{row,row};
                boolean sameLine=prev!=null && Math.abs(w.y-prev.y)<Math.min(w.h,prev.h)/2;
                boolean pastWeekLabel=Draft.WEEK.matcher(Draft.normalize(text.toString())).find()
                        && !Draft.WEEK.matcher(Draft.normalize(w.text)).find();
                boolean afterWeeks=pastWeekLabel
                        && !w.text.matches(".*(?:楼|室|\\d{3}|老师|教师|节|场|机房).*");
                boolean separate=draft==null || (!sameLine && afterWeeks && Draft.ROOM.matcher(text).find())
                        || (!sameLine && (w.y-prev.y>Math.max(w.h,prev.h)*2.6
                        || (w.y>=draft.bottom && pastWeekLabel
                            && !w.text.matches(".*(?:楼|室|\\d{3}|老师).*"))));
                if (separate) {
                    if(draft!=null) finish(result,draft,text.toString());
                    draft=new Draft();
                    draft.day=day(col); draft.start=range[0]+1;
                    draft.left=cols[col]; draft.right=cols[col+1]; draft.top=rows[range[0]];
                    draft.bottom=rows[range[1]+1]; draft.duration=range[1]-range[0]+1;
                    draft.uncertain=inferred || draft.duration==1;
                    text.setLength(0);
                } else {
                    if (w.y>=draft.bottom) {
                        draft.bottom=rows[range[1]+1]; draft.duration=range[1]+2-draft.start;
                        draft.uncertain=true;
                    }
                    if(!sameLine) text.append('\n');
                    else if (w.x-prev.x>2*w.h) text.append('/');
                }
                text.append(w.text);
                prev=w;
            }
            if(draft!=null) finish(result,draft,text.toString());
        }
        RecognitionHints.collect(result);
        return result;
    }

    private static void finish(List<Draft> result,Draft d,String text) {
        d.read(text);
        if (!d.name.isEmpty() || !d.room.isEmpty() || !d.weeks.isEmpty()) result.add(d);
    }
}

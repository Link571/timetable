package io.github.link571.timetable.recognition;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import java.io.*;
import java.util.*;

final class LocalOcr {
    static Bitmap load(Context context, Uri uri) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds=true;
        try(InputStream in=context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in,null,o);
        }
        if(o.outWidth<100 || o.outHeight<100) throw new IOException();
        o.inJustDecodeBounds=false;
        o.inSampleSize=1;
        while((long)(o.outWidth/o.inSampleSize)*(o.outHeight/o.inSampleSize)>6000000L ||
                Math.max(o.outWidth,o.outHeight)/o.inSampleSize>10000) o.inSampleSize*=2;
        try(InputStream in=context.getContentResolver().openInputStream(uri)) {
            Bitmap b=BitmapFactory.decodeStream(in,null,o);
            if(b==null || b.getWidth()<100 || b.getHeight()<100) throw new IOException();
            return b;
        }
    }

    static Grid layout(Bitmap image,List<Grid.Word> words,int periods) {
        Grid g=Grid.detect(words,image.getWidth(),image.getHeight(),periods);
        if(image.getWidth()>=image.getHeight()*.8) {
            new PrintedTable(image).apply(g,words,image.getWidth(),image.getHeight());
        }
        return g;
    }

    static List<Grid.Word> read(Bitmap image) throws Exception {
        int width=image.getWidth(), height=image.getHeight();
        if(width<height*.8 || width>3000 || height>2300) return recognize(image);
        PrintedTable table=new PrintedTable(image);
        if(table.columns==null) return recognize(image);
        int[] columns=table.columns;
        int cell=columns[2]-columns[1];
        int factor=Math.max(1,Math.min(4,Math.round(335f/cell)));
        // Fine ruled tables with narrow type benefit from enlargement. Already
        // legible text beside multiple time columns should keep its native size.
        if (cell<110) factor=3;
        else if (columns[0]>1.6*cell && width>1300) factor=1;
        List<Grid.Word> words=readColumns(image,columns,factor,false);
        if(cell<110) {
            // Very small print: a second scale can recover lines dropped at a tile edge.
            List<Grid.Word> supplement=readColumns(image,columns,4,false);
            for(Grid.Word w:supplement) {
                if(w.x<columns[0] || w.h<5) continue;
                boolean found=false;
                for(Grid.Word p:words) if(Math.abs(p.x-w.x)<cell/2 && Math.abs(p.y-w.y)<Math.max(5,w.h*.7)){
                    found=true;
                    break;
                }
                if(!found) words.add(new Grid.Word(w.text,w.x,w.y,w.h,true));
            }
            words.sort(Comparator.comparingInt(w->w.y));
        }
        // Small address + teacher lines often lose the last character in parentheses.
        if(cell>=110 && cell<135 && factor==3 &&
                words.stream().anyMatch(w->w.text.matches(".*号楼.*[(（].*[)）]"))) {
            refineAddresses(image,words,columns,cell);
        }
        if(words.stream().anyMatch(w->w.text.contains("大节"))) {
            List<Grid.Word> contrast=readColumns(image,columns,factor,true);
            reconcile(words,contrast,columns);
            refineTeachers(image,words,cell);
        }
        return words;
    }

    // Pack just the address lines into one strip, leaving white space between rows.
    private static void refineAddresses(Bitmap image,List<Grid.Word> words,int[] columns,int cell) throws Exception {
        List<Integer> lines=new ArrayList<>();
        for(int i=0;i<words.size();i++) if(CellParser.addressLine(words.get(i).text).matches()) lines.add(i);
        if(lines.isEmpty() || lines.size()>60) return;
        int slot=112;
        Bitmap strip=Bitmap.createBitmap(cell*4+48,slot*lines.size(),Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas=new Canvas(strip);
            canvas.drawColor(Color.WHITE);
            Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            for(int i=0;i<lines.size();i++) {
                Grid.Word w=words.get(lines.get(i));
                int col=-Arrays.binarySearch(columns,w.x)-2;
                if(col<0 || col+1>=columns.length || w.y<9 || w.y+9>image.getHeight()) continue;
                canvas.drawBitmap(image,new Rect(columns[col]+2,w.y-9,columns[col+1]-2,w.y+9),
                        new Rect(32,i*slot+20,cell*4+16,i*slot+92),paint);
            }
            for(Grid.Word w:recognize(strip)) {
                if(w.y<0 || w.y/slot>=lines.size()) continue;
                int index=lines.get(w.y/slot);
                words.set(index,CellParser.addressCandidate(words.get(index),w.text));
            }
        } finally {
            strip.recycle();
        }
    }

    private static boolean oneDifference(String a,String b) {
        if(a.length()!=b.length()) return false;
        int differences=0;
        for(int i=0;i<a.length();i++) if(a.charAt(i)!=b.charAt(i)) differences++;
        return differences==1;
    }

    private static void reconcile(List<Grid.Word> words,List<Grid.Word> contrast,int[] bounds) {
        Map<String,Integer> votes=new LinkedHashMap<>();
        for(List<Grid.Word> pass:Arrays.asList(words,contrast)) for(Grid.Word w:pass)
            votes.merge(w.text,1,Integer::sum);
        for(int i=0;i<words.size();i++) {
            Grid.Word a=words.get(i);
            if(a.x<bounds[0] || !a.text.matches("[\\u4e00-\\u9fff]{2,}")) continue;
            String best=a.text;
            Set<String> variants=new LinkedHashSet<>();
            variants.add(a.text);
            for(Grid.Word b:contrast) {
                if(Math.abs(a.y-b.y)>a.h/2 || Math.abs(a.x-b.x)>a.h || a.text.equals(b.text)
                        || !b.text.matches("[\\u4e00-\\u9fff]{2,}")) continue;
                variants.add(b.text);
                if(votes.get(b.text)>votes.get(best) || (votes.get(b.text).equals(votes.get(best))
                        && b.text.length()>=best.length() && !b.text.contains("授"))) best=b.text;
                break;
            }
            if(best.length()>=6 && !best.endsWith("授")) {
                for(String candidate:votes.keySet()) if(votes.get(candidate)>votes.get(best)
                        && oneDifference(a.text,candidate)) best=candidate;
            }
            variants.add(best);
            if(variants.size()>1) {
                Grid.Word resolved=new Grid.Word(best,a.x,a.y,a.h,true);
                resolved.alternatives=new ArrayList<>(variants);
                words.set(i,resolved);
            }
        }
    }

    // Re-read short name lines in isolation. Index by vertical slot rather
    // than result order so a missed line cannot shift the next teacher.
    private static void refineTeachers(Bitmap image,List<Grid.Word> words,int cell) throws Exception {
        List<Integer> indices=new ArrayList<>();
        for(int i=0;i<words.size();i++) if(words.get(i).text.matches(".{2,5}(?:[教敦救數]授|讲师)"))
            indices.add(i);
        if(indices.isEmpty() || indices.size()>60) return;
        List<Map<String,Integer>> readings=new ArrayList<>();
        for(int i:indices) {
            Map<String,Integer> names=new LinkedHashMap<>();
            names.put(words.get(i).text,1);
            readings.add(names);
        }
        for(int size:new int[]{32,50,56}) {
            int h=2*size;
            Bitmap strip=Bitmap.createBitmap(size*10,h*indices.size(),Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(strip);
            canvas.drawColor(Color.WHITE);
            for(int i=0;i<indices.size();i++){
                Grid.Word w=words.get(indices.get(i));
                int half=Math.max(4,Math.round(cell*.11f));
                int radius=4*half;
                if(w.x<radius || w.y<half || w.x+radius>image.getWidth() || w.y+half>image.getHeight()) continue;
                canvas.drawBitmap(image,new Rect(w.x-radius,w.y-half,w.x+radius,w.y+half),
                        new Rect(size,h*i,size*9,h*(i+1)),new Paint(Paint.FILTER_BITMAP_FLAG));
            }
            for(Grid.Word w:recognize(strip)) {
                int slot=w.y/h;
                String s=w.text.replaceAll("[ |]","").replaceAll("[敦救數]授$","教授");
                if(slot<readings.size() && s.matches(".{2,5}(?:教授|讲师)")) readings.get(slot).merge(s,1,Integer::sum);
            }
            strip.recycle();
        }
        java.nio.charset.CharsetEncoder simplified=java.nio.charset.Charset.forName("GB2312").newEncoder();
        for(int i=0;i<indices.size();i++) {
            Grid.Word old=words.get(indices.get(i));
            Map<String,Integer> variants=readings.get(i);
            if(variants.size()<2) continue;
            String best=old.text;
            int highest=0;
            for(String name:variants.keySet()) {
                int score=variants.get(name)*2+(simplified.canEncode(name)?2:0);
                if(score>highest || (score==highest && name.endsWith("授"))) {highest=score;best=name;}
            }
            Grid.Word resolved=new Grid.Word(best,old.x,old.y,old.h,true);
            resolved.alternatives=new ArrayList<>(variants.keySet());
            resolved.alternatives.addAll(old.alternatives);
            words.set(indices.get(i),resolved);
        }
    }

    private static List<Grid.Word> readColumns(Bitmap image,int[] columns,int factor,boolean enhanced) throws Exception {
        int height=image.getHeight();
        List<Grid.Word> words=new ArrayList<>();
        // Insert white gutters so adjacent cells cannot be returned as one OCR line.
        int[] edges=new int[columns.length+1];
        System.arraycopy(columns,0,edges,1,columns.length);
        int gap=64;
        int blockHeight=Math.max(250,1780/factor);
        for(int start=0;start<height;start+=blockHeight) {
            int top=Math.max(0,start-40),bottom=Math.min(height,start+blockHeight+40);
            for(int i=0;i<edges.length-1;) {
                if(Thread.interrupted()) throw new InterruptedException();
                int end=i+1;
                while(end<edges.length-1 && (edges[end+1]-edges[i])*factor+(end-i+2)*gap<1600) end++;
                int w=(edges[end]-edges[i])*factor+(end-i)*gap;
                Bitmap tile=Bitmap.createBitmap(w,(bottom-top)*factor+48,Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(tile);
                canvas.drawColor(Color.WHITE);
                Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
                for(int k=i;k<end;k++) {
                    int l=edges[k],r=edges[k+1],x=(l-edges[i])*factor+(k-i)*gap+gap/2;
                    if(r-l<=4) continue;
                    canvas.drawBitmap(image,new Rect(l+2,top,r-2,bottom),new Rect(x+2*factor,24,x+(r-l-2)*factor,tile.getHeight()-24),paint);
                }
                if(enhanced) enhance(tile);
                for(Grid.Word word:recognize(tile)) {
                    int y=top+(word.y-24)/factor;
                    if(y<start || y>=start+blockHeight || y>=height) continue;
                    for(int k=i;k<end;k++) {
                        int x=edges[i]+(word.x-(k-i)*gap-gap/2)/factor;
                        if(x>=edges[k] && x<edges[k+1]) {
                            words.add(new Grid.Word(word.text,x,y,Math.max(1,word.h/factor)));
                            break;
                        }
                    }
                }
                tile.recycle();
                i=end;
            }
        }
        words.sort(Comparator.comparingInt(w->w.y));
        return words;
    }

    private static void enhance(Bitmap tile) {
        int w=tile.getWidth();
        int[] line=new int[w];
        for(int y=0;y<tile.getHeight();y++){
            tile.getPixels(line,0,w,0,y,w,1);
            for(int x=0;x<w;x++){
                int c=line[x],r=Color.red(c),g=Color.green(c),b=Color.blue(c);
                int lum=(r+2*g+b)/4;
                int gray=(lum-80)*2;
                gray=Math.min(255,Math.max(0,gray));
                line[x]=Color.rgb(gray,gray,gray);
            }
            tile.setPixels(line,0,w,0,y,w,1);
        }
    }

    private static List<Grid.Word> recognize(Bitmap image) throws Exception {
        List<Grid.Word> words=new ArrayList<>();
        try(TextRecognizer engine=TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build())) {
            for(int y=0;y<image.getHeight();y+=1800) {
                if(Thread.interrupted()) throw new InterruptedException();
                int top=Math.max(0,y-120), bottom=Math.min(image.getHeight(),y+1920);
                Bitmap tile=Bitmap.createBitmap(image,0,top,image.getWidth(),bottom-top);
                Text result=Tasks.await(engine.process(InputImage.fromBitmap(tile,0)));
                for(Text.TextBlock block:result.getTextBlocks()) for(Text.Line line:block.getLines()) {
                    Rect rect=line.getBoundingBox();
                    if(rect==null || top+rect.centerY()<y || top+rect.centerY()>=y+1800) continue;
                    if(rect.width()>image.getWidth()/5 && line.getElements().size()>1) {
                        for(Text.Element e:line.getElements()) add(words,e.getBoundingBox(),e.getText(),top);
                    } else add(words,rect,line.getText(),top);
                }
            }
        }
        words.sort(Comparator.comparingInt(w->w.y));
        return words;
    }

    private static void add(List<Grid.Word> words,Rect b,String value,int top) {
        if(b!=null && !value.trim().isEmpty()) words.add(new Grid.Word(value,b.centerX(),top+b.centerY(),b.height()));
    }
}

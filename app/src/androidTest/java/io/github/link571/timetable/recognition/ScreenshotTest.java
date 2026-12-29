package io.github.link571.timetable.recognition;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class ScreenshotTest {
    @Test public void unequalRowsAndNarrowWeekendColumns() {
        Bitmap b=Bitmap.createBitmap(800,500,Bitmap.Config.ARGB_8888);
        b.eraseColor(android.graphics.Color.WHITE);
        int[] columns={136,246,356,466,576,686,740,795};
        int[] edges={36,126,220,398,490};
        for(int x:columns) for(int y=2;y<=490;y++) b.setPixel(x,y,0xffdddddd);
        for(int y:edges) for(int x=10;x<=795;x++) b.setPixel(x,y,0xffdddddd);
        List<Grid.Word> words=new java.util.ArrayList<>();
        for(int i=0;i<7;i++) words.add(new Grid.Word("星期"+"一二三四五六日".charAt(i),
                (columns[i]+columns[i+1])/2,18,14));
        words.add(new Grid.Word("0102",91,82,12));
        words.add(new Grid.Word("0304",91,170,12));
        Grid g=LocalOcr.layout(b,words,12);
        assertArrayEquals(columns,g.cols);
        assertArrayEquals(edges,g.rows);
        assertEquals(2,g.stride);
        assertFalse(g.sundayFirst);
    }

    @Test public void offlineRecognition() throws Exception {
        // Fixed 11-course screenshots in androidTest/assets, independent of README updates.
        for (String file: new String[]{"week.png","night.png"}) {
            Bitmap bitmap;
            try (java.io.InputStream in = InstrumentationRegistry.getInstrumentation().getContext().getAssets().open(file)) {
                bitmap=BitmapFactory.decodeStream(in);
            }
            List<Grid.Word> words=LocalOcr.read(bitmap);
            Grid grid=LocalOcr.layout(bitmap,words,12);
            List<Draft> courses=grid.parse(words,bitmap::getPixel);
            assertEquals(file,11,courses.size());
            assertArrayEquals(new int[]{1,4,8,3,6,1,4,2,7,1,6},
                    courses.stream().mapToInt(d->d.start).toArray());
            assertArrayEquals(new int[]{1,1,1,2,2,3,3,4,4,5,5},
                    courses.stream().mapToInt(d->d.day).toArray());
            for (Draft d:courses) {
                assertEquals(2,d.duration);
                assertTrue(d.weeks.isEmpty());
                assertFalse(d.room.isEmpty());
            }
            assertEquals("A203",courses.get(0).room);
            assertEquals("高等数学",courses.get(0).name);
        }
    }
}

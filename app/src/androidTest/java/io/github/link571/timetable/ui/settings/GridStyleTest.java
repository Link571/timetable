package io.github.link571.timetable.ui.settings;

import android.content.Context;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.link571.timetable.data.AppExecutors;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class GridStyleTest {
    @Test public void backgroundSurvivesSourceRemoval() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        Context app = instrumentation.getTargetContext();
        var prefs = app.getSharedPreferences("grid_style",Context.MODE_PRIVATE);
        assumeTrue(prefs.getAll().isEmpty() && !app.getFileStreamPath("grid-background.jpg").exists());
        File image = File.createTempFile("image",".png",app.getCacheDir());
        try {
            try (InputStream input = instrumentation.getContext().getAssets().open("week.png");
                 FileOutputStream output = new FileOutputStream(image)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) output.write(buffer,0,read);
            }
            GridStyle.saveImage(app,Uri.fromFile(image));
            AppExecutors.getInstance().diskIO().submit(() -> {}).get(10,TimeUnit.SECONDS);
            assertTrue(image.delete());
            assertTrue(prefs.getBoolean("photo",false));
            assertTrue(android.graphics.Color.alpha(new GridStyle(app).fill(0xffffffff,false)) < 255);
            assertNotNull(android.graphics.BitmapFactory.decodeFile(app.getFileStreamPath("grid-background.jpg").getPath()));
        } finally {
            image.delete();
            assertTrue(prefs.edit().clear().commit());
            app.deleteFile("grid-background.jpg");
        }
    }
}

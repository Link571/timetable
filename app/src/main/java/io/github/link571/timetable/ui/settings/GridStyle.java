package io.github.link571.timetable.ui.settings;

import io.github.link571.timetable.R;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.widget.*;
import androidx.core.graphics.ColorUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.link571.timetable.data.AppExecutors;
import java.io.*;

public final class GridStyle {
    public final int radius, spacing;
    public final boolean hideRoom;
    private final int opacity;
    private static final String FILE = "grid-background.jpg";

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("grid_style",Context.MODE_PRIVATE);
    }

    public GridStyle(Context context) {
        SharedPreferences p = prefs(context);
        radius = p.getInt("radius",10);
        spacing = p.getInt("spacing",3);
        opacity = p.getInt("opacity",100);
        hideRoom = p.getBoolean("hideRoom",false);
    }

    public int fill(int color, boolean empty) {
        return ColorUtils.setAlphaComponent(color, Math.round(255f * (empty ? opacity*opacity/100f : opacity)/100));
    }

    public static void applyBackground(ImageView target) {
        Context context = target.getContext().getApplicationContext();
        SharedPreferences p = prefs(context);
        target.setAlpha(p.getInt("strength",45)/100f);
        if (!p.getBoolean("photo",false)) {
            target.setTag(null);
            target.setImageDrawable(null);
            return;
        }
        Long revision = context.getFileStreamPath(FILE).lastModified();
        if (revision.equals(target.getTag())) return;
        target.setTag(revision);
        AppExecutors.getInstance().diskIO().execute(() -> {
            Bitmap bitmap = BitmapFactory.decodeFile(context.getFileStreamPath(FILE).getPath());
            target.post(() -> {
                if (revision.equals(target.getTag())) {
                    target.setImageBitmap(bitmap);
                    if (bitmap == null) target.setTag(null);
                }
            });
        });
    }

    static void saveImage(Context context, Uri uri) {
        Context app = context.getApplicationContext();
        AppExecutors.getInstance().diskIO().execute(() -> {
            boolean success = false;
            try {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                    BitmapFactory.decodeStream(in,null,options);
                }
                options.inJustDecodeBounds = false;
                options.inSampleSize = 1;
                while (Math.max(options.outWidth,options.outHeight)/options.inSampleSize > 2048)
                    options.inSampleSize *= 2;
                Bitmap bitmap;
                try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                    bitmap = BitmapFactory.decodeStream(in,null,options);
                }
                if (bitmap == null) throw new IOException();
                File tmp = new File(app.getCacheDir(),FILE);
                try (OutputStream out = new FileOutputStream(tmp)) {
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG,92,out)) throw new IOException();
                }
                if (!tmp.renameTo(app.getFileStreamPath(FILE))) throw new IOException();
                SharedPreferences p = prefs(app);
                p.edit().putBoolean("photo",true).putInt("opacity",Math.min(80,p.getInt("opacity",100))).apply();
                success = true;
            } catch (IOException | RuntimeException ignored) {
                // Keep the previous image if the chosen document cannot be decoded.
            }
            String text = success ? "已设置课表背景" : "图片读取失败，请换一张图片";
            new android.os.Handler(app.getMainLooper()).post(() -> Toast.makeText(app,text,Toast.LENGTH_SHORT).show());
        });
    }

    private static SeekBar slider(LinearLayout box, String name, int value, int min, int max, String unit) {
        TextView label = new TextView(box.getContext());
        box.addView(label);
        SeekBar bar = new SeekBar(box.getContext());
        bar.setMax(max-min);
        bar.setContentDescription(name);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b,int progress,boolean user) {
                label.setText(box.getContext().getString(R.string.grid_adjustment,name,progress+min,unit));
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        label.setText(box.getContext().getString(R.string.grid_adjustment,name,value,unit));
        bar.setProgress(value-min);
        box.addView(bar,-1,Math.round(48*box.getResources().getDisplayMetrics().density));
        return bar;
    }

    static void show(Context context,Runnable pick) {
        SharedPreferences p = prefs(context);
        GridStyle style = new GridStyle(context);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24*context.getResources().getDisplayMetrics().density);
        box.setPadding(pad,0,pad,0);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(box);
        Button image = new Button(context);
        image.setText(p.getBoolean("photo",false) ? "更换背景图片" : "从相册选择背景");
        box.addView(image);
        SeekBar strength = slider(box,"背景强度",p.getInt("strength",45),0,100,"%");
        SeekBar opacity = slider(box,"卡片不透明度",style.opacity,40,100,"%");
        SeekBar radius = slider(box,"圆角",style.radius,0,22," dp");
        SeekBar spacing = slider(box,"间距",style.spacing,0,8," dp");
        CheckBox room = new CheckBox(context);
        room.setText("隐藏教室");
        room.setChecked(style.hideRoom);
        box.addView(room);
        Runnable save = () -> p.edit().putInt("strength",strength.getProgress())
                .putInt("opacity",opacity.getProgress()+40).putInt("radius",radius.getProgress())
                .putInt("spacing",spacing.getProgress()).putBoolean("hideRoom",room.isChecked()).apply();
        var dialog = new MaterialAlertDialogBuilder(context).setTitle("课表背景与外观")
                .setView(scroll).setPositiveButton("保存",(d,i)->save.run())
                .setNegativeButton("取消",null).setNeutralButton("恢复默认",(d,i)->{
                    p.edit().clear().apply();
                    context.deleteFile(FILE);
                }).show();
        image.setOnClickListener(v -> {
            save.run();
            dialog.dismiss();
            pick.run();
        });
    }
}

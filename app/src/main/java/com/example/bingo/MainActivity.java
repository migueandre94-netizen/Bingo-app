package com.example.bingo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import androidx.core.content.FileProvider;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.File;
import java.util.ArrayList;

public class MainActivity extends Activity {
    boolean uk;
    int rows, cols;
    String[] val;
    boolean[] off;
    GridLayout grid;
    TextView msg;
    Button type;
    SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getPreferences(MODE_PRIVATE);
        uk = prefs.getBoolean("uk", true);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(16, 32, 16, 16);
        button(page, "Take photo of card", () -> {
            Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(MediaStore.EXTRA_OUTPUT, photoUri());
            i.setClipData(ClipData.newRawUri("", photoUri()));
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i, 1);
        });
        button(page, "Choose from gallery", () -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(i, 2);
        });
        type = button(page, "", () -> {
            uk = !uk;
            reset();
        });
        msg = new TextView(this);
        msg.setText("Tap a number to mark it. Hold a square to fix it.");
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(0, 16, 0, 16);
        page.addView(msg);
        grid = new GridLayout(this);
        page.addView(grid);
        button(page, "New game (restore colours)", () -> {
            off = new boolean[val.length];
            draw();
        });

        ScrollView scroll = new ScrollView(this);
        scroll.addView(page);
        setContentView(scroll);
        load();
    }

    Button button(LinearLayout parent, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        parent.addView(b);
        return b;
    }

    Uri photoUri() {
        return FileProvider.getUriForFile(this, "com.example.bingo.files",
                new File(getCacheDir(), "card.jpg"));
    }

    void size() {
        rows = uk ? 3 : 5;
        cols = uk ? 9 : 5;
        val = new String[rows * cols];
        for (int i = 0; i < val.length; i++) val[i] = "";
        off = new boolean[val.length];
    }

    void reset() {
        size();
        if (!uk) val[12] = "FREE";
        draw();
    }

    void load() {
        size();
        String saved = prefs.getString("val", null);
        if (saved == null) {
            reset();
            return;
        }
        String[] v = saved.split(",", -1);
        String marks = prefs.getString("off", "");
        for (int i = 0; i < val.length && i < v.length; i++) {
            val[i] = v[i];
            off[i] = i < marks.length() && marks.charAt(i) == '1';
        }
        draw();
    }

    void draw() {
        type.setText(uk ? "Card: UK 90-ball (change)" : "Card: US 75-ball (change)");
        grid.removeAllViews();
        grid.setColumnCount(cols);
        int side = (getResources().getDisplayMetrics().widthPixels - 32) / cols;
        StringBuilder marks = new StringBuilder();
        for (int i = 0; i < val.length; i++) {
            final int n = i;
            marks.append(off[i] ? '1' : '0');
            TextView cell = new TextView(this);
            cell.setText(val[i]);
            cell.setTextSize(val[i].equals("FREE") ? 14 : 18);
            cell.setGravity(Gravity.CENTER);
            cell.setTextColor(off[i] ? Color.DKGRAY : Color.WHITE);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(val[i].isEmpty() ? Color.rgb(235, 235, 240)
                    : off[i] ? Color.LTGRAY : Color.rgb(214, 36, 110));
            cell.setBackground(bg);
            cell.setOnClickListener(v -> {
                if (val[n].isEmpty()) return;
                off[n] = !off[n];
                draw();
            });
            cell.setOnLongClickListener(v -> {
                edit(n);
                return true;
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = side - 4;
            lp.height = side - 4;
            lp.setMargins(2, 2, 2, 2);
            grid.addView(cell, lp);
        }
        prefs.edit().putBoolean("uk", uk)
                .putString("val", String.join(",", val))
                .putString("off", marks.toString()).apply();
    }

    void edit(int n) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(val[n]);
        new AlertDialog.Builder(this)
                .setTitle("Number (leave empty for blank)")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    val[n] = input.getText().toString().trim();
                    off[n] = false;
                    draw();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK) return;
        try {
            Uri uri = request == 1 ? photoUri() : data.getData();
            msg.setText("Reading your card...");
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    .process(InputImage.fromFilePath(this, uri))
                    .addOnSuccessListener(this::fill)
                    .addOnFailureListener(e -> msg.setText("Could not read it. Try again."));
        } catch (Exception e) {
            msg.setText("Could not open the photo.");
        }
    }

    // The column comes from the number, the row from its height in the photo
    void fill(Text text) {
        ArrayList<int[]> found = new ArrayList<>();
        int top = Integer.MAX_VALUE, bottom = 0;
        for (Text.TextBlock block : text.getTextBlocks())
            for (Text.Line line : block.getLines())
                for (Text.Element el : line.getElements()) {
                    if (!el.getText().matches("\\d{1,2}") || el.getBoundingBox() == null) continue;
                    int number = Integer.parseInt(el.getText());
                    if (number < 1 || number > (uk ? 90 : 75)) continue;
                    int y = el.getBoundingBox().centerY();
                    found.add(new int[]{number, y});
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
        if (found.size() < 5) {
            msg.setText("Not enough numbers found. Take a closer, brighter photo.");
            return;
        }
        reset();
        for (int[] f : found) {
            int c = uk ? Math.min(f[0] / 10, 8) : (f[0] - 1) / 15;
            int r = bottom == top ? 0
                    : Math.round((f[1] - top) * (rows - 1f) / (bottom - top));
            val[r * cols + c] = String.valueOf(f[0]);
        }
        draw();
        msg.setText("Check the numbers. Hold a square to fix it.");
    }
}

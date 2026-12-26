package com.example.bingo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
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
import java.util.Arrays;
import java.util.Collections;

public class MainActivity extends Activity {
    int rows = 5, cols = 5;
    String[] val;
    boolean[] off;
    GridLayout grid;
    TextView msg;
    SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getPreferences(MODE_PRIVATE);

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
        button(page, "Change rows and columns", this::resize);
        msg = new TextView(this);
        msg.setText("Tap a square to mark it. Hold it to fix it.");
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

    void button(LinearLayout parent, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        parent.addView(b);
    }

    Uri photoUri() {
        return FileProvider.getUriForFile(this, "com.example.bingo.files",
                new File(getCacheDir(), "card.jpg"));
    }

    void blank(int r, int c) {
        rows = r;
        cols = c;
        val = new String[r * c];
        Arrays.fill(val, "");
        off = new boolean[r * c];
    }

    void load() {
        blank(prefs.getInt("rows", 5), prefs.getInt("cols", 5));
        String[] v = prefs.getString("cells", "").split("\t", -1);
        String marks = prefs.getString("marks", "");
        for (int i = 0; i < val.length; i++) {
            if (i < v.length) val[i] = v[i];
            off[i] = i < marks.length() && marks.charAt(i) == '1';
        }
        draw();
    }

    void draw() {
        grid.removeAllViews();
        grid.setColumnCount(cols);
        int side = (getResources().getDisplayMetrics().widthPixels - 32) / cols;
        StringBuilder marks = new StringBuilder();
        for (int i = 0; i < val.length; i++) {
            final int n = i;
            marks.append(off[i] ? '1' : '0');
            TextView cell = new TextView(this);
            cell.setText(val[i]);
            cell.setTextSize(val[i].length() > 3 || cols > 9 ? 11 : 18);
            cell.setGravity(Gravity.CENTER);
            cell.setTextColor(off[i] ? Color.DKGRAY : Color.WHITE);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(side / 3f);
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
        prefs.edit().putInt("rows", rows).putInt("cols", cols)
                .putString("cells", String.join("\t", val))
                .putString("marks", marks.toString()).apply();
    }

    void edit(int n) {
        EditText input = new EditText(this);
        input.setText(val[n]);
        new AlertDialog.Builder(this)
                .setTitle("Square (leave empty for blank)")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    val[n] = input.getText().toString().trim();
                    off[n] = false;
                    draw();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    void resize() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        EditText r = new EditText(this), c = new EditText(this);
        r.setInputType(InputType.TYPE_CLASS_NUMBER);
        c.setInputType(InputType.TYPE_CLASS_NUMBER);
        r.setHint("Rows");
        c.setHint("Columns");
        r.setText(String.valueOf(rows));
        c.setText(String.valueOf(cols));
        box.addView(r);
        box.addView(c);
        new AlertDialog.Builder(this)
                .setTitle("Rows and columns (1 to 15)")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    int nr = limit(r.getText().toString(), rows);
                    int nc = limit(c.getText().toString(), cols);
                    String[] old = val;
                    int oldRows = rows, oldCols = cols;
                    blank(nr, nc);
                    for (int y = 0; y < Math.min(nr, oldRows); y++)
                        for (int x = 0; x < Math.min(nc, oldCols); x++)
                            val[y * nc + x] = old[y * oldCols + x];
                    draw();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    int limit(String s, int fallback) {
        try {
            return Math.max(1, Math.min(15, Integer.parseInt(s)));
        } catch (NumberFormatException e) {
            return fallback;
        }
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

    // Rows and columns come from where the text sits in the photo
    void fill(Text text) {
        ArrayList<Text.Element> all = new ArrayList<>();
        ArrayList<Integer> numberHeights = new ArrayList<>(), heights = new ArrayList<>();
        for (Text.TextBlock block : text.getTextBlocks())
            for (Text.Line line : block.getLines())
                for (Text.Element el : line.getElements()) {
                    Rect box = el.getBoundingBox();
                    if (box == null || el.getText().length() > 8) continue;
                    all.add(el);
                    heights.add(box.height());
                    if (el.getText().matches("\\d+")) numberHeights.add(box.height());
                }
        if (!numberHeights.isEmpty()) heights = numberHeights;
        if (heights.isEmpty()) {
            msg.setText("Nothing found. Take a closer, brighter photo.");
            return;
        }
        Collections.sort(heights);
        int h = heights.get(heights.size() / 2);
        all.removeIf(el -> el.getBoundingBox().height() < h * 0.6
                || el.getBoundingBox().height() > h * 1.8);

        ArrayList<Integer> xs = new ArrayList<>(), ys = new ArrayList<>();
        for (Text.Element el : all) {
            xs.add(el.getBoundingBox().centerX());
            ys.add(el.getBoundingBox().centerY());
        }
        ArrayList<Integer> colAt = group(xs, h * 0.9f), rowAt = group(ys, h * 0.7f);
        if (colAt.size() > 15 || rowAt.size() > 15) {
            msg.setText("Too much text. Photograph only the squares of one card.");
            return;
        }
        blank(rowAt.size(), colAt.size());
        for (Text.Element el : all) {
            int i = nearest(rowAt, el.getBoundingBox().centerY()) * cols
                    + nearest(colAt, el.getBoundingBox().centerX());
            val[i] = (val[i] + " " + el.getText()).trim();
        }
        dropHeader();
        draw();
        msg.setText("Check the card. Hold a square to fix it.");
    }

    // Removes a top row such as B I N G O
    void dropHeader() {
        if (rows < 2) return;
        for (int x = 0; x < cols; x++)
            if (!val[x].matches("[A-Za-z]?")) return;
        val = Arrays.copyOfRange(val, cols, val.length);
        rows--;
        off = new boolean[val.length];
    }

    ArrayList<Integer> group(ArrayList<Integer> points, float gap) {
        ArrayList<Integer> sorted = new ArrayList<>(points), centres = new ArrayList<>();
        Collections.sort(sorted);
        int sum = 0, count = 0;
        for (int i = 0; i < sorted.size(); i++) {
            sum += sorted.get(i);
            count++;
            if (i == sorted.size() - 1 || sorted.get(i + 1) - sorted.get(i) > gap) {
                centres.add(sum / count);
                sum = 0;
                count = 0;
            }
        }
        return centres;
    }

    int nearest(ArrayList<Integer> centres, int p) {
        int best = 0;
        for (int i = 1; i < centres.size(); i++)
            if (Math.abs(centres.get(i) - p) < Math.abs(centres.get(best) - p)) best = i;
        return best;
    }
}

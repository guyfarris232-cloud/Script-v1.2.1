package com.script.bible;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Library browser. One screen per level, Back goes up:
 * groups (OT / NT apocrypha, church fathers) -> authors -> works -> parts (letters, books, homilies...).
 */
public class LibraryActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final int g = getIntent().getIntExtra("g", -1);
        final int a = getIntent().getIntExtra("a", -1);
        final int w = getIntent().getIntExtra("w", -1);

        String title = "Apocrypha and Church Fathers";
        String[] labels = new String[0];
        final JSONArray data;
        try {
            JSONArray groups = Library.groups(this);
            if (g < 0) {
                data = groups;
                title = "Apocrypha and Church Fathers";
            } else if (a < 0) {
                JSONObject grp = groups.getJSONObject(g);
                data = grp.getJSONArray("authors");
                title = grp.getString("name");
            } else if (w < 0) {
                JSONObject au = groups.getJSONObject(g).getJSONArray("authors").getJSONObject(a);
                data = au.getJSONArray("works");
                title = au.getString("name");
            } else {
                JSONObject wk = groups.getJSONObject(g).getJSONArray("authors").getJSONObject(a)
                        .getJSONArray("works").getJSONObject(w);
                data = wk.getJSONArray("parts");
                title = wk.getString("name");
            }
            labels = new String[data.length()];
            for (int i = 0; i < labels.length; i++) {
                JSONObject o = data.getJSONObject(i);
                labels[i] = o.has("name") ? o.getString("name") : o.getString("t");
            }
        } catch (Exception e) {
            finish();
            return;
        }
        final String levelTitle = title;

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.WHITE);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 10);
        root.setPadding(p, p, p, p);
        sv.addView(root);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(Ui.button(this, "Back", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }), Ui.weight(this, 1));
        top.addView(Ui.label(this, title, 20), Ui.weight(this, 3));
        root.addView(top, Ui.full(this));

        root.addView(Ui.grid(this, labels, 1, new Ui.Pick() {
            @Override
            public void pick(int index) {
                try {
                    JSONObject o = data.getJSONObject(index);
                    if (g >= 0 && a >= 0 && w >= 0) {
                        openDoc(o.getString("f"), o.getString("t"), levelTitle);
                    } else if (g >= 0 && a >= 0) {
                        JSONArray parts = o.getJSONArray("parts");
                        if (parts.length() == 1) {
                            openDoc(parts.getJSONObject(0).getString("f"), o.getString("name"), o.getString("name"));
                        } else {
                            next(g, a, index);
                        }
                    } else if (g >= 0) {
                        next(g, index, -1);
                    } else {
                        next(index, -1, -1);
                    }
                } catch (Exception e) {
                    // ignore a broken entry
                }
            }
        }), Ui.full(this));

        setContentView(sv);
    }

    private void next(int g, int a, int w) {
        Intent i = new Intent(this, LibraryActivity.class);
        i.putExtra("g", g);
        i.putExtra("a", a);
        i.putExtra("w", w);
        startActivity(i);
    }

    /** part = the part's own title, work = the work it belongs to (shown at the top of chapter 1). */
    private void openDoc(String file, String part, String work) {
        Intent i = new Intent(this, ReaderActivity.class);
        i.putExtra("doc", file);
        i.putExtra("docTitle", part.equals(work) || part.length() == 0 ? work : work + " - " + part);
        i.putExtra("chapter", 1);
        startActivity(i);
    }
}
